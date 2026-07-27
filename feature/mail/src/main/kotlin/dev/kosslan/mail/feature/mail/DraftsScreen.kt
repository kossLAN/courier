package dev.kosslan.mail.feature.mail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.DateFormat
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.ListDateOptions
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.TimeFormat
import dev.kosslan.mail.core.model.formatListDate
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape
import java.time.Instant

/** Drafts in the same grouped list dress as every other mail list. */
@Composable
internal fun DraftsScreen(
    drafts: List<MailDraft>,
    now: Instant,
    onBack: () -> Unit,
    onDraftSelect: (MailDraft) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CompactMailHeader(
                title = stringResource(R.string.mail_drafts),
                navigationIcon = R.drawable.ic_mail_back,
                navigationDescription = stringResource(R.string.mail_back),
                onNavigationClick = onBack,
            )
        },
    ) { innerPadding ->
        if (drafts.isEmpty()) {
            Text(
                text = stringResource(R.string.mail_drafts_empty),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .wrapContentSize(Alignment.Center),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = emailGroupContentPadding(),
                verticalArrangement = materialGroupArrangement(),
            ) {
                itemsIndexed(drafts, key = { _, draft -> draft.id }) { index, draft ->
                    DraftListRow(
                        draft = draft,
                        now = now,
                        shape = materialGroupShape(index, drafts.size),
                        onClick = { onDraftSelect(draft) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftListRow(
    draft: MailDraft,
    now: Instant,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val date =
        formatListDate(
            value = draft.updatedAt,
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
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = draft.subject.ifBlank { stringResource(R.string.mail_no_subject) },
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Medium,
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
            DraftRecipientsAndPreview(draft)
        }
    }
}

@Composable
private fun DraftRecipientsAndPreview(draft: MailDraft) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        draft.to.takeIf { it.isNotEmpty() }?.let { recipients ->
            Text(
                text =
                    stringResource(
                        R.string.mail_to,
                        recipients.joinToString { it.name ?: it.email },
                    ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Text(
            text = draft.textBody.lineSequence().firstOrNull().orEmpty(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Preview(name = "Drafts light", showBackground = true)
@Composable
private fun DraftsLightPreview() {
    MailTheme {
        DraftsScreen(previewDrafts(), PREVIEW_DRAFTS_NOW, {}, {})
    }
}

@Preview(name = "Drafts dark", showBackground = true)
@Composable
private fun DraftsDarkPreview() {
    MailTheme(darkTheme = true) {
        DraftsScreen(previewDrafts(), PREVIEW_DRAFTS_NOW, {}, {})
    }
}

private fun previewDrafts(): List<MailDraft> = listOf(
    MailDraft(
        id = "draft-1",
        subject = "Project update",
        to = listOf(EmailAddress("Bob", "bob@example.com")),
        textBody = "The release candidate is ready for review.",
        createdAt = Instant.parse("2026-07-23T10:00:00Z"),
        updatedAt = Instant.parse("2026-07-23T12:30:00Z"),
    ),
    MailDraft(
        id = "draft-2",
        subject = "",
        textBody = "",
        createdAt = Instant.parse("2026-07-22T09:00:00Z"),
        updatedAt = Instant.parse("2026-07-22T09:05:00Z"),
    ),
)

private val PREVIEW_DRAFTS_NOW: Instant = Instant.parse("2026-07-23T14:00:00Z")
