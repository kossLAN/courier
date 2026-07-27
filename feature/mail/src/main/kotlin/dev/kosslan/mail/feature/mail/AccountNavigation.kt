package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape

@Composable
internal fun UnifiedInboxItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MailboxSectionGroup(modifier = modifier) {
        MailboxNavigationRow(
            label = stringResource(R.string.mail_unified_inbox),
            selected = selected,
            icon = R.drawable.ic_mail_inbox,
            onClick = onClick,
        )
    }
}

/** Section heading for one account's always-visible mailbox list. */
@Composable
internal fun AccountSectionLabel(account: AccountSummary, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 28.dp, vertical = 12.dp)) {
        Text(
            text = account.displayName.ifBlank { account.email },
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
        )
        account.email.takeIf { it != account.displayName }?.let { email ->
            Text(
                text = email,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun MailboxSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(horizontal = 28.dp, vertical = 12.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
internal fun MailboxSectionGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = materialGroupArrangement(),
        content = content,
    )
}

@Composable
internal fun MailboxNavigationRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    selected: Boolean = false,
    indent: Int = 0,
    icon: Int? = null,
    shape: Shape = materialGroupShape(index = 0, itemCount = 1),
) {
    NavigationDrawerItem(
        label = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
        },
        selected = selected,
        onClick = onClick,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = indent.dp),
        shape = shape,
        colors =
            NavigationDrawerItemDefaults.colors(
                selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                selectedBadgeColor = MaterialTheme.colorScheme.primary,
                unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        icon = {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(LocalContentColor.current),
                )
            }
        },
        badge =
            badge?.let { badgeText ->
                {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
    )
}

/**
 * Non-actionable status line for an account whose mailboxes are unavailable.
 * Deliberately not a drawer item so screen readers do not announce a
 * clickable control that does nothing.
 */
@Composable
internal fun AccountStatusRow(email: String, errorLabel: String?, modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(DISABLED_ALPHA)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(CoreUiR.drawable.ic_app_person),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = email,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
        )
        errorLabel?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private const val DISABLED_ALPHA = 0.5f
