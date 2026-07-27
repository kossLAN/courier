package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.ui.R as CoreUiR

@Composable
internal fun ThreadActionBar(
    onShowActions: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = THREAD_DOCK_ALPHA),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FilledTonalIconButton(
                onClick = onShowActions,
                colors = threadActionButtonColors(),
            ) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_more_vert),
                    contentDescription = stringResource(R.string.mail_more_actions),
                )
            }
            FilledIconButton(onClick = onReply) {
                Icon(
                    painter = painterResource(R.drawable.ic_mail_reply),
                    contentDescription = stringResource(R.string.mail_reply),
                )
            }
            FilledTonalIconButton(
                onClick = onDelete,
                colors = threadActionButtonColors(),
            ) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_delete),
                    contentDescription = stringResource(R.string.mail_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun threadActionButtonColors(): IconButtonColors =
    IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )

private const val THREAD_DOCK_ALPHA = 0.96f
