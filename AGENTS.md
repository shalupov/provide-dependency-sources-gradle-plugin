# AGENTS

## Purpose
This repository contains a Kotlin-based Gradle plugin suite that mirrors dependency/plugin sources into `.library.sources`.

## Engineering Rules
- Keep default failure behavior with per-issue ignore IDs via `librarySources.ignoreIssueIds`.
- Preserve full mirror cleanup semantics.
- Maintain deterministic directory naming (`group-artifact-version`).
- Do not introduce network-dependent tests.

## Tooling Constraints
- Treat warnings as errors for Kotlin and Gradle Kotlin DSL.
- Keep Gradle warning mode as `fail`.
- Target Gradle `9.3.1+`, Java `25+`, Kotlin `2.3.10+`.

## Test Expectations
Any change to source collection or sync behavior must include:
- unit tests for deterministic logic changes
- functional tests for Gradle behavior changes via TestKit

Run:

```bash
./gradlew test functionalTest
```

## Important Paths
- Plugin code: `src/main/kotlin/io/github/gradle/providedependencysources`
- Unit tests: `src/test/kotlin/io/github/gradle/providedependencysources`
- Functional tests: `src/functionalTest/kotlin/io/github/gradle/providedependencysources`
- Design doc: `DESIGN.md`
- User documentation: `README.md`
