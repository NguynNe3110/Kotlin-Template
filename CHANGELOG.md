# Changelog

Project changes are recorded here. No release version has been assigned yet.

## Unreleased

### Added

- Seven local/CI quality gates configured through `build-logic`: Spotless/ktlint, Detekt,
  Konsist architecture tests, unit tests, Android lint, debug APKs and convention plugin tests.
- `qualityCheck` aggregate task, dependency-graph TestKit regressions, pagination tests for
  `UsersViewModel`, and auth refresh cancellation regression tests.

### Changed

- Keep architecture tests, Gradle plugin tests and Detekt configuration together in `build-logic/`.
- Check dependencies declared in unused lazy Gradle configurations, with a TestKit regression.
- Pin Gradle 8.14.3 / AGP 8.8.2 so lint and builds share the project wrapper and Compose lint checks load.
- Fail Android lint on incompatible or crashing custom detectors; include dependencies and test sources.
- Propagate auth refresh cancellation without deleting the session and close the pending 401 response.
- Normalize Kotlin and Gradle formatting; make cancellation branches explicit at error-mapping boundaries.

### Previously added

- English and Vietnamese project documentation with setup instructions and architecture guidance.
- Original project structure, module dependency, data flow, and session-state diagrams in SVG and PNG.
- Header artwork and a GitHub social preview image, with a reproducible generation script.
- MIT license, contribution guide, issue forms, pull request template, and GitHub About metadata notes.

### Documented baseline

- Five Gradle modules organized by layer: app, domain, data, shared, and resources.
- Hilt composition root, Compose MVVM presentation, Retrofit Users sample, and observable Todo sample.
- Session restoration with Loading/Ready/Error, saved Todo drafts, explicit retry, and cancellation propagation.
- Local JDK 21 validation: debug build and module checks pass; 35 tests pass; lint reports 0 errors and 72 warnings.
