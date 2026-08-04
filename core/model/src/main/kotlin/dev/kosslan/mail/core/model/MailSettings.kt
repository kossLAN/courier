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

/**
 * Mail-list swipe gesture preferences.
 *
 * Each direction reveals its actions in order as buttons under the row; a
 * full swipe performs the first action directly. [leftActions] belong to a
 * leftward swipe (buttons revealed at the row's end), [rightActions] to a
 * rightward one. An empty list disables that direction.
 */
@Serializable
public data class SwipeSettings(
    public val leftActions: List<SwipeAction> = listOf(SwipeAction.DELETE),
    public val rightActions: List<SwipeAction> = listOf(SwipeAction.READ),
) {
    /** Drops duplicates and caps each direction at [MAX_SWIPE_ACTIONS]. */
    public fun sanitized(): SwipeSettings = SwipeSettings(
        leftActions = leftActions.distinct().take(MAX_SWIPE_ACTIONS),
        rightActions = rightActions.distinct().take(MAX_SWIPE_ACTIONS),
    )

    public companion object {
        /** The most actions one swipe direction can reveal. */
        public const val MAX_SWIPE_ACTIONS: Int = 3
    }
}

/** Background body-cache limits for offline reading. */
@Serializable
public data class OfflineCacheSettings(
    public val enabled: Boolean = false,
    public val days: Int = 7,
    public val maxMegabytes: Int = 50,
)
