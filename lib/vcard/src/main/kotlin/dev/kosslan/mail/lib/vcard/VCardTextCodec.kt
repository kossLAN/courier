package dev.kosslan.mail.lib.vcard

internal fun normalizedLines(value: String): List<String> {
    val unfolded =
        value
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("\n[ \t]"), "")
            .split('\n')
    return joinQuotedPrintableLines(unfolded)
}

private fun joinQuotedPrintableLines(lines: List<String>): List<String> = buildList {
    var index = 0
    while (index < lines.size) {
        var line = lines[index]
        if (line.contains(";ENCODING=QUOTED-PRINTABLE", ignoreCase = true)) {
            while (line.endsWith('=') && index + 1 < lines.size) {
                index += 1
                line = line.dropLast(1) + lines[index]
            }
        }
        add(line)
        index += 1
    }
}

internal fun splitQuoted(value: String, delimiter: Char): List<String> = buildList {
    var quoted = false
    var escaped = false
    val part = StringBuilder()
    value.forEach { character ->
        when {
            escaped -> {
                part.append(character)
                escaped = false
            }

            character == '\\' -> {
                part.append(character)
                escaped = true
            }

            character == '"' -> {
                quoted = !quoted
                part.append(character)
            }

            character == delimiter && !quoted -> {
                add(part.toString())
                part.clear()
            }

            else -> part.append(character)
        }
    }
    add(part.toString())
}

internal fun decodeVCardValue(value: String): String {
    val result = StringBuilder()
    var index = 0
    while (index < value.length) {
        if (value[index] == '\\' && index + 1 < value.length) {
            when (val next = value[index + 1]) {
                'n', 'N' -> result.append('\n')

                ',', ';', '\\' -> result.append(next)

                else -> {
                    result.append('\\')
                    result.append(next)
                }
            }
            index += ESCAPED_CHARACTER_WIDTH
        } else {
            result.append(value[index])
            index += 1
        }
    }
    return result.toString()
}

internal fun encodeVCardValue(value: String): String = value
    .replace("\\", "\\\\")
    .replace(";", "\\;")
    .replace(",", "\\,")
    .replace("\n", "\\n")

internal fun decodeQuotedPrintable(value: String): String {
    val bytes = ArrayList<Byte>(value.length)
    var index = 0
    while (index < value.length) {
        val hexEnd = index + QUOTED_PRINTABLE_TOKEN_WIDTH
        if (value[index] == '=' && hexEnd <= value.length) {
            val hex = value.substring(index + 1, hexEnd)
            val byte = hex.toIntOrNull(HEX_RADIX)
            if (byte != null) {
                bytes += byte.toByte()
                index += QUOTED_PRINTABLE_TOKEN_WIDTH
                continue
            }
        }
        bytes += value[index].code.toByte()
        index += 1
    }
    return bytes.toByteArray().toString(Charsets.UTF_8)
}

private const val ESCAPED_CHARACTER_WIDTH = 2
private const val QUOTED_PRINTABLE_TOKEN_WIDTH = 3
private const val HEX_RADIX = 16
