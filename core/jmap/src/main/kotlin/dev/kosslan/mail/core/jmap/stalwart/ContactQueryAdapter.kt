package dev.kosslan.mail.core.jmap.stalwart

import dev.kosslan.mail.core.jmap.CONTACT_QUERY_LIMIT
import dev.kosslan.mail.core.jmap.ContactCardQueryArgs
import dev.kosslan.mail.core.jmap.ContactQueryFilter

/**
 * Builds the deliberately unsorted ContactCard/query accepted by Stalwart.
 *
 * Stalwart 0.16.7 rejects the draft `sort` argument with
 * `unsupportedSort`; callers sort fetched cards locally instead.
 */
internal object ContactQueryAdapter {
    fun arguments(
        accountId: String,
        filter: ContactQueryFilter?,
        limit: Int = CONTACT_QUERY_LIMIT,
    ): ContactCardQueryArgs = ContactCardQueryArgs(
        accountId = accountId,
        filter = filter?.takeUnless { it.text == null && it.inAddressBook == null },
        limit = limit,
    )
}
