package dev.kosslan.mail.tools.l10n

internal data class NativeCatalog(
    val strings: Map<String, String>,
    val plurals: Map<String, Map<String, String>>,
    val lintIgnores: Map<String, Set<String>>,
)
