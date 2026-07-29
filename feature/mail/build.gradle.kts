import com.android.build.api.dsl.ManagedVirtualDevice

plugins {
    id("mail.compose.feature")
    alias(libs.plugins.paparazzi)
}

tasks.withType<Test>().configureEach {
    // Robolectric and Paparazzi load incompatible layoutlib natives in the same JVM.
    forkEvery = 1
}

android {
    namespace = "dev.kosslan.mail.feature.mail"

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets {
        getByName("test").java.srcDir("src/criticalFlowTest/kotlin")
        getByName("androidTest").java.srcDir("src/criticalFlowTest/kotlin")
    }

    testOptions {
        managedDevices {
            allDevices {
                maybeCreate<ManagedVirtualDevice>("aospAtdApi35").apply {
                    device = "Pixel 2"
                    apiLevel = 35
                    systemImageSource = "aosp-atd"
                    testedAbi = "x86_64"
                }
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // ActivityScenarioRule, so the Robolectric run can press back on a real
    // activity dispatcher the way the device run does.
    testImplementation(libs.test.ext.junit)
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.test.ext.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.junit.vintage.engine)
}
