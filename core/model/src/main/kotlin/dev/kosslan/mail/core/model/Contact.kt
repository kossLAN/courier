package dev.kosslan.mail.core.model

/** Stable identity of a contact card inside one JMAP account. */
public data class ContactKey(public val accountId: String, public val id: String)

/** Stable identity of an address book inside one JMAP account. */
public data class AddressBookKey(public val accountId: String, public val id: String)

/** Contact kinds exposed by RFC 9553. */
public enum class ContactKind {
    /** A person. */
    INDIVIDUAL,

    /** A contact group whose [Contact.memberIds] reference other cards. */
    GROUP,

    /** An organization. */
    ORG,

    /** A physical or virtual location. */
    LOCATION,

    /** A device. */
    DEVICE,

    /** An application identity. */
    APPLICATION,
}

/** One email address attached to a contact. */
public data class ContactEmail(
    public val id: String,
    public val address: String,
    public val label: String? = null,
    public val isWork: Boolean = false,
    public val isPrivate: Boolean = false,
    public val preference: Int? = null,
)

/** One telephone number attached to a contact. */
public data class ContactPhone(
    public val id: String,
    public val number: String,
    public val label: String? = null,
    public val features: Set<String> = emptySet(),
    public val isWork: Boolean = false,
    public val isPrivate: Boolean = false,
    public val preference: Int? = null,
)

/** UI-safe contact card mapped from an opaque RFC 9553 object. */
public data class Contact(
    public val key: ContactKey,
    public val uid: String? = null,
    public val kind: ContactKind = ContactKind.INDIVIDUAL,
    public val displayName: String,
    public val givenName: String = "",
    public val surname: String = "",
    public val emails: List<ContactEmail> = emptyList(),
    public val phones: List<ContactPhone> = emptyList(),
    public val organization: String? = null,
    public val title: String? = null,
    public val notes: String? = null,
    public val addressBookIds: Set<String> = emptySet(),
    public val keywords: Set<String> = emptySet(),
    public val memberIds: Set<String> = emptySet(),
) {
    /** Whether this card represents a group rather than an individual entry. */
    public val isGroup: Boolean
        get() = kind == ContactKind.GROUP
}

/** Editable fields accepted by contact repositories. */
public data class ContactDraft(
    public val displayName: String,
    public val givenName: String = "",
    public val surname: String = "",
    public val kind: ContactKind = ContactKind.INDIVIDUAL,
    public val emails: List<ContactEmail> = emptyList(),
    public val phones: List<ContactPhone> = emptyList(),
    public val organization: String? = null,
    public val title: String? = null,
    public val notes: String? = null,
    public val keywords: Set<String> = emptySet(),
    public val memberIds: Set<String> = emptySet(),
)

/** UI-safe address book metadata. */
public data class AddressBook(
    public val key: AddressBookKey,
    public val name: String,
    public val description: String? = null,
    public val isDefault: Boolean = false,
    public val isSubscribed: Boolean = true,
    public val sortOrder: Int = 0,
    public val mayWrite: Boolean = true,
)

/** One contact-backed recipient offered by compose autocomplete. */
public data class ContactSuggestion(
    public val contact: ContactKey,
    public val displayName: String,
    public val email: String,
)

/** Copies this contact's editable fields into a mutation draft. */
public fun Contact.toDraft(): ContactDraft = ContactDraft(
    displayName = displayName,
    givenName = givenName,
    surname = surname,
    kind = kind,
    emails = emails,
    phones = phones,
    organization = organization,
    title = title,
    notes = notes,
    keywords = keywords,
    memberIds = memberIds,
)
