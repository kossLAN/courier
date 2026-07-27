package dev.kosslan.mail.core.model

import kotlinx.serialization.Serializable

/**
 * Optional nested replacements applied to one local account.
 *
 * Surfaces that span every account — the unified calendar, and anything
 * global like language or theme — are deliberately absent: a replacement
 * nobody can resolve an account for would never be read back.
 */
@Serializable
public data class AccountSettingsOverrides(
    public val general: GeneralSettings? = null,
    public val privacy: PrivacySettings? = null,
    public val appearance: AppearanceSettings? = null,
    public val composing: ComposeSettings? = null,
    public val reading: ReadingSettings? = null,
    public val swipe: SwipeSettings? = null,
    public val archive: ArchiveSettings? = null,
    public val contacts: ContactsSettings? = null,
    public val files: FilesSettings? = null,
    public val notifications: NotificationSettings? = null,
    public val downloads: DownloadSettings? = null,
    public val offlineCache: OfflineCacheSettings? = null,
    public val filters: FilterUiSettings? = null,
)

/**
 * Complete non-secret application settings document.
 *
 * Credentials are deliberately excluded. Account-specific differences are
 * stored as nested replacements in [accountOverrides].
 */
@Serializable
public data class AppSettings(
    public val general: GeneralSettings = GeneralSettings(),
    public val privacy: PrivacySettings = PrivacySettings(),
    public val appearance: AppearanceSettings = AppearanceSettings(),
    public val composing: ComposeSettings = ComposeSettings(),
    public val reading: ReadingSettings = ReadingSettings(),
    public val swipe: SwipeSettings = SwipeSettings(),
    public val archive: ArchiveSettings = ArchiveSettings(),
    public val contacts: ContactsSettings = ContactsSettings(),
    public val calendar: CalendarSettings = CalendarSettings(),
    public val files: FilesSettings = FilesSettings(),
    public val notifications: NotificationSettings = NotificationSettings(),
    public val downloads: DownloadSettings = DownloadSettings(),
    public val offlineCache: OfflineCacheSettings = OfflineCacheSettings(),
    public val filters: FilterUiSettings = FilterUiSettings(),
    public val accountOverrides: Map<String, AccountSettingsOverrides> = emptyMap(),
) {
    /** Resolves global settings with the nested replacements for [accountId]. */
    public fun effectiveFor(accountId: String): AppSettings {
        val override = accountOverrides[accountId]
        return if (override == null) this else override.applyTo(this)
    }
}

private fun AccountSettingsOverrides.applyTo(base: AppSettings): AppSettings {
    val mail =
        base.copy(
            general = general ?: base.general,
            privacy = privacy ?: base.privacy,
            appearance = appearance ?: base.appearance,
            composing = composing ?: base.composing,
            reading = reading ?: base.reading,
            swipe = swipe ?: base.swipe,
            archive = archive ?: base.archive,
        )
    return applyProductivityTo(mail)
}

private fun AccountSettingsOverrides.applyProductivityTo(base: AppSettings): AppSettings =
    base.copy(
        contacts = contacts ?: base.contacts,
        files = files ?: base.files,
        notifications = notifications ?: base.notifications,
        downloads = downloads ?: base.downloads,
        offlineCache = offlineCache ?: base.offlineCache,
        filters = filters ?: base.filters,
        accountOverrides = emptyMap(),
    )
