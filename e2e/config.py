"""Shared configuration and EN/AR selector dictionaries for ONVO E2E tests."""
import os

ANDROID_DEBUG_APP = "me.onvo.onvo.kmp.dev"
ANDROID_ACTIVITY = "me.onvo.composeApp.MainActivity"
IOS_BUNDLE_ID = "me.onvo.ONVO"

# Match labels from apps/ios/Sources/Resources/Localization/{en,ar}.json and KMP aliases.
LABELS = {
    "en": {
        "auth_markers": (
            "onvo",
            "sign in",
            "log in",
            "continue with google",
            "continue with apple",
            "continue with x",
            "create account",
            "sign up",
            "welcome back",
            "username",
            "email",
        ),
        "demo_entry": (
            "try demo",
            "demo",
            "continue as guest",
            "browse as guest",
            "guest",
            "explore without",
            "skip",
        ),
        "tab_timeline": ("timeline", "home", "onvo home"),
        "tab_discover": ("discover", "search", "explore"),
        "tab_inbox": ("inbox", "messages"),
        "tab_notifications": ("notifications", "alerts"),
        "tab_profile": ("profile", "account", "me"),
        "settings": ("settings",),
        "profile_menu": ("more", "ellipsis", "menu", "options", "settings"),
        "dms": ("messages", "direct messages", "dm", "paperplane"),
        "premium": ("onvo plus", "plus", "premium"),
        "compose": ("compose", "new post", "square.and.pencil"),
        "post_submit": ("post", "publish", "send"),
        "cancel": ("cancel", "إلغاء"),
        "appearance": (
            "appearance & language",
            "theme and language",
            "appearance",
            "theme",
            "language",
            "slider.horizontal.3",
        ),
        "theme_light": ("light", "فاتح"),
        "theme_dark": ("dark", "داكن"),
        "arabic": ("العربية", "arabic"),
        "english": ("english",),
        "done": ("done", "تم", "close", "إغلاق"),
        "ok_alert": ("ok", "dismiss", "done", "حسناً", "موافق"),
        "back": ("back to sign in", "back", "close", "navigate up", "timeline", "discover", "inbox", "notifications", "profile"),
        "sign_in_submit": ("sign in", "log in"),
        "forgot_password": ("forgot password", "forgot password?", "reset password"),
        "sign_up_switch": ("create an account", "sign up", "create account"),
        "sign_in_switch": ("sign in", "log in", "back to sign in"),
        "identifier_field": ("username, email, or phone", "you@example.com or username", "username or email", "username", "email"),
        "password_field": ("your password", "password", "enter password"),
        "bookmarks": ("bookmarks", "bookmark"),
        "share": ("share", "share post", "share profile"),
        "share_as_card": ("card", "share as card"),
        "share_as_link": ("link", "share as link"),
        "save_image": ("save image", "save", "photos"),
        "like": ("like",),
        "repost": ("repost",),
        "reply": ("reply",),
        "topic_tech": ("technology", "tech"),
        "search_field": ("search", "search people", "search users", "search…"),
        "seg_inbox": ("inbox",),
        "seg_archive": ("archive",),
        "seg_sent": ("sent",),
        "dm_input": ("message", "write a message", "type a message", "message…"),
        "send_btn": ("send", "paperplane.fill", "arrow.up"),
        "notif_all": ("all",),
        "notif_replies": ("replies",),
        "notif_likes": ("likes",),
        "notif_follows": ("follows",),
        "edit_profile": ("edit profile", "profile"),
        "followers": ("followers",),
        "following": ("following",),
        "settings_account": ("account", "your account"),
        "settings_safety": ("safety", "safety & privacy", "privacy & safety"),
        "blocked_words": ("blocked words",),
        "sign_out": ("sign out", "log out"),
    },
    "ar": {
        "auth_markers": (
            "onvo",
            "تسجيل الدخول",
            "إنشاء حساب",
            "مرحبًا",
            "اسم المستخدم",
            "البريد الإلكتروني",
        ),
        "tab_timeline": ("الموجز", "التايم لاين", "الرئيسية"),
        "tab_discover": ("بحث", "اكتشف", "استكشاف"),
        "tab_inbox": ("الوارد", "الرسائل"),
        "tab_notifications": ("الإشعارات",),
        "tab_profile": ("الملف الشخصي", "الحساب"),
        "settings": ("الإعدادات",),
        "profile_menu": ("المزيد", "القائمة", "الإعدادات", "ellipsis"),
        "dms": ("الرسائل", "الرسائل المباشرة", "paperplane"),
        "compose": ("منشور جديد", "إنشاء", "كتابة", "compose", "square.and.pencil"),
        "appearance": ("المظهر واللغة", "السمة واللغة", "السمة", "اللغة", "المظهر", "slider.horizontal.3"),
        "theme_light": ("فاتح", "light"),
        "theme_dark": ("داكن", "dark"),
        "arabic": ("العربية",),
        "english": ("english",),
        "done": ("تم", "done", "إغلاق", "close"),
        "cancel": ("إلغاء", "cancel"),
        "back": ("رجوع", "إغلاق", "عودة", "الموجز", "الوارد"),
        "sign_out": ("تسجيل الخروج",),
    },
}


def row() -> str:
    return os.environ["ONVO_ROW"].strip().lower()


def e2e_mode() -> str:
    explicit = os.environ.get("ONVO_E2E_MODE", "").strip().lower()
    if explicit:
        return explicit
    if os.environ.get("ONVO_E2E_DEMO", "").strip() == "0" and os.environ.get("ONVO_E2E_IDENTIFIER"):
        return "live"
    return "smoke"


def app_id() -> str:
    return os.environ.get("ONVO_APP") or (
        IOS_BUNDLE_ID if row() == "ios" else ANDROID_DEBUG_APP
    )


def device_id() -> str:
    return os.environ.get("ONVO_DEVICE") or (
        "onvo-sim" if row() == "ios" else "emulator-5554"
    )
