package dev.kosslan.mail.core.datastore

import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.AppearanceSettings
import dev.kosslan.mail.core.model.ExternalContentPolicy
import dev.kosslan.mail.core.model.FilesSettings
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import dev.kosslan.mail.core.model.QuickAction
import dev.kosslan.mail.core.model.ReadingSettings
import dev.kosslan.mail.core.model.ThemeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppSettingsTest {
    @Test
    fun `defaults mirror the native settings behavioral reference`() {
        val settings = AppSettings()

        assertEquals(ThemeMode.SYSTEM, settings.appearance.theme)
        assertEquals(MailboxDrawerWidth.PARTIAL, settings.appearance.mailboxDrawerWidth)
        assertEquals(ExternalContentPolicy.ASK, settings.privacy.externalContentPolicy)
        assertEquals(25, settings.reading.emailsPerPage)
        assertEquals(
            listOf(QuickAction.REPLY, QuickAction.REPLY_ALL, QuickAction.FORWARD),
            settings.reading.bottomQuickActions,
        )
        assertEquals(7, settings.offlineCache.days)
        assertEquals(50, settings.offlineCache.maxMegabytes)
        assertTrue(settings.notifications.emailEnabled)
    }

    @Test
    fun `account overrides replace only the selected nested settings`() {
        val settings =
            AppSettings(
                appearance = AppearanceSettings(theme = ThemeMode.DARK),
                accountOverrides =
                    mapOf(
                        "work" to
                            AccountSettingsOverrides(
                                reading = ReadingSettings(showPreview = false),
                                files = FilesSettings(showHiddenFiles = true),
                            ),
                    ),
            )

        val work = settings.effectiveFor("work")
        val personal = settings.effectiveFor("personal")

        assertEquals(ThemeMode.DARK, work.appearance.theme)
        assertFalse(work.reading.showPreview)
        assertTrue(work.files.showHiddenFiles)
        assertTrue(personal.reading.showPreview)
        assertFalse(personal.files.showHiddenFiles)
    }
}
