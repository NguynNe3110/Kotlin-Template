package com.example.base.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Validates a small dependency graph without producing output")
abstract class VerifyModuleBoundaries : DefaultTask() {
    @get:Input
    abstract val modules: ListProperty<String>

    @get:Input
    abstract val edges: ListProperty<String>

    @TaskAction
    fun verify() {
        val allowed = mapOf(
            ":app" to setOf(":domain", ":composition", ":shared", ":resources"),
            ":composition" to setOf(":data", ":domain", ":shared"),
            ":data" to setOf(":domain", ":shared"),
            ":domain" to setOf(":shared"),
            ":resources" to emptySet(),
            ":shared" to emptySet()
        )
        val violations = modules.get().filter { it !in allowed }.map { "Define boundaries for $it" } +
            edges.get().mapNotNull { edge ->
                val (source, target, configuration) = edge.split('|')
                if (source == target || target in allowed[source].orEmpty()) {
                    null
                } else {
                    "Forbidden dependency: $source -> $target ($configuration)"
                }
            }
        if (violations.isNotEmpty()) throw GradleException(violations.joinToString("\n"))
    }
}
