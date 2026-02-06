package io.github.gradle.providedependencysources

import kotlin.test.Test
import kotlin.test.assertEquals

class CoordinateDirectoryNameTest {
    @Test
    fun `builds expected directory name`() {
        val name = CoordinateDirectoryName.fromCoordinate(
            group = "org.apache.ant",
            name = "ant",
            version = "1.10.15",
        )

        assertEquals("org.apache.ant-ant-1.10.15", name)
    }

    @Test
    fun `sanitizes unsupported characters`() {
        val name = CoordinateDirectoryName.fromCoordinate(
            group = "org.example",
            name = "library core",
            version = "1.0+meta",
        )

        assertEquals("org.example-library_core-1.0_meta", name)
    }

    @Test
    fun `replaces non-ASCII characters with underscore`() {
        val name = CoordinateDirectoryName.fromCoordinate(
            group = "org.example",
            name = "lib\u00e9rary",
            version = "1.0",
        )

        assertEquals("org.example-lib_rary-1.0", name)
    }
}
