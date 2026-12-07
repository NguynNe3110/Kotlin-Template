package com.example.base.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.dsl.Lint
import com.diffplug.gradle.spotless.SpotlessExtension
import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.plugins.JavaBasePlugin
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register

class QualityConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        require(this == rootProject) { "Apply base.quality to the root project only" }
        pluginManager.apply(JavaBasePlugin::class.java)
        pluginManager.apply("base.module-boundaries")
        pluginManager.apply("com.diffplug.spotless")
        pluginManager.apply("io.gitlab.arturbosch.detekt")
        val versions = extensions.getByType<VersionCatalogsExtension>().named("libs")

        subprojects {
            pluginManager.withPlugin("com.android.application") {
                extensions.configure<ApplicationExtension> { lint.configureQuality() }
            }
            pluginManager.withPlugin("com.android.library") {
                extensions.configure<LibraryExtension> { lint.configureQuality() }
            }
        }

        extensions.configure<SpotlessExtension> {
            kotlin {
                target("**/src/**/*.kt")
                targetExclude("**/build/**", "**/.gradle/**")
                ktlint(versions.findVersion("ktlint").get().requiredVersion)
                trimTrailingWhitespace()
                endWithNewline()
            }
            kotlinGradle {
                target("**/*.gradle.kts")
                targetExclude("**/build/**", "**/.gradle/**")
                ktlint(versions.findVersion("ktlint").get().requiredVersion)
                trimTrailingWhitespace()
                endWithNewline()
            }
        }
        extensions.configure<DetektExtension> {
            toolVersion = versions.findVersion("detekt").get().requiredVersion
        }
        tasks.register<Detekt>("detektCheck") {
            group = "verification"
            description = "Analyzes Kotlin production, test and build logic sources."
            setSource(
                fileTree(rootDir) {
                    include("**/*.kt", "**/*.kts")
                    exclude("**/build/**", "**/bin/**", "**/.gradle/**", "**/.idea/**", "**/.kotlin/**")
                }
            )
            config.setFrom(file("build-logic/config/detekt.yml"))
            buildUponDefaultConfig = true
            ignoreFailures = false
            reports {
                html.required.set(true)
                xml.required.set(true)
                sarif.required.set(true)
            }
        }
        // Keep the standard entry point equivalent to the explicitly named CI check.
        tasks.named("detekt") { dependsOn("detektCheck") }
        tasks.register("architectureCheck") {
            group = "verification"
            description = "Checks source architecture, packages and test contracts with Konsist."
            dependsOn(gradle.includedBuild("build-logic").task(":architectureTest"))
            dependsOn("verifyModuleBoundaries")
        }
        tasks.register("unitTest") {
            group = "verification"
            description = "Runs JVM, composition and both app debug flavor test suites."
            dependsOn(":shared:test", ":domain:test", ":data:test", ":composition:testDebugUnitTest")
            dependsOn(":app:testDevDebugUnitTest", ":app:testProdDebugUnitTest")
        }
        tasks.register("lintCheck") {
            group = "verification"
            description = "Runs Android lint for both app debug flavors and Android libraries."
            dependsOn(":app:lintDevDebug", ":app:lintProdDebug", ":composition:lintDebug", ":resources:lintDebug")
        }
        tasks.register("assembleCheck") {
            group = "verification"
            description = "Compiles and packages both app debug flavors."
            dependsOn(":app:assembleDevDebug", ":app:assembleProdDebug")
        }
        tasks.register("buildLogicCheck") {
            group = "verification"
            description = "Tests convention plugins and validates Gradle task properties."
            dependsOn(gradle.includedBuild("build-logic").task(":test"))
            dependsOn(gradle.includedBuild("build-logic").task(":validatePlugins"))
        }
        tasks.register("qualityCheck") {
            group = "verification"
            description = "Runs all quality gates used by CI without requiring an emulator or production endpoint."
            dependsOn("spotlessCheck", "detektCheck", "architectureCheck", "unitTest")
            dependsOn("lintCheck", "assembleCheck", "buildLogicCheck")
        }
        tasks.named("check") { dependsOn("qualityCheck") }
    }
}

private fun Lint.configureQuality() {
    abortOnError = true
    checkDependencies = true
    checkTestSources = true
    // An incompatible/crashing custom detector must not silently turn a gate green.
    error += setOf("ObsoleteLintCustomCheck", "LintError")
    htmlReport = true
    xmlReport = true
    sarifReport = true
}
