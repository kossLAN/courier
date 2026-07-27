package dev.kosslan.mail.feature.mail

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MailCriticalFlowTest : MailCriticalFlowScenarios() {
    @get:Rule
    override val composeRule: ComposeContentTestRule = createComposeRule()
}
