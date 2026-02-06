package io.github.gradle.providedependencysources

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IssueHandlingTest {
    @Test
    fun `issue id is stable and human readable`() {
        val issue = CollectionIssue(
            kind = IssueKind.MISSING_SOURCES,
            scope = "project::runtimeClasspath",
            message = "No sources artifact found for org.example:lib:1.0",
        )

        val first = issueId(issue)
        val second = issueId(issue)
        assertEquals(first, second)
        assertEquals("missing-sources-lib-1-0-project-runtimeclasspath", first)
    }

    @Test
    fun `parse ignored issue ids supports multiple separators`() {
        val parsed = parseIgnoredIssueIds("a,b; c\nd\te")
        assertEquals(setOf("a", "b", "c", "d", "e"), parsed)
    }

    @Test
    fun `evaluation keeps unignored and reports unknown ids`() {
        val issueMap = mapOf(
            "id-a" to "MISSING_SOURCES:scopeA:messageA",
            "id-b" to "UNMAPPABLE_ARTIFACT:scopeB:messageB",
        )

        val evaluation = evaluateIgnoredIssues(issueMap, setOf("id-a", "unknown"))

        assertEquals(mapOf("id-b" to "UNMAPPABLE_ARTIFACT:scopeB:messageB"), evaluation.remaining)
        assertTrue(evaluation.unknownIgnoredIds.contains("unknown"))
    }

    @Test
    fun `duplicate base issue ids get suffixed`() {
        val issues = listOf(
            CollectionIssue(IssueKind.MISSING_SOURCES, "project::runtimeClasspath", "No sources artifact found for g:a:1"),
            CollectionIssue(IssueKind.MISSING_SOURCES, "project::runtimeClasspath", "No sources artifact found for g:a:1"),
        )

        val mapped = mapIssueIdToDescription(issues)
        assertEquals(2, mapped.size)
        assertTrue(mapped.keys.contains("missing-sources-a-1-project-runtimeclasspath"))
        assertTrue(mapped.keys.contains("missing-sources-a-1-project-runtimeclasspath-2"))
    }
}
