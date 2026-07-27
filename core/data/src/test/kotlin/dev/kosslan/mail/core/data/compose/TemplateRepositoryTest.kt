package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.model.EmailTemplate
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TemplateRepositoryTest {
    @Test
    fun `imports valid RN templates and gives duplicate ids a new id`() = runTest {
        val existing = template("template-1")
        val storage = FakeTemplateStorage(listOf(existing))
        val repository =
            DefaultTemplateRepository(
                storage = storage,
                clock = Clock { NOW },
                idFactory = { "generated-id" },
            )
        val input =
            """
            {
              "templates": [
                {
                  "id": "template-1",
                  "name": "Imported",
                  "subject": "Subject",
                  "body": "<p>Body</p>",
                  "isFavorite": true,
                  "createdAt": "2026-01-01T00:00:00Z"
                },
                {"name": 12, "body": "ignored"}
              ]
            }
            """.trimIndent()

        val result = repository.importJson(input)

        assertEquals(AppResult.Success(1), result)
        val imported = repository.templates.first().last()
        assertEquals("generated-id", imported.id)
        assertEquals("Imported", imported.name)
        assertTrue(imported.isFavorite)
    }

    @Test
    fun `exports the webmail compatible version one shape`() = runTest {
        val repository =
            DefaultTemplateRepository(
                storage = FakeTemplateStorage(listOf(template("template-1"))),
                clock = Clock { NOW },
                idFactory = { "unused" },
            )

        val exported = (repository.exportJson() as AppResult.Success).value

        assertTrue(exported.contains("\"version\": 1"))
        assertTrue(exported.contains("\"templates\""))
        assertTrue(exported.contains("\"template-1\""))
    }
}

private class FakeTemplateStorage(initial: List<EmailTemplate>) : TemplateStorage {
    private val state = MutableStateFlow(initial)

    override val templates: Flow<List<EmailTemplate>> = state

    override suspend fun current(): List<EmailTemplate> = state.value

    override suspend fun save(template: EmailTemplate) {
        state.value = state.value.filterNot { it.id == template.id } + template
    }

    override suspend fun delete(id: String) {
        state.value = state.value.filterNot { it.id == id }
    }
}

private fun template(id: String): EmailTemplate = EmailTemplate(
    id = id,
    name = "Status",
    subject = "Status report",
    body = "<p>All green.</p>",
    createdAt = Instant.parse("2026-01-01T00:00:00Z"),
    updatedAt = Instant.parse("2026-01-02T00:00:00Z"),
)

private const val NOW = 1_700_000_000_000L
