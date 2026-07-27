package dev.kosslan.mail.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

internal object AppLocaleController {
    fun apply(languageTag: String?) {
        val locales =
            if (languageTag == null) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(languageTag)
            }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
