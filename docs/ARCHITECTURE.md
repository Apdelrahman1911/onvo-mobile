# onvo-kmp — Architecture

ONVO (`rootProject.name = "onvo"`) is a **Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP)** social application — a Threads/Instagram-style client offering a timeline feed, ephemeral stories, direct messages, an in-app music player, a drawing canvas, movie/series posts, and a premium subscription tier. A single shared Kotlin codebase compiles to native binaries on **Android**, **iOS** (device `iosArm64` + `iosSimulatorArm64`), and **Desktop** (JVM), with one shared Compose UI tree rendered on all three. The project is a faithful port of an existing React-Native app, so most domain contracts carry RN-parity KDoc documenting the exact legacy wire shapes they mirror; the backend it targets is the legacy ONVO v2 REST API at `api.onvo.me` (HTTP-200-on-failure semantics, body-encoded errors), **not** the sibling `onvo-new-api` clean-rewrite service in the workspace.

Architecturally the app is **strict Clean Architecture with hand-written MVI** in the presentation layer. The code is split across **seven Gradle modules** (`core`, `domain`, `data`, `platform`, `presentation`, `ui`, `composeApp`) whose dependency direction is enforced by the dependencies each module declares — `:domain` sits at the centre as a pure-Kotlin contract surface (repository interfaces, models, use cases), `:data` implements those contracts against the backend, and `:presentation` depends only on the abstractions. The UI shell uses **Navigation 3** (`NavDisplay` with a self-owned `SnapshotStateList` back stack) and a token-based `OnvoTheme` design system. There is intentionally **no local database** (Room was wired then removed); persistence is limited to secure token storage and a key-value settings store.

The build is layered into a `build-logic` composite build that publishes **five custom convention plugins** (`onvo.kmp` → `onvo.kmp.android.library` → `onvo.kmp.compose.android.library`, plus `onvo.android.application` and `onvo.detekt`), each module applying the most specific plugin it needs. All dependency versions are centralized in `gradle/libs.versions.toml`, and the app version is single-sourced from `gradle.properties` (`onvo.versionName` / `onvo.versionCode`). Fallible suspend functions return `AppResult<T, AppError>` / `EmptyResult<AppError>` rather than throwing, observable state is exposed as `Flow`, and every collection in domain models and MVI state is an `ImmutableList` for Compose stability.

## Tech stack

Versions are sourced from `gradle/libs.versions.toml`. "Common" means available to all targets via `commonMain`; Android-only libraries are confined to `androidMain` source sets in `:platform` / `:composeApp`.

| Layer | Library | Version | Scope |
|---|---|---|---|
| Language / toolchain | Kotlin | 2.3.21 | all |
| | Gradle (wrapper) | 9.4.1 | build |
| | Android Gradle Plugin (AGP) | 9.1.1 | build |
| | JVM target | 17 | all |
| | Android SDK | compileSdk/targetSdk 36, minSdk 24 | android |
| UI toolkit | Compose Multiplatform | 1.11.0 | common |
| | Coil (image loading) | 3.4.0 (`coil-compose` + `coil-network-ktor3`) | common |
| | qrose (QR encoder) | 1.0.1 | common |
| | compose-webview-multiplatform | 2.0.3 | common |
| Navigation | Navigation 3 (`navigation3-ui` JetBrains fork + `navigation3-runtime` Google) | 1.1.1 | common |
| | `lifecycle-viewmodel-navigation3` (JetBrains fork) | 2.10.0 | common |
| Presentation / lifecycle | AndroidX KMP Lifecycle / ViewModel (`org.jetbrains.androidx.lifecycle`) | 2.10.0 | common |
| Dependency injection | Koin (BOM: core / compose / compose-viewmodel / compose-viewmodel-navigation; `koin-android` on Android) | 4.1.1 | common (+android) |
| Networking | Ktor client (core / content-negotiation / logging / auth / kotlinx-json) | 3.5.0 | common |
| | Ktor engines — OkHttp / Darwin / CIO | 3.5.0 | android / ios / desktop |
| Serialization | kotlinx-serialization-json | 1.9.0 | common |
| Concurrency | kotlinx-coroutines-core | 1.10.2 | common |
| Collections | kotlinx-collections-immutable | 0.5.0-beta01 | common |
| Date / time | kotlinx-datetime (`kotlin.time.Instant`) | 0.8.0 | common |
| Key-value storage | multiplatform-settings (+ no-arg / coroutines) | 1.3.0 | common |
| Logging | Kermit | 2.0.8 | common |
| Push / crash (Android) | Firebase BOM (messaging + crashlytics) | 33.7.0 | android |
| Ads (Android) | Google Play Services Ads (AdMob) | 23.6.0 | android |
| Plus access | Signed-in account `plus_active` from `GET /v3/auth/status` | API v3 | shared |
| Media (Android) | Media3 / ExoPlayer (`exoplayer` + `common`) | 1.5.1 | android |
| OAuth / system (Android) | androidx-browser (Custom Tabs) / security-crypto / activity | 1.8.0 / 1.1.0-alpha06 / 1.10.1 | android |
| Testing | Turbine / kotlinx-coroutines-test / kotlin-test / koin-test / ktor-client-mock / multiplatform-settings-test | 1.2.1 / — | common test |
| | Mockative / MockK (catalog-declared, not yet wired) | 2.2.2 / 1.13.13 | — |
| Lint / format | ktlint (via ktlint-gradle) — **gating** | 1.5.0 (gradle 12.1.2) | build |
| | detekt (+ detekt-formatting) — non-gating | 1.23.7 | build |
| Codegen | KSP (catalog-declared for Room/Mockative; not applied) | 2.3.7 | — |
| Persistence (declared, **not applied**) | Room / SQLite (removed from `:data`) | 2.8.4 / 2.6.2 | — |

## Module dependency graph

The seven modules form a strict layered graph. `:domain` is the dependency-inversion seam: it declares contracts, `:data` implements them, and everything above depends only on the abstractions. `:composeApp` is the single assembly point that wires the whole graph together via Koin.

```mermaid
graph TD
    composeApp[":composeApp<br/>(app / DI assembly)"]
    ui[":ui<br/>(Compose shell + Nav3)"]
    presentation[":presentation<br/>(MVI ViewModels)"]
    data[":data<br/>(repo impls + Ktor)"]
    platform[":platform<br/>(expect/actual bridges)"]
    domain[":domain<br/>(contracts, pure Kotlin)"]
    core[":core<br/>(AppResult, primitives)"]

    composeApp --> ui
    composeApp --> presentation
    composeApp --> data
    composeApp --> platform
    composeApp --> domain
    composeApp --> core

    ui --> presentation
    ui --> platform
    ui --> domain
    ui --> core

    presentation --> domain
    presentation --> core

    data --> domain
    data --> platform
    data --> core

    platform --> core
    domain --> core

    classDef leaf fill:#1f6f43,stroke:#0d3b22,color:#fff;
    classDef contract fill:#2b5a8c,stroke:#16314d,color:#fff;
    classDef app fill:#7a3b8c,stroke:#3d1d47,color:#fff;
    class core leaf;
    class domain contract;
    class composeApp app;
```

Note the two enforced rules visible in the graph: **`:ui` depends on `:presentation` and `:platform` but never on `:data`** (the UI reaches repositories only through `:domain` interfaces resolved by Koin), and **`:composeApp` is the only module that depends on all six others** — it is the sole place where implementations are bound to interfaces.

## Module summary

| Module | Convention plugin | Source sets | Responsibility | Depends on |
|---|---|---|---|---|
| `:core` | `onvo.kmp` | commonMain only | Dependency-light primitives: `AppResult`/`AppError`/`EmptyResult`, `DispatcherProvider`, `AppLogger`, `CrashReporter`/`CrashReporting`, `FeatureFlag`, `UiText`. | — (leaf) |
| `:domain` | `onvo.kmp` | commonMain only | Pure-Kotlin contract surface: domain models, repository interfaces, the 7 auth use cases, `PostInteractionStore`, `SessionScopedCache`. No Ktor/Koin/Compose/`@Serializable`. | `:core` |
| `:platform` | `onvo.kmp.android.library` | common / android / ios / desktop | `expect`/`actual` native bridges — secure storage, media (audio/video), ads, push (FCM/APNs), OAuth, image picker, haptics, clipboard, share, biometrics, deep links. No Compose. | `:core` |
| `:data` | `onvo.kmp.android.library` + `kotlinSerialization` | common / android / ios / desktop | The only module that talks to backends: repository impls, `@Serializable` DTOs + mappers, the shared Ktor `HttpClient` (per-platform engine), `KvStore` (multiplatform-settings), base-URL provider. | `:core`, `:domain`, `:platform` |
| `:presentation` | `onvo.kmp` | commonMain only | One hand-written MVI `ViewModel` per screen (`State` / `Intent` / `Effect`), built on KMP `lifecycle-viewmodel` + `savedstate`. | `:core`, `:domain` |
| `:ui` | `onvo.kmp.compose.android.library` + `kotlinSerialization` | common / android / ios / desktop | Compose app shell: Navigation 3 (`OnvoNavHost`), the `OnvoTheme` design system, feature `*Root` composables, Coil 3 image-loader config. | `:core`, `:domain`, `:presentation`, `:platform` (**not** `:data`) |
| `:composeApp` | `onvo.android.application` + `onvo.detekt` (+ KMP/Compose/Serialization plugins directly) | common / android / ios / desktop | App / assembly root: shared `App()` composable, Koin `appModules()` (the single DI assembly point), generated Compose Resources, icon `CompositionLocal` bindings, and the per-platform entry points. | all six |

## Platform targets & entry points

The `:composeApp` module declares the KMP targets and hosts each platform's entry point. The iOS framework is built **static** (`isStatic = true`, base name `ComposeApp`), exports `:domain` + `:presentation` so their public APIs surface in the generated Obj-C header, and links `AuthenticationServices` for `ASWebAuthenticationSession`. Every entry point routes through the same `appModules()` Koin assembly and the same shared `App()` composable.

| Target | KMP declaration | Entry point | File |
|---|---|---|---|
| Android | `androidTarget` (JVM 17) | `OnvoApplication` (`Application`) → `startKoin { androidContext(...); modules(appModules()) }`, AdMob init; `MainActivity` (`ComponentActivity`) → `enableEdgeToEdge()`, `setContent { App() }`, `onvo://` OAuth redirect handling | `composeApp/src/androidMain/.../OnvoApplication.kt`, `MainActivity.kt` |
| iOS | `iosArm64()` + `iosSimulatorArm64()` (no `iosX64` — dropped due to compose-webview 2.0.3 pinning Compose runtime 1.8.0) | `MainViewController() = ComposeUIViewController { App() }`, plus `initializeKoin()` called from Swift as `MainViewControllerKt.initializeKoin()`; hosted by `iOSApp.swift` via a `UIViewControllerRepresentable` | `composeApp/src/iosMain/.../MainViewController.kt`; `iosApp/iosApp/iOSApp.swift` |
| Desktop (JVM) | `jvm("desktop")` (JVM 17) | `fun main()` → installs an uncaught-exception handler, `startKoin { modules(appModules()) }`, then `application { Window(title = "ONVO") { App() } }`; main class `me.onvo.composeApp.desktop.MainKt` | `composeApp/src/desktopMain/.../desktop/Main.kt` |

On Desktop, Compose Multiplatform's plain `Window` does not install `LocalViewModelStoreOwner` / `LocalSavedStateRegistryOwner` / `LocalLifecycleOwner`, so `App()` hand-wires them through an `AppOwners` instance created synchronously in `remember { ... .also { it.start() } }` (not a `DisposableEffect`) — `performRestore` + `enableSavedStateHandles` must complete before the first `koinViewModel()` composes, or VM creation throws. The iOS framework is compiled by Xcode's "Compile Kotlin Framework" build phase, which runs `./gradlew :composeApp:embedAndSignAppleFrameworkForXcode`.


## Build System & Module Wiring

ONVO (`rootProject.name = "onvo"`) is a Kotlin Multiplatform / Compose Multiplatform build composed of **seven Gradle modules** wired by **five custom convention plugins** that live in a `build-logic` composite build. All dependency versions are centralized in `gradle/libs.versions.toml`; the app version is single-sourced from `gradle.properties`. The toolchain is **Kotlin 2.3.21, AGP 9.1.1, Gradle 9.4.1** (wrapper `gradle-9.4.1-bin.zip`), **JVM target 17 everywhere**, Android `compileSdk`/`targetSdk` 36, `minSdk` 24.

### Composite build & convention plugins

`settings.gradle.kts` calls `includeBuild("build-logic")`, a standalone Gradle build (`rootProject.name = "build-logic"`) whose single `:convention` module applies `kotlin-dsl` and registers five binary convention plugins via `gradlePlugin { plugins { … } }`. The `:convention` module declares the underlying Gradle plugins as `compileOnly` classpath entries only (kotlin, kotlin-serialization, AGP, compose, compose-compiler, ksp, detekt, ktlint) — it never applies them itself; each convention plugin applies what it needs at the consuming module via `pluginManager.apply(...)`. `build-logic/settings.gradle.kts` re-imports `../gradle/libs.versions.toml` so the composite build shares the one version catalog.

The five plugins form an inheritance chain — each layer applies the layer below it:

```mermaid
graph TD
    detekt["onvo.detekt<br/>(detekt + ktlint)"]
    kmp["onvo.kmp<br/>(kotlin-multiplatform base)"]
    androidLib["onvo.kmp.android.library<br/>(+ com.android.library + androidTarget)"]
    composeLib["onvo.kmp.compose.android.library<br/>(+ Compose MP + compiler + stability cfg)"]
    app["onvo.android.application<br/>(com.android.application, reads app version)"]

    kmp -->|applies| detekt
    androidLib -->|applies| kmp
    composeLib -->|applies| androidLib
    app -->|applies| detekt
```

| Plugin id | Implementation class | Applies | Consumed by |
|---|---|---|---|
| `onvo.kmp` | `OnvoKotlinMultiplatformConventionPlugin` | `org.jetbrains.kotlin.multiplatform` + `onvo.detekt` | `:core`, `:domain`, `:presentation` |
| `onvo.kmp.android.library` | `OnvoKmpAndroidLibraryConventionPlugin` | `onvo.kmp` + `com.android.library` + `androidTarget` | `:data`, `:platform` |
| `onvo.kmp.compose.android.library` | `OnvoKmpComposeAndroidLibraryConventionPlugin` | `onvo.kmp.android.library` + `org.jetbrains.compose` + `kotlin.plugin.compose` + stability config | `:ui` |
| `onvo.android.application` | `OnvoAndroidApplicationConventionPlugin` | `com.android.application` + `onvo.detekt` | `:composeApp` |
| `onvo.detekt` | `OnvoDetektConventionPlugin` | `detekt` + `ktlint-gradle` | every module (transitively via the above) |

Plugins are referenced from module build files through `libs.plugins.onvo.*` aliases (catalog-defined), e.g. `alias(libs.plugins.onvo.kmp)`. `:composeApp` does **not** use the compose convention plugin — it applies `kotlinMultiplatform`, `androidApplication`, `composeMultiplatform`, `kotlinComposeCompiler`, and `kotlinSerialization` directly, plus `onvo.detekt` and `onvo.android.application`.

What each plugin configures:

- **`onvo.kmp`** — the base KMP setup. Calls `applyDefaultHierarchyTemplate()`; declares targets `jvm("desktop")`, `iosArm64()`, `iosSimulatorArm64()`; pins the desktop compilation to `JvmTarget.JVM_17`; adds `commonTest` deps (`kotlin-test`, `kotlinx-coroutines-test`, `turbine`); sets `freeCompilerArgs += "-Xexpect-actual-classes"`; sets Java source/target compatibility 17.
- **`onvo.kmp.android.library`** — adds `androidTarget` (Kotlin `jvmTarget = JVM_17`) and a `LibraryExtension` with `namespace = "me.onvo.${project.name.replace("-", ".")}"`, `compileSdk`/`minSdk` read from the catalog, Java 17 compile options. Note the comment in-source: it deliberately uses `com.android.library` rather than the AGP-9 experimental `com.android.kotlin.multiplatform.library`.
- **`onvo.kmp.compose.android.library`** — layers Compose Multiplatform + the compose compiler plugin onto the android library, and feeds `compose_compiler_config.conf` into `ComposeCompilerGradlePluginExtension` (stability config). Applied by `:ui` only.
- **`onvo.android.application`** — reads `onvo.versionName`/`onvo.versionCode` from `gradle.properties` via `java.util.Properties` (defaults `0.0.0`/`1`), sets `namespace`/`applicationId = "me.onvo.onvo"`, `compileSdk`/`minSdk`/`targetSdk` from the catalog, `release` build type `isMinifyEnabled = false` + proguard, and packaging excludes for `META-INF/{AL2.0,LGPL2.1}` and `previous-compilation-data.bin`.
- **`onvo.detekt`** — applies detekt (`buildUponDefaultConfig = true`, `ignoreFailures = true` → non-gating) and ktlint (version `1.5.0`, `android = false`, `ignoreFailures = false` → **gating**, HTML + CHECKSTYLE reporters, excludes `build/` and `generated/`). It references `config/detekt/detekt.yml` + `baseline.xml`, which do **not** currently exist on disk; because detekt builds upon defaults and ignores failures, the build still succeeds.

### KMP target configuration

Targets are uniform across all KMP modules (set by `onvo.kmp`):

| Target | Notes |
|---|---|
| `androidTarget` | Added only by the android-library / application layers (`:data`, `:platform`, `:ui`, `:composeApp`); `jvmTarget = JVM_17`. |
| `jvm("desktop")` | Desktop JVM. **The source set is `desktopMain`/`desktopTest`, not `jvmMain`.** Pinned `JvmTarget.JVM_17`. |
| `iosArm64()` | Physical iOS device. |
| `iosSimulatorArm64()` | Apple-silicon simulator. |

`iosX64` is **deliberately dropped**: `compose-webview-multiplatform 2.0.3` transitively pins compose runtime `1.8.0`, which has no `iosX64` variant. Platform Ktor engines are selected per source set: `androidMain → okhttp`, `iosMain → darwin`, `desktopMain → cio`. In `:composeApp`, the iOS framework is configured `baseName = "ComposeApp"`, `isStatic = true`, **exports `:domain` + `:presentation`** (so their public APIs appear in the generated ObjC header for Swift), and links `-framework AuthenticationServices` (for `ASWebAuthenticationSession`).

### Module dependency rules (strict)

Dependency direction is enforced structurally by which modules each `build.gradle.kts` declares. Modules use type-safe project accessors (`projects.core`, enabled by `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`), never `project(":core")`.

```mermaid
graph TD
    core[":core (leaf)"]
    domain[":domain"]
    platform[":platform"]
    data[":data"]
    presentation[":presentation"]
    ui[":ui"]
    app[":composeApp"]

    domain --> core
    platform --> core
    data --> core
    data --> domain
    data --> platform
    presentation --> core
    presentation --> domain
    ui --> core
    ui --> domain
    ui --> presentation
    ui --> platform
    app --> core
    app --> domain
    app --> data
    app --> platform
    app --> presentation
    app --> ui
```

| Module | Depends on | Plugin |
|---|---|---|
| `:core` | (nothing internal) | `onvo.kmp` |
| `:domain` | `:core` | `onvo.kmp` |
| `:platform` | `:core` | `onvo.kmp.android.library` |
| `:data` | `:core`, `:domain`, `:platform` | `onvo.kmp.android.library` |
| `:presentation` | `:core`, `:domain` | `onvo.kmp` |
| `:ui` | `:core`, `:domain`, `:presentation`, `:platform` — **NOT `:data`** | `onvo.kmp.compose.android.library` |
| `:composeApp` | all six | `onvo.android.application` (+ KMP/Compose plugins) |

**Forbidden — do not violate:**

- **`:ui` must never depend on `:data`.** UI reaches repositories only through `:domain` interfaces resolved via Koin.
- **`:ui` must never import `:composeApp`'s generated `Res`** — that would invert the module graph. Drawables/fonts/logos are threaded into `:ui` via `CompositionLocal`s (or function params) bound at the composition root in `:composeApp`.
- **`:domain` stays pure** — no Ktor, Koin, Compose, `@Serializable`, or HTTP. Contracts only.
- **`:data` is the only module that knows backend URLs or touches raw HTTP/exceptions** — it maps everything to `:domain` models + `AppError` before crossing the boundary.
- **`:presentation` never imports `:data` or `:platform`**, and never references `kotlinx.coroutines.Dispatchers` directly (inject `DispatcherProvider`).
- **`:platform` must not depend on Compose** and must never throw across the bridge.
- **`:composeApp` is the sole DI/assembly point** — the only place impls are bound to interfaces and platform `*Factory().create()` instances are wired.

`FAIL_ON_PROJECT_REPOS` forbids module-level repositories. Repositories in `settings.gradle.kts` are scoped by `includeGroupByRegex` content filters so the JetBrains Compose dev channel (`org.jetbrains.*`) and JogAmp (`org.jogamp.*`, needed for the desktop KCEF WebView) cannot shadow `androidx`/`com.google`/`com.android` groups served by the stable repos.

### Version catalog highlights

`gradle/libs.versions.toml` is the single dependency-version registry (also consumed by the `build-logic` composite build).

| Area | Versions |
|---|---|
| Toolchain | Kotlin 2.3.21, AGP 9.1.1, Gradle 9.4.1, KSP 2.3.7, Java/JVM 17, compileSdk/targetSdk 36, minSdk 24 |
| KMP common | kotlinx-coroutines 1.10.2, serialization-json 1.9.0, collections-immutable 0.5.0-beta01, datetime 0.8.0, kermit 2.0.8, multiplatform-settings 1.3.0 |
| UI | Compose Multiplatform 1.11.0, Navigation3 1.1.1 (`navigation3-ui` JetBrains fork + `navigation3-runtime` Google), lifecycle 2.10.0 (incl. `lifecycle-viewmodel-navigation3`), Coil 3.4.0 (+ `coil-network-ktor3`), qrose 1.0.1, compose-webview-multiplatform 2.0.3 |
| Networking / DI | Ktor 3.5.0 (core/content-negotiation/logging/auth/serialization-json + engines okhttp/darwin/cio + mock), Koin 4.1.1 (via koin-bom) |
| Android-only | firebase-bom 33.7.0 (messaging/crashlytics), play-services-ads 23.6.0, media3 1.5.1, androidx-browser 1.8.0, androidx-security-crypto 1.1.0-alpha06, androidx-activity 1.10.1 |
| Lint / test | detekt 1.23.7, ktlint 1.5.0 (via ktlint-gradle 12.1.2), turbine 1.2.1, koin-test, ktor-client-mock, multiplatform-settings-test |
| Declared but NOT applied | Room 2.8.4 + sqlite 2.6.2 + KSP (Room removed from `:data` — no `@Entity`/`@Dao`/`@Database`); mockative 2.2.2, mockk 1.13.13 (latent test deps) |

**Compose stability** (`compose_compiler_config.conf`, `//` comments) marks `me.onvo.domain.**`, `me.onvo.presentation.**`, `me.onvo.core.ui.**`, `kotlinx.collections.immutable.*`, `kotlin.time.Instant`, and `kotlinx.datetime` types as stable. It is wired two ways: automatically for `:ui` via the compose convention plugin, and manually for `:composeApp` via a `composeCompiler { }` block (since `:composeApp` applies the compose compiler plugin directly). The app version is single-sourced in `gradle.properties` (`onvo.versionName = 0.1.0`, `onvo.versionCode = 1`) → Android (convention plugin) + Desktop (`packageVersion`); iOS is mirrored **manually** in `iosApp/iosApp/Info.plist` (`CFBundleShortVersionString`/`CFBundleVersion`) and `project.pbxproj` (`MARKETING_VERSION`/`CURRENT_PROJECT_VERSION`).

### Command reference

```bash
# ── Build / assemble / run ──────────────────────────────────────────────
./gradlew :composeApp:assembleDebug              # Android debug APK
./gradlew :composeApp:assembleRelease            # Android release APK (minify OFF)
./gradlew :composeApp:bundleRelease              # Android AAB
./gradlew :composeApp:installDebug               # install debug build on device/emulator
./gradlew :composeApp:run                        # run Desktop app (mainClass me.onvo.composeApp.desktop.MainKt)
./gradlew clean                                  # delete build dir (root task)

# Backend URL / secret overrides (build/run time)
./gradlew :composeApp:installDebug -Ponvo.apiBaseUrl=http://10.0.2.2:1010/
#   also: -Ponvo.uploadBaseUrl=... -Ponvo.cdnBaseUrl=...   (flow into :data BuildConfig)
#   secrets: -PADMOB_APP_ID=...

# ── Desktop packaging (needs a JDK 21 with jpackage — NOT Android Studio's JBR) ──
./gradlew :composeApp:packageDistributionForCurrentOS
./gradlew :composeApp:packageDmg                 # macOS  (packageName "ONVO")
./gradlew :composeApp:packageMsi                 # Windows
./gradlew :composeApp:packageDeb                 # Linux
#   javaHome resolves: org.gradle.java.home prop → JAVA_HOME env → C:\Program Files\Java\jdk-21

# ── iOS framework (built from Xcode; the shell phase calls embedAndSign for you) ──
./gradlew :composeApp:embedAndSignAppleFrameworkForXcode      # Xcode "Compile Kotlin Framework" phase
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64     # raw framework, simulator
./gradlew :composeApp:linkReleaseFrameworkIosArm64            # raw framework, device

# ── Test ────────────────────────────────────────────────────────────────
./gradlew allTests                               # KMP aggregate test task (preferred)
./gradlew test                                   # all
./gradlew :presentation:desktopTest              # JVM unit tests for a module (also :ui :data :core)
./gradlew :composeApp:desktopTest                # Compose UI / DI-graph tests (compose.desktop.uiTestJUnit4)
./gradlew :core:testDebugUnitTest                # Android-variant unit tests
./gradlew :composeApp:iosSimulatorArm64Test      # iOS tests
#   :data has live contract tests gated by -Ponvo.liveTests / ONVO_LIVE_TESTS (hit localhost:1010; off by default)

# ── Lint / format ────────────────────────────────────────────────────────
./gradlew ktlintCheck                            # GATING (ignoreFailures=false); HTML + CHECKSTYLE
./gradlew ktlintFormat                           # auto-fix
./gradlew detekt                                 # NON-gating (ignoreFailures=true)
./gradlew check                                  # verification incl. ktlint
```

The shell here is PowerShell — use `./gradlew` from Git Bash or `.\gradlew` from PowerShell. Build performance flags in `gradle.properties`: `org.gradle.parallel`, build caching, and the configuration cache are all enabled; JVM heap 4 GB / metaspace 1 GB; Kotlin daemon 2 GB. AGP-9 escape hatches `android.builtInKotlin=false` and `android.newDsl=false` keep `com.android.library` + KMP working (documented TODO to migrate to `com.android.kotlin.multiplatform.library`).

### Koin DI startup & module aggregation

DI is assembled in exactly one place: `composeApp/src/commonMain/.../di/AppModules.kt`. `appModules()` returns the ordered list of all five Koin modules, and **every platform's entry point calls `startKoin` with that same list** — the single DI bootstrap contract.

```kotlin
fun appModules() = listOf(coreModule, platformModule, dataModule, domainModule, presentationModule)
```

| Platform | Entry point | Koin startup |
|---|---|---|
| Android | `OnvoApplication.onCreate()` | `startKoin { androidContext(this); modules(appModules()) }` — then `initializeAdMob()` |
| iOS | `MainViewController.kt → initializeKoin()` (called from Swift as `MainViewControllerKt.initializeKoin()`) | `startKoin { modules(appModules()) }` |
| Desktop | `desktop/Main.kt → main()` | `startKoin { modules(appModules()) }`, then `application { Window { App() } }` |

The five aggregated modules:

| Module | Scope | Contents |
|---|---|---|
| `coreModule` | core primitives | `AppLogger` = `KermitAppLogger`; `DispatcherProvider` = `DefaultDispatcherProvider`; `AppCoroutineScope` (`SupervisorJob` + default dispatcher); `CrashReporter` = `NoOpCrashReporter` (`createdAtStart`, installs into `CrashReporting`); `FeatureFlagProvider` = `StaticFeatureFlagProvider`. |
| `platformModule` | native bridges via `*Factory().create()` | `SecureStorage`, `LocalFileReader`, `DeviceFingerprintProvider`, `DatabaseFilePathProvider`, `WebOAuthLauncher`, `AppleSignInLauncher`, `AdProvider`, `PushTokenProvider`, `PushHandler`, `AudioPlayer`, `VideoPlayer`, `ActivityProvider`, `Haptics`, `Clipboard`, `ShareSheet`, `ImagePicker`, `BiometricAuth`, `DeepLinkHandler`, `GallerySaver`. |
| `dataModule` | config, HTTP, repos | `BaseUrlProvider` = `platformBaseUrlProvider()`; `KvStore(Settings())`; `DeviceFingerprintGenerator`; `ApiClientFactory` + `HttpClient` (engine via `providePlatformHttpEngineFactory()`, `isDebug` from `providePlatformInfo()`); `PasswordHasher` = `Md5PasswordHasher`; repositories: `AuthRepositoryImpl` (`onClose { shutdown() }`, `sessionCaches = [PostInteractionStore, UserRepository as SessionScopedCache]`), `UserRepositoryImpl`, `FeedRepositoryImpl`, `PostInteractionStore`, `StoriesRepositoryImpl`, `MessagingRepositoryImpl`, `MediaRepositoryImpl`, `NotificationsRepositoryImpl`, `DeviceTokenRepositoryImpl`, `SearchRepositoryImpl`, `YouTubeMusicMetadataProvider`, `LocalAudioMusicRepository` (`onClose { shutdown() }`), `SettingsRepositoryImpl`, `BlockingRepositoryImpl`, `ReportingRepositoryImpl`, `StubAdsRepository`, `DrawingRepositoryImpl`, `LanguageRepositoryImpl`, `ThemeRepositoryImpl`. |
| `domainModule` | auth use-case factories | `factory { … }` for `LoginUseCase`, `SignupUseCase`, `LogoutUseCase`, `IsUserRegisteredUseCase`, `RequestPasswordResetUseCase`, `SubmitResetCodeUseCase`, `ChangePasswordUseCase`. |
| `presentationModule` | MVI ViewModels | `viewModel { … }` for `LoginViewModel`, `SignupViewModel`, `ResetPasswordViewModel`, `HomeViewModel`, `SearchViewModel`, `NotificationsViewModel`, `ProfileViewModel`, `DiscoveryViewModel`, `MessagesViewModel`, `StoriesViewModel`, `PremiumViewModel`, `ReportViewModel`, `PostDetailsViewModel`, `BookmarksViewModel`, `FollowersViewModel`, `QrIdentityViewModel`, `MusicPlayerViewModel`, `SendBoxViewModel`, `SettingsViewModel`. |

Repositories that own app-lifetime coroutine scopes register a Koin `onClose { (it as? Impl)?.shutdown() }` teardown hook (`AuthRepositoryImpl`, `LocalAudioMusicRepository`). The whole graph is verified by `DiGraphTest` (`composeApp/src/commonTest`, executed by `:composeApp:desktopTest`): it runs `checkModules()` over `appModules()` + `SavedStateHandle`, and additionally resolves the platform-service **interfaces** that composables `koinInject` (e.g. `ImagePicker`, not `ImagePickerFactory`) — pinning the "inject the instance, not the factory" contract that `checkModules` alone cannot see inside `@Composable` bodies.


## Core & Domain Layers

`:core` and `:domain` are the two leaf-ward modules of the dependency graph. Both are **`commonMain`-only** Kotlin Multiplatform modules — no `androidMain`/`iosMain`/`jvmMain` source sets, no `expect`/`actual` — and both are built by the `onvo.kmp` convention plugin. `:core` depends on nothing internal; `:domain` depends only on `:core`. Together they form the dependency-inversion seam: `:domain` *declares* the contracts (repository interfaces, models, use cases) that `:data` implements and `:presentation`/`:ui` consume, while `:core` supplies the cross-cutting primitives (typed results, error vocabulary, dispatchers, logging) that every module speaks.

```mermaid
flowchart TD
    core[":core<br/>AppResult · AppError · DispatcherProvider<br/>AppLogger · CrashReporting · FeatureFlag · UiText"]
    domain[":domain<br/>models · repository interfaces · auth use cases<br/>PostInteractionStore · SessionScopedCache"]
    data[":data (impls)"]
    presentation[":presentation (MVI)"]
    ui[":ui (Compose)"]

    domain --> core
    data --> domain
    data --> core
    presentation --> domain
    presentation --> core
    ui --> domain
    ui --> presentation
    ui --> core

    classDef pure fill:#1f2933,stroke:#5fb3b3,color:#e6f1f1;
    class core,domain pure;
```

Both modules are pure platform-agnostic Kotlin: `:domain` carries **no Ktor, Room, Koin, `@Serializable`, or Compose dependency**, and `:core` carries no Compose Resources or platform SDK types. This is enforced by their declared Gradle dependencies and is a hard architectural rule — keep these two modules clean when extending them.

---

### `:core` — `me.onvo.core`

The dependency-light foundation library. Its `commonMain` dependencies are `kotlinx-coroutines-core`, `kotlinx-collections-immutable`, `kotlinx-datetime`, and `co.touchlab:kermit`. (The latter two collections/datetime artifacts are declared but not yet referenced by any `:core` source — reserved for downstream use.) The package is organized one sub-package per concern: `result`, `error`, `dispatcher`, `log`, `flag`, `crash`, `ui`.

A unifying design idiom runs through `:core`: **interface + default-impl plug points**, so production SDKs and test fakes swap via DI without touching call sites.

| Plug-point interface | Production / default impl | Test or fallback impl |
|---|---|---|
| `DispatcherProvider` | `DefaultDispatcherProvider` | `TestDispatcherProvider` (`commonTest`) |
| `AppLogger` | `KermitAppLogger` | — |
| `FeatureFlagProvider` | `StaticFeatureFlagProvider` | — |
| `CrashReporter` | platform impl in `composeApp` | `NoOpCrashReporter` |

#### `AppResult<T, E>` — the typed result wrapper

`AppResult<out T, out E : AppError>` (in `result/AppResult.kt`) is a sealed interface that **replaces `kotlin.Result` across module boundaries** (SPEC §10/§19). It has exactly two variants, declared with deliberate variance so that a failure flows through transformations without re-allocation:

- `Success<out T>(val value: T)` is typed `AppResult<T, Nothing>`
- `Failure<out E : AppError>(val error: E)` is typed `AppResult<Nothing, E>`

Companion factories `success(value)` and `failure(error)` build the variants. The alias `typealias EmptyResult<E> = AppResult<Unit, E>` is used when success carries no payload (logout, mark-as-read, toggle operations).

All behavior is provided as **inline extension functions** (add new behavior the same way, not as members), enabling fluent `map`/`fold`/`onSuccess` chains with no allocation overhead:

| Operator | Signature (abridged) | Behavior |
|---|---|---|
| `map` | `(T) -> R` → `AppResult<R, E>` | Transforms `Success.value`; passes `Failure` through unchanged (preserves precise `E`). |
| `mapError` | `(E) -> E2` → `AppResult<T, E2>` | Transforms `Failure.error` (`E2 : AppError`); passes `Success` through. |
| `onSuccess` | `(T) -> Unit` → receiver | Side-effects on `Success` only; returns the receiver for chaining. |
| `onFailure` | `(E) -> Unit` → receiver | Side-effects on `Failure` only; returns the receiver. |
| `fold` | `onSuccess: (T)->R, onFailure: (E)->R` → `R` | Collapses both branches to a single `R`. |
| `flatMap` | `(T) -> AppResult<R, E2>` → `AppResult<R, AppError>` | Monadic bind; on `Success` runs `transform`, on `Failure` re-wraps the error. **Widens the error type to `AppError`** (the consequence of combining two possibly-different error types `E` and `E2`). |
| `getOrNull` | → `T?` | `value` on `Success`, `null` on `Failure`. |
| `getOrElse` | `(E) -> T` → `T` | `value` on `Success`, else `default(error)`. |
| `isSuccess` / `isFailure` | → `Boolean` | Reports which variant the receiver is. |

> Note: `flatMap` intentionally widens its error to `AppError`, unlike `map`/`mapError` which preserve the exact `E`. The `AppResultTest` suite (`commonTest`) covers `map`, `mapError`, `onSuccess`, `onFailure`, `fold`, `getOrNull`, and `getOrElse`, but not `flatMap`, `isSuccess`, or `isFailure`.

#### `AppError` — the cross-module error hierarchy

`AppError` (in `error/AppError.kt`) is the root sealed interface for every error that crosses a module boundary. It declares a single member, `val cause: Throwable?`, and **the `:data` layer maps every raw `Throwable` to an `AppError` at its outer boundary** so that `:domain`/`:presentation`/`:ui` never see an unmapped exception (SPEC §10/§19). Every leaf is a `data class` carrying `override val cause: Throwable? = null` — preserve this convention when adding variants.

```mermaid
classDiagram
    class AppError {
        <<sealed interface>>
        +Throwable? cause
    }
    class Network {
        <<sealed>>
        NoConnection · Timeout
        ServerError(statusCode)
        ClientError(statusCode, body?)
        Serialization · Unknown
    }
    class Local {
        <<sealed>>
        DiskFull · NotFound(key?)
        CorruptedData · Unknown
    }
    class Auth {
        <<sealed>>
        InvalidCredentials · SessionExpired
        AccountLocked · EmailAlreadyTaken
        UsernameAlreadyTaken · WeakPassword
        OAuthCancelled · OAuthFailed(provider)
        NotSupportedOnPlatform(provider)
    }
    class Validation {
        <<sealed>>
        Required(field) · Format(field, pattern)
        TooShort(field, min) · TooLong(field, max)
    }
    AppError <|-- Network
    AppError <|-- Local
    AppError <|-- Auth
    AppError <|-- Validation
    AppError <|-- NotAvailableOnPlatform
    AppError <|-- Unknown
```

| Sub-hierarchy | Purpose | Leaves (notable payload) |
|---|---|---|
| `AppError.Network` | I/O, transport, remote-side | `NoConnection`, `Timeout`, `ServerError(statusCode: Int)`, `ClientError(statusCode: Int, body: String?)`, `Serialization`, `Unknown` |
| `AppError.Local` | DB / filesystem / settings | `DiskFull`, `NotFound(key: String?)`, `CorruptedData`, `Unknown` |
| `AppError.Auth` | authn / authz | `InvalidCredentials`, `SessionExpired`, `AccountLocked`, `EmailAlreadyTaken`, `UsernameAlreadyTaken`, `WeakPassword`, `OAuthCancelled`, `OAuthFailed(provider: String)`, `NotSupportedOnPlatform(provider: String)` |
| `AppError.Validation` | use-case / domain validation | `Required(field)`, `Format(field, pattern)`, `TooShort(field, min: Int)`, `TooLong(field, max: Int)` |
| `AppError.NotAvailableOnPlatform` | capability missing on a target (e.g. Desktop) | `(capability: String, platform: String)` |
| `AppError.Unknown` | catch-all | `(cause)` |

#### Dispatchers, scope, logging

| Type | File | Role |
|---|---|---|
| `DispatcherProvider` | `dispatcher/DispatcherProvider.kt` | Injectable provider of four `CoroutineDispatcher`s: `main`, `io`, `default`, `unconfined`. **No production code outside `DefaultDispatcherProvider` may touch `Dispatchers` directly** (SPEC §4/§19). |
| `DefaultDispatcherProvider` | `dispatcher/DispatcherProvider.kt` | Production impl. `main = Dispatchers.Main`, `default = Dispatchers.Default`, `unconfined = Dispatchers.Unconfined`, and `io = Dispatchers.Default.limitedParallelism(64)` (`IO_PARALLELISM`) — because `Dispatchers.IO` is unavailable in common code on Kotlin/Native. |
| `TestDispatcherProvider` | `commonTest` | All four axes backed by `UnconfinedTestDispatcher()` for deterministic flow timing (SPEC §13); injected into ViewModel/UseCase/Repository tests. |
| `AppCoroutineScope` | `dispatcher/AppCoroutineScope.kt` | Value-holder wrapping a `CoroutineScope` for **app-lifetime work that must survive UI navigation** — account mutations (delete account, change password), media/story/drawing uploads. Not tied to a composition or ViewModel. Documented as a transitional fix pending an MVI lift. |
| `AppLogger` | `log/Logger.kt` | Logging abstraction: `verbose`/`debug`/`info`/`warn`/`error`, each taking `message: String`, `throwable: Throwable? = null`, `tag: String? = null`. |
| `KermitAppLogger` | `log/Logger.kt` | The **sole importer of Kermit**. Ctor defaults: `defaultTag = "ONVO"`, `minSeverity = Severity.Verbose`. `init` calls `Logger.setMinSeverity(minSeverity)` as a side effect — constructing two instances with different severities mutates global Kermit state. Swapping logging backends is a one-file change. |

#### Feature flags, crash reporting, UiText

**Feature flags** (`flag/FeatureFlagProvider.kt`): the `FeatureFlagProvider` interface exposes the single method `isEnabled(flag: FeatureFlag): Boolean`. `FeatureFlag` is an enum of 7 flags — `DEEP_LINKING_ENABLED`, `BACKGROUND_AUDIO`, `STORIES_CREATION`, `DRAWING_BOARD`, `MUSIC_PLAYER`, `ADS`, `CRASH_REPORTING`. `StaticFeatureFlagProvider(overrides: Map<FeatureFlag, Boolean> = emptyMap())` defaults every flag to enabled **except `DEEP_LINKING_ENABLED` (false, disabled in Phase 1 per DECISIONS.md B.3)**; the `overrides` map wins where present. The `CRASH_REPORTING` flag lives here, but the reporter wiring lives in `composeApp`.

**Crash reporting** (`crash/`): `CrashReporter` is a plug point with `recordException(throwable, metadata: Map<String,String> = emptyMap())`, `log(message)`, `setUserId(userId: String?)`, and `setCustomKey(key, value)`. `NoOpCrashReporter` is the default (tests, Desktop). Real Crashlytics/Sentry impls live in `composeApp` per platform (SPEC §4).

`CrashReporting` is a process-wide `object` holding a `@Volatile` reference to the active `CrashReporter` (default `NoOpCrashReporter`). DI calls `install(reporter)` once at app start (documented idempotent); `recordException(throwable, metadata)` delegates to it. This is a deliberate escape hatch: it lets **dependency-free code report non-fatals without DI injection** — the motivating caller is `Throwable.toAppError()` in `:data`, invoked from ~57 repository catch blocks. Like `AppCoroutineScope`, it is described as transitional.

**`UiText`** (`ui/UiText.kt`): a sealed, localization-ready string descriptor that flows from `:presentation`/`:domain` toward `:ui` without dragging Compose Resources into `:core`:

- `UiText.Resource(resourceKey: String, args: List<Any> = emptyList())` — references a Compose Resources string by its generated key. The key is a plain `String` precisely so that `:core` stays free of Compose Resources types.
- `UiText.DynamicString(value: String)` — raw runtime/server-supplied content.

`UiText` is resolved to an actual `String` only in `:ui` at render time (SPEC §11/§19).

---

### `:domain` — `me.onvo.domain`

The dependency-inversion core. Its `commonMain` dependencies are `projects.core`, `kotlinx-coroutines-core`, `kotlinx-collections-immutable`, and `kotlinx-datetime` — nothing else. The package root is `me.onvo.domain` with sub-packages `common`, `auth`, `session`, `settings`, `usecase.auth`, `repository`, and `feature.<name>`. Pervasive conventions:

- **Result-typed contracts** — every fallible `suspend` method returns `AppResult<T, AppError>` (value) or `EmptyResult<AppError>` (no payload). No exceptions cross the boundary.
- **Reactive observable state** — live state (`authState`, `currentUser`, music playback, theme/language, premium) is exposed as a `Flow` property on the repository, never a suspend getter.
- **Immutable collections** — every list field is `ImmutableList<T>` (`persistentListOf()`), for Compose stability downstream.
- **Sealed interfaces model discriminated unions** — `AuthState`, `AuthStrategy`, `ResetFlowStep`, `PageCursor`, `PostContent`.
- **Timestamps** use `kotlin.time.Instant` (via kotlinx-datetime), never platform `Date`/epoch `Long` — except where the backend ships an opaque `relativeTime`/`timeAgo` string, which is kept verbatim.
- **RN parity is a first-class constraint** — models carry KDoc citing the exact legacy `onvo.me`/`onvo-api` wire shape (e.g. the `fs`/`ls` keyset cursors, the backend's misspelled `qoute` key, `user.cnt` display strings) so the KMP rewrite matches byte-for-byte. There are **no HTTP endpoints here** — `:domain` only declares the suspend-function contracts; the implementations live in `:data`.

#### Domain models by feature

Models are `data class` / sealed interface / enum only, with no behavior beyond computed properties and `EMPTY` companions.

**`common/`** — generic pagination shared by every paginated read:

| Type | Fields | Notes |
|---|---|---|
| `PageCursor` (sealed) | `IdRange(firstId, lastId, firstTimestamp, lastTimestamp)` · `Offset(offset = 0, limit = 20)` · `FirstPage` (object) | `IdRange` is the RN `fs`/`ls` keyset for posts/timeline/DMs (**must send both id AND timestamp** or load-more stalls); `Offset` for followers/stories/notifications. |
| `PagedResult<T>` | `items: ImmutableList<T>`, `nextCursor: PageCursor?`, `hasMore: Boolean` | Companion `empty()`. |

**`feature/feed/`** — `Post.kt` plus the `PostContent` hierarchy:

| Type | Key fields |
|---|---|
| `Post` | `id`, `authorId`, `authorUsername`, `authorFullname?`, `authorAvatarUrl?`, `authorIsVerified`, `createdAt: Instant`, `content: PostContent`, `replyToId?`, `originalPostId?`, `engagement`, `viewerActions`, `threadId? = null`, `isAnonymous = false`, `repostContext? = null`, `replies: ImmutableList<Post> = []` |
| `PostContent` (sealed) | `Text(text)` · `Media(text?, media)` · `Music(text?, track)` · `Drawing(text?, imageUrl)` · `Code(text?, language, code)` · `Repost(text?, originalPost)` · `Movie(text?, movie)` — reused by messaging |
| `RepostContext` | `totalReposts`, `isReposted`, `reposters: ImmutableList<Reposter>` (thread-level repost aggregate; RN `thread.reposts`) |
| `Reposter` | `id`, `username`, `avatarUrl?`, `isVerified` |
| `PostMedia` / `MediaKind` | `url`, `kind`, `width?`, `height?` / enum `Image, Video, Gif` |
| `TrackPreview` | `trackId`, `title`, `artist`, `artworkUrl?`, `durationMs: Long` |
| `PostPreview` | `id`, `authorUsername`, `excerpt` (embedded original of a repost) |
| `MoviePreview` | `id`, `type` (`movie`/`series`), `title`, `posterUrl?`, `backdropUrl?`, `logoUrl?`, `logoWidth?`, `logoHeight?`, `rate: Double`, `raters: Int`, `runtimeMinutes?`, `episodesCount?`, `overview` (TMDB-resolved) |
| `PostEngagement` | `likeCount`, `replyCount`, `repostCount`, `bookmarkCount`, `viewCount` (all `Int`) |
| `ViewerActions` | `liked`, `bookmarked`, `reposted`, `muted` (all `Boolean`) |
| `PostCategory` | enum `Movies, Drawing, Music` (discovery tabs) |
| `PostThread` | `root: Post`, `replies`, `hasMoreReplies`, `previous: ImmutableList<Post>` (parent-context chain above a focused post) |

**`feature/auth/`** (`AuthEntities.kt`): `AuthState` (sealed: `Anonymous` · `Authenticated(userId, username)` · `Refreshing`, observed by the nav layer), `AuthStrategy` (sealed: `EmailPassword(identifier, password)` · `Apple(identityToken, email?, fullName?)` · `Google` · `Twitter`), `SignupPayload(email, name, password)`, `ResetFlowStep` (sealed 3-step: `RequestReset(identifier)` · `SubmitCode(code)` · `ChangePassword(password)`), `SupportedAuthProviders` (`email`/`apple`/`google`/`twitter` Booleans + computed `enabled: ImmutableList<AuthProviderKind>`; companions `ALL`, `DESKTOP_FALLBACK` with no Apple), `AuthProviderKind` enum, and `LoginCandidate(id, username?, fullname?, avatarUrl?, email?, phone?)` returned by step 1 of the two-step login.

**`feature/messaging/`** (`Message.kt`): `Conversation`, `MessageSnippet`, `QuotedMessage` (RN backend key misspelled `qoute`), `Message`, `InboxRules(onlyRegistered, onlyVerified, filterProfanity, countryFilter?)`, `InboxTab` enum (`Inbox, Archive, Sent`), `InboxBucket(tab, conversations, hasMore, nextCursor?)`. Rich message bodies reuse `feed.PostContent`.

**`feature/music/`** (`MediaTrack.kt`): `MediaTrack(id, title, artist, artworkUrl?, streamUrl, durationMs, source)`, `TrackSource` enum (`YouTube, OnvoCdn, Other`), `Lyrics(trackId, lines, isSynced)` / `LyricsLine(timeMs, text)`, `MusicQueue(items, currentIndex)`, `RelatedAndLyrics(related, lyrics?)`, and the `MusicMetadataProvider` strategy interface (`getTrack` / `getRelatedAndLyrics` / `search`, re-implementing `@hydralerne/youtube-api` in Ktor).

**`feature/profile/`** (`User.kt`): `User` (with `EMPTY` companion; note `followersCount`/`followingCount` are **`String`** to preserve server abbreviations like `1.2K`), `SocialLink(kind, handle)`, `SocialLinkKind` enum (18 providers, unknown → `Website`), `CurrentUser` (signed-in superset: `user`, `email`, `phone?`, `permissions`, `settings`, `counts`), `UserCounts(messages, archives, sent, notifications)`, `UserPermissions`, `UserSettings`.

**`feature/stories/`** (`Story.kt`): `Story`, `StoryGroup` (per-author carousel), `StoryFeed(ownStories, followedStories, hasMore)`, `StoryViewer`, `StoryViewersPage(viewers, totalCount, nextCursor?, hasMore)` — `totalCount` includes anonymous viewers not present in `viewers`.

**`feature/drawing/`** (`Drawing.kt`): `Drawing(strokes, canvasWidth, canvasHeight, backgroundHex)`, `DrawingStroke(colorHex, strokeWidth, points)`, `DrawingPoint(x, y, pressure = 1f)` — canvas vector data uploaded as a rendered image.

**`feature/notifications/`** (`Notification.kt`): `AppNotification` and `NotificationKind` (11 values: `NewFollower, PostLike, PostReply, Repost, StoryLike, StoryView, MessageReceived, MentionInPost, MentionInStory, Recommendation, System`).

**Plus** uses `CurrentUser.permissions.isPlusSubscriber`, mapped from the server’s `plus_active` field.

**`settings/`** (`AppPreferences.kt`): `ThemePreference` enum (`System, Light, Dark`) and `LanguagePreference` enum (`System("")`, `English("en")`, `Arabic("ar")`, each carrying a wire `code`).

#### Repository interfaces

`:domain` declares the abstractions; `:data` implements them. The KDoc on each method encodes the exact legacy wire contract (paths, body keys, even backend misspellings), but `endpoints` is empty for this module by design — the HTTP lives in `:data`.

| Interface | File | Responsibility (selected members) |
|---|---|---|
| `AuthRepository` | `repository/AuthRepository.kt` | `authState: Flow<AuthState>`; `isUserRegistered`, `lookupIdentifier` (two-step login, `POST /v2/auth/check`), `login(strategy)`, `loginWithApple` (delegates to a platform Apple picker), `signup`, `logout` (fans out `SessionScopedCache.clearSession()`), `requestPasswordReset` / `submitResetCode` / `changePassword` |
| `FeedRepository` | `repository/FeedRepository.kt` | 22 methods: timeline / category / user-posts / reposts / likes / bookmarks feeds, `fetchPost` / `fetchThread`, `createPost`, `deletePost` / `undoDelete`, `like`/`unlike`/`repost`/`unrepost`/`bookmark`/`unbookmark`, `fetchPostLikers` / `fetchReposters` (→ `PagedResult<User>`) |
| `UserRepository` | `repository/UserRepository.kt` | `currentUser: Flow<CurrentUser?>`; `fetchCurrentUser`, `fetchUser`, `follow`/`unfollow`, `fetchFollowers`/`fetchFollowing`, `updateProfile` (`POST /v2/settings/update_info`), `checkUsernameAvailable`, `updateUsername`/`updateEmail`/`updatePhone`, `uploadProfilePhoto`, `requestAccountControlNotify`. Co-located `SocialLinkInput(type, url)`. |
| `MessagingRepository` | `repository/MessagingRepository.kt` | `fetchInbox(tab, cursor)` → `InboxBucket`, `fetchConversation` → `PagedResult<Message>`, `sendDirectMessage`, `replyToPost` (`POST /v2/message/post`), `archive`/`unarchive`/`mute`/`unmute`/`deleteConversation`, `fetchInboxRules` / `updateInboxRules` |
| `StoriesRepository` | `repository/StoriesRepository.kt` | `fetchStoriesFeed` → `StoryFeed`, `fetchStoryViews` → `StoryViewersPage`, `markViewed`, `like`/`unlike`, `delete`, `createStory` |
| `MusicRepository` | `repository/MusicRepository.kt` | Playback Flows (`nowPlaying`, `queue`, `isPlaying`, `positionMs`, `lyrics`, `related`) + transport (`play`/`pause`/`resume`/`stop`/`seekTo`/`next`/`previous`/`toggleSaved`) + `search` / `recentlyPlayed` / `logPlay` |
| `NotificationsRepository` | `repository/NotificationsRepository.kt` | `fetch` → `PagedResult<AppNotification>`, `markRead`, `markAllRead` |
| `DeviceTokenRepository` | `repository/NotificationsRepository.kt` | `registerPushToken(token?, platform)` (persists FCM/APNs token) |
| `SettingsRepository` | `repository/SettingsRepository.kt` | `fetch` → `UserSettings`, `update(section, key, value: Boolean)` (`POST /v2/settings/update` — value MUST be a real Boolean), `changePassword`, `deleteAccount(type)` (`POST /v2/settings/delete`), `fetchSafety`/`fetchInboxPrefs`/`fetchNotificationPrefs` |
| `BlockingRepository` | `repository/SettingsRepository.kt` | `fetchBlocked`, `block` (`POST /v2/mute {dir:'user', action:'mute'}`), `unblock` |
| `ReportingRepository` | `repository/SettingsRepository.kt` | `report(targetId, reason)` |
| `LanguageRepository` | `repository/SettingsRepository.kt` | `current: Flow<LanguagePreference>`; `set(language)` |
| `ThemeRepository` | `repository/SettingsRepository.kt` | `current: Flow<ThemePreference>`; `set(theme)` |
| `AdsRepository` | `repository/SettingsRepository.kt` | `showInterstitial`, `showAfterReply` |
| `SearchRepository` | `repository/SearchRepository.kt` | `searchUsers(query)` → `ImmutableList<User>` (single method) |
| `MediaRepository` | `repository/MediaRepository.kt` | `uploadImage(localPath)` → URL `String` (backed by onvo-api `/upload`) |
| `DrawingRepository` | `repository/DrawingRepository.kt` | `upload(drawing)` → URL `String` (renders drawing to CDN) |

> `SettingsRepository.kt` is a grab-bag file: it houses **6 interfaces** (`SettingsRepository`, `BlockingRepository`, `ReportingRepository`, `LanguageRepository`, `ThemeRepository`, `AdsRepository`) plus the small types `SafetySettings`, `InboxPrefs`, `NotificationPrefs`, and the `AccountDeletionType` enum (`Deactivate(wire="deactive")`, `Delete(wire="delete")` — the wire string is the exact `/v2/settings/delete` body value). `NotificationsRepository.kt` similarly holds both `NotificationsRepository` and `DeviceTokenRepository`.

#### Use cases — `usecase/auth/`

Use cases exist **only for the auth feature** (`AuthUseCases.kt`). This is a deliberate decision (SPEC §6.S): every other feature has the presentation layer call its repository interface directly, with no per-call use-case wrapper. Each auth use case is a single-method class taking the repository in its constructor and exposing a `suspend operator fun invoke(...)`.

| Use case | `invoke` signature | Delegates to |
|---|---|---|
| `LoginUseCase` | `(strategy: AuthStrategy)` → `AppResult<CurrentUser, AppError>` | `AuthRepository.login` |
| `SignupUseCase` | `(payload: SignupPayload)` → `AppResult<CurrentUser, AppError>` | `AuthRepository.signup` |
| `LogoutUseCase` | `()` → `EmptyResult<AppError>` | `AuthRepository.logout` |
| `IsUserRegisteredUseCase` | `(identifier: String)` → `AppResult<Boolean, AppError>` | `AuthRepository.isUserRegistered` |
| `RequestPasswordResetUseCase` | `(identifier: String)` → `EmptyResult<AppError>` | reset step 1 |
| `SubmitResetCodeUseCase` | `(code: String)` → `EmptyResult<AppError>` | reset step 2 |
| `ChangePasswordUseCase` | `(newPassword: String)` → `EmptyResult<AppError>` | reset step 3 |

#### Session, caches, and strategy interfaces

- **`SessionScopedCache`** (`session/SessionScopedCache.kt`) — interface with a single `clearSession()`. It marks app-singletons that hold per-user in-memory state which must be dropped on logout / account switch. `AuthRepository.logout()` fans out to every implementer to prevent cross-account leakage.

- **`PostInteractionStore`** (`feature/feed/PostInteractionStore.kt`) — the **only stateful class in `:domain`**. Although it lives under `feature/feed`, it is a DI app-singleton service, not a model. It implements `SessionScopedCache`, takes `(feedRepository: FeedRepository, dispatchers: DispatcherProvider)`, and exposes `posts: StateFlow<Map<String, Post>>`. It is the single source of truth for per-post engagement: `seed(Collection<Post>)`, plus `suspend toggleLike/toggleBookmark/toggleRepost(postId)` returning `EmptyResult<AppError>`. It centralizes optimistic flip + **field-scoped rollback** + a pending-count guard, so concurrent toggles and racing re-fetches don't corrupt each other. `toggleRepost` targets `snapshot.threadId ?: postId` because the backend's `repost()` resolves against the thread id, not the message id (a documented prior bug).

- **`PasswordHasher`** (`auth/PasswordHasher.kt`) — strategy interface `hash(plaintext): String`. MD5 in production for backend compatibility; swappable to `NoOpPasswordHasher`. Implemented in `:data`/`:platform`.

- **`MusicMetadataProvider`** (`feature/music/`) — strategy interface for YouTube/music metadata, re-implementing `@hydralerne/youtube-api` in Ktor (Phase 5).

> Both `PostInteractionStore`/`AppCoroutineScope` and the `CrashReporting` global handle are documented as targeted, transitional accommodations for the current "repository-direct-in-composable" pattern, pending a future MVI lift — treat them as interim, not as patterns to replicate broadly.


## Data Layer

The `:data` module (`me.onvo.data`) is the **only** module that talks to backends. Per the layering rules it depends on `:core`, `:domain`, and `:platform` (never on `:presentation` or `:ui`), and it is the single place that knows backend URLs and ever sees a raw HTTP exception. Every public class here implements a `:domain` repository interface, returns `AppResult<T, AppError>` / `EmptyResult<AppError>`, and maps every wire shape and exception to a domain model or `AppError` before it crosses the boundary — raw `Throwable`s never escape.

There is **no local database**. Room was wired (plugin + KSP + runtime) and then removed because there were zero `@Entity`/`@Dao`/`@Database` and the React-Native source ships no offline cache. There is also no Jetpack DataStore. Persistence is exactly two things: `SecureStorage` (tokens + device fingerprint, supplied by `:platform`) and the non-secure `KvStore` over `multiplatform-settings` (theme/language prefs). All other "state" is in-memory `StateFlow` on app-singleton repositories.

> **One backend, legacy contract.** `:data` targets the legacy `api.onvo.me` v2 REST API — HTTP-200-on-failure with body keys like `isLoged`/`statue`, `session_invalid` refresh envelopes, MD5 password hashing. The sibling `onvo-new-api/` (Hono + TypeScript) is a separate clean-rewrite backend this client does **not** target.

### Package layout

DTOs and mappers live alongside the repository that consumes them; shared user/auth DTOs are centralized in `auth/`.

| Package | Contents |
|---|---|
| `me.onvo.data.http` | `ApiClientFactory`, `TokenBootstrapper`, auth plugin, `StorageKeys`, `HttpErrorMapper` (`toAppError`/`toAppErrorOrNull`), `expect currentEpochMillis()` |
| `me.onvo.data.config` | `BackendConfig`, `BaseUrlProvider`, `ProductionBackend`/`LocalBackend`, `EndpointPaths`, `expect platformBaseUrlProvider()` |
| `me.onvo.data.auth` | `AuthRepositoryImpl`, all auth/user DTOs (`AuthDtos.kt`), `AuthMapper.kt`, `Md5PasswordHasher` |
| `me.onvo.data.repository` | Feed/User/Search/Notifications/Media/Drawing/Music repos + `RealRepositories.kt` (Stories/Messaging/Settings/Reporting/Blocking) + `StubRepositories.kt` |
| `me.onvo.data.music` | `YouTubeMusicMetadataProvider`, `StubMusicMetadataProvider` |
| `me.onvo.data.fingerprint` | `DeviceFingerprintGeneratorImpl` |
| `me.onvo.data.settings` | `KvStore`, `KvKeys` |
| `me.onvo.data.preferences` | `LanguageRepositoryImpl`, `ThemeRepositoryImpl` |

> **No Koin module inside `:data`.** Binding implementations to interfaces, providing the single `HttpClient`, and registering `onClose { it.shutdown() }` for scope-owning repos all happen in `:composeApp`'s `AppModules.kt` (`dataModule`), not here.

### Repository implementations → domain interfaces

| Implementation (`:data`) | Domain interface (`:domain`) | Primary backend routes |
|---|---|---|
| `AuthRepositoryImpl` | `AuthRepository` | `v2/auth/login`, `v2/auth/signup`, `v2/auth/logout`, `v2/auth/check`, `v2/auth/reset/{request,submit,change}`, `v2/auth/apple/sign`, `v2/auth/{google,twitter}/request`, `v2/status` |
| `FeedRepositoryImpl` | `FeedRepository` | `v2/posts/timeline`, `v2/posts/category/{movie\|music\|draw}`, `v2/users/{id}/posts`, `v2/posts/{id}`, `v2/posts/bookmarks`, `v2/posts/{id}/{likes,reposts}`, `v2/message/post`, `v2/like`, `v2/save`, `v2/message`, `v2/posts/{delete,restore}` |
| `UserRepositoryImpl` | `UserRepository`, `SessionScopedCache` | `v2/status`, `v2/users?id=`, `v2/follow`, `v2/follow/{id}/{followers,following}`, `v2/settings/update_info`, CDN multipart photo upload |
| `SearchRepositoryImpl` | `SearchRepository` | `v2/search?q=` |
| `NotificationsRepositoryImpl` | `NotificationsRepository` | `v2/notifications` |
| `DeviceTokenRepositoryImpl` | `DeviceTokenRepository` | `v2/status/update` (push token) |
| `MediaRepositoryImpl` | `MediaRepository` | multipart POST to `uploadBaseUrl` |
| `DrawingRepositoryImpl` | `DrawingRepository` | multipart/JSON POST to `cdnBaseUrl + "ios/"` |
| `StoriesRepositoryImpl` | `StoriesRepository` | `v2/stories`, `v2/stories/{view,like,views,delete}`, multipart to `uploadBaseUrl` |
| `MessagingRepositoryImpl` | `MessagingRepository` | `v2/posts/dm`, `v2/message/send`, `v2/message/post`, `v2/message`, `v2/mute`, `v2/settings/rules` |
| `SettingsRepositoryImpl` | `SettingsRepository` | `v2/settings/{info,update,change_password,delete}` |
| `ReportingRepositoryImpl` | `ReportingRepository` | `v2/report` |
| `BlockingRepositoryImpl` | `BlockingRepository` | `v2/settings/{blocked,unblock}` |
| `LocalAudioMusicRepository` | `MusicRepository` | bridges `:platform` `AudioPlayer` + `MusicMetadataProvider`; no ONVO HTTP |
| `LanguageRepositoryImpl` / `ThemeRepositoryImpl` | `LanguageRepository` / `ThemeRepository` | `KvStore` only |
| `Stub*Repository` (in `StubRepositories.kt`) | every interface | none — empty success / `AppError.Local.NotFound` |

`StubRepositories.kt` provides a stub for every repository so the Koin graph compiles before a feature is wired; the real impl is swapped in one binding at a time in `dataModule`.

### Ktor HttpClient setup

A single shared `HttpClient` is built by `ApiClientFactory.create()` (in `http/ApiClient.kt`) and injected as a Koin `single` from `:composeApp`. The per-platform engine arrives via an injected `HttpClientEngineFactory<*>`:

| Target | Source set | Engine |
|---|---|---|
| Android | `androidMain` | `ktor-client-okhttp` |
| iOS (arm64 / simulatorArm64) | `iosMain` | `ktor-client-darwin` |
| Desktop (JVM) | `desktopMain` | `ktor-client-cio` |

**Plugins installed, in pipeline order** (install order *is* pipeline order):

1. **`HttpRequestRetry`** — installed *before* `HttpTimeout` so a timed-out attempt is itself retryable. `maxRetries = 2`, `exponentialDelay()`. `HttpTimeout` does not *throw*; it cancels the execution context with the timeout as the cancellation cause, so the predicate unwraps via `cause.unwrapCancellationException()` and retries only when the unwrapped cause `is io.ktor.utils.io.errors.IOException` — genuine user cancellation (no IOException cause) is not retried.
2. **`HttpTimeout`** — request 30 s, connect 10 s, socket 30 s.
3. **`ContentNegotiation(json)`** — the shared lenient `Json`: `ignoreUnknownKeys = true`, `isLenient = true`, `encodeDefaults = true`, `explicitNulls = false`, `coerceInputValues = true` (so a wire `null` on a non-null-with-default DTO field degrades to the default instead of throwing).
4. **`Logging`** — `LogLevel.ALL` in debug (`isDebug = true` default), `LogLevel.INFO` in release. `sanitizeHeader` redacts both `Authorization` and `X-Device-Fingerprint` on every platform (Logcat / NSLog / stdout via Kermit).
5. **`authPlugin` (`OnvoAuthPlugin`)** — see token flow below.
6. **`defaultRequest`** — forces `contentType(application/json)` and sets the base URL from `baseUrlProvider.get().apiBaseUrl`.

A post-construction **`HttpSend` interceptor** (added via `client.plugin(HttpSend).intercept`) implements the legacy `session_invalid` refresh-and-retry.

`expectSuccess = false` everywhere — non-2xx is classified by the repositories themselves, not thrown by Ktor, because the legacy backend frequently returns HTTP 200 on failure.

#### Base URL / config

`BackendConfig(apiBaseUrl, uploadBaseUrl, cdnBaseUrl)` is the only place URLs live (DECISIONS.md A.7). `BaseUrlProvider.get()` returns it; `StaticBaseUrlProvider` wraps a fixed config. The default on **every** platform is `ProductionBackend.DEFAULT`:

| Field | Production value | Used by |
|---|---|---|
| `apiBaseUrl` | `https://api.onvo.me/` | shared `HttpClient` (`defaultRequest`), `/token` |
| `uploadBaseUrl` | `https://st.onvo.me/api/` | media + story multipart upload |
| `cdnBaseUrl` | `https://cdn.onvo.me/api/` | profile photo + drawing upload |

`apiBaseUrl` is the host *root* (no `/v2/`) because `EndpointPaths` entries embed their own version prefix. Overrides resolve per platform via `expect platformBaseUrlProvider()`:

| Platform | actual file | Override source |
|---|---|---|
| Android | `androidMain/.../config/AndroidBaseUrl.kt` | `BuildConfig.ONVO_*_BASE_URL` (Gradle `-Ponvo.apiBaseUrl=…`) |
| Desktop | `desktopMain/.../config/DesktopBaseUrl.kt` | `-Donvo.apiBaseUrl` JVM prop / `ONVO_*_BASE_URL` env |
| iOS | `iosMain/.../config/IosBaseUrl.kt` | `NSProcessInfo` env `ONVO_*_BASE_URL` |

`LocalBackend.forHost(host, port = 1010)` points the whole client (including upload/CDN) at one `onvo-api` host so local work never accidentally hits production `st`/`cdn`.

> **New endpoints go in `EndpointPaths` — never inline a URL literal.** The YouTube, CDN, and upload URLs are the only intentional, documented exceptions, and they are isolated.

#### Two-token auth + refresh flow (OD-089 / OD-090)

`StorageKeys` defines three `SecureStorage` keys:

| Key (`SecureStorage`) | Constant | Role |
|---|---|---|
| `userToken` | `USER_TOKEN` | login `session_id` — **client-side "logged in" gate only**, never sent as a credential |
| `bootstrapToken` | `BOOTSTRAP_TOKEN` | device JWT minted by `POST /token` — the **Bearer for every request** |
| `deviceFingerprint` | `DEVICE_FINGERPRINT` | stable hashed device id, sent as `X-Device-Fingerprint` |

`TokenBootstrapper` mints the device JWT by `POST /token` with `{ info: { platform: "onvo-kmp" }, fingerprint }`. It uses its **own plugin-free `bootstrapClient`** to avoid recursing through the auth plugin, and that client logs at most `HEADERS` (never bodies) because the `/token` response *is* a credential. Both `getOrFetch()` and `refresh(staleToken)` are guarded by a single `Mutex` — single-flight refresh that prevents a token-refresh stampede when many in-flight requests fail at once (a second waiter that sees a fresh, non-stale token reuses it instead of re-minting).

`authPlugin` (`OnvoAuthPlugin`) `onRequest` attaches `Authorization: Bearer <bootstrapToken>` (lazily fetched via `bootstrapper.getOrFetch()`) and `X-Device-Fingerprint`. **The Bearer is always the bootstrap token** (OD-090); the backend resolves the user from the fingerprint, not from the login session.

The `HttpSend` interceptor handles session refresh against the legacy `{ error: "session_invalid", refresh: true }` envelope. Because that envelope is always a tiny body, it only probes responses whose `Content-Length` is in `1..4096` (`MAX_REFRESH_PROBE_BYTES`); chunked / large bodies (feed pages) are never the envelope and are left for the typed `.body<T>()` to consume once. On a match it calls `bootstrapper.refresh(staleToken)`, swaps the new Bearer onto the original request, and re-executes once.

```mermaid
sequenceDiagram
    participant Repo
    participant Client as HttpClient
    participant Auth as OnvoAuthPlugin
    participant Boot as TokenBootstrapper
    participant API as api.onvo.me

    Repo->>Client: GET v2/posts/timeline
    Client->>Auth: onRequest
    Auth->>Boot: getOrFetch()
    alt no bootstrap token cached
        Boot->>API: POST /token {info, fingerprint}
        API-->>Boot: { token }
        Boot-->>Boot: persist BOOTSTRAP_TOKEN (Mutex single-flight)
    end
    Boot-->>Auth: bootstrapToken
    Auth->>Auth: + Authorization: Bearer <bootstrap>, X-Device-Fingerprint
    Client->>API: request
    API-->>Client: 200 {error:session_invalid, refresh:true} (Content-Length small)
    Client->>Boot: refresh(staleToken) (Mutex)
    Boot->>API: POST /token
    API-->>Boot: { token }
    Client->>API: retry once with new Bearer
    API-->>Repo: payload
```

### Error mapping (`HttpErrorMapper.kt`)

Two functions keep `:domain`/`:presentation` exception-free:

- **`Throwable.toAppError()`** — *rethrows* `CancellationException` first (so structured concurrency / debounced search isn't corrupted into a spurious failure), then maps: `ConnectTimeout`/`SocketTimeout` → `Network.Timeout`; `IOException` → `Network.NoConnection`; `NoTransformationFoundException`/`JsonConvertException` → `Network.Serialization` (reported to `CrashReporting` as a contract bug); anything else → `Network.Unknown` (also reported). `Timeout`/`NoConnection` are expected and stay quiet.
- **`HttpResponse.toAppErrorOrNull(body)`** — returns `null` for 2xx. Otherwise it classifies by the legacy `error` key **first** (extracted defensively from `body`): `wrong_pass`/`invalid_credentials` → `Auth.InvalidCredentials`; `session_invalid`/`un_authorized`/`token_expired` → `Auth.SessionExpired`; `suspended`/`banned`/`blocked` → `Auth.AccountLocked`. Falling back to status: `401` → `SessionExpired`, `403` → `AccountLocked`, other `4xx` → `Network.ClientError(code, body)`, `5xx` → `Network.ServerError(code)`.

Because the legacy backend returns HTTP 200 on auth/mutation failures, `toAppErrorOrNull` (which only classifies non-2xx) is *not* sufficient on those paths: `AuthRepositoryImpl`, `UserRepositoryImpl.updateProfile`, and feed like/save actions additionally read the 200 body and inspect its `error` key explicitly.

### Request → DTO → domain pattern

Every repository method follows one shape: build the request with the Ktor DSL → early-return on `toAppErrorOrNull` → parse the body into an `@Serializable internal` DTO → map to a domain model → `AppResult.success`; the whole thing wrapped in `try/catch(Throwable) → toAppError()`.

```kotlin
override suspend fun fetchTimeline(cursor: PageCursor): AppResult<PagedResult<Post>, AppError> = try {
    val res = http.get {
        url(EndpointPaths.PostsTimeline)   // central catalog, no inline literal
        applyCursor(cursor)                // keyset (IdRange fs/ls) or Offset
    }
    res.toAppErrorOrNull()?.let { return AppResult.failure(it) }
    AppResult.success(parsePagedPosts(res.body()))   // DTO → domain at the boundary
} catch (t: Throwable) {
    AppResult.failure(t.toAppError())                // rethrows CancellationException
}
```

```mermaid
flowchart LR
    A[Ktor request<br/>EndpointPaths + DSL] --> B[HttpResponse]
    B --> C{toAppErrorOrNull body?}
    C -- non-2xx --> E[AppResult.failure AppError]
    C -- null/2xx --> D["@Serializable internal DTO<br/>(lenient Json)"]
    D --> F[mapper: toUser / toPost / toDomain]
    F --> G[AppResult.success domain model]
    B -. throws .-> H[catch → toAppError]
    H --> E
```

**DTO conventions.** DTOs are `internal data class` + `@Serializable`, with `@SerialName` for snake_case wire keys and **every field nullable-with-default** so missing keys degrade gracefully. Mappers are extension functions mapping to `:domain` models (`UserDto.toUser()`, `…toPost()`); `buildPostContent` is shared between feed and inbox. List payloads are decoded as `List<JsonElement>` and then per-element so one stray row (a spliced "suggested" block that may arrive as `[]`, an ad/promo row) can't fail the whole page and silently kill load-more.

Representative DTO families: `AuthResponse`, `UserDto` (`id: Int`, `cnt` preformatted-string counts, `links[]`), `PlusDto`, `UserCountsDto`, `SocialLinkDto`, `StatusResponseDto`, `TimelineEnvelopeDto` / `TimelineEntryDto` / `PostContentNodeDto`.

**Two distinct user envelopes — do not interchange (OD-091).** Login/`v2/users` returns `AuthResponse`/`UserDto` (full field names). Cold-boot validation uses `POST /v2/status` whose envelope is `StatusResponseDto` — top-level **typo key `"statue"`**, `statue.state.lg` as a string boolean, and short field names (`usnm`, `flnm`, `frnm`, `img`, `msgco`, `notco`). `AuthMapper.kt` provides `UserDto.toUser()`/`toCurrentUser()` and `StatusResponseDto.toCurrentUserOrNull()`/`isLoggedIn()` separately; a prior bug that decoded `/v2/status` as `AuthResponse` dropped every user to Anonymous on every cold boot.

**Media mapping.** `buildPostContent` dispatches on `media_type` *first* (mirroring RN's `MediaRender` switch, avoiding the bug where the movie parser claimed music objects since both carry a `title`): `draw` → `Drawing`, `music` → `Music` (`TrackPreview` from `nm`/`art`/`bimg` keys), `movie` → `Movie` (`MoviePreview`, TMDB `w342`/`w1280` image URLs built in `:data`), `image`/`gif` → `Media`, else `Text`. `unwrapMediaObject` tolerates `media_content` arriving as either an object or a JSON-encoded string.

**Password hashing.** `Md5PasswordHasher` (`AuthMapper`-adjacent, in `auth/`) implements the `:domain` `PasswordHasher` with a pure-Kotlin MD5 for backend compatibility (DECISIONS.md B.1); login/signup/change-password hash client-side. `NoOpPasswordHasher` is an identity swap-in for when the backend drops MD5.

**Pagination is per-resource** and handled explicitly: timeline / user-posts / DMs use keyset `PageCursor.IdRange` (must send both id and timestamp, `fs`/`ls`, RN `version=2`); stories / followers / likers / notifications use `PageCursor.Offset` (+10/20/30). `hasMore` is generally "page non-empty" rather than a full-page check, because per-element mapping can legitimately drop rows.

**Multipart uploads** (`MediaRepositoryImpl`, `StoriesRepositoryImpl`, `UserRepositoryImpl.uploadProfilePhoto`, `DrawingRepositoryImpl`) must set `contentType(multipart.contentType)` *explicitly* to override `defaultRequest`'s forced `application/json`, or `st.onvo.me`/`cdn.onvo.me` reject with 401. `DrawingRepositoryImpl` renders `Drawing` strokes to smoothed-Bézier SVG, base64-encodes, and POSTs `{ image, type: "draw" }` to `cdnBaseUrl + "ios/"`.

### Preferences / settings storage (multiplatform-settings)

`KvStore` wraps a `com.russhwolf.settings.Settings` instance with typed `put/get` for `String`/`Int`/`Boolean` (+ `remove`). This is the **non-secure** store — distinct from `SecureStorage`. Keys live in `KvKeys`:

| Constant | Wire key | Use |
|---|---|---|
| `LANGUAGE` | `lang` | language preference (en / ar / system) |
| `THEME` | `theme` | theme preference (light / dark / system) |
| `LAST_USER_ID` | `lastUserId` | last-seen user id |
| `FCM_TOKEN` | `notiToken` | cached push token |
| `LAUNCH_COUNT` | `launchCount` | launch counter |

`LanguageRepositoryImpl` and `ThemeRepositoryImpl` (`preferences/`) persist via `KvStore` and expose the current value as a `Flow` (DECISIONS.md B.4/B.5).

### Fingerprint / device id

`DeviceFingerprintGeneratorImpl` implements the `:platform` `DeviceFingerprintGenerator`. `getOrCreate()` returns the cached `DEVICE_FINGERPRINT` from `SecureStorage`, or — on first call — hashes `provider.rawTraits() + "|" + currentEpochMillis()` (via an injected `hash: (String) -> String`), persists it, and returns it. `currentEpochMillis()` is an `expect`/`actual`: `System.currentTimeMillis()` on Android/Desktop, `Clock.System.now().toEpochMilliseconds()` on iOS. The resulting fingerprint is the per-device identity the backend uses to resolve the user (sent as `X-Device-Fingerprint`).

### Music data

Music has two providers behind the `:domain` `MusicMetadataProvider` interface, and a repository that bridges playback to `:platform`:

- **`YouTubeMusicMetadataProvider`** uses its **own isolated `HttpClient`** (built from the injected engine factory) so it never carries ONVO `Authorization`/`X-Device-Fingerprint` headers or the ONVO retry/refresh logic to a different origin. `search()` POSTs `music.youtube.com/youtubei/v1/search?key=<webApiKey>` with a `WEB_REMIX` client context and a songs filter, then walks `musicResponsiveListItemRenderer` nodes into `MediaTrack` (`source = TrackSource.YouTube`). The parser is deliberately defensive — every field optional, missing branches return empty — so a YouTube shape change degrades to empty results rather than crashing. **Known deferred limitations:** `getTrack()` (audio-stream / cipher resolution) returns `null`, and `getRelatedAndLyrics()` returns empty, so `streamUrl` is the YouTube *watch* URL (not a direct media URL) and auto-advance via related tracks degrades.
- **`StubMusicMetadataProvider`** returns empty payloads (offline-safe). Which one is bound is a Koin decision in `:composeApp`; binding the YouTube provider replaces the stub so search returns real results.
- **`LocalAudioMusicRepository`** implements `MusicRepository` by bridging the `:platform` `AudioPlayer` and a `MusicMetadataProvider`. It owns the in-memory `queue`/`nowPlaying`/`lyrics`/`related` `StateFlow`s, drives `play/next/previous` against the player while refreshing metadata, auto-advances at `>= 99%` complete when playback has stopped, and `shutdown()` cancels its scope and releases the player.

The ONVO music *backend* routes `music/recently-played` and `music/save` exist in `EndpointPaths` but are not the source of search results (YouTube is).

### App-lifetime scopes, session caches, dependencies

App-singleton repositories that own a coroutine scope (`AuthRepositoryImpl`, `LocalAudioMusicRepository`) expose `shutdown()`, wired via Koin `onClose` in `dataModule`; they always take an injected `DispatcherProvider`, never raw `Dispatchers`. `AuthRepositoryImpl` and `UserRepositoryImpl` implement `SessionScopedCache`: on logout `AuthRepositoryImpl` clears `USER_TOKEN` and iterates its injected `sessionCaches`, and `UserRepositoryImpl.clearSession()` nulls the cached `currentUser`.

**Key dependencies:** Ktor (`core`, `content-negotiation`, `logging`, `auth`, kotlinx-json serialization) with per-platform engines (okhttp/darwin/cio); `com.russhwolf` multiplatform-settings; kotlinx `coroutines-core` / `serialization-json` / `datetime` / `collections-immutable`; kermit. Tests add `ktor-client-mock`, `multiplatform-settings-test`, and `kotlin-test`. The `desktopTest` source set has live contract/integration suites (gated by `-Ponvo.liveTests` / `ONVO_LIVE_TESTS`) hitting a local `onvo-api` at `localhost:1010` via the shared `LiveOnvoApi.kt` harness (dev user 210); they are off by default.


## Platform Layer (`expect`/`actual`)

The `:platform` Gradle module (`E:/onvo-kmp/onvo-kmp/onvo-kmp/platform`, package root `me.onvo.platform`) is the
Kotlin Multiplatform `expect`/`actual` bridge that isolates **every native-SDK and OS-specific dependency** behind
small `commonMain` abstractions. It is the only place Firebase, AdMob, Media3, EncryptedSharedPreferences,
Custom Tabs, Keychain, `AVPlayer`, `ASWebAuthenticationSession`, and the Ktor engines are referenced. As a result
`:data` and `:ui` never see a platform SDK — they consume dependency-free interfaces resolved through Koin in
`:composeApp`.

The module is applied as a KMP Android library (`alias(libs.plugins.onvo.kmp.android.library)` +
`kotlinSerialization`) and compiles three target source sets: `androidMain`, `iosMain`, and `desktopMain`
(the JVM desktop source set is named `desktopMain`, not `jvmMain`). By hard rule it **must not depend on Compose** —
it uses `androidx.activity:activity-ktx` (not `activity-compose`) for the photo picker — and it **must never throw
across the bridge**: every capability defines a sealed "not available / failed" result so unsupported platforms
degrade gracefully instead of crashing.

### Scope corrections (important)

Two items in the wider task brief do **not** live in `:platform`, and one does not exist at all in the app:

| Claim | Reality |
|---|---|
| "Room database, DAOs, entities in `:platform`" | **There is no Room database anywhere in the app.** Room was wired then removed — there are zero `@Entity`/`@Dao`/`@Database` definitions, and `room-runtime` / `sqlite-bundled` / `ksp` are catalog-declared (`libs.versions.toml` lines 129–131) but **never applied**. Persistence is `SecureStorage` (tokens / fingerprint) + multiplatform-settings `KvStore` (theme / language) in `:data`. `:platform/db` supplies **only** the per-platform DB *file path* (`DatabaseFilePathProvider`), a vestige of the removed Room plan. |
| "mediamp / media3 player in `:platform`" | `:platform` uses **Media3 ExoPlayer directly** on Android (`media3-exoplayer` + `media3-common` 1.5.1). `mediamp` (`org.openani.mediamp` 0.1.0-alpha, catalog line 59) is **not** a dependency of `:platform`; it is wired in higher modules. The `AudioPlayer.kt` KDoc mentions "VLCJ via MediaMP" for Desktop, but `DesktopMedia.kt` is a documented stub. |
| `DeviceFingerprintGenerator`, `DeviceFingerprintGeneratorImpl` | The `DeviceFingerprintGenerator` **interface** and the `DeviceFingerprintProvider` `expect class` (raw OS traits) live here, but the SHA-256 generator **implementation** (`DeviceFingerprintGeneratorImpl`) lives in `:data` (`me.onvo.data.fingerprint`). |

### Module dependencies

| Scope | Dependencies |
|---|---|
| `commonMain` | `:core`, `kotlinx-coroutines-core`, `kotlinx-collections-immutable`, `kotlinx-datetime`, `kotlinx-serialization-json`, multiplatform-settings (+ coroutines), `ktor-client-core`, kermit |
| `androidMain` | `kotlinx-coroutines-android`, `ktor-client-okhttp`, Firebase BOM + `firebase-messaging` + `firebase-crashlytics`, `play-services-ads` (23.6.0), `androidx.browser` (Custom Tabs), `androidx.security:security-crypto`, `media3-exoplayer` + `media3-common` (1.5.1), `androidx.activity:activity-ktx` |
| `iosMain` | `ktor-client-darwin` (+ UIKit / AVFoundation / AuthenticationServices / Foundation / CoreMedia via cinterop) |
| `desktopMain` | `ktor-client-cio`, `kotlinx-coroutines-swing` (+ JDK `java.awt.Desktop`, `com.sun.net.httpserver.HttpServer`, `javax.crypto`, Swing) |

### `expect`/`actual` idioms

The module uses three declaration shapes consistently:

1. **Factory-of-interface** — `commonMain` declares a plain `interface` plus an `expect class XxxFactory { fun create(): Xxx }`; each platform supplies `actual class XxxFactory` returning its concrete impl. Used by ads, auth (web + Apple), media (audio + video), push (token + handler), secure storage, and all system services. `:composeApp`'s `platformModule` binds each via `XxxFactory().create()`.
2. **Plain `expect class`** (no factory) for value-style bridges: `DatabaseFilePathProvider`, `DeviceFingerprintProvider`, `LocalFileReader`, `ActivityProvider`.
3. **`expect fun`** top-level functions for stateless one-shots: `providePlatformInfo()`, `providePlatformHttpEngineFactory()`.

File naming: `commonMain` files are named after the abstraction (`AdProvider.kt`); actuals are
`<Platform><Topic>.kt` (`IosMedia.kt`, `DesktopAuth.kt`), and some platforms aggregate a whole
package into one file (`AndroidSystemServices.kt`, `IosSystemServices.kt`, `DesktopSystemServices.kt`).

```mermaid
flowchart LR
    subgraph common["commonMain — me.onvo.platform"]
        I["interface AdProvider /\nAudioPlayer / PushTokenProvider / ..."]
        E["expect class XxxFactory { create() }\nexpect fun providePlatformInfo()\nexpect fun providePlatformHttpEngineFactory()"]
    end
    subgraph android["androidMain"]
        A["AdMob · FCM · Media3\nEncryptedSharedPreferences · Custom Tabs · OkHttp"]
    end
    subgraph ios["iosMain"]
        IO["AVPlayer · ASWebAuthenticationSession\nKeychain · Darwin"]
    end
    subgraph desktop["desktopMain"]
        D["AWT browser + loopback HttpServer\nAES/GCM file · CIO · stubs"]
    end
    consumers[":data / :ui\n(platform-agnostic)"] -->|Koin interfaces| common
    common -. actual .-> android
    common -. actual .-> ios
    common -. actual .-> desktop
```

### Bridge capability matrix

Each row is one bridge. "Common API" is the `commonMain` declaration; the platform columns describe the `actual`.

| Capability | Common API (`commonMain`) | Android | iOS | Desktop |
|---|---|---|---|---|
| **Platform info** | `expect fun providePlatformInfo(): PlatformInfo` | `Build.*`; `isDebug` from `ApplicationInfo.FLAG_DEBUGGABLE` (fails **closed** → `false` if no context) | `UIDevice` + `Platform.isDebugBinary` | `os.*` system props; `deviceModel = "Desktop (arch)"` (no username PII, M46); `isDebug` via `-Donvo.debug` / `ONVO_DEBUG` |
| **HTTP engine** | `expect fun providePlatformHttpEngineFactory(): HttpClientEngineFactory<*>` + `createHttpClient {}` | OkHttp | Darwin | CIO |
| **Ads** | `interface AdProvider` (`showInterstitial`/`showRewarded`/`showRewardedInterstitial`/`showAppOpen(adUnitId) → AdResult`, `loadBanner → BannerHandle`) + `AdProviderFactory` | AdMob interstitial **real** (`InterstitialAd.load/show` on `Dispatchers.Main`); rewarded / app-open / banner are stubs | `AdResult.NotAvailable` (AdMob via CocoaPods, pending) | `AdResult.NotAvailable` (no-op) |
| **Web OAuth** | `interface WebOAuthLauncher` (`launch(authorizationUrl, callbackScheme) → OAuthLaunchResult`) + factory | Custom Tabs, suspends on `OnvoOAuthBus` with a 5-min timeout | `ASWebAuthenticationSession` (ephemeral session) | System browser (`java.awt.Desktop`) + embedded `HttpServer` loopback on `127.0.0.1` |
| **Apple Sign-In** | `interface AppleSignInLauncher` (`launch() → AppleSignInResult`) + factory | `NotSupportedOnPlatform` | currently `Failed` (`ASAuthorizationAppleIDProvider` bridge pending) | `NotSupportedOnPlatform` |
| **DB file path** | `expect class DatabaseFilePathProvider { databaseFilePath(name): String }` | `Context.getDatabasePath(name)` | `NSDocumentDirectory/name` | `~/.onvo/name` |
| **Device fingerprint** | `interface DeviceFingerprintGenerator { getOrCreate(): String }` (impl in `:data`) + `expect class DeviceFingerprintProvider { rawTraits(): String }` | `Build.*` + `Settings.Secure.ANDROID_ID` | `UIDevice.identifierForVendor` | `os.name/version/arch` (no username PII, M46) |
| **Audio player** | `interface AudioPlayer` (`load(AudioItem)`/`play`/`pause`/`stop`/`seekTo`/`release`, `state(): Flow<PlaybackState>`, `position(): Flow<Long>`) + factory | Media3 ExoPlayer (real; main-thread, 250 ms position poll) | `AVPlayer` / `AVPlayerItem`, `CMTime` (real) | stub (sets error state) |
| **Video player** | `interface VideoPlayer` (`load(url)`/`play`/`pause`/`release`) + factory | ExoPlayer (real; exposes player for `AndroidView` surface) | stub | stub (no bundled JDK codec) |
| **Push** | `interface PushTokenProvider` (`currentToken()`, `tokenStream(): Flow<String?>`) + `interface PushHandler` (`incomingNotifications(): Flow<PushNotification>`) + 2 factories | FCM (`FirebaseMessaging.getInstance().token`) + `IncomingTokenChannel`/`IncomingPushChannel` buses | `IosIncomingPushChannel` (APNs / Firebase from Swift, Phase 10) | no-op (`null` token; backend gets `platform: "desktop"`) |
| **Secure storage** | `interface SecureStorage` (`putString`/`getString`/`remove`/`clear`/`contains`) + factory | `EncryptedSharedPreferences` (`onvo.secure`); **not** reinstall-persistent | Keychain (`KeychainSettings`, service `me.onvo.secure`); **persists** across reinstalls | AES/GCM file `~/.onvo/secure.properties` |
| **Local file read** | `expect class LocalFileReader { suspend readBytes(localUri): ByteArray? }` | `ContentResolver` for `content://`, `File` for `file://` | `NSData(contentsOfURL=)` | `java.io.File` |
| **Haptics** | `interface Haptics` (`light`/`medium`/`heavy`/`selection`/`success`/`warning`/`error`) + factory | `Vibrator` | no-op | no-op |
| **Clipboard** | `interface Clipboard` (`copy`/`paste`) + factory | `ClipboardManager` | `UIPasteboard` | AWT `Toolkit` clipboard |
| **Share sheet** | `interface ShareSheet` (`shareText`/`shareUrl`/`shareImage`) + factory | `ACTION_SEND` (image stub) | no-op | clipboard-as-share |
| **Image picker** | `interface ImagePicker` (`pickFromGallery`/`pickFromCamera`) + factory | `PickVisualMedia` (gallery); camera returns `null` (needs `FileProvider`) | no-op | Swing `JFileChooser` |
| **Biometric auth** | `interface BiometricAuth` (`canAuthenticate`/`authenticate → BiometricResult`) + factory | stub (off) | stub | stub |
| **Deep links** | `interface DeepLinkHandler` (`isEnabled()`) + factory | off (DECISIONS.md B.3) | off | off |
| **Gallery saver** | `interface GallerySaver` (`savePng(bytes, fileName) → String?`) + factory | MediaStore (`Pictures/ONVO`) | `UIImageWriteToSavedPhotosAlbum` | `Downloads` folder |
| **Activity provider** | `expect class ActivityProvider { current(): Any? }` (opaque host handle) | `AndroidActivityHolder` (`WeakReference<Activity>`) | `keyWindow.rootViewController` | `null` |

The Android `actual`s reach the `Application` context only via the `me.onvo.platform.AppContextHolder` singleton
(`install()` called once in `OnvoApplication.onCreate`; `require()`/`peek()` accessors), and the foreground Activity via
`me.onvo.platform.system.AndroidActivityHolder` (`setCurrent` from `onResume`/`onPause`). The latter supplies AdMob full-screen ads and the biometric prompt.

### `commonMain` data models

| Model | Fields | Notes |
|---|---|---|
| `PlatformInfo` | `name: String`, `version: String`, `deviceModel: String`, `isDebug: Boolean` | Produced by `providePlatformInfo()` |
| `AudioItem` | `id`, `sourceUrl`, `title`, `artist?`, `artworkUrl?`, `durationMs: Long?` | Consumed by `AudioPlayer.load` |
| `PlaybackState` | `isPlaying`, `isBuffering`, `durationMs`, `positionMs`, `error: String?` | Emitted by `AudioPlayer.state()` |
| `PushNotification` | `title?`, `body?`, `type?`, `route?`, `entityId?`, `raw: Map<String,String>` | Tolerant tap-routing payload |
| `AppleSignInResult.Success` | `identityToken: String`, `email: String?`, `fullName: String?` | Only populated on iOS once the native bridge lands |

Sealed result types each carry a defined "not available" case so Desktop / unsupported paths never throw:
`AdResult` = `Shown | Skipped | NotAvailable | Failed(message)`;
`OAuthLaunchResult` = `Completed | Cancelled | Failed(message)`;
`AppleSignInResult` = `Success | Cancelled | NotSupportedOnPlatform | Failed(message)`;
`BiometricResult` = `Success | UserCancelled | NotAvailable | Failed(reason)`.

### Persistence bridge: `DatabaseFilePathProvider` (no Room)

`db/DatabaseDriverFactory.kt` declares a single plain `expect class`:

```kotlin
expect class DatabaseFilePathProvider() {
    /** Absolute path where the Room DB file should live. */
    fun databaseFilePath(name: String): String
}
```

Its KDoc states the actual Room builder "lives in `:data` (it owns the schema)" — but as noted above, no Room database
was ever shipped. This provider is the only surviving artifact of the abandoned Room plan and is not currently used to
open a database. The per-platform paths are `Context.getDatabasePath(name)` (Android), `NSDocumentDirectory/name`
(iOS), and `~/.onvo/name` (Desktop). **There are no `@Entity`, `@Dao`, `@Database`, or `RoomDatabase` types in this or
any module**, and `:platform/build.gradle.kts` declares no `room-*` / `sqlite-bundled` dependency.

### Firebase Cloud Messaging push (`push/`)

`AndroidPush.kt` provides `AndroidPushTokenProvider` backed by `FirebaseMessaging.getInstance().token`, plus two
process-wide `SharedFlow` buses, `IncomingTokenChannel` and `IncomingPushChannel` (each `replay = 1`), into which a
`FirebaseMessagingService` would push token rotations and incoming messages. That **producer service is not yet wired**,
so the buses exist but stay empty in the current build. The Android module also pulls in `firebase-crashlytics` (Android
crash reporting). iOS push (`IosIncomingPushChannel`, fed from Swift via APNs / Firebase) is Phase 10; Desktop is a
no-op returning a `null` token. Firebase is **conditional** — the `googleServices`/`firebaseCrashlytics` plugins apply
only if `composeApp/src/androidMain/google-services.json` exists (currently absent → warning, build still succeeds).

### AdMob ads (`ads/`)

`AndroidAdProvider` (`AndroidAdProvider.kt`) implements AdMob interstitials via `play-services-ads`
(`InterstitialAd.load` then `show`, both marshalled onto `Dispatchers.Main`, with the callback bridged through
`suspendCancellableCoroutine`). `showRewarded`, `showRewardedInterstitial`, `showAppOpen`, and `loadBanner` are stubs.
iOS and Desktop return `AdResult.NotAvailable`. Test ad unit IDs are configured centrally in `:composeApp`
(DECISIONS.md B.2), passed in per call as `adUnitId`.

### Media3 / AVPlayer player (`media/`)

`:platform` integrates Media3 ExoPlayer **directly** (not through `mediamp`):

- **`AndroidAudioPlayer`** (`AndroidMediaPlayers.kt`) drives a Media3 `ExoPlayer`; all calls run on the main thread (`Handler(Looper.getMainLooper())`) and a 250 ms poll publishes `position(): Flow<Long>`. `state()` emits `PlaybackState`.
- **`AndroidVideoPlayer`** also wraps ExoPlayer and exposes the underlying `player` so `:ui` can mount it in an `AndroidView` surface.
- **`IosAudioPlayer`** (`IosMedia.kt`) wraps `AVPlayer` / `AVPlayerItem` and converts `CMTime`. `IosVideoPlayer` is a stub.
- **`DesktopAudioPlayer` / `DesktopVideoPlayer`** (`DesktopMedia.kt`) are documented stubs — the JDK ships no bundled codec and the JavaFX/VLCJ dependency is ungated; they set an error `PlaybackState` so the UI does not spin forever.

`LocalAudioMusicRepository` in `:data` consumes `AudioPlayer`; `:ui` never touches the player directly.

### Ktor engine factory (`http/`)

`providePlatformHttpEngineFactory()` returns the per-platform `HttpClientEngineFactory<*>` (DECISIONS.md OD-004),
and the `createHttpClient {}` convenience builder wires it into a Ktor `HttpClient`:

| Platform | Engine | Source set dependency |
|---|---|---|
| Android | OkHttp | `ktor-client-okhttp` |
| iOS | Darwin | `ktor-client-darwin` |
| Desktop | CIO | `ktor-client-cio` |

`:data` builds the actual shared `HttpClient` (with auth, logging, content negotiation) on top of this engine factory —
`:platform` provides only the transport engine, keeping all backend knowledge in `:data`.

### OAuth bridge mechanics (Android & Desktop)

- **Android** (`AndroidWebOAuth.kt` + `OnvoOAuthBus.kt`): the launcher opens Custom Tabs, then suspends on `OnvoOAuthBus`, an internal `AtomicReference<CompletableDeferred<OAuthLaunchResult>>`. When the host `Activity` receives the `onvo://` redirect it calls the public `onOAuthRedirectIntent(uri)`, which parses query params (`cancelled` → `Cancelled`, `error` → `Failed`, else `Completed`) and completes the deferred; a 5-minute timeout guards an abandoned flow. **State/CSRF nonce binding is not yet enforced** (the bus does atomic correlation + error-param parsing only); the backend `/v2/auth/{provider}/request` would need to expose and echo the `state` param.
- **Desktop** (`DesktopAuth.kt`): opens the system browser via `java.awt.Desktop`, then runs an embedded `com.sun.net.httpserver.HttpServer` on `127.0.0.1` to catch the redirect. It percent-decodes the authorization URL before searching for the `127.0.0.1:` loopback redirect (fix N7) — otherwise the encoded `redirect_uri` was missed and the flow returned a premature `Completed`. User identity is fetched separately via `/v2/auth/status` in `:data`.

### Cross-cutting platform conventions

- **Async-callback → coroutine** bridging via `suspendCancellableCoroutine` with an `isActive`-guarded resume and `invokeOnCancellation` cleanup (AdMob, `ASWebAuthenticationSession`, the Android photo picker).
- **Flow-based state streams** for anything observable: media `state()` / `position()`, push `tokenStream()` / `incomingNotifications()`.
- **Main-thread marshalling** for SDKs that demand it (AdMob load/show on `Dispatchers.Main`; ExoPlayer via the main `Handler`; Swing `JFileChooser` via `SwingUtilities.invokeAndWait` off `Dispatchers.IO`).
- **Privacy/security hardening** is called out inline with `M`-numbered notes: M42 (corrupted-keystore fallback — Android `SecureStorage` deletes the prefs file, retries once, then falls back to an in-memory map so a session is lost but the app does not crash), M46 (strip OS-username PII from the Desktop fingerprint / `deviceModel`), and the fail-closed `isDebug` on Android (a missing context yields `isDebug = false`, so release builds never accidentally enable verbose / credential logging).
- The Android `ImagePicker` registers on `ActivityResultRegistry` with a unique key, unregisters on completion/cancel, and wraps the wait in a 5-minute `withTimeoutOrNull` to avoid an orphaned result.
- iOS `SecureStorage` uses the dedicated Keychain service `me.onvo.secure` so `clear()` cannot wipe `NSUserDefaults` app preferences; the Android prefs file is `onvo.secure`.


## Presentation Layer (MVI)

The `:presentation` Gradle module is the MVI ViewModel layer of the ONVO Compose
Multiplatform client. It holds **one ViewModel per screen/feature**, each exposing an
immutable `State` as a `StateFlow`, receiving user intent through a single
`onIntent(intent)` function, and emitting one-shot navigation/platform side-effects
through a buffered `Channel` surfaced as a `Flow`. The module lives entirely in
`presentation/src/commonMain` — there are **no** `androidMain`/`iosMain`/`desktopMain`
source sets here — and depends only on `:domain` (use cases, repository interfaces,
domain models, `PostInteractionStore`) and `:core` (`DispatcherProvider`, `AppResult`,
`AppError`, `UiText`). It never touches `:data` or `:platform`, keeping presentation
platform-free. Nearly every contract carries RN-parity KDoc citing the legacy React
Native file:line it ports.

### The MVI convention

The convention is documented (not enforced) by a single file,
`presentation/src/commonMain/kotlin/me/onvo/presentation/common/MviContract.kt`:

```kotlin
interface MviContract<State, Intent, Effect> {
    interface ScreenContract<State, Intent, Effect> {
        val state: StateFlow<State>
        val effect: Flow<Effect>
        fun onIntent(intent: Intent)
    }
}
```

> **`MviContract` is documentation only.** No ViewModel implements or extends it. There
> is **no `BaseViewModel` and no `MviHost`** — every ViewModel extends
> `androidx.lifecycle.ViewModel` directly and re-implements the same `State`/`Effect`/
> `onIntent` boilerplate by hand. This is a deliberate clean-code choice (per `SPEC.md`
> §3): the plumbing is small and identical, so it is copy-pasted rather than abstracted
> into a base class.

**Terminology.** The module uses **`Intent`** (not `Action`) and **`Effect`** (not
`Event`). State is reduced **inline** via `_state.update { it.copy(...) }`; there is no
`Result`/`PartialState` type and no separate `reduce()` function — this is deliberately
**not** 4-type MVI.

**Naming and file layout.** Each feature declares a namespace interface named
`<Feature>Contract` nesting exactly three members:

| Member | Kind | Notes |
|---|---|---|
| `State` | `data class` with default values | Immutable single source of truth. Derived flags (`canSubmit`, `canContinue`) are recomputed in the reducer or exposed as a computed `val` — never stored stale, never pre-formatted display strings. Lists are `kotlinx.collections.immutable.ImmutableList`. |
| `Intent` | `sealed interface` | `data object` for parameterless intents, `data class` for parameterized ones. The single input vocabulary of the screen. |
| `Effect` | `sealed interface` | One-shot navigation / share / haptic / clipboard outputs the Root composable acts on. |

`LoginContract` is the **only** feature whose contract lives in a separate
`<Feature>Contract.kt` file; all others nest the contract in the same file as their
ViewModel. Two files intentionally bundle several unrelated features:
`feature/generic/GenericViewModels.kt` packs **5** (`Discovery`, `Messages`, `Stories`,
`Premium`, `Report`) and `feature/misc/MiscViewModels.kt` packs **6** (`PostDetails`,
`Bookmarks`, `Followers`, `QrIdentity`, `MusicPlayer`, `SendBox`).

> `feature/.../Alpha.kt` (`calculateOrderTotal`) and `Beta.kt` (`computeInvoiceAmount`)
> are stray arithmetic placeholders unrelated to the MVI layer — scaffolding to be
> removed.

### How a ViewModel exposes and reduces state

Every ViewModel follows the same skeleton (illustrated by `LoginViewModel`):

```kotlin
class LoginViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val loginUseCase: LoginUseCase,
    private val authRepository: AuthRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(State(/* ... */))
    val state: StateFlow<State> = _state.asStateFlow()

    private val _effect = Channel<Effect>(Channel.BUFFERED)
    val effect: Flow<Effect> = _effect.receiveAsFlow()

    fun onIntent(intent: Intent) { when (intent) { /* exhaustive */ } }

    private fun sendEffect(effect: Effect) {
        viewModelScope.launch { _effect.send(effect) }
    }
}
```

| Aspect | Rule |
|---|---|
| **State source** | `private val _state = MutableStateFlow(State(...))`, exposed read-only as `val state: StateFlow<State>` via `asStateFlow()`. The `MutableStateFlow` is never exposed. |
| **Reduction** | Always `_state.update { it.copy(...) }`. No `reduce()`/`Result`/`PartialState` type. |
| **Effects** | `private val _effect = Channel<Effect>(Channel.BUFFERED)`, exposed as `val effect: Flow<Effect> = _effect.receiveAsFlow()`. Sent via a private `sendEffect(effect)` helper (`viewModelScope.launch { _effect.send(...) }`), inline `viewModelScope.launch { _effect.send(...) }`, or `_effect.trySend(...)` from non-suspending branches (e.g. `StoriesViewModel`). |
| **Entry point** | Single `fun onIntent(intent: Intent)` with an exhaustive `when` over the sealed `Intent`. Two idioms coexist: a `Unit`-returning `when {}` with a body (Login/Home/Profile/Search), and an expression-bodied `fun onIntent(...) = when (intent) { ... }` (Signup/Reset/Discovery/Messages/Stories/Premium/Report/PostDetails/Bookmarks/Followers/QrIdentity/MusicPlayer/SendBox). |
| **Per-intent logic** | Kept in private functions named after the action (`submit()`, `loadMore()`, `toggleLike()`, `continueToPassword()`). |
| **Async work** | `viewModelScope.launch { _state.update{isLoading=true}; withContext(dispatchers.io){ repoOrUseCase() }.onSuccess{...}.onFailure{...}; _state.update{isLoading=false} }`. `dispatchers.io` comes from the injected `DispatcherProvider` — there are **no** direct `kotlinx.coroutines.Dispatchers` references anywhere in the module. |
| **Result handling** | `:core` `AppResult` extensions `onSuccess` / `onFailure` / `fold` (`HomeViewModel.loadMore` uses `fold`). |
| **Error surfacing** | Transient errors → `Effect.ShowError(UiText)`; persistent errors → `State.error: UiText?`. Both generally use `UiText.Resource("error_*")` keys. Only `LoginViewModel` maps verbatim server messages (see below). |
| **Side-effects** | Navigation, share sheet, external URL, haptics, clipboard are **never** performed in the VM — they are modelled as `Effect`s (`NavigateTo*`, `ShowShareSheet`, `OpenExternalUrl`, `ShareUrl`, `Hapt`) for the Root composable / navigator to act on. |
| **Process death** | Only free-text input is persisted via `SavedStateHandle` under a dotted key: `LoginViewModel` (`"login.identifier"`), `SignupViewModel` (`"email"`), `SearchViewModel` (`"search.query"`). Some VMs take `SavedStateHandle` but do not read it. |
| **Cross-screen sync** | Like/bookmark/repost are delegated to the shared `PostInteractionStore` (`seed` + `toggle*` + observe `posts`) rather than mutated locally, so every feed stays in sync. |
| **Pagination** | A private `var lastCursor: PageCursor` (or `offset: Int`) plus a paging latch (`isLoadingMore`) to drop concurrent `LoadMore`; pages merged with `distinctBy { it.id }`; `hasMore` gated on the list actually growing, to stop infinite loops on cursor-ignoring backends. |

```mermaid
flowchart LR
    UI[Root / Screen composable] -->|onIntent intent| VM[ViewModel]
    VM -->|_state.update copy| S[(MutableStateFlow State)]
    S -->|asStateFlow| ST[state: StateFlow]
    ST -->|collectAsStateWithLifecycle| UI
    VM -->|_effect.send| C[(Channel Effect BUFFERED)]
    C -->|receiveAsFlow| EF[effect: Flow]
    EF -->|ObserveAsEvents| UI
    VM -->|withContext dispatchers.io| D[:domain use cases / repositories]
    VM -.->|seed / toggle / observe posts| PIS[PostInteractionStore]
```

### Two structural outliers

- **`SettingsViewModel`** is the only VM **without a `StateFlow`**: `SettingsContract.State`
  is a `data object` (a stateless screen marker) and the VM exposes only
  `effect: Flow<Effect>`. Its five `Intent` clicks map 1:1 to five `Navigate*` `Effect`s.
  `DispatcherProvider` is injected but unused (`@Suppress("unused")`, retained for future
  async intents). This shows the convention degrades cleanly to pure-navigation screens.
- **`MusicPlayerViewModel`** is the only VM **without an `Effect` channel**: its `State`
  is purely a projection of six `MusicRepository` flow collectors launched in `init`
  (`nowPlaying`, `isPlaying`, `positionMs`, `queue`, `related`, `lyrics`), and `onIntent`
  delegates directly to repository `play`/`pause`/`resume`/`next`/`previous`/`seekTo`/
  `stop`/`toggleSaved`.

### ViewModel catalog

Use cases exist **only for auth**; every other feature calls repositories directly. The
shared `PostInteractionStore` is injected wherever post engagement is shown.

| Feature | ViewModel | State (key fields) | Intents | Effects | Domain deps (use cases / repositories / stores) |
|---|---|---|---|---|---|
| **auth / login** | `LoginViewModel` | `identifier`, `password`, `identifier/passwordError`, `isLoading`, `isPasswordVisible`, `canSubmit` | `IdentifierChanged`, `PasswordChanged`, `TogglePasswordVisibility`, `ContinueClicked`, `PasswordSubmitClicked(candidateId)`, `SubmitClicked` (legacy), `AppleClicked`, `GoogleClicked`, `TwitterClicked`, `ForgotPasswordClicked`, `SignupClicked` | `NavigateToHome`, `NavigateToSignup`, `NavigateToForgotPassword`, `NavigateToPassword(candidate)`, `ShowError(UiText)`, `Hapt` | `LoginUseCase`, `AuthRepository` (`lookupIdentifier`, `loginWithApple`) |
| **auth / signup** | `SignupViewModel` | `email`, `name`, `password`, `confirmPassword`, `isLoading`, `error`, `canSubmit` | `EmailChanged`, `NameChanged`, `PasswordChanged`, `ConfirmPasswordChanged`, `SubmitClicked`, `BackToLogin` | `NavigateToHome`, `NavigateToLogin`, `ShowError(UiText)` | `SignupUseCase` |
| **auth / reset** | `ResetPasswordViewModel` | `step: Step{RequestIdentifier,SubmitCode,ChangePassword,Done}`, `identifier`, `code`, `newPassword`, `confirmPassword`, `isLoading`, `error`, computed `canContinue` | `IdentifierChanged`, `CodeChanged`, `NewPasswordChanged`, `ConfirmPasswordChanged`, `Next`, `Back`, `ResendCodeClicked` | `NavigateToLogin`, `ShowError(UiText)`, `CodeResent` | `RequestPasswordResetUseCase`, `SubmitResetCodeUseCase`, `ChangePasswordUseCase` |
| **home** | `HomeViewModel` | `posts: ImmutableList<Post>`, `isLoading/isRefreshing/isLoadingMore`, `hasMore`, `error` | `Refresh`, `LoadMore`, `PostClicked`, `AuthorClicked`, `LikeToggled`, `BookmarkToggled`, `RepostToggled`, `ShareClicked`, `ComposeClicked` | `NavigateToPostDetails`, `NavigateToProfile`, `NavigateToCompose`, `ShowShareSheet`, `ShowError` | `FeedRepository`, `PostInteractionStore` |
| **profile** | `ProfileViewModel` | `Tab{Posts,Reposts,Likes,Collections,PostsPlaceholder}`, `ThreadsState{Loading,Content,Empty,Error}`, header/user, posts, `isSelf`, paging flags | `Open(userId)`, `TabClicked`, `FollowToggle`, `MessageClicked`, `ComposeClicked`, `ShareClicked`, `LoadMore`, `RetryThreads`, `Refresh`, `LikeToggled`, `BookmarkToggled`, `RepostToggled`, `FollowersClicked`, `FollowingClicked`, `EditProfileClicked`, `SocialLinkClicked`, `BlockClicked` | `NavigateToConversation`, `NavigateToCompose`, `ShareUrl`, `NavigateToFollowers`, `NavigateToEditProfile`, `OpenExternalUrl`, `ShowMessage` | `UserRepository`, `FeedRepository`, `PostInteractionStore`, `BlockingRepository` |
| **search** | `SearchViewModel` | `query`, `results: ImmutableList<User>`, `isLoading`, `error` | `QueryChanged`, `UserClicked`, `FollowToggled` | `NavigateToProfile` | `SearchRepository`, `UserRepository` |
| **settings** | `SettingsViewModel` | `data object State` (no `StateFlow`) | `ProfileClicked`, `AccountClicked`, `SafetyClicked`, `InboxRulesClicked`, `NotificationPrefsClicked` | `NavigateToProfileEdit`, `NavigateToAccount`, `NavigateToSafety`, `NavigateToInboxRules`, `NavigateToNotificationPrefs` | `DispatcherProvider` only (unused) |
| **notifications** | `NotificationsViewModel` | `items: ImmutableList<AppNotification>`, `isLoading`, `isRefreshing`, `error` | `Refresh`, `ItemClicked(notification)` | `NavigateToPost`, `NavigateToProfile`, `NavigateToConversation` | `NotificationsRepository` |
| **generic / discovery** | `DiscoveryViewModel` | feed posts + `PostCategory` tabs, paging flags | category-tab + post engagement intents | navigate-to-post/profile, share, error | `FeedRepository`, `PostInteractionStore` |
| **generic / messages** | `MessagesViewModel` | conversations, `InboxTab`, premium flag, rules count | tab/open/load intents | navigate-to-conversation, error | `MessagingRepository`, `UserRepository` (`observePremium`), `SettingsRepository` (rules count) |
| **generic / stories** | `StoriesViewModel` | `StoryFeed` (rings by author), offset paging | open/view/load/remove intents | navigate, error | `StoriesRepository`, `UserRepository` |
| **generic / premium** | `PremiumViewModel` | `PremiumState` | Refresh account status | Loading and retry feedback | `UserRepository` |
| **generic / report** | `ReportViewModel` | `ReportCategory{Violence,Spam,Inappropriate,Other}`, `reason` (`MAX_REASON_LENGTH=500`) | category/reason/submit intents | dismiss, error | `ReportingRepository` |
| **misc / post details** | `PostDetailsViewModel` | `PostThread` (overlayed), paging | open/load/engagement intents | navigate, share, error | `FeedRepository`, `PostInteractionStore` |
| **misc / bookmarks** | `BookmarksViewModel` | bookmarked posts, paging | load/engagement intents | navigate, error | `FeedRepository`, `PostInteractionStore` |
| **misc / followers** | `FollowersViewModel` | followers/following tabs, offset paging | tab/load/follow intents | navigate-to-profile | `UserRepository` |
| **misc / QR identity** | `QrIdentityViewModel` | identity/QR payload | `NotifyClicked` (optimistic, no rollback — RN parity) | navigate, error | `UserRepository` |
| **misc / music player** | `MusicPlayerViewModel` | projection of 6 repo flows; **no Effect channel** | play/pause/resume/next/previous/seekTo/stop/toggleSaved | — | `MusicRepository` |
| **misc / send box** | `SendBoxViewModel` | compose/draft state | submit DM / reply / post intents | `Sent`, `Error` | `MessagingRepository`, `FeedRepository`, `MediaRepository` (image upload) |

### Notable reducer / helper patterns

- **`LoginViewModel`** holds the only non-trivial error mapper, the private file-level
  `AppError.toUiText()`: it prefers the verbatim server message (skipping technical
  `kotlinx.` / `io.ktor.` prefixes) and otherwise maps `AppError.Auth` / `AppError.Network`
  subtypes to `UiText.Resource("error_*")` keys. It also suppresses
  `AppError.Auth.OAuthCancelled` (RN parity).
- **`SignupViewModel.updateField(transform)`** is a shared reducer helper: it applies the
  field transform, then recomputes the derived `canSubmit`
  (`email`/`name` non-blank `&& password.length >= 6 && password == confirmPassword`).
- **`ResetPasswordContract.State.canContinue`** is a computed `val` (not stored), branching
  on `step` — the canonical example of derived enablement state expressed as a property.
- **Optimistic updates with explicit rollback** recur: `ProfileViewModel.toggleFollow`
  (with rollback), `SearchViewModel.toggleFollow` (fire-and-forget, no rollback),
  `QrIdentityViewModel` notify (deliberately no rollback, RN parity).
- **`SendBoxViewModel.submit(send: suspend (PostContent) -> AppResult<*, AppError>)`** is a
  generic helper shared by DM / reply / post sends: it uploads via
  `MediaRepository.uploadImage(path)` into `PostContent.Media` (else `PostContent.Text`),
  resolves a reply's parent thread via `FeedRepository.fetchPost`, then emits `Sent` or
  `Error`.

### Reducer example: `HomeViewModel`

`HomeViewModel` shows the canonical idioms together: an intent dispatcher, the shared
`PostInteractionStore` overlay (`observeInteractions`) guarded against no-op churn,
cursor pagination with `fold` + `distinctBy { it.id }` + a `hasMore` growth gate, and
engagement toggles delegated to the store rather than mutated locally.

```kotlin
fun onIntent(intent: Intent) {
    when (intent) {
        Intent.Refresh -> refresh()
        Intent.LoadMore -> loadMore()
        is Intent.PostClicked   -> sendEffect(Effect.NavigateToPostDetails(intent.postId))
        is Intent.AuthorClicked -> sendEffect(Effect.NavigateToProfile(intent.userId))
        is Intent.LikeToggled     -> toggleLike(intent.postId)
        is Intent.BookmarkToggled -> toggleBookmark(intent.postId)
        is Intent.RepostToggled   -> toggleRepost(intent.postId)
        is Intent.ShareClicked    -> sendEffect(Effect.ShowShareSheet(intent.postId))
        Intent.ComposeClicked     -> sendEffect(Effect.NavigateToCompose)
    }
}

// Cursor pagination: drop concurrent LoadMore, dedupe the merge, stop when the list
// stops growing so a cursor-ignoring backend can't loop forever.
private fun loadMore() {
    if (_state.value.isLoadingMore || !_state.value.hasMore) return
    _state.update { it.copy(isLoadingMore = true) }
    viewModelScope.launch {
        withContext(dispatchers.io) { feedRepository.fetchTimeline(lastCursor) }
            .fold(
                onSuccess = { page ->
                    interactions.seed(page.items)
                    _state.update { current ->
                        val merged = (current.posts + page.items)
                            .distinctBy { it.id }
                            .toPersistentList()
                        lastCursor = page.nextCursor
                        current.copy(
                            posts = merged,
                            isLoadingMore = false,
                            hasMore = merged.size > current.posts.size,
                        )
                    }
                },
                onFailure = { _state.update { it.copy(isLoadingMore = false) } },
            )
    }
}

// Engagement is never mutated locally — delegate to the shared store, which owns
// the optimistic flip + rollback; observeInteractions() overlays the result back.
private fun toggleLike(postId: String) {
    viewModelScope.launch {
        interactions.toggleLike(postId)
            .onFailure { sendEffect(Effect.ShowError(UiText.Resource("error_generic"))) }
    }
}
```


## UI Shell — Navigation, Theme, Images

The `:ui` Compose Multiplatform module is the app shell and design system. It owns the entire signed‑in navigation graph (Navigation 3), the token‑based `OnvoTheme`, the shared `me.onvo.ui.common` leaf composables, and the app‑wide Coil 3 image loader. It depends on `:core`, `:domain`, `:presentation`, and `:platform`, and is consumed only by `:composeApp`. A hard module‑graph rule applies: **`:ui` must never import `:composeApp` `Res`** — drawables, fonts, and logos are threaded in through `CompositionLocal`s (`LocalArabicFontFamily`, `LocalDrawerIcons`, `LocalAppLogo`, `LocalVerifiedBadge`) or function parameters (`bottomTabIcons`) with null‑safe text/glyph fallbacks so previews and tests compose without DI.

### Navigation 3 architecture

ONVO uses Navigation 3 in the "you own the back stack as state, the library renders it" model. There is no `NavController` and no `NavGraphBuilder`; instead a single `NavDisplay` consumes a `SnapshotStateList<OnvoRoute>` that the app mutates directly.

```mermaid
flowchart TD
    NH["OnvoNavHost(bottomTabIcons, authRepository)"] -->|authState| AUTH{"AuthState"}
    AUTH -->|Anonymous| SOG["SignedOutGraph<br/>(plain when(screen), NOT Nav3)"]
    AUTH -->|Refreshing| LOAD["Box { Text(&quot;…&quot;) }"]
    AUTH -->|Authenticated| KEY["key(state.userId)"]
    KEY --> SIS["SignedInShell(bottomTabIcons)"]
    SIS --> TLBS["TopLevelBackStack&lt;OnvoRoute&gt;(Home)"]
    SIS --> DRAWER["ModalNavigationDrawer(LeftMenu)"]
    SIS --> ND["NavDisplay(backStack = topLevel.backStack)"]
    SIS --> MINI["MiniPlayerBar (OUTSIDE NavDisplay)"]
    SIS --> BAR["NavigationBar (bottom tabs)"]
    TLBS -->|flattened backStack| ND
    ND -->|entryProvider entry&lt;T&gt;| RR["RenderRoute (exhaustive when)"]
    RR --> ROOTS["feature *Root composables"]
```

**Authentication gate.** `OnvoNavHost` collects `authRepository.authState` (`collectAsStateWithLifecycle`, initial `AuthState.Anonymous`) and branches three ways: `Anonymous → SignedOutGraph()`, `Refreshing → Box { Text("…") }`, `Authenticated → key(state.userId) { SignedInShell(...) }`. The `key(userId)` wrapper is an account‑switch safety mechanism — switching accounts (even `Authenticated → Authenticated` without passing through `Anonymous`) tears down and rebuilds the `NavDisplay`, every per‑entry `ViewModel`, and the drawer's `fetchCurrentUser` effect, so the new account never inherits the previous user's retained feed/profile.

**The signed‑out flow is NOT Navigation 3.** `SignedOutGraph` is a plain `when(screen)` over a local `mutableStateOf<OnvoRoute>` starting at `Login`, rendering `LoginRoot` / `LoginPasswordRoot` / `SignupRoot` / `ResetPasswordRoot` / `BrowserRoot` (terms/privacy WebView). Only the signed‑in shell uses Nav3.

#### Back stack as state — `TopLevelBackStack`

`TopLevelBackStack<T : Any>` (`navigation/TopLevelBackStack.kt`) is the AndroidX `nav3-recipes` "multiple back stacks" (`commonui`) model ported to `commonMain` (pure Kotlin + Compose runtime, so cross‑platform as‑is). It keeps one `SnapshotStateList` per *visited* top‑level tab and exposes a single **flattened** `backStack` = every visited tab's sub‑stack concatenated in visit order. Feeding that one list to a single `NavDisplay` yields independent per‑tab history, tab‑state + per‑entry `ViewModelStore`s preserved across tab switches (inactive tabs stay in the flattened stack, so the ViewModel‑store decorator clears a screen's ViewModel only on a *real* pop), and Nav3‑native system back.

| Member | Type | Purpose |
|---|---|---|
| `topLevelStacks` | `LinkedHashMap<T, SnapshotStateList<T>>` | One stack per visited tab, in visit order, lazily created on first selection. |
| `topLevelKey` | `var T by mutableStateOf` (private set) | Currently selected tab key. |
| `backStack` | `SnapshotStateList<T>` | Flattened list rendered by `NavDisplay`. |
| `activeStackDepth` | `Int` (computed) | `topLevelStacks[topLevelKey]?.size ?: 1`. `1` ⇒ active tab is at its root. **Not** `backStack.size` (which sums all visited tabs). Snapshot‑observable; drives bottom‑bar visibility. |
| `switchTopLevel(key)` | fun | Select a tab; first visit seeds its root, re‑select moves it to the end (most‑recent‑visit order). |
| `add(key)` | fun | Push a route onto the active tab's stack. |
| `removeLast()` | fun | Pop the flattened stack; no‑op once a single root remains (guards against emptying the start root). |

`updateBackStack()` performs the swap inside `Snapshot.withMutableSnapshot { backStack.clear(); backStack.addAll(...) }`. The two `SnapshotStateList` writes are batched into one mutable snapshot so a concurrent reader on the UI thread sees either the old or new list, never the intermediate empty state that surfaced as a *"NavDisplay backstack cannot be empty"* crash when a nav mutation was dispatched off the main thread.

#### Route keys — `OnvoRoute` (NavKey)

Routes are a `sealed interface OnvoRoute` (`navigation/Routes.kt`): `data object` for parameterless destinations, `data class` for parameterized ones. They are used directly as the `NavDisplay` keys — `NavKey` is not required, because `NavDisplay` takes `backStack: List<T>` where `T : Any` and keys entries by route **type** via `entryProvider { entry<RouteType> { … } }`.

Routes are deliberately **not** `@Serializable`. The back stack is an in‑memory `SnapshotStateList`, never persisted; the annotation was a pre‑Nav3 carry‑over that was never used (`OnvoRoute.serializer()`/encode/decode appear nowhere). A stale incremental build once packaged a recompiled `Followers.class` without its sibling `Followers$Companion.class`, producing a `NoClassDefFoundError` at `Followers.<clinit>`; dropping `@Serializable` removed the generated companions and that failure surface. (`RoutesTest` pins this regression.) If process‑death persistence is ever needed, serialization should be reintroduced at that single boundary rather than annotating every route.

##### Full destination catalog

| Route key | Kind | Parameters | Group | Modal | NavDisplay entry |
|---|---|---|---|---|---|
| `Onboarding` | `data object` | — | Signed‑out | — | rendered nothing (never enters signed‑in stack) |
| `Login` | `data object` | — | Signed‑out | — | — |
| `LoginPassword` | `data class` | `candidateId`, `username?`, `fullname?`, `avatarUrl?`, `emailOrPhone?` | Signed‑out | — | — |
| `Signup` | `data object` | — | Signed‑out | — | — |
| `ForgotPassword` | `data object` | — | Signed‑out | — | — |
| `Home` | `data object` | — | Tab root | no | fade |
| `Discovery` | `data object` | — | Tab root | no | fade |
| `Messages` | `data object` | — | Tab root | no | fade |
| `Notifications` | `data object` | — | Tab root | no | fade |
| `Search` | `data object` | — | Tab root | no | fade |
| `Profile` | `data class` | `userId?`, `username?` | Shared | no | fade |
| `PostDetails` | `data class` | `postId` | Shared | no | fade |
| `Followers` | `data class` | `userId`, `showFollowing = false` | Shared | no | fade |
| `Bookmarks` | `data object` | — | Shared/drawer | no | fade |
| `Settings` | `data object` | — | Drawer | no | fade |
| `SettingsYourAccount` | `data object` | — | Drawer | no | fade |
| `SettingsSafety` | `data object` | — | Drawer | no | fade |
| `SettingsInbox` | `data object` | — | Drawer | no | fade |
| `SettingsNotifications` | `data object` | — | Drawer | no | fade |
| `IdQr` | `data object` | — | Drawer/QR | no | fade |
| `QrCard` | `data object` | — | QR | no | fade |
| `ProfileEdit` | `data object` | — | Settings sub | no | fade |
| `UsernameEdit` | `data object` | — | Settings sub | no | fade |
| `PasswordEdit` | `data object` | — | Settings sub | no | fade |
| `EmailEdit` | `data object` | — | Settings sub | no | fade |
| `PhoneEdit` | `data object` | — | Settings sub | no | fade |
| `StoryViewer` | `data class` | `authorId`, `startIndex = 0` | Modal | yes | slide‑up |
| `AddStory` | `data object` | — | Modal | yes | slide‑up |
| `SendBox` | `data class` | `toUserId?`, `replyToPostId?` | Modal | yes | slide‑up |
| `Conversation` | `data class` | `userId`, `username?` | Modal | yes | slide‑up |
| `Reply` | `data class` | `targetId` | Modal | yes | slide‑up |
| `Music` | `data object` | — | Modal | yes | slide‑up |
| `Movies` | `data object` | — | Modal | yes | slide‑up |
| `BoardDrawing` | `data object` | — | Modal | yes | slide‑up |
| `Browser` | `data class` | `url` | Modal | yes | slide‑up |
| `Report` | `data class` | `targetId` | Modal | yes | slide‑up |
| `Premium` | `data object` | — | Modal | yes | slide‑up |
| `Coder` | `data object` | — | Modal | yes | slide‑up |
| `PlayerFullScreen` | `data object` | — | Modal | yes | slide‑up |

`SendBox`, `Conversation`, and `Reply` all push the same `SendBoxRoot` composable: there is no chat‑thread viewer (RN parity — an inbox row opens the composer for that recipient). `Conversation` is retained for back‑compat.

#### entryProvider, scene strategies, and decorators

`SignedInShell` builds the `NavDisplay` with one `entry<T> { render(it) }` per route inside `entryProvider { … }`. Modal routes attach per‑entry transition metadata: `entry<SendBox>(metadata = modalEnterTransition) { render(it) }`. Signed‑out routes get empty `entry<T> { }` blocks because they never enter this stack. A shared `render: @Composable (OnvoRoute) -> Unit` lambda wraps every entry in `CompositionLocalProvider(LocalMentionNavigator provides mentionNavigator)` and delegates to `RenderRoute`, the single exhaustive `when (route: OnvoRoute)` that wires each destination to its feature `*Root` composable and threads `push`/`pop`/`onOpenDrawer`/`currentUserAvatar`/`storiesViewModel`/`musicPlayerViewModel`.

**No scene strategies are used.** This is a single‑pane app — there is no `ListDetailSceneStrategy`, `DialogSceneStrategy`, or `BottomSheetSceneStrategy`. Modal/sheet presentation is reproduced purely with transition metadata plus the swipe‑back modifier, not via `Scene`/`SceneStrategy`.

`NavDisplay` carries two per‑entry decorators, **order significant (outer → inner)**:

```kotlin
entryDecorators = listOf(
    rememberSaveableStateHolderNavEntryDecorator(),   // outer: per-entry rememberSaveable state
    rememberViewModelStoreNavEntryDecorator(),        // inner: per-entry ViewModelStore
)
```

The `ViewModelStore` decorator scopes each screen's `ViewModel` to its back‑stack entry — replacing a former process‑global store — and clears it only on a real pop. Because inactive tabs remain in the flattened back stack, a tab's ViewModels survive switching away and back.

#### How ViewModels are scoped to entries

Per‑screen ViewModels are obtained inside their `*Root` composable via `koinViewModel()`, scoped by the inner decorator to that entry. Two ViewModels are deliberately **shell‑scoped** — obtained in `SignedInShell` *above* the per‑entry decorator (an app‑global owner) so two surfaces resolve the same instance:

- `MusicPlayerViewModel` — shared by the persistent `MiniPlayerBar` (composed *outside* `NavDisplay`) and the `PlayerFullScreen` (`MusicPlayerRoot`) entry, so now‑playing state (saved flag, queue tab) does not diverge.
- `StoriesViewModel` — shared by the Home stories strip and `StoryViewerHost`, so tapping a ring opens *that* author against the already‑loaded feed instead of re‑fetching a reordered, viewed‑excluded feed.

#### Transitions and back handling

The global `transitionSpec` and `popTransitionSpec` are both a 180 ms fade in/out. Modal routes additionally attach `modalEnterTransition` — `slideInVertically(tween(280)) { it } togetherWith fadeOut(tween(200))` — reproducing RN's `slide_from_bottom` modal presentation. `isModalRoute(route)` centralizes the modal set (`Conversation`, `Reply`, `SendBox`, `StoryViewer`, `AddStory`, `PlayerFullScreen`, `Premium`, `Coder`, `Browser`, `BoardDrawing`, `Music`, `Movies`, `Report`) and drives the slide‑up transition, swipe‑back enablement, and mini‑player hiding.

Back handling is layered:

1. **`NavDisplay.onBack`** owns all in‑app back over the flattened stack — pop within the active tab, then fall through previously‑visited tabs, exiting only when one tab root remains. `onSystemBack` closes an open drawer first, otherwise calls `removeLast()`. NavDisplay disables its own handler at `backStack.size == 1`.
2. **`rememberSwipeBackModifier`** is applied to the `NavDisplay` container *only on modal routes*. It uses `Modifier.draggable(Orientation.Horizontal)` and pops after 100 dp of cumulative rightward drag (single pop per gesture via a latch to `-Float.MAX_VALUE`). Effectively a no‑op on Desktop (trackpad/mouse only; no touch).
3. **`PlatformBackHandler`** (`expect`/`actual`) fills the single size‑1 gap NavDisplay can't reach: closing an open drawer while at the root. It is enabled only when `drawerState.isOpen && topLevel.backStack.size <= 1`.

| `PlatformBackHandler` target | Actual |
|---|---|
| `androidMain` | `androidx.activity.compose.BackHandler` (system back / predictive‑back gesture) |
| `iosMain` | no‑op (iOS uses the swipe‑back gesture) |
| `desktopMain` | no‑op (Desktop has no system back affordance) |

#### Shell chrome — drawer, bottom bar, mini‑player

`SignedInShell` composes a Material3 `ModalNavigationDrawer` (`LeftMenu`) at `fillMaxWidth(0.8f)`, scrim `Color(0xBF191919)`, container `OnvoTheme.colors.background`. Drawer rows in RN order: Profile, Plus (premium‑tinted), Bookmarks, Settings, Privacy Policy, Support, plus an Airwave footer ("Coming soon" dialog) and a user‑info footer with a logout `IconButton` (confirm `AlertDialog`). Privacy Policy / Support / terms open the in‑app `Browser` route.

The bottom `NavigationBar` is shown only when `topLevel.activeStackDepth == 1` (a tab root with nothing pushed); any pushed detail or modal deepens the active sub‑stack and hides it. It renders the five `BottomTab` entries (`HomeTab`→`Home`, `DiscoveryTab`→`Discovery`, `MessagesTab`→`Messages`, `NotificationsTab`→`Notifications`, `SearchTab`→`Search`) with a frosted backdrop (a 25 dp‑blurred `Box` at `background.copy(alpha = 0.5f)` behind a translucent bar), transparent selection indicator, and red `Badge`s for message/notification counts. Re‑tap behaviors mirror RN's `menuBar.jsx`: re‑tapping Home emits a tick through `LocalHomeTabReselect` (a `MutableSharedFlow<Unit>(extraBufferCapacity = 1)`, replay‑0, so a recomposed `HomeRoot` is not replayed a stale scroll‑to‑top); tapping Messages/Notifications clears a local `showBadge` flag (a `mutableStateMapOf`) until the next backend count refresh re‑enables it via a `LaunchedEffect` keyed to `currentUser.counts`. The `MiniPlayerBar` is composed *outside* `NavDisplay`, persists across pushed non‑modal screens, hides on modal/immersive routes (`!isModalRoute`), and self‑hides when nothing is playing.

**Adding a destination** requires touching four points: (1) add the route to `Routes.kt`; (2) add `entry<NewRoute> { render(it) }` (with `metadata = modalEnterTransition` if modal) in `SignedInShell`'s `entryProvider`; (3) add the branch to `RenderRoute`; (4) if modal, add it to `isModalRoute()`.

> Note: a private `PlaceholderScreen` helper exists in `OnvoNavHost.kt` but is currently unused.

### Theme system — `OnvoTheme`

`OnvoTheme(themePreference, content)` (`theme/OnvoTheme.kt`) is the design‑system wrapper; the `OnvoTheme` object is the type‑safe accessor read throughout the app (`OnvoTheme.colors.accent`, `OnvoTheme.spacing.lg`, etc.) — preferred over `MaterialTheme`. All token data classes are `@Immutable` for recomposition stability, and each is published through a `staticCompositionLocalOf` plus exposed on the accessor object.

```kotlin
OnvoTheme(themePreference) {
    // provides LocalOnvoColors / Spacing / IconSizes / Elevations / Shapes / Typography
    // then wraps content in MaterialTheme(materialScheme, materialTypography(typography))
}
```

**Dark‑first dual theme.** Dark is the source of truth (RN app is dark‑only); light is derived, both first‑class. The wrapper resolves `ThemePreference` (`me.onvo.domain.settings`): `System → isSystemInDarkTheme()`, `Light → false`, `Dark → true`, then picks `DarkPalette`/`LightPalette` and `materialDarkScheme()`/`materialLightScheme()`. The latter are reduced `darkColorScheme`/`lightColorScheme` builds (primary, onPrimary, secondary = accent, background, surface, onSurface, error, outline) so vanilla Material components are themed.

**Arabic font.** `OnvoTheme` reads `LocalArabicFontFamily` (threaded from `:composeApp` via `Font(Res.font.arabic).toFontFamily()`); when non‑null it rebuilds every `TextStyle` through `OnvoTypography.applyFontFamily(family)` before providing the typography local and passing it to `MaterialTheme`. When null (tests/previews), the base typography renders with the system default.

#### `OnvoColors` — 28 semantic tokens

`@Immutable data class OnvoColors` carries 28 tokens mirrored from RN `utils/colors.js`. The brand accent is `0xFF9C96FF`. Several tokens intentionally share a hex but differ semantically (e.g. `threadLine` vs `outline` both `0xFF2A2A2E`; `openedStory` vs `onSurfaceMuted` both `0xFF555555`) — pick by meaning so re‑theming stays correct.

| Token | Dark | Light | Notes |
|---|---|---|---|
| `background` | `0xFF000000` | `0xFFFFFFFF` | pure black drawer/main bg |
| `surface` | `0xFF151517` | `0xFFF0F0F0` | secondary background |
| `surfaceVariant` | `0xFF1D1D20` | `0xFFF0F0F0` | posts background |
| `surfaceElevated` | `0xFF222222` | `0xFFE0E0E0` | ask button / border |
| `primary` | `0xFFFFFFFF` | `0xFF000000` | RN mainColor |
| `onPrimary` | `0xFF000000` | `0xFFFFFFFF` | |
| `accent` | `0xFF9C96FF` | `0xFF9C96FF` | brand purple |
| `onSurface` | `0xFFFFFFFF` | `0xFF000000` | |
| `onSurfaceVariant` | `0xFF7E7E8A` | `0xFF7E7E8A` | mainSecond |
| `onSurfaceMuted` | `0xFF555555` | `0xFFAAAAAA` | placeholder |
| `border` | `0xFF222222` | `0x33000000` | generic divider |
| `outline` | `0xFF2A2A2E` | `0xFFBFBFC5` | Material outline |
| `error` | `0xFFFF9696` | `0xFFFF9696` | warnText |
| `success` | `0xFF00E676` | `0xFF00E676` | |
| `warning` | `0xFFF4BE75` | `0xFFF4BE75` | repost |
| `verified` | `0xFFFFFFFF` | `0xFF9C96FF` | |
| `premium` | `0xFF9C96FF` | `0xFF9C96FF` | |
| `storyRing` | `0xFF9C96FF` | `0xFF9C96FF` | |
| `link` | `0xFF9C96FF` | `0xFF9C96FF` | |
| `overlay` | `0xBF121212` | `0xBFFFFFFF` | 75% alpha |
| `tap` | `0xFF121212` | `0xFFF0F0F0` | pressed row tint |
| `checkBox` | `0xFF2A2A2E` | `0xFFD8D8DC` | toggle fill |
| `inputBack` | `0xFF151517` | `0x0D000000` | input bg |
| `headerBack` | `0xFF010101` | `0xFFFFFFFF` | off‑black sticky header |
| `openedStory` | `0xFF555555` | `0xFFAAAAAA` | read story ring |
| `threadBorder` | `0x1AFFFFFF` | `0x0D000000` | thread connector border |
| `threadLine` | `0xFF2A2A2E` | `0xFFF0F0F0` | thread connector line |
| `mediumBorder` | `0x33FFFFFF` | `0x33000000` | login inputs / dividers |

#### `OnvoTypography`

`@Immutable data class OnvoTypography` carries the Material slots (`displayLarge`..`labelSmall`) plus RN‑aligned custom styles. Only the Material slots are fed to `MaterialTheme` via `materialTypography()`; the custom styles are read directly through the accessor.

| Style | Size / weight |
|---|---|
| `displayLarge` / `Medium` / `Small` | 32 Bold / 28 Bold / 22 Bold |
| `titleLarge` / `Medium` / `Small` | 20 Bold / 17 SemiBold / 16 SemiBold |
| `bodyLarge` / `Medium` / `Small` | 16 / 14 / 12 Normal |
| `labelLarge` / `Medium` / `Small` | 14 / 12 / 10 Medium |
| `username` | 14 SemiBold |
| `fullName` | 15 SemiBold |
| `postHeaderName` | 15 Bold |
| `timestamp` | 12 Normal |
| `button` | 15 SemiBold |
| `caption` | 11 Normal |

#### Spacing, icon sizes, elevations, shapes

| `OnvoSpacing` | dp | | `OnvoIconSizes` | dp |
|---|---|---|---|---|
| `xxs` / `xs` / `sm` | 2 / 4 / 8 | | `xxs`..`xxl` | 12 / 16 / 20 / 24 / 32 / 40 / 56 |
| `md` / `lg` / `xl` | 12 / 16 / 20 | | `avatarSm` / `Md` / `Lg` / `Xl` | 32 / 40 / 56 / 100 |
| `xxl` / `xxxl` | 24 / 32 | | `chevron` / `social` / `verifiedLg` | 18 / 22 / 28 |
| `huge` / `giant` | 40 / 64 | | `actionCircle` | 45 |
| `xxsHalf` / `rowH` / `pillH` | 10 / 15 / 50 | | `avatarHuge` / `avatarMega` | 100 / 120 |
| `pageHeader` / `pageHeaderShort` | 110 / 55 | | | |

`OnvoElevations`: `none`=0, `low`=2, `medium`=4, `high`=8, `modal`=16 dp.

`OnvoShapes` (`RoundedCornerShape` unless noted): `none`=0, `small`=8, `medium`=12, `large`=16, `extraLarge`=24, `round`=`CircleShape`, `bottomSheet`= top 24/24, `card`=16, `chip`=20, `input`=12 dp.

### Shared / common composables (`me.onvo.ui.common`)

| Composable | Role |
|---|---|
| `PagesHeader` | 90 dp shared header for Discovery/Messages/Notifications/Search and pushed sub‑screens — left slot back chevron (`onBack`) or drawer‑toggle avatar (`onMenuClick`), centered bold title with optional count prefix, `actions` `RowScope`, 0.5 dp `threadBorder` hairline. |
| `ObserveAsEvents` | **Mandated** lifecycle‑aware effect‑flow collector (`repeatOnLifecycle(STARTED)` + `Dispatchers.Main.immediate`). Raw `LaunchedEffect { flow.collect }` is forbidden. |
| `Refreshable` | Cross‑platform refresh — `PullToRefreshBox` on touch, explicit button/spinner on Desktop. `rememberIsDesktop()` via `providePlatformInfo()`. |
| `LinkifiedText` | URL + `@mention` highlighting; URLs open via `LocalUriHandler`, mentions navigate via `onMentionClick` or the ambient `LocalMentionNavigator` (provided once at the shell → `topLevel.add(Profile(username))`). `LINK_REGEX = (https?://\S+)\|(@[A-Za-z0-9_]+)`; mention‑in‑email avoidance is done in code (Kotlin/Native `Regex` lacks lookbehind). |
| `UserRow` | Shared user list row (avatar / name / verified / plus / subtitle / trailing). |
| `VerifiedBadge` | Verified check, PNG via `LocalVerifiedBadge` tinted `colors.verified`, Unicode `✓` fallback, 18 dp default. |
| `SkeletonRow` (`SkeletonBlock` / `PostSkeletonRow` / `UserSkeletonRow`) | Shimmer loaders sharing one `InfiniteTransition` via `LocalSkeletonShimmer` (0.4→1, 900 ms reverse) to avoid ~30 concurrent tickers. |
| `PageLoader` | Centered full‑screen `CircularProgressIndicator`. |
| `ComingSoon` | Centered placeholder empty state. |
| `SponsoredRow` | Inline ad placeholder. |
| `UiTextResolver` | Non‑composable `UiText.resolve()` — scaffolding humanizer (keys are humanized, e.g. `login_button_label → "login button label"`, pending real string wiring). |
| `RelativeTime` | `relativeTime(Instant)` → compact `Just now / 5m / 2h / 3d / 12w` string. |
| `Rtl` | `isRtlText()` / `textAlignForContent()` — Arabic codepoint detection → `TextAlign.Right`. |
| `CoverBlur` | `expect rememberCoverBlur()` + `CoverBlur(...)` profile‑cover blur — Android uses a Coil RenderScript `BlurTransformation(radius=25, sampling=5)` (`useModifierBlur=false`); iOS/Desktop use `Modifier.blur` with `samplingSize=100` downsample. |

> Note: `SponsoredRow.kt` contains a stray duplicate `fun UiText.resolvse()` (typo) that duplicates `UiTextResolver.kt`'s canonical `UiText.resolve()` — an accidental copy‑paste leftover.

### Coil 3 image loading

`ConfigureOnvoImageLoader()` (`image/OnvoImageLoader.kt`) registers the app‑wide singleton `ImageLoader` via `setSingletonImageLoaderFactory`. It is called once at the composition root in `:composeApp`'s `App` before any `AsyncImage` composes. Coil 3 ships **no** `DiskCache` by default on any platform (unlike Coil 2.x on Android), so without this every avatar/post/story/cover would be re‑fetched on each cold start. The factory builds an `ImageLoader` with `crossfade(true)` plus a 64 MB (`64L * 1024 * 1024`) `DiskCache` rooted at `imageCacheDirPath(context)`; the in‑memory cache and the auto‑discovered `coil-network-ktor3` fetcher are unchanged. `AsyncImage` is used directly throughout (`UserRow`, `PagesHeader`, drawer footer, etc.).

| `imageCacheDirPath` target | Directory |
|---|---|
| `androidMain` | `context.cacheDir/onvo_image_cache` |
| `iosMain` | `NSCachesDirectory/onvo_image_cache` |
| `desktopMain` | `java.io.tmpdir/onvo_image_cache` |

### Dependencies

The module applies the `onvo.kmp.compose.android.library` convention plugin plus `kotlinSerialization` (applied but routes are **not** serialized), with `compose.resources` `packageOfResClass = me.onvo.ui.resources`, `publicResClass = false`. Key libraries: Navigation 3 (`androidx.navigation3` runtime 1.1.1 + the JetBrains CMP `navigation3-ui` fork 1.1.1 for `NavDisplay`), AndroidX lifecycle 2.10.0 (including `lifecycle-viewmodel-navigation3` for `rememberViewModelStoreNavEntryDecorator`), Coil 3 (`io.coil-kt.coil3` 3.4.0: `coil-compose` + `coil-network-ktor3`), Koin (`koin-compose`, `koin-compose-viewmodel`, `koin-compose-viewmodel-navigation`), qrose 1.0.1, compose‑webview‑multiplatform 2.0.3, and kermit 2.0.8. `androidMain` additionally pulls `androidx.activity.compose` (`BackHandler`) and Android RenderScript (`BlurTransformation`).

Navigation logic is covered by `commonTest`: `TopLevelBackStackTest` (back‑stack + `activeStackDepth` behavior) and `RoutesTest` (route construction/push/pop, including the `Followers` `NoClassDefFoundError` regression guard). There are no theme or common‑composable tests in this module.


## Screen Catalog

Every user-facing screen lives in `me.onvo.ui.feature.<area>` in the `:ui` module's `commonMain`
source set. The catalog below enumerates all of them across the thirteen feature areas
(`auth`, `home`, `profile`, `search`, `notifications`, `generic`, `messages`, `music`, `stories`,
`qr`, `settings`, `extras`, `misc`). The `:ui` module never depends on `:data` — every screen
reaches the backend through `:domain` repository interfaces resolved via Koin, and binds its MVI
ViewModel from the sibling `:presentation` module.

### The Root / Screen split convention

ONVO screens follow a strict two-composable convention:

| Composable | Visibility | Responsibility |
|---|---|---|
| `XxxRoot` | public | The wiring shell. Binds the ViewModel with `koinViewModel()`, collects `state` via `collectAsStateWithLifecycle()`, routes one-shot `XxxContract.Effect`s through `me.onvo.ui.common.ObserveAsEvents` (a raw `LaunchedEffect { collect }` is forbidden), translates each Effect into a **navigation callback lambda** supplied by the nav host, and injects platform services/repositories with `koinInject()`. |
| `XxxScreen` / private body | private | The stateless renderer. Takes `(state, onIntent)` (plus typed callbacks), draws the UI, and forwards user gestures as `onIntent(XxxContract.Intent.*)`. Holds no business logic and never touches a `NavController`. |

```mermaid
flowchart LR
  NavHost -- "callback lambdas\n(onPostClicked, onBack…)" --> Root
  Root -- "koinViewModel()" --> VM[Presentation ViewModel]
  Root -- "ObserveAsEvents(effect)" --> VM
  VM -- "Effect.*" --> Root
  Root -- "maps Effect → callback" --> NavHost
  Root -- "state + onIntent" --> Screen[private XxxScreen]
  Screen -- "onIntent(Intent.*)" --> VM
```

Three deviations from the pure split exist and are intentional:

- **Collapsed Root** — simpler screens render their body directly inside the `Root` rather than
  extracting a separate `XxxScreen` (most of the catalog below).
- **No-ViewModel screens** — stateless utility screens inject repositories + `AppCoroutineScope`
  directly with `koinInject()` and hold local `remember`/`rememberSaveable` Compose state instead
  of binding a presentation ViewModel. These are the settings sub-screens, `AddStoryRoot`,
  `DrawingBoardRoot`, `QrCardRoot`, the WebView extras, and `MusicSearchRoot`. Long-running writes
  that must survive dismissal are launched on `AppCoroutineScope.scope`.
- **Shared ViewModels** — `StoriesViewModel` is shared by Home, the story viewer host, and
  AddStory; `MusicPlayerViewModel` is shared by the mini-player and the full player (obtained
  above the Nav3 per-entry decorator so both surfaces see one instance).

Every composable carries KDoc citing its `onvo-react-native` parity source path and the audit task
id, documenting any intentional deviation.

### Complete screen catalog

| Feature area | Screen composable | What it does | Bound ViewModel |
|---|---|---|---|
| **Auth** | `LoginRoot` + `LoginIdentifierScreen` | Step 1 of login: identifier entry over a video-frame backdrop with the ONVO wordmark and Google/Apple/X OAuth pills. Effects: `NavigateToHome/Signup/ForgotPassword/Password(candidate)/ShowError/Haptic`. | `LoginViewModel` |
| **Auth** | `LoginPasswordRoot` | Step 2 of login: avatar/name preview of the resolved `LoginCandidate` + `PasswordPillInput` (eye toggle) + Sign in. Args: `candidateId/username/fullname/avatarUrl/emailOrPhone`. | `LoginViewModel` (same instance, `PasswordSubmitClicked`) |
| **Auth** | `SignupRoot` | Account creation: four pill fields (email / name / password / confirm). | `SignupViewModel` |
| **Auth** | `ResetPasswordRoot` | Four-step forgot-password wizard (`RequestIdentifier → SubmitCode → ChangePassword → Done`) with a 6-digit centered `ResetCodeInput` pill. | `ResetPasswordViewModel` |
| **Home / Feed** | `HomeRoot` + `HomeScreen` | Main timeline: `LazyColumn` with a `StoriesStrip` header, `PostThreadColumn` rows, a `SponsoredRow` every 5 posts, a hide-on-scroll `HomeHeader`, pull-to-refresh, infinite scroll, `RepostMenuSheet` + `PostInteractionsSheet`. Tap-to-top via `LocalHomeTabReselect`. | `HomeViewModel` + `StoriesViewModel` |
| **Discovery** (`generic`) | `DiscoveryRoot` | Category-tabbed explore feed (`PostCategory.entries` tabs over a shared `TabBarRow`). Repost toggles directly (no menu). | `DiscoveryViewModel` |
| **Profile** | `ProfileRoot` | Self-and-other profile: collapsing blurred-cover → app-bar with a docking avatar (scroll-driven `graphicsLayer`), header body (name/bio/counters/`SocialLinksRow`/`ProfileActionRow`), `Threads/Collections/Posts` `ProfileTabRow`, threads feed, message FAB, `ProfileMoreSheet`. Collections/Posts tabs are `ComingSoon` placeholders. | `ProfileViewModel` |
| **Search** | `SearchRoot` + `SearchScreen` | User search: centered `SearchPillInput` (magnifier) + a `UserList` of `UserRow`s with bio subtitles and `SearchFollowButton`; keyboard-dismiss on tap. Intents `QueryChanged/UserClicked/FollowToggled`; effect `NavigateToProfile`. | `SearchViewModel` |
| **Notifications** | `NotificationsRoot` | Flat chronological list of `NotificationItem` rows with a rich empty state; pull-to-refresh. Only `PostReply` + `NewFollower` kinds render (RN parity). Effects `NavigateToPost/Profile/Conversation`. | `NotificationsViewModel` |
| **Messages** (`generic`) | `MessagesRoot` | Inbox surface with `Inbox/Archive/Sent` tabs (`InboxTab.entries`), an `InboxMessageCard` list, an `InboxPromo` header (Inbox tab only), and a `ShareProfileTag` empty state. **No chat-thread screen** — a row tap opens the `SendBox` composer (matches RN). | `MessagesViewModel` |
| **Stories** (`generic`) | `StoriesRoot` | Simple story-ring list. | `StoriesViewModel` |
| **Premium** (`generic`) | `PremiumRoot` | Benefits, subscription status and a refresh button. Purchases happen on the web or through the native iOS app. |
| **Report** (`generic`) | `ReportRoot` | Report form: four-category radio (`ReportCategory` Violence/Spam/Inappropriate/Other) + a 500-char reason field. | `ReportViewModel` |
| **Thread** (`misc`) | `PostDetailsRoot` | Thread screen: renders `thread.previous/root/replies` as `ThreadPostRow`s with a left connector line + a `ReplyBar`; hosts `MorePostActionsSheet`, `RepostMenuSheet`, `PostInteractionsSheet`. Injects `ShareSheet`, `Clipboard`, `BlockingRepository`, `AppCoroutineScope`. | `PostDetailsViewModel` |
| **Bookmarks** (`misc`) | `BookmarksRoot` | List of bookmarked posts rendered via `PostContentRender`; effect `NavigateToPost`. | `BookmarksViewModel` |
| **Followers** (`misc`) | `FollowersRoot` | Followers/Following `HorizontalPager` (initial page from `showFollowing`) with `UserRow` lists. Intents `TabChanged/LoadMore/UserClicked`. | `FollowersViewModel` |
| **QR / Identity** (`misc`) | `QrIdentityRoot` | "Account Control" teaser hub: backdrop + 120 dp avatar (→ `QrCardRoot`) + four `ComingSoonCard`s + a Notify-me CTA (`NotifyClicked → /v2/notify`; `Notified/Error` effects). `LocalQrHubIcons`. | `QrIdentityViewModel` |
| **Music** (`misc`) | `MusicPlayerRoot` + `PlayerBackdrop`/`PlayerArtwork`/`MusicCircleButton` | Full-screen player: blurred-artwork backdrop, WAVE badge, transparent 72 dp play (▶ / ■ STOP-while-playing per RN), `scaleY=1.75` Slider seek, shuffle (rendered disabled)/save/queue row, drag-to-dismiss past 120 dp, `QueueMenuSheet`. Intents `PlayPauseToggled/Previous/Next/SeekTo/SaveToggled/TabChanged/TrackPicked/DismissPlayer`. | `MusicPlayerViewModel` |
| **Compose / DM** (`misc`) | `SendBoxRoot` + `AttachIcon` | **Tri-modal composer** keyed by args: `toUserId != null` → DM ("Send"), `replyToPostId != null` → reply, both `null` → public post ("Post"). 1000-char cap, anonymous toggle, attach Code/Image/Draw. Lazily fetches recipient + quoted post. Intents `TextChanged/MediaSelected/MediaCleared/AnonymousToggled/SubmitDirectMessage/SubmitPostReply/SubmitPublicPost`. | `SendBoxViewModel` |
| **Stories** (`stories`) | `StoryViewerHost` | Multi-author `HorizontalPager` over `StoryGroup`s (own story synthesized first), with in-viewer load-more, auto-advance across authors, and self-detection. | `StoriesViewModel` |
| **Stories** (`stories`) | `StoryViewerRoot` | Single-author player: 5 s progress ticker (gated on image-load + active page), prev/next tap zones, press-hold pause, vertical-drag-to-dismiss, `StoriesHeader`, like heart (others) vs `SelfStoryFooter` views (self), overflow menu, `StoryViewersSheet`. | `StoriesViewModel` (via host) |
| **Stories** (`stories`) | `AddStoryRoot` | Story creation: `MediaPickerStep` (Camera/Library cards) → full-screen picked media + Add Story pill, app-scoped `createStory` upload with `LinearProgressIndicator`. No VM — injects `StoriesRepository/UserRepository/ImagePicker/AppCoroutineScope`; `onStoryCreated(Story)` feeds the shared `StoriesViewModel`. | — (no ViewModel) |
| **QR** (`qr`) | `QrCardRoot` | Public-profile QR card: a real scannable QR via `qrose` `rememberQrCodePainter("https://onvo.me/$username")`, avatar bubble, a What's-coming list, and a Download CTA (`renderToPngBytes` → `GallerySaver`). No VM — injects `UserRepository` + `GallerySaver`. | — (no ViewModel) |
| **Settings** | `SettingsRoot` | Settings hub: seven `SettingRow` nav rows (Profile / Account / Safety / Inbox / Notifications / Timeline (unavailable) / Language+Themes) plus an in-app theme picker `AlertDialog` (System/Light/Dark via `ThemeRepository`). `LocalSettingsIcons`. Effects `NavigateToProfileEdit/Account/Safety/InboxRules/NotificationPrefs`. | `SettingsViewModel` |
| **Settings** | `YourAccountRoot` (+ `DeactivateDeleteSheet`) | Account management sub-screen with deactivate/delete sheet. | — (no ViewModel) |
| **Settings** | `SafetyRoot` (+ `ToggleRow` / `BlockedAccountsSheet`) | Safety toggles + blocked-accounts management. | — (no ViewModel) |
| **Settings** | `InboxRulesRoot` | DM inbox rule preferences. | — (no ViewModel) |
| **Settings** | `NotificationPrefsRoot` | Per-channel notification preference toggles. | — (no ViewModel) |
| **Settings** | `ProfileEditRoot` (+ `SocialKindDropdown`) | Edit avatar / name / nickname / bio / social links. | — (no ViewModel) |
| **Settings** | `UsernameEditRoot` | Username editor with 500 ms debounced availability checks. | — (no ViewModel) |
| **Settings** | `PasswordEditRoot` (+ `PasswordField`) | Password change; adds a current-password field beyond RN parity (onvo-api requires it). | — (no ViewModel) |
| **Settings** | `EmailEditRoot` | Single email pill field + Change (`user.updateEmail`). | — (no ViewModel) |
| **Settings** | `PhoneEditRoot` | Single phone pill field + Change (`user.updatePhone`). | — (no ViewModel) |
| **Extras** | `BrowserRoot` | In-app WebView (`compose-webview-multiplatform`) for an arbitrary URL, with `PagesHeader` + a loading bar. | — (no ViewModel) |
| **Extras** | `CoderRoot` | WebView at `https://onvo.me/axios/` + an 18-symbol `SymbolBar` that injects via `navigator.evaluateJavaScript(addText('..'))`. | — (no ViewModel) |
| **Extras** | `MoviesRoot` | WebView at `https://tv.onvo.me/` + header + loading bar (`postMessage` bridge TODO). | — (no ViewModel) |
| **Extras** | `MusicSearchRoot` | "Send Music" modal: a 200 ms-debounced search over `MusicMetadataProvider`, a `SearchResultRow` list, `ExplorePlaceholder`. Returns a `TrackPreview` via `onTrackPicked`. | — (no ViewModel) |
| **Extras** | `DrawingBoardRoot` | Drawing canvas: a 6-button `BoardHeader`, a `Canvas` with quadratic-Bézier smoothing + grid, a 20-color palette, 7 brush sizes, pen/eraser `ToolsPicker` sheet, app-scoped `DrawingRepository.upload`. Chrome is hardcoded always-light per RN. | — (no ViewModel) |

> **File-layout note:** `misc/MiscRoots.kt` is the single largest feature file (~1.8 k lines) and
> bundles six unrelated screens — `PostDetailsRoot`, `BookmarksRoot`, `FollowersRoot`,
> `QrIdentityRoot`, `MusicPlayerRoot`, and `SendBoxRoot` — plus their private helpers, mirroring the
> bundling in `presentation/.../feature/misc/MiscViewModels.kt`. It is the one place the
> one-screen-per-file convention is intentionally broken.

### Shared feed building blocks

Three feature areas (Home, Discovery, Profile threads) and the Thread/Bookmarks/Inbox surfaces
reuse one set of feed composables rather than re-implementing rows:

| Composable | Role |
|---|---|
| `PostThreadColumn` | A feed row: root post + inline replies joined by a left thread-connector line drawn with `Modifier.drawBehind`. Composes `PostHeader` + `PostContentRender` + `PostFooter` + `RepostContextStack`. |
| `PostContentRender` | The content dispatcher — switches on the `PostContent` sealed type (`Text/Media/Music/Drawing/Code/Repost/Movie`) and renders a media carousel, a `TrackCard`, a drawing card, a code block, a quote block, or a `MovieCard`. An `includeCaption` flag de-duplicates the caption inside inbox cards. |
| `PostHeader` | 44 dp avatar + inline name / verified badge / `@handle` / time + an overflow ⋯ dropdown (Report/Mute/Copy link). Anonymous posts render "ONVO Guest" / "@anon_user" and are not tappable. |
| `PostFooter` | reply / like / repost / share / bookmark row (icons from `LocalPostFooterIcons`) with a like scale-pop animation and RN-literal tints (`LIKED_TINT #E0245E`, `REPOSTED_TINT #FEBB68`, bookmarked). |
| `MovieCard` | Backdrop with 85 % overlay, 60×90 poster, title, TMDB rating row, runtime/episodes, synopsis + a View pill. |

### Notable component groups

- **Music player UI (split surface).** The player is two composables sharing **one**
  `MusicPlayerViewModel` (resolved above the Nav3 per-entry decorator): the always-mounted
  `MiniPlayerBar` (1 dp progress strip, 45 dp poster, play-pause/close; auto-hides when
  `nowPlaying == null`; uses `derivedStateOf` to keep the ~4 Hz position tick from recomposing the
  shell) and the full-screen `MusicPlayerRoot`. The expanded player's `QueueMenuSheet` hosts
  `UP NEXT / RELATED / LYRICS` pill tabs (`MusicPlayerContract.Tab`) backed by `QueueTab`,
  `RelatedTab`, and `LyricsTab`, all rendering `SongItem` rows (50 dp poster, tap-to-play).

- **Stories viewer.** `StoryViewerHost` pages across authors; each page is a `StoryViewerRoot`
  with a 5 s ticker, gesture controls (tap zones, press-hold pause, drag-to-dismiss), and a self
  vs. other footer. `StoryViewersSheet` shows the own-story viewer list with delete confirmation.
  `AddStoryRoot` handles creation. The home `StoriesStrip` (55 dp rings, purple = unviewed) and all
  viewer surfaces share `StoriesViewModel`.

- **QR (qrose).** `QrCardRoot` produces a real, scannable code via
  `io.github.alexzhirkevich.qrose.rememberQrCodePainter` over `https://onvo.me/$username`. The
  Download path renders the painter off-screen to a 1024 px PNG in `QrImageEncode.renderToPngBytes`
  (backed by `expect ImageBitmap.toPngBytes()` per platform) and saves via the `GallerySaver`
  platform bridge. This is distinct from the `QrIdentityRoot` "Account Control" teaser hub.

- **Messaging UI.** There is no chat-thread viewer. `InboxMessageCard` renders a DM (avatar +
  name/`@handle` + `LinkifiedText` body + inline media via `PostContentRender(includeCaption=false)`
  + a `QuotedMessagePreview` + a Reply action + time). `ShareProfileTag` is the empty state and
  `InboxPromo` is a 3-variant gradient banner. Tapping a row opens `SendBoxRoot` in DM mode.

- **Bottom-sheet overlays.** `MorePostActionsSheet`, `RepostMenuSheet`, `PostInteractionsSheet`
  (tabbed Likes/Reposts user lists, self-contained with its own repository injection),
  `ProfileMoreSheet`, `StoryViewersSheet`, `DeactivateDeleteSheet`, and `BlockedAccountsSheet` are
  the Material 3 `ModalBottomSheet` overlays shared across the feature areas.


## Cross-Cutting Concerns & End-to-End Flows

The preceding sections described each module in isolation. This section ties them together: how dependencies are assembled (Koin), how a failure propagates from a socket error to a user-visible string (the error pipeline), and where side-effects cross out of the platform-free presentation layer into the UI shell (the navigation/effect boundary). It closes with two fully-traced end-to-end flows — **Login** and **Feed load** — that touch every layer, and a checklist for adding a new feature without violating the layering rules.

### The Koin DI graph

`:composeApp` is the **sole assembly point** in the project. No other module declares a Koin module; `:data` and `:platform` expose constructors and `expect class …Factory`, and `:composeApp` is the only place that binds an implementation to a `:domain` interface or calls `Factory().create()`. The entire graph lives in one file — `composeApp/src/commonMain/kotlin/me/onvo/composeApp/di/AppModules.kt` — as five `module { }` blocks aggregated by `fun appModules(): List<Module>`, which each platform's `startKoin` consumes.

```mermaid
graph TD
    subgraph composeApp["composeApp/di/AppModules.kt — appModules()"]
        CORE["coreModule<br/>AppLogger, DispatcherProvider,<br/>AppCoroutineScope, CrashReporter, FeatureFlagProvider"]
        PLAT["platformModule<br/>SecureStorage, AudioPlayer,<br/>WebOAuthLauncher, PushTokenProvider, Haptics, …"]
        DATA["dataModule<br/>HttpClient, KvStore, all *RepositoryImpl,<br/>PostInteractionStore, BaseUrlProvider"]
        DOMAIN["domainModule<br/>7 auth use cases (factory)"]
        PRES["presentationModule<br/>19 ViewModels (viewModel)"]
    end
    CORE --> DATA
    CORE --> PLAT
    PLAT --> DATA
    DATA --> DOMAIN
    DOMAIN --> PRES
    DATA --> PRES
    CORE --> PRES
```

#### What each module provides, and the scope it uses

| Koin module | Provides (interface ← impl) | Koin scope | Notes |
|---|---|---|---|
| `coreModule` | `AppLogger` ← `KermitAppLogger`; `DispatcherProvider` ← `DefaultDispatcherProvider`; `AppCoroutineScope`; `CrashReporter` ← `NoOpCrashReporter`; `FeatureFlagProvider` ← `StaticFeatureFlagProvider` | `single` | `CrashReporter` is `createdAtStart = true` and calls `CrashReporting.install(it)` so dependency-free code (`Throwable.toAppError()`) can report non-fatals through a process-wide handle. `AppCoroutineScope` wraps `SupervisorJob() + dispatchers.default` for nav-surviving work launched from composables that own no ViewModel. |
| `platformModule` | `SecureStorage`, `AudioPlayer`, `VideoPlayer`, `WebOAuthLauncher`, `AppleSignInLauncher`, `AdProvider`, `PushTokenProvider`/`PushHandler`, `LocalFileReader`, `DeviceFingerprintProvider`, `DatabaseFilePathProvider`, `ActivityProvider`, `Haptics`/`Clipboard`/`ShareSheet`/`ImagePicker`/`BiometricAuth`/`DeepLinkHandler`/`GallerySaver` | `single` | Every binding is `XxxFactory().create()` — the `expect class` factory resolves to its `actual` per target. These are the only bindings that vary by platform. |
| `dataModule` | `BaseUrlProvider`, `KvStore`, `DeviceFingerprintGenerator`, `HttpClient` (via `ApiClientFactory`), `PasswordHasher` ← `Md5PasswordHasher`, all 16 repository impls, `MusicMetadataProvider` ← `YouTubeMusicMetadataProvider`, `PostInteractionStore` | `single` | The `HttpClient` is a single built lazily from `ApiClientFactory`. Repos that own an app-lifetime coroutine scope register `onClose { it.shutdown() }`: `AuthRepository`, `MusicRepository` (`LocalAudioMusicRepository`). |
| `domainModule` | `LoginUseCase`, `SignupUseCase`, `LogoutUseCase`, `IsUserRegisteredUseCase`, `RequestPasswordResetUseCase`, `SubmitResetCodeUseCase`, `ChangePasswordUseCase` | `factory` | Use cases exist **only** for auth; every other feature injects repositories directly. Stateless one-method wrappers, hence `factory`. |
| `presentationModule` | All 19 ViewModels (`LoginViewModel`, `HomeViewModel`, `ProfileViewModel`, …) | `viewModel` | Resolved in `:ui` via `koinViewModel()`. Per-entry `ViewModelStore` scoping is provided by the Nav3 `rememberViewModelStoreNavEntryDecorator()`, not by Koin — Koin only constructs the instance. |

#### Scope semantics that matter

- **`single`** = one instance for the whole app (the Koin root scope). This is correct for the `HttpClient`, every repository, and `PostInteractionStore` — the last must be a singleton because it is the cross-screen source of truth for post engagement (Home, Profile, PostDetails, Discovery, Bookmarks all observe the same `posts` `StateFlow`).
- **`factory`** = a fresh instance per resolution — used for the auth use cases, which hold no state.
- **`viewModel`** = Koin builds a new ViewModel and hands it an injected `SavedStateHandle`; the *lifetime* of that instance is owned by the Nav3 back-stack entry's `ViewModelStore`, so it survives tab switches and is cleared on a real pop.
- **`onClose`** = Koin teardown hook. Three repositories own a `CoroutineScope` (session validator, media/playback, premium-state mirror) and cancel it here (M5) so the process scope does not leak.

**Shared session caches are wired by hand.** `AuthRepositoryImpl` is constructed with `sessionCaches = listOf(get<PostInteractionStore>(), get<UserRepository>() as SessionScopedCache)`. On logout, `AuthRepository.logout()` iterates that list and calls `clearSession()` on each, so the next account starts with no inherited engagement cache or current-user snapshot. This is the DI-level half of the account-switch safety story (the UI-level half — `key(userId)` rebuilding `SignedInShell` — is in the `:ui` section).

### Error-handling flow: `Throwable` → `AppError` → `AppResult` → `UiText` → UI

Errors never cross a module boundary as exceptions. The pipeline has four hops, each owned by exactly one layer:

```mermaid
graph LR
    A["Ktor throws / non-2xx<br/>(:data)"] -->|"toAppError()<br/>toAppErrorOrNull(body)"| B["AppError<br/>(:core sealed type)"]
    B -->|"AppResult.failure(error)"| C["AppResult&lt;T, AppError&gt;<br/>(:domain contract)"]
    C -->|"onFailure { … }"| D["UiText<br/>(Resource key / DynamicString)"]
    D -->|"Effect.ShowError(UiText)<br/>or State.error: UiText?"| E["resolve() → String<br/>(:ui render)"]
```

1. **Raw failure → `AppError` (in `:data`).** Every repository method wraps its body in `try { … } catch (t: Throwable) { AppResult.failure(t.toAppError()) }`. `Throwable.toAppError()` (`data/http/HttpErrorMapper.kt`) first **rethrows `CancellationException`** (so a cancelled VM scope does not surface a spurious `Network.Unknown`), then maps `ConnectTimeoutException`/`SocketTimeoutException` → `AppError.Network.Timeout`, `IOException` → `Network.NoConnection`, serialization failures → `Network.Serialization`, and anything else → `Network.Unknown`. The serialization and unknown branches also call `CrashReporting.recordException(...)` (M26) — a contract bug is reported even though it is swallowed into a failure. For non-2xx responses, `HttpResponse.toAppErrorOrNull(body)` classifies by the legacy `error` body key **first** (`wrong_pass` → `Auth.InvalidCredentials`, `session_invalid` → `Auth.SessionExpired`, `suspended`/`banned` → `Auth.AccountLocked`) and only then by status code.

2. **`AppError` is a `:core` sealed hierarchy.** `AppError` (`core/error/AppError.kt`) is the single error vocabulary every layer above `:data` speaks: `Network`, `Local`, `Auth`, `Validation` sub-interfaces plus `NotAvailableOnPlatform` and `Unknown`. Every leaf carries `cause: Throwable?`.

3. **`AppResult<T, AppError>` is the `:domain` contract.** `AppResult` (`core/result/AppResult.kt`) is a `sealed interface` with `Success` / `Failure`; `EmptyResult<E>` aliases `AppResult<Unit, E>`. Repository and use-case signatures return it; the presentation layer consumes it with the `onSuccess` / `onFailure` / `fold` extensions. **No exceptions are thrown across this boundary.**

4. **`AppError` → `UiText` (in `:presentation`).** A ViewModel maps the error to a `UiText` and surfaces it either as a transient `Effect.ShowError(UiText)` or a persistent `State.error: UiText?`. `UiText` (`core/ui/UiText.kt`) has two shapes: `Resource(key, args)` (a localizable Compose Resources key, kept as a `String` so `:core` stays Compose-free) and `DynamicString(value)` (raw server text). Most ViewModels emit fixed `UiText.Resource("error_*")` keys. The one non-trivial mapper is the private `AppError.toUiText()` in `LoginViewModel.kt`, which prefers the verbatim server message (skipping `kotlinx.`/`io.ktor.` technical prefixes — RN parity with `Alert.alert(type, message)`) before falling back to a resource key.

5. **`UiText` → `String` (in `:ui`).** The UI resolves `UiText` at render time. (Note: `UiTextResolver.kt`'s `UiText.resolve()` is currently a scaffolding humanizer — it turns `login_button_label` into "login button label" — pending the populated Compose Resources string table.)

> Hard rule reflected here: `:data` is the only module that ever sees a raw `Throwable` or an HTTP status. `:domain`, `:presentation`, and `:ui` deal exclusively in `AppError` / `AppResult` / `UiText`.

### The navigation / effect boundary

`:presentation` is platform-free and UI-free: a ViewModel **never** navigates, opens a share sheet, fires a haptic, or touches a `NavController`. All of those are modelled as one-shot **Effects** and acted on by the UI. The boundary has a precise shape:

- A ViewModel exposes `val effect: Flow<Effect>` backed by `private val _effect = Channel<Effect>(Channel.BUFFERED)` + `receiveAsFlow()`. Effects are *one-shot* (a buffered channel, not a `StateFlow`) so a navigation does not replay on recomposition or config change.
- The feature `*Root` composable (in `:ui`) binds the VM with `koinViewModel()`, collects `state` with `collectAsStateWithLifecycle()`, and routes `effect` through **`ObserveAsEvents(viewModel.effect) { … }`** — the mandated lifecycle-aware collector (`repeatOnLifecycle(STARTED)` + `Dispatchers.Main.immediate`). A raw `LaunchedEffect { effect.collect { } }` is forbidden because it can drop or double-deliver events across lifecycle transitions.
- Inside that `ObserveAsEvents` lambda, each `Navigate*` effect is translated into a back-stack mutation. For the signed-in shell that is `topLevel.add(route)` / `switchTopLevel(tab)` on the `TopLevelBackStack` rendered by `NavDisplay`; for the signed-out flow it is a write to the local `mutableStateOf<OnvoRoute>` that `SignedOutGraph`'s `when(screen)` reads.

This keeps the entire `:presentation` module testable with no Compose or platform dependency: a test asserts that intent X produces effect Y, never that "the screen navigated."

### End-to-end flow 1 — Login (two-step email/password)

The login screen mirrors the RN two-step flow: step 1 collects an identifier and calls `/v2/auth/check` to resolve a `LoginCandidate`; step 2 collects the password and calls `/v2/auth/login`. Below is the password-submit path (`Intent.PasswordSubmitClicked`).

1. **UI → Intent.** The user types the identifier and taps *Continue*; `LoginRoot` sends `LoginViewModel.onIntent(Intent.ContinueClicked)`. The VM calls `authRepository.lookupIdentifier(identifier)` on `dispatchers.io`; on success it emits `Effect.NavigateToPassword(candidate)`. `SignedOutGraph` swaps its `mutableStateOf<OnvoRoute>` to `LoginPassword(candidateId, …)` and renders `LoginPasswordRoot`.
2. **Intent (step 2).** On the password screen the user taps *Sign in*; the Root sends `onIntent(Intent.PasswordSubmitClicked(candidateId))`.
3. **ViewModel.** `submitPassword()` guards `password.length >= 6`, flips `State.isLoading = true`, and launches in `viewModelScope`.
4. **Use case.** Inside `withContext(dispatchers.io)` it calls `loginUseCase(AuthStrategy.EmailPassword(candidateId, password))`. `LoginUseCase` is a one-method `:domain` wrapper delegating to `AuthRepository.login(strategy)`.
5. **Repository → Ktor → backend.** `AuthRepositoryImpl.login` MD5-hashes the password (`Md5PasswordHasher`, backend-compat), POSTs `/v2/auth/login` via the shared `HttpClient`. The request carries `Authorization: Bearer <BOOTSTRAP_TOKEN>` (the device `/token` JWT — **not** the session, OD-090) and `X-Device-Fingerprint`. The legacy backend returns HTTP 200 even on failure, so the impl reads the body first and classifies via `toAppErrorOrNull(body)` + explicit error-key checks.
6. **Token stored.** On success the impl persists `data.session_id` to `SecureStorage` under `USER_TOKEN` (the client-side "logged-in" gate), updates the `authState` `StateFlow` to `Authenticated(userId, username)`, and returns `AppResult.Success(CurrentUser)`.
7. **State / Effect.** Back in the VM, `.onSuccess { sendEffect(Effect.NavigateToHome) }` (or `.onFailure { sendEffect(Effect.ShowError(error.toUiText())) }`), then `isLoading = false`.
8. **Navigation.** `OnvoNavHost` is collecting `authRepository.authState`; the transition to `Authenticated` causes it to leave `SignedOutGraph` and compose `key(userId) { SignedInShell }`, which starts on the `Home` tab. (The `Effect.NavigateToHome` is the in-screen acknowledgement; the *actual* shell swap is driven by the observed `authState`, which is why account switching is consistent.)

```mermaid
sequenceDiagram
    participant U as User
    participant Root as LoginPasswordRoot (:ui)
    participant VM as LoginViewModel (:presentation)
    participant UC as LoginUseCase (:domain)
    participant Repo as AuthRepositoryImpl (:data)
    participant Ktor as HttpClient
    participant API as api.onvo.me
    participant Store as SecureStorage
    participant Nav as OnvoNavHost (:ui)

    U->>Root: tap "Sign in"
    Root->>VM: onIntent(PasswordSubmitClicked(candidateId))
    VM->>VM: _state.update { isLoading = true }
    VM->>UC: loginUseCase(EmailPassword(id, pw)) [dispatchers.io]
    UC->>Repo: login(strategy)
    Repo->>Repo: Md5 hash password
    Repo->>Ktor: POST /v2/auth/login (Bearer bootstrap + fingerprint)
    Ktor->>API: HTTP request
    API-->>Ktor: 200 { session_id, user … }
    Ktor-->>Repo: AuthResponse
    Repo->>Store: put USER_TOKEN = session_id
    Repo->>Repo: authState = Authenticated(userId)
    Repo-->>UC: AppResult.Success(CurrentUser)
    UC-->>VM: AppResult.Success
    VM->>VM: _state.update { isLoading = false }
    VM-->>Root: Effect.NavigateToHome (via ObserveAsEvents)
    Repo-->>Nav: authState emits Authenticated
    Nav->>Nav: key(userId) { SignedInShell } @ Home
```

### End-to-end flow 2 — Feed load (Home timeline)

The Home tab loads its first page eagerly in the ViewModel's `init`, then renders a keyed `LazyColumn`.

1. **Screen → ViewModel.** When `SignedInShell` first composes the `Home` entry, `HomeRoot` resolves `koinViewModel<HomeViewModel>()`. The VM's `init { loadInitial(); observeInteractions() }` runs at construction — no explicit "load" intent is needed.
2. **ViewModel.** `loadInitial()` flips `State.isLoading = true, error = null` and launches in `viewModelScope`.
3. **Repository → Ktor GET.** Inside `withContext(dispatchers.io)` it calls `feedRepository.fetchTimeline(PageCursor.FirstPage)`. `FeedRepositoryImpl` issues `GET /v2/posts/timeline` (version=2; first page sends no cursor, later pages send the `IdRange` keyset `first_id`/`last_id`/`fs`/`ls`).
4. **DTO.** The response is `{ data: [thread wrappers], query_took_ms }`. Crucially the `data` array is decoded as `List<JsonElement>` and parsed **per element**, so a spliced "suggested" block or an ad row cannot fail the whole page and silently kill load-more.
5. **DTO → domain.** Each entry's `content[0]` (type `post`) becomes the root `Post`; `buildPostContent` dispatches on `media_type` to the right `PostContent` subtype (`Text`/`Media`/`Music`/`Drawing`/`Movie`). The impl returns `AppResult.Success(PagedResult<Post>)`.
6. **State.** `.onSuccess { page -> … }`: the VM sets `lastCursor = page.nextCursor ?: FirstPage`, dedupes with `page.items.distinctBy { it.id }`, **seeds the `PostInteractionStore`** with those posts (`interactions.seed(items)`), and updates state with the `persistentList` of posts + `hasMore` + `isLoading = false`. On failure it sets `State.error: UiText?`.
7. **Cross-screen overlay.** `observeInteractions()` collects `interactions.posts` and overlays the engagement cache onto `state.posts` — but only when the overlay actually changes something (a structural no-op guard prevents unrelated store activity from churning the `StateFlow` and recomposing the list).
8. **LazyColumn.** `HomeRoot` reads `state` via `collectAsStateWithLifecycle()` and renders a `LazyColumn` keyed by `post.id`. Pull-to-refresh is wired through the shared `Refreshable` composable (which sends `Intent.Refresh`); reaching the end sends `Intent.LoadMore`, which re-enters the repository with `lastCursor`. Likes/bookmarks tap → `Intent.LikeToggled` → `interactions.toggleLike(postId)` (optimistic flip owned by the store), which propagates back through step 7 to every feed surface.

```mermaid
sequenceDiagram
    participant Shell as SignedInShell (:ui)
    participant Root as HomeRoot (:ui)
    participant VM as HomeViewModel (:presentation)
    participant Repo as FeedRepositoryImpl (:data)
    participant Ktor as HttpClient
    participant API as api.onvo.me
    participant Store as PostInteractionStore (:domain single)

    Shell->>Root: compose Home entry
    Root->>VM: koinViewModel() → init { }
    VM->>VM: _state.update { isLoading = true }
    VM->>Repo: fetchTimeline(FirstPage) [dispatchers.io]
    Repo->>Ktor: GET /v2/posts/timeline?version=2
    Ktor->>API: HTTP request
    API-->>Ktor: 200 { data: [...], query_took_ms }
    Ktor-->>Repo: List<JsonElement> (per-element decode)
    Repo->>Repo: buildPostContent → Post (domain)
    Repo-->>VM: AppResult.Success(PagedResult<Post>)
    VM->>VM: lastCursor = nextCursor; distinctBy { id }
    VM->>Store: seed(items)
    VM->>VM: _state.update { posts, hasMore, isLoading = false }
    VM-->>Root: state (collectAsStateWithLifecycle)
    Root->>Root: LazyColumn(key = post.id)
    Store-->>VM: posts overlay (observeInteractions, no-op guarded)
```

### Conventions to follow when adding a new feature

Adding a feature touches a predictable set of files in a fixed dependency order. The full table is in `CLAUDE.md` ("to add X, touch these files"); the cross-cutting rules to internalize:

1. **Contract first, in `:presentation`.** Create `<Feature>Contract` nesting `data class State`, `sealed interface Intent`, `sealed interface Effect`. Expose `val state: StateFlow<State>` (`asStateFlow` over a private `MutableStateFlow`) and `val effect: Flow<Effect>` (`receiveAsFlow` over a private `Channel<Effect>(BUFFERED)`). One `fun onIntent(intent)` with an exhaustive `when`. No base class — copy the boilerplate.
2. **Inject `DispatcherProvider`; never reference `Dispatchers` directly.** Wrap every repo/use-case call in `withContext(dispatchers.io)`. Mutate state only via `_state.update { it.copy(...) }`.
3. **Depend only on `:domain` + `:core` from `:presentation`.** No `:data`, no `:platform`. New backend behavior is a method on a `:domain` repository interface, implemented in `:data`, with the path added to `EndpointPaths` (never an inline URL literal).
4. **Model every side-effect as an Effect.** Navigation, share, haptics, clipboard, opening a URL — all `Effect.*`, acted on by the `*Root` composable through `ObserveAsEvents`. The VM never imports a UI or platform type. Surface errors as `Effect.ShowError(UiText)` (transient) or `State.error: UiText?` (persistent), generally `UiText.Resource("error_*")`.
5. **Use cases only for auth.** Every other feature calls its repository directly from the ViewModel. Do not add a one-method use-case wrapper.
6. **Delegate engagement to `PostInteractionStore`.** Never mutate like/bookmark/repost counts in a feature ViewModel — `seed()` fetched posts and `toggle*()` through the shared singleton, then overlay `interactions.posts` onto your list (with the structural no-op guard).
7. **Wire the bindings in `:composeApp` only.** Add the repository to `dataModule` (with `onClose { it.shutdown() }` if it owns a scope), the ViewModel to `presentationModule` as `viewModel { … }`, and any platform capability to `platformModule` as `XxxFactory().create()`. `:composeApp` is the single DI assembly point; verify the graph with `:composeApp:desktopTest` (`DiGraphTest`).
8. **Register the route and the screen in `:ui`.** Add the `OnvoRoute` (a `data object` / `data class`, **not** `@Serializable`), add `entry<NewRoute> { … }` to `SignedInShell`'s `entryProvider` (with `metadata = modalEnterTransition` if modal), add the branch to `RenderRoute`, and if modal add it to `isModalRoute()`. Read tokens through the `OnvoTheme` accessor; inject UI drawables from `:composeApp` via `CompositionLocal`s — never import `:composeApp` `Res` from `:ui`.

Persist only free-text user input across process death with `SavedStateHandle` under a dotted key (e.g. `"login.identifier"`), and keep every collection in State an `ImmutableList` (`persistentListOf()`) for Compose stability.
