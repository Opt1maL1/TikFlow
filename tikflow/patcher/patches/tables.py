"""Declarative hook rule tables for TikFlow patches."""

from __future__ import annotations

import re
from typing import Dict, List, Tuple

from ..smali_ir import field_get_opcode
from .common import required_literal
from .constants import (
    ACCENT,
    ACCOUNT,
    ACCOUNT_SERVICE,
    ACL,
    AVATAR_SHAPE,
    AVATARS,
    AWEME,
    BADGE,
    BOXED_BOOLEAN,
    BRIGHTNESS,
    CANVAS,
    CHAR_SEQUENCE,
    COMMENT,
    COMMENT_IMAGE,
    COMMENT_STICKER,
    COMMENTS,
    DATES,
    DOWNLOAD,
    FEED,
    FEED_ITEM_LIST,
    FLAGS,
    FUNCTION0,
    LIST,
    LONG_CLICK,
    MUSIC,
    PHOTO_IMAGE,
    POWER_SAVER,
    PROFILE_USER,
    RAIL,
    RATE,
    REGION,
    SEEKBAR,
    SETTINGS_MANAGER,
    SOUND,
    STICKER_BASE,
    STICKER_ITEM,
    STICKER_ITEM_D,
    STICKER_TEMPLATE,
    STICKERS,
    STREAK_DATA,
    STREAK_SERVICE,
    STREAKS,
    STRING,
    SUBSCRIPTIONS,
    TELEPHONY,
    TEXT_VIEW,
    TUX_TEXT,
    URL_MODEL,
    USER,
    VIDEO,
    VIDEO_CONTROL,
    VIEW,
    WATERMARK,
)

TIKTOK_PINK = 0xFFFE2C55
WINDOW_LABEL = "Window->setAttributes"
HDR_LABEL = "native hdr switch"
HDR_QUESTION = "%s->flat()Z" % BRIGHTNESS
SPIN_LABEL = "native avatar spin owner"

# ------------------------------------------------------------------ wild / ab / discovered

_TAP = "Landroid/view/View;LX/1AUi;LX/0RoP;" + STICKER_TEMPLATE
_SHEET = (
    "Lcom/bytedance/lighten/loader/SmartImageView;"
    "Landroidx/fragment/app/FragmentManager;LX/0RoP;" + STICKER_TEMPLATE
)
_CORNER = "Lcom/ss/android/ugc/aweme/views/RoundingCornerLayout;" + STICKER_TEMPLATE
_ANY = "Ljava/lang/Object;"

WILD_SOURCES: List[Tuple[str, str, str, str]] = [
    ("setSeekBarShowType", "(I)V", "(Ljava/lang/Object;I)V", SEEKBAR),
    ("RQ1", "(%s)V" % _TAP, "(%s%s)V" % (_ANY * 4, STICKER_TEMPLATE), STICKERS),
    ("rP", "(%s)V" % _TAP, "(%s%s)V" % (_ANY * 4, STICKER_TEMPLATE), STICKERS),
    ("DD2", "(%s)V" % _SHEET, "(%s%s)V" % (_ANY * 4, STICKER_TEMPLATE), STICKERS),
    ("vQ1", "(%s)V" % _CORNER, "(%s%s)V" % (_ANY * 2, STICKER_TEMPLATE), STICKERS),
]

AB_READERS: List[Tuple[str, str, str]] = [
    ("LIZ", "Ljava/lang/String;Z", "Z"),
    ("LJ", "Ljava/lang/String;I", "I"),
    ("LJFF", "Ljava/lang/String;J", "J"),
    ("LJI", "Ljava/lang/String;Ljava/lang/String;", "Ljava/lang/String;"),
    ("LIZJ", "Ljava/lang/String;F", "F"),
    ("LIZIZ", "Ljava/lang/String;D", "D"),
]

COMMENT_TAP = (
    "(Landroid/view/View;%s ZLjava/lang/String;Ljava/util/Map;Ljava/lang/String;)V"
    % COMMENT_STICKER
).replace("; Z", ";Z")

DISCOVERED_STATICS: List[Tuple[str, str, str, str]] = [
    ("comment sticker tapped", COMMENT_TAP, "stickerTapped", COMMENTS),
]

COMMENT_SHEET = (
    "(Ljava/lang/String;%s Landroid/view/View;ZLjava/lang/String;Ljava/util/Map;%s %s %s)V"
    % (STICKER_ITEM_D, FUNCTION0, FUNCTION0, FUNCTION0)
).replace(" ", "")

DISCOVERED_VIRTUALS: List[Tuple[str, str, str, str]] = [
    ("comment sticker sheet", COMMENT_SHEET, "stickerSheet", COMMENTS),
]

# ------------------------------------------------------------------ anchored calls

ROUND_DRAWABLES = ("LX/1Fnt;", "LX/0HEe;", "LX/0GvU;")
ROUND_DRAWERS = ("LX/1Fnu;", "LX/0HEe;", "LX/0GvU;")
STORY_RING = "LX/11Wv;"
FEED_RING = "LX/11Ww;"
STORY_RINGS = (STORY_RING, FEED_RING)

DATE_CAPTIONS = (
    "Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescVM;",
    "Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescAssem;",
    "Lcom/ss/android/ugc/aweme/feed/assem/desc/LandscapeVideoDescVM;",
    "Lcom/ss/android/ugc/aweme/search/arch/v2/protocol/card/components/mediaplayer/components/desc/ui/SearchMediaTextDescAssem;",
)

ANCHORED_SOURCES: List[Tuple[str, str, str, str, str, str]] = [
    ("bindSticker: ", VIEW, "setOnLongClickListener",
     "(%s)V" % LONG_CLICK, "(%s%s)V" % (VIEW, LONG_CLICK), COMMENTS),
    ("Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;",
     VIEW, "setOnLongClickListener", "(%s)V" % LONG_CLICK,
     "(%s%s)V" % (VIEW, LONG_CLICK), COMMENTS),
    ("[tiktok_logo]", CANVAS, "drawBitmap",
     "(Landroid/graphics/Bitmap;FFLandroid/graphics/Paint;)V",
     "(%sLandroid/graphics/Bitmap;FFLandroid/graphics/Paint;)V" % CANVAS, WATERMARK),
    ("LX/0HCj;", "Landroid/widget/ImageView;", "setImageDrawable",
     "(Landroid/graphics/drawable/Drawable;)V",
     "(Landroid/widget/ImageView;Landroid/graphics/drawable/Drawable;)V", "Ldev/tikflow/Heart;"),
    ("LX/0HEe;", "Landroid/graphics/Canvas;", "clipPath",
     "(Landroid/graphics/Path;)Z", "(Landroid/graphics/Canvas;Landroid/graphics/Path;)Z", AVATAR_SHAPE),
    (STORY_RING, "Landroid/graphics/Canvas;", "drawArc",
     "(Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V",
     "(Landroid/graphics/Canvas;Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V", AVATAR_SHAPE),
    (FEED_RING, "Landroid/graphics/Canvas;", "drawArc",
     "(Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V",
     "(Landroid/graphics/Canvas;Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V", AVATAR_SHAPE),
    ("Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;",
     VIEW, "findViewById", "(I)Landroid/view/View;", "(Landroid/view/View;I)Landroid/view/View;", COMMENTS),
    ("LX/0HCj;", "Lcom/bytedance/tux/icon/TuxIconView;", "setIconRes",
     "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V", "Ldev/tikflow/Heart;"),
    ("LX/0HCj;", "Lcom/bytedance/tux/icon/TuxIconView;", "setTintColor",
     "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V", "Ldev/tikflow/Heart;"),
    ("LX/0oir;", "LX/0oir;", "LIZ",
     "(Ljava/lang/String;Ljava/lang/String;Ljava/util/List;)Landroid/content/ClipData;",
     "(Ljava/lang/String;Ljava/lang/String;Ljava/util/List;)Landroid/content/ClipData;",
     "Ldev/tikflow/CommentClipboard;"),
]

for _anchor in ROUND_DRAWABLES:
    ANCHORED_SOURCES.append((
        _anchor, "Landroid/graphics/Path;", "addCircle",
        "(FFFLandroid/graphics/Path$Direction;)V",
        "(Landroid/graphics/Path;FFFLandroid/graphics/Path$Direction;)V", AVATAR_SHAPE,
    ))
    ANCHORED_SOURCES.append((
        _anchor, "Landroid/graphics/Path;", "reset", "()V",
        "(Landroid/graphics/Path;)V", AVATAR_SHAPE,
    ))

for _anchor in ROUND_DRAWERS:
    ANCHORED_SOURCES.append((
        _anchor, "Landroid/graphics/Canvas;", "drawPath",
        "(Landroid/graphics/Path;Landroid/graphics/Paint;)V",
        "(Landroid/graphics/Canvas;Landroid/graphics/Path;Landroid/graphics/Paint;)V", AVATAR_SHAPE,
    ))

for _anchor in DATE_CAPTIONS:
    ANCHORED_SOURCES.append((
        _anchor, AWEME, "getDesc", "()Ljava/lang/String;",
        "(Ljava/lang/Object;)Ljava/lang/String;", DATES,
    ))

SAFELY = "Ldev/tikflow/Safely;"
for _anchor in ("LX/0TFu;", "LX/0TVv;"):
    ANCHORED_SOURCES.append((
        _anchor, "Landroid/content/Context;", "getString",
        "(I)Ljava/lang/String;", "(Landroid/content/Context;I)Ljava/lang/String;", SAFELY,
    ))

CLASS_ANCHORED_SOURCES = {
    "Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;",
    "LX/0HCj;",
    "LX/0TFu;",
    "LX/0TVv;",
    *ROUND_DRAWABLES,
    *ROUND_DRAWERS,
    *STORY_RINGS,
    *DATE_CAPTIONS,
}

# ------------------------------------------------------------------ models / fields

MODEL_SOURCES: List[Tuple[str, object, str, str, str]] = [
    (TELEPHONY, "getPhoneCount", "()I", "(%s)I" % TELEPHONY, REGION),
    (TELEPHONY, "getActiveModemCount", "()I", "(%s)I" % TELEPHONY, REGION),
    (TELEPHONY, "getPhoneType", "()I", "(%s)I" % TELEPHONY, REGION),
    (SUBSCRIPTIONS, "getActiveSubscriptionInfoCount", "()I", "(%s)I" % SUBSCRIPTIONS, REGION),
    (VIDEO, "getDownloadAddr", "()%s" % URL_MODEL, "(%s)%s" % (VIDEO, URL_MODEL), DOWNLOAD),
    (ACL, "getCode", "()I", "(%s)I" % ACL, DOWNLOAD),
    (ACL, "getShowType", "()I", "(%s)I" % ACL, DOWNLOAD),
    (ACL, "getTranscode", "()I", "(%s)I" % ACL, DOWNLOAD),
    (AWEME, "isPreventDownload", "()Z", "(%s)Z" % AWEME, DOWNLOAD),
    (USER, "isPreventDownload", "()Z", "(%s)Z" % USER, DOWNLOAD),
    (FEED_ITEM_LIST, "getItems", "()%s" % LIST, "(%s)%s" % (FEED_ITEM_LIST, LIST), FEED),
    (ACCOUNT_SERVICE, "getCurUser", "()%s" % USER, "(%s)%s" % (ACCOUNT_SERVICE, USER), ACCOUNT),
    (ACCOUNT_SERVICE, "getCurUserId", "()%s" % STRING, "(%s)%s" % (ACCOUNT_SERVICE, STRING), ACCOUNT),
    (ACCOUNT_SERVICE, "getCurSecUserId", "()%s" % STRING, "(%s)%s" % (ACCOUNT_SERVICE, STRING), ACCOUNT),
    (COMMENT, "getStickerStruct", "()%s" % COMMENT_STICKER, "(Ljava/lang/Object;)%s" % COMMENT_STICKER, COMMENTS),
    (COMMENT_IMAGE, "getCropUrl", "()%s" % URL_MODEL, "(%s)%s" % (COMMENT_IMAGE, URL_MODEL), COMMENTS),
    (COMMENT_IMAGE, "getOriginUrl", "()%s" % URL_MODEL, "(%s)%s" % (COMMENT_IMAGE, URL_MODEL), COMMENTS),
    (USER, "getNickname", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % USER, BADGE),
    ("Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUser;", "getDisplayName", "()Ljava/lang/String;", "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    ("Lcom/ss/android/ugc/aweme/im/common/model/BaseContact;", "getNickName", "()Ljava/lang/String;", "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    ("Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMContact;", "getDisplayName", "()Ljava/lang/String;", "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    ("Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUser;", "getNickName", "()Ljava/lang/String;", "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    (PROFILE_USER, "getNickname", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % PROFILE_USER, BADGE),
    (USER, "getAvatarLarger", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    (USER, "getAvatar300", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    (USER, "getAvatarMedium", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    (USER, "getAvatarThumb", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    ("Landroid/view/Surface;", "setFrameRate", "(FI)V", "(Landroid/view/Surface;FI)V", RATE),
    ("Landroid/view/Surface;", "setFrameRate", "(FII)V", "(Landroid/view/Surface;FII)V", RATE),
    (TEXT_VIEW, "setText", "(%s)V" % CHAR_SEQUENCE, "(%s%s)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),
    (TUX_TEXT, "setText", "(%s)V" % CHAR_SEQUENCE, "(%s%s)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),
    (TUX_TEXT, "setText", "(%sLandroid/widget/TextView$BufferType;)V" % CHAR_SEQUENCE,
     "(%s%sLandroid/widget/TextView$BufferType;)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),
    (TEXT_VIEW, "setText", "(%sLandroid/widget/TextView$BufferType;)V" % CHAR_SEQUENCE,
     "(%s%sLandroid/widget/TextView$BufferType;)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),
    (STREAK_SERVICE, ("LJIJJLI", "streakOf"), "(%sZ)%s" % (STRING, STREAK_DATA),
     "(%s%sZ)%s" % (STREAK_SERVICE, STRING, STREAK_DATA), STREAKS),
    (STREAK_SERVICE, ("LJJJI", "showsStreak"), "(%sZ)Z" % STRING,
     "(%s%sZ)Z" % (STREAK_SERVICE, STRING), STREAKS),
    ("Lcom/ss/android/ugc/aweme/im/streak/impl/StreakService;", ("LJIJJLI", "streakOf"), "(%sZ)%s" % (STRING, STREAK_DATA),
     "(%s%sZ)%s" % (STREAK_SERVICE, STRING, STREAK_DATA), STREAKS),
    ("Lcom/ss/android/ugc/aweme/im/streak/impl/StreakService;", ("LJJJI", "showsStreak"), "(%sZ)Z" % STRING,
     "(%s%sZ)Z" % (STREAK_SERVICE, STRING), STREAKS),
    (MUSIC, "available", "()Z", "(%s)Z" % MUSIC, SOUND),
    (MUSIC, "getMusicStatus", "()I", "(%s)I" % MUSIC, SOUND),
    (MUSIC, "isMuteShare", "()Z", "(%s)Z" % MUSIC, SOUND),
    (MUSIC, "getMuteType", "()I", "(%s)I" % MUSIC, SOUND),
    ("Landroid/view/Window;", "setAttributes", "(Landroid/view/WindowManager$LayoutParams;)V",
     "(Landroid/view/Window;Landroid/view/WindowManager$LayoutParams;)V", BRIGHTNESS),
    ("Landroid/app/Dialog;", "show", "()V", "(Landroid/app/Dialog;)V", "Ldev/tikflow/DownloadChoice;"),
    (VIEW, "setVisibility", "(I)V", "(Landroid/view/View;I)V", RAIL),
    (VIEW, "performHapticFeedback", "(I)Z", "(Landroid/view/View;I)Z", POWER_SAVER),
    (VIEW, "performHapticFeedback", "(II)Z", "(Landroid/view/View;II)Z", POWER_SAVER),
    ("Landroid/os/Vibrator;", "vibrate", "(J)V", "(Landroid/os/Vibrator;J)V", POWER_SAVER),
    ("Landroid/os/Vibrator;", "vibrate", "(Landroid/os/VibrationEffect;)V",
     "(Landroid/os/Vibrator;Landroid/os/VibrationEffect;)V", POWER_SAVER),
    ("Landroid/hardware/SensorManager;", "registerListener",
     "(Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;I)Z",
     "(Landroid/hardware/SensorManager;Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;I)Z", POWER_SAVER),
    ("Landroid/hardware/SensorManager;", "registerListener",
     "(Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;II)Z",
     "(Landroid/hardware/SensorManager;Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;II)Z", POWER_SAVER),
    ("Landroid/hardware/SensorManager;", "registerListener",
     "(Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;ILandroid/os/Handler;)Z",
     "(Landroid/hardware/SensorManager;Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;ILandroid/os/Handler;)Z", POWER_SAVER),
    ("Landroid/hardware/SensorManager;", "registerListener",
     "(Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;IILandroid/os/Handler;)Z",
     "(Landroid/hardware/SensorManager;Landroid/hardware/SensorEventListener;Landroid/hardware/Sensor;IILandroid/os/Handler;)Z", POWER_SAVER),
    ("Landroid/os/PowerManager$WakeLock;", ("acquire", "acquireWakeLock"), "()V",
     "(Landroid/os/PowerManager$WakeLock;)V", POWER_SAVER),
    ("Landroid/os/PowerManager$WakeLock;", ("acquire", "acquireWakeLock"), "(J)V",
     "(Landroid/os/PowerManager$WakeLock;J)V", POWER_SAVER),
    ("Landroid/app/NotificationManager;", "notify", "(ILandroid/app/Notification;)V",
     "(Landroid/app/NotificationManager;ILandroid/app/Notification;)V", "Ldev/tikflow/ModNotifications;"),
    ("Landroid/app/NotificationManager;", "notify", "(Ljava/lang/String;ILandroid/app/Notification;)V",
     "(Landroid/app/NotificationManager;Ljava/lang/String;ILandroid/app/Notification;)V", "Ldev/tikflow/ModNotifications;"),
]

MODEL_STATICS: List[Tuple[str, object, str, str, str]] = [
    (SETTINGS_MANAGER, (name, "flag"), "(%s)%s" % (args, kind), "(%s)%s" % (args, kind), FLAGS)
    for name, args, kind in AB_READERS
] + [
    (SUBSCRIPTIONS, "getDefaultDataSubscriptionId", "()I", "()I", REGION),
    (SUBSCRIPTIONS, "getDefaultVoiceSubscriptionId", "()I", "()I", REGION),
    (SUBSCRIPTIONS, "getDefaultSmsSubscriptionId", "()I", "()I", REGION),
    (SUBSCRIPTIONS, "getActiveDataSubscriptionId", "()I", "()I", REGION),
]

FIELD_SOURCES: List[Tuple[str, str, str, str, str]] = [
    (FEED_ITEM_LIST, "items", LIST, "rawItems", FEED),
    ("Lcom/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList;", "mItems", LIST, "searchItems", FEED),
    (VIDEO_CONTROL, "allowDownload", BOXED_BOOLEAN, "allowDownload", DOWNLOAD),
    (USER, "nickname", STRING, "nickname", BADGE),
    (STICKER_ITEM, "stickerBase", STICKER_BASE, "stickerBase", STREAKS),
    (PHOTO_IMAGE, "ownerWatermarkImage", URL_MODEL, "ownerWatermarkImage", DOWNLOAD),
    (PHOTO_IMAGE, "userWatermarkImage", URL_MODEL, "userWatermarkImage", DOWNLOAD),
]

STATIC_FIELD_SOURCES: List[Tuple[str, str, str, str, str]] = []

# ------------------------------------------------------------------ colours & telephony

COLOUR_SOURCES: List[Tuple[str, str, str, str]] = [
    ("Landroid/content/res/Resources;", "getColor", "(I)I", "(Landroid/content/res/Resources;I)I"),
    ("Landroid/content/res/Resources;", "getColor", "(ILandroid/content/res/Resources$Theme;)I", "(Landroid/content/res/Resources;ILandroid/content/res/Resources$Theme;)I"),
    ("Landroid/content/res/TypedArray;", "getColor", "(II)I", "(Landroid/content/res/TypedArray;II)I"),
    ("Landroid/content/Context;", "getColor", "(I)I", "(Landroid/content/Context;I)I"),
    ("Landroid/content/res/TypedArray;", "getDrawable", "(I)Landroid/graphics/drawable/Drawable;", "(Landroid/content/res/TypedArray;I)Landroid/graphics/drawable/Drawable;"),
    ("Landroid/view/View;", "setBackgroundResource", "(I)V", "(Landroid/view/View;I)V"),
    ("Landroid/content/Context;", "getDrawable", "(I)Landroid/graphics/drawable/Drawable;", "(Landroid/content/Context;I)Landroid/graphics/drawable/Drawable;"),
    ("Landroid/content/res/Resources;", "getDrawable", "(I)Landroid/graphics/drawable/Drawable;", "(Landroid/content/res/Resources;I)Landroid/graphics/drawable/Drawable;"),
    ("Landroid/content/res/Resources;", "getDrawable", "(ILandroid/content/res/Resources$Theme;)Landroid/graphics/drawable/Drawable;", "(Landroid/content/res/Resources;ILandroid/content/res/Resources$Theme;)Landroid/graphics/drawable/Drawable;"),
    ("Landroid/widget/ImageView;", "setImageResource", "(I)V", "(Landroid/widget/ImageView;I)V"),
    ("Landroid/widget/ImageView;", "setImageTintList", "(Landroid/content/res/ColorStateList;)V", "(Landroid/widget/ImageView;Landroid/content/res/ColorStateList;)V"),
    ("Landroid/content/res/Resources;", "openRawResource", "(I)Ljava/io/InputStream;", "(Landroid/content/res/Resources;I)Ljava/io/InputStream;"),
    ("Landroid/content/res/Resources;", "openRawResource", "(ILandroid/util/TypedValue;)Ljava/io/InputStream;", "(Landroid/content/res/Resources;ILandroid/util/TypedValue;)Ljava/io/InputStream;"),
    ("Landroid/content/res/AssetManager;", "open", "(Ljava/lang/String;)Ljava/io/InputStream;", "(Landroid/content/res/AssetManager;Ljava/lang/String;)Ljava/io/InputStream;"),
    ("Landroid/content/res/AssetManager;", "open", "(Ljava/lang/String;I)Ljava/io/InputStream;", "(Landroid/content/res/AssetManager;Ljava/lang/String;I)Ljava/io/InputStream;"),
    ("Landroid/view/View;", "setAlpha", "(F)V", "(Landroid/view/View;F)V"),
    ("Landroid/content/res/Resources;", "getColorStateList", "(I)Landroid/content/res/ColorStateList;", "(Landroid/content/res/Resources;I)Landroid/content/res/ColorStateList;"),
    ("Landroid/content/res/TypedArray;", "getColorStateList", "(I)Landroid/content/res/ColorStateList;", "(Landroid/content/res/TypedArray;I)Landroid/content/res/ColorStateList;"),
    ("Landroid/view/Window;", "setStatusBarColor", "(I)V", "(Landroid/view/Window;I)V"),
    ("Landroid/view/Window;", "setNavigationBarColor", "(I)V", "(Landroid/view/Window;I)V"),
    ("Landroid/widget/TextView;", "setHintTextColor", "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Landroid/graphics/drawable/Drawable;", "setTint", "(I)V", "(Landroid/graphics/drawable/Drawable;I)V"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setColors", "([I)V", "(Landroid/graphics/drawable/GradientDrawable;[I)V"),
    ("Landroid/graphics/Paint;", "setColor", "(I)V", "(Landroid/graphics/Paint;I)V"),
    ("Landroid/text/TextPaint;", "setColor", "(I)V", "(Landroid/graphics/Paint;I)V"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setColor", "(I)V", "(Landroid/graphics/drawable/GradientDrawable;I)V"),
    ("Landroid/widget/ImageView;", "setColorFilter", "(I)V", "(Landroid/widget/ImageView;I)V"),
    ("Landroid/widget/ImageView;", "setColorFilter", "(ILandroid/graphics/PorterDuff$Mode;)V", "(Landroid/widget/ImageView;ILandroid/graphics/PorterDuff$Mode;)V"),
    ("Landroid/widget/TextView;", "setTextColor", "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColor", "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setHintTextColor", "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Landroid/view/View;", "setBackgroundColor", "(I)V", "(Landroid/view/View;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColorRes", "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Lcom/bytedance/tux/icon/TuxIconView;", "setTintColorRes", "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V"),
    ("Lcom/bytedance/tux/icon/TuxIconView;", "setTintColor", "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V"),
    ("Lcom/bytedance/tux/icon/TuxIconView;", "setColor", "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V"),
    ("Landroid/graphics/drawable/Drawable;", "setTintList", "(Landroid/content/res/ColorStateList;)V", "(Landroid/graphics/drawable/Drawable;Landroid/content/res/ColorStateList;)V"),
    ("Landroid/view/View;", "setBackgroundTintList", "(Landroid/content/res/ColorStateList;)V", "(Landroid/view/View;Landroid/content/res/ColorStateList;)V"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setColor", "(Landroid/content/res/ColorStateList;)V", "(Landroid/graphics/drawable/GradientDrawable;Landroid/content/res/ColorStateList;)V"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setStroke", "(II)V", "(Landroid/graphics/drawable/GradientDrawable;II)V"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setStroke", "(ILandroid/content/res/ColorStateList;)V", "(Landroid/graphics/drawable/GradientDrawable;ILandroid/content/res/ColorStateList;)V"),
    ("Landroid/widget/TextView;", "setTextColor", "(Landroid/content/res/ColorStateList;)V", "(Landroid/widget/TextView;Landroid/content/res/ColorStateList;)V"),
    ("Landroid/widget/TextView;", "setHintTextColor", "(Landroid/content/res/ColorStateList;)V", "(Landroid/widget/TextView;Landroid/content/res/ColorStateList;)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColor", "(Landroid/content/res/ColorStateList;)V", "(Landroid/widget/TextView;Landroid/content/res/ColorStateList;)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setHintTextColor", "(Landroid/content/res/ColorStateList;)V", "(Landroid/widget/TextView;Landroid/content/res/ColorStateList;)V"),
]

COLOUR_STATICS: List[Tuple[str, str, str]] = [
    ("Landroid/content/res/ColorStateList;", "valueOf", "(I)Landroid/content/res/ColorStateList;"),
]

TARGETS: List[Tuple[str, str, str]] = [
    ("getSimCountryIso", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getNetworkCountryIso", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getSimOperator", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getNetworkOperator", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getSimOperatorName", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getNetworkOperatorName", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getSimState", "()I", "(%s)I" % TELEPHONY),
    ("getSimState", "(I)I", "(%sI)I" % TELEPHONY),
    ("hasIccCard", "()Z", "(%s)Z" % TELEPHONY),
    ("isNetworkRoaming", "()Z", "(%s)Z" % TELEPHONY),
    ("getSimCarrierId", "()I", "(%s)I" % TELEPHONY),
]

FORCED_FALSE: List[Tuple[str, str]] = [
    ("com/bytedance/lobby/google/GoogleAuth", "isAvailable()Z"),
]


def telephony_rules() -> List[Tuple[str, "re.Pattern[str]", str]]:
    out = []
    for name, original, replacement in TARGETS:
        pattern = re.compile(
            r"invoke-virtual(/range)? (\{[^}]*\}), %s->%s%s"
            % (re.escape(TELEPHONY), name, re.escape(original))
        )
        target = r"invoke-static\1 \2, %s->%s%s" % (REGION, name, replacement)
        out.append((name + original, pattern, target))
    return out


def accent_rules() -> List[Tuple[str, "re.Pattern[str]", str]]:
    out = []
    literal = "-0x%x" % ((1 << 32) - TIKTOK_PINK) if TIKTOK_PINK > 0x7FFFFFFF else "0x%x" % TIKTOK_PINK
    out.append((
        "the pink itself",
        re.compile(r"^(\s*)const ([vp]\d+), %s$" % re.escape(literal), re.MULTILINE),
        r"\1invoke-static {}, %s->accent()I\n\n\1move-result \2" % ACCENT,
    ))
    for owner, name, original, replacement in COLOUR_SOURCES:
        out.append((
            "%s->%s%s" % (owner.split("/")[-1][:-1], name, original),
            re.compile(r"invoke-virtual(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), name, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (ACCENT, name, replacement),
        ))
    for owner, name, signature in COLOUR_STATICS:
        out.append((
            "%s->%s" % (owner.split("/")[-1][:-1], name),
            re.compile(r"invoke-static(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), name, re.escape(signature))),
            r"invoke-static\1 \2, %s->%s%s" % (ACCENT, name, signature),
        ))
    out.append((
        "feed Lottie setAnimation",
        re.compile(r"invoke-virtual(/range)? (\{[^}]*\}), LX/1HkT;->setAnimation\(Ljava/lang/String;\)V"),
        r"invoke-static\1 \2, %s->setAnimation(Ljava/lang/Object;Ljava/lang/String;)V" % ACCENT,
    ))
    return out


def model_rules(found: Optional[Dict[str, Tuple[str, str]]] = None) -> List[Tuple[str, "re.Pattern[str]", str]]:
    found = found or {}
    out = []
    for owner, name, original, replacement, target in MODEL_SOURCES:
        theirs, ours = name if isinstance(name, tuple) else (name, name)
        out.append((
            "%s->%s" % (owner.rsplit("/", 1)[-1][:-1], theirs),
            re.compile(r"invoke-(?:virtual|interface)(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), theirs, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, ours, replacement),
        ))
    for owner, name, original, replacement, target in MODEL_STATICS:
        theirs, ours = name if isinstance(name, tuple) else (name, name)
        out.append((
            "%s->%s" % (owner.rsplit("/", 1)[-1][:-1], theirs),
            re.compile(r"invoke-static(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), theirs, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, ours, replacement),
        ))
    for label, descriptor, ours, target in DISCOVERED_VIRTUALS:
        hit = found.get(label)
        if hit is None:
            continue
        owner, theirs = hit
        out.append((
            label,
            re.compile(r"invoke-virtual(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), re.escape(theirs), re.escape(descriptor))),
            r"invoke-static\1 \2, %s->%s%s"
            % (target, ours, "(Ljava/lang/Object;" + descriptor[1:]),
        ))
    for label, descriptor, ours, target in DISCOVERED_STATICS:
        hit = found.get(label)
        if hit is None:
            continue
        owner, theirs = hit
        out.append((
            label,
            re.compile(r"invoke-static(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), re.escape(theirs), re.escape(descriptor))),
            r"invoke-static\1 \2, %s->%s%s" % (target, ours, descriptor),
        ))
    for name, original, replacement, target in WILD_SOURCES:
        out.append((
            "%s (any owner)" % name,
            re.compile(r"invoke-(?:virtual|interface)(/range)? (\{[^}]*\}), L[^;]+;->%s%s"
                       % (name, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, name, replacement),
        ))
    for owner, field, kind, name, target in FIELD_SOURCES:
        read = field_get_opcode(kind, static=False)
        took = "move-result-wide" if kind in ("J", "D") else ("move-result" if read != "iget-object" else "move-result-object")
        def _field_repl(
            m: re.Match,
            _t: str = target,
            _n: str = name,
            _o: str = owner,
            _k: str = kind,
            _took: str = took,
        ) -> str:
            indent, dst, recv = m.group(1), m.group(2), m.group(3)
            reg_num = int(recv[1:]) if recv[1:].isdigit() else 0
            invoke = (
                "invoke-static/range {%s .. %s}" % (recv, recv)
                if reg_num > 15
                else "invoke-static {%s}" % recv
            )
            return "%s%s, %s->%s(%s)%s\n\n%s%s %s" % (
                indent, invoke, _t, _n, _o, _k, indent, _took, dst,
            )
        out.append((
            "%s.%s" % (owner.rsplit("/", 1)[-1][:-1], field),
            re.compile(r"^(\s*)%s ([vp]\d+), ([vp]\d+), %s->%s:%s$"
                       % (read, re.escape(owner), re.escape(field), re.escape(kind)),
                       re.MULTILINE),
            _field_repl,
        ))
    for owner, field, kind, name, target in STATIC_FIELD_SOURCES:
        read = field_get_opcode(kind, static=True)
        took = "move-result-wide" if kind in ("J", "D") else ("move-result" if read != "sget-object" else "move-result-object")
        out.append((
            "%s.%s" % (owner.rsplit("/", 1)[-1][:-1], field),
            re.compile(r"^(\s*)%s ([vp]\d+), %s->%s:%s$"
                       % (read, re.escape(owner), re.escape(field), re.escape(kind)),
                       re.MULTILINE),
            r"\1invoke-static {}, %s->%s()%s\n\n\1%s \2" % (target, name, kind, took),
        ))
    return out


def anchored_rules() -> List[Tuple[str, str, "re.Pattern[str]", str]]:
    out = []
    for anchor, owner, name, original, replacement, target in ANCHORED_SOURCES:
        out.append((
            anchor,
            "%s->%s (in the class marked %s)" % (owner.rsplit("/", 1)[-1][:-1], name, anchor),
            re.compile(r"invoke-%s(/range)? (\{[^}]*\}), %s->%s%s"
                       % ("static" if owner == "LX/0oir;" else "virtual",
                          re.escape(owner), name, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, name, replacement),
        ))
    owner = "    invoke-static/range {p0 .. p0}, %s->owner(Ljava/lang/Object;)V\n" % AVATAR_SHAPE
    for anchor in ROUND_DRAWERS + STORY_RINGS:
        out.append((
            anchor,
            SPIN_LABEL,
            re.compile(
                r"(?m)^(?:%s)?(    invoke-(?:virtual|static)(?:/range)? \{[^}]*\}, "
                r"(?:Landroid/graphics/Canvas;|%s)->(?:drawPath|clipPath|drawArc)\()"
                % (re.escape(owner), re.escape(AVATAR_SHAPE))
            ),
            owner.replace("\\", "\\\\") + r"\1",
        ))
    return out


_TELEPHONY_RULES = telephony_rules()
_TELEPHONY_NEEDLES = [required_literal(p) for _l, p, _r in _TELEPHONY_RULES]
_ACCENT_RULES = accent_rules()
_ACCENT_NEEDLES = [required_literal(p) for _l, p, _r in _ACCENT_RULES]
_ANCHORED_RULES = anchored_rules()
