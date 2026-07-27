package dev.kosslan.mail.feature.contacts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Hosts one account's offline-first Contacts surface and document effects. */
@Composable
public fun ContactsRoute(
    accountId: String,
    onBack: () -> Unit,
    viewModel: ContactsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingExport by remember { mutableStateOf("") }
    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(VCARD_MEDIA_TYPE),
        ) { uri ->
            if (uri != null && pendingExport.isNotEmpty()) {
                scope.launch {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(pendingExport.toByteArray(StandardCharsets.UTF_8))
                    }
                }
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    val text =
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                            it.readText()
                        }
                    if (text != null) {
                        viewModel.onAction(ContactsAction.ImportSelected(text))
                    }
                }
            }
        }
    ContactPlatformEffects(
        effects = viewModel.effects,
        onImport = { importLauncher.launch(arrayOf(VCARD_MEDIA_TYPE, "text/plain")) },
        onExport = { content ->
            pendingExport = content
            exportLauncher.launch(DEFAULT_EXPORT_NAME)
        },
    )
    LaunchedEffect(accountId) {
        viewModel.onAction(ContactsAction.AccountChanged(accountId))
    }
    ContactsScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
    )
}

@Composable
private fun ContactPlatformEffects(
    effects: Flow<ContactsEffect>,
    onImport: () -> Unit,
    onExport: (String) -> Unit,
) {
    val currentOnImport by rememberUpdatedState(onImport)
    val currentOnExport by rememberUpdatedState(onExport)
    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                ContactsEffect.ChooseImport -> currentOnImport()
                is ContactsEffect.ExportReady -> currentOnExport(effect.content)
            }
        }
    }
}

private const val VCARD_MEDIA_TYPE = "text/vcard"
private const val DEFAULT_EXPORT_NAME = "contacts.vcf"
