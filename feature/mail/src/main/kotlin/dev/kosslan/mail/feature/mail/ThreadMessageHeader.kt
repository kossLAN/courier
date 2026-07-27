package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.DateFormat
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.ListDateOptions
import dev.kosslan.mail.core.model.TimeFormat
import dev.kosslan.mail.core.model.formatListDate
import java.time.Instant

@Composable
internal fun MessageHeader(
    body: EmailBody,
    now: Instant,
    modifier: Modifier = Modifier,
    faviconBytes: ByteArray? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val sender =
        body.from.joinToString { it.name?.takeIf(String::isNotBlank) ?: it.email }
            .ifBlank { stringResource(R.string.mail_unknown_sender) }
    val recipients = body.to.joinToString { it.name?.takeIf(String::isNotBlank) ?: it.email }
    val date =
        formatListDate(
            value = body.summary.receivedAt,
            options =
                ListDateOptions(
                    dateFormat = DateFormat.SMART,
                    timeFormat = TimeFormat.TWELVE_HOUR,
                    locale = locale,
                ),
            now = now,
        )
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = body.summary.subject ?: stringResource(R.string.mail_no_subject),
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        MessageSenderRow(sender, recipients, date, faviconBytes)
    }
}

@Composable
private fun MessageSenderRow(
    sender: String,
    recipients: String,
    date: String,
    faviconBytes: ByteArray?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SenderAvatar(sender = sender, faviconBytes = faviconBytes)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = sender,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (recipients.isNotBlank()) {
                Text(
                    text = stringResource(R.string.mail_to, recipients),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Text(
            text = date,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
