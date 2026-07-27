package dev.kosslan.mail.benchmark

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TalkBackSmokeTest {
    @Test
    fun startupScreenHasNoUnlabelledClickableNodes() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.pressHome()
        device.executeShellCommand("am start -W $PACKAGE_NAME/.MainActivity")
        device.waitForIdle()
        val root =
            checkNotNull(
                device.wait(
                    Until.findObject(By.pkg(PACKAGE_NAME).depth(0)),
                    STARTUP_TIMEOUT_MILLIS,
                ),
            )

        val unlabelled = root.descendants().filter(UiObject2::isUnlabelledClickable)

        assertTrue(
            "Clickable accessibility nodes need text or a content description: $unlabelled",
            unlabelled.isEmpty(),
        )
    }
}

private fun UiObject2.descendants(): List<UiObject2> =
    listOf(this) + children.flatMap(UiObject2::descendants)

private fun UiObject2.isUnlabelledClickable(): Boolean = isClickable && !hasAccessibleLabel()

private fun UiObject2.hasAccessibleLabel(): Boolean = !text.isNullOrBlank() ||
    !contentDescription.isNullOrBlank() ||
    children.any(UiObject2::hasAccessibleLabel)

private const val STARTUP_TIMEOUT_MILLIS: Long = 10_000
