package dev.kosslan.mail.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.filter.EmbeddedVacationSettings
import dev.kosslan.mail.core.data.filter.FilterAction
import dev.kosslan.mail.core.data.filter.FilterActionType
import dev.kosslan.mail.core.data.filter.FilterCapabilities
import dev.kosslan.mail.core.data.filter.FilterComparator
import dev.kosslan.mail.core.data.filter.FilterCondition
import dev.kosslan.mail.core.data.filter.FilterConditionField
import dev.kosslan.mail.core.data.filter.FilterMatchType
import dev.kosslan.mail.core.data.filter.FilterRepository
import dev.kosslan.mail.core.data.filter.FilterRule
import dev.kosslan.mail.core.data.filter.FilterSaveRequest
import dev.kosslan.mail.core.data.filter.FilterValidation
import dev.kosslan.mail.core.data.filter.VacationSettings
import dev.kosslan.mail.core.data.session.AccountSessionManager
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class FilterSettingsUiState(
    val accountId: String? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSupported: Boolean = true,
    val capabilities: FilterCapabilities? = null,
    val activeScriptId: String? = null,
    val rules: List<FilterRule> = emptyList(),
    val useRawEditor: Boolean = false,
    val rawScript: String = "",
    val externalRequires: List<String> = emptyList(),
    val embeddedVacation: EmbeddedVacationSettings? = null,
    val validation: FilterValidation? = null,
    val vacationSupported: Boolean = false,
    val vacation: VacationSettings = VacationSettings(),
    val isVacationSaving: Boolean = false,
    val error: FilterSettingsError? = null,
)

internal enum class FilterSettingsError {
    LOAD,
    SAVE,
    VALIDATE,
    VACATION,
}

internal sealed interface FilterSettingsAction {
    data class AccountChanged(val accountId: String) : FilterSettingsAction

    data class EditorChanged(val useRawEditor: Boolean) : FilterSettingsAction

    data class RawScriptChanged(val content: String) : FilterSettingsAction

    data object AddRule : FilterSettingsAction

    data class UpdateRule(val rule: FilterRule) : FilterSettingsAction

    data class DeleteRule(val ruleId: String) : FilterSettingsAction

    data class MoveRule(val ruleId: String, val offset: Int) : FilterSettingsAction

    data object ValidateRaw : FilterSettingsAction

    data object SaveFilters : FilterSettingsAction

    data class VacationChanged(val settings: VacationSettings) : FilterSettingsAction

    data object SaveVacation : FilterSettingsAction

    data object DismissError : FilterSettingsAction
}

internal enum class FilterSettingsEffect {
    FILTERS_SAVED,
    VACATION_SAVED,
}

@HiltViewModel
public class FilterSettingsViewModel @Inject internal constructor(
    private val sessions: AccountSessionManager,
) : ViewModel() {
    private val mutableState = MutableStateFlow(FilterSettingsUiState())
    private val effectChannel = Channel<FilterSettingsEffect>(Channel.BUFFERED)
    private var repository: FilterRepository? = null

    internal val state: StateFlow<FilterSettingsUiState> = mutableState.asStateFlow()
    internal val effects: Flow<FilterSettingsEffect> = effectChannel.receiveAsFlow()

    internal fun onAction(action: FilterSettingsAction) {
        when (action) {
            is FilterSettingsAction.AccountChanged -> load(action.accountId)

            is FilterSettingsAction.EditorChanged ->
                mutableState.update { it.copy(useRawEditor = action.useRawEditor) }

            is FilterSettingsAction.RawScriptChanged ->
                mutableState.update { it.copy(rawScript = action.content, validation = null) }

            FilterSettingsAction.AddRule ->
                mutableState.update(FilterSettingsUiState::withAddedRule)

            is FilterSettingsAction.UpdateRule ->
                mutableState.update { it.withUpdatedRule(action.rule) }

            is FilterSettingsAction.DeleteRule ->
                mutableState.update { it.withDeletedRule(action.ruleId) }

            is FilterSettingsAction.MoveRule ->
                mutableState.update { it.withMovedRule(action.ruleId, action.offset) }

            FilterSettingsAction.ValidateRaw -> validateRaw()

            FilterSettingsAction.SaveFilters -> saveFilters()

            is FilterSettingsAction.VacationChanged ->
                mutableState.update { it.copy(vacation = action.settings) }

            FilterSettingsAction.SaveVacation -> saveVacation()

            FilterSettingsAction.DismissError ->
                mutableState.update { it.copy(error = null) }
        }
    }

    private fun load(accountId: String) {
        repository = sessions.filterRepository(accountId)
        val activeRepository = repository
        if (activeRepository == null) {
            mutableState.value =
                FilterSettingsUiState(accountId = accountId, isSupported = false)
            return
        }
        mutableState.value =
            FilterSettingsUiState(
                accountId = accountId,
                isLoading = true,
                isSupported = activeRepository.isSupported,
                vacationSupported = activeRepository.isVacationSupported,
            )
        viewModelScope.launch {
            loadFilters(activeRepository)
            loadVacation(activeRepository)
            mutableState.update { it.copy(isLoading = false) }
        }
    }

    private suspend fun loadFilters(activeRepository: FilterRepository) {
        if (!activeRepository.isSupported) return
        when (val result = activeRepository.loadFilters()) {
            is AppResult.Success ->
                mutableState.update {
                    val snapshot = result.value
                    it.copy(
                        capabilities = snapshot.capabilities,
                        activeScriptId = snapshot.activeScriptId,
                        rules = snapshot.rules,
                        useRawEditor = snapshot.isOpaque,
                        rawScript = snapshot.rawScript,
                        externalRequires = snapshot.externalRequires,
                        embeddedVacation = snapshot.embeddedVacation,
                    )
                }

            is AppResult.Failure ->
                mutableState.update { it.copy(error = FilterSettingsError.LOAD) }
        }
    }

    private suspend fun loadVacation(activeRepository: FilterRepository) {
        if (!activeRepository.isVacationSupported) return
        when (val result = activeRepository.loadVacation()) {
            is AppResult.Success ->
                mutableState.update { it.copy(vacation = result.value) }

            is AppResult.Failure ->
                mutableState.update { it.copy(error = FilterSettingsError.VACATION) }
        }
    }

    private fun validateRaw() {
        val activeRepository = repository ?: return
        val content = state.value.rawScript
        viewModelScope.launch {
            when (val result = activeRepository.validateScript(content)) {
                is AppResult.Success ->
                    mutableState.update { it.copy(validation = result.value) }

                is AppResult.Failure ->
                    mutableState.update { it.copy(error = FilterSettingsError.VALIDATE) }
            }
        }
    }

    private fun saveFilters() {
        val activeRepository = repository ?: return
        if (state.value.isSaving) return
        mutableState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val current = state.value
            if (current.useRawEditor &&
                !validateBeforeRawSave(activeRepository, current.rawScript)
            ) {
                mutableState.update { it.copy(isSaving = false) }
                return@launch
            }
            when (val result = activeRepository.saveFilters(current.toSaveRequest())) {
                is AppResult.Success -> {
                    mutableState.update {
                        it.copy(
                            isSaving = false,
                            activeScriptId = result.value.activeScriptId,
                            rawScript = result.value.rawScript,
                        )
                    }
                    effectChannel.send(FilterSettingsEffect.FILTERS_SAVED)
                }

                is AppResult.Failure ->
                    mutableState.update {
                        it.copy(isSaving = false, error = FilterSettingsError.SAVE)
                    }
            }
        }
    }

    private suspend fun validateBeforeRawSave(
        activeRepository: FilterRepository,
        content: String,
    ): Boolean = when (val validation = activeRepository.validateScript(content)) {
        is AppResult.Success -> {
            mutableState.update { it.copy(validation = validation.value) }
            validation.value.isValid
        }

        is AppResult.Failure -> {
            mutableState.update { it.copy(error = FilterSettingsError.VALIDATE) }
            false
        }
    }

    private fun saveVacation() {
        val activeRepository = repository ?: return
        if (state.value.isVacationSaving) return
        mutableState.update { it.copy(isVacationSaving = true, error = null) }
        viewModelScope.launch {
            when (activeRepository.saveVacation(state.value.vacation)) {
                is AppResult.Success -> {
                    mutableState.update { it.copy(isVacationSaving = false) }
                    effectChannel.send(FilterSettingsEffect.VACATION_SAVED)
                }

                is AppResult.Failure ->
                    mutableState.update {
                        it.copy(
                            isVacationSaving = false,
                            error = FilterSettingsError.VACATION,
                        )
                    }
            }
        }
    }
}

private fun FilterSettingsUiState.toSaveRequest(): FilterSaveRequest = FilterSaveRequest(
    activeScriptId = activeScriptId,
    rules = rules,
    useRawEditor = useRawEditor,
    rawScript = rawScript,
    externalRequires = externalRequires,
    embeddedVacation = embeddedVacation,
)

private fun FilterSettingsUiState.withAddedRule(): FilterSettingsUiState {
    val rule =
        FilterRule(
            id = UUID.randomUUID().toString(),
            name = "",
            conditions =
                listOf(
                    FilterCondition(
                        field = FilterConditionField.SUBJECT,
                        comparator = FilterComparator.CONTAINS,
                        value = "",
                    ),
                ),
            actions = listOf(FilterAction(FilterActionType.KEEP)),
        )
    val insertion = rules.indexOfFirst(FilterRule::isReadOnly)
    val next =
        if (insertion == -1) {
            rules + rule
        } else {
            rules.toMutableList().apply { add(insertion, rule) }
        }
    return copy(rules = next)
}

private fun FilterSettingsUiState.withUpdatedRule(rule: FilterRule): FilterSettingsUiState = copy(
    rules =
        rules.map { existing ->
            if (existing.id == rule.id && !existing.isReadOnly) rule else existing
        },
)

private fun FilterSettingsUiState.withDeletedRule(ruleId: String): FilterSettingsUiState =
    copy(rules = rules.filter { it.id != ruleId || it.isReadOnly })

private fun FilterSettingsUiState.withMovedRule(
    ruleId: String,
    offset: Int,
): FilterSettingsUiState {
    val managed = rules.filterNot(FilterRule::isReadOnly).toMutableList()
    val index = managed.indexOfFirst { it.id == ruleId }
    if (index == -1) return this
    val destination = (index + offset).coerceIn(0, managed.lastIndex)
    if (index != destination) {
        managed.add(destination, managed.removeAt(index))
    }
    return copy(rules = managed + rules.filter(FilterRule::isReadOnly))
}
