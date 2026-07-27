package dev.kosslan.mail.core.jmap.stalwart

import dev.kosslan.mail.core.jmap.FileNodeGetMethod
import dev.kosslan.mail.core.jmap.FileNodeGetResponse
import dev.kosslan.mail.core.jmap.JmapCapabilities
import dev.kosslan.mail.core.jmap.JmapJson
import dev.kosslan.mail.core.jmap.JmapRequestBuilder
import dev.kosslan.mail.core.jmap.requestJson
import java.nio.charset.StandardCharsets
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class FileNodeListStrategyTest {
    @Test
    @DisplayName(
        "Stalwart v0.16.7 lists folders with FileNode get ids null and explicit rights",
    )
    fun listsFoldersWithGetAllAndExplicitRights() {
        val builder = JmapRequestBuilder()
        builder.call(FileNodeGetMethod, FileNodeListStrategy.arguments("acc-1"))
        builder.useCapability(JmapCapabilities.PRINCIPALS_OWNER)

        assertEquals(
            fixture("stalwart/file-node-get-all.json"),
            requestJson(builder.build()),
        )
    }

    @Test
    @DisplayName("Stalwart v0.16.7 folder type null normalizes to a binary media type")
    fun normalizesNullFolderMediaType() {
        val response =
            JmapJson.default.decodeFromString(
                FileNodeGetResponse.serializer(),
                fixtureText("stalwart/file-node-null-type-response.json"),
            )

        assertEquals("application/octet-stream", response.list.single().type)
    }

    private fun fixture(path: String) = Json.parseToJsonElement(
        fixtureText(path),
    )

    private fun fixtureText(path: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(path))
            .readBytes()
            .toString(StandardCharsets.UTF_8)
}
