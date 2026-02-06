package io.github.gradle.providedependencysources

import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.file.DirectoryProperty
import javax.inject.Inject

abstract class LibrarySourcesExtension @Inject constructor(objects: ObjectFactory) {
    val enabled: Property<Boolean> = objects.property(Boolean::class.java).convention(true)
    val outputDir: DirectoryProperty = objects.directoryProperty()
    val ignoredIssueIds: SetProperty<String> = objects.setProperty(String::class.java).convention(emptySet())
    val includeProjectDependencies: Property<Boolean> = objects.property(Boolean::class.java).convention(true)
    val includeProjectPlugins: Property<Boolean> = objects.property(Boolean::class.java).convention(true)
    val includeSettingsPlugins: Property<Boolean> = objects.property(Boolean::class.java).convention(true)
    val lifecycleTaskNames: SetProperty<String> =
        objects.setProperty(String::class.java).convention(setOf("help", "assemble", "check", "build"))
}
