# ONVO — KMP / Compose Multiplatform client

> Monorepo integration (2026-09-17): imported from `ONVO-me/onvo-kmp` at
> `6e3ec0daf1b163a7747c2e4066257189ac6e4007` into `apps/android`.
> The active client uses the sibling `apps/api` v3 backend, JWT Bearer tokens,
> cursor pagination, and `{data}/{error}` envelopes. Legacy v2/two-token notes
> below are historical and must not override the current code or local API.
> Local USB testing uses host `http://127.0.0.1:10100/` (the client appends v3).
> Debug installs as `me.onvo.onvo.kmp.dev`, alongside the other ONVO apps.

## Overview

ONVO (`rootProject.name = "onvo"`) is a Kotlin Multiplatform + Compose Multiplatform social app (Threads/Instagram-style: feed, stories, DMs, music, drawing, movies, premium) targeting **Android**, **iOS** (arm64 + simulatorArm64), and **Desktop** (JVM). It is a faithful port of an existing React-Native app — most contracts carry RN-parity KDoc citing the legacy wire shape. The codebase is strict clean architecture with hand-written MVI in the presentation layer and Navigation 3 in the UI shell. Seven Gradle modules (`core`, `domain`, `data`, `platform`, `presentation`, `ui`, `composeApp`) are wired by five convention plugins in a `build-logic` composite build; all versions live in `gradle/libs.versions.toml`. Backend is the legacy ONVO v2 REST API (`api.onvo.me`); there is **no local database** (Room was removed). Toolchain: Kotlin 2.3.21, AGP 9.1.1, Gradle 9.4.1, JVM target 17, Android compileSdk/targetSdk 36 / minSdk 24.

> **Two backends in the workspace — don't confuse them.** This KMP client targets the **legacy** `api.onvo.me` REST API (`POST /token`, `/v2/status`, `/v2/auth/login`, `/v2/auth/signup`; HTTP-200-on-failure with body keys like `isLoged`/`statue`) — see `data/.../config/BackendConfig.kt` `EndpointPaths`. The sibling repo `onvo-new-api/` (Hono + TypeScript + Kysely, routes `/auth/token`, `/auth/login`, `/auth/register`, ISO timestamps, `{data}/{error}` envelope, JWT auth) is a **separate clean-rewrite backend that this client does NOT target**. Verify endpoint names against the legacy contract, not `onvo-new-api`.

## Commands

All commands use the Gradle wrapper. Module paths use `:`. The shell here is PowerShell — use `./gradlew` from Git Bash or `.\gradlew` from PowerShell.

### Build / assemble / run
```bash
./gradlew :composeApp:assembleDebug              # Android debug APK
./gradlew :composeApp:assembleRelease            # Android release APK (minify currently OFF)
./gradlew :composeApp:bundleRelease              # Android AAB
./gradlew :composeApp:installDebug               # install debug on a device/emulator
./gradlew :composeApp:run                        # run Desktop app (mainClass me.onvo.composeApp.desktop.MainKt)
./gradlew clean                                  # delete build dir (root task)
```

### Desktop packaging (needs a JDK 21 with jpackage — NOT Android Studio's JBR)
```bash
./gradlew :composeApp:packageDistributionForCurrentOS
./gradlew :composeApp:packageDmg                 # macOS
./gradlew :composeApp:packageMsi                 # Windows
./gradlew :composeApp:packageDeb                 # Linux
```
`javaHome` resolves from `org.gradle.java.home` prop → `JAVA_HOME` env → `C:\Program Files\Java\jdk-21`. Do NOT commit `org.gradle.java.home`.

### iOS framework
```bash
./gradlew :composeApp:embedAndSignAppleFrameworkForXcode    # invoked by Xcode's "Compile Kotlin Framework" build phase
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64   # raw framework, simulator
./gradlew :composeApp:linkReleaseFrameworkIosArm64          # raw framework, device
```
Build the iOS app from Xcode (`iosApp/iosApp.xcodeproj`); the shell phase runs `embedAndSignAppleFrameworkForXcode` for you.

### Test
```bash
./gradlew allTests                  # KMP aggregate test task (preferred)
./gradlew test                      # all
./gradlew :presentation:desktopTest # JVM unit tests for a module (also :ui :data :core ...)
./gradlew :composeApp:desktopTest   # Compose UI / DI-graph tests (compose.desktop.uiTestJUnit4)
./gradlew :core:testDebugUnitTest   # Android-variant unit tests
./gradlew :composeApp:iosSimulatorArm64Test   # iOS tests
```
`:data` has live contract tests gated by `-Ponvo.liveTests` / `ONVO_LIVE_TESTS` that hit a local `onvo-api` at `localhost:1010`; they are off by default.

### Lint / format
```bash
./gradlew ktlintCheck      # GATING (ignoreFailures=false); HTML + CHECKSTYLE reports
./gradlew ktlintFormat     # auto-fix
./gradlew detekt           # NON-gating (ignoreFailures=true)
./gradlew check            # verification incl. ktlint
```

### Backend URL / secret overrides (build/run time)
```bash
./gradlew :composeApp:installDebug -Ponvo.apiBaseUrl=http://10.0.2.2:1010/
# also: -Ponvo.uploadBaseUrl=... -Ponvo.cdnBaseUrl=...  (flow into :data BuildConfig)
# secrets: -PADMOB_APP_ID=...
```

## Module map

| Module | Plugin | Source sets | Purpose |
|---|---|---|---|
| `:core` | `onvo.kmp` | commonMain only | `AppResult`/`AppError`, `DispatcherProvider`, `AppLogger`, `CrashReporter`/`CrashReporting`, `FeatureFlag`, `UiText`. Dependency-light primitives. |
| `:domain` | `onvo.kmp` | commonMain only | Domain models, repository interfaces, the 7 auth use cases, `PostInteractionStore`, `SessionScopedCache`. Pure Kotlin (no Ktor/Koin/Compose). |
| `:data` | `onvo.kmp.android.library` | common/android/ios/desktop | The ONLY module that talks to backends: repository impls, DTOs + mappers, shared Ktor `HttpClient`, `KvStore` (multiplatform-settings). |
| `:platform` | `onvo.kmp.android.library` | common/android/ios/desktop | `expect`/`actual` native bridges (storage, media, billing, ads, push, OAuth, system services). NO Compose. |
| `:presentation` | `onvo.kmp` | commonMain only | One MVI `ViewModel` per screen (State/Intent/Effect). Depends only on `:domain` + `:core`. |
| `:ui` | `onvo.kmp.compose.android.library` | common/android/ios/desktop | App shell: Navigation 3, `OnvoTheme` design system, `OnvoNavHost`, feature `*Root` composables, Coil 3 config. |
| `:composeApp` | `onvo.android.application` + `onvo.detekt` (+ KMP/Compose plugins directly) | common/android/ios/desktop | App/assembly root: `App()`, Koin `appModules()`, per-platform entry points, generated Compose Resources, icon `CompositionLocal` bindings. |

`build-logic/convention/` is a composite build publishing the five `onvo.*` convention plugins (`onvo.kmp` → `onvo.kmp.android.library` → `onvo.kmp.compose.android.library`; plus `onvo.android.application`, `onvo.detekt`).

## Architecture & layering rules

Dependency direction (enforced by each module's declared deps):

```
:core   (leaf, depends on nothing internal)
  ├─ :domain      → :core
  ├─ :platform    → :core
  ├─ :data        → :core, :domain, :platform
  ├─ :presentation→ :core, :domain
  ├─ :ui          → :core, :domain, :presentation, :platform     (NOT :data)
  └─ :composeApp  → all six   (the ONLY DI/assembly point)
```

Hard rules — do NOT violate:
- **`:ui` must never depend on `:data`.** UI talks to repositories only through `:domain` interfaces resolved via Koin.
- **`:data` is the only module that knows backend URLs or sees raw HTTP/exceptions.** It maps everything to `:domain` models + `AppError` before crossing the boundary.
- **`:domain` stays pure** — no Ktor, Koin, Compose, `@Serializable`, or HTTP. It declares contracts only.
- **`:presentation` never imports `:data` or `:platform`** and never references `kotlinx.coroutines.Dispatchers` directly (inject `DispatcherProvider`).
- **`:platform` must not depend on Compose** and must never throw across the bridge — return a sealed "not available/failed" result.
- **`:composeApp` is the sole DI assembly point** (`appModules()`), the only place that wires impls to interfaces and binds platform `*Factory().create()` instances.
- **`:ui` must never import `:composeApp` `Res`** (would invert the graph). Drawables/fonts/logos are threaded in via `CompositionLocal`s or function params with null-safe fallbacks.

## Key conventions

- **Type-safe project accessors**: `implementation(projects.core)`, never `project(":core")`.
- **All versions in `gradle/libs.versions.toml`**; reference via `libs.*` / `libs.plugins.*`. Never hardcode a version in a module build file.
- **Result types**: fallible suspend functions return `AppResult<T, AppError>` or `EmptyResult<AppError>` (= `AppResult<Unit, AppError>`). No exceptions cross module boundaries. Always rethrow `CancellationException` before mapping.
- **Observable state** is a `Flow` property on the repository (`authState`, `currentUser`, music/theme/premium streams), not a suspend getter.
- **Immutable collections**: every list in domain models / MVI State is `ImmutableList` (`persistentListOf()`), for Compose stability.
- **`expect`/`actual`** for thin platform seams only; actual files use `.android.kt` / `.ios.kt` / `.desktop.kt` suffixes. The JVM desktop source set is `desktopMain`/`desktopTest` (not `jvmMain`). KMP compiles with `-Xexpect-actual-classes`.
- **MVI shape** (hand-written, no base class — `common/MviContract.kt` is documentation only):
  - Contract named `<Feature>Contract` nesting `data class State`, `sealed interface Intent`, `sealed interface Effect`.
  - `private val _state = MutableStateFlow(State()); val state = _state.asStateFlow()`; mutate via `_state.update { it.copy(...) }`.
  - One-shot effects: `private val _effect = Channel<Effect>(Channel.BUFFERED); val effect = _effect.receiveAsFlow()`.
  - Single `fun onIntent(intent: Intent)` with exhaustive `when`. Terminology is **Intent** + **Effect** (not Action/Event). No Result/PartialState type — this is NOT 4-type MVI.
  - Wrap repo/use-case calls in `withContext(dispatchers.io)`. Surface errors as `Effect.ShowError(UiText)` (transient) or `State.error: UiText?` (persistent), generally `UiText.Resource("error_*")`. Navigation/share/haptics are modelled as Effects — never performed in the VM.
  - Persist free-text input across process death with `SavedStateHandle` under a dotted key (e.g. `"login.identifier"`).
  - Use cases exist ONLY for auth; other features call repositories directly.
- **UI composables**: Root/Screen split — public `XxxRoot` binds the VM via `koinViewModel()`, collects `state` with `collectAsStateWithLifecycle()`, routes `effect` through `ObserveAsEvents` (raw `LaunchedEffect{collect}` is forbidden), and maps Effects to nav callback lambdas. Read tokens through the `OnvoTheme` accessor (`OnvoTheme.colors/spacing/typography/iconSizes`), not hardcoded hex/dp (except documented RN-literal one-offs). Inject repos/services with `koinInject()`.
- **Cross-screen engagement sync**: delegate like/bookmark/repost to the shared `PostInteractionStore` (seed + toggle + observe `posts`); never mutate engagement counts locally.
- **Routes**: `sealed interface OnvoRoute`; `data object` for parameterless, `data class` for parameterized. Do NOT annotate `@Serializable` (back stack is an in-memory `SnapshotStateList`).
- **Code style**: 4-space indent, max line 140 (`.editorconfig`); ktlint disables filename/function-naming/property-naming/no-wildcard-imports.
- **Compose stability**: add new cross-module immutable types' packages to `compose_compiler_config.conf` (uses `//` comments).
- **App version** is single-sourced in `gradle.properties` (`onvo.versionName` / `onvo.versionCode`) → Android (convention plugin) + Desktop (`packageVersion`). iOS is mirrored MANUALLY in `iosApp/iosApp/Info.plist` + `project.pbxproj`.

## Where things live ("to add X, touch these files")

| Task | Files to touch |
|---|---|
| **Add a screen** | 1) route in `ui/.../navigation/Routes.kt`; 2) `entry<NewRoute>{...}` (with `metadata=modalEnterTransition` if modal) in `SignedInShell`'s entryProvider in `ui/.../navigation/OnvoNavHost.kt`; 3) branch in `RenderRoute`; 4) if modal, add to `isModalRoute()`; 5) feature `*Root` in `ui/.../feature/<area>/`; 6) `<Feature>Contract` + `<Feature>ViewModel` in `presentation/.../feature/<area>/`; 7) `viewModel { }` binding in `composeApp/.../di/AppModules.kt` (`presentationModule`). |
| **Add an endpoint** | 1) path in `data/.../config/BackendConfig.kt` `EndpointPaths` (never inline URL literals); 2) method on the `:domain` repository interface (returns `AppResult`/`EmptyResult`); 3) impl in the matching `data/.../repository/*Impl.kt` (build request → `res.toAppErrorOrNull(body)` → parse → map → `AppResult.success`; `catch(Throwable) → toAppError()`); DTOs + mappers live alongside that impl (or `auth/AuthDtos.kt`). |
| **Add a repository** | interface in `domain/.../repository/`; `*Impl` in `data/.../repository/` (often packed into `RealRepositories.kt`/`StubRepositories.kt`); bind in `dataModule` in `AppModules.kt` (register `onClose { it.shutdown() }` if it owns an app-lifetime scope). |
| **Add a platform capability** | `expect` interface (+ `expect class XxxFactory { fun create(): Xxx }`) in `platform/src/commonMain/.../<package>/`; `actual` per target (`Android*.kt`/`Ios*.kt`/`Desktop*.kt`); return a "not available" sealed case where unsupported; bind via `XxxFactory().create()` in `platformModule` in `AppModules.kt`. |
| **Add a Koin binding** | `composeApp/.../di/AppModules.kt` — pick `coreModule` / `platformModule` / `dataModule` / `domainModule` / `presentationModule`. `appModules()` aggregates all five and is called by every platform's `startKoin`. Verify with `:composeApp:desktopTest` (`DiGraphTest`, defined in `composeApp/src/commonTest/.../DiGraphTest.kt` but executed by the `:composeApp:desktopTest` task on the JVM/desktop target). |
| **Add a UI drawable/icon** | drop into `composeApp/composeResources/`, then bind into `:ui` via a `CompositionLocal` at the composition root (`composeApp/.../App.kt` `ThemedRoot`). Never import `Res` from `:ui`. |
| **Add a design token** | `ui/.../theme/OnvoColors.kt` / `OnvoSpacing.kt` / `OnvoTypography.kt` / `OnvoShapes.kt` (each `@Immutable`, exposed via `LocalOnvo*` + the `OnvoTheme` accessor). |
| **Add a feature flag** | `FeatureFlag` enum + `StaticFeatureFlagProvider` defaults in `core/.../flag/FeatureFlagProvider.kt`. |
| **Add an error variant** | extend the right sealed sub-interface in `core/.../error/AppError.kt` (every leaf keeps `override val cause: Throwable? = null`). |
| **Bump app version** | `gradle.properties` (`onvo.versionName`/`onvo.versionCode`) AND manually mirror to `iosApp/iosApp/Info.plist` + `iosApp/iosApp.xcodeproj/project.pbxproj`. |

## Gotchas

- **No database / no DataStore.** Room was wired then removed (zero `@Entity`/`@Dao`/`@Database`); `room-*`/`sqlite`/`ksp` are catalog-declared but NOT applied. Persistence = `SecureStorage` (tokens/fingerprint) + multiplatform-settings `KvStore` (theme/language prefs). `:platform/db` only supplies the per-platform DB file path.
- **Two-token auth (OD-090).** The `Authorization: Bearer` is ALWAYS the device `BOOTSTRAP_TOKEN` from `POST /token`. The login `session_id` (`USER_TOKEN`) is only a client-side "logged in" gate, never a transport credential; the backend identifies the user via `X-Device-Fingerprint`.
- **Legacy backend returns HTTP 200 on failures.** Auth and several mutations encode success/error in the body (`isLoged`/`error` keys). Impls read the body first and classify via `toAppErrorOrNull(body)` + explicit error-key checks. Cold-boot session validation uses `POST /v2/status` whose envelope (`StatusResponseDto`, top-level typo key `"statue"`, short field names) differs from login — using `AuthResponse` there silently logs everyone out (OD-091).
- **Defensive list parsing is load-bearing.** Timeline/inbox arrays are decoded as `List<JsonElement>` per-element so one stray row (spliced "suggested" block, ad) can't fail the whole page and kill load-more. Pagination is per-resource: posts/timeline/DMs use `PageCursor.IdRange` (must send both id AND timestamp, `fs`/`ls`); followers/stories/notifications use `PageCursor.Offset`.
- **Multipart uploads must set `contentType` explicitly** to override `defaultRequest`'s forced `application/json`, or `st.onvo.me`/`cdn.onvo.me` reject with 401.
- **Desktop blank-white-screen trap.** Compose Multiplatform's plain `Window` does not install `LocalViewModelStoreOwner`/`LocalSavedStateRegistryOwner`/`LocalLifecycleOwner`. `AppOwners` (in `composeApp/.../App.kt`) hand-wires them and is created in `remember { ... .also { it.start() } }` — NOT a `DisposableEffect` — so `performRestore` + `enableSavedStateHandles` complete before the first `koinViewModel()` composes.
- **Account-switch safety.** `SignedInShell` is wrapped in `key(userId)` so switching accounts rebuilds the `NavDisplay` + per-entry ViewModels; on logout both `SessionScopedCache.clearSession()` (in `AuthRepositoryImpl`) and `owners.clearSessionViewModels()` run.
- **Navigation 3 specifics.** Signed-OUT flow is a plain `when(screen)` (NOT `NavDisplay`); only the signed-IN shell uses Nav3. The back stack is a self-owned `SnapshotStateList` you mutate directly; `updateBackStack()` uses `Snapshot.withMutableSnapshot` to avoid an empty-backstack crash. Per-entry decorator order is `rememberSaveableStateHolderNavEntryDecorator()` then `rememberViewModelStoreNavEntryDecorator()`; shell-shared VMs (Music/Stories) are obtained ABOVE the decorator. Bottom bar shows only when `activeStackDepth == 1`.
- **`iosX64` is deliberately dropped** (compose-webview 2.0.3 pins compose runtime 1.8.0 which has no iosX64 variant); use `iosSimulatorArm64` on Apple Silicon.
- **AGP 9 escape hatches** in `gradle.properties`: `android.builtInKotlin=false`, `android.newDsl=false` keep `com.android.library` + KMP working (documented TODO to migrate to `com.android.kotlin.multiplatform.library`).
- **Detekt config dir is missing.** `OnvoDetektConventionPlugin` references `config/detekt/detekt.yml` + `baseline.xml`, which do NOT exist on disk yet; detekt runs on defaults (`buildUponDefaultConfig=true`) and never gates (`ignoreFailures=true`). ktlint IS gating.
- **Firebase is conditional & iOS-only-stubbed.** `googleServices`/`firebaseCrashlytics` plugins apply only if `composeApp/src/androidMain/google-services.json` exists (currently absent → logged warning, build still succeeds). No `Podfile`/`GoogleService-Info.plist` — iOS Firebase/AdMob via CocoaPods is a TODO. Many platform capabilities are intentional stubs (iOS Apple Sign-In, iOS/Desktop ads & video, Desktop audio, biometrics, deep linking).
- **Stray/leftover code**: `presentation/Alpha.kt` + `Beta.kt` are unrelated arithmetic placeholders; `ui/.../common/SponsoredRow.kt` contains a duplicate typo'd `UiText.resolvse()` (canonical resolver is `UiTextResolver.kt`); `MusicPlayerViewModel` has no Effect channel; `SettingsViewModel` has no StateFlow (State is a `data object`).
- **Big multi-feature files**: `presentation/.../feature/generic/GenericViewModels.kt` (5 features), `misc/MiscViewModels.kt` (6 features), and `ui/.../feature/misc/MiscRoots.kt` (1802 lines, 6 screens) intentionally bundle several features per file.
