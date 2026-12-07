plugins {
    `kotlin-dsl`
}

group = "com.example.base.buildlogic"

dependencies {
    compileOnly(libs.android.gradle.plugin)
    implementation(libs.spotless.gradle.plugin)
    implementation(libs.detekt.gradle.plugin)
    testImplementation(kotlin("test-junit"))
    testImplementation(gradleTestKit())
    testImplementation(libs.konsist)
}

gradlePlugin {
    plugins {
        register("quality") {
            id = "base.quality"
            implementationClass = "com.example.base.buildlogic.QualityConventionPlugin"
        }
        register("moduleBoundaries") {
            id = "base.module-boundaries"
            implementationClass = "com.example.base.buildlogic.ModuleBoundariesPlugin"
        }
    }
}

tasks.validatePlugins {
    enableStricterValidation = true
    failOnWarning = true
}

tasks.test {
    exclude("**/architecture/**")
}

val architectureTest by tasks.registering(Test::class) {
    group = "verification"
    description = "Checks application packages, imports and architecture contracts."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    include("**/architecture/*Test.class")

    val applicationRoot = layout.projectDirectory.dir("..")
    val applicationSources = fileTree(applicationRoot) {
        listOf("app", "composition", "data", "domain", "resources", "shared").forEach { module ->
            include("$module/src/**/*.kt")
        }
    }
    // Source edits must invalidate this task even when the test class is unchanged.
    inputs.files(applicationSources).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("architecture.root", applicationRoot.asFile.absolutePath)
    workingDir(applicationRoot.asFile)
}

tasks.check {
    dependsOn(architectureTest)
}
