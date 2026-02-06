package io.github.gradle.providedependencysources

internal object CoordinateDirectoryName {
    fun fromCoordinate(group: String, name: String, version: String): String {
        return listOf(group, name, version).joinToString("-") { sanitizeSegment(it) }
    }

    private fun sanitizeSegment(value: String): String {
        return value.map { ch -> if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '.' || ch == '_' || ch == '-') ch else '_' }
            .joinToString("")
    }
}
