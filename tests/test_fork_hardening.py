"""Tests for fork hardening: backend isolation, lightening, compat gate, and resilience."""
import inspect
import os
import pathlib
import shutil
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from tikflow import dexcache, dexpatch
from tikflow.apkzip import Apk
from tikflow.build import Build, LABEL
from tikflow.toolchain import Toolchain

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / "inject/java/dev/tikflow"
FIXTURE = ROOT / "tests/data/fixture.apk"


class BackendIsolationTests(unittest.TestCase):
    def test_server_and_telemetry_classes_stay_offline_stubs(self):
        for rel in ("Badges.java", "Mine.java", "Proof.java",
                    "SponsorBlock.java", "DevLink.java", "Cats.java"):
            src = (JAVA / rel).read_text(encoding="utf-8")
            self.assertNotIn("Net.talk", src, rel)
            self.assertNotIn("Net.deliver", src, rel)
            self.assertNotIn("Net.bytes", src, rel)
        crash = (JAVA / "CrashReports.java").read_text(encoding="utf-8")
        self.assertNotIn("Net.talk", crash)
        self.assertNotIn("Net.deliver", crash)
        self.assertNotIn("Net.bytes", crash)
        full_log = (JAVA / "FullLogger.java").read_text(encoding="utf-8")
        self.assertNotIn("Net.talk", full_log)
        self.assertNotIn("Net.deliver", full_log)
        self.assertNotIn("Net.bytes", full_log)
        for removed in ("Lag.java", "LagTally.java", "Diagnostics.java", "CrashConsent.java"):
            self.assertFalse((JAVA / removed).exists(), removed)

    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required")
    def test_net_secure_enforces_https_only(self):
        stubs = {
            "dev/tikflow/Diary.java": "package dev.tikflow; class Diary { static void note(String s){} }",
            "dev/tikflow/DownloadTasks.java": "package dev.tikflow; class DownloadTasks { static class Control { java.net.HttpURLConnection connection; long limit; boolean cancelled(){return false;} } }",
            "dev/tikflow/Net.java": (JAVA / "Net.java").read_text(encoding="utf-8"),
            "dev/tikflow/NetCheck.java": '''package dev.tikflow;
public class NetCheck {
    public static void main(String[] args) {
        if (Net.secure("http://example.com/api")) throw new AssertionError("http must be blocked");
        if (Net.secure("https://user:pass@example.com/api")) throw new AssertionError("userinfo must be blocked");
        if (!Net.secure("https://www.tiktok.com/@a/video/1")) throw new AssertionError("TikTok web URL must be allowed");
        if (!Net.secure("https://v16m.tiktokcdn.com/video.mp4")) throw new AssertionError("TikTok CDN must be allowed");
    }
}''',
        }
        with tempfile.TemporaryDirectory() as folder:
            work = pathlib.Path(folder)
            for rel, content in stubs.items():
                p = work / rel
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(content, encoding="utf-8")
            built = subprocess.run(
                ["javac", "-encoding", "UTF-8", "-d", str(work)] + [str(work / r) for r in stubs],
                capture_output=True, text=True,
            )
            self.assertEqual(0, built.returncode, built.stderr)
            ran = subprocess.run(
                ["java", "-cp", str(work), "dev.tikflow.NetCheck"],
                capture_output=True, text=True,
            )
            self.assertEqual(0, ran.returncode, ran.stderr)


class LighteningAndLicenseTests(unittest.TestCase):
    def test_brand_lightening_and_retained_emoji_fonts(self):
        self.assertEqual("TikFlow", LABEL)
        self.assertFalse(hasattr(Build, "ICONS"))
        run_src = inspect.getsource(Build.run)
        self.assertNotIn("STORE_ACTIVITY", run_src)
        self.assertNotIn("DevLinkActivity", run_src)
        self.assertNotIn("INSTALL_PERMISSION", run_src)
        self.assertIn("replace_everywhere", run_src)
        self.assertNotIn("add_icon_choices", run_src)
        self.assertNotIn("add_widget", run_src)
        self.assertNotIn("emoji_asset_entries", inspect.getsource(Build.add_assets))

    def test_personal_rebrand_and_stripped_bloat_features(self):
        from tikflow import dexpatch

        text_java = (JAVA / "Text.java").read_text(encoding="utf-8")
        self.assertNotIn("TikFork", text_java)
        self.assertNotIn("Mar" + "gy", text_java)
        self.assertNotIn("@tikflow", text_java)

        settings_java = (JAVA / "SettingsActivity.java").read_text(encoding="utf-8")
        for removed_shelf in ('"md3"', '"font"', '"typing"', '"fork"', '"links"', '"thanks"', '"diary"'):
            self.assertNotIn(f'new Shelf({removed_shelf}' if False else f', {removed_shelf},', settings_java)
        self.assertNotIn("Fonts.applyTree(root);", settings_java)
        self.assertNotIn("setTypeface", "\n".join(str(x) for x in dexpatch.MODEL_SOURCES))

    def test_updates_and_update_popups_removed_and_disabled(self):
        for removed in ("Updater.java", "Avariyka.java", "ChannelBanner.java"):
            self.assertFalse((JAVA / removed).exists(), removed)

        flags_java = (JAVA / "Flags.java").read_text(encoding="utf-8")
        self.assertIn('put(ALWAYS, Boolean.FALSE, "in_app_updates_switch");', flags_java)

        with tempfile.TemporaryDirectory() as folder:
            root = pathlib.Path(folder)
            app_update = root / (dexpatch.APP_UPDATE_SERVICE + ".smali")
            app_update.parent.mkdir(parents=True, exist_ok=True)
            app_update.write_text(
                ".class public final Lcom/ss/android/ugc/aweme/setting/services/AppUpdateService;\n"
                ".method public final LIZIZ(Z)V\n"
                "    .registers 3\n"
                "    invoke-static {}, LX/0A;->B()V\n"
                "    return-void\n"
                ".end method\n"
                ".method public final LIZLLL(LX/1AUi;)V\n"
                "    .registers 3\n"
                "    const/4 v0, 0x1\n"
                "    invoke-static {p1, v0}, Lcom/bytedance/poplayer/core/PopupManager;->LJIJJ(LX/0m7l;Z)V\n"
                "    return-void\n"
                ".end method\n",
                encoding="utf-8",
            )
            beta_task = root / (dexpatch.BETA_APP_TASK + ".smali")
            beta_task.parent.mkdir(parents=True, exist_ok=True)
            beta_task.write_text(
                ".class public final Lcom/ss/android/ugc/aweme/setting/lego/BetaAppTask;\n"
                ".method public final run(Landroid/content/Context;)V\n"
                "    .registers 2\n"
                "    invoke-static {}, LX/0A;->B()V\n"
                "    return-void\n"
                ".end method\n",
                encoding="utf-8",
            )
            play_impl = root / (dexpatch.PLAY_APP_UPDATE_IMPL + ".smali")
            play_impl.parent.mkdir(parents=True, exist_ok=True)
            play_impl.write_text(
                ".class public final Lcom/google/android/play/core/appupdate/j;\n"
                ".method public final LIZJ(Lcom/google/android/play/core/appupdate/a;ILandroid/app/Activity;I)Z\n"
                "    .registers 8\n"
                "    const-string v0, \"startUpdateFlowForResult\"\n"
                "    const/4 v0, 0x1\n"
                "    return v0\n"
                ".end method\n",
                encoding="utf-8",
            )
            counts = dexpatch.rewrite_disable_updates(str(root))
            self.assertEqual(1, counts.get("AppUpdateService->disableCheck"))
            self.assertEqual(1, counts.get("AppUpdateService->disablePopup"))
            self.assertEqual(1, counts.get("BetaAppTask->disableRun"))
            self.assertEqual(1, counts.get("PlayAppUpdate->disableFlow"))
            self.assertNotIn("PopupManager", app_update.read_text(encoding="utf-8"))
            self.assertIn("const/4 v0, 0x0", play_impl.read_text(encoding="utf-8"))


class CompatibilityGateTests(unittest.TestCase):
    def _dummy_build(self, workdir, strict):
        return Build(
            str(FIXTURE), os.path.join(workdir, "out.apk"), str(ROOT),
            Toolchain(str(ROOT / "tools")), os.path.join(workdir, "work"),
            strict=strict,
        )

    def test_non_strict_degrades_on_optional_missing_while_core_still_fails(self):
        class DummyApk:
            def names(self):
                return ["classes.dex"]
            def read(self, name):
                return b""
            def replace(self, name, data):
                pass

        telephony_label = dexpatch.rules()[0][0]
        with tempfile.TemporaryDirectory() as workdir:
            apk = DummyApk()
            fake_results = {
                "classes.dex": (b"dex\n035\x00" + b"\x00" * 32, {
                    telephony_label: 2,
                })
            }
            with patch("tikflow.build.dexpatch.interesting", return_value=True), \
                 patch("tikflow.build.dexcache.patch_all", return_value=fake_results):
                b = self._dummy_build(workdir, strict=False)
                b.patch_dex_files(apk, 24, {})
                self.assertGreater(b.compat_total, 0)
                self.assertEqual(0, b.compat_matched)
                self.assertTrue(b.compat_skipped)

            with patch("tikflow.build.dexpatch.interesting", return_value=True), \
                 patch("tikflow.build.dexcache.patch_all", return_value=fake_results):
                b_strict = self._dummy_build(workdir, strict=True)
                with self.assertRaises(RuntimeError):
                    b_strict.patch_dex_files(apk, 24, {})

            no_calls = {"classes.dex": (b"dex\n035\x00" + b"\x00" * 32, {"other": 1})}
            with patch("tikflow.build.dexpatch.interesting", return_value=True), \
                 patch("tikflow.build.dexcache.patch_all", return_value=no_calls):
                b_core = self._dummy_build(workdir, strict=False)
                with self.assertRaises(RuntimeError):
                    b_core.patch_dex_files(apk, 24, {})

    def test_check_compat_is_readonly_and_does_not_mutate_generated_files(self):
        watched = [JAVA / "Anchors.java", JAVA / "Version.java", JAVA / "BuildInfo.java"]
        before = {p: p.read_bytes() for p in watched}
        with tempfile.TemporaryDirectory() as workdir:
            out_apk = os.path.join(workdir, "out.apk")
            b = Build(
                str(FIXTURE), out_apk, str(ROOT),
                Toolchain(str(ROOT / "tools")), os.path.join(workdir, "work"),
            )
            rc = b.check_compat()
            self.assertEqual(1, rc)
            self.assertFalse(os.path.exists(out_apk))
        for p, raw in before.items():
            self.assertEqual(raw, p.read_bytes(), str(p))


class RuntimeResilienceTests(unittest.TestCase):
    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required")
    def test_compat_ghost_and_im_gate_survive_missing_classes(self):
        stubs = {
            "dev/tikflow/Diary.java": "package dev.tikflow; class Diary { static java.util.List<String> notes = new java.util.ArrayList<>(); static void note(String s){ notes.add(s); } }",
            "dev/tikflow/Compat.java": (JAVA / "Compat.java").read_text(encoding="utf-8"),
            "dev/tikflow/GhostReflect.java": (JAVA / "GhostReflect.java").read_text(encoding="utf-8"),
            "dev/tikflow/GhostMode.java": (JAVA / "GhostMode.java").read_text(encoding="utf-8"),
            "dev/tikflow/ImEventGate.java": (JAVA / "ImEventGate.java").read_text(encoding="utf-8"),
            "dev/tikflow/ResilienceHarness.java": '''package dev.tikflow;
import java.util.*;
public class ResilienceHarness {
    public interface SampleGate { String ping(String v); }
    public static void main(String[] args) {
        Compat.resetForTest();
        if (Compat.findClass("ghost", "X.DoesNotExist999") != null) throw new AssertionError("missing class must be null");
        String rep = Compat.report();
        if (!rep.contains("ghost") || !rep.contains("X.DoesNotExist999")) throw new AssertionError("bad report: " + rep);
        List<String> logs = new ArrayList<>();
        GhostMode mode = new GhostMode(k -> true, logs::add);
        mode.bootstrap();
        mode.apply();
        if (!mode.report().contains("ClassNotFoundException") && logs.isEmpty()) throw new AssertionError("expected graceful failure log");
        ImEventGate gate = new ImEventGate(k -> true, k -> {}, logs::add);
        SampleGate real = v -> "ok:" + v;
        SampleGate wrapped = (SampleGate) gate.outbound(
            SampleGate.class,
            real,
            (m, a) -> { throw new RuntimeException("obfuscated field changed"); },
            (m, a, ch) -> { throw new AssertionError("must not cancel"); },
            ch -> { throw new AssertionError("must not observe"); }
        );
        if (!"ok:hello".equals(wrapped.ping("hello"))) throw new AssertionError("ImEventGate must fail open");
    }
}''',
        }
        with tempfile.TemporaryDirectory() as folder:
            work = pathlib.Path(folder)
            for rel, content in stubs.items():
                p = work / rel
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(content, encoding="utf-8")
            built = subprocess.run(
                ["javac", "-encoding", "UTF-8", "-d", str(work)] + [str(work / r) for r in stubs],
                capture_output=True, text=True,
            )
            self.assertEqual(0, built.returncode, built.stderr)
            ran = subprocess.run(
                ["java", "-cp", str(work), "dev.tikflow.ResilienceHarness"],
                capture_output=True, text=True,
            )
            self.assertEqual(0, ran.returncode, ran.stderr)


class ClonePackageTests(unittest.TestCase):
    def test_rename_package_rewrites_permissions_authorities_and_expands_relative_names(self):
        from tikflow.axml import Axml
        from tikflow import manifest as manifest_module

        apk = Apk(str(FIXTURE))
        try:
            m = Axml.parse(apk.read("AndroidManifest.xml"))
        finally:
            apk.close()

        # Simulate a TikTok-like manifest containing permissions, providers, relative activity,
        # category, taskAffinity, and an absolute activity inside the original namespace.
        manifest_node = m.elements("manifest")[0]
        old_pkg = manifest_module.package_name(m)
        perm = m.make_element("permission")
        m.set_attr_string(perm, "name", old_pkg + ".permission.TEST_PERM")
        uses_perm = m.make_element("uses-permission")
        m.set_attr_string(uses_perm, "name", old_pkg + ".permission.TEST_PERM")
        m.insert_into(manifest_node, [perm, m.close_element(perm), uses_perm, m.close_element(uses_perm)])

        app = manifest_module.application(m)
        prov_pkg = m.make_element("provider")
        m.set_attr_string(prov_pkg, "name", old_pkg + ".OwnProvider")
        m.set_attr_string(prov_pkg, "authorities", old_pkg + ".fileprovider")
        m.set_attr_string(prov_pkg, "permission", old_pkg + ".permission.TEST_PERM")
        prov_shared = m.make_element("provider")
        m.set_attr_string(prov_shared, "name", "com.facebook.FacebookContentProvider")
        m.set_attr_string(prov_shared, "authorities", "com.facebook.app.FacebookContentProvider123")
        m.set_attr_string(prov_shared, "writePermission", old_pkg + ".permission.TEST_PERM")
        act_rel = m.make_element("activity")
        m.set_attr_string(act_rel, "name", ".RelativeActivity")
        m.set_attr_string(act_rel, "taskAffinity", old_pkg + ".auth")
        act_abs = m.make_element("activity")
        m.set_attr_string(act_abs, "name", old_pkg + ".openauthorize.AwemeAuthorizedActivity")
        cat = m.make_element("category")
        m.set_attr_string(cat, "name", old_pkg)
        m.insert_into(
            app,
            [
                prov_pkg, m.close_element(prov_pkg),
                prov_shared, m.close_element(prov_shared),
                act_rel, cat, m.close_element(cat), m.close_element(act_rel),
                act_abs, m.close_element(act_abs),
            ],
        )

        new_pkg, renames = manifest_module.rename_package(m, "com.tikfork.musically", marker=".tikfork")
        again = Axml.parse(m.build())

        self.assertEqual("com.tikfork.musically", new_pkg)
        self.assertEqual("com.tikfork.musically", manifest_module.package_name(again))
        from tikflow.axml import NO_ENTRY
        self.assertEqual(NO_ENTRY, again.attr(again.elements("manifest")[0], "package").ns)
        expected_renames = {
            old_pkg + ".permission.TEST_PERM": "com.tikfork.musically.permission.TEST_PERM",
            old_pkg + ".fileprovider": "com.tikfork.musically.fileprovider",
            "com.facebook.app.FacebookContentProvider123": "com.facebook.app.FacebookContentProvider123.tikfork",
        }
        for k, v in expected_renames.items():
            self.assertEqual(v, renames.get(k))
        self.assertEqual("com.example.shared.provider1233.tikfork", renames.get("com.example.shared.provider1233"))
        perms = [again.attr_string(n, "name") for n in again.elements("permission")]
        self.assertIn("com.tikfork.musically.permission.TEST_PERM", perms)
        self.assertFalse(any(p.startswith(old_pkg + ".") for p in perms if p))
        self.assertTrue(manifest_module.has_permission(again, "com.tikfork.musically.permission.TEST_PERM"))

        auths = [again.attr_string(n, "authorities") for n in again.elements("provider")]
        self.assertIn("com.tikfork.musically.fileprovider", auths)
        self.assertIn("com.facebook.app.FacebookContentProvider123.tikfork", auths)
        self.assertEqual("com.tikfork.musically.permission.TEST_PERM", again.attr_string(again.elements("provider")[-2], "permission"))
        self.assertEqual("com.tikfork.musically.permission.TEST_PERM", again.attr_string(again.elements("provider")[-1], "writePermission"))

        act_names = [again.attr_string(n, "name") for n in again.elements("activity")]
        self.assertIn(old_pkg + ".RelativeActivity", act_names)
        self.assertIn(old_pkg + ".openauthorize.AwemeAuthorizedActivity", act_names)
        affinities = [again.attr_string(n, "taskAffinity") for n in again.elements("activity")]
        self.assertIn("com.tikfork.musically.auth", affinities)
        cats = [again.attr_string(n, "name") for n in again.elements("category")]
        self.assertIn("com.tikfork.musically", cats)

    def test_arsc_rename_package_round_trip(self):
        from tikflow.arsc import Arsc

        apk = Apk(str(FIXTURE))
        try:
            arsc = Arsc(apk.read("resources.arsc"))
        finally:
            apk.close()
        pkg_before = [p.name for p in arsc.packages if p.id == 0x7F][0]
        self.assertTrue(arsc.rename_package(pkg_before, "com.tikfork.fixture"))
        self.assertTrue(arsc.dirty)
        reparsed = Arsc(arsc.build())
        self.assertEqual(["com.tikfork.fixture"], [p.name for p in reparsed.packages if p.id == 0x7F])

    def test_rewrite_google_onetap_redirects_platform(self):
        from pathlib import Path
        import tempfile
        from tikflow import dexpatch

        sample = (
            ".class public Lcom/ss/android/ugc/aweme/account/login/authorize/AuthorizeActivity;\n"
            ".super Landroid/app/Activity;\n\n"
            ".method public final init()V\n"
            "    .registers 5\n"
            '    const-string v0, "platform"\n\n'
            "    invoke-static {v2, v0}, Lcom/ss/android/ugc/aweme/account/login/authorize/AuthorizeActivity;"
            "->LLLLZI(Landroid/content/Intent;Ljava/lang/String;)Ljava/lang/String;\n\n"
            "    .line 40\n"
            "    .line 41\n"
            "    move-result-object v0\n\n"
            "    .line 43\n"
            "    iput-object v0, p0, Lcom/ss/android/ugc/aweme/account/login/authorize/AuthorizeActivity;->LLJJJIL:Ljava/lang/String;\n"
            "    return-void\n"
            ".end method\n"
        )
        with tempfile.TemporaryDirectory() as tmp:
            smali_path = Path(tmp) / "com/ss/android/ugc/aweme/account/login/authorize/AuthorizeActivity.smali"
            smali_path.parent.mkdir(parents=True, exist_ok=True)
            smali_path.write_text(sample, encoding="utf-8")

            counts = dexpatch.rewrite_google_onetap(tmp)
            self.assertEqual({"AuthorizeActivity->google_onetap": 1}, counts)
            updated = smali_path.read_text(encoding="utf-8")
            hook = "invoke-static {v0}, Ldev/tikflow/Compat;->authPlatform(Ljava/lang/String;)Ljava/lang/String;"
            self.assertIn(hook, updated)
            self.assertIn("move-result-object v0", updated)
            self.assertLess(
                updated.index(hook),
                updated.index("iput-object v0, p0, Lcom/ss/android/ugc/aweme/account/login/authorize/AuthorizeActivity;->LLJJJIL:Ljava/lang/String;"),
            )

    def test_rewrite_profile_sidebar_hooks_on_view_created(self):
        from pathlib import Path
        import tempfile
        from tikflow import dexpatch

        sample = (
            ".class public final Lcom/ss/android/ugc/aweme/sidebar/profile/ProfileSidebarPageFragment;\n"
            ".super Lcom/ss/android/ugc/aweme/base/fragment/AmeBaseFragment;\n\n"
            ".method public final onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V\n"
            "    .registers 15\n"
            "    move-object v5, p0\n"
            "    invoke-super {v5, p1, p2}, Lcom/ss/android/ugc/aweme/base/fragment/AmeBaseFragment;"
            "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V\n"
            "    return-void\n"
            ".end method\n"
        )
        with tempfile.TemporaryDirectory() as tmp:
            smali_path = Path(tmp) / "com/ss/android/ugc/aweme/sidebar/profile/ProfileSidebarPageFragment.smali"
            smali_path.parent.mkdir(parents=True, exist_ok=True)
            smali_path.write_text(sample, encoding="utf-8")

            counts = dexpatch.rewrite_profile_sidebar(tmp)
            self.assertEqual({"ProfileSidebarPageFragment->onViewCreated": 1}, counts)
            updated = smali_path.read_text(encoding="utf-8")
            hook = "invoke-static {p1}, Ldev/tikflow/ProfileSidebarMenu;->attach(Landroid/view/View;)V"
            self.assertIn(hook, updated)
            self.assertLess(
                updated.index("->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V"),
                updated.index(hook),
            )
            # Idempotent second pass
            self.assertEqual({}, dexpatch.rewrite_profile_sidebar(tmp))

    def test_rewrite_offline_mode_expands_options_and_caps(self):
        from pathlib import Path
        import tempfile
        from tikflow import dexpatch

        enum_smali = (
            ".class public final enum LX/0wiM;\n"
            ".super Ljava/lang/Enum;\n\n"
            ".field public static final enum DOWNLOAD_200_VIDEOS:LX/0wiM;\n"
            ".field public static final enum DOWNLOAD_480_VIDEOS:LX/0wiM;\n\n"
            ".method public static constructor <clinit>()V\n"
            '    const-string v0, "DOWNLOAD_200_VIDEOS"\n'
            '    const-string v1, "DOWNLOAD_480_VIDEOS"\n'
            "    return-void\n"
            ".end method\n\n"
            ".method public final getCount()I\n"
            "    .registers 2\n"
            "    iget v0, p0, LX/0wiM;->LL:I\n"
            "    return v0\n"
            ".end method\n\n"
            ".method public final getMinutes()I\n"
            "    .registers 2\n"
            "    iget v0, p0, LX/0wiM;->LLJJIII:I\n"
            "    return v0\n"
            ".end method\n\n"
            ".method public final getSize()I\n"
            "    .registers 2\n"
            "    iget v0, p0, LX/0wiM;->LLJJIJI:I\n"
            "    return v0\n"
            ".end method\n"
        )
        list_smali = (
            ".class public final LX/0wj1;\n"
            ".super Ljava/lang/Object;\n\n"
            ".method public static constructor <clinit>()V\n"
            "    const/16 v0, 0x32\n"
            "    const/16 v1, 0x64\n"
            "    const/16 v2, 0x96\n"
            "    const/16 v3, 0xc8\n"
            "    const/16 v4, 0x3c\n"
            "    const/16 v5, 0x78\n"
            "    const/16 v6, 0xf0\n"
            "    const/16 v7, 0x1e0\n"
            "    return-void\n"
            ".end method\n\n"
            ".method public static LJFF()Ljava/util/List;\n"
            "    .registers 2\n"
            "    sget-object v0, LX/0wj1;->LJFF:Ljava/util/List;\n"
            "    return-object v0\n"
            ".end method\n"
        )
        default_cfg = (
            ".class public final Lcom/ss/android/ugc/aweme/offlinemode/experiment/DefaultOfflineModeConfig;\n"
            ".super Ljava/lang/Object;\n\n"
            ".method public constructor <init>()V\n"
            "    const-wide v1, 0x4004cccccccccccdL\n"
            "    const-wide/high16 v3, 0x4024000000000000L\n"
            "    return-void\n"
            ".end method\n"
        )
        cache_cfg = (
            ".class public final Lcom/ss/android/ugc/aweme/offlinemode/experiment/OfflineCacheStrategyConfig;\n"
            ".super Ljava/lang/Object;\n\n"
            ".method public constructor <init>()V\n"
            "    const-wide/high16 v1, 0x4000000000000000L\n"
            "    return-void\n"
            ".end method\n"
        )
        auto_cfg = (
            ".class public final Lcom/ss/android/ugc/aweme/offlinemode/experiment/AutoAdjustSettings;\n"
            ".super Ljava/lang/Object;\n\n"
            ".method public constructor <init>()V\n"
            "    const/16 v5, 0x3e8\n"
            "    const/16 v12, 0x32\n"
            "    return-void\n"
            ".end method\n"
        )
        list_vm = (
            ".class public final Lcom/ss/android/ugc/aweme/offlinemode/viewmodel/OfflineModeListVM;\n"
            ".super Ljava/lang/Object;\n\n"
            ".method public final limit()I\n"
            "    const/16 v0, 0xc8\n"
            "    return v0\n"
            ".end method\n"
        )

        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp)
            (p / "X").mkdir(parents=True, exist_ok=True)
            (p / "X/0wiM.smali").write_text(enum_smali, encoding="utf-8")
            (p / "X/0wj1.smali").write_text(list_smali, encoding="utf-8")
            for rel, content in (
                (dexpatch.OFFLINE_DEFAULT_CONFIG, default_cfg),
                (dexpatch.OFFLINE_CACHE_CONFIG, cache_cfg),
                (dexpatch.OFFLINE_AUTO_ADJUST, auto_cfg),
                (dexpatch.OFFLINE_LIST_VM, list_vm),
            ):
                target = p / (rel + ".smali")
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(content, encoding="utf-8")

            counts = dexpatch.rewrite_offline_mode(tmp)
            self.assertEqual(
                {
                    "offline mode options enum": 1,
                    "offline mode options list": 1,
                    "offline default config": 1,
                    "offline cache config": 1,
                    "offline auto adjust": 1,
                    "offline list limit": 1,
                },
                counts,
            )
            self.assertIn("OfflineModePatch;->count(Ljava/lang/Enum;)I", (p / "X/0wiM.smali").read_text(encoding="utf-8"))
            self.assertIn("OfflineModePatch;->minutes(Ljava/lang/Enum;)I", (p / "X/0wiM.smali").read_text(encoding="utf-8"))
            self.assertIn("OfflineModePatch;->sizeMb(Ljava/lang/Enum;)I", (p / "X/0wiM.smali").read_text(encoding="utf-8"))
            self.assertIn("OfflineModePatch;->options(Ljava/util/List;)Ljava/util/List;", (p / "X/0wj1.smali").read_text(encoding="utf-8"))
            d_out = (p / (dexpatch.OFFLINE_DEFAULT_CONFIG + ".smali")).read_text(encoding="utf-8")
            self.assertIn("0x3ff0000000000000L", d_out)
            self.assertIn("0x4000000000000000L", d_out)
            c_out = (p / (dexpatch.OFFLINE_CACHE_CONFIG + ".smali")).read_text(encoding="utf-8")
            self.assertIn("0x3ff0000000000000L", c_out)
            a_out = (p / (dexpatch.OFFLINE_AUTO_ADJUST + ".smali")).read_text(encoding="utf-8")
            self.assertIn("const/16 v5, 0x7d0", a_out)
            self.assertIn("const/16 v12, 0xc8", a_out)
            vm_out = (p / (dexpatch.OFFLINE_LIST_VM + ".smali")).read_text(encoding="utf-8")
            self.assertIn("const/16 v0, 0x7d0", vm_out)

    def test_power_saver_hooks_and_ui_wiring(self):
        from pathlib import Path
        from tikflow import dexpatch

        # dexpatch registers PowerSaver haptic, vibrator, sensor & wakelock hooks in MODEL_SOURCES
        for expected in (
            ("Landroid/view/View;", "performHapticFeedback", "(I)Z", "(Landroid/view/View;I)Z", dexpatch.POWER_SAVER),
            ("Landroid/view/View;", "performHapticFeedback", "(II)Z", "(Landroid/view/View;II)Z", dexpatch.POWER_SAVER),
            ("Landroid/os/Vibrator;", "vibrate", "(J)V", "(Landroid/os/Vibrator;J)V", dexpatch.POWER_SAVER),
            ("Landroid/os/Vibrator;", "vibrate", "(Landroid/os/VibrationEffect;)V",
             "(Landroid/os/Vibrator;Landroid/os/VibrationEffect;)V", dexpatch.POWER_SAVER),
            ("Landroid/hardware/SensorManager;", "registerListener",
             "(Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;I)Z",
             "(Landroid/hardware/SensorManager;Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;I)Z",
             dexpatch.POWER_SAVER),
            ("Landroid/os/PowerManager$WakeLock;", ("acquire", "acquireWakeLock"),
             "()V", "(Landroid/os/PowerManager$WakeLock;)V", dexpatch.POWER_SAVER),
            ("Landroid/os/PowerManager$WakeLock;", ("acquire", "acquireWakeLock"),
             "(J)V", "(Landroid/os/PowerManager$WakeLock;J)V", dexpatch.POWER_SAVER),
        ):
            self.assertIn(expected, dexpatch.MODEL_SOURCES)

        root = Path(__file__).resolve().parent.parent / "inject/java/dev/tikflow"
        power_java = (root / "PowerSaver.java").read_text(encoding="utf-8")
        sidebar_java = (root / "ProfileSidebarMenu.java").read_text(encoding="utf-8")
        settings_java = (root / "SettingsActivity.java").read_text(encoding="utf-8")
        flags_java = (root / "Flags.java").read_text(encoding="utf-8")
        brightness_java = (root / "Brightness.java").read_text(encoding="utf-8")

        self.assertIn("EXTRA_OPEN", power_java)
        self.assertIn("applyMaxPowerSaving", power_java)
        self.assertIn("forceFileIoOpt", power_java)
        self.assertIn("registerListener", power_java)
        self.assertIn("acquireWakeLock", power_java)
        self.assertIn("openPowerSettings", sidebar_java)
        self.assertIn("Энергопотребление", sidebar_java)
        self.assertIn("PowerStats.EXTRA_OPEN", sidebar_java)
        pages_java = (JAVA / "SettingsPages.java").read_text(encoding="utf-8")
        self.assertIn("POWER_PAGE = 95", settings_java)
        self.assertIn("SettingsPages.power(this)", settings_java)
        self.assertIn("powerToggleRow(", pages_java)
        self.assertIn('Local.of("Оптимизация")', settings_java)
        self.assertNotIn("Экран и OLED", settings_java)
        self.assertNotIn("Всегда активно в TikFlow", settings_java)
        self.assertIn("PowerSaver.isDisableMl()", flags_java)
        self.assertIn("PowerSaver.isDisableSr()", flags_java)
        self.assertIn("PowerSaver.isForceHwDecode()", flags_java)
        self.assertIn("PowerSaver.isDisableSwCodec()", flags_java)
        self.assertIn("PowerSaver.isGpuRenderOpt()", flags_java)
        self.assertIn("PowerSaver.isCpuCodecReuse()", flags_java)
        self.assertIn("PowerSaver.isDisablePrerender()", flags_java)
        self.assertIn("PowerSaver.isNetworkOpt()", flags_java)
        self.assertIn("PowerSaver.isDisableP2p()", flags_java)
        self.assertIn("PowerSaver.isDisablePreload()", flags_java)
        self.assertIn("PowerSaver.isDataSaver()", flags_java)
        self.assertIn("PowerSaver.isDisableTelemetry()", flags_java)
        self.assertNotIn("isEcoBrightness", brightness_java)

    def test_disable_bloat_components_and_player_power_hooks(self):
        from pathlib import Path
        import tempfile
        import zipfile
        from tikflow import dexpatch, manifest as manifest_module
        from tikflow.axml import Axml

        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "com/ss/android/ugc/aweme/video/simplayer/PlayerConfigImpl.smali"
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(
                ".class public Lcom/ss/android/ugc/aweme/video/simplayer/PlayerConfigImpl;\n"
                ".super Ljava/lang/Object;\n\n"
                ".method public isPlayerPreferchCaption()Z\n"
                "    .registers 2\n"
                "    const/4 v0, 0x1\n"
                "    return v0\n"
                ".end method\n\n"
                ".method public isPlayerPreferchTtsAudio()Z\n"
                "    .registers 2\n"
                "    const/4 v0, 0x1\n"
                "    return v0\n"
                ".end method\n\n"
                ".method public bridge synthetic perfEventEnabled()Z\n"
                "    .registers 2\n"
                "    const/4 v0, 0x1\n"
                "    return v0\n"
                ".end method\n\n"
                ".method public bridge synthetic perfEventEnabledInPlayRequest()Z\n"
                "    .registers 2\n"
                "    const/4 v0, 0x1\n"
                "    return v0\n"
                ".end method\n\n"
                ".method public bridge synthetic enableFileIoOpt(Ljava/lang/String;)Z\n"
                "    .registers 2\n"
                "    const/4 v0, 0x0\n"
                "    return v0\n"
                ".end method\n",
                encoding="utf-8",
            )
            counts = dexpatch.rewrite_player_power_hooks(tmp)
            self.assertEqual(
                {
                    "player caption prefetch": 1,
                    "player tts prefetch": 1,
                    "player perf events": 1,
                    "player play perf events": 1,
                    "player file io opt": 1,
                },
                counts,
            )
            out = p.read_text(encoding="utf-8")
            self.assertIn("PowerSaver;->blockPrefetch()Z", out)
            self.assertIn("PowerSaver;->blockPerfEvents()Z", out)
            self.assertIn("PowerSaver;->forceFileIoOpt()Z", out)
            # idempotent
            self.assertEqual(counts, dexpatch.rewrite_player_power_hooks(tmp))

        apk_path = Path("/home/art3x3/Загрузки/tiktok-47-2-41.apk")
        if apk_path.exists():
            with zipfile.ZipFile(apk_path) as z:
                axml = Axml.parse(z.read("AndroidManifest.xml"))
            disabled = manifest_module.disable_bloat_components(axml)
            self.assertGreaterEqual(len(disabled), 8)
            reparsed = Axml.parse(axml.build())
            for tag in ("service", "receiver"):
                for node in reparsed.elements(tag):
                    name = reparsed.attr_string(node, "name")
                    if name in manifest_module.BLOAT_COMPONENTS:
                        attr = reparsed.attr(node, "enabled")
                        self.assertIsNotNone(attr)
                        self.assertEqual(0, attr.data)

    def test_rewrite_offline_comments_and_extra_sheet(self):
        from pathlib import Path
        import tempfile
        from tikflow import dexpatch

        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp)
            sheet = p / "com/ss/android/ugc/aweme/offlinemode/ui/sheet/OfflineModeSheetPageAssem.smali"
            sheet.parent.mkdir(parents=True, exist_ok=True)
            sheet.write_text(
                ".class public final Lcom/ss/android/ugc/aweme/offlinemode/ui/sheet/OfflineModeSheetPageAssem;\n"
                ".super Lcom/bytedance/assem/arch/core/UIAssem;\n\n"
                ".method public final onViewCreated(Landroid/view/View;)V\n"
                "    .registers 2\n"
                "    invoke-super {p0, p1}, Lcom/bytedance/assem/arch/core/UIAssem;->onViewCreated(Landroid/view/View;)V\n"
                "    return-void\n"
                ".end method\n",
                encoding="utf-8",
            )

            dispatcher = p / "X/0wk3.smali"
            dispatcher.parent.mkdir(parents=True, exist_ok=True)
            dispatcher.write_text(
                ".class public final LX/0wk3;\n"
                ".super Ljava/lang/Object;\n\n"
                ".method public static LIZ(Lcom/ss/android/ugc/aweme/feed/model/Aweme;Ljava/lang/String;)V\n"
                "    .registers 3\n"
                "    invoke-interface {v0, p0, p1}, Lcom/ss/android/ugc/aweme/offlinemode/repo/IOfflineCacheLifecycleListener;->LIZIZ(Lcom/ss/android/ugc/aweme/feed/model/Aweme;Ljava/lang/String;)V\n"
                "    return-void\n"
                ".end method\n",
                encoding="utf-8",
            )

            content = p / "com/ss/android/ugc/aweme/offlinemode/ui/OfflineModeContentComponent.smali"
            content.parent.mkdir(parents=True, exist_ok=True)
            content.write_text(
                ".class public final Lcom/ss/android/ugc/aweme/offlinemode/ui/OfflineModeContentComponent;\n"
                ".super Ljava/lang/Object;\n\n"
                ".method public final onParentViewCreated()V\n"
                "    .registers 2\n"
                "    return-void\n"
                ".end method\n\n"
                ".method public final onDestroy()V\n"
                "    .registers 2\n"
                "    return-void\n"
                ".end method\n",
                encoding="utf-8",
            )

            capi = p / "com/ss/android/ugc/aweme/comment/commentlist/api/CommentApi.smali"
            capi.parent.mkdir(parents=True, exist_ok=True)
            capi.write_text(
                ".class public final Lcom/ss/android/ugc/aweme/comment/commentlist/api/CommentApi;\n"
                ".super Ljava/lang/Object;\n\n"
                ".method public static LIZIZ(Ljava/lang/String;Ljava/lang/String;I)LX/0Vgo;\n"
                "    .registers 20\n"
                "    const/4 v0, 0x0\n"
                "    return-object v0\n"
                ".end method\n",
                encoding="utf-8",
            )

            capi_v2 = p / "com/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2.smali"
            capi_v2.parent.mkdir(parents=True, exist_ok=True)
            capi_v2.write_text(
                ".class public final Lcom/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2;\n"
                ".super Ljava/lang/Object;\n\n"
                ".method public fetchCommentListV2(Ljava/lang/String;JI)LX/19ZK;\n"
                "    .registers 96\n"
                "    .param p1    # Ljava/lang/String;\n"
                "        .annotation runtime LX/1Bug;\n"
                '            value = "aweme_id"\n'
                "        .end annotation\n"
                "    .end param\n"
                "    const/4 v0, 0x0\n"
                "    return-object v0\n"
                ".end method\n",
                encoding="utf-8",
            )

            capi_v2_split = p / "com/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2SplitJson.smali"
            capi_v2_split.write_text(
                capi_v2.read_text(encoding="utf-8").replace("CommentApiV2;", "CommentApiV2SplitJson;"),
                encoding="utf-8",
            )

            counts = dexpatch.rewrite_offline_comments(tmp)
            self.assertEqual(
                {
                    "offline extra sheet": 1,
                    "offline comments cached": 1,
                    "offline content lifecycle": 2,
                    "offline comments playback": 1,
                    "offline comments v2 playback": 2,
                },
                counts,
            )
            self.assertIn("OfflineExtraSheet;->attach(Ljava/lang/Object;Landroid/view/View;)V", sheet.read_text(encoding="utf-8"))
            self.assertIn("OfflineComments;->cached(Ljava/lang/Object;Ljava/lang/String;)V", dispatcher.read_text(encoding="utf-8"))
            c_txt = content.read_text(encoding="utf-8")
            self.assertIn("OfflineComments;->content(Ljava/lang/Object;)V", c_txt)
            self.assertIn("OfflineComments;->closed(Ljava/lang/Object;)V", c_txt)
            self.assertIn("invoke-static/range {p0 .. p0}, Ldev/tikflow/OfflineComments;->nativeTask(Ljava/lang/String;)Ljava/lang/Object;", capi.read_text(encoding="utf-8"))
            v2_txt = capi_v2.read_text(encoding="utf-8")
            self.assertIn("invoke-static/range {p1 .. p1}, Ldev/tikflow/OfflineComments;->nativeObservable(Ljava/lang/String;)Ljava/lang/Object;", v2_txt)
            self.assertIn("check-cast v0, LX/19ZK;", v2_txt)
            self.assertIn("nativeObservable(Ljava/lang/String;)Ljava/lang/Object;", capi_v2_split.read_text(encoding="utf-8"))
            # idempotent
            self.assertEqual(counts, dexpatch.rewrite_offline_comments(tmp))

        root = Path(__file__).resolve().parent.parent / "inject/java/dev/tikflow"
        oc = (root / "OfflineComments.java").read_text(encoding="utf-8")
        oes = (root / "OfflineExtraSheet.java").read_text(encoding="utf-8")
        self.assertIn("offline_mode_feed_pb", oc)
        self.assertIn("OPTIMAL_COUNT = 25", oc)
        self.assertIn("backfillCachedVideos", oc)
        self.assertIn("videoProgress", oc)
        self.assertIn("dbStats", oc)
        self.assertIn("Дополнительно", oes)
        self.assertIn("Сброс", oes)
        self.assertIn("Md3Slider", oes)
        self.assertIn("Прогресс просмотра", oes)

    def test_bloat_removal_plugins_tutorial_footers_live_and_shop(self):
        from pathlib import Path
        import zipfile
        from tikflow import manifest as manifest_module
        from tikflow.axml import Axml

        repo = Path(__file__).resolve().parent.parent
        java_root = repo / "inject/java/dev/tikflow"
        settings_java = (java_root / "SettingsActivity.java").read_text(encoding="utf-8")
        provider_java = (java_root / "TikFlowProvider.java").read_text(encoding="utf-8")
        flags_java = (java_root / "Flags.java").read_text(encoding="utf-8")
        feed_java = (java_root / "Feed.java").read_text(encoding="utf-8")
        build_py = (repo / "tikflow/build.py").read_text(encoding="utf-8")

        self.assertNotIn("column.addView(versions())", settings_java)
        self.assertNotIn('Local.of("Обучение")', settings_java)
        self.assertNotIn('new Shelf(6, "plugins"', settings_java)
        self.assertNotIn("Plugins.startAll", provider_java)
        self.assertNotIn("PluginOpenActivity", build_py)
        self.assertNotIn("PluginEditorActivity", build_py)
        self.assertIn("liblyrax_plugin.so", build_py)
        self.assertIn("libdex_df_pipo_bnpl.so", build_py)

        self.assertIn("disable_livesdk", flags_java)
        self.assertIn("ecom_enable", flags_java)
        self.assertIn("mall_tab_exist", flags_java)
        self.assertIn("KEY_LIVE.equals(key)", feed_java)

        apk_path = Path("/home/art3x3/Загрузки/tiktok-47-2-41.apk")
        if apk_path.exists():
            with zipfile.ZipFile(apk_path) as z:
                axml = Axml.parse(z.read("AndroidManifest.xml"))
            disabled = manifest_module.disable_bloat_components(axml)
            self.assertTrue(any("livesdk" in name.lower() for name in disabled))
            self.assertTrue(any("ecommerce" in name.lower() or "pipo" in name.lower() for name in disabled))

    def test_power_stats_dashboard_and_mediacodec_hooks(self):
        from pathlib import Path
        from tikflow import dexpatch

        for removed_method in ("createByCodecName", "createDecoderByType"):
            self.assertFalse(
                any(entry[1] == removed_method for entry in dexpatch.MODEL_STATICS),
                removed_method,
            )

        root = Path(__file__).resolve().parent.parent / "inject/java/dev/tikflow"
        ps = (root / "PowerStats.java").read_text(encoding="utf-8")
        pc = (root / "PowerChartView.java").read_text(encoding="utf-8")
        sr = (root / "SettingsRow.java").read_text(encoding="utf-8")
        pt = (root / "PlayerTools.java").read_text(encoding="utf-8")
        sb = (root / "ProfileSidebarMenu.java").read_text(encoding="utf-8")
        sa = (root / "SettingsActivity.java").read_text(encoding="utf-8")

        self.assertIn("BATTERY_PROPERTY_CURRENT_NOW", ps)
        self.assertIn("BATTERY_PROPERTY_CURRENT_AVERAGE", ps)
        self.assertIn("TrafficStats.getUidRxBytes", ps)
        self.assertIn("rolloverIfNewDayLocked", ps)
        self.assertIn("toJson", ps)
        self.assertNotIn("EXTRA_TEMPERATURE", ps)
        self.assertNotIn("c2.qti.", ps)
        self.assertNotIn("ms120Hz", ps)
        self.assertNotIn("bottleneckSummary", ps)
        self.assertNotIn("bg_sec", ps)
        self.assertIn("onDraw(Canvas canvas)", pc)
        self.assertIn("onTouchEvent(MotionEvent event)", pc)
        self.assertIn("OnBarSelected", pc)
        self.assertIn("PowerStats.onActivityStarted", sr)
        self.assertIn("PowerStats.onActivityStopped", sr)
        self.assertIn("PowerStats.onVideoPlayed", pt)
        self.assertIn("Энергопотребление", sb)
        self.assertIn("PowerStats.EXTRA_OPEN", sb)
        pages_java = (Path(__file__).resolve().parent.parent / "inject/java/dev/tikflow/SettingsPages.java").read_text(encoding="utf-8")
        self.assertIn("ENERGY_PAGE = 94", sa)
        self.assertIn("SettingsPages.energyStats(this)", sa)
        self.assertNotIn("Аппаратный декодер", sa)
        self.assertNotIn("Частота экрана", sa)
        self.assertNotIn("Температура", sa)
        self.assertIn("Настройки оптимизации", pages_java)
        self.assertIn("JSON-отчёт", pages_java)

    def test_settings_menu_filter_footer_and_manifest_cleanup(self):
        import tempfile
        import zipfile
        from pathlib import Path
        from tikflow import dexpatch, manifest as manifest_module
        from tikflow.axml import Axml

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "Filter.smali").write_text(
                """.class public final LX/17vQ;
.super Ljava/lang/Object;

.method public static final LIZ(Ljava/util/List;)Ljava/util/List;
    .registers 8
    invoke-static {}, Lcom/ss/android/ugc/aweme/compliance/api/ComplianceServiceProvider;->LJJII()Lcom/ss/android/ugc/aweme/compliance/api/services/settings/IComplianceSettingsService;
    move-result-object v0
    invoke-interface {v0}, Lcom/ss/android/ugc/aweme/compliance/api/services/settings/IComplianceSettingsService;->LJI()Ljava/util/List;
    new-instance v5, Ljava/util/ArrayList;
    invoke-interface {v2}, LX/17vP;->getTag()Ljava/lang/String;
    return-object v5
.end method
""",
                encoding="utf-8",
            )
            (root / "Footer.smali").write_text(
                """.class public final LX/0Lsv;
.super Ljava/lang/Object;

.method public static final LIZIZ(LX/0Lst;LX/0Lx7;I)V
    .registers 12
    const-string v4, "Hook Version Code: "
    const-string v5, "\\nVmsdkAndroid: 4.2.2-tt\\n"
    const v7, 0x7f117269
    invoke-virtual {v4, v7}, Landroid/content/Context;->getString(I)Ljava/lang/String;
    move-result-object v4
    invoke-virtual {v5}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
    move-result-object v4
    check-cast v4, Ljava/lang/String;
    return-void
.end method
""",
                encoding="utf-8",
            )

            counts = dexpatch.rewrite_settings_menu(tmp)
            self.assertEqual(counts.get("SettingsMenu->filter"), 1)
            self.assertEqual(counts.get("SettingsMenu->footer"), 1)

            filter_text = (root / "Filter.smali").read_text(encoding="utf-8")
            self.assertIn("invoke-static {v5}, Ldev/tikflow/SettingsFilter;->filter(Ljava/util/List;)Ljava/util/List;", filter_text)
            self.assertIn("move-result-object v5", filter_text)

            footer_text = (root / "Footer.smali").read_text(encoding="utf-8")
            self.assertIn('const-string v4, "TikFlow Art3x3 2026"', footer_text)

            # Idempotent on second pass
            self.assertEqual(dexpatch.rewrite_settings_menu(tmp), {})

        apk_path = Path("/home/art3x3/Загрузки/tiktok-47-2-41.apk")
        if apk_path.exists():
            with zipfile.ZipFile(apk_path) as z:
                axml = Axml.parse(z.read("AndroidManifest.xml"))
            disabled = manifest_module.disable_bloat_components(axml)
            self.assertIn("com.ss.android.ugc.aweme.setting.ui.AdSettingsActivity", disabled)
            self.assertIn("com.ss.android.ugc.aweme.livewallpaper.AmeLiveWallpaper", disabled)
            self.assertNotIn("com.google.android.datatransport.runtime.scheduling.jobscheduling.JobInfoSchedulerService", disabled)
            self.assertNotIn("com.ss.android.ugc.aweme.lifecycle.task.KeepWarmJobService", disabled)
            for node in axml.elements("service"):
                if axml.attr_string(node, "permission") == "android.permission.BIND_JOB_SERVICE":
                    attr = axml.attr(node, "enabled")
                    self.assertTrue(attr is None or attr.data != 0, axml.attr_string(node, "name"))
            self.assertIn("com.bytedance.apm6.traffic.TrafficTransportService", disabled)
            self.assertIn("com.appsflyer.SingleInstallBroadcastReceiver", disabled)
            self.assertIn("com.byted.cast.capture.NotifyServer.ProjectionService", disabled)
            self.assertIn("com.ss.android.ugc.aweme.core.SmallAppWidgetProvider", disabled)

        repo = Path(__file__).resolve().parent.parent
        settings_filter_java = (repo / "inject/java/dev/tikflow/SettingsFilter.java").read_text(encoding="utf-8")
        build_py = (repo / "tikflow/build.py").read_text(encoding="utf-8")
        for key in ("my_wallet", "order_center", "my_qr_code", "tiktok_plus_benefits", "referral_invite_friends", "check_update"):
            self.assertIn(key, settings_filter_java)
        for kept in ('"support"', '"feedback_and_help"', '"SUPPORT"', '"FEEDBACK"'):
            self.assertNotIn(kept, settings_filter_java)
        self.assertIn("assets/microblink/blinkcard/", build_py)
        self.assertIn("assets/strings#lang_ru/", build_py)

    def test_ads_consent_skip_dark_default_and_oled_plus(self):
        import tempfile
        from pathlib import Path
        from tikflow import dexpatch

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            target = root / (dexpatch.COMPLIANCE_SERVICE_IMPL + ".smali")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(
                """.class public final Lcom/bytedance/ies/ugc/aweme/commercialize/compliance/service/ComplianceServiceImpl;
.super Ljava/lang/Object;

.method public final LJJIIZI(LX/1AUi;LX/0lyZ;)V
    .registers 11

    .prologue
    const-string v9, "PersonalizationAdPromptSheet"
    const-string v6, "display_equally_balanced_pa_prompt"
    return-void
.end method
""",
                encoding="utf-8",
            )
            counts = dexpatch.rewrite_ads_consent_popup(tmp)
            self.assertEqual(counts, {"ComplianceService->skipAdsConsent": 1})
            patched = target.read_text(encoding="utf-8")
            self.assertIn("invoke-virtual {p2}, LX/0lyZ;->LIZ()V", patched)
            self.assertIn(":cond_skip_pa_done", patched)
            self.assertEqual(dexpatch.rewrite_ads_consent_popup(tmp), {})

        repo = Path(__file__).resolve().parent.parent
        java_root = repo / "inject/java/dev/tikflow"
        provider_java = (java_root / "TikFlowProvider.java").read_text(encoding="utf-8")
        navbar_java = (java_root / "NavBar.java").read_text(encoding="utf-8")

        self.assertIn('"sp_dark_mode"', provider_java)
        self.assertIn('"dark_mode", 2', provider_java)
        self.assertIn("prefs.getBoolean(KEY, false)", navbar_java)
        self.assertIn("OledPlusDrawable", navbar_java)

        themes_java = (java_root / "Themes.java").read_text(encoding="utf-8")
        accent_java = (java_root / "Accent.java").read_text(encoding="utf-8")
        self.assertIn("flag(KEY_AMOLED, true)", themes_java)
        self.assertIn("flag(KEY_MATERIAL, false)", themes_java)
        self.assertIn("p.getInt(KEY_PRESET, 0)", themes_java)
        self.assertIn("prefs.getBoolean(KEY_MATERIAL, false)", accent_java)


if __name__ == "__main__":
    unittest.main()
