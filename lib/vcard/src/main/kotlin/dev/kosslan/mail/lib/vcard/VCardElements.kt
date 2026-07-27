package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonElement

internal fun stringElement(value: String): JsonElement =
    jsonObject("value" to value).getValue("value")

internal fun booleanElement(value: Boolean): JsonElement =
    jsonObject("value" to value).getValue("value")
