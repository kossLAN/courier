package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ThreadActionsSheet(
    active: EmailBody,
    onCompose: (ComposeMode, EmailBody) -> Unit,
    onMarkUnread: () -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit,
    onFlagChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    faviconBytes: ByteArray? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        ThreadActionSheetContent(
            active = active,
            onCompose = onCompose,
            onMarkUnread = onMarkUnread,
            onMarkRead = onMarkRead,
            onDelete = onDelete,
            onFlagChange = onFlagChange,
            onDismiss = onDismiss,
            faviconBytes = faviconBytes,
        )
    }
}

@Composable
internal fun ThreadActionSheetContent(
    active: EmailBody,
    onCompose: (ComposeMode, EmailBody) -> Unit,
    onMarkUnread: () -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit,
    onFlagChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    faviconBytes: ByteArray? = null,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        ThreadSheetMessageSummary(active, faviconBytes)
        ThreadReplyActions(active, onCompose, onDelete, onDismiss)
        ThreadSecondaryActions(active, onFlagChange, onMarkUnread, onMarkRead, onDismiss)
    }
}

@Composable
private fun ThreadSecondaryActions(
    active: EmailBody,
    onFlagChange: (Boolean) -> Unit,
    onMarkUnread: () -> Unit,
    onMarkRead: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = materialGroupArrangement(),
    ) {
        ThreadSheetListAction(
            label =
                stringResource(
                    if (active.summary.isFlagged) R.string.mail_unflag else R.string.mail_flag,
                ),
            icon =
                if (active.summary.isFlagged) {
                    R.drawable.ic_mail_star_filled
                } else {
                    R.drawable.ic_mail_star_outline
                },
            shape = materialGroupShape(index = 0, itemCount = SECONDARY_ACTION_COUNT),
            onClick = {
                onDismiss()
                onFlagChange(!active.summary.isFlagged)
            },
        )
        ThreadSheetListAction(
            label =
                stringResource(
                    if (active.summary.isUnread) {
                        R.string.mail_mark_read
                    } else {
                        R.string.mail_mark_unread
                    },
                ),
            icon = R.drawable.ic_mail_mark_unread,
            shape = materialGroupShape(index = 1, itemCount = SECONDARY_ACTION_COUNT),
            onClick = {
                onDismiss()
                if (active.summary.isUnread) onMarkRead() else onMarkUnread()
            },
        )
    }
}

@Composable
private fun ThreadReplyActions(
    active: EmailBody,
    onCompose: (ComposeMode, EmailBody) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(ComposeMode.REPLY, ComposeMode.REPLY_ALL, ComposeMode.FORWARD)
            .forEach { mode ->
                ReplyActionTile(
                    label = stringResource(mode.replyLabel()),
                    icon = mode.replyIcon(),
                    onClick = {
                        onDismiss()
                        onCompose(mode, active)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        ReplyActionTile(
            label = stringResource(R.string.mail_trash),
            icon = CoreUiR.drawable.ic_app_delete,
            onClick = {
                onDismiss()
                onDelete()
            },
            modifier = Modifier.weight(1f),
            destructive = true,
        )
    }
}

private fun ComposeMode.replyLabel(): Int = when (this) {
    ComposeMode.REPLY -> R.string.mail_reply
    ComposeMode.REPLY_ALL -> R.string.mail_reply_all
    ComposeMode.FORWARD -> R.string.mail_forward
    ComposeMode.NEW, ComposeMode.DRAFT -> error("Only reply modes are reply actions")
}

private fun ComposeMode.replyIcon(): Int = when (this) {
    ComposeMode.REPLY -> R.drawable.ic_mail_reply
    ComposeMode.REPLY_ALL -> R.drawable.ic_mail_reply_all
    ComposeMode.FORWARD -> R.drawable.ic_mail_forward
    ComposeMode.NEW, ComposeMode.DRAFT -> error("Only reply modes are reply actions")
}

@Composable
private fun ThreadSheetMessageSummary(active: EmailBody, faviconBytes: ByteArray?) {
    val sender =
        active.summary.sender?.name?.takeIf(String::isNotBlank)
            ?: active.summary.sender?.email
            ?: stringResource(R.string.mail_unknown_sender)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SenderAvatar(sender = sender, faviconBytes = faviconBytes)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sender,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = active.summary.subject ?: stringResource(R.string.mail_no_subject),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ReplyActionTile(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val contentColor =
        if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = contentColor,
            )
            Text(
                text = label,
                color = contentColor,
                maxLines = 2,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private const val SECONDARY_ACTION_COUNT = 2

@Composable
private fun ThreadSheetListAction(
    label: String,
    icon: Int,
    shape: Shape,
    onClick: () -> Unit,
    destructive: Boolean = false,
) {
    val contentColor =
        if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        ListItem(
            headlineContent = { Text(label, color = contentColor) },
            leadingContent = {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = contentColor,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}
