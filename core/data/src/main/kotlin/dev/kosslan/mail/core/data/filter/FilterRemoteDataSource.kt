package dev.kosslan.mail.core.data.filter

import dev.kosslan.mail.core.jmap.SieveApi
import dev.kosslan.mail.core.jmap.SieveCapabilitiesDto
import dev.kosslan.mail.core.jmap.SieveScriptDto
import dev.kosslan.mail.core.jmap.SieveValidationDto
import dev.kosslan.mail.core.jmap.VacationResponseDto

internal interface FilterRemoteDataSource {
    val isSupported: Boolean

    val isVacationSupported: Boolean

    fun capabilities(): SieveCapabilitiesDto?

    suspend fun scripts(): List<SieveScriptDto>

    suspend fun content(script: SieveScriptDto): String

    suspend fun create(name: String, content: String): SieveScriptDto

    suspend fun update(scriptId: String, content: String)

    suspend fun validate(content: String): SieveValidationDto

    suspend fun vacation(): VacationResponseDto

    suspend fun setVacation(vacation: VacationResponseDto)
}

internal class JmapFilterRemoteDataSource(private val api: SieveApi) : FilterRemoteDataSource {
    override val isSupported: Boolean
        get() = api.isSupported

    override val isVacationSupported: Boolean
        get() = api.isVacationSupported

    override fun capabilities(): SieveCapabilitiesDto? = api.getCapabilities()

    override suspend fun scripts(): List<SieveScriptDto> = api.getScripts()

    override suspend fun content(script: SieveScriptDto): String = api.getScriptContent(script)

    override suspend fun create(name: String, content: String): SieveScriptDto =
        api.createScript(name, content)

    override suspend fun update(scriptId: String, content: String) {
        api.updateScript(scriptId, content)
    }

    override suspend fun validate(content: String): SieveValidationDto = api.validateScript(content)

    override suspend fun vacation(): VacationResponseDto = api.getVacationResponse()

    override suspend fun setVacation(vacation: VacationResponseDto) {
        api.setVacationResponse(vacation)
    }
}
