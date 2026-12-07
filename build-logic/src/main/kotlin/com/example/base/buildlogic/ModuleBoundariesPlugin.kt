package com.example.base.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType

class ModuleBoundariesPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        require(this == rootProject) { "Apply base.module-boundaries to the root project only" }
        val verification = tasks.register<VerifyModuleBoundaries>("verifyModuleBoundaries") {
            group = "verification"
            description = "Rejects forbidden project dependencies in every configuration, including tests."
            modules.set(subprojects.map { it.path })
            edges.convention(emptyList())
        }
        subprojects {
            tasks.matching { it.name == "check" }.configureEach { dependsOn(verification) }
        }
        // Snapshot after configuration, including lazy buckets that no build task resolves.
        gradle.projectsEvaluated {
            val declaredEdges = target.subprojects.flatMap { module ->
                module.configurations.flatMap { configuration ->
                    configuration.dependencies.withType<ProjectDependency>().map { dependency ->
                        "${module.path}|${dependency.path}|${configuration.name}"
                    }
                }
            }
            verification.configure { edges.set(declaredEdges) }
        }
    }
}
