package dev.kosslan.mail.feature.mail

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MailCriticalFlowDeviceTest : MailCriticalFlowScenarios() {
    @get:Rule
    override val composeRule: ComposeContentTestRule = createComposeRule()
}
