package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxNode
import dev.kosslan.mail.core.model.buildMailboxTree
import dev.kosslan.mail.core.model.flattenVisibleMailboxes
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.materialGroupShape

/**
 * Every account's mailboxes and the unified inbox, listed as plain
 * destinations. The list deliberately carries no selection: it is a directory
 * the reader leaves by picking where to go, not a picture of where they are.
 *
 * The caller sizes this through [modifier]; it fills whatever width the drawer
 * grants it rather than claiming the screen.
 */
@Composable
internal fun MailboxDrawerContent(
    accounts: List<AccountSummary>,
    accountMailboxes: Map<String, List<Mailbox>>,
    onClose: () -> Unit,
    onMailboxSelect: (String, String) -> Unit,
    navigation: MailNavigationActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CompactMailHeader(
                title = stringResource(R.string.mail_mailboxes),
                // Close, not back: the drawer is dismissed in place over the
                // message list, and at full width no scrim is left to tap.
                navigationIcon = CoreUiR.drawable.ic_app_close,
                navigationDescription = stringResource(R.string.mail_close),
                onNavigationClick = onClose,
            )
        },
    ) { innerPadding ->
        // Flatten every account's tree once per data change, not on every
        // recomposition of the list content.
        val flattened =
            remember(accounts, accountMailboxes) {
                accounts.associate { account ->
                    account.id to flattenedMailboxes(accountMailboxes[account.id].orEmpty())
                }
            }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "unified") {
                UnifiedInboxItem(onClick = navigation.onOpenUnifiedInbox)
            }
            accounts.forEach { account ->
                accountSection(
                    account = account,
                    nodes = flattened[account.id].orEmpty(),
                    onSelect = { mailboxId -> onMailboxSelect(account.id, mailboxId) },
                )
            }
            item(key = "apps") { AppNavigation(navigation) }
        }
    }
}

/** One account's always-expanded mailbox tree with a heading row. */
private fun LazyListScope.accountSection(
    account: AccountSummary,
    nodes: List<MailboxNode>,
    onSelect: (String) -> Unit,
) {
    item(key = "account-${account.id}") {
        AccountSectionLabel(account)
    }
    if (account.hasError || !account.isConnected || nodes.isEmpty()) {
        item(key = "account-${account.id}-status") {
            AccountStatusRow(
                email = account.email,
                errorLabel =
                    stringResource(R.string.mail_account_error).takeIf { account.hasError },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    } else {
        itemsIndexed(
            items = nodes,
            key = { _, node -> "${account.id}/${node.mailbox.id}" },
        ) { index, node ->
            val bottomPadding = if (index == nodes.lastIndex) 0.dp else 2.dp
            MailboxNavigationItem(
                node = node,
                onClick = { onSelect(node.mailbox.id) },
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = bottomPadding),
                shape = materialGroupShape(index, nodes.size),
            )
        }
    }
}

private fun flattenedMailboxes(mailboxes: List<Mailbox>): List<MailboxNode> {
    if (mailboxes.isEmpty()) return emptyList()
    val tree = buildMailboxTree(mailboxes)
    val expanded = mailboxes.mapTo(mutableSetOf()) { it.id }
    return flattenVisibleMailboxes(tree, expanded)
}

@Composable
private fun AppNavigation(navigation: MailNavigationActions) {
    MailboxSectionLabel(stringResource(R.string.mail_settings_group))
    MailboxSectionGroup {
        MailboxNavigationRow(
            label = stringResource(R.string.mail_calendar),
            onClick = navigation.onOpenCalendar,
            icon = CoreUiR.drawable.ic_app_calendar_today,
            shape = materialGroupShape(index = 0, itemCount = APP_DESTINATION_COUNT),
        )
        MailboxNavigationRow(
            label = stringResource(R.string.mail_contacts),
            onClick = navigation.onOpenContacts,
            icon = CoreUiR.drawable.ic_app_person,
            shape = materialGroupShape(index = 1, itemCount = APP_DESTINATION_COUNT),
        )
        MailboxNavigationRow(
            label = stringResource(R.string.mail_settings),
            onClick = navigation.onOpenSettings,
            icon = CoreUiR.drawable.ic_app_settings,
            shape = materialGroupShape(index = 2, itemCount = APP_DESTINATION_COUNT),
        )
    }
}

@Composable
private fun MailboxNavigationItem(
    node: MailboxNode,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    MailboxNavigationRow(
        label = node.mailbox.name,
        badge = node.mailbox.unreadEmails.takeIf { it > 0 }?.toString(),
        indent = node.depth * MAILBOX_INDENT_DP,
        icon = node.mailbox.role.mailboxIcon(),
        onClick = onClick,
        modifier = modifier,
        shape = shape,
    )
}

private fun String?.mailboxIcon(): Int = when (this) {
    "inbox" -> R.drawable.ic_mail_inbox
    "drafts" -> R.drawable.ic_mail_drafts
    "sent" -> CoreUiR.drawable.ic_app_send
    "archive" -> CoreUiR.drawable.ic_app_archive
    "trash" -> CoreUiR.drawable.ic_app_delete
    else -> CoreUiR.drawable.ic_app_folder
}

private const val MAILBOX_INDENT_DP = 16
private const val APP_DESTINATION_COUNT = 3
