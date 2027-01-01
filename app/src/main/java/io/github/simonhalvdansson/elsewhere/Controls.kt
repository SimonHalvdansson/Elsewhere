package io.github.simonhalvdansson.elsewhere

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.chrisbanes.haze.*
import io.github.simonhalvdansson.diorama.*
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import java.util.Locale

internal val Round = FontFamily(Font(R.font.google_sans_flex_rounded_variable))
internal val Ink = Color(0xff151e33)
internal val White = Color(0xfff7f9ff)
internal val Accent = Color(0xff395da8)
internal val LocalGlass = staticCompositionLocalOf<HazeState> { error("Missing background") }
internal val LocalNight = compositionLocalOf { false }
internal val LocalReady = compositionLocalOf { false }

internal fun Int.timeLabel() = if (this == -1) "Auto" else String.format(Locale.ROOT,"%02d:%02d", this / 60, this % 60)

@Composable
internal fun Label(text: String, size: Int, modifier: Modifier = Modifier,
                   color: Color = LocalContentColor.current, weight: Int = 550, spacing: Float = 0f,
                   lines: Int = 1, minSize: Int = size, align: TextAlign? = null) {
    Text(text, modifier, color, fontSize = size.sp, fontFamily = Round, fontWeight = FontWeight(weight),
        letterSpacing = spacing.sp, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align,
        autoSize = if (minSize < size) TextAutoSize.StepBased(minSize.sp, size.sp, 1.sp) else null)
}

@Composable
internal fun Symbol(icon: Int, label: String? = null, size: Int = 22, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), label, Modifier.size(size.dp), tint)

@Composable
internal fun Plate(modifier: Modifier, radius: Dp, opacity: Float = .66f, press: Float = 0f) {
    val tint by animateColorAsState(
        (if (LocalNight.current) Color(0xff10182d) else Color(0xfff6f9ff)).copy(alpha = opacity), tween(290))
    if (LocalReady.current) GlassPane(LocalGlass.current, tint, modifier, radius,
        if (radius < 30.dp) 6.dp else 16.dp, press, smoothEdge = radius < 30.dp,
        wideRefraction = radius >= 30.dp)
    else Spacer(modifier.background(tint, RoundedCornerShape(radius)))
}

@Composable
internal fun Lens(label: String, modifier: Modifier = Modifier, action: () -> Unit,
                  content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pressure by animateFloatAsState(if (pressed) 1f else 0f, spring(.74f, 640f))
    Box(modifier.graphicsLayer { scaleX = 1f - pressure * .065f; scaleY = scaleX },
        contentAlignment = Alignment.Center) {
        Plate(Modifier.matchParentSize(), 25.dp - 7.dp * pressure, .68f, pressure)
        Row(Modifier.clip(CircleShape).clickable(source, null, role = Role.Button, onClick = action)
            .semantics { contentDescription = label }.heightIn(min = 50.dp).widthIn(min = 50.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), content = content)
    }
}

@Composable
internal fun Header(browse: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Label("Elsewhere", 26, Modifier.weight(1f).padding(start = 4.dp), weight = 790, spacing = -.94f, minSize = 18)
        Lens("Browse landscapes", action = browse) {
            Spacer(Modifier.width(8.dp))
            Symbol(R.drawable.ic_grid_view, size = 20)
            Label("Library", 16, weight = 680)
            Spacer(Modifier.width(10.dp))
        }
    }
}

@Composable
internal fun Title(scene: Scene, saved: Boolean, compact: Boolean, favorite: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedContent(scene, Modifier.weight(1f), transitionSpec = {
            (fadeIn(tween(205, 40)) + slideInVertically(tween(280)) { it / 5 }) togetherWith
                (fadeOut(tween(110)) + slideOutVertically(tween(170)) { -it / 5 })
        }, label = "Scene title") {
            Column(Modifier.fillMaxWidth()) {
                Label(stringResource(it.group.title).uppercase(), 12, weight = 760, spacing = 2.1f,
                    color = White.copy(alpha = .92f))
                val name = stringResource(it.title)
                Label(name, if (compact) 36 else 48, Modifier.fillMaxWidth(),
                    color = White, weight = 660, spacing = -1.35f, minSize = 19,
                    lines = if (!compact && name.length > 19 && ' ' in name) 2 else 1)
            }
        }
        Lens(if (saved) "Remove favorite" else "Add favorite", action = favorite) {
            val color by animateColorAsState(if (saved) Color(0xffef4867) else LocalContentColor.current)
            val scale by animateFloatAsState(if (saved) 1.17f else 1f, spring(.34f, 600f))
            Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                Symbol(R.drawable.ic_favorite, tint = color)
            }
        }
    }
}

@Composable
internal fun Dock(
    reel: Reel, pager: PagerState, scene: Scene, view: Viewpoint, store: SceneStore, compact: Boolean,
    light: () -> Unit, motion: () -> Unit, apply: () -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        Plate(Modifier.matchParentSize(), 34.dp, .72f)
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
            Filmstrip(reel, pager, compact)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val surface = LocalContentColor.current.copy(alpha = .087f)
                Row(Modifier.weight(.95f).heightIn(min = 50.dp).clip(CircleShape).background(surface)
                    .clickable(role = Role.Button, onClickLabel = "Light and framing", onClick = light)
                    .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    Symbol(R.drawable.ic_schedule, size = 19)
                    Label(view.minute.timeLabel(), 15, minSize = 11, weight = 690)
                }
                IconButton(motion, Modifier.size(50.dp).background(surface, CircleShape)) {
                    Crossfade(view.motion, animationSpec = tween(180)) {
                        Symbol(if (it) R.drawable.ic_motion_photos_on else R.drawable.ic_motion_photos_off,
                            if (it) "Pause motion" else "Enable motion", 23)
                    }
                }
                val button = Modifier.weight(1.65f).heightIn(min = 50.dp)
                if (store.has(scene)) {
                    Button(apply, button, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                        Label("Set wallpaper", 16, weight = 730, minSize = 12, lines = 2, align = TextAlign.Center)
                    }
                } else Download(scene, store, button)
            }
        }
    }
}
