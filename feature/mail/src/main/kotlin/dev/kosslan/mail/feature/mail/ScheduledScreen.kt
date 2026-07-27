package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.ScheduledMessage
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ScheduledScreen(
    state: ScheduledUiState,
    onAction: (ScheduledAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CompactMailHeader(
                title = stringResource(R.string.mail_scheduled_title),
                navigationIcon = R.drawable.ic_mail_back,
                navigationDescription = stringResource(R.string.mail_back),
                onNavigationClick = onBack,
            )
        },
    ) { innerPadding ->
        ScheduledContent(
            state = state,
            onAction = onAction,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ScheduledContent(
    state: ScheduledUiState,
    onAction: (ScheduledAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(
        isRefreshing = state.isLoading,
        onRefresh = { onAction(ScheduledAction.Refresh) },
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.isLoading && state.messages.isEmpty() ->
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                state.messages.isEmpty() ->
                    Text(
                        text =
                            state.error?.let { stringResource(it.messageResource()) }
                                ?: stringResource(R.string.mail_scheduled_empty),
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )

                else -> ScheduledMessageList(state.messages, onAction)
            }
            state.error?.takeIf { state.messages.isNotEmpty() }?.let { error ->
                Text(
                    text = stringResource(error.messageResource()),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ScheduledMessageList(
    messages: List<ScheduledMessage>,
    onAction: (ScheduledAction) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = emailGroupContentPadding(),
        verticalArrangement = materialGroupArrangement(),
    ) {
        itemsIndexed(messages, key = { _, message -> message.submissionId }) { index, message ->
            Surface(
                shape = materialGroupShape(index, messages.size),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                ScheduledMessageItem(
                    message = message,
                    onCancel = { onAction(ScheduledAction.Cancel(message.submissionId)) },
                )
            }
        }
    }
}

@Composable
private fun ScheduledMessageItem(
    message: ScheduledMessage,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_mail_schedule),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = message.subject ?: stringResource(R.string.mail_no_subject),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text =
                    stringResource(
                        R.string.mail_scheduled_to,
                        message.to.joinToString { it.email },
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message.sendAt.displayDateTime(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.mail_scheduled_cancel))
                }
            }
            message.preview?.takeIf(String::isNotBlank)?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun Instant.displayDateTime(): String = DateTimeFormatter
    .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withZone(ZoneId.systemDefault())
    .format(this)

@Preview(name = "Scheduled light", showBackground = true)
@Composable
private fun ScheduledLightPreview() {
    MailTheme(darkTheme = false) {
        ScheduledScreen(previewScheduledState(), {}, {})
    }
}

@Preview(name = "Scheduled dark", showBackground = true)
@Composable
private fun ScheduledDarkPreview() {
    MailTheme(darkTheme = true) {
        ScheduledScreen(previewScheduledState(), {}, {})
    }
}

internal fun previewScheduledState(): ScheduledUiState = ScheduledUiState(
    accountId = "account-1",
    messages =
        listOf(
            ScheduledMessage(
                submissionId = "submission-1",
                emailId = "email-1",
                identityId = "identity-1",
                threadId = null,
                sendAt = Instant.parse("2026-07-24T16:00:00Z"),
                subject = "Project update",
                to = listOf(EmailAddress("Bob", "bob@example.com")),
                from = listOf(EmailAddress("Alice", "alice@example.com")),
                preview = "The release candidate is ready.",
            ),
        ),
    isLoading = false,
)
