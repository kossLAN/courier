package dev.kosslan.mail.core.model

import kotlinx.serialization.Serializable

/** Sender-controlled content and privacy preferences. */
@Serializable
public data class PrivacySettings(
    public val externalContentPolicy: ExternalContentPolicy = ExternalContentPolicy.ASK,
    public val trustedSenders: List<String> = emptyList(),
    public val trustAddressBookSenders: Boolean = false,
    public val showSenderFavicons: Boolean = true,
    public val hideInlineImageAttachments: Boolean = true,
)

/** Material presentation preferences shared by application screens. */
@Serializable
public data class AppearanceSettings(
    public val theme: ThemeMode = ThemeMode.SYSTEM,
    public val appIcon: AppIcon = AppIcon.ORANGE,
    public val mailboxDrawerWidth: MailboxDrawerWidth = MailboxDrawerWidth.PARTIAL,
    public val fontSize: FontSize = FontSize.MEDIUM,
    public val density: DisplayDensity = DisplayDensity.REGULAR,
    public val showToolbarLabels: Boolean = true,
    public val animationsEnabled: Boolean = true,
    public val emailAlwaysLightMode: Boolean = false,
)

/** Message composition and sending preferences. */
@Serializable
public data class ComposeSettings(
    public val autoSelectReplyIdentity: Boolean = true,
    public val attachmentReminderEnabled: Boolean = true,
    public val attachmentReminderKeywords: List<String> =
        listOf("attached", "attachment", "attaching", "enclosed"),
    public val plainTextMode: Boolean = false,
    public val sendDelaySeconds: Int = 0,
)

/** Message-list and reader behavior preferences. */
@Serializable
public data class ReadingSettings(
    public val markAsReadDelaySeconds: Int = 0,
    public val deleteAction: DeleteAction = DeleteAction.TRASH,
    public val permanentlyDeleteJunk: Boolean = false,
    public val showPreview: Boolean = true,
    public val mailLayout: MailLayout = MailLayout.SPLIT,
    public val emailsPerPage: Int = 25,
    public val disableThreading: Boolean = false,
    public val attachmentAction: MailAttachmentAction = MailAttachmentAction.PREVIEW,
    public val attachmentPosition: AttachmentPosition = AttachmentPosition.BESIDE_SENDER,
    public val bottomQuickActions: List<QuickAction> =
        listOf(QuickAction.REPLY, QuickAction.REPLY_ALL, QuickAction.FORWARD),
)

/** Mail-list swipe gesture preferences. */
@Serializable
public data class SwipeSettings(
    public val leftAction: SwipeAction = SwipeAction.ARCHIVE,
    public val rightAction: SwipeAction = SwipeAction.READ,
    public val mode: SwipeMode = SwipeMode.INSTANT,
)

/** Archive mailbox organization preference. */
@Serializable
public data class ArchiveSettings(public val mode: ArchiveMode = ArchiveMode.SINGLE)

/** Background body-cache limits for offline reading. */
@Serializable
public data class OfflineCacheSettings(
    public val enabled: Boolean = false,
    public val days: Int = 7,
    public val maxMegabytes: Int = 50,
)
