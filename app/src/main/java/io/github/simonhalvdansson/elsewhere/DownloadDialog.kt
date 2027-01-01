package io.github.simonhalvdansson.elsewhere

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import io.github.simonhalvdansson.diorama.SceneStore
import java.util.Locale

/** In the same window as the gallery, so the optics, scrim and predictive
 * back preview can all use the same progress and restore on cancellation. */
@Composable
internal fun DownloadDialog(scene: Scene, store: SceneStore, progress: Float, close: () -> Unit, confirm: () -> Unit) {
    val name = stringResource(scene.title)
    val bytes = store.delivery(scene).bytes
    val mb = String.format(Locale.ROOT, "%.1f MB", bytes / 1e6)
    val source = if (store.direct) "from the public Diorama repository on GitHub"
        else "with its city pack from Google Play"
    Box(Modifier.fillMaxSize().background(Color(0xff061022).copy(.38f * progress))
        .pointerInput(Unit) { detectTapGestures { close() } }
        .safeDrawingPadding().padding(18.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 378.dp).fillMaxWidth()
            .semantics { paneTitle = "Download $name" }
            .graphicsLayer {
                scaleX = .80f + progress * .20f
                scaleY = scaleX
                translationY = (1f - progress) * 48.dp.toPx()
                alpha = (progress * 1.35f).coerceAtMost(1f)
            }.pointerInput(Unit) { detectTapGestures {} }) {
            Plate(Modifier.matchParentSize(), 34.dp, .82f)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Cover(scene, Modifier.size(70.dp, 86.dp).clip(RoundedCornerShape(19.dp)))
                    Column(Modifier.weight(1f)) {
                        Label("Download $name?", 23, weight = 650, spacing = -.55f, minSize = 16, lines = 3)
                        Spacer(Modifier.height(5.dp))
                        Label(mb, 15, color = LocalContentColor.current.copy(.7f))
                    }
                }
                Label("Download this diorama $source. It stays available offline.", 16, lines = 6, weight = 450)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(close, Modifier.weight(.8f).heightIn(min = 48.dp)) {
                        Label("Cancel", 16, minSize = 12, color = if (LocalNight.current) White else Ink)
                    }
                    Button(confirm, Modifier.weight(1.25f).heightIn(min = 48.dp), contentPadding = PaddingValues(6.dp)) {
                        Symbol(R.drawable.ic_download, size = 19)
                        Spacer(Modifier.width(6.dp))
                        Label("Download", 16, minSize = 12)
                    }
                }
            }
        }
    }
}
