package io.github.gradle.providedependencysources

import org.gradle.api.Plugin
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.initialization.Settings

class DependencySourcesSettingsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        RuntimeConstraints.verify()

        settings.gradle.beforeProject { project ->
            project.pluginManager.apply(PROJECT_PLUGIN_ID)
        }

        settings.gradle.settingsEvaluated { configuredSettings ->
            val settingsConfigurations = configuredSettings.buildscript.configurations
                .filter { it.isCanBeResolved }
                .filter { configuration ->
                    configuration.allDependencies.withType(ExternalModuleDependency::class.java).isNotEmpty()
                }
                .toList()

            configuredSettings.gradle.extensions.extraProperties
                .set(SETTINGS_CONFIGURATIONS_KEY, settingsConfigurations)
        }
    }
}
