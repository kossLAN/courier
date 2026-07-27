plugins {
    `kotlin-dsl`
}

group = "dev.kosslan.mail.buildlogic"

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)

    implementation(libs.dependency.guard.gradle.plugin)
    implementation(libs.detekt.gradle.plugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "mail.android.application"
            implementationClass = "AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "mail.android.library"
            implementationClass = "AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "mail.android.compose"
            implementationClass = "AndroidComposeConventionPlugin"
        }
        register("composeFeature") {
            id = "mail.compose.feature"
            implementationClass = "ComposeFeatureConventionPlugin"
        }
        register("hilt") {
            id = "mail.hilt"
            implementationClass = "HiltConventionPlugin"
        }
        register("kotlinJvm") {
            id = "mail.kotlin.jvm"
            implementationClass = "KotlinJvmConventionPlugin"
        }
    }
}
