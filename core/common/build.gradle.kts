plugins {
    id("mail.kotlin.jvm")
}

dependencies {
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.konsist)
    testImplementation(libs.kotest.runner.junit5)
}
