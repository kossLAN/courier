package dev.kosslan.mail.core.data.filter

import dev.kosslan.mail.core.jmap.SieveCapabilitiesDto
import dev.kosslan.mail.core.jmap.SieveValidationDto
import dev.kosslan.mail.core.jmap.VacationResponseDto
import dev.kosslan.mail.lib.sieve.VacationSieveConfig

internal fun SieveCapabilitiesDto.toDomain(): FilterCapabilities = FilterCapabilities(
    implementation = implementation,
    maxSizeScriptName = maxSizeScriptName,
    maxSizeScript = maxSizeScript,
    maxNumberScripts = maxNumberScripts,
    maxNumberRedirects = maxNumberRedirects,
    sieveExtensions = sieveExtensions,
    notificationMethods = notificationMethods,
    externalLists = externalLists,
)

internal fun SieveValidationDto.toDomain(): FilterValidation = FilterValidation(isValid, errors)

internal fun VacationSieveConfig.toDomain(): EmbeddedVacationSettings =
    EmbeddedVacationSettings(isEnabled, subject, textBody)

internal fun EmbeddedVacationSettings.toLib(): VacationSieveConfig =
    VacationSieveConfig(isEnabled, subject, textBody)

internal fun VacationResponseDto.toDomain(): VacationSettings = VacationSettings(
    isEnabled = isEnabled,
    fromDate = fromDate,
    toDate = toDate,
    subject = subject.orEmpty(),
    textBody = textBody.orEmpty(),
    htmlBody = htmlBody,
)

internal fun VacationSettings.toDto(): VacationResponseDto = VacationResponseDto(
    isEnabled = isEnabled,
    fromDate = fromDate,
    toDate = toDate,
    subject = subject.ifBlank { null },
    textBody = textBody.ifBlank { null },
    htmlBody = htmlBody,
)
