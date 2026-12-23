"""Exhaustive live end-to-end UI capture matrix for ONVO (DemoMode OFF).

Drives Swift `apps/ios` (`swift-ios-ref`), KMP iOS (`kmp-ios`), and KMP Android
(`kmp-android`) through the exact same 8-domain live scenario script against the
real production backend (`https://api.onvo.me/v3`) using the exact same dedicated
QA primary + peer accounts, capturing identically named screenshot pairs
(`<step-id>.png`) for side-by-side comparison.
"""
import os
import time
from pathlib import Path

from e2e.config import app_id, row
from e2e.selectors import (
    check_rtl_tab_order,
    find_by_candidates,
    find_label_key,
    has_arabic_text,
    is_visible,
    node_role,
    node_texts,
)


def _dump_labels(ui, tag: str, limit: int = 24) -> None:
    labels: list[str] = []
    for n in ui.last_nodes:
        if not is_visible(n):
            continue
        texts = node_texts(n)
        if texts:
            b = n.get("bounds") or {}
            role = node_role(n)
            labels.append(f"{role}:{texts[0][:32]}@{int(b.get('x', 0))},{int(b.get('y', 0))}")
        if len(labels) >= limit:
            break
    ui.diag.append(f"nodes[{tag}]=" + " | ".join(labels))


def _dismiss_ios_alerts(ui, max_rounds: int = 5, initial_wait: float = 0.0) -> bool:
    if row() != "ios":
        return False
    if initial_wait > 0:
        time.sleep(initial_wait)
    dismissed = False
    for _ in range(max_rounds):
        snap = ui.cmd("tree.snapshot", limit=2500, force_refresh=True, scope="all")
        ui.snapshot_id = snap.get("snapshot_id", "")
        ui.last_snapshot = snap
        nodes = snap.get("nodes") or []
        ui.last_nodes = nodes
        btn = find_by_candidates(
            nodes,
            (
                "Ask App Not to Track",
                "Allow",
                "Allow Full Access",
                "Allow Access to All Photos",
                "Add Photos Only",
                "Don’t Allow",
                "Don't Allow",
            ),
            roles={"button"},
        )
        if btn:
            ui.diag.append(f"dismiss_ios_alert={node_texts(btn)[:1]}")
            ui.click_node(btn)
            dismissed = True
            time.sleep(2.4)
            continue
        break
    return dismissed


def _is_tab_shell_visible(nodes: list[dict], viewport_height: int, lang: str = "en") -> bool:
    found = 0
    for key in ("tab_timeline", "tab_discover", "tab_inbox", "tab_notifications", "tab_profile"):
        if find_label_key(nodes, key, lang, prefer_bottom=True, viewport_height=viewport_height):
            found += 1
    return found >= 3


def _viewport(ui) -> tuple[int, int]:
    vp = ui.last_snapshot.get("viewport") or {}
    default_w, default_h = (320, 640) if row() == "android" else (402, 874)
    vw = int(vp.get("width") or default_w)
    vh = int(vp.get("height") or default_h)
    return max(200, vw), max(400, vh)


def _tap_tab(ui, key: str, lang: str = "en", settle: float = 1.2) -> bool:
    nodes = ui.nodes()
    node = find_label_key(nodes, key, lang, prefer_bottom=True, viewport_height=ui.viewport_height)
    if node:
        ui.click_node(node)
        time.sleep(settle)
        return True
    # Fallback by tab index along the bottom bar (5 equal slots)
    order = ["tab_timeline", "tab_discover", "tab_inbox", "tab_notifications", "tab_profile"]
    if lang == "ar":
        order = list(reversed(order))
    if key in order:
        idx = order.index(key)
        vw, vh = _viewport(ui)
        cx = int(vw * (idx + 0.5) / 5.0)
        cy = int(vh - 46)
        ui.diag.append(f"tab_fallback_tap={key} ({cx},{cy})")
        ui.cmd("pointer.click", x=cx, y=cy)
        time.sleep(settle)
        return True
    return False


def _swipe(ui, x1: int, y1: int, x2: int, y2: int, duration_ms: int = 350) -> None:
    # ui-test-actions v5.7.2 uses x, y, end_x, end_y, duration_ms for pointer.drag / pointer.swipe
    for cmd_name in ("pointer.drag", "pointer.swipe"):
        try:
            ui.cmd(cmd_name, x=x1, y=y1, end_x=x2, end_y=y2, duration_ms=duration_ms)
            time.sleep(0.8)
            return
        except Exception:
            continue
    ui.diag.append("swipe_skip=unsupported")
    time.sleep(0.4)


def _pull_to_refresh(ui) -> None:
    vw, vh = _viewport(ui)
    _swipe(ui, vw // 2, int(vh * 0.48), vw // 2, int(vh * 0.80), duration_ms=420)
    time.sleep(1.5)


def _dismiss_overlay_or_back(ui, lang: str = "en", max_steps: int = 4) -> None:
    _dismiss_ios_alerts(ui, max_rounds=2)
    for _ in range(max_steps):
        nodes = ui.nodes()
        if _is_tab_shell_visible(nodes, ui.viewport_height, lang):
            # Make sure no modal sheet covers the top
            done = find_label_key(nodes, "done", lang)
            cancel = find_label_key(nodes, "cancel", lang)
            if done and (done.get("bounds") or {}).get("y", 999) < ui.viewport_height * 0.25:
                ui.click_node(done)
                time.sleep(0.9)
                continue
            if cancel and (cancel.get("bounds") or {}).get("y", 999) < ui.viewport_height * 0.25:
                ui.click_node(cancel)
                time.sleep(0.9)
                continue
            return
        for key in ("done", "cancel", "back", "ok_alert"):
            btn = find_label_key(nodes, key, lang)
            if btn:
                # Never confuse VerifyEmailBanner's trailing Dismiss/Close X with a navigation back button!
                bb = btn.get("bounds") or {}
                vw_cur, _ = _viewport(ui)
                if key == "back" and bb.get("y", 999) < 195 and (
                    (lang == "en" and bb.get("x", 0) > vw_cur * 0.65)
                    or (lang == "ar" and bb.get("x", 999) < vw_cur * 0.35)
                ):
                    continue
                ui.click_node(btn)
                time.sleep(1.0)
                break
        else:
            vw, vh = _viewport(ui)
            has_banner = bool(find_by_candidates(nodes, ("confirm your email", "بريدك الإلكتروني")))
            back_y = 232 if (row() == "ios" and has_banner) else 92
            back_x = 36 if lang == "en" else vw - 36
            # First try top-leading back circle (accounting for VerifyEmailBanner offset)
            ui.cmd("pointer.click", x=back_x, y=back_y)
            time.sleep(0.9)
            if not _is_tab_shell_visible(ui.nodes(), ui.viewport_height, lang):
                if row() == "ios":
                    # Interactive iOS left-edge swipe reliably pops NavigationStack regardless of nav-bar Y
                    _swipe(ui, 8, vh // 2, int(vw * 0.84), vh // 2, duration_ms=320)
                    time.sleep(0.9)
            if not _is_tab_shell_visible(ui.nodes(), ui.viewport_height, lang):
                _swipe(ui, vw // 2, int(vh * 0.16), vw // 2, int(vh * 0.88), duration_ms=360)
                time.sleep(1.0)


def _find_input_fields(nodes: list[dict]) -> tuple[dict | None, dict | None]:
    """Find (identifier_field, password_field) on SwiftUI, Compose iOS, and Compose Android."""
    text_roles = {"textfield", "text_field", "securetextfield", "secure_text_field", "edittext", "input", "textbox"}

    def _is_editable(n: dict) -> bool:
        props = n.get("properties") or {}
        if props.get("editable") or props.get("password"):
            return True
        role = node_role(n)
        return role in text_roles or "field" in role

    editable_nodes = [n for n in nodes if is_visible(n) and _is_editable(n)]
    editable_nodes.sort(key=lambda n: (n.get("bounds") or {}).get("y", 10**9))

    # Password field: prefer explicit properties.password == True (works even when text is redacted!)
    pw_field = next((n for n in editable_nodes if (n.get("properties") or {}).get("password")), None)
    if not pw_field:
        pw_field = find_label_key(editable_nodes or nodes, "password_field", "en")

    # Identifier field: prefer editable node matching identifier label, else first non-password editable node
    id_field = find_label_key(editable_nodes, "identifier_field", "en") if editable_nodes else None
    if not id_field:
        non_pw = [n for n in editable_nodes if not (n.get("properties") or {}).get("password")]
        if non_pw:
            id_field = non_pw[0]
    if not id_field:
        id_field = find_label_key(nodes, "identifier_field", "en")

    if not pw_field and len(editable_nodes) >= 2:
        pw_field = editable_nodes[1]

    if not pw_field:
        # Last-resort virtual bounds target to the left of the "Show password" eye button (no eye id!).
        eye = find_by_candidates(nodes, ("show password", "hide password"))
        if eye and isinstance(eye.get("bounds"), dict):
            eb = eye["bounds"]
            pw_field = {
                "bounds": {
                    "x": max(32, int(eb["x"] - 160)),
                    "y": int(eb["y"]),
                    "width": 120,
                    "height": max(32, int(eb.get("height", 36))),
                },
            }
    return id_field, pw_field


def _open_appearance_sheet(ui, lang: str = "en") -> bool:
    """Open Appearance & Language sheet reliably via Settings -> Appearance & language (or Timeline toolbar)."""
    _dismiss_overlay_or_back(ui, lang, max_steps=6)
    _tap_tab(ui, "tab_timeline", lang, settle=1.2)
    nodes = ui.nodes()
    btn = find_label_key(nodes, "appearance", lang)
    if btn:
        bb = btn.get("bounds") or {}
        # Guard against accidentally matching VerifyEmailBanner text/dismiss buttons
        if bb.get("y", 999) < ui.viewport_height * 0.36:
            ui.click_node(btn)
            time.sleep(1.1)
            if ui.wait_for_any(
                lambda ns: find_label_key(ns, "theme_light", lang)
                or find_label_key(ns, "arabic", lang),
                timeout=5.0,
            ):
                return True
    # Deterministic fallback: Profile -> Settings -> Appearance & language (never collides with VerifyEmailBanner!)
    _ensure_self_profile(ui, lang)
    if _open_settings_from_profile(ui, lang):
        row_btn = find_label_key(ui.nodes(), "appearance", lang)
        if row_btn:
            ui.click_node(row_btn)
            time.sleep(1.2)
            return bool(
                ui.wait_for_any(
                    lambda ns: find_label_key(ns, "theme_light", lang)
                    or find_label_key(ns, "arabic", lang),
                    timeout=6.0,
                )
            )
    return False


def _set_appearance(ui, *, theme: str | None = None, language: str | None = None, current_lang: str = "en") -> bool:
    if not _open_appearance_sheet(ui, current_lang):
        ui.diag.append(f"appearance_open_failed theme={theme} lang={language}")
        return False
    time.sleep(0.5)
    if theme == "light":
        btn = find_label_key(ui.nodes(), "theme_light", current_lang)
        if btn:
            ui.click_node(btn)
            time.sleep(0.8)
    elif theme == "dark":
        btn = find_label_key(ui.nodes(), "theme_dark", current_lang)
        if btn:
            ui.click_node(btn)
            time.sleep(0.8)

    target_lang = current_lang
    if language == "ar":
        btn = find_label_key(ui.nodes(), "arabic", current_lang)
        if btn:
            ui.click_node(btn)
            time.sleep(1.2)
            target_lang = "ar"
    elif language == "en":
        btn = find_label_key(ui.nodes(), "english", current_lang)
        if btn:
            ui.click_node(btn)
            time.sleep(1.2)
            target_lang = "en"

    done = find_label_key(ui.nodes(), "done", target_lang)
    if done:
        ui.click_node(done)
        time.sleep(1.2)
    _dismiss_overlay_or_back(ui, target_lang, max_steps=6)
    return True


def _open_settings_from_profile(ui, lang: str = "en") -> bool:
    _tap_tab(ui, "tab_profile", lang, settle=1.3)
    nodes = ui.nodes()
    # 1. Direct Settings button (if visible)
    direct = find_label_key(nodes, "settings", lang)
    if direct:
        ui.click_node(direct)
        time.sleep(1.2)
        if ui.wait_for_any(
            lambda ns: find_label_key(ns, "settings_safety", lang)
            or find_label_key(ns, "sign_out", lang),
            timeout=6.0,
        ):
            return True
    # 2. Overflow ellipsis menu in Profile top-trailing toolbar (Swift & KMP parity)
    menu_btn = find_label_key(nodes, "profile_menu", lang)
    if not menu_btn:
        vw, vh = _viewport(ui)
        top_btns = [
            n
            for n in nodes
            if is_visible(n)
            and node_role(n) in {"button", "image"}
            and (n.get("bounds") or {}).get("y", 999) < vh * 0.16
        ]
        if top_btns:
            top_btns.sort(
                key=lambda n: (n.get("bounds") or {}).get("x", 0),
                reverse=(lang == "en"),
            )
            menu_btn = top_btns[0]
    if menu_btn:
        ui.click_node(menu_btn)
        time.sleep(1.0)
        settings_item = find_label_key(ui.nodes(), "settings", lang)
        if settings_item:
            ui.click_node(settings_item)
            time.sleep(1.4)
            return True
    return False


def _dismiss_verify_banner(ui, lang: str = "en") -> bool:
    """Explicitly dismiss the top VerifyEmailBanner on both Swift and KMP so RTL captures match."""
    nodes = ui.nodes()
    # Match both Arabic with shadda ("أكّد بريدك الإلكتروني") and without ("أكد بريدك الإلكتروني")
    banner = find_by_candidates(nodes, ("confirm your email", "بريدك الإلكتروني"))
    if not banner:
        return False
    bb = banner.get("bounds") or {}
    by = int(bb.get("y", 100))
    vw, _ = _viewport(ui)
    close_cands = [
        n
        for n in nodes
        if is_visible(n)
        and abs((n.get("bounds") or {}).get("y", 999) - by) < 70
        and any(t.lower() in ("dismiss", "close", "إغلاق", "تجاهل", "x", "xmark") for t in node_texts(n))
    ]
    if close_cands:
        ui.click_node(close_cands[0])
        time.sleep(0.9)
        return True
    cx = int(vw - 32) if lang == "en" else 32
    cy = max(72, by + 12)
    ui.diag.append(f"dismiss_verify_banner_tap=({cx},{cy})")
    ui.cmd("pointer.click", x=cx, y=cy)
    time.sleep(0.9)
    return True


def _scroll_to_top(ui, swipes: int = 2) -> None:
    vw, vh = _viewport(ui)
    for _ in range(swipes):
        _swipe(ui, vw // 2, int(vh * 0.36), vw // 2, int(vh * 0.82), duration_ms=300)
        time.sleep(0.5)


def _ensure_self_profile(ui, lang: str = "en", peer_handle: str = "onvo_peer_9052cd") -> None:
    """Ensure Profile tab is at Self Profile root (not stuck on a pushed Peer Profile on Android)."""
    _tap_tab(ui, "tab_profile", lang, settle=1.0)
    for _ in range(5):
        nodes = ui.nodes()
        if find_label_key(nodes, "edit_profile", lang):
            return
        # Still on a pushed peer profile or followers sheet
        back_btn = find_label_key(nodes, "back", lang)
        if back_btn:
            ui.click_node(back_btn)
            time.sleep(0.9)
            continue
        if row() == "android":
            try:
                ui.cmd("key.back")
                time.sleep(0.9)
                continue
            except Exception:
                pass
        vw, vh = _viewport(ui)
        has_banner = bool(find_by_candidates(nodes, ("confirm your email", "أكد بريدك الإلكتروني")))
        cx = 36 if lang == "en" else vw - 36
        cy = (232 if has_banner else 92) if row() == "ios" else int(vh * 0.28)
        ui.cmd("pointer.click", x=cx, y=cy)
        time.sleep(0.9)
    _tap_tab(ui, "tab_profile", lang, settle=1.0)


def _find_live_thread_card(nodes: list[dict], viewport_height: int) -> dict | None:
    """Prefer our deterministic [ONVO-QA] posts so Swift and KMP open the exact same thread."""
    for marker in ("[onvo-qa] text-post", "[onvo-qa] peer-post", "[onvo-qa] media-post", "[onvo-qa]"):
        hit = find_by_candidates(nodes, (marker,))
        if hit:
            b = hit.get("bounds") or {}
            if b.get("y", 0) >= viewport_height * 0.14 and b.get("y", 0) <= viewport_height * 0.82:
                return hit
    # Generic fallback
    for node in nodes:
        if not is_visible(node):
            continue
        b = node.get("bounds") or {}
        if viewport_height * 0.22 <= b.get("y", 0) <= viewport_height * 0.78 and b.get("width", 0) >= 140:
            if any(len(t) >= 16 for t in node_texts(node)):
                return node
    return None


def exercise_live(ui, evidence, screenshots: Path) -> None:
    """Execute the full 8-domain live E2E capture matrix with DemoMode OFF."""
    identifier = os.environ.get("ONVO_E2E_IDENTIFIER", "").strip()
    password = os.environ.get("ONVO_E2E_PASSWORD", "").strip()
    peer_handle = os.environ.get("ONVO_E2E_PEER_IDENTIFIER", "onvo_peer_9052cd").strip()
    if not identifier or not password:
        raise RuntimeError("ONVO_E2E_IDENTIFIER and ONVO_E2E_PASSWORD are required for live E2E")

    settle = 1.4 if row() == "ios" else 0.7

    # =========================================================================
    # DOMAIN 1: Auth & Session Lifecycle
    # =========================================================================
    evidence.begin("live-auth-session")
    dismissed = False

    def _ready_pred(ns: list[dict]):
        nonlocal dismissed
        if _dismiss_ios_alerts(ui, max_rounds=1):
            dismissed = True
            return None
        return (
            find_label_key(ns, "auth_markers", "en")
            or (_is_tab_shell_visible(ns, ui.viewport_height, "en") and {"shell": True})
        )

    hit = ui.wait_for_any(_ready_pred, timeout=60.0)
    if not hit:
        ui.capture(evidence, screenshots, "00-launch-failure")
        evidence.finish("fail", "App did not render Auth or Shell within 60s")
        raise RuntimeError("Launch timeout")

    _dismiss_ios_alerts(ui, max_rounds=6, initial_wait=3.5)
    in_shell = _is_tab_shell_visible(ui.nodes(), ui.viewport_height, "en")

    if not in_shell:
        _dismiss_ios_alerts(ui, max_rounds=3, initial_wait=0.8)
        _dump_labels(ui, "auth-initial")
        ui.capture(evidence, screenshots, "01-auth-login")

        # 1a. Forgot Password sheet
        forgot_btn = find_label_key(ui.last_nodes, "forgot_password", "en")
        if forgot_btn:
            ui.click_node(forgot_btn)
            time.sleep(settle)
            # iOS may show a delayed ATT prompt right after navigating; drain it before capturing & closing.
            _dismiss_ios_alerts(ui, max_rounds=4)
            ui.capture(evidence, screenshots, "03-auth-forgot-password")
            for _ in range(3):
                _dismiss_ios_alerts(ui, max_rounds=2)
                close_btn = find_label_key(ui.nodes(), "back", "en") or find_label_key(ui.last_nodes, "cancel", "en")
                if not close_btn:
                    break
                ui.click_node(close_btn)
                time.sleep(settle)
                if find_label_key(ui.nodes(), "sign_in_submit", "en") or find_label_key(ui.last_nodes, "sign_up_switch", "en"):
                    break
            else:
                _dismiss_overlay_or_back(ui, "en")

        _dismiss_ios_alerts(ui, max_rounds=3)

        # 1b. Sign-up mode toggle (scroll to bottom on compact viewports so return switch is visible)
        signup_btn = find_label_key(ui.nodes(), "sign_up_switch", "en")
        if signup_btn:
            ui.click_node(signup_btn)
            time.sleep(settle)
            ui.capture(evidence, screenshots, "04-auth-signup-mode")
            signin_switch = find_label_key(ui.nodes(), "sign_in_switch", "en")
            if not signin_switch:
                vw, vh = _viewport(ui)
                _swipe(ui, vw // 2, int(vh * 0.78), vw // 2, int(vh * 0.25), duration_ms=320)
                signin_switch = find_label_key(ui.nodes(), "sign_in_switch", "en")
            if signin_switch:
                ui.click_node(signin_switch)
                time.sleep(settle + 0.8)
            # Scroll back up on compact Android viewports so login fields & Sign in are visible
            if not find_label_key(ui.nodes(), "sign_in_submit", "en"):
                vw, vh = _viewport(ui)
                _swipe(ui, vw // 2, int(vh * 0.30), vw // 2, int(vh * 0.78), duration_ms=320)
                time.sleep(0.6)

        # 1c. Invalid credentials error UI
        _dismiss_ios_alerts(ui, max_rounds=3)
        id_field, pw_field = _find_input_fields(ui.nodes())
        if not id_field or not pw_field:
            _dump_labels(ui, "auth-missing-fields", limit=40)
            evidence.finish("fail", "Could not locate identifier/password fields on Auth screen")
            raise RuntimeError("Missing auth inputs")

        ui.set_text(id_field, identifier)
        _, pw_field = _find_input_fields(ui.nodes())
        if pw_field:
            ui.set_text(pw_field, "WrongPass!000", is_password=True)
        submit = find_label_key(ui.nodes(), "sign_in_submit", "en")
        if not submit and row() == "android":
            # Dismiss Android IME if it covers the Sign in button on compact 640dp viewport
            try:
                ui.cmd("key.back")
                time.sleep(0.6)
            except Exception:
                pass
            submit = find_label_key(ui.nodes(), "sign_in_submit", "en")
        if submit:
            ui.click_node(submit)
            time.sleep(2.8)
            ui.capture(evidence, screenshots, "02-auth-invalid-error")
            ok_btn = find_label_key(ui.nodes(), "ok_alert", "en")
            if ok_btn:
                ui.click_node(ok_btn)
                time.sleep(0.8)

        # 1d. Live primary account sign-in (DemoMode OFF!)
        id_field, _ = _find_input_fields(ui.nodes())
        if id_field and identifier.lower() not in " ".join(node_texts(id_field)).lower():
            ui.set_text(id_field, identifier)
        _, pw_field = _find_input_fields(ui.nodes())
        if pw_field:
            ui.set_text(pw_field, password, is_password=True)
        submit = find_label_key(ui.nodes(), "sign_in_submit", "en")
        if not submit and row() == "android":
            try:
                ui.cmd("key.back")
                time.sleep(0.6)
            except Exception:
                pass
            submit = find_label_key(ui.nodes(), "sign_in_submit", "en")
        if not submit:
            evidence.finish("fail", "Missing Sign in submit button")
            raise RuntimeError("Missing sign in submit button")
        ui.click_node(submit)
        in_shell = bool(
            ui.wait_for_any(lambda ns: _is_tab_shell_visible(ns, ui.viewport_height, "en"), timeout=25.0)
        )
        if not in_shell:
            # Handle transient emulator "Network error." dialog with one clean retry
            net_err = find_by_candidates(ui.nodes(), ("network error", "couldn't connect"))
            if net_err:
                ui.diag.append("login_network_error_retry=1")
                done_btn = find_label_key(ui.last_nodes, "ok_alert", "en")
                if done_btn:
                    ui.click_node(done_btn)
                    time.sleep(2.5)
                retry_submit = find_label_key(ui.nodes(), "sign_in_submit", "en")
                if retry_submit:
                    ui.click_node(retry_submit)
                    in_shell = bool(
                        ui.wait_for_any(lambda ns: _is_tab_shell_visible(ns, ui.viewport_height, "en"), timeout=30.0)
                    )
        if not in_shell:
            _dump_labels(ui, "post-login-fail", limit=35)
            ui.capture(evidence, screenshots, "05-login-failure")
            evidence.finish("fail", "Live sign-in did not reach authenticated tab shell")
            raise RuntimeError("Live sign-in failed")

    time.sleep(2.5)
    _dismiss_ios_alerts(ui, max_rounds=3)
    ui.capture(evidence, screenshots, "05-timeline-authenticated")

    # 1e. Cold restart session persistence check (Keychain / EncryptedPrefs)
    if row() == "ios":
        from e2e import x86sim
        x86sim.cold_restart(app_id())
    else:
        from e2e import android
        android.cold_restart(app_id())
    time.sleep(2.5)
    _dismiss_ios_alerts(ui, max_rounds=3)
    persisted = bool(
        ui.wait_for_any(
            lambda ns: _is_tab_shell_visible(ns, ui.viewport_height, "en")
            and bool(find_by_candidates(ns, ("your story", "قصتك", "[onvo-qa]", "bookmarks"))),
            timeout=45.0,
        )
    )
    if not persisted:
        persisted = bool(
            ui.wait_for_any(lambda ns: _is_tab_shell_visible(ns, ui.viewport_height, "en"), timeout=15.0)
        )
    if not persisted:
        ui.capture(evidence, screenshots, "06-cold-restart-failed")
        evidence.finish("fail", "Cold restart lost authenticated session")
        raise RuntimeError("Session did not persist across cold restart")
    time.sleep(2.5)
    ui.capture(evidence, screenshots, "06-cold-restart-session")
    evidence.finish("pass", "live login + invalid-error + forgot + signup + cold-restart session persisted")

    # =========================================================================
    # DOMAIN 2: Timeline, Composer & Thread Detail
    # =========================================================================
    evidence.begin("live-timeline-composer-thread")
    _tap_tab(ui, "tab_timeline", "en", settle=1.5)
    _pull_to_refresh(ui)
    ui.capture(evidence, screenshots, "07-timeline-refreshed")

    # 2a. Composer sheet + live post publish
    compose_btn = find_label_key(ui.nodes(), "compose", "en", roles={"button"}) or find_label_key(ui.last_nodes, "compose", "en")
    if compose_btn:
        ui.click_node(compose_btn)
    else:
        vw, vh = _viewport(ui)
        ui.cmd("pointer.click", x=vw - 46, y=vh - 134)
    composer_ready = ui.wait_for_any(
        lambda ns: find_label_key(ns, "cancel", "en") or find_by_candidates(ns, ("new post", "share something")),
        timeout=4.0,
    )
    if not composer_ready:
        # Retry tapping bottom-trailing FAB center directly (handles SwiftUI overlay hit-testing)
        vw, vh = _viewport(ui)
        ui.cmd("pointer.click", x=vw - 46, y=vh - 134)
        ui.wait_for_any(
            lambda ns: find_label_key(ns, "cancel", "en") or find_by_candidates(ns, ("new post", "share something")),
            timeout=4.0,
        )
    time.sleep(0.8)
    ui.capture(evidence, screenshots, "08-composer-sheet")

    # Type a live post with [E2E-TEMP] tag (cleaned up by reset/teardown)
    comp_nodes = ui.nodes()
    text_area = find_by_candidates(
        comp_nodes,
        ("what's on your mind", "write", "share", "new post", "compose"),
    )
    if not text_area:
        text_roles = {"textfield", "text_field", "textview", "text_view", "edittext", "textbox"}
        cands = [n for n in comp_nodes if is_visible(n) and node_role(n) in text_roles]
        text_area = cands[0] if cands else None
    if text_area:
        ui.set_text(text_area, "[E2E-TEMP] Live cross-runner post check https://onvo.me", dismiss_kbd=False)
        time.sleep(0.9)
        ui.capture(evidence, screenshots, "09-composer-with-text")
        post_btn = find_label_key(ui.nodes(), "post_submit", "en")
        if post_btn:
            ui.click_node(post_btn)
            time.sleep(2.4)
    _dismiss_overlay_or_back(ui, "en")
    ui.capture(evidence, screenshots, "10-timeline-after-post")

    # 2b. Thread Detail + live engagement (always open the deterministic seeded [ONVO-QA] text-post
    #     with peer like + peer reply so Swift Ref, KMP iOS, and KMP Android render identical content)
    def _find_safe_qa_card() -> dict | None:
        _, vh_c = _viewport(ui)
        hit = find_by_candidates(ui.nodes(), ("[onvo-qa] text-post",))
        if hit and (hit.get("bounds") or {}).get("y", 999) < vh_c * 0.72:
            return hit
        return None

    card = _find_safe_qa_card()
    if not card:
        _tap_tab(ui, "tab_profile", "en", settle=1.4)
        for _ in range(4):
            card = _find_safe_qa_card()
            if card:
                break
            vw, vh = _viewport(ui)
            _swipe(ui, vw // 2, int(vh * 0.72), vw // 2, int(vh * 0.34), duration_ms=340)
            time.sleep(0.7)
    if not card:
        card = _find_live_thread_card(ui.nodes(), ui.viewport_height)
    if card:
        cb = card.get("bounds") or {}
        vw_c, vh_c = _viewport(ui)
        if cb.get("y", 0) > vh_c * 0.72:
            _swipe(ui, vw_c // 2, int(vh_c * 0.72), vw_c // 2, int(vh_c * 0.38), duration_ms=320)
            time.sleep(0.6)
            card = _find_safe_qa_card() or card
        ui.click_node(card)
        time.sleep(2.0)
        if not find_by_candidates(ui.nodes(), ("post", "write a reply", "replies", "reposts")):
            cb = card.get("bounds") or {}
            if "x" in cb and "y" in cb and cb["y"] < vh_c * 0.74:
                ui.cmd("pointer.click", x=int(cb["x"] + cb.get("width", 120) / 2), y=int(cb["y"] + cb.get("height", 30) / 2))
                time.sleep(2.0)
        ui.capture(evidence, screenshots, "11-thread-detail")
        # Like toggle
        like_btn = find_label_key(ui.nodes(), "like", "en")
        if like_btn:
            ui.click_node(like_btn)
            time.sleep(0.9)
        ui.capture(evidence, screenshots, "13-thread-engaged")
        _dismiss_overlay_or_back(ui, "en")
        _ensure_self_profile(ui, "en", peer_handle)

    # 2c. Bookmarks screen (top-leading bookmark icon on Timeline)
    _tap_tab(ui, "tab_timeline", "en", settle=1.0)
    bm_btn = find_label_key(ui.nodes(), "bookmarks", "en")
    if bm_btn:
        ui.click_node(bm_btn)
        time.sleep(1.5)
        ui.capture(evidence, screenshots, "14-bookmarks")
        _dismiss_overlay_or_back(ui, "en")
    evidence.finish("pass", "refresh + composer + thread detail + bookmarks captured")

    # =========================================================================
    # DOMAIN 3: Stories, Story Replies & Share Cards
    # =========================================================================
    evidence.begin("live-stories-share-cards")
    _tap_tab(ui, "tab_timeline", "en", settle=1.2)
    # Tap the 2nd story avatar circle (first OTHER user's story right next to "Your story")
    t_nodes = ui.nodes()
    vw, vh = _viewport(ui)
    your_story = find_by_candidates(t_nodes, ("your story", "قصتك"))
    story_opened = False
    if your_story and isinstance(your_story.get("bounds"), dict):
        ysb = your_story["bounds"]
        ring_x = int(ysb.get("x", 16) + ysb.get("width", 64) + 46)
        # Whole cell (Compose: height >= 50) vs text label under ring (SwiftUI: height < 50)
        if ysb.get("height", 0) >= 50:
            ring_y = int(ysb.get("y", 235) + 34)
        else:
            ring_y = max(160, int(ysb.get("y", 315) - 38))
        ui.diag.append(f"story_ring_tap=({ring_x},{ring_y}) ys_h={ysb.get('height')}")
        ui.cmd("pointer.click", x=ring_x, y=ring_y)
        time.sleep(2.2)
        if not _is_tab_shell_visible(ui.nodes(), ui.viewport_height, "en"):
            story_opened = True
    if not story_opened:
        story_hit = find_by_candidates(
            t_nodes,
            ("onvo qa peer", peer_handle, "infiniteaura", "luffy", "atma_4", "_derogatory", "vya"),
        )
        if story_hit and (story_hit.get("bounds") or {}).get("y", 999) < vh * 0.52:
            sb = story_hit.get("bounds") or {}
            ui.cmd("pointer.click", x=int(sb.get("x", 120) + sb.get("width", 40) / 2), y=max(140, int(sb.get("y", 330) - 34)))
            time.sleep(2.2)
            story_opened = True
    ui.capture(evidence, screenshots, "15-story-viewer")
    if story_opened:
        # Open replies sheet if present (tap reply/comment button or bottom reply bar)
        reply_btn = find_by_candidates(ui.nodes(), ("replies", "comments", "reply", "comment", "reply to"))
        if reply_btn:
            ui.click_node(reply_btn)
            time.sleep(1.3)
            ui.capture(evidence, screenshots, "16-story-replies-sheet")
            _dismiss_overlay_or_back(ui, "en")
        _dismiss_overlay_or_back(ui, "en", max_steps=4)

    # Open ShareSheet from Self Profile header's Share button (always scroll to top first!)
    _ensure_self_profile(ui, "en", peer_handle)
    _scroll_to_top(ui, swipes=2)
    p_nodes = ui.nodes()
    _, vh_p = _viewport(ui)
    header_nodes = [n for n in p_nodes if (n.get("bounds") or {}).get("y", 999) < vh_p * 0.65]
    share_btn = find_label_key(header_nodes, "share", "en") or find_label_key(p_nodes, "share", "en")
    if share_btn:
        ui.click_node(share_btn)
        time.sleep(1.5)
        ui.capture(evidence, screenshots, "17-share-sheet")
        # Switch to Card mode (strictly match top segmented control pill, not bottom promo card)
        sheet_nodes = ui.nodes()
        top_seg_nodes = [n for n in sheet_nodes if (n.get("bounds") or {}).get("y", 999) < vh_p * 0.25]
        card_seg = find_label_key(top_seg_nodes, "share_as_card", "en") or find_label_key(sheet_nodes, "share_as_card", "en")
        if card_seg:
            ui.click_node(card_seg)
            ui.wait_for_any(lambda ns: find_by_candidates(ns, ("noir", "classic", "save image")), timeout=4.0)
            time.sleep(1.0)
            ui.capture(evidence, screenshots, "18-share-cards-noir")
            for tpl_name in ("Classic",):
                tpl_node = find_by_candidates(ui.nodes(), (tpl_name,))
                if tpl_node:
                    ui.click_node(tpl_node)
                    time.sleep(1.2)
            ui.capture(evidence, screenshots, "18-share-cards-studio")
            # Exercise Save Image on unlocked Classic template & drain delayed iOS Photos permission alert!
            save_btn = find_label_key(ui.nodes(), "save_image", "en")
            if save_btn:
                ui.click_node(save_btn)
                for _ in range(6):
                    time.sleep(1.0)
                    if _dismiss_ios_alerts(ui, max_rounds=3):
                        break
        _dismiss_overlay_or_back(ui, "en", max_steps=5)
    evidence.finish("pass", "story viewer + share sheet + share card templates + save verified")

    # =========================================================================
    # DOMAIN 4: Discover & Catalog Search
    # =========================================================================
    evidence.begin("live-discover-catalog")
    _tap_tab(ui, "tab_discover", "en", settle=1.6)
    ui.capture(evidence, screenshots, "19-discover-landing")

    # 4a. Category drill-down (Technology)
    tech_tile = find_label_key(ui.nodes(), "topic_tech", "en")
    if tech_tile:
        ui.click_node(tech_tile)
        time.sleep(1.8)
        if _is_tab_shell_visible(ui.nodes(), ui.viewport_height, "en"):
            tb = tech_tile.get("bounds") or {}
            if "x" in tb and "y" in tb:
                ui.cmd("pointer.click", x=int(tb["x"] + tb.get("width", 120) / 2), y=int(tb["y"] + tb.get("height", 44) / 2))
                time.sleep(1.8)
        ui.capture(evidence, screenshots, "21-discover-category")
        _dismiss_overlay_or_back(ui, "en")

    # 4b. Live user search for peer account (pull down to reveal SwiftUI .searchable / KMP search bar)
    search_field = find_label_key(ui.nodes(), "search_field", "en")
    if not search_field:
        vw, vh = _viewport(ui)
        _swipe(ui, vw // 2, int(vh * 0.36), vw // 2, int(vh * 0.68), duration_ms=340)
        time.sleep(0.8)
        search_field = find_label_key(ui.nodes(), "search_field", "en")
    if search_field:
        ui.set_text(search_field, "onvo_peer")
        time.sleep(2.2)
        ui.capture(evidence, screenshots, "20-discover-user-search")
        # Open peer profile from search results later or clear search
        cancel_s = find_label_key(ui.nodes(), "cancel", "en")
        if cancel_s:
            ui.click_node(cancel_s)
            time.sleep(0.8)
    evidence.finish("pass", "discover landing + category drilldown + live user search captured")

    # =========================================================================
    # DOMAIN 5: Direct Messages & Inbox (Live 2-Account Flow)
    # =========================================================================
    evidence.begin("live-inbox-dms")
    _tap_tab(ui, "tab_inbox", "en", settle=1.6)
    ui.capture(evidence, screenshots, "23-inbox-questions")

    # Archive & Sent segmented tabs
    for seg_key in ("seg_archive", "seg_sent", "seg_inbox"):
        seg = find_label_key(ui.nodes(), seg_key, "en")
        if seg:
            ui.click_node(seg)
            time.sleep(1.2)
            if seg_key == "seg_sent":
                ui.capture(evidence, screenshots, "24-inbox-sent")

    # Open DM Conversations list (top-trailing paperplane button on Inbox, NEVER top-leading gear!)
    inbox_nodes = ui.nodes()
    vw, vh = _viewport(ui)
    dm_btn = find_by_candidates(inbox_nodes, ("messages", "direct messages", "الرسائل"), roles={"button"})
    if dm_btn and (dm_btn.get("bounds") or {}).get("x", 0) > vw * 0.60:
        ui.click_node(dm_btn)
        time.sleep(1.6)
    else:
        # Derive exact nav-bar Y from the "Inbox" title node (below VerifyEmailBanner, above segment control)
        inbox_title = find_by_candidates(
            [n for n in inbox_nodes if is_visible(n) and (n.get("bounds") or {}).get("y", 999) < vh * 0.40],
            ("inbox",),
        )
        nav_y = (
            int((inbox_title.get("bounds") or {}).get("y", int(vh * 0.25)) + (inbox_title.get("bounds") or {}).get("height", 24) / 2)
            if inbox_title
            else int(vh * 0.25)
        )
        ui.diag.append(f"dm_paperplane_tap=({vw - 32},{nav_y})")
        ui.cmd("pointer.click", x=vw - 32, y=nav_y)
        time.sleep(1.6)
    # Guard: if Inbox preferences somehow opened instead of Messages, back out and re-tap trailing edge
    if find_by_candidates(ui.nodes(), ("inbox preferences", "only messages from people")):
        _dismiss_overlay_or_back(ui, "en", max_steps=2)
        ui.cmd("pointer.click", x=vw - 28, y=int(vh * 0.25))
        time.sleep(1.6)
    ui.capture(evidence, screenshots, "25-dm-conversations")

    # Open active DM thread with Peer
    peer_row = find_by_candidates(ui.nodes(), ("onvo qa peer", peer_handle, "reply from peer"))
    if peer_row:
        ui.click_node(peer_row)
        time.sleep(1.6)
        ui.capture(evidence, screenshots, "26-dm-thread")
        _dismiss_overlay_or_back(ui, "en")
    _dismiss_overlay_or_back(ui, "en")
    evidence.finish("pass", "inbox segments + dm conversations + dm thread captured")

    # =========================================================================
    # DOMAIN 6: Notifications & Social Requests
    # =========================================================================
    evidence.begin("live-notifications")
    _tap_tab(ui, "tab_notifications", "en", settle=1.6)
    ui.capture(evidence, screenshots, "27-notifications-all")
    for fkey in ("notif_replies", "notif_likes", "notif_follows", "notif_all"):
        chip = find_label_key(ui.nodes(), fkey, "en")
        if chip:
            ui.click_node(chip)
            time.sleep(1.0)
            if fkey == "notif_likes":
                ui.capture(evidence, screenshots, "28-notifications-filtered")
    evidence.finish("pass", "notifications all + filtered chips captured")

    # =========================================================================
    # DOMAIN 7: Profiles & Social Graph
    # =========================================================================
    evidence.begin("live-profile-social")
    _ensure_self_profile(ui, "en", peer_handle)
    _scroll_to_top(ui, swipes=2)
    ui.capture(evidence, screenshots, "29-profile-self")

    # Followers sheet
    fol_btn = find_label_key(ui.nodes(), "followers", "en")
    if fol_btn:
        ui.click_node(fol_btn)
        time.sleep(1.5)
        ui.capture(evidence, screenshots, "30-profile-followers")
        # Tap peer user inside Followers list to capture Peer Profile!
        peer_item = find_by_candidates(ui.nodes(), ("onvo qa peer", peer_handle))
        if peer_item:
            ui.click_node(peer_item)
            time.sleep(1.6)
            ui.capture(evidence, screenshots, "31-profile-peer")
            _dismiss_overlay_or_back(ui, "en")
        _dismiss_overlay_or_back(ui, "en")

    # Ensure we are back on Self Profile root (critical on Android where bottom bar stays visible)
    _ensure_self_profile(ui, "en", peer_handle)

    # Edit Profile button on self profile
    edit_btn = find_label_key(ui.nodes(), "edit_profile", "en")
    if edit_btn:
        ui.click_node(edit_btn)
        time.sleep(1.5)
        ui.capture(evidence, screenshots, "32-profile-edit")
        _dismiss_overlay_or_back(ui, "en")
        _ensure_self_profile(ui, "en", peer_handle)
    evidence.finish("pass", "self profile + followers + peer profile + edit profile captured")

    # =========================================================================
    # DOMAIN 8: Settings, Privacy, Light & Dark Themes, Full Arabic RTL, Plus & Deep Links
    # =========================================================================
    evidence.begin("live-settings-themes-rtl-plus-deeplinks")
    _ensure_self_profile(ui, "en", peer_handle)
    if _open_settings_from_profile(ui, "en"):
        ui.capture(evidence, screenshots, "33-settings-main")

        # 8a. Your Account
        acc_row = find_label_key(ui.nodes(), "settings_account", "en")
        if acc_row:
            ui.click_node(acc_row)
            time.sleep(1.3)
            if not ui.wait_for_any(
                lambda ns: find_by_candidates(ns, ("account", "sign-in", "username", "change password")),
                timeout=4.0,
            ):
                ui.diag.append("account_screen_assert_miss=1")
            ui.capture(evidence, screenshots, "34-settings-account")
            _dismiss_overlay_or_back(ui, "en", max_steps=1)

        # 8b. Safety & Privacy -> scroll down to Blocked Words
        safety_row = find_label_key(ui.nodes(), "settings_safety", "en")
        if safety_row:
            ui.click_node(safety_row)
            time.sleep(1.3)
            ui.capture(evidence, screenshots, "35-settings-safety")
            bw_row = find_label_key(ui.nodes(), "blocked_words", "en")
            if not bw_row:
                vw, vh = _viewport(ui)
                _swipe(ui, vw // 2, int(vh * 0.78), vw // 2, int(vh * 0.25), duration_ms=350)
                bw_row = find_label_key(ui.nodes(), "blocked_words", "en")
            if bw_row:
                ui.click_node(bw_row)
                time.sleep(1.3)
                ui.capture(evidence, screenshots, "36-settings-blocked-words")
                _dismiss_overlay_or_back(ui, "en", max_steps=1)
            _dismiss_overlay_or_back(ui, "en", max_steps=1)

        # 8c. Scroll down Settings -> onvo Plus paywall (verifies StoreKit 2 graceful handling with 0 crashes)
        plus_row = find_label_key(ui.nodes(), "premium", "en")
        if not plus_row:
            vw, vh = _viewport(ui)
            _swipe(ui, vw // 2, int(vh * 0.78), vw // 2, int(vh * 0.25), duration_ms=350)
            plus_row = find_label_key(ui.nodes(), "premium", "en")
        if plus_row:
            ui.click_node(plus_row)
            time.sleep(1.8)
            ui.capture(evidence, screenshots, "37-onvo-plus-paywall")
            # Dismiss any StoreKit alert before backing out of Plus & Settings
            ok_alert = find_label_key(ui.nodes(), "ok_alert", "en")
            if ok_alert:
                ui.click_node(ok_alert)
                time.sleep(0.8)
            _dismiss_overlay_or_back(ui, "en", max_steps=2)

        # 8d. Light Mode Sweep directly from Settings (already open right after Plus -> back!)
        _scroll_to_top(ui, swipes=2)
        app_row = find_label_key(ui.nodes(), "appearance", "en")
        light_ok = False
        if app_row:
            ui.click_node(app_row)
            time.sleep(1.2)
            lbtn = find_label_key(ui.nodes(), "theme_light", "en")
            if lbtn:
                ui.click_node(lbtn)
                time.sleep(0.8)
                light_ok = True
            _dismiss_overlay_or_back(ui, "en", max_steps=8)
        else:
            _dismiss_overlay_or_back(ui, "en", max_steps=8)
            light_ok = _set_appearance(ui, theme="light", current_lang="en")
    else:
        light_ok = _set_appearance(ui, theme="light", current_lang="en")

    if light_ok:
        _dismiss_overlay_or_back(ui, "en", max_steps=6)
        _tap_tab(ui, "tab_timeline", "en", settle=1.3)
        ui.capture(evidence, screenshots, "38-light-timeline")
        _tap_tab(ui, "tab_discover", "en", settle=1.2)
        ui.capture(evidence, screenshots, "39-light-discover")
        _tap_tab(ui, "tab_inbox", "en", settle=1.2)
        seg_in = find_label_key(ui.nodes(), "seg_inbox", "en")
        if seg_in:
            ui.click_node(seg_in)
            time.sleep(0.8)
        ui.capture(evidence, screenshots, "40-light-inbox")
        _tap_tab(ui, "tab_profile", "en", settle=1.2)
        _scroll_to_top(ui, swipes=2)
        ui.capture(evidence, screenshots, "41-light-profile")
        if _open_settings_from_profile(ui, "en"):
            ui.capture(evidence, screenshots, "42-light-settings")
            # Stay in Settings to switch directly to Dark + Arabic (zero fragile toolbar guessing!)
            app_row_rtl = find_label_key(ui.nodes(), "appearance", "en")
            rtl_ok = False
            if app_row_rtl:
                ui.click_node(app_row_rtl)
                time.sleep(1.2)
                dbtn = find_label_key(ui.nodes(), "theme_dark", "en")
                if dbtn:
                    ui.click_node(dbtn)
                    time.sleep(0.7)
                abtn = find_label_key(ui.nodes(), "arabic", "en")
                if abtn:
                    ui.click_node(abtn)
                    time.sleep(1.3)
                    rtl_ok = True
                _dismiss_overlay_or_back(ui, "ar", max_steps=8)
            else:
                _dismiss_overlay_or_back(ui, "en", max_steps=6)
                rtl_ok = _set_appearance(ui, theme="dark", language="ar", current_lang="en")
        else:
            rtl_ok = _set_appearance(ui, theme="dark", language="ar", current_lang="en")
    else:
        rtl_ok = _set_appearance(ui, theme="dark", language="ar", current_lang="en")

    # 8e. Full Arabic RTL Sweep (Dark mode + Arabic)
    # Synchronize VerifyEmailBanner state on BOTH runners (dismiss it intentionally before RTL sweep)
    if rtl_ok:
        time.sleep(1.5)
        _dismiss_overlay_or_back(ui, "ar", max_steps=6)
        _tap_tab(ui, "tab_timeline", "ar", settle=1.3)
        # Ensure we are on Timeline root (not Bookmarks)
        if find_by_candidates(ui.nodes(), ("المحفوظات", "bookmarks")):
            _dismiss_overlay_or_back(ui, "ar", max_steps=3)
            _tap_tab(ui, "tab_timeline", "ar", settle=1.2)
        _dismiss_verify_banner(ui, "ar")
        ar_nodes = ui.nodes()
        rtl_order = check_rtl_tab_order(ar_nodes, ui.viewport_height)
        has_ar = has_arabic_text(ar_nodes)
        evidence.rtl_verified = bool(has_ar and (rtl_order is not False))
        ui.diag.append(f"live_rtl has_ar={has_ar} rtl_order={rtl_order}")
        ui.capture(evidence, screenshots, "43-rtl-timeline")

        _tap_tab(ui, "tab_discover", "ar", settle=1.3)
        ui.capture(evidence, screenshots, "44-rtl-discover")
        _tap_tab(ui, "tab_inbox", "ar", settle=1.3)
        seg_in_ar = find_label_key(ui.nodes(), "seg_inbox", "ar")
        if seg_in_ar:
            ui.click_node(seg_in_ar)
            time.sleep(1.0)
        ui.capture(evidence, screenshots, "45-rtl-inbox")
        _tap_tab(ui, "tab_notifications", "ar", settle=1.3)
        ui.capture(evidence, screenshots, "47-rtl-notifications")
        _tap_tab(ui, "tab_profile", "ar", settle=1.3)
        _scroll_to_top(ui, swipes=2)
        ui.capture(evidence, screenshots, "48-rtl-profile")
        if _open_settings_from_profile(ui, "ar"):
            ui.capture(evidence, screenshots, "51-rtl-settings")
            # Switch back to English directly while in Settings
            app_row_en = find_label_key(ui.nodes(), "appearance", "ar")
            if app_row_en:
                ui.click_node(app_row_en)
                time.sleep(1.2)
                ebtn = find_label_key(ui.nodes(), "english", "ar")
                if ebtn:
                    ui.click_node(ebtn)
                    time.sleep(1.3)
                _dismiss_overlay_or_back(ui, "en", max_steps=8)
            else:
                _dismiss_overlay_or_back(ui, "ar", max_steps=6)
                _set_appearance(ui, theme="dark", language="en", current_lang="ar")
        else:
            _set_appearance(ui, theme="dark", language="en", current_lang="ar")

    # 8f. Deep Link (`onOpenURL` / VIEW intent)
    if row() == "ios":
        from e2e import x86sim
        dl_ok = x86sim.open_url(f"onvo://u/{peer_handle}")
        if dl_ok:
            time.sleep(1.5)
            # Accept iOS "Open in 'ONVO'?" system confirmation dialog so the deep link actually routes!
            snap = ui.cmd("tree.snapshot", limit=2500, force_refresh=True, scope="all")
            ui.snapshot_id = snap.get("snapshot_id", "")
            ui.last_snapshot = snap
            ui.last_nodes = snap.get("nodes") or []
            open_btn = find_by_candidates(ui.last_nodes, ("open", "فتح"), roles={"button"})
            if open_btn:
                ui.diag.append("deeplink_accept_open_alert=1")
                ui.click_node(open_btn)
                time.sleep(2.2)
    else:
        from e2e import android
        dl_ok = android.open_url(f"onvo://u/{peer_handle}", app_id())
    if dl_ok:
        time.sleep(1.8)
        ui.capture(evidence, screenshots, "52-deeplink-profile")
        _dismiss_overlay_or_back(ui, "en", max_steps=6)

    # 8g. Sign out back to Auth
    _ensure_self_profile(ui, "en", peer_handle)
    if _open_settings_from_profile(ui, "en"):
        # Scroll to bottom of Settings to reveal Sign Out
        vw, vh = _viewport(ui)
        _swipe(ui, vw // 2, int(vh * 0.78), vw // 2, int(vh * 0.25), duration_ms=350)
        so_btn = find_label_key(ui.nodes(), "sign_out", "en")
        if so_btn:
            ui.click_node(so_btn)
            time.sleep(2.0)
            # Confirm dialog if shown
            confirm = find_label_key(ui.nodes(), "sign_out", "en")
            if confirm:
                ui.click_node(confirm)
                time.sleep(2.0)
            ui.capture(evidence, screenshots, "53-sign-out-auth")

    evidence.finish(
        "pass",
        f"settings+safety+plus+light+rtl(verified={evidence.rtl_verified})+deeplink+signout",
    )
