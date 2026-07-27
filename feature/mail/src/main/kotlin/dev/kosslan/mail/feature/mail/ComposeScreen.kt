package dev.kosslan.mail.feature.mail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.ui.RichTextEditor
import dev.kosslan.mail.core.ui.RichTextEditorController
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape
import dev.kosslan.mail.core.ui.rememberRichTextEditorController
import kotlinx.coroutines.launch

@Composable
internal fun ComposeScreen(
    state: ComposeUiState,
    onAction: (ComposeAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    bodyScrollState: ScrollState = rememberScrollState(),
) {
    val draft = state.draft
    if (draft == null) {
        ComposeLoadingScreen(state = state, onBack = onBack, modifier = modifier)
        return
    }
    key(draft.id) {
        val controller = rememberRichTextEditorController(draft.htmlBody.orEmpty())
        ComposeEditorScreen(
            state = state,
            draft = draft,
            controller = controller,
            onAction = onAction,
            onBack = onBack,
            modifier = modifier,
            bodyScrollState = bodyScrollState,
        )
    }
}

@Composable
private fun ComposeEditorScreen(
    state: ComposeUiState,
    draft: MailDraft,
    controller: RichTextEditorController,
    onAction: (ComposeAction) -> Unit,
    onBack: () -> Unit,
    bodyScrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val isRichText = draft.bodyFormat == ComposeBodyFormat.RICH_TEXT
    val scope = rememberCoroutineScope()
    var showFormatting by rememberSaveable { mutableStateOf(false) }
    var showScheduleSheet by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ComposeTopBar(
                state = state,
                onBack = onBack,
                onSend = {
                    scope.launch {
                        val html = if (isRichText) controller.getHtml() else null
                        onAction(ComposeAction.SendRequested(html))
                    }
                },
            )
        },
        bottomBar = {
            ComposeBottomBar(
                showFormatting = showFormatting,
                state = state,
                controller = controller,
                isRichText = isRichText,
                onFormattingToggle = { showFormatting = !showFormatting },
                onAttach = { onAction(ComposeAction.AddAttachment) },
                onSchedule = { showScheduleSheet = true },
                onAction = onAction,
            )
        },
    ) { innerPadding ->
        ComposeForm(
            state = state,
            draft = draft,
            controller = controller,
            showFormatting = showFormatting,
            onAction = onAction,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            bodyScrollState = bodyScrollState,
        )
    }
    if (showScheduleSheet) {
        ComposeScheduleSheet(
            onDismiss = { showScheduleSheet = false },
            onSchedule = { delaySeconds ->
                showScheduleSheet = false
                scope.launch {
                    val html = if (isRichText) controller.getHtml() else null
                    onAction(ComposeAction.ScheduleRequested(html, delaySeconds))
                }
            },
        )
    }
}

@Composable
private fun ComposeForm(
    state: ComposeUiState,
    draft: MailDraft,
    controller: RichTextEditorController,
    showFormatting: Boolean,
    onAction: (ComposeAction) -> Unit,
    bodyScrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        ComposeDetails(state = state, draft = draft, onAction = onAction)
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag(COMPOSE_BODY_SCROLL_TEST_TAG)
                    .verticalScroll(bodyScrollState),
        ) {
            AttachmentSection(draft.attachments, onAction)
            AnimatedVisibility(
                visible = showFormatting,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column {
                    BodyFormatPicker(draft.bodyFormat, onAction)
                    if (draft.bodyFormat == ComposeBodyFormat.RICH_TEXT) {
                        FormattingToolbar(controller)
                    }
                }
            }
            ComposeBody(draft, controller, onAction)
            state.error?.let { error ->
                Text(
                    text = stringResource(error.messageResource()),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ComposeBody(
    draft: MailDraft,
    controller: RichTextEditorController,
    onAction: (ComposeAction) -> Unit,
) {
    if (draft.bodyFormat == ComposeBodyFormat.RICH_TEXT) {
        RichTextEditor(
            documentId = draft.id,
            initialHtml = draft.htmlBody.orEmpty(),
            placeholder = stringResource(R.string.mail_compose_body_placeholder),
            controller = controller,
            modifier = Modifier.fillMaxWidth(),
            onHtmlChange = { onAction(ComposeAction.RichBodyChanged(it)) },
        )
    } else {
        val textStyle =
            MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
        BasicTextField(
            value = draft.textBody,
            onValueChange = { onAction(ComposeAction.PlainBodyChanged(it)) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            textStyle = textStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { innerField ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                    if (draft.textBody.isEmpty()) {
                        Text(
                            text = stringResource(R.string.mail_compose_body_placeholder),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = textStyle,
                        )
                    }
                    innerField()
                }
            },
        )
    }
}

@Composable
private fun ComposeLoadingScreen(
    state: ComposeUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ComposeTopBar(state = state, onBack = onBack, onSend = {})
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Spacer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .height(56.dp),
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ComposeDetailsPlaceholder()
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp),
                contentAlignment = Alignment.Center,
            ) {
                val error = state.error
                if (error == null) {
                    CircularProgressIndicator()
                } else {
                    Text(
                        text = stringResource(error.messageResource()),
                        modifier = Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposeDetailsPlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = materialGroupArrangement(),
    ) {
        repeat(COMPOSE_DETAILS_PLACEHOLDER_COUNT) { index ->
            Surface(
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = materialGroupShape(index, COMPOSE_DETAILS_PLACEHOLDER_COUNT),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                content = {},
            )
        }
    }
}

internal fun ComposeError.messageResource(): Int = when (this) {
    ComposeError.SESSION -> R.string.mail_error_session
    ComposeError.RECIPIENT -> R.string.mail_compose_error_recipient
    ComposeError.IDENTITY -> R.string.mail_compose_error_identity
    ComposeError.SENT_MAILBOX -> R.string.mail_compose_error_sent_mailbox
    ComposeError.NETWORK -> R.string.mail_compose_error_network
    ComposeError.SERVER -> R.string.mail_compose_error_server
    ComposeError.STORAGE -> R.string.mail_compose_error_storage
}

private const val COMPOSE_DETAILS_PLACEHOLDER_COUNT = 3
internal const val COMPOSE_BODY_SCROLL_TEST_TAG = "compose_body_scroll"
