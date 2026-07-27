import com.android.build.api.dsl.Lint
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class KotlinJvmConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            pluginManager.apply("com.android.lint")

            extensions.configure<Lint> {
                abortOnError = true
                disable.addAll(intentionallyManagedVersionLintChecks)
                warningsAsErrors = true
            }

            configureJvmCompilation()
            configureJvmLibrary()
            configureQuality("runtimeClasspath")
        }
    }
}
