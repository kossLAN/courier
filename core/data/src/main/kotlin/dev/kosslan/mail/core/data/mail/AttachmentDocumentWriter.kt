package dev.kosslan.mail.core.data.mail

import android.content.Context
import androidx.core.net.toUri
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/** Writes a downloaded attachment to a user-selected Storage Access Framework URI. */
public fun interface AttachmentDocumentWriter {
    /** Writes [attachment] to [destinationUri] without taking persistent URI permission. */
    public suspend fun write(
        destinationUri: String,
        attachment: DownloadedAttachment,
    ): AppResult<Unit>
}

internal class AndroidAttachmentDocumentWriter(
    private val context: Context,
    private val ioDispatcher: CoroutineContext,
) : AttachmentDocumentWriter {
    override suspend fun write(
        destinationUri: String,
        attachment: DownloadedAttachment,
    ): AppResult<Unit> = withContext(ioDispatcher) {
        try {
            val output =
                context.contentResolver.openOutputStream(destinationUri.toUri(), "w")
                    ?: return@withContext AppResult.Failure(
                        AppError.Storage("Document provider did not open the destination"),
                    )
            output.use { it.write(attachment.bytes) }
            AppResult.Success(Unit)
        } catch (error: IOException) {
            AppResult.Failure(AppError.Storage(error.message))
        } catch (error: SecurityException) {
            AppResult.Failure(AppError.Storage(error.message))
        }
    }
}
