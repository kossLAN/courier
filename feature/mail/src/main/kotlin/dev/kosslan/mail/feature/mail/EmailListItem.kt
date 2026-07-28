package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.DateFormat
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.ListDateOptions
import dev.kosslan.mail.core.model.TimeFormat
import dev.kosslan.mail.core.model.formatListDate
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape
import java.time.Instant
import kotlinx.coroutines.launch

@Composable
internal fun EmailList(
    emails: List<EmailSummary>,
    now: Instant,
    onEmailSelect: (EmailSummary) -> Unit,
    onFlagChange: (EmailSummary, Boolean) -> Unit,
    onDelete: (EmailSummary) -> Unit,
    modifier: Modifier = Modifier,
    senderFavicon: (String?) -> ByteArray? = { null },
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val endReached by remember(listState) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            lastVisible != null &&
                lastVisible.index >= listState.layoutInfo.totalItemsCount - 1 - END_REACHED_SLACK
        }
    }
    // Notifies once per arrival inside the end slack and re-arms when the
    // list grows; the ViewModel decides whether a further page exists.
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(endReached) {
        if (endReached) currentOnLoadMore()
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = emailGroupContentPadding(),
        verticalArrangement = materialGroupArrangement(),
    ) {
        itemsIndexed(emails, key = { _, email -> email.id }) { index, email ->
            SwipeEmailListItem(
                email = email,
                now = now,
                shape = materialGroupShape(index, emails.size),
                onClick = { onEmailSelect(email) },
                onFlagChange = { flagged -> onFlagChange(email, flagged) },
                onDelete = { onDelete(email) },
                faviconBytes = senderFavicon(email.sender?.email),
            )
        }
        if (isLoadingMore) {
            item(key = LOADING_MORE_KEY) { LoadingMoreItem() }
        }
    }
}

@Composable
private fun LoadingMoreItem(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("email_load_more"),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.dp,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SwipeEmailListItem(
    email: EmailSummary,
    now: Instant,
    onClick: () -> Unit,
    onFlagChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    faviconBytes: ByteArray? = null,
) {
    val scope = rememberCoroutineScope()
    val dismissState =
        rememberSwipeToDismissBoxState(
            initialValue = SwipeToDismissBoxValue.Settled,
            positionalThreshold = SwipeToDismissBoxDefaults.positionalThreshold,
        )
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.testTag("email_row_${email.id}"),
        enableDismissFromStartToEnd = false,
        onDismiss = { value ->
            scope.launch {
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                if (value == SwipeToDismissBoxValue.EndToStart) onDelete()
            }
        },
        backgroundContent = {
            SwipeBackground(dismissState.dismissDirection, shape)
        },
    ) {
        EmailListItem(
            email = email,
            now = now,
            onClick = onClick,
            onFlagChange = onFlagChange,
            shape = shape,
            faviconBytes = faviconBytes,
        )
    }
}

@Composable
private fun SwipeBackground(
    direction: SwipeToDismissBoxValue,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val settled = direction != SwipeToDismissBoxValue.EndToStart
    Surface(
        modifier = modifier.fillMaxSize(),
        shape = shape,
        color =
            if (settled) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
    ) {
        if (!settled) {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = stringResource(R.string.mail_delete),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun EmailListItem(
    email: EmailSummary,
    now: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accountLabel: String? = null,
    onFlagChange: ((Boolean) -> Unit)? = null,
    shape: Shape = materialGroupShape(index = 0, itemCount = 1),
    faviconBytes: ByteArray? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val sender =
        email.sender?.name?.takeIf(String::isNotBlank)
            ?: email.sender?.email
            ?: stringResource(R.string.mail_unknown_sender)
    val date =
        formatListDate(
            value = email.receivedAt,
            options =
                ListDateOptions(
                    dateFormat = DateFormat.SMART,
                    timeFormat = TimeFormat.TWELVE_HOUR,
                    locale = locale,
                ),
            now = now,
        )
    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box {
                SenderAvatar(
                    sender = sender,
                    emphasized = email.isUnread,
                    faviconBytes = faviconBytes,
                )
                UnreadIndicator(
                    visible = email.isUnread,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
            EmailListCopy(
                email = email,
                sender = sender,
                date = date,
                accountLabel = accountLabel,
                modifier = Modifier.weight(1f),
                onUnflag = onFlagChange?.let { { it(false) } },
            )
        }
    }
}

@Composable
private fun UnreadIndicator(visible: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(
                    if (visible) MaterialTheme.colorScheme.primary else Color.Transparent,
                ),
    )
}

@Composable
private fun EmailListCopy(
    email: EmailSummary,
    sender: String,
    date: String,
    accountLabel: String?,
    onUnflag: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = sender,
                modifier = Modifier.weight(1f),
                fontWeight = if (email.isUnread) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = date,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        accountLabel?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        EmailSubjectRow(email, onUnflag)
        Text(
            text = email.preview.orEmpty(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun EmailSubjectRow(email: EmailSummary, onUnflag: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = email.subject ?: stringResource(R.string.mail_no_subject),
            modifier = Modifier.weight(1f),
            fontWeight = if (email.isUnread) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (email.isFlagged) {
            IconButton(
                onClick = { onUnflag?.invoke() },
                enabled = onUnflag != null,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mail_star_filled),
                    contentDescription = stringResource(R.string.mail_unflag),
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
        if (email.hasAttachment) {
            Icon(
                painter = painterResource(R.drawable.ic_mail_attachment),
                contentDescription = stringResource(R.string.mail_attachment),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun emailGroupContentPadding(): PaddingValues = PaddingValues(
    horizontal = EMAIL_GROUP_HORIZONTAL_PADDING,
    vertical = EMAIL_GROUP_VERTICAL_PADDING,
)

private val EMAIL_GROUP_HORIZONTAL_PADDING = 12.dp
private val EMAIL_GROUP_VERTICAL_PADDING = 8.dp
private const val END_REACHED_SLACK = 4
private const val LOADING_MORE_KEY = "loading-more"
