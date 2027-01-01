package io.github.simonhalvdansson.elsewhere

import android.animation.ValueAnimator
import android.app.WallpaperColors
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.compose.ui.geometry.Offset
import androidx.core.content.edit
import io.github.simonhalvdansson.diorama.*
import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import java.time.LocalTime

internal const val DRAFT = "preview"
internal const val LIVE = "active"

internal data class Viewpoint(
    val scene: Scene = Scene.AMSTERDAM,
    val minute: Int = 1050,
    val motion: Boolean = true,
    val lens: Int = 1,
) {
    fun encode() = listOf(scene.name, minute, motion, lens).joinToString("/")
    fun light(now: LocalTime) = HillsideLight.fixed(if (minute == -1) now.hour * 60 + now.minute else minute)

    companion object {
        fun read(text: String?): Viewpoint {
            val fields = text?.split('/') ?: return Viewpoint()
            if (fields.size != 4) return Viewpoint()
            return Viewpoint(
                Scene.entries.firstOrNull { it.name == fields[0] } ?: Scene.AMSTERDAM,
                fields[1].toIntOrNull()?.takeIf { it in -1..1439 } ?: 1050,
                fields[2].toBooleanStrictOrNull() ?: true,
                fields[3].toIntOrNull()?.takeIf { it in 0..2 } ?: 1,
            )
        }
    }
}

internal val Context.choices get() = getSharedPreferences("landscapes", Context.MODE_PRIVATE)

class LandscapeService : WallpaperService() {
    override fun onCreateEngine(): Engine = Landscape()

    private inner class Landscape : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val tick = Handler(Looper.getMainLooper())
        private val clock = Runnable { render() }
        private var width = 0
        private var height = 0
        private var pan = -1f
        private var active = false
        private var view = Viewpoint()
        private var window: SceneSurface? = null
        private var model = true
        private var failed = false
        private val key get() = if (isPreview) DRAFT else LIVE

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setOffsetNotificationsEnabled(true)
            choices.registerOnSharedPreferenceChangeListener(this)
            readView()
        }

        private fun readView() {
            val next = Viewpoint.read(choices.getString(key, null))
            view = if (SceneStore.of(this@LandscapeService).has(next.scene)) next
                else next.copy(scene = Scene.AMSTERDAM)
        }

        override fun onSharedPreferenceChanged(prefs: SharedPreferences, changed: String?) {
            if (changed != key) return
            val previous = view
            readView()
            if (previous.scene != view.scene) release()
            render()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            if ((width > height) != (w > h)) release()
            width = w
            height = h
            render(prewarm = true)
        }

        @androidx.annotation.RequiresApi(36)
        override fun onApplyWallpaper(which: Int): android.app.wallpaper.WallpaperDescription? {
            if (isPreview) choices.edit { putString(LIVE, view.encode()) }
            return super.onApplyWallpaper(which)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            active = visible
            if (visible) {
                val previous = view
                readView()
                if (previous.scene != view.scene) release()
            }
            render()
        }

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xStep: Float, yStep: Float, x: Int, y: Int) {
            pan = if (xStep > 0f) xOffset.coerceIn(0f, 1f) * 2f - 1f else -1f
            render()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = render()
        override fun onComputeColors() = WallpaperColors(Color.valueOf(0xff263b48.toInt()), null, null)

        private fun render(prewarm: Boolean = false) {
            tick.removeCallbacks(clock)
            if (width <= 0 || height <= 0 || failed || !surfaceHolder.surface.isValid) return
            val wide = width > height
            val place = view.scene
            if (window == null && (active || prewarm)) {
                window = SceneSurface(this@LandscapeService, surfaceHolder.surface, place, wide, model) {
                    if (window === it) {
                        it.detach()
                        window = null
                        failed = !model
                        model = false
                        render()
                    }
                }
            }
            val light = view.light(LocalTime.now())
            val moving = view.motion && ValueAnimator.areAnimatorsEnabled() &&
                getSystemService(PowerManager::class.java)?.isPowerSaveMode != true
            val angle = if (moving) pan else -1f
            val viewport = SceneViewport(place, wide, width.toFloat() / height)
            val frame = SceneFraming(lens = view.lens.toFloat())
            val crop = if (model) frame.crop(viewport, angle, 1f)
                else SceneCrop(Offset(frame.horizontalBias(viewport), frame.verticalBias(viewport)))
            window?.update(light, angle, crop, Offset.Zero, width, height, active || prewarm, moving && active)
            if (active) tick.postDelayed(clock, 60000L - System.currentTimeMillis() % 60000L)
        }

        private fun release() {
            tick.removeCallbacks(clock)
            window?.detach()
            window = null
            model = true
            failed = false
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            width = 0
            height = 0
            release()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            choices.unregisterOnSharedPreferenceChangeListener(this)
            release()
            super.onDestroy()
        }
    }
}
