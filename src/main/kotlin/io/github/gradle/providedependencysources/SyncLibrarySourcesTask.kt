package io.github.gradle.providedependencysources

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.ChangeType
import org.gradle.work.Incremental
import org.gradle.work.InputChanges
import java.io.File
import javax.inject.Inject

@CacheableTask
abstract class SyncLibrarySourcesTask : DefaultTask() {

    @get:Input
    abstract val pluginEnabled: Property<Boolean>

    @get:Input
    abstract val ignoredIssueIds: SetProperty<String>

    @get:Incremental
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.ABSOLUTE)
    abstract val sourceJars: ConfigurableFileCollection

    @get:Input
    abstract val jarPathToDirectoryName: MapProperty<String, String>

    @get:Input
    abstract val coordinateToDirectoryName: MapProperty<String, String>

    @get:Input
    abstract val issueIdToDescription: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val archiveOperations: ArchiveOperations

    @get:Inject
    abstract val fileSystemOperations: FileSystemOperations

    @TaskAction
    fun sync(inputChanges: InputChanges) {
        if (!pluginEnabled.get()) {
            logger.lifecycle("${name}: disabled")
            return
        }

        failIfNeeded()

        val root = outputDir.get().asFile
        root.mkdirs()

        val jarToDir = jarPathToDirectoryName.get()
        val expectedDirs = coordinateToDirectoryName.get().values.toSet()

        if (!inputChanges.isIncremental) {
            root.listFiles()
                ?.filter(File::isDirectory)
                ?.forEach { directory -> fileSystemOperations.delete { it.delete(directory) } }
            jarToDir.forEach { (jarPath, directoryName) ->
                extractJar(File(jarPath), File(root, directoryName))
            }
            cleanupObsoleteDirectories(root, expectedDirs)
            return
        }

        inputChanges.getFileChanges(sourceJars).forEach { change ->
            val directoryName = jarToDir[change.file.absolutePath] ?: return@forEach
            val destination = File(root, directoryName)
            when (change.changeType) {
                ChangeType.ADDED,
                ChangeType.MODIFIED,
                -> extractJar(change.file, destination)

                ChangeType.REMOVED -> fileSystemOperations.delete { it.delete(destination) }
            }
        }

        cleanupObsoleteDirectories(root, expectedDirs)
    }

    private fun failIfNeeded() {
        val issueMap = issueIdToDescription.get()
        if (issueMap.isEmpty()) {
            return
        }

        val evaluation = evaluateIgnoredIssues(issueMap, ignoredIssueIds.get())
        if (evaluation.remaining.isEmpty()) {
            logger.lifecycle("All source collection issues were ignored via $IGNORE_ISSUE_IDS_PROPERTY")
            if (evaluation.unknownIgnoredIds.isNotEmpty()) {
                logger.lifecycle(
                    "Configured ignored issue IDs were not present: ${evaluation.unknownIgnoredIds.joinToString(", ")}",
                )
            }
            return
        }

        val suggestedIgnoreValue = evaluation.remaining.keys.joinToString(",")
        throw GradleException(
            buildString {
                appendLine("Dependency source collection reported non-ignored issues.")
                appendLine("To ignore individual issues, set this in gradle.properties:")
                appendLine("$IGNORE_ISSUE_IDS_PROPERTY=$suggestedIgnoreValue")
                appendLine("Unignored issues:")
                evaluation.remaining.forEach { (issueId, issueDescription) ->
                    appendLine(" - [$issueId] $issueDescription")
                }
                if (evaluation.unknownIgnoredIds.isNotEmpty()) {
                    appendLine("Configured ignored issue IDs not found in this build:")
                    evaluation.unknownIgnoredIds.forEach { issueId ->
                        appendLine(" - $issueId")
                    }
                }
            },
        )
    }

    private fun cleanupObsoleteDirectories(root: File, expectedDirectoryNames: Set<String>) {
        root.listFiles()
            ?.filter(File::isDirectory)
            ?.filterNot { it.name in expectedDirectoryNames }
            ?.forEach { directory -> fileSystemOperations.delete { it.delete(directory) } }
    }

    private fun extractJar(sourceJar: File, destinationDir: File) {
        fileSystemOperations.delete { it.delete(destinationDir) }
        destinationDir.mkdirs()
        fileSystemOperations.copy { spec ->
            spec.from(archiveOperations.zipTree(sourceJar))
            spec.into(destinationDir)
        }
    }
}
