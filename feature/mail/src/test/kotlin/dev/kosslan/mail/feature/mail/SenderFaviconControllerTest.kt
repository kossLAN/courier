package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SenderFaviconControllerTest {
    @Test
    fun `loads each normalized sender once after favicons are enabled`() = runTest {
        val requested = mutableListOf<String?>()
        val loaded = mutableMapOf<String, ByteArray>()
        val controller =
            SenderFaviconController(
                scope = this,
                repository =
                    SenderFaviconRepository { email ->
                        requested += email
                        byteArrayOf(1, 2, 3)
                    },
                onLoaded = loaded::put,
                onCleared = loaded::clear,
            )

        controller.load(listOf("News@Company.com"))
        controller.setEnabled(
            value = true,
            senderEmails = listOf(" News@Company.com ", "news@company.com"),
        )
        advanceUntilIdle()
        controller.load(listOf("NEWS@COMPANY.COM"))
        advanceUntilIdle()

        assertEquals(listOf("news@company.com"), requested)
        assertTrue(loaded.getValue("news@company.com").contentEquals(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun `disabling favicons clears loaded icons`() = runTest {
        val loaded = mutableMapOf<String, ByteArray>()
        val controller =
            SenderFaviconController(
                scope = this,
                repository = SenderFaviconRepository { byteArrayOf(1) },
                onLoaded = loaded::put,
                onCleared = loaded::clear,
            )

        controller.setEnabled(true, listOf("news@company.com"))
        advanceUntilIdle()
        controller.setEnabled(false, emptyList())

        assertTrue(loaded.isEmpty())
    }
}
