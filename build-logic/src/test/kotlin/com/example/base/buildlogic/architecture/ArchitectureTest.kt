package com.example.base.buildlogic.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.verify.assertTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class ArchitectureTest {
    @Test
    fun `every configured production module has sources`() {
        modules.forEach { module ->
            assertTrue(production.any { it.moduleName == module }, "No sources scanned in $module")
        }
    }

    @Test
    fun `package declarations match source directories including tests`() {
        allFiles.forEach { file ->
            val path = File(file.path).invariantSeparatorsPath
            val sourcePath = path.substringAfter("/java/", path.substringAfter("/kotlin/"))
            val expected = sourcePath.substringBeforeLast('/').replace('/', '.')
            assertTrue(file.packagee?.name == expected, "${file.path}: expected package $expected")
        }
    }

    @Test
    fun `each module owns its package namespace`() {
        allFiles.assertTrue { file ->
            val expected = if (file.moduleName == "app") PREFIX else "$PREFIX.${file.moduleName}"
            val actual = file.packagee?.name.orEmpty()
            actual == expected || actual.startsWith("$expected.")
        }
    }

    @Suppress("NestedBlockDepth") // Include the file and dependency in every diagnostic.
    @Test
    fun `source imports follow the module dependency graph`() {
        allFiles.forEach { file ->
            file.imports.filter { it.name.startsWith("$PREFIX.") }.forEach { imported ->
                val target = imported.name.removePrefix("$PREFIX.").substringBefore('.')
                    .let { if (it in modules && it != "app") it else "app" }
                assertTrue(
                    target == file.moduleName || target in allowed.getValue(file.moduleName),
                    "${file.path}: ${imported.name} crosses ${file.moduleName} -> $target"
                )
            }
        }
    }

    @Test
    fun `domain shared and data remain independent of Android and DI frameworks`() {
        production.filter { it.moduleName in setOf("domain", "shared", "data") }
            .assertNoImports("android", "androidx", "dagger", "javax.inject")
    }

    @Test
    fun `domain and shared do not depend on network or storage SDKs`() {
        production.filter { it.moduleName in setOf("domain", "shared") }
            .assertNoImports("retrofit2", "okhttp3", "com.google.gson", "io.ktor", "com.google.firebase", "io.github.jan")
    }

    @Test
    fun `app uses domain contracts rather than network SDKs or data implementations`() {
        allFiles.filter { it.moduleName == "app" }
            .assertNoImports("$PREFIX.data", "retrofit2", "okhttp3", "com.google.gson")
    }

    @Test
    fun `presentation cannot depend on composition wiring or app DI entry points`() {
        production.filter { it.packagee?.name?.startsWith("$PREFIX.ui.") == true }
            .assertNoImports("$PREFIX.composition", "$PREFIX.di")
    }

    @Test
    fun `view models do not own navigation controllers or Android contexts`() {
        production.filter { it.name.removeSuffix(".kt").endsWith("ViewModel") }
            .assertNoImports("android.content.Context", "android.app.Application", "androidx.navigation")
    }

    @Test
    fun `view models reside in presentation and use the ViewModel suffix`() {
        productionScope.classes().filter {
            it.hasParentClassWithName("ViewModel", "BaseViewModel")
        }.assertTrue {
            it.name.endsWith("ViewModel") && it.resideInPackage("$PREFIX.ui..")
        }
    }

    @Test
    fun `concrete view models have a dedicated test class`() {
        val testNames = testScope.classes().map { it.name }.toSet()
        productionScope.classes().filter { it.name.endsWith("ViewModel") && !it.hasAbstractModifier }
            .assertTrue { "${it.name}Test" in testNames }
    }

    @Test
    fun `use cases reside in domain and have test source references`() {
        val tests = testScope.files.filter { it.moduleName == "domain" }
        productionScope.classes().filter { it.name.endsWith("UseCase") && !it.hasAbstractModifier }
            .assertTrue { useCase ->
                useCase.resideInPackage("$PREFIX.domain.usecase..") &&
                    tests.any { test ->
                        val samePackage = test.packagee?.name == useCase.containingFile.packagee?.name
                        (samePackage || test.hasImportWithName(requireNotNull(useCase.fullyQualifiedName))) &&
                            Regex("\\b${useCase.name}\\s*\\(").containsMatchIn(test.text)
                    }
            }
    }

    @Test
    fun `application code uses structured concurrency and the shared logging abstraction`() {
        production.assertNoImports("kotlinx.coroutines.GlobalScope", "android.util.Log")
    }

    @Test
    fun `production imports do not depend on test frameworks`() {
        production.assertNoImports("org.junit", "kotlin.test", "org.robolectric", "okhttp3.mockwebserver", "kotlinx.coroutines.test")
    }

    @Test
    fun `wildcard imports cannot hide dependency boundaries`() {
        allFiles.assertTrue { file -> file.imports.none { it.isWildcard } }
    }

    private fun List<KoFileDeclaration>.assertNoImports(vararg packages: String) {
        forEach { file ->
            file.imports.forEach { imported ->
                assertTrue(
                    packages.none { imported.name == it || imported.name.startsWith("$it.") },
                    "${file.path}: forbidden import ${imported.name}"
                )
            }
        }
    }

    companion object {
        private const val PREFIX = "com.example.base"
        private val modules = listOf("app", "composition", "data", "domain", "resources", "shared")
        private val root = File(requireNotNull(System.getProperty("architecture.root")))
        private fun directories(tests: Boolean) = modules.flatMap { module ->
            root.resolve("$module/src").listFiles().orEmpty()
                .filter { it.isDirectory && it.name.contains("test", ignoreCase = true) == tests }
                .flatMap { sourceSet -> listOf("java", "kotlin").map { sourceSet.resolve(it) } }
                .filter { it.isDirectory }
        }.map { it.relativeTo(root).invariantSeparatorsPath }

        private val productionScope = Konsist.scopeFromDirectories(directories(tests = false))
        private val testScope = Konsist.scopeFromDirectories(directories(tests = true))
        private val production = productionScope.files
        private val allFiles = production + testScope.files
        private val allowed = mapOf(
            "app" to setOf("domain", "composition", "shared", "resources"),
            "composition" to setOf("data", "domain", "shared"),
            "data" to setOf("domain", "shared"),
            "domain" to setOf("shared"),
            "resources" to emptySet(),
            "shared" to emptySet()
        )
    }
}
