plugins {
    id("mail.android.application")
    id("mail.android.compose")
    id("mail.hilt")
    alias(libs.plugins.baseline.profile)
    alias(libs.plugins.kotlin.serialization)
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val appVersionName = providers.gradleProperty("versionName").orElse("0.4.0").get()
val appVersionMatch =
    checkNotNull(
        Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)""").matchEntire(appVersionName),
    ) {
        "versionName must be a stable semantic version such as 0.4.0"
    }
val appVersionCode =
    appVersionMatch.destructured
        .let { (major, minor, patch) ->
            major.toLong() * 1_000_000L + minor.toLong() * 1_000L + patch.toLong()
        }.also {
            require(it in 1..Int.MAX_VALUE) { "Derived versionCode is outside Android's range" }
        }.toInt()
val signingEnvironment =
    mapOf(
        "storeFile" to providers.environmentVariable("COURIER_KEYSTORE_PATH").orNull,
        "storePassword" to providers.environmentVariable("COURIER_KEYSTORE_PASSWORD").orNull,
        "keyAlias" to providers.environmentVariable("COURIER_KEY_ALIAS").orNull,
        "keyPassword" to providers.environmentVariable("COURIER_KEY_PASSWORD").orNull,
    )
val hasReleaseSigning = signingEnvironment.values.all(String?::isNullOrBlank).not()
if (hasReleaseSigning) {
    require(signingEnvironment.values.none(String?::isNullOrBlank)) {
        "All COURIER_KEYSTORE_* and COURIER_KEY_* values are required for release signing"
    }
}

android {
    namespace = "dev.kosslan.mail"

    androidResources {
        generateLocaleConfig = true
    }

    defaultConfig {
        applicationId = "dev.kosslan.mail"
        versionCode = appVersionCode
        versionName = appVersionName
    }

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = file(checkNotNull(signingEnvironment["storeFile"]))
                storePassword = signingEnvironment["storePassword"]
                keyAlias = signingEnvironment["keyAlias"]
                keyPassword = signingEnvironment["keyPassword"]
            }
        }
        buildTypes {
            getByName("release") {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            // Installable beside the release-signed app for on-device testing.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        create("benchmark") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
        }
    }
}

baselineProfile {
    automaticGenerationDuringBuild = false
    dexLayoutOptimization = true
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:calendar"))
    implementation(project(":feature:contacts"))
    implementation(project(":feature:mail"))
    implementation(project(":feature:settings"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.firebase.messaging)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    baselineProfile(project(":benchmark"))

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}
