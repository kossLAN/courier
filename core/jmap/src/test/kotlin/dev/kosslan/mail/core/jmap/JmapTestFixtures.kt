package dev.kosslan.mail.core.jmap

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers

internal fun MockWebServer.enqueueJson(
    body: String,
    code: Int = 200,
    headers: Headers = Headers.Builder().build(),
) {
    enqueue(
        MockResponse(
            code = code,
            headers =
                headers
                    .newBuilder()
                    .add("Content-Type", "application/json")
                    .build(),
            body = body,
        ),
    )
}

internal fun MockWebServer.sessionJson(
    primaryAccounts: String =
        """
        "urn:ietf:params:jmap:mail": "acc-1",
        "urn:ietf:params:jmap:core": "acc-1"
        """.trimIndent(),
    accounts: String =
        """
        "acc-1": {
          "name": "user@example.com",
          "isPersonal": true,
          "isReadOnly": false
        }
        """.trimIndent(),
    urlOrigin: String = url("/").toString().removeSuffix("/"),
    maxObjectsInGet: Int = 500,
    additionalCapabilities: String = "",
): String {
    val capabilitySuffix =
        additionalCapabilities
            .trim()
            .takeIf(String::isNotEmpty)
            ?.let { ",\n$it" }
            .orEmpty()
    return """
    {
      "apiUrl": "$urlOrigin/jmap/",
      "downloadUrl": "$urlOrigin/download/{accountId}/{blobId}/{name}?type={type}",
      "uploadUrl": "$urlOrigin/upload/{accountId}/",
      "eventSourceUrl": "$urlOrigin/eventsource/?types={types}&closeafter={closeafter}&ping={ping}",
      "primaryAccounts": {$primaryAccounts},
      "accounts": {$accounts},
      "capabilities": {
        "urn:ietf:params:jmap:core": {"maxObjectsInGet": $maxObjectsInGet},
        "urn:ietf:params:jmap:mail": {}$capabilitySuffix
      },
      "state": "state-1",
      "username": "user@example.com"
    }
    """.trimIndent()
}
