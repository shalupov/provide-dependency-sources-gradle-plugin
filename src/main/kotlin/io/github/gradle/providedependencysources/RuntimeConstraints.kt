package io.github.gradle.providedependencysources

import org.gradle.api.GradleException
import org.gradle.api.JavaVersion
import org.gradle.util.GradleVersion

internal object RuntimeConstraints {
    private val minimumGradle: GradleVersion = GradleVersion.version("9.3.1")

    fun verify() {
        val currentGradle = GradleVersion.current()
        if (currentGradle < minimumGradle) {
            throw GradleException(
                "${PROJECT_PLUGIN_ID} requires Gradle ${minimumGradle.version}+, current is ${currentGradle.version}",
            )
        }

        if (!JavaVersion.current().isCompatibleWith(JavaVersion.toVersion("25"))) {
            throw GradleException(
                "${PROJECT_PLUGIN_ID} requires Java 25+, current is ${JavaVersion.current()}",
            )
        }
    }
}
