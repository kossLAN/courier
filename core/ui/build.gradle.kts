plugins {
    id("mail.android.library")
    id("mail.android.compose")
}

android {
    namespace = "dev.kosslan.mail.core.ui"
}

kotlin {
    explicitApi()
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":lib:emailhtml"))

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.test.core)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.junit.vintage.engine)
}
