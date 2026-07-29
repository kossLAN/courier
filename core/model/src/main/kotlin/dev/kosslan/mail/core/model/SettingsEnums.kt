package dev.kosslan.mail.core.model

import kotlinx.serialization.Serializable

/** Policy for loading remote images and other sender-controlled resources. */
@Serializable
public enum class ExternalContentPolicy {
    /** Load remote content without prompting. */
    ALLOW,

    /** Never load remote content. */
    BLOCK,

    /** Ask before loading remote content. */
    ASK,
}

/** Application color-scheme selection. */
@Serializable
public enum class ThemeMode {
    /** Always use the light scheme. */
    LIGHT,

    /** Always use the dark scheme. */
    DARK,

    /** Follow the Android system scheme. */
    SYSTEM,
}

/** Launcher icon artwork selection. */
@Serializable
public enum class AppIcon {
    /** Cream satchel on the orange field. */
    ORANGE,

    /** Orange satchel on a white field. */
    WHITE,
}

/** How much of the screen the mailbox drawer covers while open. */
@Serializable
public enum class MailboxDrawerWidth {
    /** Leave the message list and its scrim visible alongside the drawer. */
    PARTIAL,

    /** Cover the whole screen. */
    FULL,
}

/** User-selected application text scale. */
@Serializable
public enum class FontSize {
    /** Smaller application text. */
    SMALL,

    /** Default application text. */
    MEDIUM,

    /** Larger application text. */
    LARGE,
}

/** Information density used by lists and toolbars. */
@Serializable
public enum class DisplayDensity {
    /** Minimum spacing for the most visible rows. */
    EXTRA_COMPACT,

    /** Reduced spacing. */
    COMPACT,

    /** Default spacing. */
    REGULAR,

    /** Increased spacing and touch-target breathing room. */
    COMFORTABLE,
}

/** Behavior used when deleting a message. */
@Serializable
public enum class DeleteAction {
    /** Move the message to Trash. */
    TRASH,

    /** Mark the message read before moving it to Trash. */
    TRASH_AND_READ,

    /** Permanently delete the message. */
    PERMANENT,
}

/** Primary mail screen layout. */
@Serializable
public enum class MailLayout {
    /** Show list and reader together when space permits. */
    SPLIT,

    /** Focus on either the list or reader. */
    FOCUS,
}

/** Default action when an attachment is selected. */
@Serializable
public enum class MailAttachmentAction {
    /** Open a safe in-app preview when supported. */
    PREVIEW,

    /** Download the attachment immediately. */
    DOWNLOAD,
}

/** Attachment indicator position in the message header. */
@Serializable
public enum class AttachmentPosition {
    /** Place attachment indicators beside the sender. */
    BESIDE_SENDER,

    /** Place attachment indicators below the header. */
    BELOW_HEADER,
}

/** Action assigned to a mail-list swipe direction. */
@Serializable
public enum class SwipeAction {
    /** Do nothing. */
    NONE,

    /** Archive the message. */
    ARCHIVE,

    /** Delete the message. */
    DELETE,

    /** Mark the message as spam. */
    SPAM,

    /** Toggle read status. */
    READ,

    /** Toggle starred status. */
    STAR,

    /** Toggle pinned status. */
    PIN,

    /** Open the move destination picker. */
    MOVE,
}

/** Gesture behavior after the swipe threshold is reached. */
@Serializable
public enum class SwipeMode {
    /** Perform the action immediately. */
    INSTANT,

    /** Reveal an action that requires a tap. */
    REVEAL,
}

/** Action available in the reader's configurable quick-action bar. */
@Serializable
public enum class QuickAction {
    /** Reply to the sender. */
    REPLY,

    /** Reply to every recipient. */
    REPLY_ALL,

    /** Forward the message. */
    FORWARD,

    /** Delete the message. */
    DELETE,

    /** Archive the message. */
    ARCHIVE,

    /** Mark the message unread. */
    MARK_UNREAD,

    /** Toggle starred status. */
    STAR,

    /** Move the message. */
    MOVE,

    /** Mark the message as spam. */
    SPAM,

    /** Edit message keywords. */
    TAG,
}

/** Folder strategy used for archiving mail. */
@Serializable
public enum class ArchiveMode {
    /** Use one archive mailbox. */
    SINGLE,

    /** Create one archive mailbox per year. */
    YEAR,

    /** Create one archive mailbox per month. */
    MONTH,
}

/** Placement of folders in the files feature. */
@Serializable
public enum class FilesFolderLayout {
    /** Show folders in the main item list. */
    INLINE,

    /** Show folders in a separate navigation surface. */
    SIDEBAR,
}

/** Default files collection presentation. */
@Serializable
public enum class FilesViewMode {
    /** Vertical list. */
    LIST,

    /** Thumbnail grid. */
    GRID,
}

/** Property used to sort files. */
@Serializable
public enum class FilesSortKey {
    /** File name. */
    NAME,

    /** File size. */
    SIZE,

    /** Last modification time. */
    MODIFIED,
}

/** Direction used when sorting files. */
@Serializable
public enum class SortDirection {
    /** Lowest or earliest value first. */
    ASCENDING,

    /** Highest or latest value first. */
    DESCENDING,
}

/** User-selected notification sound. */
@Serializable
public enum class NotificationSound {
    /** Android's default notification sound. */
    DEFAULT,

    /** Bundled chime sound. */
    CHIME,

    /** Bundled ping sound. */
    PING,

    /** Bundled pop sound. */
    POP,

    /** Silent notification. */
    NONE,
}
