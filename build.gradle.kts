import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm") version "2.3.10"
    `java-gradle-plugin`
    `maven-publish`
}

group = "io.github.gradle.provide.dependency.sources"
version = providers.gradleProperty("version").orElse("0.1.0").get()

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

val functionalTestSourceSet = sourceSets.create("functionalTest") {
    compileClasspath += sourceSets.main.get().output + configurations.testRuntimeClasspath.get()
    runtimeClasspath += output + compileClasspath
}

configurations[functionalTestSourceSet.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[functionalTestSourceSet.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

dependencies {
    implementation(gradleApi())

    testImplementation(kotlin("test"))
    testImplementation(gradleTestKit())

    "functionalTestImplementation"(kotlin("test"))
    "functionalTestImplementation"(gradleTestKit())
}

gradlePlugin {
    testSourceSets(functionalTestSourceSet)
    plugins {
        create("dependencySourcesProjectPlugin") {
            id = "io.github.gradle-provide-dependency-sources"
            implementationClass = "io.github.gradle.providedependencysources.DependencySourcesPlugin"
            displayName = "Gradle Provide Dependency Sources"
            description = "Downloads and extracts dependency/plugin sources into .library.sources"
        }
        create("dependencySourcesSettingsPlugin") {
            id = "io.github.gradle-provide-dependency-sources.settings"
            implementationClass = "io.github.gradle.providedependencysources.DependencySourcesSettingsPlugin"
            displayName = "Gradle Provide Dependency Sources Settings"
            description = "Auto-applies and configures dependency sources plugin for all projects"
        }
    }
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        allWarningsAsErrors.set(true)
        jvmTarget.set(JvmTarget.JVM_25)
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        exceptionFormat = TestExceptionFormat.FULL
        events("failed", "skipped")
    }
}

val functionalTest = tasks.register<Test>("functionalTest") {
    // Gradle TestKit loads native-platform in the test worker on Java 25.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    description = "Runs functional tests using Gradle TestKit"
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = functionalTestSourceSet.output.classesDirs
    classpath = functionalTestSourceSet.runtimeClasspath
    shouldRunAfter(tasks.test)
}

tasks.named("check") {
    dependsOn(functionalTest)
}

publishing {
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/shalupov/provide-dependency-sources-gradle-plugin")
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR"))
                    .orNull
                password = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN"))
                    .orNull
            }
        }
    }
}
