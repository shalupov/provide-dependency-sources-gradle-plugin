package io.github.gradle.providedependencysources

import kotlin.test.Test
import kotlin.test.assertEquals
import java.io.File
import kotlin.test.assertTrue

class SourceArtifactsMappingTest {
    @Test
    fun `distinct coordinates cannot silently overwrite one mirror directory`() {
        val artifacts = listOf(
            SourceArtifact("org.example:foo-bar:1", "org.example-foo-bar-1", File("one.jar")),
            SourceArtifact("org.example-foo:bar:1", "org.example-foo-bar-1", File("two.jar")),
        )
        val failure = kotlin.test.assertFailsWith<IllegalArgumentException> { mapArtifactsByCoordinate(artifacts) }
        artifacts.forEach { assertTrue(failure.message.orEmpty().contains(it.coordinate)) }
    }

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
    fun `maps issues into stable ids and descriptions`() {
        val issues = listOf(
            CollectionIssue(IssueKind.MISSING_SOURCES, "scopeB", "messageB"),
            CollectionIssue(IssueKind.UNMAPPABLE_ARTIFACT, "scopeA", "messageA"),
        )

        val mapped = mapIssueIdToDescription(issues)
        assertEquals(2, mapped.size)
        assertTrue(mapped.values.contains("UNMAPPABLE_ARTIFACT:scopeA:messageA"))
        assertTrue(mapped.values.contains("MISSING_SOURCES:scopeB:messageB"))
    }

    @Test
    fun `parses and evaluates ignored issue ids`() {
        val issues = listOf(
            CollectionIssue(IssueKind.MISSING_SOURCES, "scopeB", "messageB"),
            CollectionIssue(IssueKind.UNMAPPABLE_ARTIFACT, "scopeA", "messageA"),
        )
        val issueMap = mapIssueIdToDescription(issues)
        val firstId = issueMap.keys.first()
        val parsedIgnored = parseIgnoredIssueIds("  $firstId , unknown-id ; ")
        val evaluation = evaluateIgnoredIssues(issueMap, parsedIgnored)

        assertEquals(1, evaluation.remaining.size)
        assertTrue(evaluation.unknownIgnoredIds.contains("unknown-id"))
    }
}
