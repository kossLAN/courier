plugins {
    id("mail.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.kosslan.mail.core.datastore"
}

kotlin {
    explicitApi()
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(libs.androidx.datastore)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
