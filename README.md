# gradle-provide-dependency-sources

Gradle plugins that mirror resolved library/plugin source code into `.library.sources` for local tooling and AI coding agents.

## Features
- Extracts dependency source jars into `.library.sources/group-artifact-version`
- Includes project and settings buildscript classpath sources
- Full mirror cleanup of obsolete directories
- Incremental, cacheable sync task
- Strict mode enabled by default
- Warning-as-error policy for Kotlin sources and Gradle Kotlin DSL scripts

## Requirements
- Gradle `9.3.1+`
- Java `25+`
- Kotlin `2.3.10+`

## Apply

`settings.gradle.kts`:

```kotlin
plugins {
    id("io.github.gradle-provide-dependency-sources.settings")
}
```

The settings plugin auto-applies `io.github.gradle-provide-dependency-sources` to all projects.

## Default Behavior
Running lifecycle tasks like `help`, `assemble`, `check`, or `build` triggers `syncLibrarySources`.

Example output path for `org.apache.ant:ant:1.10.15`:

```text
.library.sources/org.apache.ant-ant-1.10.15
```

## Configuration

```kotlin
librarySources {
    enabled.set(true)
    strictMode.set(true) // default
    outputDir.set(layout.projectDirectory.dir(".library.sources"))
    includeProjectDependencies.set(true)
    includeProjectPlugins.set(true)
    includeSettingsPlugins.set(true)
    lifecycleTaskNames.set(setOf("help", "assemble", "check", "build"))
}
```

## Tasks
- `syncLibrarySources`: resolves/extracts sources and performs cleanup
- `librarySourcesReport`: writes a report to `build/reports/library-sources/report.txt`

## Lenient Mode
If required, allow missing sources:

```kotlin
librarySources {
    strictMode.set(false)
}
```

## Development
Run checks:

```bash
gradle check
```

Functional tests use Gradle TestKit and local Maven fixtures only.

This repository enforces:
- `org.gradle.warning.mode=fail`
- `org.gradle.kotlin.dsl.allWarningsAsErrors=true`
- Kotlin compiler warnings as errors
