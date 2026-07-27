package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncSessionDataTest {
    @Test
    fun `calendar cache refreshes as part of a successful sync pass`() = runTest {
        var calendarRefreshed = false

        val result =
            syncSessionData(
                syncMail = { AppResult.Success(Unit) },
                refreshContacts = { AppResult.Success(Unit) },
                refreshCalendar = {
                    calendarRefreshed = true
                    AppResult.Success(Unit)
                },
            )

        assertEquals(AppResult.Success(Unit), result)
        assertTrue(calendarRefreshed)
    }

    @Test
    fun `sync runs mail then contacts then calendar in order`() = runTest {
        val order = mutableListOf<String>()

        val result =
            syncSessionData(
                syncMail = {
                    order += "mail"
                    AppResult.Success(Unit)
                },
                refreshContacts = {
                    order += "contacts"
                    AppResult.Success(Unit)
                },
                refreshCalendar = {
                    order += "calendar"
                    AppResult.Success(Unit)
                },
            )

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(listOf("mail", "contacts", "calendar"), order)
    }

    @Test
    fun `mail failure stops the chain before productivity refreshes`() = runTest {
        var calendarRefreshed = false
        val failure = AppResult.Failure(AppError.Network())

        val result =
            syncSessionData(
                syncMail = { failure },
                refreshContacts = { AppResult.Success(Unit) },
                refreshCalendar = {
                    calendarRefreshed = true
                    AppResult.Success(Unit)
                },
            )

        assertEquals(failure, result)
        assertFalse(calendarRefreshed)
    }

    @Test
    fun `absent repositories leave the sync pass successful`() = runTest {
        val result =
            syncSessionData(
                syncMail = { AppResult.Success(Unit) },
                refreshContacts = null,
                refreshCalendar = null,
            )

        assertEquals(AppResult.Success(Unit), result)
    }
}
