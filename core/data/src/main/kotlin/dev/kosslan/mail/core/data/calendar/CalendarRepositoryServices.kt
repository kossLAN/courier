package dev.kosslan.mail.core.data.calendar

internal data class CalendarRepositoryServices(
    val mutationPlanner: RecurrenceMutationPlanner = RecurrenceMutationPlanner(),
    val birthdayContactSource: BirthdayContactSource = EmptyBirthdayContactSource,
)
