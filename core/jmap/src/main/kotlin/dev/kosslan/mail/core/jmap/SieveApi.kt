package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Typed RFC 9661 Sieve and VacationResponse operations. */
@Suppress("TooManyFunctions") // Cohesive script lifecycle plus its server-managed vacation view.
public class SieveApi(
    private val client: JmapClient,
    private val blobs: BlobClient = BlobClient(client),
) {
    /** Whether RFC 9661 is advertised by the connected session. */
    public val isSupported: Boolean
        get() = client.hasCapability(JmapCapabilities.SIEVE)

    /** Whether the server-managed VacationResponse singleton is available. */
    public val isVacationSupported: Boolean
        get() = client.hasCapability(JmapCapabilities.VACATION_RESPONSE)

    /** RFC 9661 account, falling back to the mail account for Stalwart. */
    public val accountId: String
        get() =
            client.currentSession
                ?.primaryAccounts
                ?.get(JmapCapabilities.SIEVE)
                ?: client.accountId

    /** VacationResponse account, falling back to the primary mail account. */
    public val vacationAccountId: String
        get() =
            client.currentSession
                ?.primaryAccounts
                ?.get(JmapCapabilities.VACATION_RESPONSE)
                ?: client.accountId

    /** Reads Sieve limits and extensions from the account capability object. */
    public fun getCapabilities(): SieveCapabilitiesDto? {
        val accountCapability =
            client.currentSession
                ?.accounts
                ?.get(accountId)
                ?.accountCapabilities
                ?.get(JmapCapabilities.SIEVE)
                ?: return null
        val serverCapability =
            client.currentSession
                ?.capabilities
                ?.get(JmapCapabilities.SIEVE)
        return SieveCapabilitiesDto(
            implementation = serverCapability?.string("implementation").orEmpty(),
            maxSizeScriptName = accountCapability.long("maxSizeScriptName"),
            maxSizeScript = accountCapability.long("maxSizeScript"),
            maxNumberScripts = accountCapability.long("maxNumberScripts"),
            maxNumberRedirects = accountCapability.long("maxNumberRedirects"),
            sieveExtensions = accountCapability.strings("sieveExtensions"),
            notificationMethods = accountCapability.strings("notificationMethods"),
            externalLists = accountCapability.strings("externalLists"),
        )
    }

    /** Lists all scripts, including inactive and externally-authored scripts. */
    public suspend fun getScripts(): List<SieveScriptDto> = client.request {
        call(SieveScriptGetMethod, SieveScriptGetArgs(accountId))
    }.list

    /** Downloads one script's exact UTF-8 content. */
    public suspend fun getScriptContent(script: SieveScriptDto): String = blobs
        .download(
            blobId = script.blobId,
            name = "${script.name ?: "script"}.sieve",
            type = SIEVE_MEDIA_TYPE,
            accountId = accountId,
        ).decodeToString()

    /** Uploads and creates a script, optionally activating it atomically. */
    public suspend fun createScript(
        name: String,
        content: String,
        activate: Boolean = true,
    ): SieveScriptDto {
        val upload = upload(content)
        val response =
            client.request {
                call(
                    SieveScriptSetMethod,
                    SieveScriptSetArgs(
                        accountId = accountId,
                        create =
                            mapOf(
                                NEW_SCRIPT_ID to
                                    buildJsonObject {
                                        put("name", JsonPrimitive(name))
                                        put("blobId", JsonPrimitive(upload.blobId))
                                    },
                            ),
                        onSuccessActivateScript =
                            if (activate) "#$NEW_SCRIPT_ID" else null,
                    ),
                )
            }
        response.notCreated[NEW_SCRIPT_ID]?.raiseSieveSetError()
        val id =
            response.created[NEW_SCRIPT_ID]?.string("id")
                ?: throw ProtocolException("SieveScript/set omitted the created id")
        return SieveScriptDto(id, name, upload.blobId, activate)
    }

    /** Replaces a script's blob and optionally activates it atomically. */
    public suspend fun updateScript(scriptId: String, content: String, activate: Boolean = true) {
        val upload = upload(content)
        val response =
            client.request {
                call(
                    SieveScriptSetMethod,
                    SieveScriptSetArgs(
                        accountId = accountId,
                        update =
                            mapOf(
                                scriptId to
                                    buildJsonObject {
                                        put("blobId", JsonPrimitive(upload.blobId))
                                    },
                            ),
                        onSuccessActivateScript = scriptId.takeIf { activate },
                    ),
                )
            }
        response.notUpdated[scriptId]?.raiseSieveSetError()
    }

    /** Activates an existing script without changing its content. */
    public suspend fun activateScript(scriptId: String) {
        val response =
            client.request {
                call(
                    SieveScriptSetMethod,
                    SieveScriptSetArgs(
                        accountId = accountId,
                        onSuccessActivateScript = scriptId,
                    ),
                )
            }
        response.notUpdated[scriptId]?.raiseSieveSetError()
        if (scriptId !in response.updated) {
            throw ProtocolException("Server did not confirm Sieve script activation")
        }
    }

    /** Deactivates the active script, if any, without changing its content. */
    public suspend fun deactivateScript() {
        client.request {
            call(
                SieveScriptSetMethod,
                SieveScriptSetArgs(
                    accountId = accountId,
                    onSuccessDeactivateScript = true,
                ),
            )
        }
    }

    /** Deletes a non-server-managed script. */
    public suspend fun deleteScript(scriptId: String) {
        val response =
            client.request {
                call(
                    SieveScriptSetMethod,
                    SieveScriptSetArgs(accountId = accountId, destroy = listOf(scriptId)),
                )
            }
        response.notDestroyed[scriptId]?.raiseSieveSetError()
    }

    /** Uploads [content] and asks the server to validate it. */
    public suspend fun validateScript(content: String): SieveValidationDto {
        val upload = upload(content)
        val error =
            client.request {
                call(
                    SieveScriptValidateMethod,
                    SieveScriptValidateArgs(accountId, upload.blobId),
                )
            }.error
        val description = error?.string("description")
        return if (error == null) {
            SieveValidationDto(isValid = true)
        } else {
            SieveValidationDto(
                isValid = false,
                errors = listOf(description ?: "Validation failed"),
            )
        }
    }

    /** Reads the server-managed vacation singleton, or its disabled default. */
    public suspend fun getVacationResponse(): VacationResponseDto {
        if (!isVacationSupported) return VacationResponseDto()
        return client.request {
            call(
                VacationResponseGetMethod,
                VacationResponseGetArgs(vacationAccountId, listOf(VACATION_SINGLETON_ID)),
            )
        }.list.firstOrNull() ?: VacationResponseDto()
    }

    /** Updates the server-managed vacation singleton through VacationResponse/set. */
    public suspend fun setVacationResponse(vacation: VacationResponseDto) {
        val response =
            client.request {
                call(
                    VacationResponseSetMethod,
                    VacationResponseSetArgs(
                        accountId = vacationAccountId,
                        update = mapOf(VACATION_SINGLETON_ID to vacation.toPatch()),
                    ),
                )
            }
        response.notUpdated[VACATION_SINGLETON_ID]?.raiseSieveSetError()
    }

    private suspend fun upload(content: String): BlobUpload =
        blobs.upload(content.encodeToByteArray(), SIEVE_MEDIA_TYPE, accountId)
}

private fun JsonObject.raiseSieveSetError(): Nothing = throw MethodErrorException(
    type = string("type") ?: "serverFail",
    description = string("description"),
    properties = this,
)

private fun VacationResponseDto.toPatch(): JsonObject = buildJsonObject {
    put("isEnabled", JsonPrimitive(isEnabled))
    put("fromDate", fromDate?.let(::JsonPrimitive) ?: JsonNull)
    put("toDate", toDate?.let(::JsonPrimitive) ?: JsonNull)
    put("subject", subject?.let(::JsonPrimitive) ?: JsonNull)
    put("textBody", textBody?.let(::JsonPrimitive) ?: JsonNull)
    put("htmlBody", htmlBody?.let(::JsonPrimitive) ?: JsonNull)
}

private fun JsonObject.string(name: String): String? = get(name)?.jsonPrimitive?.content

private fun JsonObject.long(name: String): Long? = get(name)?.jsonPrimitive?.content?.toLongOrNull()

private fun JsonObject.strings(name: String): List<String> =
    (get(name) as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()

private const val NEW_SCRIPT_ID = "new-script"
private const val SIEVE_MEDIA_TYPE = "application/sieve"
