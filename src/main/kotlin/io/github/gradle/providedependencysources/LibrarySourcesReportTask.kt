package io.github.gradle.providedependencysources

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

abstract class LibrarySourcesReportTask : DefaultTask() {
    @get:Input
    abstract val pluginEnabled: Property<Boolean>

    @get:Input
    abstract val coordinateToDirectoryName: MapProperty<String, String>

    @get:Input
    abstract val issueIdToDescription: MapProperty<String, String>

    @get:OutputFile
    abstract val reportFile: RegularFileProperty

    @TaskAction
    fun writeReport() {
        val report = reportFile.get().asFile
        report.parentFile.mkdirs()

        if (!pluginEnabled.get()) {
            report.writeText("library sources plugin is disabled\n")
            return
        }

        val coordinates = coordinateToDirectoryName.get()
        val issues = issueIdToDescription.get()
        report.writeText(
            buildString {
                appendLine("library-sources-report")
                appendLine("artifacts=${coordinates.size}")
                appendLine("issues=${issues.size}")
                appendLine()
                appendLine("[artifacts]")
                coordinates.toSortedMap().forEach { (coordinate, directory) ->
                    appendLine("$coordinate -> $directory")
                }
                appendLine()
                appendLine("[issues]")
                issues.toSortedMap().forEach { (issueId, issueDescription) ->
                    appendLine("[$issueId] $issueDescription")
                }
            },
        )
    }
}
