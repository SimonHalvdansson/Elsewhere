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

internal val Round = FontFamily.SansSerif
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
internal fun Plate(modifier: Modifier, radius: Dp, opacity: Float = .66f, press: Float = 0f, sheet: Boolean = false) {
    val tint by animateColorAsState(
        (if (LocalNight.current) Color(0xff10182d) else Color(0xfff6f9ff)).copy(alpha = opacity), tween(290))
    if (LocalReady.current) GlassPane(LocalGlass.current, tint, modifier, radius,
        if (radius < 30.dp) 6.dp else 16.dp, press, smoothEdge = radius < 30.dp,
        wideRefraction = radius >= 30.dp, sheet = sheet)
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
        Label("Elsewhere", 26, Modifier.weight(1f).padding(start = 4.dp), weight = 700, spacing = -.78f, minSize = 18)
        Lens("Browse dioramas", action = browse) {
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
        }, label = "Diorama title") {
            Column(Modifier.fillMaxWidth()) {
                val source = it.galleryNote?.substringAfter(" · ")
                val category = if (source == null) stringResource(it.group.title) else "Inspired by $source"
                Label(category.uppercase(), 12, weight = 760, minSize = 9, spacing = if (source == null) 2.1f else 1.2f,
                    color = White.copy(alpha = .92f))
                val name = stringResource(it.title)
                Label(name, if (compact) 36 else 48, Modifier.fillMaxWidth(),
                    color = White, weight = 600, spacing = -1.3f, minSize = 19,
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
    light: () -> Unit, motion: () -> Unit, apply: () -> Unit, download: () -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        Plate(Modifier.matchParentSize(), 34.dp, .55f)
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
            Filmstrip(reel, pager, compact)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val surface = LocalContentColor.current.copy(alpha = .087f)
                Row(Modifier.weight(.92f).heightIn(min = 50.dp).clip(CircleShape).background(surface)
                    .clickable(role = Role.Button, onClickLabel = "Light and framing", onClick = light)
                    .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    Symbol(R.drawable.ic_schedule, size = 17)
                    Label(view.minute.timeLabel(), 15, minSize = 11, weight = 600)
                }
                MotionControl(view.motion, motion, Modifier.weight(.89f))
                val button = Modifier.weight(1.45f).heightIn(min = 50.dp)
                if (store.has(scene)) {
                    Button(apply, button, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                        Text("Set wallpaper", style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, letterSpacing = .05.sp),
                            textAlign = TextAlign.Center, autoSize = TextAutoSize.StepBased(11.sp, 16.sp, .5.sp),
                            maxLines = 1)
                    }
                } else Download(scene, store, button, download)
            }
        }
    }
}

@Composable
private fun MotionControl(on: Boolean, toggle: () -> Unit, modifier: Modifier) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .92f else 1f, spring(.68f, 560f), label = "Playback press")
    val tint by animateColorAsState(
        if (on) MaterialTheme.colorScheme.primary.copy(.16f) else LocalContentColor.current.copy(.085f),
        tween(220), label = "Playback tint")
    val ink by animateColorAsState(
        if (on && LocalNight.current) Color(0xffdceaff) else if (on) Color(0xff102f64) else LocalContentColor.current,
        tween(180), label = "Playback ink")
    val caption = if (on) "Pause" else "Play"
    Box(modifier.heightIn(min = 50.dp).graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(CircleShape).background(tint)
        .clickable(touch, ripple(), role = Role.Button, onClick = toggle)
        .semantics { contentDescription = "$caption motion"; stateDescription = if (on) "Playing" else "Paused" }
        .padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(on, transitionSpec = {
            (fadeIn(tween(160, 60)) + scaleIn(tween(240), .80f)) togetherWith
                (fadeOut(tween(110)) + scaleOut(tween(150), .83f)) using SizeTransform(clip = false)
        }, label = "Playback action", modifier = Modifier.clearAndSetSemantics {}) { playing ->
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)) {
                Symbol(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, size = 19, tint = ink)
                Label(if (playing) "Pause" else "Play", 15, minSize = 11, weight = 590, color = ink)
            }
        }
    }
}
