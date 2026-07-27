package dev.kosslan.mail.core.data.filter

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.lib.sieve.SieveGenerateOptions
import dev.kosslan.mail.lib.sieve.generateScript
import dev.kosslan.mail.lib.sieve.parseScript

internal class DefaultFilterRepository(private val remote: FilterRemoteDataSource) :
    FilterRepository {
    override val isSupported: Boolean
        get() = remote.isSupported

    override val isVacationSupported: Boolean
        get() = remote.isVacationSupported

    override suspend fun loadFilters(): AppResult<FilterSnapshot> = mailResult {
        val scripts =
            remote
                .scripts()
                .filterNot { it.name == SERVER_MANAGED_VACATION_NAME }
        val active = scripts.firstOrNull { it.isActive } ?: scripts.firstOrNull()
        if (active == null) {
            FilterSnapshot(
                capabilities = remote.capabilities()?.toDomain(),
                activeScriptId = null,
                rules = emptyList(),
                isOpaque = false,
                rawScript = "",
                externalRequires = emptyList(),
            )
        } else {
            val content = remote.content(active)
            val parsed = parseScript(content)
            FilterSnapshot(
                capabilities = remote.capabilities()?.toDomain(),
                activeScriptId = active.id,
                rules =
                    if (parsed.isOpaque) {
                        emptyList()
                    } else {
                        parsed.rules.map { it.toDomain() }
                    },
                isOpaque = parsed.isOpaque,
                rawScript = content,
                externalRequires = parsed.externalRequires,
                embeddedVacation = parsed.vacation?.toDomain(),
            )
        }
    }

    override suspend fun saveFilters(request: FilterSaveRequest): AppResult<FilterSaveResult> =
        mailResult {
            val content =
                if (request.useRawEditor) {
                    request.rawScript
                } else {
                    generateScript(
                        rules = request.rules.map { it.toLib() },
                        vacation = request.embeddedVacation?.toLib(),
                        options = SieveGenerateOptions(request.externalRequires),
                    )
                }
            val scriptId =
                request.activeScriptId?.also { remote.update(it, content) }
                    ?: remote.create(DEFAULT_SCRIPT_NAME, content).id
            FilterSaveResult(scriptId, content)
        }

    override suspend fun validateScript(content: String): AppResult<FilterValidation> =
        mailResult { remote.validate(content).toDomain() }

    override suspend fun loadVacation(): AppResult<VacationSettings> =
        mailResult { remote.vacation().toDomain() }

    override suspend fun saveVacation(settings: VacationSettings): AppResult<Unit> =
        mailResult { remote.setVacation(settings.toDto()) }
}

private const val SERVER_MANAGED_VACATION_NAME = "vacation"
private const val DEFAULT_SCRIPT_NAME = "filters"
