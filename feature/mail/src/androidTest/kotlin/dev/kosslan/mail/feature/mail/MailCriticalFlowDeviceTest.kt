package dev.kosslan.mail.feature.mail

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MailCriticalFlowDeviceTest : MailCriticalFlowScenarios() {
    @get:Rule
    val activityRule = createAndroidComposeRule<ComponentActivity>()

    override val composeRule: ComposeContentTestRule get() = activityRule

    override fun pressBack() {
        activityRule.runOnUiThread {
            activityRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        activityRule.waitForIdle()
    }
}
