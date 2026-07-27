package dev.kosslan.mail.architecture

import com.lemonappdev.konsist.api.Konsist
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class ArchitectureTest {
    @Test
    fun `features do not import protocol database room okhttp or other features`() {
        val featureFiles =
            Konsist
                .scopeFromProduction()
                .files
                .filter { "/feature/" in it.path.replace('\\', '/') }

        featureFiles.forEach { file ->
            val path = file.path.replace('\\', '/')
            val featureName = path.substringAfter("/feature/").substringBefore('/')
            assertFalse(
                file.imports.any { import ->
                    import.name.startsWith("dev.kosslan.mail.core.jmap.") ||
                        import.name.startsWith("dev.kosslan.mail.core.database.") ||
                        import.name.startsWith("androidx.room.") ||
                        import.name.startsWith("okhttp3.") ||
                        (
                            import.name.startsWith("dev.kosslan.mail.feature.") &&
                                !import.name.startsWith("dev.kosslan.mail.feature.$featureName.")
                            )
                },
                "${file.path} crosses a feature dependency boundary",
            )
        }
    }

    @Test
    fun `pure JVM protocol and library modules contain no Android imports`() {
        val pureJvmFiles =
            Konsist
                .scopeFromProduction()
                .files
                .filter {
                    val path = it.path.replace('\\', '/')
                    "/core/jmap/" in path || "/lib/" in path
                }

        pureJvmFiles.forEach { file ->
            assertFalse(
                file.imports.any { import ->
                    import.name.startsWith("android.") || import.name.startsWith("androidx.")
                },
                "${file.path} imports an Android API",
            )
        }
    }

    @Test
    fun `feature routes use the Hilt ViewModel factory`() {
        val routeFiles =
            Konsist
                .scopeFromProduction()
                .files
                .filter {
                    val path = it.path.replace('\\', '/')
                    "/feature/" in path && path.endsWith("Route.kt")
                }

        routeFiles.forEach { file ->
            assertFalse(
                file.imports.any {
                    it.name == "androidx.lifecycle.viewmodel.compose.viewModel"
                },
                "${file.path} bypasses the Hilt ViewModel factory",
            )
        }
    }
}
