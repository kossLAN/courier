package dev.kosslan.mail.lib.vcard

internal data class VCardProperty(
    val name: String,
    val params: Map<String, String>,
    val value: String,
    val rawValue: String,
)

internal fun parseProperty(line: String): VCardProperty? {
    val colon = findValueColon(line)
    if (colon < 1) return null
    val keyPart = stripGroupPrefix(line.substring(0, colon))
    val segments = splitQuoted(keyPart, ';')
    val name = segments.first().uppercase()
    val params = parseParams(segments.drop(1))
    val rawValue = line.substring(colon + 1)
    val value =
        if (params["ENCODING"].equals("QUOTED-PRINTABLE", ignoreCase = true)) {
            decodeQuotedPrintable(rawValue)
        } else {
            rawValue
        }
    return VCardProperty(name, params, decodeVCardValue(value), rawValue)
}

private fun findValueColon(line: String): Int {
    var quoted = false
    line.forEachIndexed { index, character ->
        when {
            character == '"' -> quoted = !quoted
            character == ':' && !quoted -> return index
        }
    }
    return -1
}

private fun stripGroupPrefix(keyPart: String): String {
    val dot = keyPart.indexOf('.')
    if (dot < 0) return keyPart
    val group = keyPart.substring(0, dot)
    return if (';' !in group && group.matches(Regex("[A-Za-z0-9-]+"))) {
        keyPart.substring(dot + 1)
    } else {
        keyPart
    }
}

private fun parseParams(parts: List<String>): Map<String, String> = buildMap {
    parts.filter(String::isNotEmpty).forEach { part ->
        val equals = part.indexOf('=')
        if (equals > 0) {
            val name = part.substring(0, equals).uppercase()
            val raw = part.substring(equals + 1).removeSurrounding("\"")
            put(name, decodeParameterValue(raw))
        } else {
            val token = part.uppercase()
            if (token == "QUOTED-PRINTABLE" || token == "BASE64") {
                put("ENCODING", token)
            } else {
                put("TYPE", listOfNotNull(get("TYPE"), token).joinToString(","))
            }
        }
    }
}

private fun decodeParameterValue(value: String): String =
    value.replace("^n", "\n", ignoreCase = true).replace("^^", "^").replace("^'", "\"")

internal fun Map<String, String>.preference(): Int? =
    get("PREF")?.toIntOrNull() ?: if (get("TYPE")?.split(',')?.any {
            it.equals("PREF", ignoreCase = true)
        } == true
    ) {
        1
    } else {
        null
    }

internal fun Map<String, String>.contexts(): Map<String, Boolean> = buildMap {
    val types = this@contexts["TYPE"].orEmpty().uppercase().split(',')
    if ("WORK" in types) put("work", true)
    if ("HOME" in types) put("private", true)
}

internal fun stripScheme(value: String, scheme: String): String =
    value.removePrefix("$scheme:", ignoreCase = true)

private fun String.removePrefix(prefix: String, ignoreCase: Boolean): String =
    if (startsWith(prefix, ignoreCase = ignoreCase)) substring(prefix.length) else this
