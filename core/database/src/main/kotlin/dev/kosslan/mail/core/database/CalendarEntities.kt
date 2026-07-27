package dev.kosslan.mail.core.database

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "calendars",
    primaryKeys = ["accountId", "id"],
    indices = [Index(value = ["accountId"])],
)
internal data class CalendarEntity(
    val accountId: String,
    val id: String,
    val name: String,
    val description: String?,
    val color: String?,
    val isVisible: Boolean,
    val isSubscribed: Boolean,
    val isDefault: Boolean,
    val sortOrder: Int,
    val myRightsJson: String,
)

@Entity(
    tableName = "calendar_events",
    primaryKeys = ["accountId", "id"],
    indices = [Index(value = ["accountId"])],
)
internal data class CalendarEventEntity(
    val accountId: String,
    val id: String,
    val calendarIdsJson: String,
    val title: String,
    val start: String,
    val payloadJson: String,
)
