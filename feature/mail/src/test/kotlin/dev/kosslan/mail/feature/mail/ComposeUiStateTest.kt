package dev.kosslan.mail.feature.mail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposeUiStateTest {
    @Test
    fun `send is disabled until at least one recipient is entered`() {
        assertFalse(ComposeUiState().canSend)
        assertTrue(ComposeUiState(toText = "person@example.com").canSend)
        assertTrue(ComposeUiState(ccText = "copy@example.com").canSend)
    }

    @Test
    fun `send stays disabled while a send is in progress`() {
        val state = ComposeUiState(toText = "person@example.com", isSending = true)

        assertFalse(state.canSend)
    }
}
