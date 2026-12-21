"""Class-anchored and signature-anchored Smali rewrites using safe Smali IR."""

from __future__ import annotations

import re
from typing import Dict, Tuple

from ..smali_ir import inject_method_entry
from .constants import (
    AVATAR_CLASS,
    COMMENTS,
    DATES,
    FEED,
    FEED_ITEM_LIST,
    MESSAGE_CLASSES,
    PLAYER_CONTROLLER,
    PLAYER_SETTINGS,
    PLAYER_VIEW_CONFIG,
    PROFILE_CONTAINER,
    PROFILE_HEADER,
    PUSH_GUIDE,
    RAIL,
    RAIL_CLASSES,
    REPOST_CLASS,
)
from .tables import CLASS_ANCHORED_SOURCES, _ANCHORED_RULES

_RE_IS_SURFACE_VIEW = re.compile(r"^\.method public (?:final )?isUseSurfaceView\(\)Z")
_RE_PLAYER_FLAG = re.compile(r"^\.method public static LIZ\(Ljava/lang/String;Ljava/lang/reflect/Type;\)Ljava/lang/Object;")
_RE_SET_ITEMS = re.compile(r"^\.method public setItems\(Ljava/util/List;\)V")
_RE_COMMENT_ITEMS = re.compile(r"^\.method public final oX\(Ljava/util/List;\)V")
_RE_SHARE_CLICK = re.compile(r"^\.method public final onClick\(Landroid/view/View;\)V")
_RE_HEART_CYCLE = re.compile(r"^\.method public final LIZ\(Landroid/widget/ImageView;FF\)V")
_RE_PROFILE_PARTS = re.compile(r"^\.method public final dq\(Landroid/view/View;Landroid/view/ViewGroup;Landroid/view/View;ZIZ\)V")
_RE_MSG_BQS = re.compile(r"^\.method public Bq\(LX/0Qfl;\)V")
_RE_MSG_S4 = re.compile(r"^\.method public final s4\(Ljava/lang/Object;\)V")
_RE_PUSH_GUIDE = re.compile(r"^\.method public final LIZ\(\)Z")
_RE_PLAYER_EVENTS = re.compile(
    r"^\.method public (?:final )?(?:synthetic )?(?:onResumePlay\(Ljava/lang/String;\)|onPlaying\(Ljava/lang/String;\)|onRenderFirstFrameFromResume\(Ljava/lang/String;\)|onPlayProgressChange\(Ljava/lang/String;JJ\))V"
)
_RE_COMMENT_ACTIONS = re.compile(r"^\.method public k8\(\)V")


def _add_exit(text: str, pattern: str, hook: str, label: str, counts: Dict[str, int]) -> str:
    def patch(match):
        body = match.group(0)
        if hook.strip() in body:
            return body
        changed, hits = re.subn(r"(?m)^([ \t]*)return-void", lambda m: hook + m.group(0), body)
        if hits:
            counts[label] = counts.get(label, 0) + 1
        return changed
    return re.sub(pattern, patch, text)


def apply_anchored(text: str, _rel_path: str = "", _ctx=None) -> Tuple[str, Dict[str, int]]:
    """Apply all class-anchored and signature-anchored rewrites to one Smali file."""
    counts: Dict[str, int] = {}
    declaration = text.split("\n", 1)[0]

    if PLAYER_VIEW_CONFIG in declaration:
        def _tex_snip(_hdr, block):
            if any("MotionBlur;->textureVideo" in r for r in block):
                return None
            return [
                "    invoke-static {}, Ldev/tikflow/MotionBlur;->textureVideo()Z\n",
                "    move-result v0\n",
                "    if-eqz v0, :tikflow_surface_view\n",
                "    const/4 v0, 0x0\n",
                "    return v0\n",
                "    :tikflow_surface_view\n",
            ]
        text, h = inject_method_entry(text, _RE_IS_SURFACE_VIEW, _tex_snip, needed_locals=1)
        if h:
            counts["player video view kind"] = counts.get("player video view kind", 0) + h

    if PLAYER_SETTINGS in declaration:
        def _flag_snip(_hdr, block):
            if any("Flags;->playerFlag" in r for r in block):
                return None
            return [
                "    invoke-static/range {p0 .. p1}, Ldev/tikflow/Flags;->playerFlag(Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;\n",
                "    move-result-object v0\n",
                "    if-eqz v0, :tikflow_player_flag\n",
                "    return-object v0\n",
                "    :tikflow_player_flag\n",
            ]
        text, h = inject_method_entry(text, _RE_PLAYER_FLAG, _flag_snip, needed_locals=1)
        if h:
            counts["player settings reader"] = counts.get("player settings reader", 0) + h

    if FEED_ITEM_LIST in declaration:
        def _ad_getter(match):
            body = match.group(0)
            if "Feed;->withoutAds" in body:
                return body
            body, hits = re.subn(
                r"(?m)^    return-object ([vp]\d+)",
                lambda m: "    invoke-static/range {%s .. %s}, %s->withoutAds(Ljava/util/List;)Ljava/util/List;\n    move-result-object %s\n%s"
                % (m.group(1), m.group(1), FEED, m.group(1), m.group(0)),
                body,
            )
            if hits:
                counts["native feed ad getter"] = hits
            return body
        text = re.sub(r"(?ms)^\.method public getItems\(\)Ljava/util/List;.*?^\.end method", _ad_getter, text)

        def _set_items_snip(_hdr, block):
            if any("Feed;->withoutAds" in r for r in block):
                return None
            return [
                "    invoke-static/range {p1 .. p1}, %s->withoutAds(Ljava/util/List;)Ljava/util/List;\n" % FEED,
                "    move-result-object p1\n",
            ]
        text, h = inject_method_entry(text, _RE_SET_ITEMS, _set_items_snip, needed_locals=0)
        if h:
            counts["native feed ad ingress"] = h

    if "Lcom/ss/android/ugc/aweme/comment/longpresspanel/ui/CommentLongPressFragment;" in declaration:
        def _comment_items_snip(_hdr, block):
            if any("Comments;->nativeItems" in r for r in block):
                return None
            return [
                "    invoke-static/range {p0 .. p1}, %s->nativeItems(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;\n" % COMMENTS,
                "    move-result-object p1\n",
            ]
        text, h = inject_method_entry(text, _RE_COMMENT_ITEMS, _comment_items_snip, needed_locals=0)
        if h:
            counts["native comment selection item"] = h

    if "Lcom/ss/android/ugc/aweme/feed/assem/share/VideoShareAssem;" in declaration:
        def _share_snip(_hdr, block):
            if any("VideoActions;->captureShare" in r for r in block):
                return None
            return ["    invoke-static/range {p0 .. p0}, Ldev/tikflow/VideoActions;->captureShare(Ljava/lang/Object;)V\n"]
        text, h = inject_method_entry(text, _RE_SHARE_CLICK, _share_snip, needed_locals=0)
        if h:
            counts["native share capture"] = counts.get("native share capture", 0) + h

    if "LX/0HCj;" in declaration:
        def _heart_snip(_hdr, block):
            if any("Heart;->shown" in r for r in block):
                return None
            return ["    invoke-static/range {p1 .. p1}, Ldev/tikflow/Heart;->shown(Landroid/widget/ImageView;)V\n"]
        text, h = inject_method_entry(text, _RE_HEART_CYCLE, _heart_snip, needed_locals=0)
        if h:
            counts["native heart reuse"] = counts.get("native heart reuse", 0) + h

    if REPOST_CLASS in declaration:
        text = _add_exit(
            text,
            r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)|s4\(Ljava/lang/Object;\))V.*?^\.end method",
            "    invoke-static/range {p0 .. p0}, Ldev/tikflow/Repost;->bind(Ljava/lang/Object;)V\n",
            "native repost",
            counts,
        )
    if AVATAR_CLASS in declaration:
        text = _add_exit(
            text,
            r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)|s4\(Ljava/lang/Object;\))V.*?^\.end method",
            "    invoke-static/range {p0 .. p0}, Ldev/tikflow/Repost;->anchor(Ljava/lang/Object;)V\n",
            "native repost avatar",
            counts,
        )
    if PROFILE_CONTAINER in declaration:
        text = _add_exit(
            text,
            r"(?ms)^\.method public onViewCreated\(Landroid/view/View;\)V.*?^\.end method",
            "    invoke-static/range {p0 .. p1}, Ldev/tikflow/ProfileLayout;->bind(Ljava/lang/Object;Landroid/view/View;)V\n",
            "native profile layout",
            counts,
        )
    if PROFILE_HEADER in declaration:
        def _parts_snip(_hdr, block):
            if any("ProfileParts;->attaching" in r for r in block):
                return None
            return ["    invoke-static/range {p0 .. p2}, Ldev/tikflow/ProfileParts;->attaching(Ljava/lang/Object;Landroid/view/View;Landroid/view/ViewGroup;)V\n"]
        text, h = inject_method_entry(text, _RE_PROFILE_PARTS, _parts_snip, needed_locals=0)
        if h:
            counts["native profile component roles"] = h

    if any(owner in declaration for owner in MESSAGE_CLASSES):
        pat = _RE_MSG_BQS if MESSAGE_CLASSES[0] in declaration else _RE_MSG_S4
        def _msg_before_snip(_hdr, block):
            if any("MessageTimes;->before" in r for r in block):
                return None
            return ["    invoke-static/range {p0 .. p0}, Ldev/tikflow/MessageTimes;->before(Ljava/lang/Object;)V\n"]
        text, _ = inject_method_entry(text, pat, _msg_before_snip, needed_locals=0)
        exit_pat = r"(?ms)^\.method public Bq\(LX/0Qfl;\)V.*?^\.end method" if MESSAGE_CLASSES[0] in declaration else r"(?ms)^\.method public final s4\(Ljava/lang/Object;\)V.*?^\.end method"
        text = _add_exit(
            text,
            exit_pat,
            "    invoke-static/range {p0 .. p1}, Ldev/tikflow/MessageTimes;->bind(Ljava/lang/Object;Ljava/lang/Object;)V\n",
            "native message timestamps",
            counts,
        )

    if PUSH_GUIDE in declaration:
        def _push_snip(_hdr, block):
            if any("ModNotifications;->noPrompts" in r for r in block):
                return None
            return [
                "    invoke-static {}, Ldev/tikflow/ModNotifications;->noPrompts()Z\n",
                "    move-result v0\n",
                "    if-eqz v0, :tikflow_notification_guide\n",
                "    const/4 v0, 0x0\n",
                "    return v0\n",
                "    :tikflow_notification_guide\n",
            ]
        text, h = inject_method_entry(text, _RE_PUSH_GUIDE, _push_snip, needed_locals=1)
        if h:
            counts["native notification guide"] = counts.get("native notification guide", 0) + h

    if PLAYER_CONTROLLER in declaration:
        def _player_snip(hdr, block):
            if any("PlayerTools;->" in r for r in block):
                return None
            if "onPlayProgressChange(" in hdr:
                return ["    invoke-static/range {p0 .. p3}, Ldev/tikflow/PlayerTools;->progress(Ljava/lang/Object;Ljava/lang/String;J)V\n"]
            return ["    invoke-static/range {p0 .. p1}, Ldev/tikflow/PlayerTools;->resumed(Ljava/lang/Object;Ljava/lang/String;)V\n"]
        text, h = inject_method_entry(text, _RE_PLAYER_EVENTS, _player_snip, needed_locals=0)
        if h:
            counts["native player resume"] = counts.get("native player resume", 0) + h

    if any(owner in declaration for owner in RAIL_CLASSES):
        text = _add_exit(
            text,
            r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)|s4\(Ljava/lang/Object;\))V.*?^\.end method",
            "    invoke-static/range {p0 .. p0}, %s->bindNative(Ljava/lang/Object;)V\n" % RAIL,
            "native right-area slots",
            counts,
        )

    for anchor, label, pattern, target in _ANCHORED_RULES:
        if anchor not in text:
            continue
        if anchor in CLASS_ANCHORED_SOURCES and anchor not in declaration:
            continue
        text, hits = pattern.subn(target, text)
        if hits:
            counts[label] = counts.get(label, 0) + hits

    if "LX/0dQx;" in declaration:
        text = _add_exit(
            text,
            r"(?ms)^\.method public final (?:LJ|LJFF)\(\)V.*?^\.end method",
            "    invoke-static/range {p0 .. p0}, Ldev/tikflow/Repost;->textureChanged(Landroid/view/View;)V\n",
            "native repost texture state",
            counts,
        )

    if "LX/0oYe;" in declaration:
        text = _add_exit(
            text,
            r"(?ms)^\.method public final LJIIIZ\(Ljava/lang/Boolean;\)V.*?^\.end method",
            "    invoke-static/range {p0 .. p0}, Ldev/tikflow/Accent;->dislike(Ljava/lang/Object;)V\n",
            "selected dislike accent",
            counts,
        )

    if "Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;" in declaration:
        text = _add_exit(
            text,
            r"(?ms)^\.method public bridge synthetic onBindItemView\([^\n]*\n.*?^\.end method",
            "    invoke-static/range {p0 .. p0}, %s->bindCell(Ljava/lang/Object;)V\n" % COMMENTS,
            "native comment body actions",
            counts,
        )
        def _comment_act_snip(_hdr, block):
            joined = "".join(block)
            if "CommentActionMenuVM;->h43" not in joined or "Comments;->openNativeActions" in joined:
                return None
            return [
                "    invoke-static/range {p0 .. p0}, %s->openNativeActions(Ljava/lang/Object;)Z\n" % COMMENTS,
                "    move-result v0\n",
                "    if-eqz v0, :tikflow_native_comment_menu\n",
                "    return-void\n",
                "    :tikflow_native_comment_menu\n",
            ]
        text, h = inject_method_entry(text, _RE_COMMENT_ACTIONS, _comment_act_snip, needed_locals=1)
        if h:
            counts["native comment text actions"] = counts.get("native comment text actions", 0) + h

        pattern = (
            r"(?m)^([ \t]*iget-object ([vp]\d+), [vp]\d+, "
            r"Landroidx/recyclerview/widget/RecyclerView\$ViewHolder;->itemView:Landroid/view/View;)"
            r"(?!\n[ \t]*invoke-static/range \{\2 \.\. \2\}, Ldev/tikflow/Comments;->mark)"
        )
        text, hits = re.subn(
            pattern,
            lambda m: m.group(1) + "\n    invoke-static/range {" + m.group(2) + " .. " + m.group(2) + "}, " + COMMENTS + "->mark(Landroid/view/View;)V",
            text,
        )
        if hits:
            counts["native comment cell protection"] = counts.get("native comment cell protection", 0) + hits

    if "Lcom/ss/android/ugc/aweme/feed/assem/videoauthorinfo/VideoAuthorInfoRelationAssem;" in declaration:
        text = _add_exit(
            text,
            r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)V|s4\(Ljava/lang/Object;\)V).*?^\.end method",
            "    invoke-static/range {p0 .. p0}, %s->bindAuthor(Ljava/lang/Object;)V\n" % DATES,
            "native author date slot",
            counts,
        )

    if "Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescAssem;" in declaration:
        def _selected_date(match):
            method = match.group(0)
            if "onHolderSelected: awemeId=" not in method or "Dates;->bindPost" in method:
                return method
            registers = re.search(r"\.registers (\d+)", method)
            if not registers or int(registers.group(1)) > 16:
                return method
            aid = re.search(
                r"invoke-virtual \{([vp]\d+)\}, Lcom/ss/android/ugc/aweme/feed/model/Aweme;->getAid\(\)Ljava/lang/String;",
                method,
            )
            if not aid:
                return method
            register = aid.group(1)
            pattern = r"(?m)^([ \t]*if-eqz " + register + r", :[^\n]+)"
            changed, hits = re.subn(
                pattern,
                lambda m: "    invoke-static {p0, " + register + "}, " + DATES + "->bindPost(Ljava/lang/Object;Ljava/lang/Object;)V\n" + m.group(1),
                method,
                count=1,
            )
            if hits:
                counts["visible publication date"] = counts.get("visible publication date", 0) + hits
            return changed
        text = re.sub(
            r"(?ms)^\.method public final a2\(ILcom/ss/android/ugc/aweme/feed/model/Aweme;\)V.*?^\.end method",
            _selected_date,
            text,
        )

    return text, counts
