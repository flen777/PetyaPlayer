package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.MainActivity
import com.example.R
import com.example.player.PlaybackService
import com.example.theme.VisualizerPreset
import java.io.File
import kotlin.math.PI
import kotlin.math.exp

/**
 * Компактный виджет PetyaPlayer (4×1) для рабочего стола.
 */
class PetyaPlayerCompactWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        WidgetUpdater.invalidateWidgetIdsCache()
        WidgetUpdater.updateCompact(context, appWidgetManager, appWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        WidgetUpdater.invalidateWidgetIdsCache()
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.invalidateWidgetIdsCache()
    }

    override fun onDisabled(context: Context) {
        WidgetUpdater.invalidateWidgetIdsCache()
    }
}

/**
 * Расширенный виджет PetyaPlayer (4×2) для рабочего стола.
 */
class PetyaPlayerLargeWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        WidgetUpdater.invalidateWidgetIdsCache()
        WidgetUpdater.updateLarge(context, appWidgetManager, appWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        WidgetUpdater.invalidateWidgetIdsCache()
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.invalidateWidgetIdsCache()
    }

    override fun onDisabled(context: Context) {
        WidgetUpdater.invalidateWidgetIdsCache()
    }
}

/**
 * Обновляет оба виджета PetyaPlayer по последнему состоянию из SharedPreferences
 * (чистый Android `RemoteViews` + лёгкий плавный `Canvas`-рендер ~15–16 FPS).
 */
object WidgetUpdater {
    private const val PREFS_NAME = "petyaplayer_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_PLAYING = "is_playing"
    private const val KEY_ART_URI = "art_uri"
    private const val KEY_ACCENT = "accent_argb"
    private const val KEY_PRESET = "visualizer_preset"
    private const val DEFAULT_ACCENT = 0xFFFF3B30.toInt()
    private const val WIDGET_IDS_CACHE_MS = 1800L

    // Оптимизированные размеры растров: < 100 КБ на кадр для плавного ~16 FPS через Binder IPC
    private const val COMPACT_DOT_W = 224
    private const val COMPACT_DOT_H = 58
    private const val COMPACT_CORNER_PX = 18f
    private const val COMPACT_BAR_W = 144
    private const val COMPACT_BAR_H = 12
    private const val COMPACT_BAR_COUNT = 20

    private const val LARGE_DOT_W = 224
    private const val LARGE_DOT_H = 106
    private const val LARGE_CORNER_PX = 18f
    private const val LARGE_BAR_W = 176
    private const val LARGE_BAR_H = 14
    private const val LARGE_BAR_COUNT = 26

    @Volatile
    private var animPhase: Float = 0f

    @Volatile
    private var lastFrameNanos: Long = 0L

    @Volatile
    private var smoothEnergy: Float = 0f

    @Volatile
    private var smoothBeat: Float = 0f

    @Volatile
    private var cachedSnapshot: WidgetSnapshot? = null

    @Volatile
    private var cachedCompactIds: IntArray = IntArray(0)

    @Volatile
    private var cachedLargeIds: IntArray = IntArray(0)

    @Volatile
    private var lastIdsFetchMs: Long = 0L

    @Volatile
    private var cachedArtUri: String? = null

    @Volatile
    private var cachedCompactArt: Bitmap? = null

    @Volatile
    private var cachedLargeArt: Bitmap? = null

    data class WidgetSnapshot(
        val title: String,
        val artist: String,
        val isPlaying: Boolean,
        val artworkUri: String?,
        val accentArgb: Int,
        val preset: VisualizerPreset
    )

    fun invalidateWidgetIdsCache() {
        lastIdsFetchMs = 0L
    }

    private fun refreshWidgetIdsIfNeeded(manager: AppWidgetManager, context: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && lastIdsFetchMs != 0L && (now - lastIdsFetchMs) < WIDGET_IDS_CACHE_MS) return
        cachedCompactIds = manager.getAppWidgetIds(ComponentName(context, PetyaPlayerCompactWidget::class.java))
        cachedLargeIds = manager.getAppWidgetIds(ComponentName(context, PetyaPlayerLargeWidget::class.java))
        lastIdsFetchMs = now
    }

    fun hasAnyWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        refreshWidgetIdsIfNeeded(manager, context)
        return cachedCompactIds.isNotEmpty() || cachedLargeIds.isNotEmpty()
    }

    fun saveAndRefresh(
        context: Context,
        title: String? = null,
        artist: String? = null,
        isPlaying: Boolean? = null,
        artworkUri: String? = null,
        accentArgb: Int? = null,
        visualizerPreset: VisualizerPreset? = null
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (title != null) editor.putString(KEY_TITLE, title)
        if (artist != null) editor.putString(KEY_ARTIST, artist)
        if (isPlaying != null) editor.putBoolean(KEY_PLAYING, isPlaying)
        if (artworkUri != null) editor.putString(KEY_ART_URI, artworkUri)
        if (accentArgb != null) editor.putInt(KEY_ACCENT, accentArgb)
        if (visualizerPreset != null) editor.putString(KEY_PRESET, visualizerPreset.name)
        editor.apply()

        val current = cachedSnapshot ?: readSnapshotFromPrefs(context)
        cachedSnapshot = current.copy(
            title = title ?: current.title,
            artist = artist ?: current.artist,
            isPlaying = isPlaying ?: current.isPlaying,
            artworkUri = artworkUri ?: current.artworkUri,
            accentArgb = accentArgb ?: current.accentArgb,
            preset = visualizerPreset ?: current.preset
        )
        if (isPlaying == false) {
            lastFrameNanos = 0L
            smoothEnergy = 0f
            smoothBeat = 0f
        }
        refreshAll(context)
    }

    fun clearTrackAndRefresh(context: Context) {
        cachedArtUri = null
        cachedCompactArt = null
        cachedLargeArt = null
        lastFrameNanos = 0L
        smoothEnergy = 0f
        smoothBeat = 0f
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_TITLE)
            .remove(KEY_ARTIST)
            .putBoolean(KEY_PLAYING, false)
            .remove(KEY_ART_URI)
            .apply()
        val current = cachedSnapshot ?: readSnapshotFromPrefs(context)
        cachedSnapshot = current.copy(title = "", artist = "", isPlaying = false, artworkUri = null)
        refreshAll(context)
    }

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        refreshWidgetIdsIfNeeded(manager, context, force = true)
        if (cachedCompactIds.isNotEmpty()) updateCompact(context, manager, cachedCompactIds)
        if (cachedLargeIds.isNotEmpty()) updateLarge(context, manager, cachedLargeIds)
    }

    /**
     * Быстрое частичное обновление только анимационных слоёв (точки слева + полоска бита)
     * с плавным dt-сглаживанием. Безопасно вызывать на фоновом потоке (`Dispatchers.Default`).
     */
    fun updatePulseFrame(
        context: Context,
        energy: Float,
        beatImpulse: Float
    ) {
        val manager = AppWidgetManager.getInstance(context)
        refreshWidgetIdsIfNeeded(manager, context)
        val compactIds = cachedCompactIds
        val largeIds = cachedLargeIds
        if (compactIds.isEmpty() && largeIds.isEmpty()) return

        val snap = getSnapshot(context)
        if (!snap.isPlaying) return

        val nowNanos = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) {
            0.06f
        } else {
            ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.016f, 0.12f)
        }
        lastFrameNanos = nowNanos

        // Быстрая атака на битах и плавный спад между ударами
        val targetE = energy.coerceIn(0f, 1f)
        val targetB = beatImpulse.coerceIn(0f, 1f)
        smoothEnergy = if (targetE > smoothEnergy) {
            smoothEnergy + (targetE - smoothEnergy) * 0.65f
        } else {
            smoothEnergy * exp(-dt * 5.2f) + targetE * (1f - exp(-dt * 5.2f))
        }.coerceIn(0f, 1f)

        smoothBeat = if (targetB > smoothBeat) {
            targetB
        } else {
            smoothBeat * exp(-dt * 7.5f)
        }.coerceIn(0f, 1f)

        animPhase = (animPhase + dt * (2.6f + smoothEnergy * 3.8f)) % (2.0 * PI).toFloat()

        if (compactIds.isNotEmpty()) {
            val partial = RemoteViews(context.packageName, R.layout.widget_player_compact)
            partial.setImageViewBitmap(
                R.id.widget_dot_bg,
                WidgetVisualRenderer.renderLeftDotMatrix(
                    width = COMPACT_DOT_W,
                    height = COMPACT_DOT_H,
                    cornerRadiusPx = COMPACT_CORNER_PX,
                    accentArgb = snap.accentArgb,
                    isPlaying = true,
                    energy = smoothEnergy,
                    beatImpulse = smoothBeat,
                    phase = animPhase,
                    preset = snap.preset
                )
            )
            partial.setImageViewBitmap(
                R.id.widget_beat_bar,
                WidgetVisualRenderer.renderBeatBar(
                    width = COMPACT_BAR_W,
                    height = COMPACT_BAR_H,
                    accentArgb = snap.accentArgb,
                    isPlaying = true,
                    energy = smoothEnergy,
                    beatImpulse = smoothBeat,
                    phase = animPhase,
                    barCount = COMPACT_BAR_COUNT
                )
            )
            manager.partiallyUpdateAppWidget(compactIds, partial)
        }

        if (largeIds.isNotEmpty()) {
            val partial = RemoteViews(context.packageName, R.layout.widget_player_large)
            partial.setImageViewBitmap(
                R.id.widget_dot_bg,
                WidgetVisualRenderer.renderLeftDotMatrix(
                    width = LARGE_DOT_W,
                    height = LARGE_DOT_H,
                    cornerRadiusPx = LARGE_CORNER_PX,
                    accentArgb = snap.accentArgb,
                    isPlaying = true,
                    energy = smoothEnergy,
                    beatImpulse = smoothBeat,
                    phase = animPhase,
                    preset = snap.preset
                )
            )
            partial.setImageViewBitmap(
                R.id.widget_beat_bar,
                WidgetVisualRenderer.renderBeatBar(
                    width = LARGE_BAR_W,
                    height = LARGE_BAR_H,
                    accentArgb = snap.accentArgb,
                    isPlaying = true,
                    energy = smoothEnergy,
                    beatImpulse = smoothBeat,
                    phase = animPhase,
                    barCount = LARGE_BAR_COUNT
                )
            )
            manager.partiallyUpdateAppWidget(largeIds, partial)
        }
    }

    fun updateCompact(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val snap = getSnapshot(context)
        val artBitmap = getCachedArtwork(context, snap.artworkUri, compact = true)
        val dotBitmap = WidgetVisualRenderer.renderLeftDotMatrix(
            width = COMPACT_DOT_W,
            height = COMPACT_DOT_H,
            cornerRadiusPx = COMPACT_CORNER_PX,
            accentArgb = snap.accentArgb,
            isPlaying = snap.isPlaying,
            energy = if (snap.isPlaying) smoothEnergy.coerceAtLeast(0.35f) else 0f,
            beatImpulse = if (snap.isPlaying) smoothBeat else 0f,
            phase = animPhase,
            preset = snap.preset
        )
        val beatBarBitmap = WidgetVisualRenderer.renderBeatBar(
            width = COMPACT_BAR_W,
            height = COMPACT_BAR_H,
            accentArgb = snap.accentArgb,
            isPlaying = snap.isPlaying,
            energy = if (snap.isPlaying) smoothEnergy.coerceAtLeast(0.35f) else 0f,
            beatImpulse = if (snap.isPlaying) smoothBeat else 0f,
            phase = animPhase,
            barCount = COMPACT_BAR_COUNT
        )
        widgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_player_compact)
            bindCommon(context, views, snap, artBitmap, dotBitmap, beatBarBitmap, isLarge = false)
            manager.updateAppWidget(id, views)
        }
    }

    fun updateLarge(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val snap = getSnapshot(context)
        val artBitmap = getCachedArtwork(context, snap.artworkUri, compact = false)
        val dotBitmap = WidgetVisualRenderer.renderLeftDotMatrix(
            width = LARGE_DOT_W,
            height = LARGE_DOT_H,
            cornerRadiusPx = LARGE_CORNER_PX,
            accentArgb = snap.accentArgb,
            isPlaying = snap.isPlaying,
            energy = if (snap.isPlaying) smoothEnergy.coerceAtLeast(0.35f) else 0f,
            beatImpulse = if (snap.isPlaying) smoothBeat else 0f,
            phase = animPhase,
            preset = snap.preset
        )
        val beatBarBitmap = WidgetVisualRenderer.renderBeatBar(
            width = LARGE_BAR_W,
            height = LARGE_BAR_H,
            accentArgb = snap.accentArgb,
            isPlaying = snap.isPlaying,
            energy = if (snap.isPlaying) smoothEnergy.coerceAtLeast(0.35f) else 0f,
            beatImpulse = if (snap.isPlaying) smoothBeat else 0f,
            phase = animPhase,
            barCount = LARGE_BAR_COUNT
        )
        widgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_player_large)
            bindCommon(context, views, snap, artBitmap, dotBitmap, beatBarBitmap, isLarge = true)
            val statusText = if (snap.isPlaying) "PETYAPLAYER // PLAYING" else "PETYAPLAYER // STANDBY"
            views.setTextViewText(R.id.widget_status, statusText)
            views.setTextColor(R.id.widget_status, snap.accentArgb)
            manager.updateAppWidget(id, views)
        }
    }

    private fun bindCommon(
        context: Context,
        views: RemoteViews,
        snap: WidgetSnapshot,
        artBitmap: Bitmap?,
        dotBitmap: Bitmap,
        beatBarBitmap: Bitmap,
        isLarge: Boolean
    ) {
        val displayTitle = snap.title.ifBlank { "PetyaPlayer" }
        val displayArtist = snap.artist.ifBlank { "Нажмите, чтобы открыть" }
        views.setTextViewText(R.id.widget_title, displayTitle)
        views.setTextViewText(R.id.widget_artist, displayArtist)
        views.setImageViewBitmap(R.id.widget_dot_bg, dotBitmap)
        views.setImageViewBitmap(R.id.widget_beat_bar, beatBarBitmap)

        if (artBitmap != null) {
            views.setImageViewBitmap(R.id.widget_art, artBitmap)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_widget_disc)
        }

        views.setInt(R.id.widget_play_bg, "setColorFilter", snap.accentArgb)
        val iconTint = if (ColorUtils.calculateLuminance(snap.accentArgb) > 0.52) {
            0xFF0A0A0A.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }

        val density = context.resources.displayMetrics.density
        if (snap.isPlaying) {
            views.setImageViewResource(R.id.widget_play_pause_btn, R.drawable.ic_widget_pause)
            val padPx = ((if (isLarge) 12f else 10f) * density).toInt()
            views.setViewPadding(R.id.widget_play_pause_btn, padPx, padPx, padPx, padPx)
        } else {
            views.setImageViewResource(R.id.widget_play_pause_btn, R.drawable.ic_widget_app_play)
            val padPx = ((if (isLarge) 6f else 5f) * density).toInt()
            views.setViewPadding(R.id.widget_play_pause_btn, padPx, padPx, padPx, padPx)
        }
        views.setInt(R.id.widget_play_pause_btn, "setColorFilter", iconTint)

        val openAppIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_art, openAppIntent)

        if (snap.title.isBlank()) {
            views.setOnClickPendingIntent(R.id.widget_play_pause_btn, openAppIntent)
            views.setOnClickPendingIntent(R.id.widget_next_btn, openAppIntent)
            views.setOnClickPendingIntent(R.id.widget_prev_btn, openAppIntent)
        } else {
            views.setOnClickPendingIntent(
                R.id.widget_play_pause_btn,
                controlPendingIntent(context, PlaybackService.ACTION_WIDGET_PLAY_PAUSE, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next_btn,
                controlPendingIntent(context, PlaybackService.ACTION_WIDGET_NEXT, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_prev_btn,
                controlPendingIntent(context, PlaybackService.ACTION_WIDGET_PREV, 103)
            )
        }
    }

    private fun controlPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WidgetControlReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun getSnapshot(context: Context): WidgetSnapshot {
        return cachedSnapshot ?: readSnapshotFromPrefs(context).also { cachedSnapshot = it }
    }

    private fun readSnapshotFromPrefs(context: Context): WidgetSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawPreset = prefs.getString(KEY_PRESET, VisualizerPreset.CORNER_WAVE.name)
        val preset = runCatching { VisualizerPreset.valueOf(rawPreset.orEmpty()) }
            .getOrDefault(VisualizerPreset.CORNER_WAVE)
        return WidgetSnapshot(
            title = prefs.getString(KEY_TITLE, "").orEmpty(),
            artist = prefs.getString(KEY_ARTIST, "").orEmpty(),
            isPlaying = prefs.getBoolean(KEY_PLAYING, false),
            artworkUri = prefs.getString(KEY_ART_URI, null),
            accentArgb = prefs.getInt(KEY_ACCENT, DEFAULT_ACCENT),
            preset = preset
        )
    }

    private fun getCachedArtwork(context: Context, rawUri: String?, compact: Boolean): Bitmap? {
        if (rawUri.isNullOrBlank()) {
            cachedArtUri = null
            cachedCompactArt = null
            cachedLargeArt = null
            return null
        }
        if (rawUri != cachedArtUri) {
            cachedArtUri = rawUri
            cachedCompactArt = loadSmallArtwork(context, rawUri, 128)
            cachedLargeArt = loadSmallArtwork(context, rawUri, 256)
        }
        return if (compact) cachedCompactArt else cachedLargeArt
    }

    private fun loadSmallArtwork(context: Context, rawUri: String?, maxPx: Int): Bitmap? {
        if (rawUri.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(rawUri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val bytes = when (uri.scheme) {
                "file" -> uri.path?.let { File(it) }?.takeIf { it.exists() }?.readBytes()
                "content" -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                else -> null
            } ?: return null

            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxPx * 2 || bounds.outHeight / sample > maxPx * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }
}

/**
 * Принимает нажатия кнопок виджета и пересылает их в PlaybackService.
 */
class WidgetControlReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val serviceIntent = Intent(context, PlaybackService::class.java).setAction(action)
        runCatching {
            context.startService(serviceIntent)
        }.onFailure {
            runCatching {
                ContextCompat.startForegroundService(context, serviceIntent)
            }
        }
    }
}
