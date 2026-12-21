"""The build, start to finish.

    apk in -> manifest, icon, call sites, one more dex -> apk out

Nothing is decoded that does not have to be. The zip is copied entry by entry
with its compression intact, the resource table is patched where it lies, and
of fifty-two dex files only the ones that call telephony are taken apart.
"""

from __future__ import annotations

import base64
import json
import os
import re
import time
from typing import Any, Dict, List, Optional, Tuple

from . import accent as accent_module, artwork, prerecolour, dexcache, dexpatch, icon as icon_module, manifest as manifest_module, nightly, resadd, widget
from .apkzip import Apk, STORED
from .arsc import Arsc
from . import axml as axml_module
from .axml import Axml
from .toolchain import Toolchain

PACKAGE = "dev.tikflow"
SETTINGS_ACTIVITY = PACKAGE + ".SettingsActivity"
STARTUP_PROVIDER = PACKAGE + ".TikFlowProvider"
MOD_PERMISSIONS = (
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.ACCESS_NETWORK_STATE",
)

# The screen the mod row is put at the top of. The row itself is added to
# the view tree while the screen is drawn -- nothing patches the code that
# builds the list -- but the screen has to still be called this for the mod to
# recognise it, so the build checks rather than hopes.
TIKTOK_SETTINGS = "com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity"
LABEL = "TikFlow"

# The screen has no launcher entry of its own -- it is opened from the row in
# TikTok's settings -- but an activity still wants a label: it is what the
# recents card and any "open with" list show.
SETTINGS_LABEL = "TikFlow settings"
SETTINGS_THEME = "Theme_DeviceDefault_Light_NoActionBar"

# what a renamed provider authority ends in, so two mods of the same app can
# sit on one phone without the installer refusing the second
AUTHORITY_MARKER = ".tikflow"


def _constant(label: str) -> str:
    """A label as a Java constant name: "comment sticker tapped" -> COMMENT_..."""
    return "".join(c if c.isalnum() else "_" for c in label).upper()


def _java_name(owner: str) -> str:
    """A descriptor as a class name Class.forName understands."""
    return owner[1:-1].replace("/", ".")


class Build:
    def __init__(self, apk_path: str, out_path: str, root: str, tools: Toolchain,
                 workspace: str, keystore: Optional[str] = None,
                 accent: Optional[int] = None,
                 keystore_alias: str = "androiddebugkey",
                 keystore_password: str = "android",
                 key_password: str = "android", test: bool = False,
                 label: Optional[str] = None, strict: bool = False,
                 package: Optional[str] = None):
        self.apk_path = apk_path
        self.out_path = out_path
        self.root = root
        self.tools = tools
        self.workspace = workspace
        self.keystore = keystore
        self.keystore_alias = keystore_alias
        self.keystore_password = keystore_password
        self.key_password = key_password
        self.test = test
        self.label = (label or LABEL).strip() or LABEL
        self.strict = strict
        self.package_override = package.strip() if package else None
        self.lite = False
        self.accent = dexpatch.TIKTOK_PINK if accent is None else accent
        self.started = time.time()
        self.patched_dex_count = 0
        self.total_dex_count = 0
        self.rewrite_count = 0
        self.static_target_count = 0
        self.compat_matched = 0
        self.compat_total = 0
        self.compat_skipped = ""

    def say(self, message: str) -> None:
        print("\033[1;36m==>\033[0m %s" % message)

    def detail(self, message: str) -> None:
        print("    " + message)

    # ------------------------------------------------------------------ run

    def run(self) -> str:
        os.makedirs(self.workspace, exist_ok=True)
        os.makedirs(os.path.dirname(os.path.abspath(self.out_path)), exist_ok=True)

        self.say("Opening the apk")
        apk = Apk(self.apk_path)
        self.detail("%d entries" % len(apk.entries))

        manifest = Axml.parse(apk.read("AndroidManifest.xml"))
        orig_package = manifest_module.package_name(manifest)
        self.lite = orig_package.endswith(".go")
        arsc = Arsc(apk.read("resources.arsc"))
        pkg_renames: Dict[str, str] = {}
        if self.package_override and self.package_override != orig_package:
            marker = "." + self.package_override.rsplit(".", 1)[-1]
            if marker in (".musically", ".tikflow"):
                marker = ".tikfork"
            package, pkg_renames = manifest_module.rename_package(
                manifest, self.package_override, marker=marker
            )
            arsc.rename_package(orig_package, package)
            self.detail("package %s -> %s (%d authorities/permissions renamed)"
                        % (orig_package, package, len(pkg_renames)))
        else:
            package = orig_package
            self.detail("package %s, staying as it is" % package)
        # TikTok Lite is another app with another code base under the same
        # roof. What does not depend on TikTok's own classes -- the region,
        # the mod's settings, the things that hook Android itself -- is built
        # into it; the rest is left out rather than required.
        if self.lite:
            self.detail("this is TikTok Lite: the small build")
        self.detail("application class %s" % manifest_module.application_class(manifest))

        # everything built here has to be loadable as far back as the apk goes,
        # and the apk itself is the only honest source for how far back that is
        api = manifest_module.min_sdk(manifest)
        dex_format = dexpatch.dex_format(apk.read("classes.dex"))
        self.detail("minSdk %d, dex %s" % (api, dex_format))

        self.say("The accent colour")
        self.detail("#%06X" % (self.accent & 0xFFFFFF))
        moved: Dict[int, int] = {}
        for line in accent_module.bake(apk, arsc, dexpatch.TIKTOK_PINK, self.accent, moved):
            self.detail(line)

        # the mod is told what was moved and where from, so it can send those
        # shades on to whatever colour is chosen while the app runs
        self.write_baked_colour(moved)
        self.write_icons()
        self.write_version(manifest_module.version_name(manifest), self.test)
        self.find_anchors(apk)
        self.write_theme(arsc)

        self.say("Name and icon")
        theme = self.tools.framework_constant(SETTINGS_THEME)
        settings_label = self.label + " settings"
        for where in manifest_module.set_label(manifest, self.label + " Lite" if self.lite else self.label):
            self.detail("label on %s" % where)
        self.tools.check_attribute_ids(axml_module.ATTR_IDS)
        if self.lite:
            # Lite's settings are a web page, so the mod's are reached from the
            # sheet behind the three lines of the profile
            manifest_module.add_activity(manifest, SETTINGS_ACTIVITY, self.label + " Lite", theme)
            self.detail("%s declared, reached from Lite's own menu" % SETTINGS_ACTIVITY)
        else:
            manifest_module.add_activity(manifest, SETTINGS_ACTIVITY, settings_label, theme)
            self.detail("%s declared, reached from TikTok's own settings" % SETTINGS_ACTIVITY)

        if not self.lite and not manifest_module.has_activity(manifest, TIKTOK_SETTINGS):
            raise RuntimeError(
                "%s is not in this apk -- TikTok's settings screen has been "
                "renamed, and the %s row would never appear in it"
                % (TIKTOK_SETTINGS, self.label)
            )

        for permission in MOD_PERMISSIONS:
            manifest_module.add_permission(manifest, permission)
        # what the patcher app asks an installed mod: which mod, which version
        if os.environ.get("TIKFLOW_PROFILEABLE") == "1":
            manifest_module.add_profileable(manifest)
            self.detail("profileable: simpleperf may attach")
        manifest_module.add_meta_data(manifest, "dev.tikflow.mod",
                                      "tikflow-lite" if self.lite else "tikflow")
        manifest_module.add_meta_data(manifest, "dev.tikflow.version", self.mod_version())
        manifest_module.add_provider(
            manifest, STARTUP_PROVIDER, "%s.tikflow" % package)
        self.detail("%s declared: the mod starts with the app" % STARTUP_PROVIDER)
        disabled = manifest_module.disable_bloat_components(manifest)
        if disabled:
            self.detail("%d background measurement/keepalive/push components disabled natively" % len(disabled))
        if not self.lite:
            self.detail("the %s row goes on top of %s" % (self.label, TIKTOK_SETTINGS.rsplit(".", 1)[-1]))

        self.say("Provider authorities")
        if pkg_renames:
            renames = pkg_renames
            for old, new in sorted(renames.items()):
                self.detail("%s -> %s" % (old, new))
            self.detail("%d authorities and permissions renamed for standalone package"
                        % len(renames))
        else:
            shared = manifest_module.shared_authorities(manifest, package)
            renames = {old: old + AUTHORITY_MARKER for old in shared}
            if renames:
                for new in manifest_module.rename_authorities(manifest, renames):
                    self.detail(new)
                self.detail("%d the package name does not cover, now ours alone"
                            % len(renames))
            else:
                self.detail("every authority is spelled with the package name, nothing to do")

        with open(self._default_icon_png(), "rb") as handle:
            master_png = handle.read()
        for line in icon_module.replace_everywhere(
            apk, arsc, manifest, master_png, self._default_icon_layers()
        ):
            self.detail(line)
        self.add_assets(apk)
        self.add_prerecoloured(apk)

        apk.replace("AndroidManifest.xml", manifest.build())
        if arsc.dirty:
            apk.replace("resources.arsc", arsc.build(), STORED)

        self.say("Rewriting the bytecode")
        self.patch_dex_files(apk, api, renames)

        # Compile the mod's dex once after dex patching so BuildInfo.java has exact patch coverage.
        self.say("Building the mod's own dex")
        self.write_build_info()
        dex_path = self.tools.compile_dex(
            os.path.join(self.root, "inject", "java"), self.workspace, api,
            os.path.join(self.root, "inject", "stubs"),
            gen_dir=os.path.join(self.workspace, "gen-java"),
        )
        injected = open(dex_path, "rb").read()
        if dexpatch.dex_format(injected) != dex_format:
            raise RuntimeError(
                "the mod compiled to dex %s and the apk is dex %s -- an Android "
                "on the apk's minSdk (%d) would refuse to load it"
                % (dexpatch.dex_format(injected), dex_format, api)
            )
        missing = dexpatch.missing_targets(injected)
        if missing:
            raise RuntimeError(
                "the rewrites would land on %d method(s) the mod does not define:\n    %s\n"
                "smali assembles a call to a method that does not exist without "
                "complaining -- it would be a NoSuchMethodError on whichever "
                "screen reaches that call site first"
                % (len(missing), "\n    ".join(missing))
            )
        self.detail("%d bytes, dex %s, every rewrite has somewhere to land"
                    % (len(injected), dexpatch.dex_format(injected)))

        name = dexpatch.next_dex_name(apk.names())
        apk.add(name, injected)
        self.detail("the mod's classes go in as %s" % name)

        self.say("Writing the apk")
        # TikTok's shipped ART profile describes the original dex checksums.
        # After patching it is invalid; let ART profile the installed mod normally.
        for profile in ("assets/dexopt/baseline.prof", "assets/dexopt/baseline.profm"):
            if apk.has(profile):
                apk.remove(profile)
                self.detail("dropped stale %s" % profile)
        dead_sos = [
            dead_so for dead_so in (
                "lib/arm64-v8a/liblyrax_plugin.so",
                "lib/arm64-v8a/liblink_mic_sdk.so",
                "lib/arm64-v8a/libdex_df_pipo_bnpl.so",
                "lib/arm64-v8a/libdex_df_pipo_external_payments.so",
                "lib/arm64-v8a/libdex_df_live_cast.so",
                "lib/arm64-v8a/libdex_df_livesdk_module.so",
                "lib/arm64-v8a/libdex_df_rtc.so",
                "lib/arm64-v8a/libspeechspg.so",
                "lib/arm64-v8a/libspeechepg.so",
                "lib/arm64-v8a/libLiteRtOpenClAccelerator.so",
                "lib/arm64-v8a/libtt_c2pa_sdk.so",
                "lib/arm64-v8a/libtt_c2pa_sdk_d.so",
                "lib/arm64-v8a/libdex_df_c2pa_fake.so",
                "lib/arm64-v8a/libp2plivevdp.so",
                "lib/arm64-v8a/libbase_live.so",
                "lib/arm64-v8a/librtmglobal.so",
                "lib/arm64-v8a/libBlinkCard.so",
                "lib/arm64-v8a/libdex_df_ccdc_impl_ocr.so",
                "lib/arm64-v8a/libpipo-security-sdk.so",
            ) if apk.has(dead_so)
        ]
        stripped_sos = apk.remove_many(dead_sos)
        if stripped_sos:
            self.detail("stripped %d standalone bloat native libraries" % stripped_sos)
        microblink_entries = []
        live_asset_entries = []
        lang_entries = []
        for entry in apk.names():
            if entry.startswith("assets/microblink/blinkcard/"):
                microblink_entries.append(entry)
            elif entry.startswith("assets/tiktok_live_link_mic_local/"):
                live_asset_entries.append(entry)
            elif entry.startswith("assets/strings#lang_") and not (
                entry.startswith("assets/strings#lang_en/")
                or entry.startswith("assets/strings#lang_ru/")
            ):
                lang_entries.append(entry)
        stripped_microblink = apk.remove_many(microblink_entries)
        stripped_live_assets = apk.remove_many(live_asset_entries)
        stripped_langs = apk.remove_many(lang_entries)
        if stripped_microblink:
            self.detail("stripped %d microblink card-scanner assets" % stripped_microblink)
        if stripped_live_assets:
            self.detail("stripped %d live mic assets" % stripped_live_assets)
        if stripped_langs:
            self.detail("stripped %d unused language pack assets (kept en, ru)" % stripped_langs)
        for gone in apk.drop_signature():
            self.detail("dropped %s" % gone)
        # deflated by the compressor the patcher app carries, so that the app
        # can make this very file out of TikTok's own apk and a patch
        apk.deflater = self.tools.deflate_many
        apk.write(self.out_path)
        apk.close()
        self.detail("%.0f MB" % (os.path.getsize(self.out_path) / 1e6))

        self.say("Signing")
        self.tools.sign(self.out_path, self.keystore, self.keystore_alias,
                        self.keystore_password, self.key_password)

        self.say("Done in %.0f s: %s" % (time.time() - self.started, self.out_path))
        return self.out_path

    def _gen_java_path(self, filename: str) -> str:
        folder = os.path.join(self.workspace, "gen-java", "dev", "tikflow")
        os.makedirs(folder, exist_ok=True)
        return os.path.join(folder, filename)

    def write_baked_colour(self, moved: Dict[int, int]) -> None:
        """Tell the mod what this apk was built with, and what was moved.

        Two things the app cannot work out for itself. The first is the accent
        the build baked, which is what its own screen is painted with before
        anyone chooses otherwise.

        The second is the list of shades that were moved and where each came
        from. TikTok's pink family is recognised at runtime by its hue, but the
        colours this build wrote in its place are a different family entirely --
        and one that sits near colours which are nobody's accent, like the green
        of somebody being online. So they are not recognised by hue at all:
        they are listed, exactly, with the shade each was made from. A colour
        the app hands over is looked up in that list, and what the mod sends on
        is wherever its original would go now.
        """
        # java reads these as signed ints, and a colour with full alpha is a
        # negative one there: sorted any other way, the binary search that
        # looks them up would walk off in the wrong direction
        keys = sorted(moved, key=_signed)
        path = self._gen_java_path("Baked.java")
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(
                "package dev.tikflow;\n\n"
                "/**\n"
                " * Written by the build. Do not edit: every build overwrites it.\n"
                " *\n"
                " * ACCENT is the colour baked into this apk. BAKED and FROM are the\n"
                " * shades the build wrote into the resources and the shade each one was\n"
                " * made from -- BAKED is sorted, so a lookup is a binary search, and the\n"
                " * answer is the entry of FROM beside it.\n"
                " */\n"
                "final class Baked {\n\n"
                "    private Baked() {}\n\n"
                "    static final int ACCENT = 0x%08X;\n\n"
                "%s"
                "}\n" % (self.accent, _tables(keys, moved))
            )
        if keys:
            self.detail("%d shades listed for the mod to recognise" % len(keys))

    def write_icons(self) -> None:
        """Put the settings screen's icons into the code.

        The same reason as the emblem: no resources are added to the apk, so a
        picture travels as bytes. They are Google's Material icons, Apache 2.0,
        black on transparent -- the mod tints them to whatever the screen it is
        drawing on turned out to be.
        """
        folder = os.path.join(self.root, "icons")
        names = sorted(f[:-4] for f in os.listdir(folder) if f.endswith(".png"))
        entries = []
        for name in names:
            with open(os.path.join(folder, name + ".png"), "rb") as handle:
                data = base64.b64encode(handle.read()).decode("ascii")
            chunks = [data[at:at + 72] for at in range(0, len(data), 72)]
            body = "\n                + ".join('"%s"' % chunk for chunk in chunks)
            entries.append('        PNG.put("%s",\n                %s);' % (name, body))

        path = self._gen_java_path("Icons.java")
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(
                "package dev.tikflow;\n\n"
                "import java.util.HashMap;\n"
                "import java.util.Map;\n\n"
                "/**\n"
                " * Written by the build from icons/. Do not edit.\n"
                " *\n"
                " * Google's Material icons, Apache 2.0, as base64 png. They are here\n"
                " * rather than in res/ because this build adds no resources to somebody\n"
                " * else's apk.\n"
                " */\n"
                "final class Icons {\n\n"
                "    private Icons() {}\n\n"
                "    static final Map<String, String> PNG = new HashMap<String, String>();\n\n"
                "    static {\n%s\n    }\n"
                "}\n" % "\n".join(entries)
            )
        self.detail("%d icons in the code" % len(names))

    def mod_version(self) -> str:
        # Lite is a mod of its own with releases of its own, and says so
        path = os.path.join(self.root, "VERSION-LITE" if self.lite else "VERSION")
        with open(path, encoding="utf-8") as handle:
            return handle.read().strip()

    def mod_name(self) -> str:
        """What this update is called, from VERSION-NAME: "Fun Update" is easier to remember than 2.2.1. Lite has none."""
        path = os.path.join(self.root, "VERSION-NAME")
        if self.lite or not os.path.exists(path):
            return ""
        with open(path, encoding="utf-8") as handle:
            return handle.read().strip().replace("\\", "").replace('"', "")

    def write_version(self, tiktok: str, test: bool = False) -> None:
        """Both versions, so the app can say what it is and what it patched."""
        mod = self.mod_version()
        name = self.mod_name()
        brand = self.label.replace("\\", "").replace('"', "")
        build_date = time.strftime("%d.%m.%Y")

        out = self._gen_java_path("Version.java")
        with open(out, "w", encoding="utf-8") as handle:
            handle.write(
                "package dev.tikflow;\n\n"
                "/**\n"
                " * Written by the build. Do not edit.\n"
                " *\n"
                " * MOD is this repository's VERSION file; TIKTOK is what the apk this\n"
                " * was built from calls itself. The second is there so a person\n"
                " * reporting something can say which TikTok it happened on.\n"
                " *\n"
                " * TEST marks a build made for restricted builds. A release build\n"
                " * has it false and none of that code ever runs.\n"
                " */\n"
                "final class Version {\n\n"
                "    private Version() {}\n\n"
                "    static final String BRAND = \"%s\";\n"
                "    static final String MOD = \"%s\";\n"
                "    /** What the update is called, from VERSION-NAME; empty when it has no name. */\n"
                "    static final String NAME = \"%s\";\n"
                "    static final String TIKTOK = \"%s\";\n"
                "    static final String BUILD_DATE = \"%s\";\n"
                "    static final boolean TEST = %s;\n"
                "    /** A profiling build (TIKFLOW_PROFILE=1): the mod's probes write to the log. */\n"
                "    static final boolean PROFILE = %s;\n"
                "    /** Built into TikTok Lite: only what does not need TikTok's own classes runs. */\n"
                "    static final boolean LITE = %s;\n"
                "}\n" % (brand, mod, name, tiktok, build_date, "true" if test else "false",
                           "true" if os.environ.get("TIKFLOW_PROFILE") == "1" else "false",
                           "true" if self.lite else "false")
            )
        self.detail("%s %s%s%s on TikTok %s%s"
                    % (brand, "Lite " if self.lite else "", mod, " «%s»" % name if name else "", tiktok, ", a test build" if test else ""))

    def write_theme(self, arsc: Arsc) -> None:
        """The colours TikTok repaints when its own theme changes."""
        owned, safe = nightly.theme_colours(arsc, dexpatch.TIKTOK_PINK)
        self.detail("%d colours belong to the theme; %d of them mean nothing "
                    "else anywhere" % (len(owned), len(safe)))

        # sorted the way Java reads them, so the search in Nightly can use a
        # plain comparison rather than one the apk's minSdk may not have
        owned = sorted(owned, key=_signed)
        safe = sorted(safe, key=_signed)

        out = self._gen_java_path("Nightly.java")
        with open(out, "w", encoding="utf-8") as handle:
            handle.write(
                "package dev.tikflow;\n\n"
                "/**\n"
                " * Written by the build. Do not edit.\n"
                " *\n"
                " * The colours in TikTok's own style table that the app repaints when\n"
                " * its theme changes -- the only ones `Themes` may touch.\n"
                " *\n"
                " * Two lists. OWNED is all of them, and is used where a colour arrives\n"
                " * as a theme colour: read from a theme attribute, or from a colour\n"
                " * resource. UNMISTAKABLE is the ones that appear nowhere else in the\n"
                " * apk, and those are repainted wherever they turn up -- including in\n"
                " * code that simply hands a number to a Paint. White is in the first\n"
                " * list and not the second, which is the whole reason there are two.\n"
                " */\n"
                "final class Nightly {\n\n"
                "    private Nightly() {}\n\n"
                "    static boolean owns(int colour) {\n"
                "        return has(OWNED, colour);\n"
                "    }\n\n"
                "    static boolean unmistakable(int colour) {\n"
                "        return has(UNMISTAKABLE, colour);\n"
                "    }\n\n"
                "    private static boolean has(int[] list, int colour) {\n"
                "        int low = 0;\n"
                "        int high = list.length - 1;\n"
                "        while (low <= high) {\n"
                "            int middle = (low + high) >>> 1;\n"
                "            int here = list[middle];\n"
                "            if (here == colour) return true;\n"
                "            if (here < colour) low = middle + 1;\n"
                "            else high = middle - 1;\n"
                "        }\n"
                "        return false;\n"
                "    }\n\n"
            )
            for name, values in (("OWNED", owned), ("UNMISTAKABLE", safe)):
                handle.write("    private static final int[] %s = {\n" % name)
                for i in range(0, len(values), 6):
                    row = ", ".join("0x%08X" % value for value in values[i:i + 6])
                    handle.write("        %s,\n" % row)
                handle.write("    };\n\n")
            handle.write("}\n")

    def _default_icon_png(self) -> str:
        return os.path.join(self.root, "icons", "tikflow", "full.png")

    def _default_icon_layers(self):
        layers = {}
        for key, filename in (("background", "background.png"), ("foreground", "foreground.png")):
            path = os.path.join(self.root, "icons", "tikflow", filename)
            if os.path.isfile(path):
                with open(path, "rb") as handle:
                    layers[key] = handle.read()
        return layers or None

    def add_assets(self, apk: Apk) -> None:
        """Files the mod reads at runtime, put in the apk beside TikTok's own.

        An asset rather than a download: the emoji font is a megabyte and a
        half and the cat's meow is twenty kilobytes, and a setting that says
        "trust me, it is coming" is not a setting. They are read straight out
        of the apk with no network involved.
        """
        asset_root = os.path.join(self.root, "assets")
        entries = []
        # the anti-burn eye: two small transparent PNGs, drawn as they are
        for eye in ("burn_eye_open.png", "burn_eye_closed.png"):
            entries.append(("assets/tikflow/" + eye, os.path.join(asset_root, eye)))
        for destination, path in entries:
            with open(path, "rb") as handle:
                raw = handle.read()
            # stored rather than deflated: a font and a sound are both read
            # straight out of the apk, and neither can be read compressed
            apk.add(destination, raw, STORED)
            self.detail("%s: %d kB" % (destination, len(raw) // 1024))

    def add_prerecoloured(self, apk: Apk) -> None:
        """Like animations recoloured for the palette now, not on the phone.

        See tikflow/prerecolour.py. One that cannot be handled here (an
        unsupported PNG, an oversized file) is skipped and keeps the runtime
        path, so this can only add speed, never remove a heart.
        """
        def read(path: str):
            try:
                return apk.read("assets/" + path)
            except Exception:
                return None

        made = skipped = size = 0
        for path, name in prerecolour.candidates(apk.names()):
            try:
                source = apk.read(path)
                files = {}
                for colour in prerecolour.COLOURS:
                    done = prerecolour.make(name, source, colour, read)
                    if done is None:
                        raise ValueError("not handled")
                    files[prerecolour.shipped_path(name, colour)] = done
            except Exception as error:
                skipped += 1
                self.detail("%s: left to the app (%s)" % (name, error))
                continue
            for destination, data in files.items():
                apk.add(destination, data)
                size += len(data)
            made += 1
        self.detail("%d like animations ready for %d colours (%d kB), %d left to the app"
                    % (made, len(prerecolour.COLOURS), size // 1024, skipped))

    def find_anchors(self, apk: Apk) -> None:
        """Find the methods whose signature is known and whose name is not."""
        dexes = {name: apk.read(name) for name in apk.names()
                 if name.endswith(".dex")}
        dexpatch.FOUND = dexpatch.find_statics(dexes)

        lines = []
        for label, _descriptor, _ours, _target in (
                dexpatch.DISCOVERED_STATICS + dexpatch.DISCOVERED_VIRTUALS):
            found = dexpatch.FOUND.get(label)
            if found is None:
                self.detail("%s: not found in this release" % label)
                lines.append((label, "", ""))
                continue
            owner, name = found
            self.detail("%s: %s->%s" % (label, owner, name))
            lines.append((label, owner, name))
        self.static_target_count = len([line for line in lines if line[1]])

        out = self._gen_java_path("Anchors.java")
        with open(out, "w", encoding="utf-8") as handle:
            handle.write(
                "package dev.tikflow;\n\n"
                "/**\n"
                " * Written by the build. Do not edit.\n"
                " *\n"
                " * Where the methods the mod hands calls back to actually live in the\n"
                " * apk it was built from. Their signatures are in the patcher and are\n"
                " * the same every release; these names are not, which is why they are\n"
                " * found rather than written down.\n"
                " */\n"
                "final class Anchors {\n\n"
                "    private Anchors() {}\n"
            )
            for label, owner, name in lines:
                handle.write(
                    "\n    /** %s */\n"
                    "    static final String %s = \"%s\";\n"
                    "    static final String %s_METHOD = \"%s\";\n"
                    % (label, _constant(label), _java_name(owner) if owner else "",
                       _constant(label), name)
                )
            handle.write("}\n")

    def write_build_info(self) -> None:
        out = self._gen_java_path("BuildInfo.java")
        skipped = self.compat_skipped.replace("\\", "").replace('"', "")
        with open(out, "w", encoding="utf-8") as handle:
            handle.write(
                "package dev.tikflow;\n\n"
                "/** Written by the build. Do not edit. */\n"
                "final class BuildInfo {\n"
                "    private BuildInfo() {}\n"
                "    static final int PATCHED_DEX = %d;\n"
                "    static final int TOTAL_DEX = %d;\n"
                "    static final int REWRITES = %d;\n"
                "    static final int STATIC_TARGETS = %d;\n"
                "    static final int COMPAT_MATCHED = %d;\n"
                "    static final int COMPAT_TOTAL = %d;\n"
                "    static final String COMPAT_SKIPPED = \"%s\";\n"
                "}\n"
                % (self.patched_dex_count, self.total_dex_count,
                   self.rewrite_count, self.static_target_count,
                   self.compat_matched, self.compat_total, skipped)
            )

    # ------------------------------------------------------------------ dex

    def _scan_dex_files(self, apk: Apk, api: int, literals: Dict[str, str],
                        patch_dir: str, apply_patches: bool) -> Dict[str, Any]:
        names = sorted(n for n in apk.names() if n.endswith(".dex"))
        self.total_dex_count = len(names)
        candidates: List[str] = []
        for name in names:
            if dexpatch.interesting(apk.read(name), literals):
                candidates.append(name)
        self.detail("%d of %d dex files mention it" % (len(candidates), len(names)))

        telephony_labels = {label for label, _pattern, _target in dexpatch.rules()}
        calls = 0
        pink = 0
        like_hooks = 0
        speed_lock = 0
        edge_speed_lock = 0
        feature_hits = {
            "seekbar": 0,
            "comment copy": 0,
            "native comment clipboard": 0,
            "publication date": 0,
            "visible publication date": 0,
            "double-tap heart": 0,
            "native heart tint": 0,
            "comment dim exclusion": 0,
            "ads": 0,
            "native comment text actions": 0,
            "native heart reuse": 0,
            "native loading indicator": 0,
            dexpatch.FLAG_LABEL: 0,
            "native avatar shape": 0,
            "native avatar ring": 0,
            "native avatar spin": 0,
            dexpatch.HDR_LABEL: 0,
            "native missing string": 0,
            "native window brightness": 0,
            "native card corners": 0,
            "native right-area slots": 0,
            "native player resume": 0,
            "native repost": 0,
            "native repost avatar": 0,
            "native profile layout": 0,
            "native message timestamps": 0,
            "native notification guide": 0,
            "native notification filters": 0,
            "native author date slot": 0,
        }
        menu_rows = 0
        kept_requests = 0
        total = 0
        patched_dex_count = 0
        # all of them at once, as many side by side as the machine has room
        # for; the counting below is done afterwards and in order, so what the
        # build says does not depend on which finished first
        results = dexcache.patch_all(
            {name: apk.read(name) for name in candidates}, self.tools.smali, api,
            patch_dir, literals, self.detail, apk_path=self.apk_path
        )
        for name in candidates:
            patched, counts = results[name]
            if not counts:
                continue
            if apply_patches:
                apk.replace(name, patched)
            patched_dex_count += 1
            feature_hits["seekbar"] += counts.get("setSeekBarShowType (any owner)", 0)
            feature_hits["comment copy"] += sum(v for key, v in counts.items()
                if "BaseCommentCell;" in key and "setOnLongClickListener" in key)
            feature_hits["publication date"] += sum(v for key, v in counts.items()
                if "getDesc" in key and any(anchor in key for anchor in dexpatch.DATE_CAPTIONS))
            feature_hits["double-tap heart"] += sum(v for key, v in counts.items() if "LX/0HCj;" in key and "setImageDrawable" in key)
            feature_hits["native heart tint"] += sum(v for key, v in counts.items() if "LX/0HCj;" in key and "setTintColor" in key)
            feature_hits["native heart reuse"] += counts.get("native heart reuse", 0)
            feature_hits["comment dim exclusion"] += counts.get("native comment cell protection", 0)
            feature_hits["native comment text actions"] += counts.get("native comment text actions", 0)
            feature_hits["native loading indicator"] += counts.get("native loading indicator", 0)
            feature_hits[dexpatch.FLAG_LABEL] += counts.get(dexpatch.FLAG_LABEL, 0)
            feature_hits[dexpatch.HDR_LABEL] += counts.get(dexpatch.HDR_LABEL, 0)
            feature_hits["native missing string"] += sum(v for key, v in counts.items() if "getString" in key and ("0TFu" in key or "0TVv" in key))
            menu_rows += counts.get(dexpatch.LITE_MENU_LABEL, 0)
            kept_requests += counts.get(dexpatch.LITE_NET_LABEL, 0)
            feature_hits["native window brightness"] += sum(v for key, v in counts.items() if key.startswith(dexpatch.WINDOW_LABEL))
            feature_hits["native avatar ring"] += sum(v for key, v in counts.items() if key.startswith("Canvas->drawArc") and any(ring in key for ring in dexpatch.STORY_RINGS))
            feature_hits["native avatar shape"] += sum(v for key, v in counts.items() if key.startswith("Path->addCircle"))
            feature_hits["native avatar spin"] += sum(v for key, v in counts.items() if key.startswith(("Canvas->drawPath", "Canvas->clipPath")) and any(d in key for d in dexpatch.ROUND_DRAWERS))
            feature_hits["native card corners"] += counts.get("native card corners", 0)
            feature_hits["native right-area slots"] += counts.get("native right-area slots", 0)
            feature_hits["native player resume"] += counts.get("native player resume", 0)
            for feature in ("native repost", "native repost avatar", "native profile layout", "native message timestamps", "native notification guide"):
                feature_hits[feature] += counts.get(feature, 0)
            feature_hits["native author date slot"] += counts.get("native author date slot", 0)
            feature_hits["native notification filters"] += sum(v for key, v in counts.items() if "NotificationManager" in key and "notify" in key)
            feature_hits["visible publication date"] += counts.get("visible publication date", 0)
            feature_hits["ads"] += sum(v for key, v in counts.items() if "FeedItemList" in key and "getItems" in key)
            feature_hits["native comment clipboard"] += sum(v for key, v in counts.items() if "0oir->LIZ" in key)
            hits = sum(counts.values())
            total += hits
            calls += sum(v for label, v in counts.items() if label in telephony_labels)
            pink += counts.get("the pink itself", 0)
            like_hooks += counts.get("feed Lottie setAnimation", 0)
            speed_lock += counts.get("hold speed, feed touch", 0)
            edge_speed_lock += counts.get("hold speed, edge touch", 0)
            self.detail(
                "%s: %d (%s)"
                % (name, hits, ", ".join("%s x%d" % (k.split("(")[0], v)
                                         for k, v in sorted(counts.items())))
            )
        self.detail("%d telephony call sites, %d places the accent colour was written "
                    "down, %d rewrites in all" % (calls, pink, total))
        self.patched_dex_count = patched_dex_count
        self.rewrite_count = total

        optional_missing: List[str] = []
        optional_total = 0
        if not self.lite:
            optional_missing = [feature for feature, hits in feature_hits.items() if not hits]
            if 0 < feature_hits["native right-area slots"] < 4:
                optional_missing.append("native right-area slots (need all four)")
            if not like_hooks:
                optional_missing.append("feed-like animation")
            if not speed_lock or not edge_speed_lock:
                optional_missing.append("hold speed touch")
            optional_total = len(feature_hits) + 2
            self.compat_total = optional_total
            self.compat_matched = optional_total - len(optional_missing)
            self.compat_skipped = ", ".join(optional_missing)
        else:
            self.compat_total = 0
            self.compat_matched = 0
            self.compat_skipped = ""

        return {
            "calls": calls,
            "pink": pink,
            "like_hooks": like_hooks,
            "speed_lock": speed_lock,
            "edge_speed_lock": edge_speed_lock,
            "feature_hits": feature_hits,
            "menu_rows": menu_rows,
            "kept_requests": kept_requests,
            "optional_missing": optional_missing,
            "optional_total": optional_total,
        }

    def patch_dex_files(self, apk: Apk, api: int, literals: Dict[str, str]) -> None:
        summary = self._scan_dex_files(
            apk, api, literals, os.path.join(self.workspace, "patch"), apply_patches=True
        )
        calls = summary["calls"]
        pink = summary["pink"]
        feature_hits = summary["feature_hits"]
        menu_rows = summary["menu_rows"]
        kept_requests = summary["kept_requests"]
        optional_missing = summary["optional_missing"]

        if self.lite:
            # none of these are in Lite, and none are promised in it
            self.detail("Feature hooks found in Lite: " + (", ".join("%s x%d" % item for item in feature_hits.items() if item[1]) or "none"))
            if not calls:
                raise RuntimeError("not one call about the SIM card matched: the region could not be changed")
            if not menu_rows:
                raise RuntimeError("the sheet behind the profile's three lines was not found: "
                                   "the mod's settings would have no way in")
            self.detail("The mod's row is in Lite's menu")
            self.detail("Requests the server says to drop: %s" % ("asked about, %d place(s)" % kept_requests
                                                                    if kept_requests else "NOT hooked"))
            return

        if not calls:
            raise RuntimeError(
                "not one call site matched -- the method signatures have moved, "
                "and the mod would do nothing at all"
            )
        self.detail("Feature hooks: " + ", ".join("%s x%d" % item for item in feature_hits.items()))
        self.detail("Compatibility report: %d/%d optional hooks matched"
                    % (self.compat_matched, self.compat_total))
        if optional_missing:
            self.detail("WARNING: skipped optional hooks (degrading gracefully): " + self.compat_skipped)
            if self.strict:
                raise RuntimeError(
                    "Strict compatibility check failed -- missing optional hooks: "
                    + self.compat_skipped
                )
        if not pink:
            self.detail("WARNING: the accent colour is not a constant in this apk any "
                        "more, so the colour picker will have nothing to change")

    def check_compat(self) -> int:
        """Read-only APK compatibility scan without modifying files or producing an APK."""
        import tempfile

        self.say("Compatibility check (read-only)")
        apk = Apk(self.apk_path)
        saved_found = dict(dexpatch.FOUND)
        try:
            manifest = Axml.parse(apk.read("AndroidManifest.xml"))
            package = manifest_module.package_name(manifest)
            tiktok = manifest_module.version_name(manifest)
            api = manifest_module.min_sdk(manifest)
            self.lite = package.endswith(".go")
            settings_present = True if self.lite else manifest_module.has_activity(manifest, TIKTOK_SETTINGS)

            dexes = {name: apk.read(name) for name in apk.names() if name.endswith(".dex")}
            dexpatch.FOUND = dexpatch.find_statics(dexes)
            anchors_total = len(dexpatch.DISCOVERED_STATICS) + len(dexpatch.DISCOVERED_VIRTUALS)
            anchors_found = sum(
                1 for label, _descriptor, _ours, _target
                in (dexpatch.DISCOVERED_STATICS + dexpatch.DISCOVERED_VIRTUALS)
                if label in dexpatch.FOUND
            )
            self.static_target_count = anchors_found

            with tempfile.TemporaryDirectory(prefix="tikflow_check_") as temp_dir:
                summary = self._scan_dex_files(apk, api, {}, temp_dir, apply_patches=False)
        finally:
            dexpatch.FOUND = saved_found
            apk.close()

        calls = summary["calls"]
        pink = summary["pink"]
        menu_rows = summary["menu_rows"]
        optional_missing = summary["optional_missing"]
        core_ok = bool(calls) and (bool(menu_rows) if self.lite else settings_present)
        strict_ok = core_ok and (not self.strict or not optional_missing)
        verdict = "PASS" if (core_ok and not optional_missing) else (
            "PASS WITH WARNINGS" if (core_ok and not self.strict) else "FAIL"
        )

        self.say("Compatibility Report")
        self.detail("Package: %s (%s)" % (package, "TikTok Lite" if self.lite else "TikTok"))
        self.detail("TikTok version: %s (minSdk %d)" % (tiktok, api))
        if self.lite:
            self.detail("Core menu hooks: %s (%d)" % ("OK" if menu_rows else "MISSING", menu_rows))
        else:
            self.detail("Core settings entry: %s (%s)" % ("OK" if settings_present else "MISSING", TIKTOK_SETTINGS))
        self.detail("Core telephony hooks: %s (%d call sites)" % ("OK" if calls else "MISSING", calls))
        self.detail("Version-specific anchors: %d/%d" % (anchors_found, anchors_total))
        self.detail("Accent colour constants: %d" % pink)
        if not self.lite:
            self.detail("Optional hooks: %d/%d matched" % (self.compat_matched, self.compat_total))
            self.detail("Skipped optional hooks: %s" % (self.compat_skipped or "none"))
        self.detail("Verdict: %s" % verdict)
        return 0 if strict_ok else 1


def _tables(keys: List[int], moved: Dict[int, int]) -> str:
    """The two arrays, wrapped so the file stays readable."""
    if not keys:
        return "    static final int[] BAKED = {};\n    static final int[] FROM = {};\n"
    out = []
    for name, values in (("BAKED", keys), ("FROM", [moved[k] for k in keys])):
        lines = []
        for at in range(0, len(values), 6):
            lines.append("        " + ", ".join("0x%08X" % v for v in values[at:at + 6]))
        out.append("    static final int[] %s = {\n%s,\n    };\n" % (name, ",\n".join(lines)))
    return "\n".join(out)


def _signed(value: int) -> int:
    return value - (1 << 32) if value >= (1 << 31) else value
