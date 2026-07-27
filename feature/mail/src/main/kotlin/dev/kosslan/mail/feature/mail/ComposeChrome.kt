package dev.kosslan.mail.feature.mail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.RichTextEditorController

@Composable
internal fun ComposeTopBar(
    state: ComposeUiState,
    onBack: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier =
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_close),
                    contentDescription = stringResource(R.string.mail_cancel),
                )
            }
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.mail_compose_title),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                ComposeSaveStatus(state)
            }
            FilledIconButton(
                onClick = onSend,
                enabled = state.canSend,
                modifier = Modifier.size(40.dp),
            ) {
                if (state.isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(CoreUiR.drawable.ic_app_send),
                        contentDescription = stringResource(R.string.mail_compose_send),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposeSaveStatus(state: ComposeUiState) {
    val status =
        when {
            state.draft == null || state.isLoading -> R.string.mail_compose_loading
            state.isSaving -> R.string.mail_saving_draft
            else -> R.string.mail_draft_saved
        }
    AnimatedContent(
        targetState = status,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "draft-save-status",
    ) { statusResource ->
        Text(
            text = stringResource(statusResource),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
internal fun ComposeBottomBar(
    showFormatting: Boolean,
    state: ComposeUiState,
    controller: RichTextEditorController,
    isRichText: Boolean,
    onFormattingToggle: () -> Unit,
    onAttach: () -> Unit,
    onSchedule: () -> Unit,
    onAction: (ComposeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onAttach) {
                Icon(
                    painter = painterResource(R.drawable.ic_mail_attachment),
                    contentDescription = stringResource(R.string.mail_compose_attach),
                )
            }
            IconButton(onClick = onFormattingToggle) {
                Text(
                    text = stringResource(R.string.mail_format_options),
                    color =
                        if (showFormatting) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            TemplateButton(
                templates = state.templates,
                controller = controller,
                isRichText = isRichText,
                onAction = onAction,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onSchedule, enabled = state.canSend) {
                Icon(
                    painter = painterResource(R.drawable.ic_mail_schedule),
                    contentDescription = stringResource(R.string.mail_compose_schedule),
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ComposeScheduleSheet(onDismiss: () -> Unit, onSchedule: (Long) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.mail_compose_schedule),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        SCHEDULE_OPTIONS.forEach { option ->
            ListItem(
                headlineContent = { Text(stringResource(option.labelResource)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_mail_schedule),
                        contentDescription = null,
                    )
                },
                modifier =
                    Modifier.clickable {
                        onSchedule(option.delaySeconds)
                    },
            )
        }
        Spacer(
            Modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .size(8.dp),
        )
    }
}

internal val ComposeUiState.canSend: Boolean
    get() =
        !isSending &&
            sequenceOf(toText, ccText, bccText).any { recipients -> recipients.isNotBlank() }

private data class ScheduleOption(val labelResource: Int, val delaySeconds: Long)

private val SCHEDULE_OPTIONS =
    listOf(
        ScheduleOption(R.string.mail_compose_send_in_one_hour, 3_600L),
        ScheduleOption(R.string.mail_compose_send_in_four_hours, 14_400L),
        ScheduleOption(R.string.mail_compose_send_tomorrow, 86_400L),
    )
