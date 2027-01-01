package io.github.simonhalvdansson.elsewhere

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

internal val Scene.id get() = folder.ifEmpty { "alpine" }

/** One immutable tile per diorama. Drawing a tile samples the shared bitmap
 * directly. Scrolling never allocates bitmaps, opens files or waits on AVIF. */
internal data class Tile(val image: ImageBitmap, val origin: IntOffset, val size: IntSize)

internal object Covers {
    private val lock = Mutex()
    private var tiles by mutableStateOf<Map<String, Tile>>(emptyMap())
    val ready get() = tiles.isNotEmpty()
    operator fun get(scene: Scene) = tiles[scene.id]

    suspend fun prepare(context: Context) = lock.withLock {
        if (tiles.isNotEmpty()) return@withLock
        tiles = withContext(Dispatchers.IO) {
            val index = context.assets.open("covers/index.txt").bufferedReader().use { it.readLines() }
            val (columns, rows, width, height) = index.first().split(' ').map(String::toInt)
            val size = IntSize(width, height)
            val ids = index.drop(1)
            val pages = ids.chunked(columns * rows).indices.map { page ->
                async {
                    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                    context.assets.open("covers/$page.jpg").use { input ->
                        checkNotNull(BitmapFactory.decodeStream(input, null, options))
                            .apply { prepareToDraw() }.asImageBitmap()
                    }
                }
            }.awaitAll()
            ids.withIndex().associate { (i, id) ->
                val origin = IntOffset(i % columns * width, i / columns % rows * height)
                id to Tile(pages[i / (columns * rows)], origin, size)
            }
        }
    }
}

@Composable
internal fun Cover(scene: Scene, modifier: Modifier) {
    val tile = Covers[scene]
    Canvas(modifier.clipToBounds()) {
        if (tile != null) {
            val scale = maxOf(size.width / tile.size.width, size.height / tile.size.height)
            val width = (tile.size.width * scale).roundToInt()
            val height = (tile.size.height * scale).roundToInt()
            drawImage(tile.image, srcOffset = tile.origin, srcSize = tile.size,
                dstOffset = IntOffset(((size.width - width) / 2).roundToInt(), ((size.height - height) / 2).roundToInt()),
                dstSize = IntSize(width, height), filterQuality = FilterQuality.Low)
        }
    }
}
