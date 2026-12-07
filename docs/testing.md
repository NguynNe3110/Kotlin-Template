# Testing and quality gates

Run the same checks locally and on CI:

```powershell
.\gradlew.bat qualityCheck
```

On macOS/Linux use `./gradlew qualityCheck`. Use JDK 21, Android SDK 34 and Build Tools 35.0.0.
The wrapper is pinned to Gradle 8.14.3 and AGP to 8.8.2. The old Gradle 9.4.1 / AGP 8.3.1 pairing
broke lint/release tasks; the old lint runtime also skipped Compose detectors. These are no longer
accepted limitations of the quality gate. See the [AGP compatibility notes](https://developer.android.com/build/releases/agp-8-8-0-release-notes)
and [Gradle Java compatibility](https://docs.gradle.org/8.14.3/userguide/compatibility.html).

## Seven checks

| Entry point | What it verifies |
| --- | --- |
| `spotlessCheck` | ktlint formatting, imports and whitespace for all Kotlin sources and Gradle scripts, including build logic |
| `detektCheck` | Kotlin mistakes, complexity, naming, unused code and exception handling across production, tests and build logic |
| `architectureCheck` | Konsist source contracts plus the Gradle project dependency graph |
| `unitTest` | `shared`, `domain`, `data`, composition debug and both app debug flavors |
| `lintCheck` | Android lint for app devDebug/prodDebug, composition and resources, including dependencies and test sources |
| `assembleCheck` | Both devDebug and prodDebug APKs, including generated Hilt wiring |
| `buildLogicCheck` | Gradle TestKit regression tests and strict plugin validation |

`qualityCheck` depends on all seven. The root `check` task also depends on `qualityCheck`.
CI runs the seven checks as independent jobs, with `fail-fast: false`, and uploads available reports even
when a check fails. No emulator, cloud credentials or production endpoint is needed for these checks.

Apply formatting before committing:

```powershell
.\gradlew.bat spotlessApply
.\gradlew.bat qualityCheck
```

The first formatting adoption intentionally normalizes the existing codebase. There is no formatting
ratchet or static-analysis baseline hiding old violations. Informational lint warnings (for example,
new dependency versions) remain warnings; errors fail. `LintError` and `ObsoleteLintCustomCheck` are
explicitly errors so crashing or incompatible detectors cannot silently disappear from analysis.

## Configuration ownership

- `build-logic/` contains all quality tooling: Gradle plugins, architecture tests and Detekt configuration.
  It is an included Gradle build, not a runtime app dependency.
- `base.quality` configures formatting, Detekt, Android lint policies and aggregate tasks.
- `base.module-boundaries` tracks every declared project dependency, including test/compile-only configurations.
- `build-logic/config/detekt.yml` extends default Detekt rules. Compose naming and declarative complexity have
  explicit allowances; formatting rules belong to ktlint. Broad exception catches at existing error-mapping
  boundaries have local, documented suppressions and explicit cancellation branches.
- `.editorconfig` is shared by ktlint and IDEs. Versions live in `gradle/libs.versions.toml`.
- `build-logic/src/test/kotlin/` contains both kinds of checks. The `architecture` package checks application
  source with Konsist; `ModuleBoundariesPluginTest` checks the Gradle plugin with TestKit. Neither runs Android.

The root `architectureCheck` task runs `build-logic:architectureTest` and the module dependency check.
`buildLogicCheck` runs the plugin tests and strict plugin validation. They share one folder and test source
set, with separate task filters and reports, so each CI gate can still run independently.
Running `check` directly inside `build-logic` runs both test groups.

## Architecture contracts

Konsist parses Kotlin source from all existing production/test source-set directories in the six application
modules, including future flavor, debug/release and Android test directories. The checks cover:

- package declarations matching file directories and each module's namespace;
- imports following the allowed module graph, including source imports in tests;
- Android/DI independence of domain, shared and data;
- networking/storage SDK isolation from domain/shared, and data/network isolation from app;
- UI isolation from composition and DI entry points;
- ViewModel naming, presentation location, a dedicated test class, and no Context/NavController dependency;
- domain use cases having construction references in domain test sources, including grouped suites in the same package;
- no wildcard imports, GlobalScope, direct Android logging or production imports of test frameworks.

`verifyModuleBoundaries` can also run alone and is attached to every module's `check`. New modules must
explicitly define their allowed dependencies. Adding a feature does not require converting this base to
feature modules. Update the policies deliberately if the architecture changes.

The source contracts inspect declarations/imports and test source presence; they are not whole-program type
analysis, reflection detection, behavioral coverage, or a code-coverage percentage. A dedicated test class
or constructor reference alone does not establish that every branch is tested. Keep behavior assertions in
unit tests. The architecture test task declares other modules' source files as Gradle inputs so editing a
source file invalidates the task even if the architecture test itself did not change.

The TestKit suite verifies legal dependencies, forbidden test dependencies, reversed compile-only edges,
unused lazy configurations, unknown modules, and enforcement through a module's `check` task.
The dependency graph is captured after project configuration so unused lazy configurations are checked too.

## Behavior and variants

Use coroutine test dispatchers and `runTest` for deterministic scheduling. Use MockWebServer for transport
contracts and Robolectric for Android behavior on the JVM. Existing tests cover error mapping, retries,
flow policies, session persistence, DI graphs, use cases and ViewModels.

`UsersViewModelTest` additionally covers first-page loading, duplicate/final-page pagination guards,
pagination failure/retry, refresh cancellation of a pending page, and recovery after initial failure.
`AuthInterceptorCancellationTest` verifies that refresh cancellation propagates without erasing the session,
while an ordinary refresh transport failure preserves the existing unauthorized-response contract.

| Variant | Environment | Application ID |
| --- | --- | --- |
| devDebug | Development | `com.example.base.dev.debug` |
| devRelease | Development release behavior | `com.example.base.dev` |
| prodDebug | Production configuration with debug tooling | `com.example.base.debug` |
| prodRelease | Production release | `com.example.base` |

Release checks are additional to the daily gate. Configure a real production API endpoint, or explicitly
allow the demo endpoint for local release verification:

```powershell
.\gradlew.bat :app:assembleDevRelease :app:assembleProdRelease -PallowDemoProd=true
.\gradlew.bat :app:testDevReleaseUnitTest :app:testProdReleaseUnitTest :composition:testReleaseUnitTest
.\gradlew.bat :app:lintProdRelease
```

Demo authorization is for local verification, not production endpoint/signing certification.

## Local verification - 7 December 2026

`qualityCheck` passed using the project wrapper and JDK 21. Both debug APKs were built.
Detekt reported zero findings. Android lint reported zero errors, 106 warnings per app flavor,
and zero findings in composition/resources. No incompatible Compose detector registry remained.
The app warnings include dependency/AGP update suggestions, unused resources, target SDK, icon,
a test path and a Compose modifier convention; they have not been baselined away.

| Suite | Passed cases |
| --- | ---: |
| Shared | 39 |
| Domain | 39 |
| Data | 59 |
| Composition debug | 17 |
| App | 97 in devDebug and the same 97 in prodDebug |
| Architecture | 15 |
| Convention plugins | 6 |

This is **272 distinct test cases**, counting the duplicated app flavor suite once, with zero failures
or skipped cases. Some unchanged tasks reused successful Gradle outputs. A temporary source file with
a deliberately wrong package was also rejected by `architectureCheck`; after its removal the normal
gate passed again. This verifies both task invalidation on source edits and rejection of a package
violation. The TestKit cases similarly exercise actual failing Gradle builds for illegal edges.
After consolidating the tests into `build-logic`, a temporary app source importing a data implementation
was also rejected. Removing it restored the passing architecture result, without changing test code.

Before publishing, both release APKs, both app release test suites (97 cases each), composition release
tests (17 cases), and Android release lint also passed using the same wrapper. Release lint reported
zero errors and 81 warnings per app flavor. Local release APK verification explicitly allowed the demo
endpoint with `-PallowDemoProd=true`; production defaults were not changed.

Device/emulator tests were not run. GitHub Actions publishes independent results for each pushed commit.
Lint's Android dependency checking does not analyze JVM module source as Android code; those modules are
covered by Detekt, Kotlin compilation, source architecture contracts and unit tests.

## Reports

| Output | Location |
| --- | --- |
| Detekt | `build/reports/detekt/detekt.html` (also XML/SARIF) |
| Architecture tests | `build-logic/build/reports/tests/architectureTest/index.html` |
| Build logic tests | `build-logic/build/reports/tests/test/index.html` |
| Core JVM tests | `<shared,domain,data>/build/reports/tests/test/index.html` |
| Composition tests | `composition/build/reports/tests/testDebugUnitTest/index.html` |
| App tests | `app/build/reports/tests/test<Dev,Prod>DebugUnitTest/index.html` |
| Android lint | `<app,composition,resources>/build/reports/lint-results-*.html` (also XML/SARIF) |
| APKs | `app/build/outputs/apk/<dev,prod>/debug/` |

Build output is ignored by Git. Check counts from XML reports instead of adding repeated flavor runs to a
unique-test total. CI configuration exists in `.github/workflows/ci.yml`; local execution does not prove a
remote Actions run has completed.

Device/emulator UI tests, live backend integration, runtime profiling and benchmarks remain outside this
suite. Robolectric does not establish real-device rendering or performance.
