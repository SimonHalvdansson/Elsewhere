package io.github.simonhalvdansson.elsewhere

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal val Scene.id get() = folder.ifEmpty { "alpine" }

/** Independent of GL, downloads and time of day. Keep hot filmstrip and grid
 * bitmaps through rotation without retaining the activity or every full frame. */
internal object Covers {
    private val cache = object : LruCache<Scene, ImageBitmap>(18 * 1024 * 1024) {
        override fun sizeOf(key: Scene, value: ImageBitmap) = value.width * value.height * 4
    }
    private val locks = Array(Scene.entries.size) { Mutex() }
    private val decoder = Dispatchers.IO.limitedParallelism(3)
    private var baseIds: Set<String>? = null

    operator fun get(scene: Scene): ImageBitmap? = cache.get(scene)

    @Synchronized private fun base(context: Context) = baseIds ?: context.assets
        .list("covers").orEmpty().toSet().also { baseIds = it }

    suspend fun load(context: Context, scene: Scene): ImageBitmap? =
        get(scene) ?: locks[scene.ordinal].withLock {
            get(scene) ?: withContext(decoder) {
                val cover = scene.id + ".webp"
                val local = cover in base(context)
                val path = if (local) "covers/$cover" else "previews/" + scene.id + ".avif"
                try {
                    val opts = BitmapFactory.Options().apply { inSampleSize = if (local) 2 else 4 }
                    context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
                        ?.apply { prepareToDraw() }?.asImageBitmap()?.also { cache.put(scene, it) }
                } catch (_: IOException) { null }
            }
        }
}

@Composable
internal fun Cover(scene: Scene, modifier: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // Reset the remembered bitmap when a paged slot is reused.
    key(scene) {
        val image by produceState(Covers[scene]) { value = Covers.load(context, scene) }
        Box(modifier.background(Color(0xff52677e))) {
            image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }
}
