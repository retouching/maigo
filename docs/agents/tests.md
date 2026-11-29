# Tests & Verification

## Zero-Ignored-Failures Rule
Fix every failing test, Detekt, ktlint, Android Lint, or Konsist check — even if it looks pre-existing or unrelated — as well as minor issues surfaced during review.

## Mandatory AVD Gate Before Executing a Plan
Before executing any plan or running E2E verification:
1. Run `adb devices` and `emulator -list-avds`.
2. Explicitly ask the owner whether `./gradlew connectedDebugAndroidTest` should run on an AVD/device or stay on JVM/Robolectric (`./gradlew testDebugUnitTest`).
3. Record the decision in `.orchestration/<plan-name>/constraints.md` and report clearly what ran on JVM vs AVD.

## 3-Tier Pyramid
- **Tier 1 — Unit (`src/test/`, pure JVM)**: JUnit 5 + `kotlinx-coroutines-test` + Turbine + `:core:testing` fakes (`FakeClock`, `TestDispatcherExtension`, `RecordingLogger`, `FakeSecretStore`). `FakeMusicProvider` lives in `:core:data`'s test sources (`core/data/src/test/.../fakes`), not in `:core:testing`.
- **Tier 2 — Integration (`src/test/`, JVM + Robolectric / MockWebServer)**: Room in-memory DAOs/FTS/migrations, OkHttp `MockWebServer` OpenSubsonic parsing & secret redaction, offline-first repositories, and **Konsist** architecture/layout tests.
- **Tier 3 — UI / E2E (`src/androidTest/`, AVD/Device)**: Compose UI Test + Hilt + local `MockWebServer`.
- The androidTest `TestConnectivityModule` fakes only `ConnectivityMonitor`; the real `ServerReachability` and `ConnectivityStatus` are used, so a journey whose server call fails on the network shows the offline banner (none asserts the banner today).

## Instrumented Test Setup
- Convention plugins add `androidx.test:runner` and `androidx.test.ext:junit` to every Android module's `androidTestImplementation`; `maigo.android.compose` adds `ui-test-junit4` (plus `ui-test-manifest` in debug). Never drop them: without the runner, every test APK crashes at startup.
- Use the v2 Compose test API (`androidx.compose.ui.test.junit4.v2.createAndroidComposeRule`); the v1 rule is deprecated and fails `-Werror`.
- `:app` runs its instrumented tests with `HiltTestRunner` (`HiltTestApplication`). `TestDatabaseModule` replaces `DatabaseModule` with an in-memory database and `TestSecretStoreModule` replaces `SecurityModule` with `:core:testing`'s `FakeSecretStore`, so every test starts from a fresh install without deleting files. `MainActivitySmokeTest` checks that the add-server screen shows; `AddServerJourneyTest` drives the whole add-server journey against a local `MockWebServer` (cleartext dialog, full user agent, relaunch to the home, wrong password). A `@TestInstallIn(replaces = ...)` module must re-provide every binding of the module it replaces. Select every node by test tag (`AddServerTags` in `:feature:server`, `StartupTags` in `:app`) so tests do not depend on the device language. Relaunching the Activity inside a test keeps the same process and Hilt component, so it checks routing, not on-disk persistence (`EncryptedDatabaseTest` covers that). `:app` reuses `:core:testing` in `androidTest` with the JUnit BOM and a test-only packaging exclude of `META-INF/LICENSE*.md` (both JUnit Jupiter jars ship that file). Each test closes its in-memory database through `InjectAndCloseDatabaseRule`.
- Konsist rules (`:app` `ArchitectureTest`): no Firebase/GMS, `android.util.Log` only in `:core:security`, `:core:model` free of Android/OkHttp/Room, `feature/*` never imports `core.network`, `core.database` or another feature, `@Entity` classes never declare `baseUrl`/`username`/`password`, `Dispatchers.` only in `DefaultDispatcherProvider` (and `:core:testing`), `currentTimeMillis` only in `SystemClock`, no `SavedStateHandle` in `feature/server` (the add-server screen receives its prefill as an assisted ViewModel argument).
- A physical device works like an AVD: enable USB debugging, authorize the computer, and confirm it shows as `device` in `adb devices`. With several targets attached, pick one with `ANDROID_SERIAL=<serial>`.
- FTS5 search: Robolectric's SQLite has no FTS5, so a JVM test of code that calls `SearchDao` must fake it (an interface-level fake or a subclass overriding `search`); `SearchDao.search` on a Robolectric database returns no hit. Real FTS5 queries live in `:core:database` androidTests (`SearchOnDeviceTest`). `SearchCostOnDeviceTest` (5,000-track timing, `SearchCost:` lines in logcat) is skipped by default; run it with `ANDROID_SERIAL=<serial> ./gradlew :core:database:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.searchCost=true` and read the line with `adb logcat -d | grep SearchCost`.

## Commands
```bash
./gradlew ktlintCheck detekt lintDebug
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
```
