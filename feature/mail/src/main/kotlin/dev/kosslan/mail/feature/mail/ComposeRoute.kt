package dev.kosslan.mail.feature.mail

import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.kosslan.mail.core.model.DraftAttachment
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Composable
internal fun ComposeRoute(
    state: ComposeUiState,
    effects: Flow<ComposeEffect>,
    onAction: (ComposeAction) -> Unit,
    onClose: () -> Unit,
    onQueue: (String) -> Unit,
) {
    val fallbackAttachmentName = stringResource(R.string.mail_attachment)
    val context = LocalContext.current
    val currentAction by rememberUpdatedState(onAction)
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (error: SecurityException) {
                    Log.w(LOG_TAG, "Document provider did not grant persistent read access", error)
                }
                currentAction(
                    ComposeAction.AttachmentAdded(
                        context.attachment(uri, fallbackAttachmentName),
                    ),
                )
            }
        }
    ComposePlatformEffects(
        effects = effects,
        onChooseAttachment = { picker.launch(arrayOf("*/*")) },
        onClose = onClose,
        onQueue = onQueue,
    )
    BackHandler(onBack = onClose)
    ComposeScreen(
        state = state,
        onAction = onAction,
        onBack = onClose,
    )
}

@Composable
private fun ComposePlatformEffects(
    effects: Flow<ComposeEffect>,
    onChooseAttachment: () -> Unit,
    onClose: () -> Unit,
    onQueue: (String) -> Unit,
) {
    val currentChooseAttachment by rememberUpdatedState(onChooseAttachment)
    val currentClose by rememberUpdatedState(onClose)
    val currentQueue by rememberUpdatedState(onQueue)
    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                ComposeEffect.ChooseAttachment -> currentChooseAttachment()

                ComposeEffect.Sent -> currentClose()

                is ComposeEffect.Queued -> {
                    currentQueue(effect.draftId)
                    currentClose()
                }
            }
        }
    }
}

private fun android.content.Context.attachment(
    uri: android.net.Uri,
    fallbackName: String,
): DraftAttachment {
    var name = uri.lastPathSegment ?: fallbackName
    var size: Long? = null
    contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                name = cursor.getString(0) ?: name
                size = if (cursor.isNull(1)) null else cursor.getLong(1)
            }
        }
    return DraftAttachment(
        id = UUID.randomUUID().toString(),
        contentUri = uri.toString(),
        blobId = null,
        type = contentResolver.getType(uri) ?: "application/octet-stream",
        name = name,
        size = size,
    )
}

private const val LOG_TAG = "ComposeRoute"
