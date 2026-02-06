package io.github.gradle.providedependencysources

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.tasks.TaskProvider

class DependencySourcesPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        RuntimeConstraints.verify()

        val rootProject = project.rootProject
        val extension = ensureExtension(rootProject)

        if (project == rootProject) {
            configureRootProject(rootProject, extension)
        }
    }

    private fun ensureExtension(rootProject: Project): LibrarySourcesExtension {
        val existing = rootProject.extensions.findByType(LibrarySourcesExtension::class.java)
        if (existing != null) {
            return existing
        }

        val extension = rootProject.extensions.create(EXTENSION_NAME, LibrarySourcesExtension::class.java)
        extension.outputDir.convention(rootProject.layout.projectDirectory.dir(".library.sources"))
        extension.ignoredIssueIds.convention(
            rootProject.providers.gradleProperty(IGNORE_ISSUE_IDS_PROPERTY)
                .map(::parseIgnoredIssueIds)
                .orElse(emptySet()),
        )
        return extension
    }

    private fun configureRootProject(
        rootProject: Project,
        extension: LibrarySourcesExtension,
    ) {
        val settingsConfigurations: List<Configuration> = rootProject.gradle.extensions.extraProperties
            .takeIf { it.has(SETTINGS_CONFIGURATIONS_KEY) }
            ?.get(SETTINGS_CONFIGURATIONS_KEY)
            .let { value ->
                (value as? List<*>)?.filterIsInstance<Configuration>().orEmpty()
            }

        val settingsCollectionResult = settingsConfigurations.takeIf { it.isNotEmpty() }?.let { configurations ->
            val artifactsByCoordinate = linkedMapOf<String, SourceArtifact>()
            val issues = mutableListOf<CollectionIssue>()
            configurations.forEach { configuration ->
                val result = collectFromConfiguration(
                    configuration = configuration,
                    objects = rootProject.objects,
                    scope = "settings:buildscript:${configuration.name}",
                )
                result.artifacts.forEach { artifact ->
                    artifactsByCoordinate.putIfAbsent(artifact.coordinate, artifact)
                }
                issues += result.issues
            }
            CollectionResult(
                artifacts = artifactsByCoordinate.values.sortedBy { it.directoryName },
                issues = issues.sortedWith(compareBy({ it.scope }, { it.message })),
            )
        }

        val collector = SourceArtifactsCollector(rootProject, settingsCollectionResult)
        val resultProvider = rootProject.providers.provider { collector.collect(extension) }

        val artifactsProvider = resultProvider.map(CollectionResult::artifacts)
        val issuesProvider = resultProvider.map(CollectionResult::issues)

        val syncTask = registerSyncTask(rootProject, extension, artifactsProvider, issuesProvider)
        registerReportTask(rootProject, extension, artifactsProvider, issuesProvider)

        rootProject.gradle.projectsEvaluated {
            if (!extension.enabled.get()) {
                return@projectsEvaluated
            }

            val lifecycleNames = extension.lifecycleTaskNames.get()
            rootProject.allprojects.forEach { targetProject ->
                targetProject.tasks
                    .matching { task -> task.name in lifecycleNames }
                    .configureEach { task -> task.dependsOn(syncTask) }
            }
        }
    }

    private fun registerSyncTask(
        rootProject: Project,
        extension: LibrarySourcesExtension,
        artifactsProvider: org.gradle.api.provider.Provider<List<SourceArtifact>>,
        issuesProvider: org.gradle.api.provider.Provider<List<CollectionIssue>>,
    ): TaskProvider<SyncLibrarySourcesTask> {
        return rootProject.tasks.register(SYNC_TASK_NAME, SyncLibrarySourcesTask::class.java) { task ->
            task.group = "library sources"
            task.description = "Resolves and extracts dependency/plugin sources into .library.sources"

            task.pluginEnabled.convention(extension.enabled)
            task.ignoredIssueIds.convention(extension.ignoredIssueIds)
            task.outputDir.convention(extension.outputDir)

            task.sourceJars.from(artifactsProvider.map(::mapJarFiles))
            task.jarPathToDirectoryName.convention(artifactsProvider.map(::mapArtifactsByJarPath))
            task.coordinateToDirectoryName.convention(artifactsProvider.map(::mapArtifactsByCoordinate))
            task.issueIdToDescription.convention(issuesProvider.map(::mapIssueIdToDescription))
        }
    }

    private fun registerReportTask(
        rootProject: Project,
        extension: LibrarySourcesExtension,
        artifactsProvider: org.gradle.api.provider.Provider<List<SourceArtifact>>,
        issuesProvider: org.gradle.api.provider.Provider<List<CollectionIssue>>,
    ) {
        rootProject.tasks.register(REPORT_TASK_NAME, LibrarySourcesReportTask::class.java) { task ->
            task.group = "library sources"
            task.description = "Writes a report about resolved dependency/plugin source artifacts"
            task.pluginEnabled.convention(extension.enabled)
            task.coordinateToDirectoryName.convention(artifactsProvider.map(::mapArtifactsByCoordinate))
            task.issueIdToDescription.convention(issuesProvider.map(::mapIssueIdToDescription))
            task.reportFile.convention(rootProject.layout.buildDirectory.file("reports/library-sources/report.txt"))
        }
    }
}
