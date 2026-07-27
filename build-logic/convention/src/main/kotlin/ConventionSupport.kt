import com.dropbox.gradle.plugins.dependencyguard.DependencyGuardPluginExtension
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

// Dependabot reviews toolchain upgrades as compatible sets; network-backed "latest" checks must
// not make reproducible builds fail merely because a new, potentially incompatible major exists.
internal val intentionallyManagedVersionLintChecks =
    setOf(
        "AndroidGradlePluginVersion",
        "GradleDependency",
        "NewerVersionAvailable",
    )

internal val requiredLocalizationLintChecks = setOf("HardcodedText", "MissingTranslation")

internal val Project.libs
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun Project.configureJvmCompilation() {
    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions {
            allWarningsAsErrors.set(true)
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}

internal fun Project.configureJvmLibrary() {
    extensions.configure<JavaPluginExtension> {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    extensions.configure<KotlinJvmProjectExtension> {
        explicitApi = ExplicitApiMode.Strict
    }
}

internal fun Project.configureQuality(configurationName: String) {
    pluginManager.apply("io.gitlab.arturbosch.detekt")
    pluginManager.apply("com.dropbox.dependency-guard")

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        ignoreFailures = false
        parallel = true
    }
    dependencies {
        add(
            "detektPlugins",
            "io.nlopez.compose.rules:detekt:${libs.findVersion("compose-rules").get()}",
        )
    }
    extensions.configure<DependencyGuardPluginExtension> {
        configuration(configurationName)
    }
}
