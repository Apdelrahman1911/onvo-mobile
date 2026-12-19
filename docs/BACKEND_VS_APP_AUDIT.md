# ONVO — Backend (latest `apps/api`) vs KMP App — Migration Audit

> This document records the original Android migration. See [current coverage across Android, iOS and web](SWIFT_PARITY.md) for later changes to the clients and API.

**Source of truth:** the latest backend cloned from GitHub at `E:/onvo-kmp/upstream-onvo/apps/api` (HEAD `ae58b5e`). **App:** `E:/onvo-kmp/onvo-kmp/onvo-kmp`. **Drift baseline:** the older local snapshot `E:/onvo-kmp/onvo-new-api` (the app was originally migrated against this; it stops at migration `0011` and has no `subscriptions` module). Method: 8 parallel evidence-based source reviews, each reading both sides and citing `file:line`. **No code was changed — review only.** Backend treated as immutable source of truth.

## Headline verdict

- **Backend ("everything is completed"):** *Largely true and then some.* The latest `apps/api` supports every core app flow and adds capabilities the app doesn't use yet (Stripe subscriptions, message unsend/delivered/flagged/sender-location, story-caption edit, OG link-cards). A handful of things the app needs are **genuinely not in the backend by design** (direct media byte-upload, post/hashtag search, login profile-preview, anonymous authored posts, undo-delete, per-conversation mute) — these are intentional architecture, not incompleteness.
- **App:** *Substantially migrated and contract-correct on the core spine, but NOT "done."* This deeper audit surfaced **8 real app-side defects** (wrong endpoint/flow/section, not just missing features) and **4 non-functional flows** (OAuth, push, byte-upload, login-preview) that are wired-but-dead or stubbed. **All fixes are app-only; no backend change is required for any of them.**
- The earlier migration's reverted backend additions (notif unread-count, read-all, media upload, message-thread-by-id) are confirmed **absent upstream too**, so the client-side workarounds the app uses for those are the correct approach.

## Summary buckets

### ✅ Implemented correctly (contract-accurate against upstream)
Login; refresh-token rotation (single-flight on `401 token_expired`); logout; session restore (`/auth/status`); identifier-exists; password reset (reshaped 3→2 step); feed load + opaque-cursor pagination + refresh; thread/post detail (post-id + `threadId`-from-store workaround, decodes bare `MessageDto[]`); create post; delete post; like/unlike, bookmark/unbookmark, repost/unrepost (all correctly keyed on **message id**); inbox/sent/bookmarks lists; profile view/edit (name/bio/links/username/email/phone); follow/unfollow (`{target}`); followers/following; block/unblock (as user-level mute); blocked list; get-settings + per-section preferences write (read-modify-write); change password; account deletion; notification list + per-id read; **unread-count via `/auth/status`** and **mark-all via list-fetch** (correct workarounds — no dedicated routes exist); user (people) search; DM thread read; story list/like/view/delete; verified badge driven by server `plus_active`/`is_verified`.

### ❌ Still missing / non-functional in the app (backend READY → app-only fix)
1. **OAuth Google & Twitter sign-in — broken end-to-end.** `WebOAuthLauncher` can't surface the redirect `code`/`state`; the `/auth/{google,twitter}/exchange` POST never fires → every completed flow returns `Auth.OAuthFailed`.
2. **Push/device registration — dead.** `registerPushToken` (correct impl) has zero production callers; the Android FCM token producer is a stub → the device never registers; no push delivery.
3. **Inbox answering — wrong endpoint (404).** Answers go to `POST /posts/:id/replies` with a message id; unanswered questions have no `post_id` → 404. Backend has the correct `POST /messages/reply`.
4. **Archive tab — never filters.** Reuses plain `GET /posts/inbox` instead of `?archived=1` (param exists) → Archive shows the live inbox.

### 🔁 Previously considered missing but ACTUALLY EXISTS in the backend
- **Inbox archive list** — `GET /posts/inbox?archived=1` (app ignores the param).
- **Inbox "answer/publish"** — `POST /messages/reply` (app uses the wrong reply route).
- **Logged-in password change** — `POST /auth/password/change` (app's `changePassword` is the *reset-completion* step; this route + its DTO are dead code).
- **Notification delete** — `DELETE /notifications/:id` (unused).
- **Full DM stack** — `GET /dms` (list), `GET /dms/:user_id` (used), `POST /dms` (send), `POST /dms/:user_id/read`, `GET /dms/unread/count` (4 of 5 are dead constants — consistent with no DM-list UI).
- **Server premium status** comes from `GET /auth/status` and `GET /subscriptions/me`.
- **Movie/TV search** — `GET /media/movies/search` (unused).
- Confirmed genuinely **absent** (so the app's workarounds are right): notif unread-count route, notif read-all route, direct media-upload route, message-thread-by-message-id route.

### 🔀 Exists but implemented via a DIFFERENT architecture/flow (app already adapts — mostly correctly)
- **Media upload = client→CDN→webhook** (not an API upload). API never takes bytes (256 KiB body cap). Client uploads to the external CDN, gets a URL/`image_id`, then attaches it as `media_url`/`image_url`/`avatar_url`. *(App currently 501-stubs the byte step.)*
- **Plus** is shared across clients. Android reads account status. The website sells Plus through Stripe via Oblien and the native iOS app uses StoreKit.
- **Block = user-level mute** (`POST /mutes`), not per-conversation. App maps `BlockingRepository.block` → `/mutes` correctly.
- **Reset is 2-step** (`reset/submit {identifier,code,new_password}`); app's 3-method interface stashes identifier+code and completes at `changePassword`.
- **Settings are whole-section blobs** (`POST /settings/preferences {section,value}`); app does read-modify-write.
- **Notifications mark `unread`→`seen` implicitly on list**; never →`read` in bulk.

### 🩹 Current KMP stubs / 501 / workarounds to REPLACE with the real backend flow
| Stub/workaround | Location | Replace with |
|---|---|---|
| `uploadImage` → 501 | `MediaRepositoryImpl.kt:30` | client→CDN byte upload → returns `media_url` |
| `upload` (drawing) → 501 | `DrawingRepositoryImpl.kt:27` | client→CDN render+upload → `media_url` |
| `uploadProfilePhoto` → 501 | `UserRepositoryImpl.kt:306` | client→CDN → then `updateProfile(avatarUrl=)` (already wired) |
| `createStory(localPath)` → 501 branch | `RealRepositories.kt:231` | client→CDN → `image_id`/`image_url` (URL branch already works) |
| `mute/unmute` → 501 | `RealRepositories.kt:556` | user-level block via `BlockingRepository` (re-key to sender user id) |
| OAuth "code capture not implemented" → `OAuthFailed` | `AuthRepositoryImpl.kt:236` | extend `WebOAuthLauncher` to return `code`(+`state`) → `/auth/*/exchange` |
| `registerPushToken` never invoked | `NotificationsRepositoryImpl.kt:137` + `AndroidPush.kt:32` | wire FCM `onNewToken` producer → call on launch/auth |
| `lookupIdentifier` synthetic candidate | `AuthRepositoryImpl.kt:160` | drop 2-step preview (no backend source) |

---

## Master table

> Backend status ∈ {Supported, Supported-different-flow, Not-supported, Supported-NEW-unused}. App status ∈ {Correct, Wrong-flow, Stub/501/404, Not-implemented, N/A}.

### Auth / Session / Devices
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| Login | login→CurrentUser | Supported | `POST /v3/auth/login {identifier,password}`→TokenPair | Correct | — | raw pw; 401→InvalidCredentials |
| Register | signup({email,name,pw}) | Supported | `POST /v3/auth/register {username,email,password,display_name?}` | Wrong-flow (fragile) | add a **username field** to signup UI/domain | username derived from email + 409-retry; collision risk |
| Refresh | transparent rotation | Supported | `POST /v3/auth/refresh {refresh_token}` | Correct | — | single-flight; clears tokens on fail |
| Logout / session-restore / exists | — | Supported | `/auth/logout`, `GET /auth/status`, `/auth/exists` | Correct | — | status mapped thin |
| Password reset (3-step IF) | request/submit/change | Supported-different-flow | 2-step: `reset/request` + `reset/submit {identifier,code,new_password}` | Correct | — | submit-code is optimistic (verified at completion) |
| Logged-in password change | — | Supported-NEW-unused | `POST /v3/auth/password/change` | Not-implemented | wire if "change pw while logged in" screen exists | const+DTO are dead code |
| OAuth Google/Twitter | url→code→exchange | Supported | `GET /auth/*/url` + `POST /auth/*/exchange {code[,state]}` | **Stub/501** | extend `WebOAuthLauncher` to capture `code`(+Twitter `state`) | **broken end-to-end**; PKCE state TTL 600s |
| Apple sign-in | identity_token→pair | Supported | `POST /v3/auth/apple {identity_token,user?}` | Correct (lossy) | optionally send `user.name/email` on 1st consent | iOS launcher is a platform stub |
| Anonymous token | — | Supported-NEW-unused | `POST /v3/auth/token`→{token,vuse} | Not-implemented | mint+use if guest send wanted | anon-allowed send routes unreachable |
| Push register | registerPushToken | Supported | `POST /v3/devices {push_token,platform}` | **Stub/404** (impl correct, never called) | wire FCM producer + launch/auth observer | **device never registers**; Android `onNewToken` stubbed |
| Device list / revoke | — | Supported-NEW-unused | `GET /v3/devices`, `DELETE /v3/devices/:id` | Not-implemented | add if "sign out everywhere" wanted | — |

### Media / Avatar / Story-image / Drawing (CDN flow)
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| Attach hosted media to post/msg/DM | send `media_url`+`media_type` | Supported | JSON on `POST /posts`,`/messages`,`/posts/:id/replies`,`/dms` | Correct | — | works today if URL supplied |
| Upload image bytes (post) | pick→upload→URL | Supported-different-flow | **client→CDN** (external) → URL → attach | **Stub/501** | implement client→CDN uploader | API never takes bytes (256 KiB cap) |
| Avatar upload | uploadProfilePhoto | Supported-different-flow | client→CDN → `POST /settings/profile {avatar_url}` | **Stub/501** (URL-attach wired) | client→CDN then existing `updateProfile` | no `cover`/`banner` field exists anywhere |
| Story image | createStory(localPath) | Supported-different-flow | client→CDN → `POST /stories {image_id|image_url}` | **Stub/501** (URL branch works) | client→CDN; prefer `image_id` | — |
| Drawing upload | upload(svg) | Supported-different-flow | client→CDN → attach `media_type:"draw"`+`media_url` | **Stub/501** | client→CDN render+upload | no server SVG renderer |
| CDN webhooks (`cdn/check`,`cdn/update`,`health`) | — | Supported-NEW-unused | server-to-server, `x-cdn-secret` | N/A (client must NOT call) | none | webhook only patches `messages.media_url` |

### Feed / Posts / Thread / Interactions
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| Home feed load/paginate/refresh | fetchTimeline | Supported | `GET /v3/feed/home?cursor=` | Correct | — | opaque cursor |
| Discovery/category feed | fetchCategoryFeed(movie/music/draw) | Supported | `GET /v3/posts/category/:category` filters **industry** column | **Wrong-flow** | send a real industry slug, or rethink mapping | app sends media_types → **empty feed**; app KDoc misdescribes route |
| Thread / post detail | fetchThread(msgId, threadId) | Supported | `GET /v3/posts/:postId` → bare `MessageDto[]` | Correct | — | threadId-from-store workaround verified correct |
| Create post | createPost | Supported | `POST /v3/posts` | Correct | — | — |
| Create anon post | anon authored post | Not-supported | (no anon flag) | Correct (fails 422) | none (gap) | anon **inbound questions** still work via `/messages` |
| Reply (thread) | replyToPost | Supported | `POST /v3/posts/:id/replies {body,parent_message_id?}` | Correct | — | anon flag ignored (gap) |
| Edit post/reply | — | Supported-NEW-unused | `PATCH /v3/messages/:id` | Not-implemented | add if edit UI wanted | const exists, never called |
| Delete / undo | deletePost / undoDelete | Supported / Not-supported | `DELETE /v3/messages {ids}` / (no restore) | Correct / fails 404 | none (undo gap) | hard delete |
| Like / bookmark / repost | toggles | Supported | `/v3/likes`,`/v3/bookmarks` `{message_id}`; `POST /messages/repost`, `DELETE /messages/:id/reposts` | Correct | — | all message-id-keyed ✓ |
| Quote tweet | — | Supported-NEW-unused | `POST /messages/repost` WITH `body` | Not-implemented | add if quote authoring wanted | — |
| Feed seen / events | — | Supported-NEW-unused | `POST /v3/feed/seen`, `/v3/feed/events` | Not-implemented | wire impression/dwell reporting | consts exist; **feed dedup/ranking signals lost** |
| Likers list | fetchPostLikers(msgId) | Supported | `GET /v3/posts/:id/likers` (message id) | Correct | — | single page (no cursor server-side) |
| Reposters list | fetchReposters(threadId) | Supported (keyed by MESSAGE id) | `GET /v3/posts/:id/reposters` (**message id**) | **Wrong-flow** | pass `Post.id` (message id), not threadId | **empty/incorrect** reposters; inconsistent with likers |

### Messages / DMs / lifecycle
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| Anon-question inbox | fetchInbox(Inbox) | Supported | `GET /v3/posts/inbox` | Correct | — | auto-stamps `delivered_at` upstream |
| Archive tab | fetchInbox(Archive) | Supported | `GET /v3/posts/inbox?archived=1` | **Wrong-flow** | send `archived=1` | Archive shows live inbox |
| Send anon message | sendDirectMessage | Supported | `POST /v3/messages {recipient,body,is_anonymous?,media_*}` | Correct | — | — |
| Answer inbox question | replyToPost | Supported-different-flow | `POST /v3/messages/reply {message_id,body}` (publishes post) | **Wrong-flow (404)** | call `/messages/reply` for inbox answers | **inbox answering broken** |
| DM thread | fetchConversation(peer) | Supported | `GET /v3/dms/:user_id` | Correct | — | — |
| DM list / send / read / unread-count | — | Supported | `GET /dms`, `POST /dms`, `POST /dms/:id/read`, `GET /dms/unread/count` | Not-implemented | none (no DM UI) | 4 dead constants |
| Unsend (Plus) | — | Supported-NEW-unused | `POST /v3/messages/:id/unsend` (requirePremium) | Not-implemented | add for Sent-tab Plus feature | — |
| Sender-location / `sender_hint` (Plus) | — | Supported-NEW-unused | `GET /v3/messages/:id/sender-location` + inline `sender_hint` | Not-implemented | model `sender_hint` if Plus "Sender ID" wanted | — |
| Delivered status (Plus) | — | Supported-NEW-unused | `delivered_at`/`sent_status` on Sent items | Not-implemented | model `sent_status` for receipts | write already happens |
| **Flagged content** | — | Supported-NEW-unused | `flagged`/`flagged_reason` on every inbox `MessageDto` | **Not-implemented** | **map fields + blur/reveal** | **safety: flagged content shows UNBLURRED today** (not premium-gated) |
| Mute conversation | mute/unmute(convId) | Not-supported (per-conv) | only user-level `/mutes` | Stub/501 | re-key to sender user id → block | inbox card id = message id |
| Update inbox rules | updateInboxRules | Supported-different-flow | `POST /settings/preferences {section:"inbox",value}` | **Wrong-flow (data loss)** | read-merge-write full `inbox` blob | **clobbers** other inbox prefs |

### Notifications / Search
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| Notif list | fetch(cursor) | Supported | `GET /v3/notifications?cursor=` | Correct | wire load-more in VM (uses Offset→page 1 only) | aggregation `actor_count` discarded |
| Mark unread→seen | implicit | Supported | side-effect of list | Correct | — | — |
| Unread count | badge | Supported-different-flow | `GET /auth/status.counts.unread_notifications` | Correct | — | no count route (backend `unreadCount` is dead code) |
| Mark-all-read | markAllRead | Not-supported (true read-all) | list-fetch flips unread→seen | Correct (workaround) | — | `markAllRead()` has no caller |
| Per-id read / delete | markRead / — | Supported | `POST /notifications/:id/read` / `DELETE /notifications/:id` | Correct / Not-implemented | add delete if "remove" UX wanted | — |
| Type mapping | NotificationKind | Supported | type string | Correct (lossy) | map `bookmark`,`story_comment` (fold to System today) | — |
| Search users | searchUsers | Supported | `GET /v3/users/search?q=` | Correct | — | FULLTEXT ≥3 chars |
| Search posts/hashtags | not required | Not-supported | — | N/A | none (no backend source) | genuinely people-only |
| Search movies/TV | — | Supported-NEW-unused | `GET /v3/media/movies/search` | Not-implemented | add if movie-attach composer wanted | Spotify/movie lookups also unused |

### Profile / Follow / Mutes / Reporting / Settings
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| View profile / edit / username/email/phone | fetchUser/updateProfile | Supported | `GET /v3/users/:id`, `POST /settings/{profile,links,username,email,phone}` | Correct | — | raw counts abbreviated client-side |
| Viewer flags | isBlocked/isFollowedBy | Not-supported | viewer exposes only `is_following`,`is_muted` | Correct (defaults false) | none | — |
| Followers/following, follow/unfollow | lists + `{target}` | Supported | `/v3/users/follows/:type`, `POST/DELETE /v3/follows {target}` | Correct | — | — |
| Block / unblock / blocked list | as user-mute | Supported-different-flow | `POST /v3/mutes {target_user_id,action}`, `GET /settings/blocked` | Correct | — | vuse-only mutes invisible in-app |
| Report | report(targetId,reason) | Supported-different-flow | `POST /v3/reports {target_type,target_id,reason?}` — `target_type` REQUIRED | **Wrong-flow** | add `target_type` enum param + thread from callers | hard-coded `"message"` → can't report user/story/post |
| Get settings / per-key update | fetch/update(section,key,val) | Supported | `GET /v3/settings`, `POST /settings/preferences` (whole section) | Correct (RMW) | — | mechanism sound |
| **Safety inbox-gating toggles** | allow_only_registered/verified/from_country | Supported (in `inbox` section) | stored+enforced in `preferences.inbox` | **Wrong-flow** | write these 3 under section `"inbox"` (read+write same section) | **toggles revert on reload + gate never enforced** |
| Account deletion | deleteAccount | Supported | `POST /settings/account/delete {action:"deactivate"\|"delete"}` | Correct (re-mapped) | fix stale enum `wire="deactive"`→`"deactivate"` | latent trap if `.wire` read elsewhere |
| Language / theme | local prefs | Supported-NEW-unused (server side) | `preferences.{language,theme}` | Correct (local-only by design) | none | server sections never synced (intentional) |
| OG link-card prefs (Plus) | — | Supported-NEW-unused | `PUT /v3/settings/og` + profile `tagline` | Not-implemented | add if Plus link-card editor wanted | client never reads `tagline` |

### Stories
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| Tray / list | fetchStoriesFeed | Supported | `GET /v3/stories` flat array | Correct | — | grouping client-side; +1 `/auth/status` call for own-ring |
| Create story | createStory(localPath) | Supported-different-flow | `POST /v3/stories {image_id|image_url,caption}` | **Stub/501** (URL branch works) | client→CDN → image_id/url | create non-functional end-to-end today |
| Edit caption | — | Supported-NEW-unused | `PATCH /v3/stories/:id {caption}` | Not-implemented | add if edit wanted | only upstream≠local delta in stories |
| Delete / mark-viewed | delete / markViewed | Supported | `DELETE /v3/stories {id}` / `POST /v3/stories/views {id}` | Correct | — | body key `id` (not story_id) ✓ |
| Viewers | fetchStoryViews | Supported-different-flow | `GET /v3/stories/viewers?story_id=` author-only, no total/cursor | Correct (synthesized) | — | `totalCount`=page size; per-viewer like lost |
| Like / unlike | like/unlike | Supported | `POST/DELETE /v3/stories/:id/likes` | Correct | — | — |
| Likers / comments / comment-likes | — | Supported-unused | `/stories/:id/likers`, `/comments`, `/comments/:id/likes` | Not-implemented | add if story reactions/comments wanted | full subsystem unused |
| `viewCount` badge | Story.viewCount | Supported-but-dead | `viewers_count` never incremented server-side | Correct (maps dead field) | derive from viewers-list length | **always 0** (backend quirk; app can't fix) |

### Billing / Premium
| Feature | KMP requirement | Backend support | Correct backend flow | Current app status | Required app-only action | Risk/notes |
|---|---|---|---|---|---|---|
| Purchases | Web or iOS | Supported | Stripe via Oblien and StoreKit 2 | Android status only | — | No Android billing link |
| **Premium gating (isPlus)** | Gate features | Supported | `plus_active` | Implemented | — | Signed-in account |
| Verified badge | from Plus | Supported | `/auth/status.is_verified` + `plus_active` | Correct | — | the one server-trusted premium signal today |
| `GET /subscriptions/me` | — | Supported-NEW-unused | `{plus_active,plan,state,period_end}` | Not-implemented | adopt to reconcile premium gate | — |

---

## Prioritized app-only actions (no backend changes)

**P1 — functional bugs / broken flows (backend ready):**
1. **Inbox answering** → use `POST /v3/messages/reply {message_id,body}` (currently 404s). `RealRepositories.kt:514`.
2. **Safety inbox-gating toggles** → write `allow_only_registered/verified/from_country` under section `"inbox"` and read from the same place (currently revert + unenforced). `SettingsSubRoots.kt:410`, `RealRepositories.kt:911`.
3. **`updateInboxRules` clobbering** → read-merge-write the full `inbox` blob. `RealRepositories.kt:617`.
4. **`fetchReposters`** → pass message id, not threadId (currently empty/wrong). `FeedRepositoryImpl.kt:289`.
5. **Category/Discovery feed** → stop sending media_type into the industry filter (currently empty). `FeedRepositoryImpl.kt:463`.
6. **Premium gating** uses `plus_active` on the signed-in account.
7. **OAuth Google/Twitter** → capture redirect `code`(+`state`) in `WebOAuthLauncher`, call `/auth/*/exchange`. `AuthRepositoryImpl.kt:236`.
8. **Push registration** → wire FCM `onNewToken` producer + invoke `registerPushToken`. `AndroidPush.kt:32`.

**P2 — safety / data fidelity:**
9. **Flagged content** → map `flagged`/`flagged_reason` on inbox messages + blur/reveal (currently shows harmful content unblurred). Inbox DTO.
10. **Archive tab** → send `?archived=1`. `RealRepositories.kt:412`.
11. **Media/avatar/story/drawing upload** → implement the real **client→CDN** uploader to replace the 4 × 501 stubs; existing URL-attach paths then complete the flow. *(Not testable locally without a CDN/mock.)*

**P3 — adopt new backend capability (optional, product-driven):**
12. Server premium `GET /subscriptions/me`; message unsend / sender-location / delivered (Plus); story-caption edit; OG link-cards; movie search; notification delete; quote-tweet; feed seen/events; logged-in password change; `/auth/status` `pending_inbox` + `guest_avatar_url`; story likers/comments.

**Latent traps to tidy:** stale `AccountDeletionType.Deactivate.wire="deactive"`; stale upload KDoc in `BackendConfig.kt` / `MediaRepository`/`DrawingRepository` / project `CLAUDE.md` (describe a `/upload` endpoint that exists in neither backend); dead DM constants; `username` regex `{2,30}` not `{3,20}`.

## Upstream-vs-local delta catalog (what the latest backend added since the snapshot the app was built on)
- **Subscriptions** expose `GET /subscriptions/me`, `POST /subscriptions/{checkout,sync,portal,apple}` and provider webhooks.
- **New endpoints:** `POST /messages/:id/unsend`, `GET /messages/:id/sender-location`, `PATCH /stories/:id`, `PUT /settings/og`.
- **Changed responses:** `/auth/status` +`counts.pending_inbox` +`guest_avatar_url`; `GET /settings` +`plus_active`,`gender`,`og`; profile DTO +`tagline` (Plus); inbox `MessageDto` +`flagged`,`flagged_reason`,`sender_muted`,`sender_hint`,`sent_status`; `DELETE /devices/:id` now also revokes the session; notifications add `story_comment` type.
- **New migrations:** `0012_message_sender_hint`, `0013_og_preferences`, `0014_subscription_provider_unique`, `0015_message_delivered`, `0016_message_flagged`.
- **App impact:** all additive — nothing the app calls was removed or renamed, so there is **no breaking drift**; the app is simply behind on these (all silently ignored via lenient JSON). The only in-scope contract values the app should adopt are `flagged` (safety) and `plus_active` reconciliation (correctness).

## Backend completeness verdict
The latest `apps/api` is **complete and internally consistent** for the app's needs, with the deliberate exceptions of: direct media byte-upload (CDN-out-of-band by design), post/hashtag/full-text search (people-only), login profile-preview, anonymous authored posts, undo-delete, and per-conversation mute. One backend **data quirk** (not a contract issue): `stories.viewers_count` is never incremented, so the app must use the viewers-list length. Everything else the app requires is present and matched — the remaining work is **entirely on the app side** and requires **no backend modification**.

---

# Implementation report — app-side fixes (Phase 5)

> Scope guardrail honored: **zero backend changes.** No endpoint, schema, migration, seed, webhook, or contract in `apps/api` was added/removed/modified. The upstream `E:/onvo-kmp/upstream-onvo/apps/api` is treated as the immutable source of truth. Every fix below lives entirely inside the KMP app.
>
> **Verification harness.** Stood up the **upstream** `apps/api` locally (SQLite + Redis, `:1010`, seeded `you`/`password123`) — the source of truth — after discovering the previously-running `:1010` process was the *older* `onvo-new-api` snapshot, which omits newer wire fields (e.g. `flagged`). All live checks below ran against the upstream server. Final state: `:composeApp:compileKotlinDesktop` + `:composeApp:compileDebugKotlinAndroid` green; `:composeApp:desktopTest` (DI graph) green; `:data:desktopTest -Ponvo.liveTests=true` → **38 tests, 0 failures**; `ktlintCheck` (gating) green. iOS (K/N) compiles only under Xcode/macOS — not buildable on this Windows host (noted per item).

## Section 1 — Fixed app-side issues (backend already supported it; app was wrong)

| # | Feature | Old broken app behavior | Correct backend flow (now used) | Files changed (app only) | Compile / test result |
|---|---|---|---|---|---|
| 1 | **Inbox answering** | `replyToPost` always hit `POST /v3/posts/:threadId/replies`; the inbound message has no published thread yet, so it **404'd**. | When there's no published thread, answer via `POST /v3/messages/reply { message_id, body }`; only use `/posts/:threadId/replies` for a real thread. | `data/.../repository/RealRepositories.kt` (`replyToPost`), `data/.../config/BackendConfig.kt` (`MessagesReply`), `presentation/.../feature/misc/MiscViewModels.kt` (`submitReply` uses cached `threadId`, no 404'ing fetch) | Live `POST /messages/reply` → **200**; compiles; live suite green |
| 2 | **Safety inbox-gating toggles** | `allow_only_registered/verified/from_country` were written under the screen's own section, so they reverted on reload and never enforced. | Route those three keys to the `"inbox"` preference section on both read and write. | `data/.../repository/RealRepositories.kt` (`INBOX_GATING_KEYS`, `effectiveSection`) | `SettingsContractIntegrationTest` green |
| 3 | **`updateInboxRules` clobbering** | Wrote a fresh `inbox` blob, dropping every sibling key the server had. | Read-modify-write: `GET /v3/settings` → preserve the raw `inbox` object → write merged. | `data/.../repository/RealRepositories.kt` (`updateInboxRules`, `currentPreferenceSection`) | Compiles; settings live test green |
| 4 | **`fetchReposters` wrong id** | Keyed reposters by **thread id**, returning empty/wrong lists. | Reposters are keyed by **message id** → `GET /v3/posts/:messageId/reposters`. | `domain/.../repository/FeedRepository.kt` (param `messageId`), `data/.../repository/FeedRepositoryImpl.kt`, `ui/.../feature/home/PostInteractionsSheet.kt` + callers (`HomeRoot`, `MiscRoots`, `ProfileRoot`), `data/.../repository/StubRepositories.kt` | Compiles; DI green |
| 5 | **Report `target_type`** | Sent only `target_id`; backend validates `{ target_type, target_id:number, reason? }`. | Send `target_type` (`message`/`user`/`story`/`post`), numeric `target_id`, `reason` truncated to ≤50. New `ReportTarget` enum threaded UI→domain. | `domain/.../repository/SettingsRepository.kt` (`ReportTarget`), `data/.../repository/RealRepositories.kt`, `ui/.../navigation/Routes.kt`+`OnvoNavHost.kt`, `presentation/.../feature/generic/GenericViewModels.kt`, `ui/.../feature/generic/StoriesAndPremiumRoots.kt`, `ui/.../feature/profile/ProfileRoot.kt`, `StubRepositories.kt`, `MutationContractIntegrationTest.kt` | Live `POST /reports` all 4 types (numeric id) → **200**; `MutationContractIntegrationTest` green |
| 6 | **Archive tab** | Archive tab fetched the same inbox as the default tab. | `GET /v3/posts/inbox?archived=1`. | `data/.../repository/RealRepositories.kt` (`fetchInbox`) | Live `GET /posts/inbox?archived=1` → **200** |
| 7 | **Premium gating** | The account owns Plus access across platforms. | Android refreshes `plus_active` from `GET /auth/status`. |
| 8 | **Flagged content** | `flagged`/`flagged_reason` never parsed; auto-flagged posts/questions rendered **unblurred**. | Parse `flagged`/`flagged_reason` on posts (`MessageDtoV3`) and inbox messages; gate the body/media behind a tap-to-reveal content warning. | `domain/.../feature/feed/Post.kt`, `domain/.../feature/messaging/Message.kt`, `data/.../repository/FeedRepositoryImpl.kt`, `data/.../repository/RealRepositories.kt`, **new** `ui/.../feature/home/FlaggedContentGate.kt`, `ui/.../feature/home/PostThreadColumn.kt` (feed/discovery/profile), `ui/.../feature/misc/MiscRoots.kt` (post-details + bookmarks), `ui/.../feature/messages/InboxMessageCard.kt` | Compiles; live wire confirms `flagged`/`flagged_reason` present on the feed (the older snapshot omitted them) |
| 9 | **Explicit signup username** | Username was silently **derived from the email** local-part with a numeric-suffix collision retry; the user never chose their handle. | Collect an explicit `username` (required, `^[a-zA-Z0-9_]{2,30}$`, gated client-side) and POST it; a 409 surfaces as `UsernameAlreadyTaken` instead of auto-suffixing. | `domain/.../feature/auth/AuthEntities.kt` (`SignupPayload.username`), `presentation/.../feature/auth/signup/SignupViewModel.kt`, `ui/.../feature/auth/SignupAndResetRoots.kt`, `data/.../auth/AuthRepositoryImpl.kt` (`signup`; removed dead `deriveUsername`/`suffixUsername`), `SignupContractIntegrationTest.kt` | `SignupContractIntegrationTest` green (registers with an explicit username) |
| 10 | **OAuth code capture (Google/Twitter)** | `WebOAuthLauncher` returned a bare `Completed` with no `code`, so the `/exchange` step was impossible → always `OAuthFailed`. | Launcher now returns `Completed(code, state)`; shared `oauthLaunchResult(...)` classifier; data layer POSTs to `/v3/auth/{provider}/exchange` (`{code}` Google, `{code,state}` Twitter) → token pair. | `platform/.../auth/WebOAuthLauncher.kt` (commonMain), `OnvoOAuthBus.kt` (Android), `DesktopAuth.kt` (Desktop loopback), `IosAuth.kt` (iOS), `data/.../auth/AuthRepositoryImpl.kt` (`loginWithOAuth`) | Compiles desktop + Android; live `/auth/google/exchange` validates `{code}` (**422** on empty body, **503** "not configured" on valid shape → endpoint + body shape confirmed). iOS actual written but only links under Xcode/macOS. |
| 11 | **Push token registration (consumer)** | `registerPushToken`/`POST /v3/devices` existed but **nothing called it** — a minted FCM token was never sent. | New `PushRegistrationCoordinator` collects `PushTokenProvider.tokenStream()` while authenticated and forwards each token to `registerPushToken(token, platform)`. | **new** `data/.../push/PushRegistrationCoordinator.kt`, `composeApp/.../di/AppModules.kt` (`single` + `onClose{shutdown}`), `composeApp/.../App.kt` (`start()`) | Compiles; DI graph green; live `POST /devices` (android + desktop/no-token) → **200** |

**Latent tidy-ups also done:** signup `username` regex aligned to the backend's `{2,30}`; dead `deriveUsername`/`suffixUsername` removed; `StubFeedRepository.fetchReposters` param renamed to `messageId` (kills the override-name warning); 7 pre-existing `BackendConfig.kt` KDoc/EOL-comment ktlint violations fixed (blank line inserted) so `ktlintCheck` is green again.

## Section 2 — Remaining differences / not implemented (and why)

| # | Feature | Backend reality (upstream source of truth) | Current app handling | What it needs |
|---|---|---|---|---|
| A | **Category / Discovery media-type feed** | There is **no `media_type` filter** on any feed/posts endpoint. `GET /v3/posts/category/:category` filters the **industry** column, not media kind (movie/music/draw). | `fetchCategoryFeed` is documented as a gap and passes the category slug to the industry endpoint (KDoc explains it won't match media types). No fabrication. | **Backend/product decision** — requires a new `?media_type=` filter on the backend. Out of scope for app-only work; explicitly NOT implemented. |
| B | **Media / avatar / story / drawing byte upload** | The API **never receives bytes** (256 KiB body limit, no presign/upload endpoint). Bytes go **client → CDN** (`cdn.onvo.me`/`st.onvo.me`); the CDN calls server-to-server webhooks (`/webhooks/cdn/*`) to attach `media_url`. Create endpoints take a hosted `image_url`/`image_id`/`media_url`. | Already correct: `createPost`/`updateProfile`/`createStory` send hosted URLs; `createStory` returns a clear **501** when handed local bytes (explaining the CDN is out-of-band). No bug. | **Deployed CDN environment + the CDN's upload contract** (auth, multipart fields, response shape) — none of which live in this repo or run locally — **plus future UI work** (picker → direct CDN upload → progress). Not fixable against the API alone. |
| C | **OAuth full live handshake** | `/auth/{google,twitter}/{url,exchange}` exist and validate correctly, but require `GOOGLE_CLIENT_ID/SECRET` / `TWITTER_*` to be configured; the local server returns **503 "not configured"**. | Full client code path implemented and contract-verified (422/503). The iOS actual is written but K/N iOS only compiles under Xcode on macOS. | **Configured provider credentials + an interactive browser** (environment), and **macOS/Xcode** to compile-verify the iOS actual. Code is done; live end-to-end is environmental. |
| D | **FCM `onNewToken` producer** | `POST /v3/devices` is ready and verified. Firebase is applied only when `google-services.json` is present (absent in this repo). | The **consumer** side (coordinator → `registerPushToken`) is wired and verified. The Android `FirebaseMessagingService.onNewToken` producer (→ `IncomingTokenChannel`) and a declared service are absent. | **Firebase config (`google-services.json`) + a native messaging service** = future platform work. With Firebase configured, first-registration works via `currentToken()`; token *rotations* need the service. |
| E | **Two-step login profile preview** | Only `POST /v3/auth/exists → { exists }`; there is **no** name/avatar preview source. | Returns a minimal `LoginCandidate` (identifier echoed, other fields null). | **Product decision** — either a new backend lookup endpoint or collapse the login UI to a single identifier+password step. |
| F | **Optional new backend capabilities** (message unsend, sender-location/delivered for Plus, story-caption edit, OG link-cards, `GET /subscriptions/me`, notification delete, feed `seen`/`events`, story comments/likers) | Present in upstream; all **additive** — nothing the app calls was removed/renamed. | Silently ignored (lenient JSON); no breakage. | **Future feature + UI work**, product-driven. Not required for parity. |

> **Doc-staleness flag (not code):** the project-level `E:/onvo-kmp/CLAUDE.md` and the client `onvo-kmp/.../CLAUDE.md` still describe the client as targeting the **legacy v2** API. The code targets `/v3`. Updating those guides is a separate documentation task (no code impact).
