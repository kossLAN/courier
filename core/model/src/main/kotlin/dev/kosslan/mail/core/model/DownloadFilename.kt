package dev.kosslan.mail.core.model

import kotlinx.serialization.Serializable

/** Space transform used after rendering a filename template. */
@Serializable
public enum class SpaceReplacement {
    /** Preserve ordinary spaces. */
    KEEP,

    /** Replace runs of spaces with underscores. */
    UNDERSCORE,

    /** Replace runs of spaces with dashes. */
    DASH,
}

/** Shared filename transformation options. */
public interface FilenameTransformOptions {
    /** How spaces are represented. */
    public val spaceReplacement: SpaceReplacement

    /** Whether the final filename is lowercased. */
    public val lowercase: Boolean

    /** Whether Unicode combining marks are removed. */
    public val stripDiacritics: Boolean

    /** Whether repeated spaces, dashes, and underscores are collapsed. */
    public val collapseSeparators: Boolean
}

/** Template and transformations for exported email or attachment names. */
public data class EmailFilenameOptions(
    public val template: String = DEFAULT_EMAIL_TEMPLATE,
    override val spaceReplacement: SpaceReplacement = SpaceReplacement.KEEP,
    override val lowercase: Boolean = false,
    override val stripDiacritics: Boolean = false,
    override val collapseSeparators: Boolean = true,
) : FilenameTransformOptions

/** Minimal address input needed by the filename renderer. */
public data class FilenameAddress(public val name: String? = null, public val email: String)

/** Minimal email input needed by the filename renderer. */
public data class FilenameEmail(
    public val receivedAt: String?,
    public val sentAt: String?,
    public val from: List<FilenameAddress>,
    public val to: List<FilenameAddress>,
    public val subject: String?,
)

/** Minimal attachment input needed by the filename renderer. */
public data class FilenameAttachment(public val name: String?, public val type: String?)

/** Default template used for `.eml` exports. */
public const val DEFAULT_EMAIL_TEMPLATE: String = "{date} ({from}-{to}) {subject}"

/** Default template used for attachment downloads. */
public const val DEFAULT_ATTACHMENT_TEMPLATE: String = "{filename}"

/** Renders a safe `.eml` filename using [options]. */
public fun emailExportFilename(
    email: FilenameEmail,
    options: EmailFilenameOptions = EmailFilenameOptions(),
): String = FilenameTemplateRenderer.emailExportFilename(email, options)

/** Renders a safe `.eml` filename using a template string. */
public fun emailExportFilename(email: FilenameEmail, template: String): String =
    emailExportFilename(email, EmailFilenameOptions(template = template))

/** Renders a safe attachment filename using [options]. */
public fun attachmentDownloadFilename(
    email: FilenameEmail?,
    attachment: FilenameAttachment,
    options: EmailFilenameOptions =
        EmailFilenameOptions(template = DEFAULT_ATTACHMENT_TEMPLATE),
): String = FilenameTemplateRenderer.attachmentDownloadFilename(email, attachment, options)

/** Renders a safe attachment filename using a template string. */
public fun attachmentDownloadFilename(
    email: FilenameEmail?,
    attachment: FilenameAttachment,
    template: String,
): String = attachmentDownloadFilename(
    email,
    attachment,
    EmailFilenameOptions(template = template),
)

/** Synthetic email used by filename previews and translated oracle tests. */
public fun buildSampleEmail(): FilenameEmail = FilenameEmail(
    receivedAt = SAMPLE_INSTANT,
    sentAt = SAMPLE_INSTANT,
    from = listOf(FilenameAddress(name = "Alice Sender", email = "alice@example.com")),
    to = listOf(FilenameAddress(name = "Bob Recipient", email = "bob@example.com")),
    subject = "Benachrichtigung von Ihrem Gerät",
)
private const val SAMPLE_INSTANT: String = "2026-05-22T14:05:33Z"
