package dev.kosslan.mail.tools.l10n

internal fun placeholderOrder(value: String): List<String> =
    (NAMED_PLACEHOLDER.findAll(value) + ICU_PLURAL_PLACEHOLDER.findAll(value))
        .map { it.groupValues[1] }
        .distinct()
        .toList()

internal fun positionalText(value: String, order: List<String>): String {
    val protectedFormats = protectAndroidFormats(value)
    val converted =
        NAMED_PLACEHOLDER.replace(protectedFormats.value.replace("%", "%%")) { match ->
            val name = match.groupValues[1]
            val index = order.indexOf(name)
            require(index >= 0) { "Translation introduced unknown placeholder {$name}" }
            "%${index + 1}\$s"
        }
    return protectedFormats.restore(converted)
}

private fun protectAndroidFormats(value: String): ProtectedFormats {
    val formats = mutableListOf<String>()
    val protected =
        ANDROID_FORMAT.replace(value) { match ->
            val marker = "ANDROIDFORMAT${formats.size}TOKEN"
            formats += match.value
            marker
        }
    return ProtectedFormats(protected, formats)
}

private data class ProtectedFormats(val value: String, val formats: List<String>) {
    fun restore(converted: String): String = formats.foldIndexed(converted) { index, text, format ->
        text.replace("ANDROIDFORMAT${index}TOKEN", format)
    }
}

private val NAMED_PLACEHOLDER = Regex("""\{([A-Za-z][A-Za-z0-9_]*)}""")
private val ICU_PLURAL_PLACEHOLDER = Regex("""\{([A-Za-z][A-Za-z0-9_]*),\s*plural,""")
private val ANDROID_FORMAT = Regex("""%(?:\d+\$)?[a-zA-Z%]""")
