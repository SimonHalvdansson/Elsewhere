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
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import dev.chrisbanes.haze.*
import io.github.simonhalvdansson.diorama.*
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOn

internal enum class Panel { Library, Lighting, Download }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(0), androidx.activity.SystemBarStyle.dark(0))
        window.isNavigationBarContrastEnforced = false
        lifecycleScope.launch { Covers.prepare(applicationContext) }
        setContent { WallpaperScreen(this) }
    }
}

@Composable
private fun WallpaperScreen(activity: MainActivity) {
    val prefs = activity.choices
    val app = activity.applicationContext
    val store = remember { SceneStore.of(app) }
    var encoded by rememberSaveable { mutableStateOf(prefs.getString(DRAFT, null) ?: Viewpoint().encode()) }
    val view = remember(encoded) { Viewpoint.read(encoded) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("stars", null).orEmpty().toSet()) }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var immersive by rememberSaveable { mutableStateOf(false) }
    val names = remember { Scene.entries.associateWith { activity.getString(it.title) } }
    val sorted = remember(names) { Scene.entries.sortedBy { normalized(names.getValue(it)) } }
    val tilt = remember(view.motion) { SceneTilt(view.motion) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    val light = remember(view.minute, now) { view.light(now) }
    val night = light.darkSky
    val haze = rememberHazeState()
    var ready by remember { mutableStateOf(false) }
    var installed by remember { mutableStateOf(Scene.entries.filter { it == view.scene || store.bundled(it) }) }
    var fold by remember { mutableStateOf<FoldingFeature?>(null) }
    LaunchedEffect(tilt) { activity.repeatOnLifecycle(Lifecycle.State.RESUMED) { tilt.observe(activity) } }
    LaunchedEffect(Unit) {
        launch {
            withFrameNanos {}; withFrameNanos {}
            ready = true
        }
        launch {
            snapshotFlow { Scene.entries.filter(store::has) }
                .flowOn(Dispatchers.IO).collect { installed = it }
        }
        activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
                    fold = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { it.isSeparating }
                }
            }
            while (true) {
                now = LocalTime.now()
                delay(60000L - System.currentTimeMillis() % 60000L)
            }
        }
    }

    fun change(next: Viewpoint) {
        val value = next.encode()
        if (encoded != value) {
            encoded = value
            prefs.edit { putString(DRAFT, value) }
        }
    }

    // Pin a library preview into the reel until another pick. It is a real page
    // even before a download, so "previous" never starts at index -1.
    var pick by rememberSaveable { mutableStateOf(view.scene) }
    val reel = remember(installed, pick) { Reel(installed, pick) }
    val pager = remember(reel) {
        PagerState(reel.start(view.scene)) { reel.size }
    }
    val scene = reel[pager.currentPage]
    val settled = reel[pager.settledPage]
    LaunchedEffect(settled) { change(view.copy(scene = settled)) }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            prefs.edit { putString(LIVE, encoded) }
            Toast.makeText(activity, "Wallpaper set", Toast.LENGTH_SHORT).show()
        }
    }
    fun applyWallpaper() {
        if (pager.isScrollInProgress || !store.has(scene)) return
        change(view.copy(scene = scene))
        prefs.edit { putString(DRAFT, encoded) }
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(activity, LandscapeService::class.java))
        try { chooser.launch(intent) }
        catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(activity, "Open Live wallpapers in your phone settings to select Elsewhere.", Toast.LENGTH_LONG).show()
        }
    }

    val back = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(back, isBackEnabled = panel != null) { panel = null }
    val gesture = (back.transitionState as? NavigationEventTransitionState.InProgress)?.latestEvent
    var presented by remember { mutableStateOf(panel) }
    if (panel != null) SideEffect { presented = panel }
    val progress by animateFloatAsState(
        if (panel == null) 0f else 1f - (gesture?.progress ?: 0f) * .85f,
        when {
            gesture != null && panel != null -> snap()
            panel == null -> tween(245, easing = FastOutSlowInEasing)
            else -> tween(365, easing = LinearOutSlowInEasing)
        }, label = "Sheet expansion",
    )
    BackHandler(immersive) { immersive = false }
    val ink by animateColorAsState(if (night) White else Ink, tween(280))
    val palette = remember(night) {
        if (night) darkColorScheme(primary = Color(0xffc0d2ff), onPrimary = Color(0xff102d60), surface = Ink)
        else lightColorScheme(primary = Accent, onPrimary = Color.White, surface = White)
    }
    SideEffect {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.isAppearanceLightStatusBars = !night
        bars.isAppearanceLightNavigationBars = false
    }
    MaterialTheme(colorScheme = palette) {
        CompositionLocalProvider(LocalGlass provides haze, LocalNight provides night,
            LocalContentColor provides ink, LocalReady provides ready) {
            BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
                val outerWidth = maxWidth
                val ratio = maxWidth / maxHeight
                val wide = ratio > 1f
                val stills = remember(app, light.nearest, wide) { GalleryStills(app, light.nearest, wide) }
                var pending by remember { mutableStateOf<Scene?>(null) }
                LaunchedEffect(pending, panel, stills) {
                    val next = pending ?: return@LaunchedEffect
                    if (panel == Panel.Library) {
                        // Start the reveal with the correct exposure already available.
                        stills.load(next)
                        ensureActive()
                        change(view.copy(scene = next))
                        if (next == pick) pager.requestScrollToPage(reel.start(next))
                        else pick = next
                        panel = null
                    }
                    pending = null
                }
                Box(Modifier.fillMaxSize().hazeSource(haze)) {
                    LandscapePages(reel, pager, view, light, tilt, wide, ratio, stills,
                        panel == null && progress == 0f) { immersive = !immersive }
                }
                val edge by animateColorAsState(if (night) Ink else White, tween(280))
                // Feather the contrast layer past both bars, without a seam at the inset.
                Spacer(Modifier.fillMaxWidth().height(144.dp)
                    .background(Brush.verticalGradient(listOf(edge.copy(.52f), Color.Transparent))))
                Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(68.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x52051325)))))
                AnimatedVisibility(!immersive && Covers.ready, enter = fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 52 },
                    exit = fadeOut(tween(185)) + slideOutVertically(tween(205)) { it / 52 }) {
                    val chrome = if (presented == Panel.Download) 1f else (1f - progress * 1.7f).coerceAtLeast(0f)
                    if (chrome > 0f) Box(Modifier.fillMaxSize().graphicsLayer {
                        alpha = chrome
                        scaleX = if (presented == Panel.Download) 1f else 1f - progress * .045f
                        scaleY = scaleX
                    }.then(if (panel != null) Modifier.clearAndSetSemantics {} else Modifier)) {
                        Spacer(Modifier.fillMaxSize().background(Brush.verticalGradient(
                            0f to edge.copy(.12f), .26f to Color.Transparent,
                            .46f to Color.Transparent, 1f to Color(0xbf060d20))))
                        BoxWithConstraints(Modifier.fillMaxSize()
                            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                            .padding(horizontal = if (outerWidth >= 700.dp) 28.dp else 16.dp, vertical = 12.dp)) {
                            val titleRoom = maxHeight > 277.dp
                            val split = maxWidth >= 585.dp || (fold?.orientation == FoldingFeature.Orientation.VERTICAL && maxWidth >= 545.dp)
                            val compact = maxHeight < 470.dp || fold?.orientation == FoldingFeature.Orientation.HORIZONTAL
                            val middle = with(LocalDensity.current) {
                                fold?.takeIf { it.orientation == FoldingFeature.Orientation.VERTICAL }?.bounds?.width()?.toDp()
                            } ?: 0.dp
                            Header { panel = Panel.Library }
                            val heading = @Composable {
                                val saved = scene.id in favorites
                                Title(scene, saved, compact) {
                                    favorites = if (saved) favorites - scene.id else favorites + scene.id
                                    prefs.edit { putStringSet("stars", favorites) }
                                }
                            }
                            val dock = @Composable {
                                Dock(reel, pager, scene, view, store, compact, { panel = Panel.Lighting },
                                    { change(view.copy(motion = !view.motion)) }, ::applyWallpaper, { panel = Panel.Download })
                            }
                            if (split) {
                                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(36.dp + middle)) {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.BottomStart) {
                                        Box(Modifier.widthIn(max = 438.dp).padding(bottom = 6.dp)) { heading() }
                                    }
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.BottomEnd) {
                                        Box(Modifier.widthIn(max = 452.dp)) { dock() }
                                    }
                                }
                            } else {
                                Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 470.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    if (titleRoom) Box(Modifier.padding(horizontal = 6.dp)) { heading() }
                                    dock()
                                }
                            }
                        }
                    }
                }
                val sheet = presented
                if (sheet != null && (progress > 0f || panel != null)) {
                    if (sheet == Panel.Download) {
                        DownloadDialog(scene, store, progress, { panel = null }) {
                            if (panel == Panel.Download) {
                                panel = null
                                store.fetch(scene)
                            }
                        }
                    } else Sheet(sheet, progress, fold, { panel = null }, view, ::change, scene, names, sorted, favorites) { next ->
                        pending = next
                    }
                }
            }
        }
    }
}

@Composable
internal fun Download(scene: Scene, store: SceneStore, modifier: Modifier, ask: () -> Unit) {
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
    Button(onClick = {
        when (delivery) {
            is Delivery.Coming -> if (delivery.held) store.confirm(scene, confirm) else store.cancel(scene)
            is Delivery.Offered -> if (delivery.bytes > 0) ask() else store.ask(scene)
            else -> Unit
        }
    }, modifier = modifier, contentPadding = PaddingValues(5.dp)) {
        if (delivery is Delivery.Offered && delivery.bytes > 0) {
            Symbol(R.drawable.ic_download, size = 18)
            Spacer(Modifier.width(4.dp))
        }
        Label(caption, 15, minSize = 11, lines = 2, weight = 560)
    }
}
