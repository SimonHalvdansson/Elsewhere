package io.github.simonhalvdansson.elsewhere

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.simonhalvdansson.diorama.*
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Always include the draft, even when it is an optional city or delivery is in flight. */
internal class Reel(installed: List<Scene>, pick: Scene) {
    private val scenes = if (pick in installed) installed else installed + pick

    // Start within a repeated sequence so both the first and the last place
    // have neighbours. Re-anchor by identity after delivery changes the order.
    fun start(scene: Scene) = 512 * scenes.size + scenes.indexOf(scene).coerceAtLeast(0)
    operator fun get(page: Int): Scene = scenes[Math.floorMod(page, scenes.size)]
    val size get() = 1025 * scenes.size
}

@Composable
internal fun LandscapePages(
    reel: Reel, pager: PagerState, view: Viewpoint, light: HillsideLight, tilt: SceneTilt,
    wide: Boolean, aspect: Float, stills: GalleryStills, enabled: Boolean, toggle: () -> Unit,
) {
    val lens = animateFloatAsState(view.lens.toFloat(), tween(420, easing = LinearOutSlowInEasing))
    LaunchedEffect(pager, stills) {
        snapshotFlow { pager.targetPage }.collectLatest { target ->
            stills.load(reel[target])
            // The pager keeps +/-1 composed, prepare the next pair for a quick double flick.
            for (d in listOf(-2, 2)) stills.load(reel[target + d])
        }
    }
    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1,
        userScrollEnabled = enabled, key = { page -> page to reel[page] }) { page ->
        val scene = reel[page]
        val active = page == pager.settledPage
        Box(Modifier.fillMaxSize().clipToBounds()
            .clickable(interactionSource = null, indication = null, enabled = enabled,
                onClickLabel = "Toggle controls", onClick = toggle)) {
            // A real scene stays live until the fling finishes. Neighbours use only
            // paintings, so a cancelled drag never tears down the current EGL context.
            var painted by remember(scene, wide) { mutableStateOf(stills[scene] != null) }
            Hillside(scene, light, wide, aspect, tilt, { SceneFraming(lens.value) },
                live = active, skyAlpha = 0f, gallery = stills, firstFrame = true,
                onSceneDrawn = { painted = true })
            val veil = animateFloatAsState(if (painted) 0f else 1f, tween(180))
            if (!painted || veil.value > 0f) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil.value }) {
                    Cover(scene, Modifier.fillMaxSize())
                    if (light.darkness > 0) Spacer(Modifier.matchParentSize()
                        .background(Ink.copy(alpha = .69f * light.darkness)))
                }
            }
        }
    }
}

/** The rail has no second selection state. The very same pager takes drags,
 * flings, and cancellation from both surfaces. Each end rests in a whole tile. */
@Composable
internal fun Filmstrip(reel: Reel, pager: PagerState, compact: Boolean) {
    val scope = rememberCoroutineScope()
    val app = LocalContext.current.applicationContext
    val center = pager.currentPage
    val edge = androidx.compose.material3.LocalContentColor.current
    LaunchedEffect(pager, center) {
        for (i in listOf(3, -3, 4, -4)) Covers.load(app, reel[center + i])
    }
    BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds().scrollable(
        pager, Orientation.Horizontal, reverseDirection = true,
        flingBehavior = PagerDefaults.flingBehavior(pager)
    )) {
        val step = maxWidth / 5
        val height = if (compact) 58.dp else (step * 1.12f).coerceIn(62.dp, 90.dp)
        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            for (d in -3..3) {
                val index = center + d
                if (index !in 0 until reel.size) continue
                val item = reel[index]
                key(index) {
                    val name = stringResource(item.title)
                    Box(Modifier.width(step).fillMaxHeight()
                        .offset { androidx.compose.ui.unit.IntOffset(
                            ((d - pager.currentPageOffsetFraction) * step.toPx()).toInt(), 0) }
                        .padding(horizontal = 3.dp)
                        .graphicsLayer {
                            val t = abs(d - pager.currentPageOffsetFraction)
                            val emphasis = (1f - t).coerceIn(0f, 1f)
                            scaleY = .84f + .16f * emphasis
                            scaleX = .97f + .03f * emphasis
                            alpha = (.86f + .14f * emphasis) * (3f - t).coerceIn(0f, 1f)
                        }.clip(RoundedCornerShape(17.dp))
                        .then(if (abs(d) <= 2) Modifier.semantics {
                            contentDescription = name
                            selected = d == 0
                        }.clickable {
                            scope.launch {
                                pager.animateScrollToPage(index, animationSpec = spring(.89f, 320f))
                            }
                        } else Modifier)) {
                        Cover(item, Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(14.dp)))
                    }
                }
            }
            Spacer(Modifier.width(step - 6.dp).fillMaxHeight()
                .border(2.5.dp, edge, RoundedCornerShape(17.dp)))
        }
    }
}
