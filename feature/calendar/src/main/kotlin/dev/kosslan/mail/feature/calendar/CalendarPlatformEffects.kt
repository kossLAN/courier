package dev.kosslan.mail.feature.calendar

import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow

@Composable
internal fun CalendarPlatformEffects(
    effects: Flow<CalendarEffect>,
    onOpenEvent: (CalendarEvent) -> Unit,
    onImport: (ByteArray, CalendarKey) -> Unit,
    onImportFailure: () -> Unit,
) {
    val context = LocalContext.current
    val currentOpenEvent by rememberUpdatedState(onOpenEvent)
    val currentImport by rememberUpdatedState(onImport)
    val currentImportFailure by rememberUpdatedState(onImportFailure)
    var importCalendar by remember { mutableStateOf<CalendarKey?>(null) }
    val importPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val calendar = importCalendar
            importCalendar = null
            if (uri != null && calendar != null) {
                try {
                    val bytes =
                        context.contentResolver
                            .openInputStream(uri)
                            ?.use { stream -> stream.readBytes() }
                            ?: throw IOException("Document provider returned no content")
                    currentImport(bytes, calendar)
                } catch (error: IOException) {
                    Log.w(LOG_TAG, "Could not read selected iCalendar document", error)
                    currentImportFailure()
                } catch (error: SecurityException) {
                    Log.w(LOG_TAG, "Calendar document access was denied", error)
                    currentImportFailure()
                }
            }
        }
    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                is CalendarEffect.OpenEvent -> currentOpenEvent(effect.event)

                is CalendarEffect.ChooseIcs -> {
                    importCalendar = effect.calendar
                    importPicker.launch(ICALENDAR_MEDIA_TYPES)
                }
            }
        }
    }
}

private const val LOG_TAG = "CalendarRoute"
private val ICALENDAR_MEDIA_TYPES: Array<String> =
    arrayOf("text/calendar", "application/ics", "application/icalendar")
