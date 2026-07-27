package dev.kosslan.mail.lib.jscalendar

import java.time.LocalDate

internal fun String?.validEditorDate(): String? = this
    ?.take(EDITOR_DATE_LENGTH)
    ?.let { value -> runCatching { LocalDate.parse(value) }.getOrNull()?.toString() }

private const val EDITOR_DATE_LENGTH: Int = 10
