package io.github.gradle.providedependencysources

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.attributes.DocsType
import org.gradle.api.model.ObjectFactory
import java.io.File

internal class SourceArtifactsCollector(
    private val rootProject: Project,
    private val settingsConfigurations: List<Configuration>,
) {
    fun collect(extension: LibrarySourcesExtension): CollectionResult {
        if (!extension.enabled.get()) return CollectionResult(emptyList(), emptyList())

        val artifactsByCoordinate = linkedMapOf<String, SourceArtifact>()
        val issues = mutableListOf<CollectionIssue>()

        if (extension.includeProjectDependencies.get()) {
            rootProject.allprojects.forEach { project ->
                project.configurations
                    .filter { it.isCanBeResolved }
                    .filter { it.hasExternalDependencies() }
                    .forEach { configuration ->
                        val scope = "project:${project.path}:${configuration.name}"
                        val result = collectFromConfiguration(configuration, project.objects, scope)
                        mergeArtifacts(result, artifactsByCoordinate, issues)
                    }
            }
        }

        if (extension.includeProjectPlugins.get()) {
            rootProject.allprojects.forEach { project ->
                project.buildscript.configurations
                    .filter { it.isCanBeResolved }
                    .filter { it.hasExternalDependencies() }
                    .forEach { configuration ->
                        val scope = "buildscript:${project.path}:${configuration.name}"
                        val result = collectFromConfiguration(configuration, project.objects, scope)
                        mergeArtifacts(result, artifactsByCoordinate, issues)
                    }
            }
        }

        if (extension.includeSettingsPlugins.get()) {
            settingsConfigurations.forEach { configuration ->
                val scope = "settings:buildscript:${configuration.name}"
                val result = collectFromConfiguration(configuration, rootProject.objects, scope)
                mergeArtifacts(result, artifactsByCoordinate, issues)
            }
        }

        return CollectionResult(
            artifacts = artifactsByCoordinate.values.sortedBy { it.directoryName },
            issues = issues.sortedWith(compareBy({ it.scope }, { it.message })),
        )
    }

    private fun Configuration.hasExternalDependencies(): Boolean {
        return allDependencies.withType(ExternalModuleDependency::class.java).isNotEmpty()
    }

    private fun mergeArtifacts(
        result: CollectionResult,
        artifactsByCoordinate: MutableMap<String, SourceArtifact>,
        issues: MutableList<CollectionIssue>,
    ) {
        result.artifacts.forEach { artifact ->
            artifactsByCoordinate.putIfAbsent(artifact.coordinate, artifact)
        }
        issues.addAll(result.issues)
    }
}

internal fun collectFromConfiguration(
    configuration: Configuration,
    objects: ObjectFactory,
    scope: String,
): CollectionResult {
    val expectedModuleIds = linkedMapOf<ModuleComponentIdentifier, String>()
    val artifacts = mutableListOf<SourceArtifact>()
    val issues = mutableListOf<CollectionIssue>()

    val runtimeArtifacts = configuration.incoming.artifactView { view ->
        view.lenient(true)
    }.artifacts.artifacts

    runtimeArtifacts.forEach { artifact ->
        val moduleId = artifact.id.componentIdentifier as? ModuleComponentIdentifier ?: return@forEach
        if (artifact.file.extension == "jar" && moduleId.shouldCollectSources()) {
            expectedModuleIds.putIfAbsent(moduleId, moduleId.coordinate())
        }
    }

    val sourceArtifactCollection = configuration.incoming.artifactView { view ->
        view.withVariantReselection()
        view.attributes { container ->
            container.attribute(
                DocsType.DOCS_TYPE_ATTRIBUTE,
                objects.named(DocsType::class.java, DocsType.SOURCES),
            )
        }
        view.lenient(true)
    }.artifacts

    sourceArtifactCollection.failures.forEach { failure ->
        issues += CollectionIssue(
            kind = IssueKind.MISSING_SOURCES,
            scope = scope,
            message = "Failed to resolve one or more source artifacts: ${failure.message}",
        )
    }

    val sourceArtifacts = sourceArtifactCollection.artifacts

    val sourceModuleIds = mutableSetOf<ModuleComponentIdentifier>()
    sourceArtifacts.forEach { artifactResult ->
        val moduleId = artifactResult.id.componentIdentifier as? ModuleComponentIdentifier ?: return@forEach

        if (artifactResult.file.extension != "jar") {
            issues += CollectionIssue(
                kind = IssueKind.UNMAPPABLE_ARTIFACT,
                scope = scope,
                message = "Resolved source artifact is not a jar for ${moduleId.coordinate()}: ${artifactResult.file.name}",
            )
            return@forEach
        }

        val coordinate = moduleId.coordinate()
        artifacts += SourceArtifact(
            coordinate = coordinate,
            directoryName = CoordinateDirectoryName.fromCoordinate(moduleId.group, moduleId.module, moduleId.version),
            sourceJar = artifactResult.file,
        )
        sourceModuleIds += moduleId
    }

    expectedModuleIds.keys
        .filterNot(sourceModuleIds::contains)
        .forEach { missingModule ->
            issues += CollectionIssue(
                kind = IssueKind.MISSING_SOURCES,
                scope = scope,
                message = "No sources artifact found for ${missingModule.coordinate()}",
            )
        }

    return CollectionResult(
        artifacts = artifacts.distinctBy { it.coordinate },
        issues = issues,
    )
}

private fun ModuleComponentIdentifier.coordinate(): String = "$group:$module:$version"

private fun ModuleComponentIdentifier.shouldCollectSources(): Boolean {
    // Guava depends on an intentionally empty placeholder module that has no published sources.
    // Treating it like a regular module produces unavoidable false-positive failures.
    return !(group == "com.google.guava" &&
        module == "listenablefuture" &&
        version == "9999.0-empty-to-avoid-conflict-with-guava")
}

internal fun mapArtifactsByJarPath(artifacts: List<SourceArtifact>): Map<String, String> {
    return artifacts
        .sortedBy { it.coordinate }
        .associate { artifact -> artifact.sourceJar.absolutePath to artifact.directoryName }
}

internal fun mapArtifactsByCoordinate(artifacts: List<SourceArtifact>): Map<String, String> {
    val directories = mutableMapOf<String, String>()
    return artifacts.sortedBy { it.coordinate }.associate { artifact ->
        val previous = directories.putIfAbsent(artifact.directoryName, artifact.coordinate)
        require(previous == null || previous == artifact.coordinate) {
            "Source directory collision: $previous and ${artifact.coordinate} both map to ${artifact.directoryName}"
        }
        artifact.coordinate to artifact.directoryName
    }
}

internal fun mapJarFiles(artifacts: List<SourceArtifact>): List<File> {
    return artifacts
        .sortedBy { it.coordinate }
        .map { it.sourceJar }
}
