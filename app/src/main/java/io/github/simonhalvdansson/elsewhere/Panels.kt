package io.github.simonhalvdansson.elsewhere

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.window.layout.FoldingFeature
import dev.chrisbanes.haze.*
import io.github.simonhalvdansson.diorama.*
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import java.text.Normalizer
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

internal fun normalized(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"), "").replace('ł', 'l').replace('ø', 'o')

@Composable
internal fun Sheet(
    panel: Panel, progress: Float, fold: FoldingFeature?, close: () -> Unit,
    view: Viewpoint, change: (Viewpoint) -> Unit, scene: Scene, names: Map<Scene, String>,
    sorted: List<Scene>, favorites: Set<String>, select: (Scene) -> Unit,
) {
    val library = panel == Panel.Library
    val focus = LocalFocusManager.current
    BoxWithConstraints(Modifier.fillMaxSize()
        .background(Color(0xff080e25).copy(alpha = progress * if (library) .25f else .09f))
        .pointerInput(Unit) { detectTapGestures { focus.clearFocus(); close() } }
        .safeDrawingPadding()) {
        val twoPane = maxWidth >= 670.dp
        val short = maxHeight < 410.dp || (maxHeight < 680.dp && fold?.orientation == FoldingFeature.Orientation.HORIZONTAL)
        val margin = if (short) 6.dp else if (twoPane) 24.dp else 10.dp
        val maxPanel = if (library) 600.dp else 408.dp
        val hinge = with(LocalDensity.current) { fold?.bounds?.let { b ->
            if (fold.orientation == FoldingFeature.Orientation.VERTICAL) b.width().toDp() else b.height().toDp()
        } } ?: 0.dp
        val panelWidth = if (!twoPane) minOf(maxWidth, maxPanel) else minOf(maxPanel, (maxWidth - hinge) / 2)
        val align = when {
            twoPane && library -> Alignment.TopEnd
            twoPane -> Alignment.BottomEnd
            else -> Alignment.BottomCenter
        }
        val limit = if (fold?.orientation == FoldingFeature.Orientation.HORIZONTAL) (maxHeight - hinge) * .5f
            else if (library && !twoPane && maxHeight >= 640.dp) maxHeight * .91f else maxHeight
        Box(Modifier.align(align).width(panelWidth).heightIn(max = limit).padding(margin)
            .graphicsLayer {
                transformOrigin = if (library) TransformOrigin(.91f, .05f) else TransformOrigin(.18f, .95f)
                scaleX = .83f + .17f * progress
                scaleY = scaleX
                translationY = (1f - progress) * (if (library) -22.dp else 28.dp).toPx()
                alpha = progress
            }.pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }) {
            Plate(Modifier.matchParentSize(), if (short) 26.dp else 36.dp, .88f)
            Column(Modifier.fillMaxWidth().padding(horizontal = if (short) 13.dp else 18.dp)
                .padding(top = if (short) 3.dp else 12.dp, bottom = if (short) 6.dp else 16.dp)) {
                if (!library) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("Light & framing", 26, Modifier.weight(1f).padding(start = 4.dp),
                            weight = 760, minSize = 17, spacing = -.8f)
                        Close(close)
                    }
                    if (!short) Spacer(Modifier.height(12.dp))
                }
                if (library) Library(scene, names, sorted, favorites, short, close, select)
                else Lighting(view, change)
            }
        }
    }
}

@Composable
private fun Close(close: () -> Unit) {
    IconButton(close) {
        Box(Modifier.size(36.dp).background(LocalContentColor.current.copy(.09f), CircleShape),
            contentAlignment = Alignment.Center) { Symbol(R.drawable.ic_close, "Close", 20) }
    }
}

@Composable
private fun ColumnScope.Library(current: Scene, names: Map<Scene,String>, sorted: List<Scene>, favorites: Set<String>,
                                short: Boolean, close: () -> Unit, select: (Scene) -> Unit) {
    val field = rememberTextFieldState()
    val query = field.text.toString()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val store = remember(context) { SceneStore.of(context) }
    val focus = LocalFocusManager.current
    val ink = LocalContentColor.current
    var installed by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val groups = listOf("All") + SceneGroup.entries.map { stringResource(it.title) }
    val searchIndex = remember(names) { sorted.associateWith { normalized(names.getValue(it) + " " + it.id) } }
    val rows = sorted.filter {
        (tab == 0 || it.group.ordinal == tab - 1) && (!installed || store.has(it)) &&
            (!saved || it.id in favorites)
    }
    val filtered = remember(query, rows) {
        val needle = normalized(query.trim())
        rows.filter { searchIndex.getValue(it).contains(needle) }
    }
    if (!short) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("Library", 26, Modifier.weight(1f).padding(start = 3.dp, end = 8.dp), weight = 760, minSize = 17, spacing = -.8f)
            val deviceFill by animateColorAsState(if (installed) ink else ink.copy(.09f), tween(180))
            Box(Modifier.heightIn(min = 46.dp).widthIn(max = 94.dp).clip(CircleShape)
                .clickable(role = Role.Checkbox) { installed = !installed }.semantics { selected = installed }
                .padding(vertical = 5.dp).background(deviceFill, CircleShape).padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center) {
                Label("On device", 14, weight = 680, minSize = 11,
                    color = if (!installed) ink else if (LocalNight.current) Ink else White)
            }
            IconButton({ saved = !saved }, Modifier.semantics { selected = saved }) {
                Box(Modifier.size(36.dp).background(if (saved) Color(0xffffced6) else ink.copy(.09f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Symbol(R.drawable.ic_favorite, "Favorites", 19, if (saved) Color(0xffab1e45) else ink)
                }
            }
            Close(close)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).background(ink.copy(.084f), CircleShape)
            .padding(start = 16.dp, end = 8.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Symbol(R.drawable.ic_search, size = 21)
            BasicTextField(state = field, modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                .semantics { contentDescription = "Search landscapes" }, lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(color = ink, fontFamily = Round, fontSize = 16.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() },
                cursorBrush = SolidColor(ink), decorator = { inner ->
                    if (query.isEmpty()) Label("Search "+rows.size+" landscapes", 16, color = ink.copy(.68f), minSize = 12)
                    inner()
                })
            if (query.isNotEmpty()) IconButton({ field.clearText() }) { Symbol(R.drawable.ic_close, "Clear search", 18) }
        }
        if (short) Close(close)
    }
    if (!short || query.isEmpty()) {
        val labels = if (short) listOf("All", "On device", "Favorites") + groups.drop(1) else groups
        if (labels.size <= 4) {
            Box(Modifier.padding(vertical = 10.dp)) {
                Segments(labels, tab) { tab = it }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(vertical = if (short) 3.dp else 9.dp)) {
                items(labels.size) { i ->
                    val on = when {
                        !short -> i == tab
                        i == 1 -> installed
                        i == 2 -> saved
                        else -> (i - 2).coerceAtLeast(0) == tab
                    }
                    Box(Modifier.clip(CircleShape).background(if (on) ink else ink.copy(.08f)).clickable {
                        when {
                            !short -> tab = i
                            i == 1 -> installed = !installed
                            i == 2 -> saved = !saved
                            else -> tab = (i - 2).coerceAtLeast(0)
                        }
                    }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Label(labels[i], 14, weight = 650,
                            color = if (!on) ink else if (LocalNight.current) Ink else White)
                    }
                }
            }
        }
    }
    val grid = rememberLazyGridState()
    // Keep the saved scroll anchor through folding or a configuration change.
    LaunchedEffect(grid) {
        snapshotFlow { listOf(field.text.toString(), tab, installed, saved) }.drop(1).collectLatest {
            grid.scrollToItem(0)
        }
    }
    LaunchedEffect(filtered, grid) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }.collectLatest { last ->
            for (i in last + 1..minOf(last + 9, filtered.lastIndex)) Covers.load(context, filtered[i])
        }
    }
    if (filtered.isEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Label(if (saved && favorites.isEmpty()) "Tap a heart to save a landscape." else "No matching landscapes",
                16, lines = 2, align = TextAlign.Center)
        }
    } else LazyVerticalGrid(GridCells.Adaptive(94.dp), Modifier.fillMaxWidth().weight(1f)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = minOf(size.height / 3, 28.dp.toPx())
            if (fade > 0f && grid.canScrollForward) drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade),
                blendMode = BlendMode.DstIn)
            if (fade > 0f && grid.canScrollBackward) drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = fade * .6f),
                blendMode = BlendMode.DstIn)
        }, state = grid,
        contentPadding = PaddingValues(top = 4.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(filtered, key = { it.name }) { place ->
            val chosen = place == current
            Column(Modifier.clickable {
                focus.clearFocus()
                select(place)
            }.semantics { selected = chosen }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(if (short) 1.2f else .84f)) {
                    val shape = RoundedCornerShape(17.dp)
                    Cover(place, Modifier.fillMaxSize().clip(shape))
                    if (!store.has(place)) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(Color(0x9a0a1519), CircleShape).padding(5.dp)) {
                        Symbol(R.drawable.ic_download, "Download", 16, White)
                    }
                    if (chosen) Spacer(Modifier.matchParentSize().border(3.dp, ink, shape))
                    if (place.id in favorites) Box(Modifier.padding(6.dp).background(Color(0x9809142a), CircleShape)
                        .padding(5.dp)) { Symbol(R.drawable.ic_favorite, "Favorite", 16, White) }
                }
                val name = names.getValue(place)
                Label(name, 14, Modifier.fillMaxWidth().padding(start = 1.dp),
                    weight = 650, spacing = -.2f, minSize = 11,
                    lines = if (name.length > 15 && ' ' in name) 2 else 1)
            }
        }
    }
}

@Composable
private fun Segments(labels: List<String>, index: Int, choose: (Int) -> Unit) {
    val ink = LocalContentColor.current
    BoxWithConstraints(Modifier.fillMaxWidth().clip(CircleShape).background(ink.copy(.09f)).padding(3.dp)) {
        val cell = maxWidth / labels.size
        val offset by animateDpAsState(cell * index, spring(.8f, 390f))
        if (index >= 0) Spacer(Modifier.matchParentSize().offset { IntOffset(offset.roundToPx(), 0) }
            .wrapContentWidth(Alignment.Start).width(cell).background(ink, CircleShape))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, name ->
                Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape)
                    .clickable(role = Role.Tab) { choose(i) }.semantics { selected = index == i }
                    .padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                    Label(name, 14, weight = 690, minSize = 11,
                        color = if (index != i) ink else if (LocalNight.current) Ink else White)
                }
            }
        }
    }
}

@Composable
private fun Lighting(view: Viewpoint, update: (Viewpoint) -> Unit) {
    val ink = LocalContentColor.current
    val phases = listOf(390, 750, 1050, 1260)
    var manual by rememberSaveable { mutableIntStateOf(view.minute.takeIf { it >= 0 } ?: 1050) }
    fun time(minute: Int) {
        if (minute >= 0) manual = minute
        update(view.copy(minute = minute))
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("Follow phone time", 17, Modifier.weight(1f), minSize = 14)
            Switch(view.minute == -1, { time(if (it) -1 else manual) })
        }
        AnimatedVisibility(view.minute >= 0, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column {
                Label(manual.timeLabel(), 34, weight = 710, spacing = -.8f)
                DaylightSlider(manual, ::time)
                Spacer(Modifier.height(6.dp))
                Segments(listOf("Dawn", "Day", "Sunset", "Night"), phases.indexOf(manual)) { time(phases[it]) }
            }
        }
        HorizontalDivider(color = ink.copy(.14f))
        Label("Framing", 17, weight = 690)
        Segments(listOf("Wide", "Standard", "Close"), view.lens) { update(view.copy(lens = it)) }
    }
}

/** The colours follow the renderer's lighting stops. Keep native slider
 * semantics and a full touch target around the slim track. */
@Composable
private fun DaylightSlider(minute: Int, change: (Int) -> Unit) {
    val slider = rememberSliderState(value = minute / 1435f)
    val sky = remember {
        Brush.horizontalGradient(
            0f to Color(0xff142042), .20f to Color(0xff465992),
            .27f to Color(0xffffbaa2), .36f to Color(0xffa3cefa),
            .52f to Color(0xff679ff0), .73f to Color(0xffffc58d),
            .81f to Color(0xffb17fa2), .88f to Color(0xff304581), 1f to Color(0xff142042)
        )
    }
    val edge = LocalContentColor.current.copy(.14f)
    LaunchedEffect(minute) {
        if (kotlin.math.abs(slider.value * 1435f - minute) > 3f) {
            animate(slider.value, minute / 1435f, animationSpec = tween(250)) { value, _ ->
                slider.value = value
            }
        }
    }
    Slider(state = slider,
        onValueChange = {
            slider.value = it
            change((it * 287f).roundToInt() * 5)
        },
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = "Time of day"
            stateDescription = minute.timeLabel()
        },
        thumb = {
            Spacer(Modifier.size(25.dp).shadow(4.dp, CircleShape).background(White, CircleShape)
                .border(1.dp, Color(0x3309152c), CircleShape))
        },
        track = {
            Spacer(Modifier.fillMaxWidth().height(12.dp).background(sky, CircleShape)
                .border(1.dp, edge, CircleShape))
        })
}
