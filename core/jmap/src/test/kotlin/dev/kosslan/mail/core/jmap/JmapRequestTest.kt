package dev.kosslan.mail.core.jmap

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JmapRequestTest {
    private val json = Json { explicitNulls = false }

    @Test
    fun `builder assigns call ids and collects the using union`() {
        val builder = JmapRequestBuilder(json)

        val query = builder.call(EmailQuery, EmailQueryArgs("acc-1"))
        val get =
            builder.call(
                EmailGet,
                EmailGetArgs(
                    accountId = "acc-1",
                    idsReference = query.ref("/ids"),
                ),
            )
        val request = builder.build()

        assertEquals("0", query.callId)
        assertEquals("1", get.callId)
        assertEquals(
            listOf(
                JmapCapabilities.CORE,
                JmapCapabilities.MAIL,
            ),
            request.using,
        )
    }

    @Test
    fun `back-reference encodes resultOf name and path`() {
        val builder = JmapRequestBuilder(json)
        val query = builder.call(EmailQuery, EmailQueryArgs("acc-1"))
        builder.call(
            EmailGet,
            EmailGetArgs(
                accountId = "acc-1",
                idsReference = query.ref("/ids"),
            ),
        )

        val encoded = requestJson(builder.build()).toString()

        assertTrue(encoded.contains("\"#ids\""))
        assertTrue(encoded.contains("\"resultOf\":\"0\""))
        assertTrue(encoded.contains("\"name\":\"Email/query\""))
        assertTrue(encoded.contains("\"path\":\"/ids\""))
    }

    @Test
    fun `response decodes the selected call with its registered serializer`() {
        val builder = JmapRequestBuilder(json)
        val query = builder.call(EmailQuery, EmailQueryArgs("acc-1"))
        val request = builder.build()
        val response =
            decodeJmapResponse(
                json,
                request,
                """
                {
                  "methodResponses": [
                    ["Email/query", {"ids": ["e1", "e2"]}, "0"]
                  ],
                  "sessionState": "next"
                }
                """.trimIndent(),
            )

        assertEquals(listOf("e1", "e2"), response[query].ids)
        assertEquals("next", response.sessionState)
    }

    @Test
    fun `error tuple throws MethodErrorException only when its slot is read`() {
        val builder = JmapRequestBuilder(json)
        val query = builder.call(EmailQuery, EmailQueryArgs("acc-1"))
        val request = builder.build()
        val response =
            decodeJmapResponse(
                json,
                request,
                """
                {
                  "methodResponses": [
                    ["error", {"type": "invalidArguments", "description": "bad filter"}, "0"]
                  ]
                }
                """.trimIndent(),
            )

        val error =
            assertThrows(MethodErrorException::class.java) {
                response[query]
            }

        assertEquals("invalidArguments", error.type)
        assertEquals("bad filter", error.description)
    }

    @Test
    fun `unknown response call id throws ProtocolException`() {
        val builder = JmapRequestBuilder(json)
        builder.call(EmailQuery, EmailQueryArgs("acc-1"))

        assertThrows(ProtocolException::class.java) {
            decodeJmapResponse(
                json,
                builder.build(),
                """
                {
                  "methodResponses": [
                    ["Email/query", {"ids": []}, "99"]
                  ]
                }
                """.trimIndent(),
            )
        }
    }

    @Serializable
    private data class EmailQueryArgs(val accountId: String)

    @Serializable
    private data class EmailQueryResponse(val ids: List<String>)

    @Serializable
    private data class EmailGetArgs(
        val accountId: String,
        @SerialName("#ids")
        val idsReference: ResultReference,
    )

    @Serializable
    private data class EmailGetResponse(val list: List<String>)

    private data object EmailQuery : JmapMethod<EmailQueryArgs, EmailQueryResponse> {
        override val name: String = "Email/query"
        override val capability: String = JmapCapabilities.MAIL
        override val argumentsSerializer = EmailQueryArgs.serializer()
        override val responseSerializer = EmailQueryResponse.serializer()
    }

    private data object EmailGet : JmapMethod<EmailGetArgs, EmailGetResponse> {
        override val name: String = "Email/get"
        override val capability: String = JmapCapabilities.MAIL
        override val argumentsSerializer = EmailGetArgs.serializer()
        override val responseSerializer = EmailGetResponse.serializer()
    }
}
