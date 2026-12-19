# ONVO client coverage

This review covers the consumer app in `apps/android`, the SwiftUI app in `apps/ios`, the Next.js app in `apps/web` and their shared v3 API. It describes the local changes and the tests run against them. Store purchases, signed-device behavior and production delivery still need verification.

## Where the clients agree

| Area | Behavior across the three clients | Remaining differences or checks |
| --- | --- | --- |
| Accounts | Sign in, register, recover a password with the emailed eight-character code, request email verification, and review signed-in devices. Google and X callbacks must match the provider and sign-in attempt. | Native registration creates an account and sends a verification link. Web registration checks an email code before creating the account. Verify provider redirects and mail delivery with test accounts. |
| Profiles and feeds | A profile lists published posts and reposts. Scrolling uses stable pagination. The API returns whether the viewer follows each person in search, followers and interaction lists. | The Android profile is reached through the drawer or profile links. Swift has a profile tab. Check long bios, large fonts and scrolling on devices. |
| Private accounts | The account owner can review requests in Notifications and remove followers from their own Followers list. A visitor can request access, see the pending state and cancel it. The badge includes pending requests when account status updates. | Firebase delivery remains untested. There is no separate push for a pending request or approval. |
| Questions, answers and comments | An answer can have one original question. Comments stay below the post. Replying to a comment sends its ID as the parent. Incoming, sent and archived questions are separate from DMs. A question can be published only once. | Very old data can lack parent or target IDs. Check long conversations and removed parents on devices. |
| Notifications | Profile alerts use the current username. A reply opens its thread and highlights the selected message. Inbox alerts can locate older and archived questions. Story alerts open the story. Read state, filters and removal are available. | Old alerts that lack message IDs may open the thread without a highlight. Push delivery, cold launch and account switching need a device pass. Firebase configuration was deferred. |
| Direct messages | Conversation list, earlier messages, text sending, unread counts, read acknowledgement and a profile entry point. | Check two-account delivery and badge synchronization. Attachments and live updates have no end-to-end coverage. |
| Discovery and posting | Six featured topics, API category identifiers, people search and public, followers-only and private audiences when creating a post. | The navigation differs by client. Changing an existing post's audience has no corresponding v3 route. |
| Sharing and interactions | Likes, bookmarks, reposts and thread links. The API checks the viewer's access for interactions. Only public posts can be reposted or used for public share previews. | Public HTTPS links open in the browser on Android. Native Android App Links need routing, signing fingerprints and domain verification. |
| Stories | A commenter can use their name or post as ONVO Guest for each comment and reply. The API hides a guest's identity from the story owner and other readers. The service keeps internal ownership for moderation. | Test upload permissions, playback, expiry, viewer lists and reporting on devices. |
| Attachments | Image attachments and song, film and TV catalog choices for posts and answers. The server resolves catalog IDs. A failed lookup returns an error before publishing. Legacy unresolved references show an unavailable attachment. | External catalog and CDN integration, device media permissions, drawing and voice features still need separate checks. |
| Settings | Account controls, safety and blocked words, quiet hours, scheduled inbox archiving, individual session revocation and Plus link previews. | Daily windows use UTC and can cross midnight. Automatic archiving applies to new incoming questions during enabled windows. Check existing schedules before release. |
| Appearance | Light and dark themes. English and Arabic are available. Android's profile header, statistics, post cards, question and answer grouping, and actions follow the Swift layout. | Test each native interface with larger fonts and Arabic. Some native copy and controls remain platform-specific. |
| Plus | The API verifies paid access. Web checkout uses Stripe through Oblien. Swift uses StoreKit 2 for purchase and restore. Android reads and refreshes the signed-in account’s status. | Test checkout, renewal, refunds, and restore against provider sandboxes. Android purchase options are deferred. |

Android also leaves comment history and authorized downloads disabled because the v3 API here has no routes for those actions. The Android ads repository is still a stub. This review covers the main customer workflows. It does not certify every screen, administrative function, translation or provider integration.

## Private accounts

In **Settings → Safety → Private account**, turning privacy on keeps existing followers. Existing accounts whose saved value is already `private` become protected when the updated API starts. Turning privacy off clears outstanding requests. People can then follow directly. No pending request counts as a follower or grants access.

| Who is looking at a private account? | What they can see |
| --- | --- |
| Signed-out visitor, non-follower or pending requester | Basic profile, links and totals. No posts, repost list, stories or follower lists. |
| Approved follower | Posts marked public or followers-only, active stories and follower lists. |
| Owner | Own posts including Only me, follower lists and request controls. |

A private account limits posts on that account. Interactions on someone else's public posts retain that post's audience. Inbox questions and DMs still follow the recipient's messaging preferences. Removing or blocking a follower revokes their access to private content. Unblocking does not restore a previous relationship. A signed-out visitor can still see a public account.

The API checks visibility when it serves a timeline, post, story, comment, notification destination, share link or link preview. The public website uses v3 throughout. iOS rechecks post access before displaying a thread and no longer falls back to saved profile posts offline. Privacy changes cannot retract prior downloads, screenshots, previously delivered content or copies already stored by another site or CDN. A cached media URL is outside the API access checks.

## Why the reported failures happened

- A published answer and an ordinary reply can both have `is_reply`. The API now identifies the original published message with `is_root`. Only its actual parent can supply the question. A missing root cannot turn the first comment into a post.
- Profile rows could repeat across page boundaries or include comments. The API orders posts and reposts consistently. Swift deduplicates identities, keeps loaded pages on return and constrains the connecting line inside a card. These address plausible causes of empty space. The reported gap still needs an iPhone scroll test.
- Follow alerts could look up a display name. Reply alerts sometimes pointed at the parent. The API now separates the current username, thread ID and selected message ID. Swift merges confirmed replies with in-flight thread loads by ID.
- Android called obsolete Google and X exchange routes and restricted reset codes to six digits. The API uses a one-time token for social login and eight letters and numbers for password recovery.
- Changing an email address could leave it verified. Verification links now apply only to the address they were sent to. Changing an address or password invalidates recovery credentials issued for the old account details.
- The account switch previously saved a setting without enforcing approval. A public preview endpoint could read an arbitrary message ID. Previews now require a published public root and are tested with a private post and an unpublished inbox question.
- Safety and inbox preferences could disagree about who may send a question. Shared settings now use the same rules in both screens. Hiding likes suppresses the actor's identity. The guest-story switch controls signed-out viewing separately from a commenter's identity choice.

## Checks completed locally

| Check | Result and limits |
| --- | --- |
| API | TypeScript passed. All 114 tests in 12 suites passed with PGlite and an isolated Redis instance. Firebase Admin loaded test keys from a runtime secret and a file. The test intercepted delivery before any device sends. |
| PostgreSQL 17 | Applied the schema twice over the previous schema in a disposable instance with a saved private account and follower. Both survived. All six account-privacy tests passed again, including simultaneous approval and cancellation. The billing migration was applied twice, and 14 billing and CDN tests also passed on PostgreSQL 17. |
| Oblien webhook | A local compiled API with production dependencies checked the Enterprise account and Stripe service checkout capabilities through read-only SDK calls. The receiver returned HTTP 401 for a modified signature and HTTP 200 for a signed readiness check. Registration and payment events used fixtures. A live provider delivery still requires deployment and registration. |
| Android | Debug assembly passed. Of 320 reported Kotlin test cases, 304 were offline checks and 16 were in live suites that returned early. The debug APK contains no billing permission or purchase SDK. No emulator or physical device was used. The screenshots use local fixtures with Compose Desktop. |
| iOS | Swift model and callback tests passed. All Swift files parsed. Networking, models and selected view model logic passed a separate Linux type check with substitutes for Apple-only dependencies. SwiftUI, signing and on-device scrolling still need Xcode. |
| Web | Production build and 17 Playwright scenarios passed with local fixture data. English and Arabic views were checked. Lint reported zero errors and nine image-element warnings. |
| Compose | Configuration validation passed. The running deployment and its data were left alone. |

## Release considerations

Run `npm run migrate` from `apps/api` against the intended database before switching traffic. The PostgreSQL schema adds `follow_requests`, `web_checkouts` and supporting indexes. Follow the [billing and CDN setup guide](../../api/BILLING.md) before enabling purchases. Do not mix old and new API instances during cutover. Older servers would still permit immediate follows and public reads. Update the API and share-rendering worker together, then ship the three clients. Older builds may display an immediate follow until they refresh their profile data.

Verification and password reset records now bind to the account details that issued them. People holding outstanding codes or links from older servers may need to request fresh ones after the rollout. Restart any interrupted social sign-in attempts.

1. Use two test accounts with different usernames and display names. Follow, rename, open an old alert, like a reply and tap a push with the app active, backgrounded and closed. Switch accounts and confirm private targets cannot cross accounts.
2. Open a standalone post, a named question and an anonymous question. Add owner comments and nested replies. Send while a thread loads, then refresh. Check for duplicate comments and incorrect parent links.
3. Scroll several profile pages containing posts, reposts and attachments. Return from a thread, refresh and retry after network loss. Repeat with large fonts, dark mode and right-to-left layout.
4. Test story comments with both identity choices. Read the results as the author, story owner and another viewer. Check DMs, receipts, unread counts, archive windows and quiet hours with two accounts.
5. Follow a private account, cancel, request again, decline and approve. Check the request badge and counts on all three clients. Remove the follower and try opening old notifications, direct URLs, shares, posts, bookmarks and stories from both accounts and as a guest. Switch back to public while requests are pending.
6. Verify web checkout through Oblien test mode and iOS subscriptions with the App Store sandbox, including restore on a second device and an account change. Confirm the API reports Plus for the correct account before treating a purchase as complete.

## Repeating the checks

- **API** — Run the TypeScript check and Vitest in `apps/api` with `RUN_INTEGRATION=1` and Redis set to a disposable instance. Vitest uses in-memory PGlite. Regression coverage includes `test/private-accounts.test.ts`, `test/thread-navigation.test.ts` and `test/account-emails.test.ts`.
- **Android** — In `apps/android`, run `./gradlew :composeApp:assembleDebug :data:desktopTest :presentation:desktopTest :ui:desktopTest :core:desktopTest :domain:desktopTest :platform:desktopTest -Ponvo.apiBaseUrl=http://127.0.0.1:1020/`. Leave live tests disabled for the fixture run. They return early and Gradle counts them as passed.
- **Web** — Run `apps/web/scripts/test-client-parity.sh` with Bash, Node, npm, rsync and curl. The script builds a temporary copy, uses localhost ports 39582 and 39583, blocks external browser requests and runs Playwright with fixtures. It downloads dependencies and does not use a production account. Web lint runs separately with `npm run lint` in `apps/web`.
- **Swift** — Run `apps/ios/scripts/test-thread-navigation.sh` with Swift installed. The harness compiles model and callback tests. Build the generated Xcode project on macOS to validate SwiftUI, entitlements and device integration.
