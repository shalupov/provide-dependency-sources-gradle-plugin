package io.github.gradle.providedependencysources

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.ChangeType
import org.gradle.work.InputChanges
import java.io.File
import javax.inject.Inject

@CacheableTask
abstract class SyncLibrarySourcesTask : DefaultTask() {

    @get:Input
    abstract val pluginEnabled: Property<Boolean>

    @get:Input
    abstract val strictMode: Property<Boolean>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.ABSOLUTE)
    abstract val sourceJars: ConfigurableFileCollection

    @get:Input
    abstract val jarPathToDirectoryName: MapProperty<String, String>

    @get:Input
    abstract val coordinateToDirectoryName: MapProperty<String, String>

    @get:Input
    abstract val issues: ListProperty<String>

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
                ?.forEach(File::deleteRecursively)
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

                ChangeType.REMOVED -> destination.deleteRecursively()
            }
        }

        cleanupObsoleteDirectories(root, expectedDirs)
    }

    private fun failIfNeeded() {
        val issueLines = issues.get()
        if (issueLines.isEmpty()) {
            return
        }

        if (strictMode.get()) {
            throw GradleException(
                buildString {
                    appendLine("Strict mode is enabled and source collection reported issues:")
                    issueLines.forEach { appendLine(" - $it") }
                },
            )
        }

        logger.lifecycle(
            buildString {
                appendLine("Lenient mode: source collection reported issues")
                issueLines.forEach { appendLine(" - $it") }
            },
        )
    }

    private fun cleanupObsoleteDirectories(root: File, expectedDirectoryNames: Set<String>) {
        root.listFiles()
            ?.filter(File::isDirectory)
            ?.filterNot { it.name in expectedDirectoryNames }
            ?.forEach(File::deleteRecursively)
    }

    private fun extractJar(sourceJar: File, destinationDir: File) {
        destinationDir.deleteRecursively()
        destinationDir.mkdirs()
        fileSystemOperations.copy { spec ->
            spec.from(archiveOperations.zipTree(sourceJar))
            spec.into(destinationDir)
        }
    }
}
