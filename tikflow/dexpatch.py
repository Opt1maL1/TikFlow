"""Compatibility facade over the modular `tikflow.patcher` bytecode engine."""

from __future__ import annotations

import os
import re
import struct
import subprocess
from typing import Dict, List, Optional, Tuple

from .patcher.dexindex import DexIndex, dex_format, next_dex_name
from .patcher.patches import build_registry
from .patcher.patches.anchored import apply_anchored
from .patcher.patches.common import apply_literal_table, apply_rules, required_literal as _required
from .patcher.patches.constants import (
    ACCENT,
    APP_UPDATE_SERVICE,
    AVATAR_CLASS,
    BETA_APP_TASK,
    CARD_CELL,
    COMMENTS,
    COMPLIANCE_SERVICE_IMPL,
    CORNERS,
    DATES,
    FEED,
    FLAGS,
    LOADING,
    MESSAGE_CLASSES,
    OFFLINE_AUTO_ADJUST,
    OFFLINE_CACHE_CONFIG,
    OFFLINE_DEFAULT_CONFIG,
    OFFLINE_LIST_VM,
    PLAYER_CONFIG,
    PLAYER_CONTROLLER,
    PLAY_APP_UPDATE_IMPL,
    POWER_SAVER,
    PROFILE_CONTAINER,
    PUSH_GUIDE,
    RAIL,
    RAIL_CLASSES,
    REGION,
    REPOST_CLASS,
)
from .patcher.patches.features import (
    FLAG_LABEL,
    FLAG_READER,
    LITE_MENU_LABEL,
    LITE_NET_LABEL,
    SPEED_TOUCH_METHOD,
    SPEED_TOUCH_TARGET,
    apply_ads_consent_popup,
    apply_cards,
    apply_disable_updates,
    apply_flag_reader,
    apply_force_false,
    apply_google_onetap,
    apply_loading,
    apply_offline_comments,
    apply_offline_mode,
    apply_player_config,
    apply_profile_sidebar,
    apply_settings_menu,
    apply_speed_touch,
)
from .patcher.patches.tables import (
    ANCHORED_SOURCES,
    COLOUR_SOURCES,
    DATE_CAPTIONS,
    DISCOVERED_STATICS,
    DISCOVERED_VIRTUALS,
    FIELD_SOURCES,
    FORCED_FALSE,
    HDR_LABEL,
    HDR_QUESTION,
    MODEL_SOURCES,
    MODEL_STATICS,
    ROUND_DRAWERS,
    STATIC_FIELD_SOURCES,
    STORY_RINGS,
    TARGETS,
    TIKTOK_PINK,
    WINDOW_LABEL,
    _ACCENT_NEEDLES,
    _ACCENT_RULES,
    _TELEPHONY_NEEDLES,
    _TELEPHONY_RULES,
    accent_rules,
    anchored_rules,
    model_rules,
    telephony_rules as rules,
)
from .patcher.registry import Patch, PatchContext, PatchResult, patch_directory

START_LABEL = "native start"
FOUND: Dict[str, Tuple[str, str]] = {}

_REGISTRY = build_registry()


def _ctx(literals: Optional[Dict[str, str]] = None) -> PatchContext:
    return PatchContext(found=dict(FOUND), literals=dict(literals or {}))


def interesting(dex: bytes, literals: Optional[Dict[str, str]] = None) -> bool:
    """Whether `dex` contains anything any registered patch cares about."""
    return _REGISTRY.interesting_dex(dex, literals=literals)


def rewrite_everything_result(
    root: str,
    literals: Optional[Dict[str, str]] = None,
    dex: Optional[bytes] = None,
) -> PatchResult:
    """Single-pass rewrite of `root`, returning counts and modified file paths."""
    return patch_directory(root, _REGISTRY.patches, dex=dex, ctx=_ctx(literals))


def rewrite_everything(
    root: str,
    literals: Optional[Dict[str, str]] = None,
    dex: Optional[bytes] = None,
) -> Dict[str, int]:
    """Single-pass rewrite of `root`, returning hit counts."""
    return rewrite_everything_result(root, literals=literals, dex=dex).counts


def rewrite_targets() -> List[str]:
    """Every static `Lowner;->name(descriptor)` target referenced by patches."""
    out = _REGISTRY.all_mod_targets()
    for label, descriptor, ours, target in DISCOVERED_STATICS:
        if label in FOUND:
            out.append("%s->%s%s" % (target, ours, descriptor))
    for label, descriptor, ours, target in DISCOVERED_VIRTUALS:
        if label in FOUND:
            out.append("%s->%s%s" % (target, ours, "(Ljava/lang/Object;" + descriptor[1:]))
    return out


def defined_methods(dex: bytes) -> set:
    """Every `Lcls;->name(args)ret` defined in `dex`."""
    return DexIndex(dex).defined_methods()


def missing_targets(dex: bytes) -> List[str]:
    """Targets referenced by patches that are absent from the compiled mod DEX."""
    defined = defined_methods(dex)
    return [t for t in rewrite_targets() if t not in defined]


def find_statics(dexes: Dict[str, bytes]) -> Dict[str, Tuple[str, str]]:
    """Discover obfuscated static/virtual methods by exact parameter signature."""
    targets: Dict[str, Tuple[str, bool]] = {}
    for label, descriptor, _ours, _target in DISCOVERED_STATICS:
        targets[descriptor] = (label, True)
    for label, descriptor, _ours, _target in DISCOVERED_VIRTUALS:
        targets[descriptor] = (label, False)

    found: Dict[str, Tuple[str, str]] = {}
    if not targets:
        return found

    for dex in dexes.values():
        idx = DexIndex(dex)
        for owner, name, proto in idx.iter_methods():
            spec = targets.get(proto)
            if spec is None:
                continue
            label, _is_static = spec
            if label not in found:
                found[label] = (owner, name)
                if len(found) == len(targets):
                    return found
    return found


# ------------------------------------------------------------------ single-pass wrappers for tests

def rewrite_anchored(root: str) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="anchored", phase=15, apply=apply_anchored)],
        ctx=_ctx(),
    ).counts


def rewrite_models(root: str) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="models", phase=20, apply=lambda t, _r, c: apply_rules(t, model_rules(c.found)))],
        ctx=_ctx(),
    ).counts


def rewrite_accent(root: str) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="accent", phase=30, apply=lambda t, _r, _c: apply_rules(t, _ACCENT_RULES, _ACCENT_NEEDLES))],
        ctx=_ctx(),
    ).counts


def rewrite_literals(root: str, literals: Dict[str, str]) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="literals", phase=40, apply=lambda t, _r, c: apply_literal_table(t, c.literals))],
        ctx=_ctx(literals),
    ).counts


def rewrite_smali(root: str) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="telephony", phase=10, apply=lambda t, _r, _c: apply_rules(t, _TELEPHONY_RULES, _TELEPHONY_NEEDLES))],
        ctx=_ctx(),
    ).counts


def rewrite_flag_reader(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    if dex is not None and (FLAG_READER.encode() not in dex or b"Ljava/lang/String;" not in dex):
        return {}
    return patch_directory(
        root,
        [Patch(id="flag_reader", phase=35, apply=apply_flag_reader, dex_tokens=(FLAG_READER.encode(),))],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_hdr_switch(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="player_config", phase=35, apply=apply_player_config, dex_tokens=(PLAYER_CONFIG.encode(),))],
        dex=dex,
        ctx=_ctx(),
    ).counts


def force_false(root: str) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="force_false", phase=35, apply=apply_force_false)],
        ctx=_ctx(),
    ).counts


def rewrite_loading(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="loading", phase=35, apply=apply_loading, dex_tokens=(b"PorterDuffXfermode",))],
        dex=dex,
        ctx=_ctx(),
    ).counts


def holds_a_card(dex: bytes) -> bool:
    return CARD_CELL.encode() in dex


def rewrite_cards(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="cards", phase=35, apply=apply_cards, dex_tokens=(CARD_CELL.encode(),))],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_speed_touch(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="speed_touch", phase=35, apply=apply_speed_touch)],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_player_power_hooks(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="player_config", phase=35, apply=apply_player_config, dex_tokens=(PLAYER_CONFIG.encode(),))],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_ads_consent_popup(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="ads_consent", phase=35, apply=apply_ads_consent_popup, dex_tokens=(COMPLIANCE_SERVICE_IMPL.encode(),))],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_disable_updates(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="disable_updates", phase=35, apply=apply_disable_updates, dex_tokens=(APP_UPDATE_SERVICE.encode(), PLAY_APP_UPDATE_IMPL.encode(), BETA_APP_TASK.encode()))],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_google_onetap(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="google_onetap", phase=35, apply=apply_google_onetap)],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_offline_comments(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="offline_comments", phase=35, apply=apply_offline_comments)],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_offline_mode(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="offline_mode", phase=35, apply=apply_offline_mode)],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_profile_sidebar(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="profile_sidebar", phase=35, apply=apply_profile_sidebar)],
        dex=dex,
        ctx=_ctx(),
    ).counts


def rewrite_settings_menu(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    return patch_directory(
        root,
        [Patch(id="settings_menu", phase=35, apply=apply_settings_menu)],
        dex=dex,
        ctx=_ctx(),
    ).counts


def carries_an_anchor(dex: bytes) -> bool:
    if any(anchor.encode() in dex for anchor, *_ in ANCHORED_SOURCES):
        return True
    return (
        b"Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;" in dex
        or b"LY/ATListenerS452S0100000_16;" in dex
    )


def touches_a_model(dex: bytes) -> bool:
    for owner, name, *_ in MODEL_SOURCES + MODEL_STATICS:
        if owner.encode() in dex:
            theirs = name[0] if isinstance(name, tuple) else name
            if theirs.encode() in dex:
                return True
    for owner, field, *_ in FIELD_SOURCES + STATIC_FIELD_SOURCES:
        if owner.encode() in dex and field.encode() in dex:
            return True
    return False


_PINK_BYTES = struct.pack("<I", TIKTOK_PINK)


def holds_the_pink(dex: bytes) -> bool:
    pos = 0
    while True:
        idx = dex.find(_PINK_BYTES, pos)
        if idx < 0:
            return False
        if idx >= 2 and dex[idx - 2] == 0x14:
            return True
        pos = idx + 1


class Smali:
    """baksmali and smali, from the one jar the build downloads."""

    def __init__(self, jar: str, api: int, jobs: int = 0, heap: str = "4g"):
        self.jar = jar
        self.api = api
        self.jobs = jobs or int(os.environ.get("TIKFLOW_JOBS") or 0) or (os.cpu_count() or 2)
        self.heap = os.environ.get("TIKFLOW_HEAP") or heap

    def _run(self, main: str, args: List[str]) -> str:
        command = ["java", "-Xmx" + self.heap, "-cp", self.jar, main] + args
        result = subprocess.run(command, capture_output=True, text=True)
        if result.returncode != 0:
            raise RuntimeError(
                "%s failed:\n%s\n%s" % (main.split(".")[-2], result.stdout, result.stderr)
            )
        return (result.stdout or "") + (result.stderr or "")

    def disassemble(self, dex_path: str, out_dir: str) -> None:
        self._run(
            "com.android.tools.smali.baksmali.Main",
            ["d", "-a", str(self.api), "-j", str(self.jobs), "-o", out_dir, dex_path],
        )

    def assemble(self, smali_dir: str, dex_path: str) -> None:
        output = self._run(
            "com.android.tools.smali.smali.Main",
            ["a", "-a", str(self.api), "-j", str(self.jobs), "-o", dex_path, smali_dir],
        )
        if not os.path.isfile(dex_path):
            raise RuntimeError("smali did not produce %s:\n%s" % (dex_path, output))
