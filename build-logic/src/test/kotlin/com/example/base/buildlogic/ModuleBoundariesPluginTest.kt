package com.example.base.buildlogic

import kotlin.test.Test
import kotlin.test.assertContains
import org.gradle.testkit.runner.GradleRunner
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class ModuleBoundariesPluginTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun fixture(dependencies: String = "", extraModule: String = ""): GradleRunner {
        val root = temporaryFolder.root
        root.resolve("settings.gradle.kts").writeText(
            """
            rootProject.name = "boundary-fixture"
            include(":app", ":domain", ":data", ":shared", ":composition", ":resources")
            $extraModule
            """.trimIndent()
        )
        root.resolve("build.gradle.kts").writeText(
            """
            plugins { id("base.module-boundaries") }
            subprojects { apply(plugin = "java-library") }
            $dependencies
            """.trimIndent()
        )
        return GradleRunner.create()
            .withProjectDir(root)
            .withPluginClasspath()
            .withArguments("verifyModuleBoundaries", "--stacktrace")
    }

    @Test
    fun `accepts legal dependency graph`() {
        fixture(
            """
            project(":app") { dependencies { add("implementation", project(":composition")) } }
            project(":composition") { dependencies { add("implementation", project(":data")) } }
            project(":data") { dependencies { add("implementation", project(":domain")) } }
            project(":domain") { dependencies { add("api", project(":shared")) } }
            """.trimIndent()
        ).build()
    }

    @Test
    fun `rejects app accessing data through test dependencies`() {
        val result = fixture(
            """project(":app") { dependencies { add("testImplementation", project(":data")) } }"""
        ).buildAndFail()
        assertContains(result.output, "Forbidden dependency: :app -> :data (testImplementation)")
    }

    @Test
    fun `rejects reversed layers even in compile only configuration`() {
        val result = fixture(
            """project(":domain") { dependencies { add("compileOnly", project(":data")) } }"""
        ).buildAndFail()
        assertContains(result.output, "Forbidden dependency: :domain -> :data (compileOnly)")
    }

    @Test
    fun `rejects forbidden dependency in an otherwise unused lazy configuration`() {
        val result = fixture(
            """
            project(":domain") {
                val forbidden = dependencies.project(mapOf("path" to ":data"))
                configurations.register("hidden") { dependencies.add(forbidden) }
            }
            """.trimIndent()
        ).buildAndFail()
        assertContains(result.output, "Forbidden dependency: :domain -> :data (hidden)")
    }

    @Test
    fun `new modules must explicitly declare their boundaries`() {
        val result = fixture(extraModule = """include(":unexpected")""").buildAndFail()
        assertContains(result.output, "Define boundaries for :unexpected")
    }

    @Test
    fun `module check also enforces graph boundaries`() {
        val result = fixture(
            """project(":shared") { dependencies { add("implementation", project(":domain")) } }"""
        ).withArguments(":shared:check").buildAndFail()
        assertContains(result.output, "Forbidden dependency: :shared -> :domain (implementation)")
    }
}
