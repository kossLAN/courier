package dev.kosslan.mail.feature.mail

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import kotlinx.coroutines.flow.Flow

@Composable
internal fun MailPlatformEffects(effects: Flow<MailEffect>, onAction: (MailAction) -> Unit) {
    val context = LocalContext.current
    var pendingLink by remember { mutableStateOf<String?>(null) }
    val documentPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val destination =
                it.data?.dataString.takeIf { _ -> it.resultCode == Activity.RESULT_OK }
            onAction(MailAction.AttachmentDestinationSelected(destination))
        }
    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                is MailEffect.ConfirmLink -> pendingLink = effect.url

                is MailEffect.ChooseAttachmentDestination ->
                    documentPicker.launch(effect.createDocumentIntent())
            }
        }
    }
    pendingLink?.let { url ->
        ExternalLinkDialog(
            url = url,
            onConfirm = {
                pendingLink = null
                openExternalLink(context, url)
            },
            onDismiss = { pendingLink = null },
        )
    }
}

@Composable
private fun ExternalLinkDialog(url: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mail_open_link_title)) },
        text = { Text(stringResource(R.string.mail_external_link_message, url)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.mail_open_link))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.mail_cancel))
            }
        },
    )
}

private fun MailEffect.ChooseAttachmentDestination.createDocumentIntent(): Intent =
    Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType(type.ifBlank { "application/octet-stream" })
        .putExtra(Intent.EXTRA_TITLE, name)

private fun openExternalLink(context: Context, url: String) {
    val uri = url.toUri()
    if (uri.scheme == "http" || uri.scheme == "https") {
        CustomTabsIntent
            .Builder()
            .setShowTitle(true)
            .build()
            .launchUrl(context, uri)
    } else {
        context.findActivity()?.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) {
            return current
        }
        current = current.baseContext
    }
    return current as? Activity
}
