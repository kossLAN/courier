package dev.kosslan.mail.feature.contacts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.ui.R as CoreUiR

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ContactsScreen(
    state: ContactsUiState,
    onAction: (ContactsAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { ContactsTopBar(onBack, onAction) },
        floatingActionButton = {
            FloatingActionButton(onClick = { onAction(ContactsAction.AddContact) }) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_add),
                    contentDescription = stringResource(R.string.contacts_add_short),
                )
            }
        },
    ) { innerPadding ->
        ContactsContent(
            state = state,
            onAction = onAction,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
    state.editor?.let { editor ->
        ContactEditorDialog(
            editor = editor,
            addressBooks = state.addressBooks,
            contacts = state.contacts,
            onAction = onAction,
        )
    }
    if (state.showAddressBooks) {
        AddressBooksDialog(addressBooks = state.addressBooks, onAction = onAction)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ContactsTopBar(onBack: () -> Unit, onAction: (ContactsAction) -> Unit) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.contacts_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_arrow_back),
                    contentDescription =
                        stringResource(CoreUiR.string.app_back_to_navigation),
                )
            }
        },
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        painter = painterResource(CoreUiR.drawable.ic_app_more_vert),
                        contentDescription = stringResource(R.string.contacts_more_actions),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.contacts_import)) },
                        onClick = {
                            menuOpen = false
                            onAction(ContactsAction.ImportRequested)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.contacts_export)) },
                        onClick = {
                            menuOpen = false
                            onAction(ContactsAction.ExportRequested)
                        },
                    )
                }
            }
        },
    )
}

@Composable
private fun ContactsContent(
    state: ContactsUiState,
    onAction: (ContactsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { onAction(ContactsAction.SearchChanged(it)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text(stringResource(R.string.contacts_search)) },
            leadingIcon = {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_search),
                    contentDescription = null,
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        ContactFilters(state, onAction)
        AnimatedVisibility(
            visible = state.error != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            state.error?.let { error ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = stringResource(error.messageResource()),
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        if (state.visibleContacts.isEmpty()) {
            ContactEmpty(modifier = Modifier.fillMaxSize())
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(
                    items = state.visibleContacts,
                    key = { "${it.key.accountId}:${it.key.id}" },
                ) { contact ->
                    ContactRow(
                        contact = contact,
                        onClick = { onAction(ContactsAction.ContactSelected(contact)) },
                        modifier = Modifier.animateItem(),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = CONTACT_DIVIDER_INSET),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactFilters(state: ContactsUiState, onAction: (ContactsAction) -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = state.selectedAddressBook == null && !state.groupsOnly,
            onClick = { onAction(ContactsAction.AddressBookSelected(null)) },
            label = { Text(stringResource(R.string.contacts_all)) },
        )
        FilterChip(
            selected = state.groupsOnly,
            onClick = { onAction(ContactsAction.GroupsOnlyChanged(!state.groupsOnly)) },
            label = { Text(stringResource(R.string.contacts_groups)) },
        )
        state.addressBooks.forEach { addressBook ->
            FilterChip(
                selected = state.selectedAddressBook == addressBook.key,
                onClick = { onAction(ContactsAction.AddressBookSelected(addressBook.key)) },
                label = { Text(addressBook.name) },
            )
        }
        TextButton(onClick = { onAction(ContactsAction.ToggleAddressBooks) }) {
            Text(stringResource(R.string.contacts_manage))
        }
    }
}

@Composable
private fun ContactRow(contact: Contact, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListItem(
        headlineContent = {
            Text(contact.displayName, fontWeight = FontWeight.SemiBold)
        },
        supportingContent = {
            Text(
                contact.emails.firstOrNull()?.address
                    ?: contact.phones.firstOrNull()?.number
                    ?: pluralStringResource(
                        R.plurals.contacts_group_members,
                        contact.memberIds.size,
                        contact.memberIds.size,
                    ),
            )
        },
        leadingContent = { ContactAvatar(contact.displayName) },
        trailingContent = {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun ContactAvatar(name: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(44.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = CircleShape,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = name.initials(),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun ContactEmpty(modifier: Modifier = Modifier) {
    Box(modifier = modifier.padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.contacts_empty),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

internal fun ContactsError.messageResource(): Int = when (this) {
    ContactsError.UNSUPPORTED -> R.string.contacts_error_unsupported
    ContactsError.NO_ADDRESS_BOOK -> R.string.contacts_error_no_address_book
    ContactsError.INVALID_CONTACT -> R.string.contacts_error_invalid
    ContactsError.IMPORT -> R.string.contacts_error_import
    ContactsError.NETWORK -> R.string.contacts_error_network
    ContactsError.SERVER -> R.string.contacts_error_server
    ContactsError.STORAGE -> R.string.contacts_error_storage
}

private fun String.initials(): String {
    val words = trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words.first().take(2).uppercase()
        else -> "${words.first().first()}${words.last().first()}".uppercase()
    }
}

private val CONTACT_DIVIDER_INSET = 76.dp
