package dev.kosslan.mail.core.datastore

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PushRegistrationMutationsTest {
    @Test
    fun `saving another account preserves existing device mappings`() {
        val first = registration("account-1", "dcid-1")
        val second = registration("account-2", "dcid-2")

        val registrations =
            PushRegistrationMutations.save(
                PushRegistrationMutations.save(emptyList(), first),
                second,
            )

        assertEquals(listOf(first, second), registrations)
    }

    @Test
    fun `saving an account replaces only its previous registration`() {
        val old = registration("account-1", "dcid-old")
        val other = registration("account-2", "dcid-2")
        val replacement = registration("account-1", "dcid-new")

        val registrations = PushRegistrationMutations.save(listOf(old, other), replacement)

        assertEquals(listOf(replacement, other), registrations)
    }

    @Test
    fun `deleting an account removes its device mapping`() {
        val first = registration("account-1", "dcid-1")
        val second = registration("account-2", "dcid-2")

        val registrations = PushRegistrationMutations.delete(listOf(first, second), "account-1")

        assertNull(registrations.find { it.accountId == "account-1" })
        assertEquals(second, registrations.single())
    }

    private fun registration(accountId: String, deviceClientId: String): StoredPushRegistration =
        StoredPushRegistration(
            accountId = accountId,
            deviceClientId = deviceClientId,
            subscriptionId = "subscription-$deviceClientId",
            relayBaseUrl = "https://relay.example.com",
        )
}
