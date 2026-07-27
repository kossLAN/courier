package dev.kosslan.mail.feature.mail

import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun SenderAvatar(
    sender: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    faviconBytes: ByteArray? = null,
) {
    val favicon = remember(faviconBytes) { faviconBytes?.let(::cachedSenderFavicon) }
    Surface(
        modifier = modifier.size(AVATAR_SIZE),
        shape = CircleShape,
        color =
            if (emphasized) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
        contentColor =
            if (emphasized) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
    ) {
        Crossfade(
            targetState = favicon,
            animationSpec = tween(FAVICON_FADE_MILLIS),
            label = "sender-favicon",
        ) { icon ->
            if (icon == null) {
                // Crossfade does not propagate the surface's min constraints,
                // so the box must fill it for the initials to center.
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = senderInitials(sender),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                Image(
                    bitmap = icon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

/**
 * Decoded favicons shared across every list row. Bitmap decoding on the main
 * thread during row composition was the single largest cost of opening a
 * message list; each favicon now decodes once per process instead of once per
 * composed row. Null entries memoize failed decodes so a corrupt icon does
 * not re-run BitmapFactory on every row. Access-ordered gets mutate the map,
 * so every access is synchronized rather than trusting composition to stay
 * single-threaded.
 */
private val decodedFavicons =
    object : LinkedHashMap<ByteArray, ImageBitmap?>(
        FAVICON_CACHE_ENTRIES,
        FAVICON_CACHE_LOAD_FACTOR,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<ByteArray, ImageBitmap?>,
        ): Boolean = size > FAVICON_CACHE_ENTRIES
    }

private fun cachedSenderFavicon(bytes: ByteArray): ImageBitmap? {
    synchronized(decodedFavicons) {
        if (decodedFavicons.containsKey(bytes)) return decodedFavicons[bytes]
    }
    // Decode outside the lock; a duplicate race just decodes twice.
    val decoded = bytes.decodeSenderFavicon()
    synchronized(decodedFavicons) { decodedFavicons[bytes] = decoded }
    return decoded
}

private fun ByteArray.decodeSenderFavicon(): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(this, 0, size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return null
    }
    var sampleSize = 1
    while (
        bounds.outWidth / sampleSize > MAX_FAVICON_BITMAP_SIZE ||
        bounds.outHeight / sampleSize > MAX_FAVICON_BITMAP_SIZE
    ) {
        sampleSize *= 2
    }
    return BitmapFactory
        .decodeByteArray(
            this,
            0,
            size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        )?.asImageBitmap()
}

private fun senderInitials(sender: String): String {
    val words = sender.trim().split(WHITESPACE).filter(String::isNotBlank)
    return words
        .take(MAX_INITIALS)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "?" }
}

private val WHITESPACE = Regex("\\s+")
private val AVATAR_SIZE = 44.dp
private const val MAX_INITIALS = 2
private const val MAX_FAVICON_BITMAP_SIZE = 192
private const val FAVICON_FADE_MILLIS = 120
private const val FAVICON_CACHE_ENTRIES = 64
private const val FAVICON_CACHE_LOAD_FACTOR = 0.75f
