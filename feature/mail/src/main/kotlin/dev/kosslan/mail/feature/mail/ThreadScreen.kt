package dev.kosslan.mail.feature.mail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.ui.EmailWebView

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ThreadScreen(
    state: MailUiState,
    onBack: () -> Unit,
    onMessageSelect: (String) -> Unit,
    onAllowRemoteContent: () -> Unit,
    onLinkSelect: (String) -> Unit,
    onAttachmentSelect: (EmailAttachment) -> Unit,
    onCompose: (ComposeMode, EmailBody) -> Unit,
    onMarkUnread: (EmailSummary) -> Unit,
    onMarkRead: (EmailSummary) -> Unit,
    onDelete: (EmailSummary) -> Unit,
    onFlagChange: (EmailSummary, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    senderFavicon: (String?) -> ByteArray? = { null },
    contentReady: Boolean = true,
) {
    val thread = checkNotNull(state.thread)
    val active = thread.activeBody()
    var showActions by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { ThreadTopBar(onBack = onBack) },
        bottomBar = {
            active?.let { body ->
                ThreadActionBar(
                    onShowActions = { showActions = true },
                    onReply = { onCompose(ComposeMode.REPLY, body) },
                    onDelete = { onDelete(body.summary) },
                )
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when {
            thread.isLoading || !contentReady -> ThreadLoading(modifier = contentModifier)

            thread.bodies.isEmpty() -> ThreadEmpty(modifier = contentModifier)

            else ->
                ThreadContent(
                    thread = thread,
                    now = state.now,
                    onMessageSelect = onMessageSelect,
                    onAllowRemoteContent = onAllowRemoteContent,
                    onLinkSelect = onLinkSelect,
                    onAttachmentSelect = onAttachmentSelect,
                    senderFavicon = senderFavicon,
                    modifier = contentModifier,
                )
        }
    }
    if (showActions && active != null) {
        ThreadActionsSheet(
            active = active,
            onCompose = onCompose,
            onMarkUnread = { onMarkUnread(active.summary) },
            onMarkRead = { onMarkRead(active.summary) },
            onDelete = { onDelete(active.summary) },
            onFlagChange = { flagged -> onFlagChange(active.summary, flagged) },
            onDismiss = { showActions = false },
            faviconBytes = senderFavicon(active.summary.sender?.email),
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ThreadTopBar(onBack: () -> Unit) {
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_mail_back),
                    contentDescription = stringResource(R.string.mail_back),
                )
            }
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    )
}

@Composable
private fun ThreadContent(
    thread: ThreadUiState,
    now: java.time.Instant,
    onMessageSelect: (String) -> Unit,
    onAllowRemoteContent: () -> Unit,
    onLinkSelect: (String) -> Unit,
    onAttachmentSelect: (EmailAttachment) -> Unit,
    senderFavicon: (String?) -> ByteArray?,
    modifier: Modifier = Modifier,
) {
    val active = checkNotNull(thread.activeBody())
    Column(modifier = modifier) {
        if (thread.bodies.size > 1) {
            MessageSelector(thread, onMessageSelect)
        }
        MessageHeader(
            body = active,
            now = now,
            faviconBytes = senderFavicon(active.summary.sender?.email),
        )
        AnimatedVisibility(
            visible = !thread.allowRemoteContent,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            RemoteContentBanner(onAllowRemoteContent)
        }
        if (active.attachments.any { it.disposition != "inline" }) {
            AttachmentRow(active.attachments, onAttachmentSelect)
        }
        EmailWebView(
            html = active.sanitizedHtml,
            plainText = active.plainText,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            isDark = MaterialTheme.colorScheme.background.luminance() < DARK_LUMINANCE_THRESHOLD,
            allowRemoteContent = thread.allowRemoteContent,
            inlineResources = thread.inlineResources,
            onLinkClick = onLinkSelect,
        )
    }
}

private const val DARK_LUMINANCE_THRESHOLD = 0.5f

@Composable
private fun RemoteContentBanner(onAllowRemoteContent: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.mail_remote_content_blocked),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(
                onClick = onAllowRemoteContent,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.mail_show_remote_content))
            }
        }
    }
}

@Composable
private fun MessageSelector(
    thread: ThreadUiState,
    onMessageSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(thread.bodies, key = { it.summary.id }) { body ->
            val sender = body.summary.sender?.name ?: body.summary.sender?.email.orEmpty()
            AssistChip(
                onClick = { onMessageSelect(body.summary.id) },
                label = {
                    Text(
                        text = sender,
                        fontWeight =
                            if (body.summary.id == thread.activeEmailId) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                    )
                },
            )
        }
    }
}

private fun ThreadUiState.activeBody(): EmailBody? =
    bodies.firstOrNull { it.summary.id == activeEmailId } ?: bodies.firstOrNull()

@Composable
private fun AttachmentRow(
    attachments: List<EmailAttachment>,
    onAttachmentSelect: (EmailAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val downloadable = attachments.filter { it.disposition != "inline" }
    LazyRow(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // No stable key: servers deduplicate blobs, so two attachments can share a blobId.
        items(downloadable) { attachment ->
            val name =
                attachment.name
                    ?: stringResource(R.string.mail_attachment)
            AssistChip(
                onClick = { onAttachmentSelect(attachment) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_mail_attachment),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                label = { Text(stringResource(R.string.mail_download_attachment, name)) },
            )
        }
    }
}

@Composable
private fun ThreadLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CircularProgressIndicator()
            Text(
                text = stringResource(R.string.mail_thread_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ThreadEmpty(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.mail_thread_empty),
            style = MaterialTheme.typography.titleLarge,
        )
    }
}
