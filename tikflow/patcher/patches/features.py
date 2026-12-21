"""Feature-specific Smali rewriters using safe Smali IR primitives."""

from __future__ import annotations

import os
import re
from typing import Dict, List, Tuple

from ..smali_ir import ensure_locals, invoke_static_stmt, method_insert_index, parse_param_regs
from .constants import (
    APP_UPDATE_SERVICE,
    AUTHORIZE_ACTIVITY,
    BETA_APP_TASK,
    CARD_CELL,
    COMMENT_API,
    COMMENT_API_V2,
    COMMENT_API_V2_SPLIT,
    COMPLIANCE_SERVICE_IMPL,
    CORNERS,
    FLAGS,
    LITE_MENU,
    LITE_NET,
    LOADING,
    OFFLINE_AUTO_ADJUST,
    OFFLINE_CACHE_CONFIG,
    OFFLINE_CACHE_LISTENER,
    OFFLINE_COMMENTS,
    OFFLINE_CONTENT,
    OFFLINE_DEFAULT_CONFIG,
    OFFLINE_EXTRA_SHEET,
    OFFLINE_LIST_VM,
    OFFLINE_PATCH,
    OFFLINE_SHEET_ASSEM,
    PLAY_APP_UPDATE_IMPL,
    PLAYER_CONFIG,
    POWER_SAVER,
    PROFILE_SIDEBAR_FRAGMENT,
    SETTINGS_FILTER,
)
from .tables import BRIGHTNESS, FORCED_FALSE, HDR_LABEL, HDR_QUESTION

FLAG_READER = "LX/09tK;"
FLAG_ANSWERS = {
    "Z": ("forcedBoolean", "Ljava/lang/Boolean;", "booleanValue()Z", ""),
    "I": ("forcedInt", "Ljava/lang/Integer;", "intValue()I", ""),
    "J": ("forcedLong", "Ljava/lang/Long;", "longValue()J", "-wide"),
    "F": ("forcedFloat", "Ljava/lang/Float;", "floatValue()F", ""),
    "D": ("forcedDouble", "Ljava/lang/Double;", "doubleValue()D", "-wide"),
    "Ljava/lang/String;": ("forcedString", "Ljava/lang/String;", None, "-object"),
}
FLAG_LABEL = "native flag reader"

PLAYER_PREFETCH_QUESTION = "%s->blockPrefetch()Z" % POWER_SAVER
PLAYER_PERF_QUESTION = "%s->blockPerfEvents()Z" % POWER_SAVER
PLAYER_FILE_IO_QUESTION = "%s->forceFileIoOpt()Z" % POWER_SAVER

LITE_MENU_LABEL = "native menu row"
LITE_MENU_SHEET = '"MoreActionDialog"'
LITE_MENU_ROW = re.compile(
    r"    new-instance (?P<row>[vp]\d+), (?P<kind>L[^;]+;)\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-direct \{(?P=row)\}, (?P=kind)-><init>\(\)V\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    const [vp]\d+, (?P<icon>0x[0-9a-f]+)\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-virtual \{(?P=row), [vp]\d+\}, (?P<pictured>L[^;]+;->\w+\(I\)V)\n"
    r"(?P<between>.*?)"
    r"    iput-object [vp]\d+, (?P=row), (?P<titled>L[^;]+;->\w+:Ljava/lang/String;)\n"
    r"(?P<after>.*?)"
    r"    invoke-virtual \{(?P=row), [vp]\d+\}, (?P<tapped>L[^;]+;->\w+\(Lkotlin/jvm/functions/Function1;\)V)\n",
    re.S,
)
LITE_MENU_LIST = re.compile(
    r"    new-instance (?P<list>v\d+), Ljava/util/ArrayList;\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-direct \{(?P=list)\}, Ljava/util/ArrayList;-><init>\(\)V\n"
)

LITE_NET_LABEL = "native request drop"
LITE_NET_ASK = "%s->drops()Z" % LITE_NET
LITE_NET_DROP = re.compile(
    r"(?P<wipe>    const-string (?P<held>v\d+), \"\"\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-virtual \{[vp]\d+, [vp]\d+, (?P=held)\}, Ljava/util/ArrayList;->set\(ILjava/lang/Object;\)Ljava/lang/Object;\n"
    r"(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    sget-object (?P=held), (?P<kind>L[^;]+;)->DISPATCH_DROP:(?P=kind)\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    return-object (?P=held)\n)"
)

SPEED_TOUCH_CLASS = "LY/ATListenerS452S0100000_16;"
SPEED_EDGE_CLASS = "LX/16wu;"
SPEED_EDGE_METHOD = ".method public final onTouch(Landroid/view/View;Landroid/view/MotionEvent;)Z"
SPEED_TOUCH_METHOD = (
    ".method public static final onTouch$8(LY/ATListenerS452S0100000_16;"
    "Landroid/view/View;Landroid/view/MotionEvent;)Z"
)
SPEED_TOUCH_TARGET = (
    "Ldev/tikflow/SpeedGesture;->onTouch(Ljava/lang/Object;"
    "Landroid/view/View;Landroid/view/MotionEvent;)Z"
)
SPEED_TOUCH_HOOK = (
    "    invoke-static {p0, p1, p2}, %s\n"
    "    move-result v0\n"
    "    if-eqz v0, :tikflow_speed_touch_continue\n"
    "    const/4 v0, 0x1\n"
    "    return v0\n"
    ":tikflow_speed_touch_continue\n"
) % SPEED_TOUCH_TARGET

LOADING_DRAW = re.compile(
    r"\.method public (?:final )?onDraw\(Landroid/graphics/Canvas;\)V\n"
    r"[ \t]*\.registers (\d+)\n(?:[ \t]*\n)*(?:[ \t]*\.prologue\n)?"
)
LOADING_HOOK = (
    "    invoke-static/range {p0 .. p1}, %s->draw(Landroid/view/View;Landroid/graphics/Canvas;)Z\n\n"
    "    move-result v0\n\n"
    "    if-eqz v0, :tikflow_loading_native\n\n"
    "    return-void\n\n"
    "    :tikflow_loading_native\n"
) % LOADING

CARD_HOOK = "    invoke-static/range {p0 .. p0}, %s->cell(Landroid/view/View;)V\n\n" % CORNERS

RECALL_UPDATER = "LX/0RdK;"
RECALL_CALL = re.compile(
    r"invoke-interface \{([^}]*)\}, LX/0RiV;->LLJJIJI\(LX/0RoP;Ljava/lang/String;Lkotlin/jvm/internal/AwS5S0201100_11;\)V"
)
RECALL_TARGET = "Ldev/tikflow/Recalled;->arrived(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)V"
RECALL_LABEL = "native recall"

SETTINGS_FOOTER_TEXT = "TikFlow Art3x3 2026"

CLIP_CALL = re.compile(
    r"invoke-virtual(/range)? (\{[^}]*\}), Landroid/content/ClipboardManager;->setPrimaryClip\(Landroid/content/ClipData;\)V"
)
CLIP_HOOK = r"invoke-static\1 \2, Ldev/tikflow/ShareLinks;->setPrimaryClip(Landroid/content/ClipboardManager;Landroid/content/ClipData;)V"


def _parameters(descriptor: str) -> List[str]:
    out = []
    at = 0
    while at < len(descriptor):
        start = at
        while descriptor[at] == "[":
            at += 1
        at = descriptor.index(";", at) + 1 if descriptor[at] == "L" else at + 1
        out.append(descriptor[start:at])
    return out


def _insert_prologue(body: str, snippet_lines: List[str]) -> str:
    rows = body.splitlines(keepends=True)
    # Prepend a synthetic header line so method_insert_index skips directives uniformly.
    synthetic = [".method dummy()V\n"] + rows
    at = method_insert_index(synthetic)
    if at is None:
        at = len(synthetic)
    idx = at - 1
    rows[idx:idx] = snippet_lines
    return "".join(rows)


def apply_flag_reader(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if not re.fullmatch(r"09tK(?:\.\d+)?\.smali", os.path.basename(rel_path)):
        return text, counts
    if not text.startswith(".class") or FLAG_READER not in text.split("\n", 1)[0]:
        return text, counts

    def ask(match):
        head, descriptor, returned, registers, body = match.groups()
        answer = FLAG_ANSWERS.get(returned)
        types = _parameters(descriptor)
        if (
            returned == "Ljava/lang/Object;"
            and types[:1] == ["Ljava/lang/Class;"]
            and "Ljava/lang/String;" in types
            and " static " not in head
        ):
            if FLAGS + "->forcedObject" in body:
                counts[FLAG_LABEL] = counts.get(FLAG_LABEL, 0) + 1
                return match.group(0)
            key = 1 + sum(2 if k in ("J", "D") else 1 for k in types[: types.index("Ljava/lang/String;")])
            taken = 1 + sum(2 if k in ("J", "D") else 1 for k in types)
            if int(registers) - taken < 2:
                return match.group(0)
            lines = [
                "    move-object/from16 v0, p1\n\n",
                "    move-object/from16 v1, p%d\n\n" % key,
                "    invoke-static {v0, v1}, %s->forcedObject(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;\n\n" % FLAGS,
                "    move-result-object v0\n\n",
                "    if-eqz v0, :tikflow_flag\n\n",
                "    return-object v0\n\n",
                "    :tikflow_flag\n",
            ]
            counts[FLAG_LABEL] = counts.get(FLAG_LABEL, 0) + 1
            return "%s(%s)%s\n    .registers %s\n%s" % (head, descriptor, returned, registers, _insert_prologue(body, lines))

        if answer is None or "Ljava/lang/String;" not in types or " static " in head:
            return match.group(0)
        if FLAGS + "->forced" in body:
            counts[FLAG_LABEL] = counts.get(FLAG_LABEL, 0) + 1
            return match.group(0)
        key = 1 + sum(2 if k in ("J", "D") else 1 for k in types[: types.index("Ljava/lang/String;")])
        taken = 1 + sum(2 if k in ("J", "D") else 1 for k in types)
        if int(registers) - taken < 2:
            raise RuntimeError("TikTok's experiment reader has no register to spare in %s" % head)
        method, boxed, unbox, wide = answer
        lines = [
            "    invoke-static/range {p%d .. p%d}, %s->%s(Ljava/lang/String;)%s\n\n" % (key, key, FLAGS, method, boxed),
            "    move-result-object v0\n\n",
            "    if-eqz v0, :tikflow_flag\n\n",
        ]
        if unbox:
            lines += [
                "    invoke-virtual {v0}, %s->%s\n\n" % (boxed, unbox),
                "    move-result%s v0\n\n" % wide,
            ]
        lines += ["    return%s v0\n\n" % wide, "    :tikflow_flag\n"]
        counts[FLAG_LABEL] = counts.get(FLAG_LABEL, 0) + 1
        if "\n    .prologue\n" in body:
            new_body = body.replace("\n    .prologue\n", "\n    .prologue\n" + "".join(lines) + "\n", 1)
        else:
            new_body = _insert_prologue(body, lines)
        return "%s(%s)%s\n    .registers %s\n%s" % (head, descriptor, returned, registers, new_body)

    changed = re.sub(
        r"(?ms)^(\.method [^\n(]*)\(([^)\n]*)\)(\S+)\n    \.registers (\d+)\n(.*?^\.end method)",
        ask,
        text,
    )
    return changed, counts


def apply_player_config(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if PLAYER_CONFIG not in text.split("\n", 1)[0]:
        return text, counts

    match = re.search(r"(?ms)^\.method public isForceHdrOff\(\)Z\n    \.registers (\d+)\n(.*?)^\.end method", text)
    if match is not None:
        counts[HDR_LABEL] = 1
        if HDR_QUESTION not in match.group(2):
            if int(match.group(1)) < 2:
                raise RuntimeError("TikTok's HDR switch has no register to spare")
            snippet_text = (
                "    invoke-static {}, %s\n\n    move-result v0\n\n    if-eqz v0, :tikflow_hdr\n\n"
                "    const/4 v0, 0x1\n\n    return v0\n\n    :tikflow_hdr\n\n" % HDR_QUESTION
            )
            body = match.group(2)
            if "\n    .prologue\n" in body:
                new_body = body.replace("\n    .prologue\n", "\n    .prologue\n" + snippet_text, 1)
            else:
                new_body = _insert_prologue(body, [snippet_text])
            text = text[: match.start(2)] + new_body + text[match.end(2) :]

    hooks = (
        ("isPlayerPreferchCaption", r"\(\)Z", PLAYER_PREFETCH_QUESTION, "player caption prefetch", ":tikflow_pc_cap", "0x0"),
        ("isPlayerPreferchTtsAudio", r"\(\)Z", PLAYER_PREFETCH_QUESTION, "player tts prefetch", ":tikflow_pc_tts", "0x0"),
        ("perfEventEnabled", r"\(\)Z", PLAYER_PERF_QUESTION, "player perf events", ":tikflow_pc_perf", "0x0"),
        ("perfEventEnabledInPlayRequest", r"\(\)Z", PLAYER_PERF_QUESTION, "player play perf events", ":tikflow_pc_play_perf", "0x0"),
        ("enableFileIoOpt", r"\(Ljava/lang/String;\)Z", PLAYER_FILE_IO_QUESTION, "player file io opt", ":tikflow_pc_io", "0x1"),
    )
    for method_name, sig_re, question, label, lbl, ret_val in hooks:
        rx = re.compile(
            r"(?ms)^(\.method public (?:bridge synthetic )?"
            + re.escape(method_name)
            + sig_re
            + r")\n    \.registers (\d+)\n(.*?)(^\.end method)"
        )
        m = rx.search(text)
        if m is None:
            continue
        param_regs = parse_param_regs(m.group(1), is_static=False)
        regs = int(m.group(2))
        if regs - param_regs < 1:
            block = ensure_locals(m.group(0).splitlines(keepends=True), 1, param_regs)
            # Re-parse with bumped registers
            text = text[: m.start()] + "".join(block) + text[m.end() :]
            m = rx.search(text)
            if m is None:
                continue
        counts[label] = 1
        if question in m.group(3):
            continue
        snippet = [
            "    invoke-static {}, %s\n\n    move-result v0\n\n    if-eqz v0, %s\n\n"
            "    const/4 v0, %s\n\n    return v0\n\n    %s\n" % (question, lbl, ret_val, lbl)
        ]
        text = text[: m.start(3)] + _insert_prologue(m.group(3), snippet) + text[m.end(3) :]

    return text, counts


def apply_lite_menu(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if LITE_MENU_SHEET not in text:
        return text, counts
    at = text.find(LITE_MENU_SHEET)
    start = text.rfind("\n.method ", 0, at)
    end = text.find("\n.end method", at)
    if start < 0 or end < 0:
        return text, counts
    body = text[start:end]
    if LITE_MENU in body:
        counts[LITE_MENU_LABEL] = 1
        return text, counts
    made = LITE_MENU_LIST.search(body)
    rows = [
        row
        for row in LITE_MENU_ROW.finditer(body)
        if len(row.group("between")) < 600 and len(row.group("after")) < 600
    ]
    if not made or not rows or made.start() > rows[0].start():
        return text, counts
    row = rows[-1]
    if made.group("list") in ("v0", "v1") or body.find("move-result", 0, made.start()) >= 0:
        return text, counts
    ours = (
        "\n    new-instance v0, {kind}\n\n"
        "    invoke-direct {{v0}}, {kind}-><init>()V\n\n"
        "    const v1, {icon}\n\n"
        "    invoke-virtual {{v0, v1}}, {pictured}\n\n"
        "    invoke-static {{}}, {mod}->title()Ljava/lang/String;\n\n"
        "    move-result-object v1\n\n"
        "    iput-object v1, v0, {titled}\n\n"
        "    invoke-static {{}}, {mod}->tapped()Ljava/lang/Object;\n\n"
        "    move-result-object v1\n\n"
        "    check-cast v1, Lkotlin/jvm/functions/Function1;\n\n"
        "    invoke-virtual {{v0, v1}}, {tapped}\n\n"
        "    invoke-virtual {{{list}, v0}}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n"
    ).format(
        kind=row.group("kind"),
        icon=row.group("icon"),
        pictured=row.group("pictured"),
        titled=row.group("titled"),
        tapped=row.group("tapped"),
        mod=LITE_MENU,
        list=made.group("list"),
    )
    body = body[: made.end()] + ours + body[made.end() :]
    counts[LITE_MENU_LABEL] = 1
    return text[:start] + body + text[end:], counts


def apply_lite_drops(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if "DISPATCH_DROP" not in text:
        return text, counts
    if LITE_NET_ASK in text:
        counts[LITE_NET_LABEL] = text.count(LITE_NET_ASK)
        return text, counts

    def asked(match):
        at = counts.get(LITE_NET_LABEL, 0)
        counts[LITE_NET_LABEL] = at + 1
        held, kind = match.group("held"), match.group("kind")
        return (
            "    invoke-static {}, %s\n\n" % LITE_NET_ASK
            + "    move-result %s\n\n" % held
            + "    if-nez %s, :tikflow_drop_%d\n\n" % (held, at)
            + "    sget-object %s, %s->DISPATCH_NONE:%s\n\n" % (held, kind, kind)
            + "    return-object %s\n\n" % held
            + "    :tikflow_drop_%d\n" % at
            + match.group("wipe")
        )

    return LITE_NET_DROP.sub(asked, text), counts


def apply_speed_touch(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if not text.startswith(".class "):
        return text, counts
    declaration = text.split("\n", 1)[0]
    edge = SPEED_EDGE_CLASS in declaration
    if not edge and SPEED_TOUCH_CLASS not in declaration:
        return text, counts
    label = "hold speed, edge touch" if edge else "hold speed, feed touch"
    start = text.find(SPEED_EDGE_METHOD if edge else SPEED_TOUCH_METHOD)
    if start < 0:
        raise RuntimeError("TikTok feed touch callback has changed")
    end = text.find(".end method", start)
    if end < 0:
        raise RuntimeError("TikTok feed touch callback is incomplete")
    method = text[start:end]
    if SPEED_TOUCH_TARGET in method:
        counts[label] = 1
        return text, counts
    anchor = "    :cond_9\n" if edge else "    :cond_27\n"
    if method.count(anchor) != 1:
        raise RuntimeError("TikTok feed touch callback anchor has changed")
    replacement = method.replace(anchor, anchor + SPEED_TOUCH_HOOK, 1)
    counts[label] = 1
    return text[:start] + replacement + text[end:], counts


def apply_loading(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if "setProgressBarInfo(I)V" not in text:
        return text, counts
    if (
        "\n.super Landroid/view/View;\n" not in text
        or "Landroid/graphics/PorterDuffXfermode;" not in text
        or not re.search(r"(?m)^\.method [^\n]*setProgressBarInfo\(I\)V$", text)
    ):
        return text, counts
    if LOADING in text:
        counts["native loading indicator"] = 1
        return text, counts
    found = LOADING_DRAW.search(text)
    if found is None or int(found.group(1)) < 3:
        return text, counts
    counts["native loading indicator"] = 1
    return text[: found.end()] + LOADING_HOOK + text[found.end() :], counts


def apply_cards(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if not text.startswith(".class") or ("L%s;" % CARD_CELL) not in text.split("\n", 1)[0]:
        return text, counts

    def build(match):
        body = match.group(0)
        if CORNERS in body:
            counts["native card corners"] = counts.get("native card corners", 0) + 1
            return body
        changed, hits = re.subn(r"(?m)^[ \t]*return-void", lambda m: CARD_HOOK + m.group(0), body)
        if hits:
            counts["native card corners"] = counts.get("native card corners", 0) + 1
        return changed

    return re.sub(r"(?ms)^\.method public constructor <init>\(.*?^\.end method", build, text), counts


def apply_recall(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    if RECALL_UPDATER not in text.split("\n", 1)[0]:
        return text, {}
    changed, hits = RECALL_CALL.subn(lambda m: "invoke-static {%s}, %s" % (m.group(1), RECALL_TARGET), text)
    return changed, ({RECALL_LABEL: hits} if hits else {})


def apply_force_false(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    for class_name, signature in FORCED_FALSE:
        if rel_path != class_name + ".smali":
            continue
        pattern = re.compile(
            r"^\.method ([^\n]*%s)\n.*?^\.end method$" % re.escape(signature),
            re.MULTILINE | re.DOTALL,
        )
        match = pattern.search(text)
        if match is None:
            raise RuntimeError(
                "%s is in the apk but has no %s to rewrite -- the fallback this "
                "depends on has moved, and Google sign-in would be dead on arrival"
                % (class_name, signature)
            )
        stub = ".method %s\n    .registers 1\n\n    const/4 v0, 0x0\n\n    return v0\n.end method" % match.group(1)
        text = text[: match.start()] + stub + text[match.end() :]
        counts["%s->%s" % (class_name.rsplit("/", 1)[-1], signature)] = 1
    return text, counts


def apply_google_onetap(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    if rel_path != AUTHORIZE_ACTIVITY + ".smali":
        return text, {}
    pattern = re.compile(
        r'(const-string(?:/jumbo)?\s+(?:v|p)\d+,\s+"platform"'
        r'(?:\n[ \t]*(?:\.line [^\n]*)?)*\n[ \t]*'
        r'invoke-(?:static|virtual)(?:/range)?[^\n]*->[^\n]*\((?:Landroid/content/Intent;)?Ljava/lang/String;\)Ljava/lang/String;'
        r'(?:\n[ \t]*(?:\.line [^\n]*)?)*\n[ \t]*'
        r'move-result-object\s+(v\d+)'
        r'(?:\n[ \t]*(?:\.line [^\n]*)?)*\n[ \t]*)'
        r'(iput-object\s+\2,\s+[vp]\d+,\s+L%s;->[^\n]+:Ljava/lang/String;)' % re.escape(AUTHORIZE_ACTIVITY)
    )
    changed, hits = pattern.subn(
        lambda m: "%s%s\n\n    move-result-object %s\n\n    %s"
        % (m.group(1), invoke_static_stmt([m.group(2)], "Ldev/tikflow/Compat;->authPlatform(Ljava/lang/String;)Ljava/lang/String;").lstrip(), m.group(2), m.group(3)),
        text,
    )
    return changed, ({"AuthorizeActivity->google_onetap": hits} if hits else {})


def apply_profile_sidebar(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    if rel_path != PROFILE_SIDEBAR_FRAGMENT + ".smali":
        return text, {}
    hook = "Ldev/tikflow/ProfileSidebarMenu;->attach(Landroid/view/View;)V"
    if hook in text:
        return text, {}
    counts: Dict[str, int] = {}

    def patch_method(match):
        head, body = match.group(1), match.group(2)
        super_call = re.compile(
            r"(invoke-super(?:/range)? \{[^}]+\}, [^\n]+->onViewCreated\(Landroid/view/View;Landroid/os/Bundle;\)V)"
        )
        new_body, hits = super_call.subn(r"\1\n\n    invoke-static {p1}, %s" % hook, body, count=1)
        if hits:
            counts["ProfileSidebarPageFragment->onViewCreated"] = (
                counts.get("ProfileSidebarPageFragment->onViewCreated", 0) + hits
            )
        return head + new_body

    changed = re.sub(
        r"(?ms)^(\.method public(?: final)? onViewCreated\(Landroid/view/View;Landroid/os/Bundle;\)V\n)(.*?^\.end method)",
        patch_method,
        text,
    )
    return changed, counts


def apply_settings_menu(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    changed = text
    if (
        "Lcom/ss/android/ugc/aweme/compliance/api/services/settings/IComplianceSettingsService;->" in changed
        and "->getTag()Ljava/lang/String;" in changed
        and SETTINGS_FILTER not in changed
    ):
        filter_method_re = re.compile(
            r"(?ms)^(\.method public static(?: final)? [^\n]+\(Ljava/util/List;\)Ljava/util/List;\n)(.*?^\.end method)"
        )
        return_re = re.compile(r"return-object (v\d+)")

        def patch_filter(match):
            head, body = match.group(1), match.group(2)
            if "IComplianceSettingsService" not in body or "->getTag()Ljava/lang/String;" not in body:
                return head + body
            new_body, hits = return_re.subn(
                lambda m: "%s\n\n    move-result-object %s\n\n    return-object %s"
                % (invoke_static_stmt([m.group(1)], "%s->filter(Ljava/util/List;)Ljava/util/List;" % SETTINGS_FILTER).lstrip(), m.group(1), m.group(1)),
                body,
                count=1,
            )
            if hits:
                counts["SettingsMenu->filter"] = counts.get("SettingsMenu->filter", 0) + hits
            return head + new_body

        changed = filter_method_re.sub(patch_filter, changed)

    if "Hook Version Code: " in changed and "VmsdkAndroid:" in changed and SETTINGS_FOOTER_TEXT not in changed:
        footer_re = re.compile(
            r"(const(?:/16|/high16)? [vp]\d+, 0x7f117269.*?check-cast (v\d+), Ljava/lang/String;)",
            re.DOTALL,
        )

        def patch_footer(match):
            counts["SettingsMenu->footer"] = counts.get("SettingsMenu->footer", 0) + 1
            return '%s\n\n    const-string %s, "%s"' % (match.group(1), match.group(2), SETTINGS_FOOTER_TEXT)

        changed = footer_re.sub(patch_footer, changed, count=1)

    return changed, counts


def apply_ads_consent_popup(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    if rel_path != COMPLIANCE_SERVICE_IMPL + ".smali" or ":cond_skip_pa_done" in text:
        return text, {}
    counts: Dict[str, int] = {}
    method_re = re.compile(r"(?ms)^(\.method public final [^\n]+\(L[^;]+;(L[^;]+;)\)V\n)(.*?^\.end method)")

    def patch_method(match):
        head, cb_type, body = match.group(1), match.group(2), match.group(3)
        if "PersonalizationAdPromptSheet" not in body or "display_equally_balanced_pa_prompt" not in body:
            return head + body
        if ".prologue\n" not in body:
            return head + body
        stub = (
            ".prologue\n"
            "    if-eqz p2, :cond_skip_pa_done\n\n"
            "    invoke-virtual {p2}, %s->LIZ()V\n\n"
            "    :cond_skip_pa_done\n"
            "    return-void\n"
        ) % cb_type
        counts["ComplianceService->skipAdsConsent"] = counts.get("ComplianceService->skipAdsConsent", 0) + 1
        return head + body.replace(".prologue\n", stub, 1)

    return method_re.sub(patch_method, text), counts


def _stub_void_method(text: str, pattern: str, key: str, counts: Dict[str, int], guard: str = None) -> str:
    def repl(match):
        head, body = match.group(1), match.group(2)
        if guard and guard not in body:
            return head + body
        if ".locals 0\n\n    return-void" in body:
            return head + body
        counts[key] = counts.get(key, 0) + 1
        return head + "    .locals 0\n\n    return-void\n.end method"
    return re.sub(pattern, repl, text, flags=re.MULTILINE | re.DOTALL)


def _stub_false_method(text: str, pattern: str, key: str, counts: Dict[str, int], guard: str = None) -> str:
    def repl(match):
        head, body = match.group(1), match.group(2)
        if guard and guard not in body:
            return head + body
        if "const/4 v0, 0x0\n\n    return v0" in body:
            return head + body
        counts[key] = counts.get(key, 0) + 1
        return head + "    .locals 1\n\n    const/4 v0, 0x0\n\n    return v0\n.end method"
    return re.sub(pattern, repl, text, flags=re.MULTILINE | re.DOTALL)


def apply_disable_updates(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if rel_path == APP_UPDATE_SERVICE + ".smali":
        text = _stub_void_method(text, r"^(\.method public final LIZIZ\(Z\)V\n)(.*?^\.end method)", "AppUpdateService->disableCheck", counts)
        text = _stub_void_method(text, r"^(\.method public final LIZLLL\(L[^;]+;\)V\n)(.*?^\.end method)", "AppUpdateService->disablePopup", counts, guard="PopupManager")
    elif rel_path == BETA_APP_TASK + ".smali":
        text = _stub_void_method(text, r"^(\.method public final run\(Landroid/content/Context;\)V\n)(.*?^\.end method)", "BetaAppTask->disableRun", counts)
    elif rel_path == PLAY_APP_UPDATE_IMPL + ".smali":
        text = _stub_false_method(text, r"^(\.method public final [^\n]+\([^\n]*\)Z\n)(.*?^\.end method)", "PlayAppUpdate->disableFlow", counts, guard="startUpdateFlowForResult")
    return text, counts


def apply_offline_mode(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if ".super Ljava/lang/Enum;" in text and '"DOWNLOAD_200_VIDEOS"' in text and '"DOWNLOAD_480_VIDEOS"' in text:
        before = text
        for m_name, helper in (("getCount", "count"), ("getMinutes", "minutes"), ("getSize", "sizeMb")):
            pat = re.compile(r"(?ms)^\.method public final %s\(\)I\n.*?^\.end method$" % m_name)
            stub = (
                ".method public final %s()I\n"
                "    .registers 2\n\n"
                "    invoke-static {p0}, %s->%s(Ljava/lang/Enum;)I\n\n"
                "    move-result v0\n\n"
                "    return v0\n"
                ".end method" % (m_name, OFFLINE_PATCH, helper)
            )
            text = pat.sub(stub, text)
        if text != before:
            counts["offline mode options enum"] = 1
    elif all(tok in text for tok in ("0x32", "0x64", "0x96", "0xc8", "0x3c", "0x78", "0xf0", "0x1e0")) and "()Ljava/util/List;" in text:
        def patch_list_method(match):
            head, body = match.group(1), match.group(2)
            if OFFLINE_PATCH in body:
                return match.group(0)
            new_body, hits = re.subn(
                r"([ \t]*)return-object (v\d+)",
                lambda m: "%s%s\n\n%smove-result-object %s\n\n%sreturn-object %s"
                % (m.group(1), invoke_static_stmt([m.group(2)], "%s->options(Ljava/util/List;)Ljava/util/List;" % OFFLINE_PATCH).lstrip(), m.group(1), m.group(2), m.group(1), m.group(2)),
                body,
            )
            if hits:
                counts["offline mode options list"] = 1
            return head + new_body

        text = re.sub(r"(?ms)^(\.method public static [^\n]+\(\)Ljava/util/List;\n)(.*?^\.end method)", patch_list_method, text)

    if rel_path == OFFLINE_DEFAULT_CONFIG + ".smali":
        changed = re.sub(
            r"(?ms)^\.method public constructor <init>\(\)V\n.*?^\.end method",
            lambda m: m.group(0).replace("0x4004cccccccccccdL", "0x3ff0000000000000L").replace("0x4024000000000000L", "0x4000000000000000L"),
            text,
        )
        if changed != text:
            counts["offline default config"] = 1
            text = changed
    elif rel_path == OFFLINE_CACHE_CONFIG + ".smali":
        changed = re.sub(
            r"(?ms)^\.method public constructor <init>\(\)V\n.*?^\.end method",
            lambda m: m.group(0).replace("0x4000000000000000L", "0x3ff0000000000000L"),
            text,
        )
        if changed != text:
            counts["offline cache config"] = 1
            text = changed
    elif rel_path == OFFLINE_AUTO_ADJUST + ".smali":
        def patch_auto(match):
            body = match.group(0)
            body = re.sub(r"const/16 (v\d+), 0x3e8\b", r"const/16 \1, 0x7d0", body)
            body = re.sub(r"const/16 (v\d+), 0x32\b", r"const/16 \1, 0xc8", body)
            return body
        changed = re.sub(r"(?ms)^\.method public constructor <init>\(\)V\n.*?^\.end method", patch_auto, text)
        if changed != text:
            counts["offline auto adjust"] = 1
            text = changed
    elif rel_path == OFFLINE_LIST_VM + ".smali":
        changed = re.sub(r"const/16 (v\d+), 0xc8\b", r"const/16 \1, 0x7d0", text)
        if changed != text:
            counts["offline list limit"] = 1
            text = changed

    return text, counts


def apply_offline_comments(text: str, rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    if rel_path == OFFLINE_SHEET_ASSEM[1:-1] + ".smali":
        hook = "invoke-static {p0, p1}, %s->attach(Ljava/lang/Object;Landroid/view/View;)V" % OFFLINE_EXTRA_SHEET
        if hook in text:
            counts["offline extra sheet"] = 1
        else:
            m = re.search(r"(?ms)^\.method public final onViewCreated\(Landroid/view/View;\)V\n    \.registers (\d+)\n(.*?)^\.end method", text)
            if m is not None:
                super_call = re.search(r"invoke-super \{[^}]+\}, [^;\n]+;->onViewCreated\(Landroid/view/View;\)V", m.group(2))
                if super_call is not None:
                    inv = "invoke-static/range {p0 .. p1}, %s->attach(Ljava/lang/Object;Landroid/view/View;)V" % OFFLINE_EXTRA_SHEET if int(m.group(1)) > 15 else hook
                    body = m.group(2)
                    pos = super_call.end()
                    text = text[: m.start(2)] + body[:pos] + "\n\n    " + inv + body[pos:] + text[m.end(2) :]
                    counts["offline extra sheet"] = 1

    if OFFLINE_CACHE_LISTENER in text:
        m = re.search(r"(?ms)^\.method public static LIZ\(Lcom/ss/android/ugc/aweme/feed/model/Aweme;Ljava/lang/String;\)V\n    \.registers (\d+)\n(.*?)^\.end method", text)
        if m is not None:
            if "OfflineComments;->cached(" in m.group(2):
                counts["offline comments cached"] = 1
            else:
                inv = invoke_static_stmt(["p0", "p1"], "%s->cached(Ljava/lang/Object;Ljava/lang/String;)V" % OFFLINE_COMMENTS)
                text = text[: m.start(2)] + _insert_prologue(m.group(2), [inv + "\n"]) + text[m.end(2) :]
                counts["offline comments cached"] = 1

    if rel_path == OFFLINE_CONTENT[1:-1] + ".smali":
        for m_name, helper in (("onParentViewCreated", "content"), ("onDestroy", "closed")):
            m = re.search(r"(?ms)^\.method public final " + m_name + r"\(\)V\n    \.registers (\d+)\n(.*?)^\.end method", text)
            if m is None:
                continue
            target_call = "%s->%s(Ljava/lang/Object;)V" % (OFFLINE_COMMENTS, helper)
            if target_call in m.group(2):
                counts["offline content lifecycle"] = counts.get("offline content lifecycle", 0) + 1
                continue
            inv = "    invoke-static/range {p0 .. p0}, %s" % target_call
            text = text[: m.start(2)] + _insert_prologue(m.group(2), [inv + "\n"]) + text[m.end(2) :]
            counts["offline content lifecycle"] = counts.get("offline content lifecycle", 0) + 1

    if rel_path == COMMENT_API[1:-1] + ".smali":
        m = re.search(r"(?ms)^\.method public static LIZIZ\(Ljava/lang/String;[^\n]+\)LX/0Vgo;\n    \.registers (\d+)\n(.*?)^\.end method", text)
        if m is not None and int(m.group(1)) >= 1:
            if "OfflineComments;->nativeTask(" in m.group(2):
                counts["offline comments playback"] = 1
            else:
                inv = "    invoke-static/range {p0 .. p0}, %s->nativeTask(Ljava/lang/String;)Ljava/lang/Object;" % OFFLINE_COMMENTS
                snippet = [
                    "%s\n\n    move-result-object v0\n\n    if-eqz v0, :tikflow_offline_comments\n\n"
                    "    check-cast v0, LX/0Vgo;\n\n    return-object v0\n\n    :tikflow_offline_comments\n" % inv
                ]
                text = text[: m.start(2)] + _insert_prologue(m.group(2), snippet) + text[m.end(2) :]
                counts["offline comments playback"] = 1

    for api_v2 in (COMMENT_API_V2, COMMENT_API_V2_SPLIT):
        if rel_path != api_v2[1:-1] + ".smali":
            continue
        m = re.search(r"(?ms)^\.method public fetchCommentListV2\(Ljava/lang/String;[^\n]+\)LX/19ZK;\n    \.registers (\d+)\n(.*?)^\.end method", text)
        if m is not None and int(m.group(1)) >= 1:
            if "OfflineComments;->nativeObservable(" in m.group(2):
                counts["offline comments v2 playback"] = counts.get("offline comments v2 playback", 0) + 1
            else:
                inv = "    invoke-static/range {p1 .. p1}, %s->nativeObservable(Ljava/lang/String;)Ljava/lang/Object;" % OFFLINE_COMMENTS
                snippet = [
                    "%s\n\n    move-result-object v0\n\n    if-eqz v0, :tikflow_offline_comments_v2\n\n"
                    "    check-cast v0, LX/19ZK;\n\n    return-object v0\n\n    :tikflow_offline_comments_v2\n" % inv
                ]
                text = text[: m.start(2)] + _insert_prologue(m.group(2), snippet) + text[m.end(2) :]
                counts["offline comments v2 playback"] = counts.get("offline comments v2 playback", 0) + 1

    return text, counts


def apply_clipboard(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    if "ClipboardManager;->setPrimaryClip(" not in text:
        return text, {}
    changed, hits = CLIP_CALL.subn(CLIP_HOOK, text)
    return changed, ({"ClipboardManager->setPrimaryClip": hits} if hits else {})
