package dev.kosslan.mail.core.data.filter

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.jmap.NetworkException
import dev.kosslan.mail.core.jmap.SieveCapabilitiesDto
import dev.kosslan.mail.core.jmap.SieveScriptDto
import dev.kosslan.mail.core.jmap.SieveValidationDto
import dev.kosslan.mail.core.jmap.VacationResponseDto
import dev.kosslan.mail.lib.sieve.FilterAction as LibAction
import dev.kosslan.mail.lib.sieve.FilterActionType as LibActionType
import dev.kosslan.mail.lib.sieve.FilterComparator as LibComparator
import dev.kosslan.mail.lib.sieve.FilterCondition as LibCondition
import dev.kosslan.mail.lib.sieve.FilterConditionField as LibField
import dev.kosslan.mail.lib.sieve.FilterMatchType as LibMatch
import dev.kosslan.mail.lib.sieve.FilterOrigin as LibOrigin
import dev.kosslan.mail.lib.sieve.FilterRule as LibRule
import dev.kosslan.mail.lib.sieve.SieveGenerateOptions
import dev.kosslan.mail.lib.sieve.generateScript
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultFilterRepositoryTest {
    @Test
    fun `loads active non-vacation script and parses external rules read-only`() = runTest {
        val remote = FakeFilterRemote()
        remote.scripts =
            listOf(
                SieveScriptDto("vac", "vacation", "blob-vac", true),
                SieveScriptDto("inactive", "old", "blob-old", false),
                SieveScriptDto("active", "filters", "blob-active", true),
            )
        remote.contents["active"] = mixedScript()
        val repository = DefaultFilterRepository(remote)

        val snapshot = repository.loadFilters().success()

        assertEquals("active", snapshot.activeScriptId)
        assertEquals(listOf("active"), remote.contentRequests)
        assertEquals("Stalwart", snapshot.capabilities?.implementation)
        assertEquals(2, snapshot.rules.size)
        assertFalse(snapshot.rules.first().isReadOnly)
        assertTrue(snapshot.rules.last().isReadOnly)
        assertEquals("Roundcube", snapshot.rules.last().originLabel)
        assertTrue("fileinto" in snapshot.externalRequires)
    }

    @Test
    fun `returns an empty visual snapshot when only the server vacation script exists`() = runTest {
        val remote = FakeFilterRemote()
        remote.scripts = listOf(SieveScriptDto("vac", "vacation", "blob", true))

        val snapshot = DefaultFilterRepository(remote).loadFilters().success()

        assertNull(snapshot.activeScriptId)
        assertEquals(emptyList<FilterRule>(), snapshot.rules)
        assertFalse(snapshot.isOpaque)
        assertEquals(emptyList<String>(), remote.contentRequests)
    }

    @Test
    fun `visual save preserves external raw content and requirements`() = runTest {
        val remote = FakeFilterRemote()
        val repository = DefaultFilterRepository(remote)
        remote.scripts = listOf(SieveScriptDto("active", "filters", "blob", true))
        remote.contents["active"] = mixedScript()
        val loaded = repository.loadFilters().success()
        val externalRaw = loaded.rules.single(FilterRule::isReadOnly).rawBlock
        val edited =
            loaded.rules.map { rule ->
                if (rule.isReadOnly) rule else rule.copy(name = "Edited")
            }

        val saved =
            repository
                .saveFilters(
                    FilterSaveRequest(
                        activeScriptId = loaded.activeScriptId,
                        rules = edited,
                        useRawEditor = false,
                        rawScript = loaded.rawScript,
                        externalRequires = loaded.externalRequires,
                    ),
                ).success()

        assertEquals("active", saved.activeScriptId)
        assertEquals("active", remote.updatedId)
        assertTrue(saved.rawScript.contains("# Rule: Edited"))
        assertTrue(saved.rawScript.contains(externalRaw!!))
        assertTrue(saved.rawScript.contains("\"fileinto\""))
    }

    @Test
    fun `raw save sends bytes unchanged and creates filters when no script exists`() = runTest {
        val remote = FakeFilterRemote()
        val raw = "require [\"fileinto\"];\r\nkeep;\r\n"

        val saved =
            DefaultFilterRepository(remote)
                .saveFilters(
                    FilterSaveRequest(
                        activeScriptId = null,
                        rules = emptyList(),
                        useRawEditor = true,
                        rawScript = raw,
                        externalRequires = emptyList(),
                    ),
                ).success()

        assertEquals("created", saved.activeScriptId)
        assertEquals(raw, remote.createdContent)
        assertEquals("filters", remote.createdName)
    }

    @Test
    fun `validation and vacation normalize wire nulls without touching html`() = runTest {
        val remote = FakeFilterRemote()
        remote.validation = SieveValidationDto(false, listOf("line 2"))
        remote.vacation =
            VacationResponseDto(
                isEnabled = true,
                subject = null,
                textBody = null,
                htmlBody = "<p>Away</p>",
            )
        val repository = DefaultFilterRepository(remote)

        assertEquals(
            FilterValidation(false, listOf("line 2")),
            repository.validateScript("bad").success(),
        )
        assertEquals(
            VacationSettings(isEnabled = true, htmlBody = "<p>Away</p>"),
            repository.loadVacation().success(),
        )
        repository
            .saveVacation(VacationSettings(isEnabled = false, subject = "", textBody = ""))
            .success()
        assertNull(remote.savedVacation?.subject)
        assertNull(remote.savedVacation?.textBody)
    }

    @Test
    fun `maps remote failures to typed application errors`() = runTest {
        val remote = FakeFilterRemote()
        remote.loadError = NetworkException("offline")

        val result = DefaultFilterRepository(remote).loadFilters()

        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is AppError.Network)
    }

    private fun mixedScript(): String {
        val managed =
            LibRule(
                id = "mine",
                name = "Mine",
                enabled = true,
                matchType = LibMatch.ALL,
                conditions =
                    listOf(
                        LibCondition(
                            LibField.SUBJECT,
                            LibComparator.CONTAINS,
                            "project",
                        ),
                    ),
                actions = listOf(LibAction(LibActionType.MARK_READ)),
                stopProcessing = true,
            )
        val external =
            LibRule(
                id = "ext",
                name = "Roundcube spam",
                enabled = true,
                matchType = LibMatch.ALL,
                conditions = emptyList(),
                actions = emptyList(),
                stopProcessing = false,
                origin = LibOrigin.OPAQUE,
                originLabel = "Roundcube",
                rawBlock =
                    """

                    # rule:[Roundcube spam]
                    if header :contains "X-Spam" "yes" {
                        fileinto "Junk";
                    }
                    """.trimIndent(),
            )
        return generateScript(
            rules = listOf(managed, external),
            options = SieveGenerateOptions(listOf("fileinto")),
        )
    }
}

private class FakeFilterRemote : FilterRemoteDataSource {
    override val isSupported: Boolean = true
    override val isVacationSupported: Boolean = true
    var scripts: List<SieveScriptDto> = emptyList()
    val contents = mutableMapOf<String, String>()
    val contentRequests = mutableListOf<String>()
    var updatedId: String? = null
    var updatedContent: String? = null
    var createdName: String? = null
    var createdContent: String? = null
    var validation = SieveValidationDto(true)
    var vacation = VacationResponseDto()
    var savedVacation: VacationResponseDto? = null
    var loadError: Exception? = null

    override fun capabilities(): SieveCapabilitiesDto = SieveCapabilitiesDto(
        implementation = "Stalwart",
        maxSizeScriptName = 512,
        maxSizeScript = 65_536,
        maxNumberScripts = 20,
        maxNumberRedirects = null,
        sieveExtensions = listOf("fileinto"),
        notificationMethods = emptyList(),
        externalLists = emptyList(),
    )

    override suspend fun scripts(): List<SieveScriptDto> {
        loadError?.let { throw it }
        return scripts
    }

    override suspend fun content(script: SieveScriptDto): String {
        contentRequests += script.id
        return contents.getValue(script.id)
    }

    override suspend fun create(name: String, content: String): SieveScriptDto {
        createdName = name
        createdContent = content
        return SieveScriptDto("created", name, "blob-created", true)
    }

    override suspend fun update(scriptId: String, content: String) {
        updatedId = scriptId
        updatedContent = content
    }

    override suspend fun validate(content: String): SieveValidationDto = validation

    override suspend fun vacation(): VacationResponseDto = vacation

    override suspend fun setVacation(vacation: VacationResponseDto) {
        savedVacation = vacation
    }
}

private fun <Value> AppResult<Value>.success(): Value = (this as AppResult.Success).value
