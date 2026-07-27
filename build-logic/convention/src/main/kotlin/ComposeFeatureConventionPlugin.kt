import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class ComposeFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("mail.android.library")
            pluginManager.apply("mail.android.compose")
            pluginManager.apply("mail.hilt")

            dependencies {
                add("implementation", project(":core:common"))
                add("implementation", project(":core:data"))
                add("implementation", project(":core:model"))
                add("implementation", project(":core:ui"))
                add(
                    "implementation",
                    libs.findLibrary("androidx-hilt-lifecycle-viewmodel-compose").get(),
                )
            }
        }
    }
}
