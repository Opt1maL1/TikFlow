"""Default patch registry for TikFlow."""

from __future__ import annotations

from typing import Dict, List, Optional, Tuple

from ..registry import Patch, PatchContext, Registry
from .anchored import apply_anchored
from .common import apply_literal_table, apply_rules, required_literal
from .constants import (
    ACCENT,
    APP_UPDATE_SERVICE,
    AUTHORIZE_ACTIVITY,
    AVATAR_CLASS,
    AVATAR_SHAPE,
    BETA_APP_TASK,
    CARD_CELL,
    COMMENT_API,
    COMMENT_API_V2,
    COMMENT_API_V2_SPLIT,
    COMMENTS,
    COMPLIANCE_SERVICE_IMPL,
    CORNERS,
    DATES,
    FEED,
    FEED_ITEM_LIST,
    FLAGS,
    LITE_MENU,
    LITE_NET,
    LOADING,
    MESSAGE_CLASSES,
    OFFLINE_AUTO_ADJUST,
    OFFLINE_CACHE_CONFIG,
    OFFLINE_COMMENTS,
    OFFLINE_DEFAULT_CONFIG,
    OFFLINE_EXTRA_SHEET,
    OFFLINE_LIST_VM,
    OFFLINE_PATCH,
    PLAY_APP_UPDATE_IMPL,
    PLAYER_CONFIG,
    PLAYER_CONTROLLER,
    PLAYER_SETTINGS,
    PLAYER_VIEW_CONFIG,
    PROFILE_CONTAINER,
    PROFILE_HEADER,
    PROFILE_SIDEBAR_FRAGMENT,
    PUSH_GUIDE,
    RAIL,
    RAIL_CLASSES,
    REGION,
    REPOST_CLASS,
    SETTINGS_FILTER,
    SUBSCRIPTIONS,
    TELEPHONY,
    URL_DISPATCHER,
)
from .features import (
    FLAG_ANSWERS,
    FLAG_READER,
    LITE_NET_ASK,
    PLAYER_FILE_IO_QUESTION,
    PLAYER_PERF_QUESTION,
    PLAYER_PREFETCH_QUESTION,
    RECALL_TARGET,
    RECALL_UPDATER,
    SPEED_EDGE_CLASS,
    SPEED_TOUCH_CLASS,
    SPEED_TOUCH_TARGET,
    apply_ads_consent_popup,
    apply_cards,
    apply_clipboard,
    apply_disable_updates,
    apply_flag_reader,
    apply_force_false,
    apply_google_onetap,
    apply_lite_drops,
    apply_lite_menu,
    apply_loading,
    apply_offline_comments,
    apply_offline_mode,
    apply_player_config,
    apply_profile_sidebar,
    apply_recall,
    apply_settings_menu,
    apply_speed_touch,
)
from .tables import (
    ANCHORED_SOURCES,
    COLOUR_SOURCES,
    COLOUR_STATICS,
    DISCOVERED_STATICS,
    DISCOVERED_VIRTUALS,
    FIELD_SOURCES,
    FORCED_FALSE,
    HDR_QUESTION,
    MODEL_SOURCES,
    MODEL_STATICS,
    STATIC_FIELD_SOURCES,
    TARGETS,
    WILD_SOURCES,
    _ACCENT_NEEDLES,
    _ACCENT_RULES,
    _TELEPHONY_NEEDLES,
    _TELEPHONY_RULES,
    model_rules,
)


def _model_patch_apply(text: str, _rel_path: str, ctx: PatchContext) -> Tuple[str, Dict[str, int]]:
    rules = model_rules(ctx.found)
    return apply_rules(text, rules)


def _telephony_apply(text: str, _rel_path: str, _ctx: PatchContext) -> Tuple[str, Dict[str, int]]:
    return apply_rules(text, _TELEPHONY_RULES, _TELEPHONY_NEEDLES)


def _accent_apply(text: str, _rel_path: str, _ctx: PatchContext) -> Tuple[str, Dict[str, int]]:
    return apply_rules(text, _ACCENT_RULES, _ACCENT_NEEDLES)


def _literals_apply(text: str, _rel_path: str, ctx: PatchContext) -> Tuple[str, Dict[str, int]]:
    if not ctx.literals:
        return text, {}
    return apply_literal_table(text, ctx.literals)


def _anchored_targets() -> Tuple[str, ...]:
    out = [
        "Ldev/tikflow/VideoActions;->captureShare(Ljava/lang/Object;)V",
        "Ldev/tikflow/Heart;->shown(Landroid/widget/ImageView;)V",
        "Ldev/tikflow/MotionBlur;->textureVideo()Z",
        "Ldev/tikflow/Flags;->playerFlag(Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;",
        "Ldev/tikflow/Flags;->forcedObject(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;",
        "Ldev/tikflow/AvatarShape;->owner(Ljava/lang/Object;)V",
        COMMENTS + "->mark(Landroid/view/View;)V",
        COMMENTS + "->openNativeActions(Ljava/lang/Object;)Z",
        COMMENTS + "->nativeItems(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;",
        FEED + "->withoutAds(Ljava/util/List;)Ljava/util/List;",
        "Ldev/tikflow/Repost;->textureChanged(Landroid/view/View;)V",
        "Ldev/tikflow/Accent;->dislike(Ljava/lang/Object;)V",
        COMMENTS + "->bindCell(Ljava/lang/Object;)V",
        RAIL + "->bindNative(Ljava/lang/Object;)V",
        "Ldev/tikflow/PlayerTools;->resumed(Ljava/lang/Object;Ljava/lang/String;)V",
        "Ldev/tikflow/PlayerTools;->progress(Ljava/lang/Object;Ljava/lang/String;J)V",
        "Ldev/tikflow/Repost;->bind(Ljava/lang/Object;)V",
        "Ldev/tikflow/Repost;->anchor(Ljava/lang/Object;)V",
        "Ldev/tikflow/ProfileLayout;->bind(Ljava/lang/Object;Landroid/view/View;)V",
        "Ldev/tikflow/MessageTimes;->before(Ljava/lang/Object;)V",
        "Ldev/tikflow/MessageTimes;->bind(Ljava/lang/Object;Ljava/lang/Object;)V",
        "Ldev/tikflow/ModNotifications;->noPrompts()Z",
        "Ldev/tikflow/ProfileParts;->attaching(Ljava/lang/Object;Landroid/view/View;Landroid/view/ViewGroup;)V",
        "Ldev/tikflow/Compat;->authPlatform(Ljava/lang/String;)Ljava/lang/String;",
        "Ldev/tikflow/ProfileSidebarMenu;->attach(Landroid/view/View;)V",
        DATES + "->bindAuthor(Ljava/lang/Object;)V",
        DATES + "->bindPost(Ljava/lang/Object;Ljava/lang/Object;)V",
    ]
    for _anchor, _owner, name, _orig, repl, target in ANCHORED_SOURCES:
        out.append("%s->%s%s" % (target, name, repl))
    return tuple(out)


def _model_targets() -> Tuple[str, ...]:
    out = []
    for _owner, name, _orig, repl, target in MODEL_SOURCES + MODEL_STATICS:
        _theirs, ours = name if isinstance(name, tuple) else (name, name)
        out.append("%s->%s%s" % (target, ours, repl))
    for owner, _field, kind, name, target in FIELD_SOURCES:
        out.append("%s->%s(%s)%s" % (target, name, owner, kind))
    for _owner, _field, kind, name, target in STATIC_FIELD_SOURCES:
        out.append("%s->%s()%s" % (target, name, kind))
    for name, _orig, repl, target in WILD_SOURCES:
        out.append("%s->%s%s" % (target, name, repl))
    return tuple(out)


def _accent_targets() -> Tuple[str, ...]:
    out = [
        "%s->accent()I" % ACCENT,
        "%s->setAnimation(Ljava/lang/Object;Ljava/lang/String;)V" % ACCENT,
    ]
    for _owner, name, _orig, repl in COLOUR_SOURCES:
        out.append("%s->%s%s" % (ACCENT, name, repl))
    for _owner, name, sig in COLOUR_STATICS:
        out.append("%s->%s%s" % (ACCENT, name, sig))
    return tuple(out)


def build_registry() -> Registry:
    """Create the ordered TikFlow patch registry."""
    anchored_tokens = tuple(
        [anchor.encode() for anchor, *_rest in ANCHORED_SOURCES]
        + [
            FEED_ITEM_LIST.encode(),
            b"Lcom/ss/android/ugc/aweme/comment/longpresspanel/ui/CommentLongPressFragment;",
            b"Lcom/ss/android/ugc/aweme/feed/assem/videoauthorinfo/VideoAuthorInfoRelationAssem;",
            PLAYER_CONTROLLER.encode(),
            PLAYER_SETTINGS.encode(),
            PLAYER_VIEW_CONFIG.encode(),
            REPOST_CLASS.encode(),
            AVATAR_CLASS.encode(),
            PROFILE_CONTAINER.encode(),
            PROFILE_HEADER.encode(),
            PUSH_GUIDE.encode(),
        ]
        + [c.encode() for c in RAIL_CLASSES + MESSAGE_CLASSES]
    )

    model_tokens = tuple(
        [
            o.encode()
            for o, *_r in MODEL_SOURCES + MODEL_STATICS + FIELD_SOURCES + STATIC_FIELD_SOURCES
            if o != TELEPHONY
        ]
        + [b"getPhoneCount", b"getActiveModemCount", b"getPhoneType"]
        + [n.encode() for n, *_r in WILD_SOURCES]
        + [d.encode() for _l, d, _o, _t in DISCOVERED_STATICS + DISCOVERED_VIRTUALS]
    )

    patches: List[Patch] = [
        Patch(
            id="telephony",
            phase=10,
            apply=_telephony_apply,
            dex_tokens=tuple(name.encode() for name, _orig, _repl in TARGETS) + (SUBSCRIPTIONS.encode(),),
            mod_targets=tuple("%s->%s%s" % (REGION, n, r) for n, _o, r in TARGETS),
        ),
        Patch(
            id="anchored",
            phase=15,
            apply=apply_anchored,
            dex_tokens=anchored_tokens,
            mod_targets=_anchored_targets(),
        ),
        Patch(
            id="models",
            phase=20,
            apply=_model_patch_apply,
            dex_tokens=model_tokens,
            mod_targets=_model_targets(),
        ),
        Patch(
            id="accent",
            phase=30,
            apply=_accent_apply,
            dex_tokens=(b"fe2c55", b"FE2C55", b"1HkT", b"TuxIconView", b"TuxTextView", b"Paint", b"Resources", b"AssetManager", b"ColorStateList", b"GradientDrawable"),
            mod_targets=_accent_targets(),
        ),
        Patch(
            id="flag_reader",
            phase=35,
            apply=apply_flag_reader,
            dex_tokens=(FLAG_READER.encode(),),
            mod_targets=tuple(
                "%s->%s(Ljava/lang/String;)%s" % (FLAGS, method, boxed)
                for method, boxed, _unbox, _wide in FLAG_ANSWERS.values()
            ) + ("%s->forcedObject(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;" % FLAGS,),
        ),
        Patch(
            id="player_config",
            phase=35,
            apply=apply_player_config,
            dex_tokens=(PLAYER_CONFIG.encode(),),
            mod_targets=(
                HDR_QUESTION,
                PLAYER_PREFETCH_QUESTION,
                PLAYER_PERF_QUESTION,
                PLAYER_FILE_IO_QUESTION,
            ),
        ),
        Patch(
            id="speed_touch",
            phase=35,
            apply=apply_speed_touch,
            dex_tokens=(SPEED_TOUCH_CLASS.encode(), SPEED_EDGE_CLASS.encode()),
            mod_targets=(SPEED_TOUCH_TARGET,),
        ),
        Patch(
            id="loading",
            phase=35,
            apply=apply_loading,
            dex_tokens=(b"setProgressBarInfo",),
            mod_targets=("%s->draw(Landroid/view/View;Landroid/graphics/Canvas;)Z" % LOADING,),
        ),
        Patch(
            id="cards",
            phase=35,
            apply=apply_cards,
            dex_tokens=(("L%s;" % CARD_CELL).encode(),),
            mod_targets=("%s->cell(Landroid/view/View;)V" % CORNERS,),
        ),
        Patch(
            id="recall",
            phase=35,
            apply=apply_recall,
            dex_tokens=(RECALL_UPDATER.encode(),),
            mod_targets=(RECALL_TARGET,),
        ),
        Patch(
            id="force_false",
            phase=35,
            apply=apply_force_false,
            dex_tokens=tuple(("L%s;" % cls).encode() for cls, _sig in FORCED_FALSE),
        ),
        Patch(
            id="google_onetap",
            phase=35,
            apply=apply_google_onetap,
            dex_tokens=(AUTHORIZE_ACTIVITY.encode(),),
        ),
        Patch(
            id="profile_sidebar",
            phase=35,
            apply=apply_profile_sidebar,
            dex_tokens=(PROFILE_SIDEBAR_FRAGMENT.encode(),),
        ),
        Patch(
            id="settings_menu",
            phase=35,
            apply=apply_settings_menu,
            dex_tokens=(b"IComplianceSettingsService", b"Hook Version Code: "),
            mod_targets=("%s->filter(Ljava/util/List;)Ljava/util/List;" % SETTINGS_FILTER,),
        ),
        Patch(
            id="ads_consent",
            phase=35,
            apply=apply_ads_consent_popup,
            dex_tokens=(COMPLIANCE_SERVICE_IMPL.encode(),),
        ),
        Patch(
            id="disable_updates",
            phase=35,
            apply=apply_disable_updates,
            dex_tokens=(APP_UPDATE_SERVICE.encode(), BETA_APP_TASK.encode(), PLAY_APP_UPDATE_IMPL.encode()),
        ),
        Patch(
            id="offline_mode",
            phase=35,
            apply=apply_offline_mode,
            dex_tokens=(
                b"DOWNLOAD_200_VIDEOS",
                OFFLINE_DEFAULT_CONFIG.encode(),
                OFFLINE_CACHE_CONFIG.encode(),
                OFFLINE_AUTO_ADJUST.encode(),
                OFFLINE_LIST_VM.encode(),
            ),
            mod_targets=(
                "%s->options(Ljava/util/List;)Ljava/util/List;" % OFFLINE_PATCH,
                "%s->count(Ljava/lang/Enum;)I" % OFFLINE_PATCH,
                "%s->minutes(Ljava/lang/Enum;)I" % OFFLINE_PATCH,
                "%s->sizeMb(Ljava/lang/Enum;)I" % OFFLINE_PATCH,
            ),
        ),
        Patch(
            id="offline_comments",
            phase=35,
            apply=apply_offline_comments,
            dex_tokens=(
                b"OfflineModeSheetPageAssem",
                b"IOfflineCacheLifecycleListener",
                b"OfflineModeContentComponent",
                COMMENT_API.encode(),
                COMMENT_API_V2.encode(),
                COMMENT_API_V2_SPLIT.encode(),
            ),
            mod_targets=(
                "%s->attach(Ljava/lang/Object;Landroid/view/View;)V" % OFFLINE_EXTRA_SHEET,
                "%s->cached(Ljava/lang/Object;Ljava/lang/String;)V" % OFFLINE_COMMENTS,
                "%s->content(Ljava/lang/Object;)V" % OFFLINE_COMMENTS,
                "%s->closed(Ljava/lang/Object;)V" % OFFLINE_COMMENTS,
                "%s->nativeTask(Ljava/lang/String;)Ljava/lang/Object;" % OFFLINE_COMMENTS,
                "%s->nativeObservable(Ljava/lang/String;)Ljava/lang/Object;" % OFFLINE_COMMENTS,
            ),
        ),
        Patch(
            id="clipboard",
            phase=35,
            apply=apply_clipboard,
            dex_tokens=(b"ClipboardManager",),
            mod_targets=("Ldev/tikflow/ShareLinks;->setPrimaryClip(Landroid/content/ClipboardManager;Landroid/content/ClipData;)V",),
        ),
        Patch(
            id="lite_menu",
            phase=35,
            apply=apply_lite_menu,
            dex_tokens=(b"MoreActionDialog",),
            mod_targets=("%s->title()Ljava/lang/String;" % LITE_MENU, "%s->tapped()Ljava/lang/Object;" % LITE_MENU),
        ),
        Patch(
            id="lite_drops",
            phase=35,
            apply=apply_lite_drops,
            dex_tokens=(URL_DISPATCHER.encode(),),
            mod_targets=(LITE_NET_ASK,),
        ),
        Patch(
            id="literals",
            phase=40,
            apply=_literals_apply,
        ),
    ]
    return Registry(patches)
