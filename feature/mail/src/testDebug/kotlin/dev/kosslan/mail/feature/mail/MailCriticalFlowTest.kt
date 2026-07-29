package dev.kosslan.mail.feature.mail

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MailCriticalFlowTest : MailCriticalFlowScenarios() {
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
