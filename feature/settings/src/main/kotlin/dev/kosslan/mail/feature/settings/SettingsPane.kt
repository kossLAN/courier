package dev.kosslan.mail.feature.settings

internal enum class SettingsPane(
    val titleResource: Int,
    val descriptionResource: Int,
    val group: SettingsGroup,
) {
    ACCOUNTS(
        R.string.settings_accounts,
        R.string.settings_accounts_description,
        SettingsGroup.GENERAL,
    ),
    GENERAL(
        R.string.settings_general,
        R.string.settings_general_description,
        SettingsGroup.GENERAL,
    ),
    NOTIFICATIONS(
        R.string.settings_notifications,
        R.string.settings_notifications_description,
        SettingsGroup.GENERAL,
    ),
    CALENDAR(
        R.string.settings_calendar,
        R.string.settings_calendar_description,
        SettingsGroup.GENERAL,
    ),
    APPEARANCE(
        R.string.settings_appearance,
        R.string.settings_appearance_description,
        SettingsGroup.APPEARANCE,
    ),
    LAYOUT(
        R.string.settings_layout,
        R.string.settings_layout_description,
        SettingsGroup.APPEARANCE,
    ),
    READING(
        R.string.settings_reading,
        R.string.settings_reading_description,
        SettingsGroup.MAIL,
    ),
    COMPOSING(
        R.string.settings_composing,
        R.string.settings_composing_description,
        SettingsGroup.MAIL,
    ),
    DOWNLOADS(
        R.string.settings_downloads,
        R.string.settings_downloads_description,
        SettingsGroup.MAIL,
    ),
    FILTERS(
        R.string.settings_filters,
        R.string.settings_filters_description,
        SettingsGroup.MAIL,
    ),
    SECURITY(
        R.string.security_title,
        R.string.settings_security_description,
        SettingsGroup.PRIVACY,
    ),
    CONTENT_SENDERS(
        R.string.settings_content_senders,
        R.string.settings_content_senders_description,
        SettingsGroup.PRIVACY,
    ),
    ABOUT_DATA(
        R.string.settings_about_data,
        R.string.settings_about_data_description,
        SettingsGroup.ADVANCED,
    ),
}

internal enum class SettingsGroup(val titleResource: Int) {
    GENERAL(R.string.settings_group_general),
    APPEARANCE(R.string.settings_group_appearance),
    MAIL(R.string.settings_group_mail),
    PRIVACY(R.string.settings_group_privacy),
    ADVANCED(R.string.settings_group_advanced),
}
