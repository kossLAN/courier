package dev.kosslan.mail.core.data.compose

import android.content.Context
import androidx.core.net.toUri
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

internal fun interface AttachmentContentReader {
    suspend fun read(contentUri: String): AppResult<ByteArray>
}

internal class AndroidAttachmentContentReader(
    private val context: Context,
    private val ioDispatcher: CoroutineContext,
) : AttachmentContentReader {
    override suspend fun read(contentUri: String): AppResult<ByteArray> =
        withContext(ioDispatcher) {
            try {
                val input =
                    context.contentResolver.openInputStream(contentUri.toUri())
                        ?: return@withContext AppResult.Failure(
                            AppError.Storage("Document provider did not open the attachment"),
                        )
                input.use { AppResult.Success(it.readBytes()) }
            } catch (error: IOException) {
                AppResult.Failure(AppError.Storage(error.message))
            } catch (error: SecurityException) {
                AppResult.Failure(AppError.Storage(error.message))
            }
        }
}
