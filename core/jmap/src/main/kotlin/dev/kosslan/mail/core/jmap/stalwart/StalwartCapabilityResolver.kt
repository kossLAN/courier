package dev.kosslan.mail.core.jmap.stalwart

import dev.kosslan.mail.core.jmap.JmapCapabilities
import dev.kosslan.mail.core.jmap.JmapSession

/**
 * Stalwart v1.0 advertises `urn:stalwart:jmap` on the signed-in account but
 * omits it from the session-global capability map. Treat that account-scoped
 * advertisement as sufficient only for Stalwart's own extension.
 */
internal object StalwartCapabilityResolver {
    fun accountAdvertises(session: JmapSession, accountId: String?, capability: String): Boolean =
        capability == JmapCapabilities.STALWART &&
            accountId != null &&
            session.accounts[accountId]
                ?.accountCapabilities
                ?.containsKey(capability) == true
}
