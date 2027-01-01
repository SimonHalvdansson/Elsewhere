package io.github.simonhalvdansson.elsewhere

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.chrisbanes.haze.*
import io.github.simonhalvdansson.diorama.*
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import java.text.Normalizer
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Frost = Color(0xffdbf2ef)
private val Ink = Color(0xff12292e)
private val Glass = Color(0x68203844)
private val White = Color.White
private val Round = FontFamily(Font(R.font.google_sans_flex_rounded_variable))
private val Scene.id get() = folder.ifEmpty { "alpine" }
private fun Int.timeLabel() = if (this == -1) "Auto" else String.format(Locale.ROOT,"%02d:%02d", this / 60, this % 60)
private enum class Panel { Library, Lighting }
private val LocalReady = compositionLocalOf { false }
private val LocalGlass = staticCompositionLocalOf<HazeState> { error("Missing background") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(0), androidx.activity.SystemBarStyle.dark(0))
        window.isNavigationBarContrastEnforced = false
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Frost, onPrimary = Ink, surface = Color(0xff15252b))) {
                WallpaperScreen(this)
            }
        }
    }
}

@Composable
private fun Label(text: String, size: Int, modifier: Modifier = Modifier, color: Color = White,
                  weight: FontWeight = FontWeight.Medium, spacing: Float = 0f) {
    Text(text, modifier, color, fontSize = size.sp, fontFamily = Round, fontWeight = weight,
        letterSpacing = spacing.sp, lineHeight = (size * 1.19).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Symbol(icon: Int, label: String? = null, size: Int = 22, tint: Color = White) =
    Icon(painterResource(icon), label, Modifier.size(size.dp), tint)

@Composable
private fun Lens(label: String, modifier: Modifier = Modifier, action: () -> Unit,
                 content: @Composable RowScope.() -> Unit) {
    val haze = LocalGlass.current
    Box(modifier.height(50.dp).widthIn(min = 50.dp).clip(CircleShape)
        .clickable(role = Role.Button, onClick = action).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        if (!LocalReady.current) Spacer(Modifier.matchParentSize().background(Glass))
        else GlassPane(haze, Glass, Modifier.matchParentSize(), 25.dp, 10.dp, smoothEdge = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
            content = content)
    }
}

@Composable
private fun Thumbnail(scene: Scene, cache: GalleryStills, modifier: Modifier, selected: Boolean, click: () -> Unit) {
    val here = SceneStore.of(LocalContext.current).has(scene)
    val image by produceState(cache[scene], scene, cache, here) { value = cache.load(scene) }
    val shape = RoundedCornerShape(17.dp)
    val title = stringResource(scene.title)
    Box(modifier.clip(shape).background(Color(0xff31434a))
        .clickable(role = Role.Button, onClick = click)
        .semantics { contentDescription = title; this.selected = selected }) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (!here) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color(0x900a1519), CircleShape)
            .padding(5.dp)) { Symbol(R.drawable.ic_download, "Download", 16) }
        if (selected) Spacer(Modifier.matchParentSize().border(3.dp, White, shape))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WallpaperScreen(activity: MainActivity) {
    val prefs = activity.choices
    val store = remember { SceneStore.of(activity) }
    var encoded by rememberSaveable { mutableStateOf(prefs.getString(DRAFT, null) ?: Viewpoint().encode()) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("stars", null).orEmpty().toSet()) }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var immersive by rememberSaveable { mutableStateOf(false) }
    val view = remember(encoded) { Viewpoint.read(encoded) }
    val scene = view.scene
    val available = store.has(scene)
    val names = remember { Scene.entries.associateWith { activity.getString(it.title) } }
    // Play's discovery work belongs off the first frame, even with hundreds of cities.
    var catalogReady by remember { mutableStateOf(false) }
    LaunchedEffect(store) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Scene.entries.forEach { store.has(it) }
        }
        catalogReady = true
    }
    val installed = if (catalogReady) Scene.entries.filter(store::has)
        else Scene.entries.filter { store.bundled(it) || it == scene && available }
    val current = installed.indexOf(scene)
    val cache = remember { GalleryStills(activity.applicationContext, Exposure.SUNSET, false) }
    val haze = rememberHazeState()
    var now by remember { mutableStateOf(LocalTime.now()) }
    val tilt = remember(view.motion) { SceneTilt(view.motion) }
    LaunchedEffect(tilt) { activity.repeatOnLifecycle(Lifecycle.State.RESUMED) { tilt.observe(activity) } }
    LaunchedEffect(Unit) {
        activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { now = LocalTime.now(); delay(60000L - System.currentTimeMillis() % 60000L) }
        }
    }
    fun change(next: Viewpoint) {
        encoded = next.encode()
        prefs.edit().putString(DRAFT, encoded).apply()
    }
    fun select(next: Scene) { change(view.copy(scene = next)) }
    fun step(delta: Int) { select(installed[Math.floorMod(current + delta, installed.size)]) }
    val launch = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            prefs.edit().putString(LIVE, encoded).apply()
            Toast.makeText(activity, "Wallpaper set", Toast.LENGTH_SHORT).show()
        }
    }
    fun apply() {
        prefs.edit().putString(DRAFT, encoded).apply()
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(activity, LandscapeService::class.java))
        try { launch.launch(intent) }
        catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(activity, "Open Live wallpapers in your phone settings to select Elsewhere.", Toast.LENGTH_LONG).show()
        }
    }
    BackHandler(immersive) { immersive = false }
    var drawn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos {}; withFrameNanos {}; drawn = true }
    CompositionLocalProvider(LocalGlass provides haze, LocalReady provides drawn) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
            val wide = maxWidth > maxHeight
            val compact = maxHeight < 510.dp
            val aspect = maxWidth / maxHeight
            val light = view.light(now)
            Box(Modifier.fillMaxSize().hazeSource(haze)
                .clickable(interactionSource = null, indication = null, onClickLabel = "Toggle controls") { immersive = !immersive }
                .pointerInput(scene) {
                    var distance = 0f
                    detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                        if (distance > 54.dp.toPx()) step(-1) else if (distance < -54.dp.toPx()) step(1)
                    }) { _, dx -> distance += dx }
                }) {
                Crossfade(scene, animationSpec = tween(460), label = "Landscape") { place ->
                    Hillside(place, light, wide, aspect, tilt, { SceneFraming(view.lens.toFloat()) },
                        live = place == scene, skyAlpha = 0f)
                }
            }
            AnimatedVisibility(!immersive, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    0f to Color(0x720b1924), .23f to Color.Transparent, .49f to Color.Transparent, 1f to Color(0xeb08161d)))) {
                    Row(Modifier.safeDrawingPadding().fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Label("Elsewhere", 26, Modifier.weight(1f), weight = FontWeight.Bold, spacing = -.9f)
                        Lens("Browse landscapes", action = { panel = Panel.Library }) {
                            Spacer(Modifier.width(2.dp))
                            Symbol(R.drawable.ic_grid_view, size = 20)
                            Label("Library", 16)
                            Spacer(Modifier.width(3.dp))
                        }
                    }
                    Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().widthIn(max = 560.dp)
                        .fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 17.dp)) {
                        val saved = scene.id in favorites
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Label(stringResource(scene.group.title).uppercase(), 12, color = Frost,
                                    weight = FontWeight.Bold, spacing = 2.2f)
                                AnimatedContent(scene, label = "Title") {
                                    val title = names.getValue(it)
                                    Label(title, when { title.length > 21 -> 23; title.length > 14 -> 30
                                        title.length > 10 || compact -> 36; else -> 46 }, spacing = -1.3f)
                                }
                            }
                            Lens(if (saved) "Remove favorite" else "Add favorite", action = {
                                favorites = if (saved) favorites - scene.id else favorites + scene.id
                                prefs.edit().putStringSet("stars", favorites).apply()
                            }) { Symbol(R.drawable.ic_favorite, tint = if (saved) Color(0xffffa589) else White) }
                        }
                        if (!compact) {
                            val list = rememberLazyListState((current - 2).coerceAtLeast(0))
                            LaunchedEffect(current) {
                                if (current >= 0) list.animateScrollToItem((current - 2).coerceAtLeast(0))
                            }
                            LazyRow(Modifier.fillMaxWidth(), list, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                items(installed, key = { it.name }) {
                                    Thumbnail(it, cache, Modifier.size(65.dp, 80.dp), it == scene) { select(it) }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Lens("Light and framing", Modifier.width(103.dp), { panel = Panel.Lighting }) {
                                Symbol(R.drawable.ic_schedule, size = 19)
                                Label(view.minute.timeLabel(), 15)
                            }
                            Lens(if (view.motion) "Pause motion" else "Enable motion", action = {
                                change(view.copy(motion = !view.motion))
                            }) { Symbol(if (view.motion) R.drawable.ic_motion_photos_on else R.drawable.ic_motion_photos_off) }
                            if (available) {
                                Button(::apply, Modifier.weight(1f).height(52.dp), contentPadding = PaddingValues(6.dp)) {
                                    Label("Set wallpaper", 16, color = Ink, weight = FontWeight.Bold)
                                }
                            } else {
                                Download(scene, store, Modifier.weight(1f).height(52.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    panel?.let { opened ->
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        fun close() { scope.launch { state.hide(); if (!state.isVisible) panel = null } }
        ModalBottomSheet(onDismissRequest = { panel = null }, sheetState = state, containerColor = Color(0xff17272d),
            contentColor = White, sheetMaxWidth = 800.dp, dragHandle = null) {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(if (opened == Panel.Library) "Library" else "Light & framing", 28, Modifier.weight(1f))
                    IconButton(::close) { Symbol(R.drawable.ic_close, "Close") }
                }
                if (opened == Panel.Library) {
                    Library(scene, names, favorites, cache) { select(it); close() }
                } else {
                    Lighting(view, ::change)
                }
            }
        }
    }
}

private fun normalized(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"), "").replace('ł', 'l').replace('ø', 'o')

@Composable
private fun Library(current: Scene, names: Map<Scene,String>, favorites: Set<String>,
                    cache: GalleryStills, select: (Scene) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val store = SceneStore.of(LocalContext.current)
    val groups = listOf("All", "On device", "Favorites") + SceneGroup.entries.map { stringResource(it.title) }
    val rows = Scene.entries.filter {
        when (tab) {
            0 -> true
            1 -> store.has(it)
            2 -> it.id in favorites
            else -> it.group.ordinal == tab - 3
        }
    }
    val filtered = remember(query, rows) {
        val needle = normalized(query.trim())
        rows.filter { normalized(names.getValue(it) + " " + it.id).contains(needle) }
            .sortedBy { normalized(names.getValue(it)) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).background(Color(0xff273a40), CircleShape)
        .padding(horizontal = 16.dp).height(50.dp), verticalAlignment = Alignment.CenterVertically) {
        Symbol(R.drawable.ic_search, size = 20)
        BasicTextField(query, { query = it }, Modifier.weight(1f).padding(horizontal = 10.dp)
            .semantics { contentDescription = "Search landscapes" }, singleLine = true,
            textStyle = TextStyle(color = White, fontFamily = Round, fontSize = 16.sp),
            cursorBrush = SolidColor(Frost), decorationBox = { field ->
                if (query.isEmpty()) Label("Search "+rows.size+" landscapes", 16, color = Color(0xffa9bcc3))
                field()
            })
        if (query.isNotEmpty()) IconButton({ query = "" }) { Symbol(R.drawable.ic_close, "Clear search", 18) }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
        items(groups.size) { i ->
            FilterChip(tab == i, { tab = i }, label = { Text(groups[i]) }, shape = CircleShape)
        }
    }
    val grid = rememberLazyGridState()
    LaunchedEffect(query, tab) { grid.scrollToItem(0) }
    if (filtered.isEmpty()) Label(if (tab == 2 && query.isBlank()) "Tap a heart to save a landscape." else "No matching landscapes",
        16, Modifier.padding(vertical = 36.dp))
    LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxWidth().heightIn(max = 530.dp), state = grid,
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        items(filtered, key = { it.name }) { place ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Thumbnail(place, cache, Modifier.fillMaxWidth().aspectRatio(.85f), place == current) { select(place) }
                Label(names.getValue(place), 14)
            }
        }
    }
}

@Composable
private fun Lighting(view: Viewpoint, update: (Viewpoint) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("Follow phone time", 17, Modifier.weight(1f))
            Switch(view.minute == -1, { update(view.copy(minute = if (it) -1 else 1050)) })
        }
        AnimatedVisibility(view.minute != -1) {
            Column {
                Label(view.minute.timeLabel(), 34, color = Frost)
                Slider(view.minute.toFloat().coerceAtLeast(0f),
                    { update(view.copy(minute = (it/5f).roundToInt() * 5)) }, valueRange = 0f..1435f)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for ((phase, time) in listOf("Dawn" to 390, "Day" to 750, "Sunset" to 1050, "Night" to 1260))
                        TextButton({ update(view.copy(minute = time)) }, contentPadding = PaddingValues(4.dp)) { Label(phase, 15) }
                }
            }
        }
        HorizontalDivider(color = White.copy(alpha = .16f))
        Label("Framing", 17)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Wide", "Standard", "Close").forEachIndexed { i, name ->
                FilterChip(view.lens == i, { update(view.copy(lens = i)) }, label = { Text(name) }, shape = CircleShape)
            }
        }
    }
}

@Composable
private fun Download(scene: Scene, store: SceneStore, modifier: Modifier) {
    val delivery = store.delivery(scene)
    val ctx = LocalContext.current
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { store.ask(scene) }
    LaunchedEffect(scene) { store.ask(scene) }
    val caption = when (delivery) {
        is Delivery.Coming -> if (delivery.held) "Continue" else "Cancel · "+(delivery.share * 100).toInt()+"%"
        is Delivery.Offered -> if (delivery.problem != null) "Retry download" else if (delivery.bytes == 0L) "Checking…" else
            "Get · "+(delivery.bytes / 1e6).roundToInt()+" MB"
        else -> "Ready"
    }
    LaunchedEffect(delivery) {
        (delivery as? Delivery.Offered)?.problem?.let { Toast.makeText(ctx,deliveryProblem(it),Toast.LENGTH_LONG).show() }
    }
    var question by remember(scene) { mutableStateOf(false) }
    if (question) AlertDialog(
        onDismissRequest = { question = false },
        title = { Text("Download " + stringResource(scene.title) + "?") },
        text = { Text("Get the full landscape " + (if (store.direct) "from the public Diorama repository on GitHub. " else "with its city pack from Google Play. ") + "It takes " +
            String.format(Locale.ROOT, "%.1f MB", delivery.bytes / 1e6) + " and stays available offline.") },
        confirmButton = { TextButton({ question = false; store.fetch(scene) }) { Text("Download") } },
        dismissButton = { TextButton({ question = false }) { Text("Cancel") } }
    )
    Button(onClick = {
        when (delivery) {
            is Delivery.Coming -> if (delivery.held) store.confirm(scene, confirm) else store.cancel(scene)
            is Delivery.Offered -> if (delivery.bytes > 0) question = true else store.ask(scene)
            else -> Unit
        }
    }, modifier = modifier, contentPadding = PaddingValues(4.dp)) { Label(caption, 15, color = Ink) }
}
