# KMP → onvo-new-api Migration Status (FINAL)

> This document records the original Android migration. See [current coverage across Android, iOS and web](SWIFT_PARITY.md) for later changes to the clients and API.

The KMP client has been migrated **entirely client-side** off the legacy `api.onvo.me` v2 backend
onto **onvo-new-api** (`/v3`, JWT bearer, `{data}`/`{error}` envelope). **The backend was NOT
modified** — only the app's `:data` layer changed. Per-endpoint research mapping is in
`MIGRATION_MAPPING.md`.

## Verification (all green)
- **Desktop compile:** `./gradlew :composeApp:compileKotlinDesktop` → BUILD SUCCESSFUL.
- **Data-layer tests:** `./gradlew :data:cleanDesktopTest :data:desktopTest -Ponvo.liveTests=true` → **38 tests, 0 failures** (live contract tests run against a locally-running, seeded onvo-new-api).
- **No legacy references in active code:** `EndpointPaths` object removed; **zero `"v2/"` path strings**; no legacy auth DTOs in code; `X-Device-Fingerprint`/`isLoged` appear only in explanatory comments; `api.onvo.me` appears only in the (configurable) production base-URL fallback.

## Networking foundation (migrated)
| Concern | Implementation |
|---|---|
| Base URL | host root + `v3/` (client appends prefix); `ApiV3` holds version-less paths. Desktop dev defaults to `http://127.0.0.1:1010/`; override per platform with `-Ponvo.apiBaseUrl=…` |
| Auth | `Authorization: Bearer <access_token>`; single-flight refresh via `POST /v3/auth/refresh` on `401 token_expired` / `unauthorized`+`details.refresh`; clears tokens (logout) on refresh failure |
| Token storage | `StorageKeys.ACCESS_TOKEN` / `REFRESH_TOKEN` / `VUSE` (legacy two-token + `X-Device-Fingerprint` scheme removed from the request path) |
| Envelope | `Envelope<T>{data, meta}` unwrap; `PageMeta{cursor, hasMore}` keyset pagination |
| Errors | `{error:{code,message}}` → `AppError` by code+status (`+ Network.RateLimited/RegionBlocked/Conflict`) |
| Password | sent raw (server argon2id) — MD5 `PasswordHasher` removed from the request path |

## Repositories — all migrated to `/v3`
| Repository | Endpoints | Live contract test |
|---|---|---|
| **AuthRepository** | `/v3/auth/{login,register,refresh,logout,status,exists,reset/request,reset/submit,password/change,apple,*/url,*/exchange}` | `AuthRepositoryLiveIntegrationTest`, `SignupContractIntegrationTest` |
| **FeedRepository** + **PostInteractionStore** | `/v3/feed/home`, `/v3/posts/*`, `/v3/likes`, `/v3/bookmarks`, `/v3/messages/repost`, `DELETE /v3/messages/:id/reposts`, `DELETE /v3/messages` | `FeedContractIntegrationTest`, `DiscoveryFeedContractIntegrationTest`, `PostWithMediaContractIntegrationTest`, `MutationContractIntegrationTest`, `ReadEndpointsContractIntegrationTest`, `RequestContractMockTest` |
| **UserRepository** (profile, edit, follow/unfollow, followers/following) | `/v3/users/:id`, `/v3/users/{search,suggested}`, `/v3/users/follows/:type`, `/v3/follows`, `/v3/settings/{profile,links,username,email,phone}` | `UserContractIntegrationTest` |
| **SearchRepository** | `/v3/users/search` | (covered by ReadEndpoints) |
| **NotificationsRepository** | `/v3/notifications`, `/v3/notifications/:id/read` | `PushNotifyRulesContractIntegrationTest` |
| **DeviceTokenRepository** | `/v3/devices` (register), `DELETE /v3/devices/:id` | `PushNotifyRulesContractIntegrationTest` |
| **StoriesRepository** | `/v3/stories`, `/v3/stories/views`, `/v3/stories/viewers`, `/v3/stories/:id/likes`, `/v3/stories/:id/comments` | `StoriesMessagesContractIntegrationTest` |
| **MessagingRepository** (DMs + anon inbox) | `/v3/posts/inbox`, `/v3/posts/:id/replies`, `/v3/dms`, `/v3/dms/:user_id`, `/v3/dms/:user_id/read`, `/v3/dms/unread/count` | `StoriesMessagesContractIntegrationTest` |
| **SettingsRepository** + **Blocking** + **Reporting** | `/v3/settings`, `/v3/settings/preferences`, `/v3/settings/blocked`, `/v3/settings/account/delete`, `/v3/mutes`, `/v3/reports` | `SettingsContractIntegrationTest`, `PushNotifyRulesContractIntegrationTest` |
| **MediaRepository** | (no upload endpoint — see gaps) | `MediaUploadContractIntegrationTest` (asserts the gap) |
| **DrawingRepository** | (no upload endpoint — see gaps) | — |
| **MusicRepository** (`LocalAudioMusicRepository`) | local only (no backend HTTP) | — |
| **Plus / AdsRepository** | Account status from `plus_active`. AdMob remains client-side. |

## Client-side adaptations (made because the existing API differs — NO backend change)
- **Thread by message id:** `GET /v3/posts/:id` is keyed by the POST id, but the app navigates by message id. `fetchThread`/`fetchPost` take the post-container id (`threadId`, resolved from `PostInteractionStore`, which every feed surface seeds before navigation) and select the navigated message as the thread root.
- **Notification unread count:** no dedicated endpoint → read `GET /v3/auth/status` → `counts.unread_notifications`.
- **Mark all notifications read:** no `read-all` endpoint → `GET /v3/notifications` transitions `unread`→`seen`, clearing the badge.
- **Per-key settings update:** no per-key endpoint → read-modify-write the whole section via `POST /v3/settings/preferences`.
- **Conversation mute:** no per-conversation mute → returns a clean failure; callers block the sender via `POST /v3/mutes` (user-level block) in `BlockingRepository`.
- **Reporting:** `report(targetId, reason)` defaults `target_type` to `"message"` for `POST /v3/reports`.
- **Stories tray:** `GET /v3/stories` is a flat array → grouped by user client-side; own story split using `GET /v3/auth/status`.
- **Signup username:** the v3 register requires a username (the legacy signup UI collects none) → derived from the email local-part (sanitized), with a numeric-suffix retry on 409 conflict. *(Recommend: add a username field to the signup screen.)*
- **Account deletion:** legacy wire `"deactive"` re-mapped to the valid v3 `"deactivate"`.

## TRUE backend gaps — surfaced as clean failures + `// TODO(backend gap)` (NO backend change)
| Gap | Where | Behavior |
|---|---|---|
| Image/media upload | `MediaRepository.uploadImage` | `ClientError(501)` — onvo-new-api has no upload endpoint (media is CDN-hosted out-of-band) |
| Drawing upload | `DrawingRepository.upload` | `ClientError(501)` |
| Story image from local bytes | `StoriesRepository.createStory` | `ClientError(501)` (works if handed a hosted `image_url`) |
| Avatar/cover upload | `UserRepository.uploadProfilePhoto` | `ClientError(501)` |
| Account-control waitlist | `UserRepository.requestAccountControlNotify` | `ClientError(404)` — no `/v3` equivalent |
| Hashtag / post / full-text search | `SearchRepository` | only `/v3/users/search` (people) exists; other query types return empty/clean failure |
| Per-conversation mute | `MessagingRepository.mute/unmute` | clean failure — use user-level block instead |
| OAuth redirect-code capture | `AuthRepository` Google/Twitter | the `/v3/auth/*/exchange` endpoints exist; the client's `WebOAuthLauncher` must be extended to surface the redirect `code` (returns `OAuthFailed` until then) |
| Anonymous public-post creation | `FeedRepository.createPost(anonymous=true)` | `ClientError(422)` — `POST /v3/posts` has no anon flag |
| Undo-delete / restore | `FeedRepository.undoDelete` | `ClientError(404)` — deletes are hard, no restore route |

## Notes / residual (inert, non-blocking)
- **Production base URL:** `ProductionBackend.DEFAULT` still uses host `api.onvo.me` (host unchanged); the client now calls it under `/v3` with the new contract. Point it at wherever onvo-new-api is deployed. Dev overrides to `http://127.0.0.1:1010/`.
- `DeviceFingerprintGenerator` is still computed/stored locally but is no longer sent as a header (the `ApiClientFactory` param is retained, unused, for DI stability).
- Two unused legacy `StorageKeys` constants (`USER_TOKEN`, `BOOTSTRAP_TOKEN`) remain as inert declarations.
- `:data:ktlintCheck` has pre-existing style violations in some `desktopTest`/migrated files (formatting only). The compile + test gates pass; run `./gradlew :data:ktlintFormat` for a separate style-only pass if desired.

## How to run
1. Start onvo-new-api locally (its own README/`docs/ARCHITECTURE.md`): Redis on :6379, then the API on :1010 (SQLite zero-config), then `npm run seed`. Login `you` / `password123`.
2. KMP Desktop against local API: `./gradlew :composeApp:run -Ponvo.apiBaseUrl=http://127.0.0.1:1010/`
3. Live data-layer contract tests: `./gradlew :data:desktopTest -Ponvo.liveTests=true`
