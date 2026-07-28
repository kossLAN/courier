import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            pluginManager.apply("org.jetbrains.kotlin.android")

            extensions.configure<ApplicationExtension> {
                compileSdk = 36
                // Pinned to the flake's SDK; AGP's default (35) is absent
                // from the read-only Nix store and cannot be auto-installed.
                buildToolsVersion = "36.0.0"

                defaultConfig {
                    minSdk = 26
                    targetSdk = 36
                    versionCode = 1
                    versionName = "0.0.1"
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                lint {
                    abortOnError = true
                    checkDependencies = true
                    disable.addAll(intentionallyManagedVersionLintChecks)
                    error.addAll(requiredLocalizationLintChecks)
                    warningsAsErrors = true
                }
                testOptions {
                    unitTests.isIncludeAndroidResources = true
                }
            }

            configureJvmCompilation()
            configureQuality("releaseRuntimeClasspath")
        }
    }
}
