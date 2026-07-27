package dev.kosslan.mail.core.database

import androidx.room.Embedded

internal data class EmailPageRow(
    @Embedded
    val email: EmailEntity,
)
