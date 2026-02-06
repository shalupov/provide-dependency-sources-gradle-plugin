package io.github.gradle.providedependencysources

private val coordinateRegex = Regex("""([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):([A-Za-z0-9+_.-]+)""")

data class IssueEvaluation(
    val remaining: Map<String, String>,
    val unknownIgnoredIds: Set<String>,
)

internal fun parseIgnoredIssueIds(raw: String): Set<String> {
    return raw
        .split(',', ';', '\n', '\r', '\t', ' ')
        .map(String::trim)
        .filter(String::isNotEmpty)
        .toSet()
}

internal fun issueCanonicalText(issue: CollectionIssue): String {
    return "${issue.kind}:${issue.scope}:${issue.message}"
}

internal fun issueId(issue: CollectionIssue): String {
    val kindToken = issue.kind.name.lowercase().replace('_', '-')
    val coordinateMatch = coordinateRegex.find(issue.message)
    val artifactToken = coordinateMatch
        ?.let { match ->
            val artifact = sanitizeToken(match.groupValues[2])
            val version = sanitizeToken(match.groupValues[3])
            "$artifact-$version"
        }
        ?: "unknown-artifact"
    val scopeToken = sanitizeToken(issue.scope).ifEmpty { "unknown-scope" }
    val composed = "$kindToken-$artifactToken-$scopeToken"
    return sanitizeToken(composed).ifEmpty { "$kindToken-issue" }
}

internal fun mapIssueIdToDescription(issues: List<CollectionIssue>): Map<String, String> {
    val result = linkedMapOf<String, String>()
    val usedIds = mutableSetOf<String>()
    issues.sortedWith(compareBy({ it.scope }, { it.kind.name }, { it.message })).forEach { issue ->
        val baseId = issueId(issue)
        var candidate = baseId
        var suffix = 2
        while (candidate in usedIds) {
            candidate = "$baseId-$suffix"
            suffix += 1
        }
        usedIds += candidate
        result[candidate] = issueCanonicalText(issue)
    }
    return result
}

internal fun evaluateIgnoredIssues(
    issueIdToDescription: Map<String, String>,
    ignoredIds: Set<String>,
): IssueEvaluation {
    val normalizedIgnoredIds = ignoredIds.map(String::trim).filter(String::isNotEmpty).toSet()
    val remaining = issueIdToDescription
        .filterKeys { issueId -> issueId !in normalizedIgnoredIds }
        .toSortedMap()
    val unknownIgnoredIds = normalizedIgnoredIds
        .filter { issueId -> issueId !in issueIdToDescription.keys }
        .toSortedSet()
    return IssueEvaluation(
        remaining = remaining,
        unknownIgnoredIds = unknownIgnoredIds,
    )
}

private fun sanitizeToken(value: String): String {
    return value
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
}
