package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.data.calendar.CalendarRepository
import dev.kosslan.mail.core.data.calendar.CalendarRepositoryServices
import dev.kosslan.mail.core.data.calendar.CalendarUserIdentity
import dev.kosslan.mail.core.data.calendar.DatabaseBirthdayContactSource
import dev.kosslan.mail.core.data.calendar.DatabaseCalendarStorage
import dev.kosslan.mail.core.data.calendar.DefaultCalendarRepository
import dev.kosslan.mail.core.database.AccountMailStore

internal fun createCalendarRepository(
    organizerEmail: String,
    store: AccountMailStore,
    resources: SessionResources,
): CalendarRepository? {
    if (!resources.client.supportsCalendars) return null
    return DefaultCalendarRepository(
        storage = DatabaseCalendarStorage(store),
        remote = resources.client.calendarRemoteDataSource,
        userIdentity =
            CalendarUserIdentity(
                organizerEmail = organizerEmail,
                currentUserEmails =
                    setOf(
                        organizerEmail,
                        resources.client.currentCredentials.username,
                    ),
            ),
        services =
            CalendarRepositoryServices(
                birthdayContactSource = DatabaseBirthdayContactSource(store),
            ),
    )
}
