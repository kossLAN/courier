plugins {
    id("mail.android.library")
    id("mail.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.kosslan.mail.core.data"
}

kotlin {
    explicitApi()
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:jmap"))
    implementation(project(":core:model"))
    implementation(project(":lib:emailhtml"))
    implementation(project(":lib:jscalendar"))
    implementation(project(":lib:sieve"))
    implementation(project(":lib:vcard"))
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testRuntimeOnly(libs.junit.platform.launcher)
}
