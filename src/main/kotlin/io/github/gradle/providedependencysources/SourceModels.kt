package io.github.gradle.providedependencysources

import java.io.File

enum class IssueKind {
    MISSING_SOURCES,
    UNMAPPABLE_ARTIFACT,
}

data class CollectionIssue(
    val kind: IssueKind,
    val scope: String,
    val message: String,
)

data class SourceArtifact(
    val coordinate: String,
    val directoryName: String,
    val sourceJar: File,
)

data class CollectionResult(
    val artifacts: List<SourceArtifact>,
    val issues: List<CollectionIssue>,
)
