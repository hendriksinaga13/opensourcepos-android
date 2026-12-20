package org.opensourcepos.android.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object ProductThumbnailCache {
    private val cache = LruCache<String, ImageBitmap>(80)
    fun get(path: String): ImageBitmap? = cache.get(path)
    fun put(path: String, bmp: ImageBitmap) {
        cache.put(path, bmp)
    }
}

/**
 * Thumbnail foto produk offline (zero library eksternal) dengan LruCache & placeholder
 * inisial minimalis putih bersih bergaris tipis (#E5E7EB).
 */
@Composable
fun ProductThumbnailImage(
    imagePath: String,
    fallbackName: String,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(imagePath) { mutableStateOf(if (imagePath.isNotBlank()) ProductThumbnailCache.get(imagePath) else null) }

    LaunchedEffect(imagePath) {
        if (imagePath.isNotBlank() && bitmap == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(imagePath)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                }.getOrNull()
            }
            if (loaded != null) {
                ProductThumbnailCache.put(imagePath, loaded)
                bitmap = loaded
            }
        }
    }

    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = modifier,
        shape = shape,
        color = Color(0xFFFAFAFA),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = fallbackName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape)
            )
        } else {
            val initials = fallbackName.trim()
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifBlank { "M" }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
