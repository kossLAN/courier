import com.diffplug.gradle.spotless.SpotlessExtension
import org.gradle.api.tasks.testing.Test

plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baseline.profile) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.paparazzi) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.spotless)
}

configure<SpotlessExtension> {
    kotlin {
        target(
            "app/src/**/*.kt",
            "benchmark/src/**/*.kt",
            "build-logic/convention/src/**/*.kt",
            "core/*/src/**/*.kt",
            "feature/*/src/**/*.kt",
            "lib/*/src/**/*.kt",
            "tools/*/src/**/*.kt",
        )
        ktlint(libs.versions.ktlint.get())
            .editorConfigOverride(
                mapOf(
                    "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
                ),
            )
        trimTrailingWhitespace()
        endWithNewline()
    }
    kotlinGradle {
        target(
            "*.gradle.kts",
            "app/*.gradle.kts",
            "benchmark/*.gradle.kts",
            "build-logic/*.gradle.kts",
            "build-logic/convention/*.gradle.kts",
            "core/*/*.gradle.kts",
            "feature/*/*.gradle.kts",
            "lib/*/*.gradle.kts",
            "tools/*/*.gradle.kts",
        )
        ktlint(libs.versions.ktlint.get())
        trimTrailingWhitespace()
        endWithNewline()
    }
    format("misc") {
        target(
            "*.md",
            "docs/**/*.md",
            "app/src/**/*.xml",
            "core/*/src/**/*.xml",
            "feature/*/src/**/*.xml",
            "lib/*/src/**/*.xml",
            "tools/*/src/**/*.xml",
            ".github/**/*.yml",
            ".github/**/*.yaml",
            "docker/**/*.yml",
            "docker/**/*.yaml",
            "gradle/*.toml",
            ".editorconfig",
            ".gitignore",
        )
        trimTrailingWhitespace()
        endWithNewline()
    }
}

subprojects {
    pluginManager.withPlugin("base") {
        rootProject.tasks.named("check").configure {
            dependsOn(tasks.named("check"))
        }
    }
}

tasks.register("test") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Runs every JVM and Android local unit test."
    dependsOn(
        provider {
            subprojects.flatMap { project ->
                project.tasks.withType<Test>().filter { it.name != "integrationTest" }
            }
        },
    )
}
