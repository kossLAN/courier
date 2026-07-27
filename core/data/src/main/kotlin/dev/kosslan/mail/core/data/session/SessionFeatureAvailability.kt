package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.model.AccountFeatureAvailability

internal fun SessionClient.featureAvailability(): AccountFeatureAvailability =
    AccountFeatureAvailability(
        calendars = supportsCalendars,
        contacts = supportsContacts,
        files = supportsFiles,
        filters = supportsFilters || supportsVacation,
        accountSecurity = supportsAccountSecurity,
    )
