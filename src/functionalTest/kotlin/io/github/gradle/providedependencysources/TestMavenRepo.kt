package io.github.gradle.providedependencysources

import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

internal class TestMavenRepo(private val rootDir: Path) {
    fun publishModule(
        group: String,
        artifact: String,
        version: String,
        withSources: Boolean,
        binaryEntries: Map<String, String> = mapOf("META-INF/$artifact.marker" to "binary"),
        sourceEntries: Map<String, String> = mapOf("${artifact.replace('-', '/')}/Marker.java" to "package test; class Marker {}"),
    ) {
        val moduleDir = rootDir.resolve(group.replace('.', '/')).resolve(artifact).resolve(version)
        Files.createDirectories(moduleDir)

        writePom(moduleDir, group, artifact, version)
        writeJar(moduleDir.resolve("$artifact-$version.jar"), binaryEntries)
        if (withSources) {
            writeJar(moduleDir.resolve("$artifact-$version-sources.jar"), sourceEntries)
        }
    }

    private fun writePom(moduleDir: Path, group: String, artifact: String, version: String) {
        val pomContent =
            """
            <project xmlns="http://maven.apache.org/POM/4.0.0"
                     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                     xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
              <modelVersion>4.0.0</modelVersion>
              <groupId>$group</groupId>
              <artifactId>$artifact</artifactId>
              <version>$version</version>
              <packaging>jar</packaging>
            </project>
            """.trimIndent()

        Files.writeString(moduleDir.resolve("$artifact-$version.pom"), pomContent)
    }

    private fun writeJar(path: Path, entries: Map<String, String>) {
        Files.createDirectories(path.parent)
        JarOutputStream(Files.newOutputStream(path)).use { jar ->
            entries.toSortedMap().forEach { (entryPath, content) ->
                val entry = JarEntry(entryPath)
                jar.putNextEntry(entry)
                jar.write(content.toByteArray())
                jar.closeEntry()
            }
        }
    }
}
