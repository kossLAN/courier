plugins {
    application
    id("mail.kotlin.jvm")
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

application {
    mainClass = "dev.kosslan.mail.tools.l10n.MainKt"
}
