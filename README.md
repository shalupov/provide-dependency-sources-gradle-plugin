# gradle-provide-dependency-sources

[![CI](https://github.com/shalupov/provide-dependency-sources-gradle-plugin/actions/workflows/ci.yml/badge.svg?branch=master)](https://github.com/shalupov/provide-dependency-sources-gradle-plugin/actions/workflows/ci.yml)
[![Published Version](https://img.shields.io/github/v/release/shalupov/provide-dependency-sources-gradle-plugin?display_name=tag&label=published%20version)](https://github.com/shalupov/provide-dependency-sources-gradle-plugin/releases)

Gradle plugins that mirror resolved library/plugin source code into `.library.sources` for local tooling and AI coding agents.

## Features
- Extracts dependency source jars into `.library.sources/group-artifact-version`
- Includes project and settings buildscript classpath sources
- Full mirror cleanup of obsolete directories
- Incremental, cacheable sync task
- Fails on source issues unless each issue ID is explicitly ignored
- Warning-as-error policy for Kotlin sources and Gradle Kotlin DSL scripts

## Requirements
- Gradle `9.3.1+`
- Java `25+`
- Kotlin `2.3.10+` (build-time only, for plugin development)

## Apply

`settings.gradle.kts`:

```kotlin
plugins {
    id("io.github.gradle-provide-dependency-sources.settings")
}
```

The settings plugin auto-applies `io.github.gradle-provide-dependency-sources` to all projects.

## Consume Published Plugin from GitHub Packages
Use GitHub Packages in `settings.gradle.kts` plugin management:

```kotlin
pluginManagement {
    repositories {
        maven {
            url = uri("https://maven.pkg.github.com/shalupov/provide-dependency-sources-gradle-plugin")
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_USERNAME"))
                    .orNull
                password = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN"))
                    .orNull
            }
        }
        gradlePluginPortal()
    }
}
```

Then apply the settings plugin with a published version:

```kotlin
plugins {
    id("io.github.gradle-provide-dependency-sources.settings") version "1.0.N"
}
```

The public repository still requires authentication for GitHub Packages. Use a token with `read:packages` scope.
With GitHub CLI, grant that scope once using `gh auth refresh -h github.com -s read:packages`.
Then run this in the consuming project to supply credentials for a single build:

```bash
GITHUB_USERNAME="$(gh auth status --active --hostname github.com --json hosts --jq '.hosts["github.com"][0].login')" \
GITHUB_TOKEN="$(gh auth token --hostname github.com)" ./gradlew syncLibrarySources
```

## Token Setup and Storage (Safe Defaults)
GitHub Packages for Gradle/Maven requires a personal access token **(classic)** for local authentication.

Use least privilege and short lifetime when creating tokens:

- `read:packages`: required to consume published plugin artifacts.
- `write:packages`: only needed if you publish from a local machine.
- Avoid broader scopes unless strictly required.
- Set an expiration date and rotate tokens regularly.

Storage guidance for this project:

- Local development: store credentials in `~/.gradle/gradle.properties` (user home), not in repository files.
- GitHub Actions publish workflow: use the built-in `${{ secrets.GITHUB_TOKEN }}` (already configured in workflow), not a long-lived PAT.
- External CI systems: store credentials in CI secret storage and pass via environment variables.
- Never commit tokens to git. If a token is leaked to a public repository, GitHub may automatically revoke it.

Example local `~/.gradle/gradle.properties`:

```properties
gpr.user=<your-github-username>
gpr.key=<your-pat-classic>
```

## Publishing
- CI runs on every pull request and every push to `master`.
- Publishing is manual via GitHub Actions `Publish` workflow ("Run workflow" button).
- Published versions are auto-incremented from existing `v1.0.N` tags/releases.

## Source collection and updates
Only enabled scopes are resolved for sync and report tasks. Set `enabled=false` to skip collection entirely.
If a source JAR changes in place, sync refreshes its directory. Changes to the coordinate map trigger a full sync.
Conflicting coordinates that would share a directory fail before extraction to prevent silent overwrites.

## Default Behavior
Running lifecycle tasks like `help`, `assemble`, `check`, or `build` triggers `syncLibrarySources`.

Example output path for `org.apache.ant:ant:1.10.15`:

```text
.library.sources/org.apache.ant-ant-1.10.15
```

## Default Configuration
These are defaults. You only need `librarySources { ... }` when overriding behavior.

- `enabled=true`
- `outputDir=${rootDir}/.library.sources`
- `includeProjectDependencies=true`
- `includeProjectPlugins=true`
- `includeSettingsPlugins=true`
- `lifecycleTaskNames=[help, assemble, check, build]`

## Overriding Defaults
Use the extension only for non-default values:

```kotlin
librarySources {
    outputDir.set(layout.projectDirectory.dir(".dep-sources"))
    includeSettingsPlugins.set(false)
    lifecycleTaskNames.set(setOf("assemble", "check"))
}
```

Set per-issue ignores in `gradle.properties` (not in the extension):

```properties
librarySources.ignoreIssueIds=issue-id-1,issue-id-2
```

## Tasks
- `syncLibrarySources`: resolves/extracts sources and performs cleanup
- `librarySourcesReport`: writes a report to `build/reports/library-sources/report.txt`

## Configuring Coding Agents
For agent-assisted workflows, keep an `AGENTS.md` in your repository and document how agents should consume `.library.sources`.

Recommended `AGENTS.md` template:

```markdown
# AGENTS

## Purpose
This project uses `io.github.gradle-provide-dependency-sources` to mirror resolved dependency and plugin sources into `.library.sources`.

## Agent Workflow
- Run `./gradlew syncLibrarySources` before analyzing third-party code.
- You can also run lifecycle tasks (`help`, `assemble`, `check`, `build`) which trigger sync by default.
- Treat `.library.sources` as generated, read-only input.

## Important Paths
- Mirrored dependency/plugin sources: `.library.sources`
- Project source under edit: `<your project source dirs>`
- Plugin diagnostics report: `build/reports/library-sources/report.txt`

## Constraints
- Do not edit files under `.library.sources`.
- Use `.library.sources/<group>-<artifact>-<version>` for dependency references.
- If dependency versions change, rerun sync before citing mirrored paths.

## Source Issue Policy
- Sync fails by default when sources are missing/unmappable.
- Ignore only specific issue IDs via `librarySources.ignoreIssueIds` in `gradle.properties`.
```

How agents should use plugin output:

- Resolve dependency references against `.library.sources/<group>-<artifact>-<version>`.
- Verify the referenced coordinate/version matches the Gradle build before citing source paths.
- Rerun `syncLibrarySources` after dependency or plugin version changes.

For CI or automation that depends on mirrored third-party sources, run `./gradlew syncLibrarySources` before agent analysis steps.

## Ignoring Individual Failures
When `syncLibrarySources` fails, each issue is reported with a readable ID:

```text
- [missing-sources-missing-sources-1-0-0-project-runtimeclasspath] MISSING_SOURCES:project::runtimeClasspath:No sources artifact found for com.example:missing-sources:1.0.0
```

To ignore exactly that issue, add its ID to `gradle.properties`:

```properties
librarySources.ignoreIssueIds=missing-sources-missing-sources-1-0-0-project-runtimeclasspath
```

Multiple IDs are comma-separated:

```properties
librarySources.ignoreIssueIds=missing-sources-missing-sources-1-0-0-project-runtimeclasspath,unmappable-artifact-unknown-artifact-buildscript-a-classpath
```

## Development
Run checks:

```bash
./gradlew check
```

Functional tests use Gradle TestKit and local Maven fixtures only.

This repository enforces:
- `org.gradle.warning.mode=fail`
- `org.gradle.kotlin.dsl.allWarningsAsErrors=true`
- Kotlin compiler warnings as errors
