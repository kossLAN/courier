package dev.kosslan.mail.core.model

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId

internal object FilenameTemplateRenderer {
    fun emailExportFilename(email: FilenameEmail, options: EmailFilenameOptions): String {
        val rendered = render(options.template, emailVariables(email))
        val cleaned = sanitizePart(rendered, MAX_FILENAME_LENGTH)
        val transformed = applyTransforms(cleaned, options)
        return "${transformed.take(MAX_FILENAME_LENGTH).ifEmpty { EMAIL_FALLBACK }}.eml"
    }

    fun attachmentDownloadFilename(
        email: FilenameEmail?,
        attachment: FilenameAttachment,
        options: EmailFilenameOptions,
    ): String {
        if (email == null) {
            val raw = attachment.name?.trim().orEmpty().ifEmpty { ATTACHMENT_FALLBACK }
            val cleaned = sanitizePart(raw, MAX_FILENAME_LENGTH).ifEmpty { ATTACHMENT_FALLBACK }
            return applyTransforms(cleaned, options).ifEmpty { cleaned }
        }
        return attachmentFilename(email, attachment, options)
    }

    private fun attachmentFilename(
        email: FilenameEmail,
        attachment: FilenameAttachment,
        options: EmailFilenameOptions,
    ): String {
        val variables = attachmentVariables(email, attachment)
        val rendered =
            TOKEN_REGEX.replace(options.template) { match ->
                val key = match.groupValues[1]
                val value = variables[key].orEmpty()
                if (key ==
                    "filename"
                ) {
                    value.replace(UNSAFE_CHAR_REGEX, "_")
                } else {
                    sanitizePart(value)
                }
            }
        val cleaned = sanitizePart(rendered, MAX_FILENAME_LENGTH).ifEmpty { ATTACHMENT_FALLBACK }
        val stem = applyTransforms(cleaned, options).ifEmpty { cleaned }
        val extension = variables.getValue("ext")
        return when {
            options.template.contains(EXTENSION_TOKEN_REGEX) -> stem
            extension.isEmpty() -> stem
            else -> "$stem.${if (options.lowercase) extension.lowercase() else extension}"
        }
    }

    private fun emailVariables(email: FilenameEmail): Map<String, String> {
        val date = dateParts(email.receivedAt ?: email.sentAt)
        val from = addressLabel(email.from.firstOrNull())
        val to = addressLabel(email.to.firstOrNull())
        return date +
            mapOf(
                "from" to from.label,
                "from_email" to from.email,
                "from_name" to from.name,
                "to" to to.label,
                "to_email" to to.email,
                "to_name" to to.name,
                "subject" to email.subject.orEmpty().ifEmpty { "no subject" },
            )
    }

    private fun attachmentVariables(
        email: FilenameEmail,
        attachment: FilenameAttachment,
    ): Map<String, String> {
        val filename = attachment.name?.trim().orEmpty().ifEmpty { ATTACHMENT_FALLBACK }
        val dot = filename.lastIndexOf('.')
        val hasExtension = dot > 0 && dot < filename.lastIndex
        return emailVariables(email) +
            mapOf(
                "filename" to filename,
                "name" to if (hasExtension) filename.substring(0, dot) else filename,
                "ext" to if (hasExtension) filename.substring(dot + 1) else "",
            )
    }

    private fun dateParts(value: String?): Map<String, String> {
        val date =
            value
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
                ?.atZone(ZoneId.systemDefault())
                ?: return INVALID_DATE_PARTS
        val year = date.year.toString().padStart(YEAR_DIGITS, '0')
        val month = date.monthValue.toString().padStart(TWO_DIGITS, '0')
        val day = date.dayOfMonth.toString().padStart(TWO_DIGITS, '0')
        val time =
            listOf(date.hour, date.minute, date.second)
                .joinToString(".") { it.toString().padStart(TWO_DIGITS, '0') }
        return mapOf(
            "date" to "$year-$month-$day $time",
            "date_short" to "$year-$month-$day",
            "time" to time,
            "year" to year,
            "month" to month,
            "day" to day,
        )
    }

    private fun addressLabel(address: FilenameAddress?): AddressLabel {
        if (address == null) {
            return AddressLabel("", "", "unknown")
        }
        val name = address.name?.trim().orEmpty()
        val email = address.email
        val label = name.ifEmpty {
            email.substringBefore('@').ifEmpty { email.ifEmpty { "unknown" } }
        }
        return AddressLabel(name, email, label)
    }

    private fun render(template: String, variables: Map<String, String>): String =
        TOKEN_REGEX.replace(template) { match ->
            sanitizePart(variables[match.groupValues[1]].orEmpty())
        }

    private fun sanitizePart(input: String, maxLength: Int = MAX_PART_LENGTH): String = input
        .replace(UNSAFE_CHAR_REGEX, "_")
        .replace(UNDERSCORE_RUN_REGEX, "_")
        .replace(WHITESPACE_RUN_REGEX, " ")
        .trim()
        .replace(EDGE_SEPARATOR_REGEX, "")
        .take(maxLength)

    private fun applyTransforms(input: String, options: FilenameTransformOptions): String {
        var transformed =
            if (options.stripDiacritics) {
                Normalizer
                    .normalize(input, Normalizer.Form.NFD)
                    .replace(COMBINING_MARK_REGEX, "")
            } else {
                input
            }
        transformed =
            when (options.spaceReplacement) {
                SpaceReplacement.KEEP -> transformed
                SpaceReplacement.UNDERSCORE -> transformed.replace(SPACE_RUN_REGEX, "_")
                SpaceReplacement.DASH -> transformed.replace(SPACE_RUN_REGEX, "-")
            }
        if (options.collapseSeparators) {
            transformed =
                transformed
                    .replace(UNDERSCORE_RUN_REGEX, "_")
                    .replace(DASH_RUN_REGEX, "-")
                    .replace(SPACE_RUN_REGEX, " ")
        }
        if (options.lowercase) {
            transformed = transformed.lowercase()
        }
        return transformed.replace(TRANSFORM_EDGE_REGEX, "")
    }

    private data class AddressLabel(val name: String, val email: String, val label: String)

    private val INVALID_DATE_PARTS =
        mapOf(
            "date" to "0000-00-00 00.00.00",
            "date_short" to "0000-00-00",
            "time" to "00.00.00",
            "year" to "0000",
            "month" to "00",
            "day" to "00",
        )
    private val UNSAFE_CHAR_REGEX = Regex("""[^\p{L}\p{N} _\-().,!@#&+=\[\]{}']""")

    // The closing brace must stay escaped: Android's ICU regex engine rejects a
    // bare } that the JVM engine (and therefore unit tests) silently accepts.
    private val TOKEN_REGEX = Regex("""\{(\w+)\}""")
    private val EXTENSION_TOKEN_REGEX = Regex("""\{(?:ext|filename)\}""")
    private val UNDERSCORE_RUN_REGEX = Regex("_+")
    private val DASH_RUN_REGEX = Regex("-+")
    private val SPACE_RUN_REGEX = Regex(" +")
    private val WHITESPACE_RUN_REGEX = Regex("""\s+""")
    private val COMBINING_MARK_REGEX = Regex("""\p{M}+""")
    private val EDGE_SEPARATOR_REGEX = Regex("""^[._-]+|[._-]+$""")
    private val TRANSFORM_EDGE_REGEX = Regex("""^[._\- ]+|[._\- ]+$""")
    private const val EMAIL_FALLBACK: String = "email"
    private const val ATTACHMENT_FALLBACK: String = "attachment"
    private const val MAX_PART_LENGTH: Int = 80
    private const val MAX_FILENAME_LENGTH: Int = 200
    private const val YEAR_DIGITS: Int = 4
    private const val TWO_DIGITS: Int = 2
}
