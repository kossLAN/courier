package dev.kosslan.mail.core.datastore

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.ReadingSettings
import dev.kosslan.mail.core.model.ThemeMode
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class AppSettingsStorageTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `updates global settings and account overrides transactionally`() = runBlocking {
        val fixture = fixture()
        try {
            fixture.storage.update {
                it.copy(appearance = it.appearance.copy(theme = ThemeMode.DARK))
            }
            fixture.storage.updateAccount("work") {
                it.copy(reading = ReadingSettings(showPreview = false))
            }

            val stored = fixture.storage.settings.first()

            assertEquals(ThemeMode.DARK, stored.appearance.theme)
            assertEquals(false, stored.effectiveFor("work").reading.showPreview)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun `corrupt settings file falls back to safe defaults`() = runBlocking {
        val path = directory.resolve("corrupt-settings.json")
        path.writeText("{not-json")
        val fixture = fixture(path)
        try {
            assertEquals(AppSettings(), fixture.storage.settings.first())
        } finally {
            fixture.scope.cancel()
        }
    }

    private fun fixture(path: Path = directory.resolve("settings.json")): SettingsFixture {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val dataStore =
            DataStoreFactory.create(
                serializer = AppSettingsSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { AppSettings() },
                scope = scope,
                produceFile = path::toFile,
            )
        return SettingsFixture(DataStoreAppSettingsStorage(dataStore), scope)
    }
}

private data class SettingsFixture(val storage: AppSettingsStorage, val scope: CoroutineScope)
