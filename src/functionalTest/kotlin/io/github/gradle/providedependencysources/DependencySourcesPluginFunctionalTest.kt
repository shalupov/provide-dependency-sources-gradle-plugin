package io.github.gradle.providedependencysources

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SETTINGS_PLUGIN_ID_VALUE = "io.github.gradle-provide-dependency-sources.settings"
private const val IGNORE_ISSUES_PROPERTY_VALUE = "librarySources.ignoreIssueIds"

class DependencySourcesPluginFunctionalTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `extracts dependency sources into expected folder`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule(
            group = "org.apache.ant",
            artifact = "ant",
            version = "1.10.15",
            withSources = true,
            sourceEntries = mapOf("org/apache/ant/Ant.java" to "package org.apache.ant; class Ant {}"),
        )

        writeSettings(projectDir)
        writeBuild(
            projectDir,
            repoDir,
            dependencyNotation = "org.apache.ant:ant:1.10.15",
        )

        val result = runner(projectDir, "help").build()
        assertEquals(TaskOutcome.SUCCESS, result.task(":syncLibrarySources")?.outcome)

        val extractedDir = projectDir.resolve(".library.sources/org.apache.ant-ant-1.10.15")
        assertTrue(extractedDir.isDirectory())
        assertTrue(extractedDir.resolve("org/apache/ant/Ant.java").exists())
    }

    @Test
    fun `removes obsolete directories when dependency changes`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("org.apache.ant", "ant", "1.10.15", withSources = true)
        repo.publishModule("org.apache.ant", "ant", "1.10.16", withSources = true)

        writeSettings(projectDir)
        writeBuild(projectDir, repoDir, "org.apache.ant:ant:1.10.15")

        runner(projectDir, "help").build()
        assertTrue(projectDir.resolve(".library.sources/org.apache.ant-ant-1.10.15").exists())

        writeBuild(projectDir, repoDir, "org.apache.ant:ant:1.10.16")
        runner(projectDir, "help").build()

        assertFalse(projectDir.resolve(".library.sources/org.apache.ant-ant-1.10.15").exists())
        assertTrue(projectDir.resolve(".library.sources/org.apache.ant-ant-1.10.16").exists())
    }

    @Test
    fun `fails by default when sources are missing and reports ignore instructions`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("com.example", "missing-sources", "1.0.0", withSources = false)

        writeSettings(projectDir)
        writeBuild(projectDir, repoDir, "com.example:missing-sources:1.0.0")

        val result = runner(projectDir, "help").buildAndFail()
        assertTrue(result.output.contains("Dependency source collection reported non-ignored issues"))
        assertTrue(result.output.contains(IGNORE_ISSUES_PROPERTY_VALUE))
        assertTrue(result.output.contains("missing-sources-missing-sources-1-0-0"))
    }

    @Test
    fun `ignores guava empty listenablefuture placeholder without requiring manual issue suppression`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule(
            group = "com.google.guava",
            artifact = "listenablefuture",
            version = "9999.0-empty-to-avoid-conflict-with-guava",
            withSources = false,
        )

        writeSettings(projectDir)
        writeBuild(projectDir, repoDir, "com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava")

        val result = runner(projectDir, "help").build()
        assertEquals(TaskOutcome.SUCCESS, result.task(":syncLibrarySources")?.outcome)
        assertFalse(
            result.output.contains("Dependency source collection reported non-ignored issues"),
            "Expected the known placeholder module to be ignored",
        )
    }

    @Test
    fun `can ignore individual failure via gradle properties`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("com.example", "missing-sources", "1.0.0", withSources = false)

        writeSettings(projectDir)
        writeBuild(projectDir, repoDir, dependencyNotation = "com.example:missing-sources:1.0.0")

        val failed = runner(projectDir, "help").buildAndFail()
        val issueIds = allIssueIds(failed.output)
        assertTrue(issueIds.isNotEmpty())

        writeIgnoredIssueIds(projectDir, setOf(issueIds.first()))
        runner(projectDir, "help").buildAndFail()

        writeIgnoredIssueIds(projectDir, issueIds.toSet())

        val result = runner(projectDir, "help").build()
        assertEquals(TaskOutcome.SUCCESS, result.task(":syncLibrarySources")?.outcome)
        assertFalse(projectDir.resolve(".library.sources/com.example-missing-sources-1.0.0").exists())
    }

    @Test
    fun `collects sources from settings buildscript classpath`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("com.example", "settings-plugin-lib", "1.0.0", withSources = true)

        val settingsContent =
            """
            buildscript {
                repositories {
                    maven(url = uri("${repoDir.toUri()}"))
                }
                dependencies {
                    classpath("com.example:settings-plugin-lib:1.0.0")
                }
            }

            plugins {
                    id("$SETTINGS_PLUGIN_ID_VALUE")
            }

            rootProject.name = "test-project"
            """.trimIndent()

        Files.createDirectories(projectDir)
        Files.writeString(projectDir.resolve("settings.gradle.kts"), settingsContent)
        Files.writeString(projectDir.resolve("build.gradle.kts"), "")

        runner(projectDir, "help").build()
        val extracted = projectDir.resolve(".library.sources/com.example-settings-plugin-lib-1.0.0")
        assertTrue(extracted.exists())

        Files.writeString(projectDir.resolve("build.gradle.kts"), "librarySources { includeSettingsPlugins.set(false) }")
        runner(projectDir, "help").build()
        assertFalse(extracted.exists())
    }

    @Test
    fun `collects sources from project buildscript classpath`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("com.example", "project-plugin-lib", "1.0.0", withSources = true)

        writeSettings(projectDir)

        val buildContent =
            """
            buildscript {
                repositories {
                    maven(url = uri("${repoDir.toUri()}"))
                }
                dependencies {
                    classpath("com.example:project-plugin-lib:1.0.0")
                }
            }

            plugins {
                id("java")
            }
            """.trimIndent()
        Files.writeString(projectDir.resolve("build.gradle.kts"), buildContent)

        runner(projectDir, "help").build()
        assertTrue(projectDir.resolve(".library.sources/com.example-project-plugin-lib-1.0.0").exists())
    }

    @Test
    fun `task is up to date on repeated run`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("org.apache.ant", "ant", "1.10.15", withSources = true)

        writeSettings(projectDir)
        writeBuild(projectDir, repoDir, "org.apache.ant:ant:1.10.15")

        runner(projectDir, "help", "--configuration-cache", "--configuration-cache-problems=fail").build()
        val secondResult = runner(projectDir, "help", "--configuration-cache", "--configuration-cache-problems=fail").build()
        assertTrue(secondResult.output.contains("Configuration cache entry reused"))

        assertEquals(TaskOutcome.UP_TO_DATE, secondResult.task(":syncLibrarySources")?.outcome)
    }

    @Test
    fun `deduplicates shared dependency sources across subprojects`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("org.apache.ant", "ant", "1.10.15", withSources = true)

        Files.createDirectories(projectDir)
        Files.writeString(
            projectDir.resolve("settings.gradle.kts"),
            """
            plugins {
                id("$SETTINGS_PLUGIN_ID_VALUE")
            }

            rootProject.name = "test-project"
            include(":a", ":b")
            """.trimIndent(),
        )

        val rootBuild =
            """
            subprojects {
                apply(plugin = "java")
                repositories {
                    maven(url = uri("${repoDir.toUri()}"))
                }
                dependencies {
                    add("implementation", "org.apache.ant:ant:1.10.15")
                }
            }
            """.trimIndent()
        Files.writeString(projectDir.resolve("build.gradle.kts"), rootBuild)
        Files.createDirectories(projectDir.resolve("a"))
        Files.createDirectories(projectDir.resolve("b"))
        Files.writeString(projectDir.resolve("a/build.gradle.kts"), "")
        Files.writeString(projectDir.resolve("b/build.gradle.kts"), "")

        runner(projectDir, ":a:help").build()

        val dirs = projectDir.resolve(".library.sources").listDirectoryEntries()
        val matching = dirs.filter { it.fileName.toString() == "org.apache.ant-ant-1.10.15" }
        assertEquals(1, matching.size)
    }

    @Test
    fun `handles project component identifiers when collecting project dependencies`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")

        val repo = TestMavenRepo(repoDir)
        repo.publishModule("org.apache.ant", "ant", "1.10.15", withSources = true)

        Files.createDirectories(projectDir)
        Files.writeString(
            projectDir.resolve("settings.gradle.kts"),
            """
            plugins {
                id("$SETTINGS_PLUGIN_ID_VALUE")
            }

            rootProject.name = "test-project"
            include(":bot")
            """.trimIndent(),
        )

        Files.writeString(
            projectDir.resolve("build.gradle.kts"),
            """
            plugins {
                id("java")
            }

            allprojects {
                repositories {
                    maven(url = uri("${repoDir.toUri()}"))
                }
            }

            dependencies {
                implementation("org.apache.ant:ant:1.10.15")
            }
            """.trimIndent(),
        )

        Files.createDirectories(projectDir.resolve("bot"))
        Files.writeString(
            projectDir.resolve("bot/build.gradle.kts"),
            """
            plugins {
                id("java")
            }

            dependencies {
                add("implementation", rootProject)
            }
            """.trimIndent(),
        )

        val result = runner(projectDir, ":bot:help").build()
        assertEquals(TaskOutcome.SUCCESS, result.task(":syncLibrarySources")?.outcome)
        assertTrue(projectDir.resolve(".library.sources/org.apache.ant-ant-1.10.15").exists())
    }

    @Test
    fun `disabled plugin does not resolve dependencies even for explicit tasks`() {
        val projectDir = tempDir.resolve("project")
        writeSettings(projectDir)
        Files.writeString(
            projectDir.resolve("build.gradle.kts"),
            """
            plugins { id("java") }
            librarySources { enabled.set(false) }
            dependencies { implementation("com.example:excluded:1") }
            configurations.compileClasspath.get().incoming.beforeResolve { error("Disabled plugin resolved dependencies") }
            """.trimIndent(),
        )
        runner(projectDir, "syncLibrarySources", "librarySourcesReport").build()
        assertTrue(Files.readString(projectDir.resolve("build/reports/library-sources/report.txt")).contains("disabled"))
    }

    @Test
    fun `changing a source jar leaves other extracted sources untouched`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")
        val repo = TestMavenRepo(repoDir)
        repo.publishModule("example", "stable", "1", withSources = true)
        repo.publishModule("example", "mutable", "1", withSources = true)
        writeSettings(projectDir)
        writeBuild(projectDir, repoDir, "example:stable:1")
        Files.writeString(
            projectDir.resolve("build.gradle.kts"),
            "\ndependencies { implementation(\"example:mutable:1\") }",
            java.nio.file.StandardOpenOption.APPEND,
        )
        runner(projectDir, "syncLibrarySources").build()
        val mirror = projectDir.resolve(".library.sources")
        val stable = mirror.resolve("example-stable-1/stable/Marker.java")
        val time = java.nio.file.attribute.FileTime.fromMillis(1_000_000_000_000)
        Files.setLastModifiedTime(stable, time)
        repo.publishModule("example", "mutable", "1", withSources = true, sourceEntries = mapOf("Changed.java" to "class Changed {}"))
        runner(projectDir, "syncLibrarySources").build()
        assertTrue(mirror.resolve("example-mutable-1/Changed.java").exists())
        assertFalse(mirror.resolve("example-mutable-1/mutable/Marker.java").exists())
        assertEquals(time, Files.getLastModifiedTime(stable))
    }

    @Test
    fun `rejects conflicting coordinates before extraction`() {
        val repoDir = tempDir.resolve("repo")
        val projectDir = tempDir.resolve("project")
        val repo = TestMavenRepo(repoDir)
        repo.publishModule("org.example", "foo-bar", "1", withSources = true)
        repo.publishModule("org.example-foo", "bar", "1", withSources = true)
        writeSettings(projectDir)
        writeBuild(projectDir, repoDir, "org.example:foo-bar:1")
        Files.writeString(
            projectDir.resolve("build.gradle.kts"),
            "\ndependencies { implementation(\"org.example-foo:bar:1\") }",
            java.nio.file.StandardOpenOption.APPEND,
        )
        val failure = runner(projectDir, "syncLibrarySources").buildAndFail()
        assertTrue(failure.output.contains("Source directory collision"))
        assertFalse(projectDir.resolve(".library.sources/org.example-foo-bar-1").exists())
    }

    private fun writeSettings(projectDir: Path) {
        Files.createDirectories(projectDir)
        val settingsContent =
            """
            plugins {
                id("$SETTINGS_PLUGIN_ID_VALUE")
            }

            rootProject.name = "test-project"
            """.trimIndent()
        Files.writeString(projectDir.resolve("settings.gradle.kts"), settingsContent)
    }

    private fun writeBuild(
        projectDir: Path,
        repoDir: Path,
        dependencyNotation: String,
    ) {
        val buildContent =
            """
            plugins {
                id("java")
            }

            repositories {
                maven(url = uri("${repoDir.toUri()}"))
            }

            dependencies {
                implementation("$dependencyNotation")
            }
            """.trimIndent()

        Files.writeString(projectDir.resolve("build.gradle.kts"), buildContent)
    }

    private fun writeIgnoredIssueIds(projectDir: Path, issueIds: Set<String>) {
        val content = "$IGNORE_ISSUES_PROPERTY_VALUE=${issueIds.sorted().joinToString(",")}\n"
        Files.writeString(projectDir.resolve("gradle.properties"), content)
    }

    private fun allIssueIds(output: String): List<String> {
        val regex = Regex("""\s-\s\[([a-z0-9-]+)]""")
        return regex.findAll(output).map { match -> match.groupValues[1] }.toList()
    }

    private fun runner(projectDir: Path, vararg arguments: String): GradleRunner {
        return GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withArguments(*arguments, "--stacktrace")
            .withPluginClasspath()
            .forwardOutput()
    }
}
