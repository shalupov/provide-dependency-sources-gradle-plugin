# Design

## Goal
Provide a Gradle plugin that keeps a local mirror of dependency and plugin source archives extracted under `${rootDir}/.library.sources`, with deterministic naming and automatic cleanup.

## Plugin Layout
- Project plugin id: `io.github.gradle-provide-dependency-sources`
- Settings plugin id: `io.github.gradle-provide-dependency-sources.settings`
- Settings plugin auto-applies the project plugin to all projects.

## Runtime Constraints
The plugin fails fast unless:
- Gradle `>= 9.3.1`
- Java `>= 25`

## Build Constraints
- Kotlin `>= 2.3.10` (enforced at build time via `kotlin("jvm")` plugin version and `allWarningsAsErrors`)

## Main Flow
1. Collect external module artifacts from resolvable project configurations.
2. Collect project buildscript classpath artifacts.
3. Collect settings buildscript classpath artifacts.
4. Resolve `sources` variants via artifact views with variant reselection.
5. Extract each resolved `*-sources.jar` into `${outputDir}/${group}-${artifact}-${version}`.
6. Remove directories not present in the current resolved set (full mirror cleanup).

## Failure Handling
- Any missing source artifact or unmappable source artifact fails the sync task by default.
- Each issue gets a stable readable issue ID (`<kind>-<artifact>-<version>-<scope>` style, slugged).
- Users can ignore individual issues through `gradle.properties`:
  - `librarySources.ignoreIssueIds=<issue-id-1>,<issue-id-2>`
- Error messages include exact issue IDs and a ready-to-copy property value.

## Incrementality
`syncLibrarySources` is cacheable and incremental:
- Inputs: resolved source jars, coordinate/directory maps, issue-id map, ignored issue IDs.
- Output: `.library.sources`.
- Incremental handling extracts only added/changed jars and removes deleted ones.
- Final cleanup pass removes obsolete directories.

## Folder Naming
Directory name is deterministic and derived from coordinates:
- `group-artifact-version`
- Non `[A-Za-z0-9._-]` characters are replaced with `_`.

## Testing Strategy
- Unit tests for naming and mapping stability.
- Functional tests (Gradle TestKit) for:
  - extraction
  - default failure behavior
  - per-issue ignore via `gradle.properties`
  - cleanup after version changes
  - settings/project buildscript classpath sources
  - up-to-date behavior
  - multi-project deduplication

## Known Scope Limits
- Settings/plugin DSL resolution is represented via settings/buildscript classpath collection.
- Non-module source artifacts are treated as errors unless explicitly ignored by issue ID.

## References
- https://docs.gradle.org/9.3.1/userguide/artifact_views.html
- https://docs.gradle.org/9.3.1/userguide/implementing_gradle_plugins_binary.html
- https://docs.gradle.org/9.3.1/userguide/test_kit.html
- https://mvnrepository.com/artifact/org.jetbrains.kotlin/kotlin-gradle-plugin/2.3.10
