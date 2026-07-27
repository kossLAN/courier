package dev.kosslan.mail

import androidx.navigation.NavOptionsBuilder
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppNavigationTest {
    @Test
    fun `mail destination preserves a complete notification target`() {
        val destination =
            MailDestination(
                emailId = "email-1",
                threadId = "thread-1",
                subject = "Launch notes",
            )

        assertEquals(
            """{"emailId":"email-1","threadId":"thread-1","subject":"Launch notes"}""",
            Json.encodeToString(destination),
        )
        assertEquals("email-1", destination.toMailDeepLink()?.emailId)
        assertEquals("thread-1", destination.toMailDeepLink()?.threadId)
        assertEquals("Launch notes", destination.toMailDeepLink()?.subject)
    }

    @Test
    fun `unified pushes serialize their return flag and owning account`() {
        val destination =
            MailDestination(
                emailId = "email-1",
                threadId = "thread-1",
                subject = "Launch notes",
                returnToUnified = true,
                accountId = "work",
            )

        assertEquals(
            """{"emailId":"email-1","threadId":"thread-1","subject":"Launch notes",""" +
                """"returnToUnified":true,"accountId":"work"}""",
            Json.encodeToString(destination),
        )
    }

    @Test
    fun `drawer mailbox opens serialize the mailbox and owning account`() {
        val destination = MailDestination(mailboxId = "work-inbox", accountId = "work")

        assertEquals(
            """{"mailboxId":"work-inbox","accountId":"work"}""",
            Json.encodeToString(destination),
        )
        assertNull(destination.toMailDeepLink())
    }

    @Test
    fun `mail destination rejects partial deep links`() {
        assertNull(MailDestination(emailId = "email-1").toMailDeepLink())
        assertNull(MailDestination(threadId = "thread-1").toMailDeepLink())
    }

    @Test
    fun `settings navigation keeps the current mailbox destination underneath it`() {
        val options = NavOptionsBuilder().apply { keepCurrentMailBelowSettings() }

        assertNull(options.popUpToRouteClass)
        assertTrue(options.launchSingleTop)
    }
}
