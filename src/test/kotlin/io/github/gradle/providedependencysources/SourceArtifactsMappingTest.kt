package io.github.gradle.providedependencysources

import kotlin.test.Test
import kotlin.test.assertEquals
import java.io.File

class SourceArtifactsMappingTest {
    @Test
    fun `maps artifacts to deterministic structures`() {
        val artifacts = listOf(
            SourceArtifact(
                coordinate = "b:b:1",
                directoryName = "b-b-1",
                sourceJar = File("/tmp/b.jar"),
            ),
            SourceArtifact(
                coordinate = "a:a:1",
                directoryName = "a-a-1",
                sourceJar = File("/tmp/a.jar"),
            ),
        )

        assertEquals(
            mapOf(
                "a:a:1" to "a-a-1",
                "b:b:1" to "b-b-1",
            ),
            mapArtifactsByCoordinate(artifacts),
        )

        assertEquals(
            mapOf(
                "/tmp/a.jar" to "a-a-1",
                "/tmp/b.jar" to "b-b-1",
            ),
            mapArtifactsByJarPath(artifacts),
        )
    }

    @Test
    fun `maps issues into stable strings`() {
        val issues = listOf(
            CollectionIssue(IssueKind.MISSING_SOURCES, "scopeB", "messageB"),
            CollectionIssue(IssueKind.UNMAPPABLE_ARTIFACT, "scopeA", "messageA"),
        )

        assertEquals(
            listOf(
                "UNMAPPABLE_ARTIFACT:scopeA:messageA",
                "MISSING_SOURCES:scopeB:messageB",
            ),
            mapIssues(issues),
        )
    }
}
