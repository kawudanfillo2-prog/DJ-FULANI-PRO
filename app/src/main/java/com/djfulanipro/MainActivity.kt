@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.djfulanipro

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.database.Cursor
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

class MainActivity : Activity() {

    private data class DeckUi(
        val player: ExoPlayer,
        val videoView: PlayerView,
        val title: TextView,
        val status: TextView,
        val bpmButton: Button,
        val masterButton: Button,
        val playButton: Button,
        val seek: SeekBar,
        val waveform: WaveformView,
        val turntable: TurntableView,
        var waveformData: FloatArray = FloatArray(160) { 0f },
        var mediaUri: Uri? = null,
        var audioMode: Boolean = false,
        var decoder: PcmDeckDecoder? = null,
        var audioPlaying: Boolean = false,
        var durationMs: Long = 0L,
        var eqLow: Float = 1f,
        var eqMid: Float = 1f,
        var eqHigh: Float = 1f,
        var analysisToken: Int = 0,
        var loaded: Boolean = false,
        var dragging: Boolean = false,
        var gain: Float = 0.82f,
        var bpm: Float = 0f,
        var pitchPercent: Float = 0f,
        var beatZeroMs: Long = 0L,
        var cueMs: Long = 0L,
        var hotCues: LongArray = LongArray(4) { -1L },
        var loopStartMs: Long = 0L,
        var loopEndMs: Long = 0L,
        var loopEnabled: Boolean = false,
        var syncEnabled: Boolean = false,
        var syncCorrection: Float = 1f,
        var isMaster: Boolean = false,
        var equalizer: Equalizer? = null,
        var reverb: PresetReverb? = null,
        var bassBoost: BassBoost? = null,
        var reverbEnabled: Boolean = false,
        var bassEnabled: Boolean = false
    )

    private data class SamplerPad(
        var mediaUri: Uri? = null,
        var player: MediaPlayer? = null,
        var ready: Boolean = false,
        var name: String = "EMPTY",
        var button: Button? = null
    )

    private val decks = ArrayList<DeckUi>(4)
    private val samplerPads = Array(8) { SamplerPad() }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var masterGain = 0.9f
    private var crossfader = 0.5f
    private var pendingDeck = -1
    private var mixRecorder: MixRecorder? = null
    private val deckViews = ArrayList<View>(4)
    private var recordButton: Button? = null
    private var dualWaveformView: DualWaveformView? = null
    private var studioRecordingClock: TextView? = null
    private var recordingStartedAtMs = 0L
    private var nowPlayingLabel: TextView? = null
    private var nowPlayingClock: TextView? = null
    private var nowPlayingProgress: SeekBar? = null
    private var nowPlayingDeckIndex = 0
    private val sessionPrefs by lazy { getSharedPreferences("dj_fulani_session", MODE_PRIVATE) }

    private val progressTask = object : Runnable {
        override fun run() {
            decks.forEachIndexed { index, deck ->
                if (!deck.loaded) return@forEachIndexed
                val position = currentPositionMs(index)
                val duration = if (deck.audioMode) deck.durationMs else deck.player.duration
                val playing = if (deck.audioMode) deck.audioPlaying else deck.player.isPlaying
                if (!deck.dragging && duration > 0L) {
                    deck.seek.max = duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(1)
                    deck.seek.progress = position.coerceIn(0L, deck.seek.max.toLong()).toInt()
                }
                val fraction = if (duration > 0L) position.toFloat() / duration else 0f
                deck.waveform.setPlaybackPosition(fraction)
                deck.turntable.setPlaying(playing)
                deck.turntable.setBpm(deck.bpm)
                if (index < 2) {
                    dualWaveformView?.setPositions(
                        decks.getOrNull(0)?.let { d ->
                            val dur = if (d.audioMode) d.durationMs else d.player.duration
                            if (dur > 0L) currentPositionMs(0).toFloat() / dur else 0f
                        } ?: 0f,
                        decks.getOrNull(1)?.let { d ->
                            val dur = if (d.audioMode) d.durationMs else d.player.duration
                            if (dur > 0L) currentPositionMs(1).toFloat() / dur else 0f
                        } ?: 0f
                    )
                }
                if (deck.loopEnabled && playing && position >= deck.loopEndMs) {
                    if (deck.audioMode) seekAudioDeck(index, deck.loopStartMs, true)
                    else deck.player.seekTo(deck.loopStartMs)
                }
                if (playing) deck.playButton.text = "Ⅱ"
            }
            val activeIndex = decks.indexOfFirst { d ->
                d.loaded && (if (d.audioMode) d.audioPlaying else d.player.isPlaying)
            }.takeIf { it >= 0 } ?: decks.indexOfFirst { it.loaded }
            if (activeIndex in decks.indices) {
                nowPlayingDeckIndex = activeIndex
                val active = decks[activeIndex]
                val duration = if (active.audioMode) active.durationMs else active.player.duration
                val position = currentPositionMs(activeIndex)
                nowPlayingLabel?.text = active.title.text
                nowPlayingClock?.text = formatTime(position) + " / " + formatTime(duration)
                nowPlayingProgress?.let { bar ->
                    if (!bar.isPressed && duration > 0L) {
                        bar.max = duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(1)
                        bar.progress = position.coerceIn(0L, bar.max.toLong()).toInt()
                    }
                }
            } else {
                nowPlayingLabel?.text = "Good Music Vibes"
                nowPlayingClock?.text = "--:-- / --:--"
                nowPlayingProgress?.progress = 0
            }
            maintainSyncLock()
            val elapsedSeconds = if (mixRecorder != null && recordingStartedAtMs > 0L)
                ((System.currentTimeMillis() - recordingStartedAtMs) / 1000L).coerceAtLeast(0L) else 0L
            studioRecordingClock?.text = "● %02d:%02d".format(elapsedSeconds / 60L, elapsedSeconds % 60L)
            mainHandler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(6, 10, 17)
        window.navigationBarColor = Color.rgb(6, 10, 17)
        val audioReady = try { NativeAudioBridge.nativeStartEngine() } catch (_: Exception) { false }
        if (!audioReady) Toast.makeText(this, "Native audio engine could not start on this device.", Toast.LENGTH_LONG).show()
        masterGain = sessionPrefs.getFloat("master_gain", 0.9f)
        crossfader = sessionPrefs.getFloat("crossfader", 0.5f)
        buildNextGenConsole()
        restoreSavedSession()
        mainHandler.post(progressTask)
    }

    private fun restoreSavedSession() {
        for (index in 0..3) {
            val saved = sessionPrefs.getString("deck_uri_$index", null) ?: continue
            try { loadTrack(index, Uri.parse(saved)) } catch (_: Exception) {
                toast("Saved Deck ${'A' + index} file is no longer available. Please load it again.")
            }
        }
        for (index in 0..7) {
            val saved = sessionPrefs.getString("sampler_uri_$index", null) ?: continue
            try { loadSampler(index, Uri.parse(saved)) } catch (_: Exception) {
                toast("Saved sampler Pad ${index + 1} file is no longer available.")
            }
        }
        applyDeckVolumes()
    }

    private fun saveSessionState() {
        val editor = sessionPrefs.edit()
            .putFloat("master_gain", masterGain)
            .putFloat("crossfader", crossfader)
        decks.forEachIndexed { index, deck ->
            deck.mediaUri?.let { editor.putString("deck_uri_$index", it.toString()) }
        }
        samplerPads.forEachIndexed { index, pad ->
            pad.mediaUri?.let { editor.putString("sampler_uri_$index", it.toString()) }
        }
        editor.apply()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float, color: Int = Color.WHITE): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
        }

    /** Single-screen NextGen DJ console replacing the old tabbed/classic UI. */
    /** Single full-screen studio surface matching the supplied DJ Studio reference. */
    private fun buildNextGenConsole() {
        decks.clear()
        deckViews.clear()
        for (index in 0..3) deckViews.add(createDeck(index))

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(3), dp(4), dp(3))
            setBackgroundColor(Color.rgb(3, 7, 14))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
            setBackgroundColor(Color.rgb(5, 10, 20))
        }
        header.addView(studioButton("☰", Color.rgb(76, 103, 144)) { showLibraryDialog() },
            LinearLayout.LayoutParams(dp(40), dp(36)))
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brand.addView(label("DJ Studio ", 17f, Color.WHITE))
        brand.addView(label("NextGen", 17f, Color.rgb(112, 108, 255)))
        header.addView(brand, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
            leftMargin = dp(6)
        })
        header.addView(studioButton("♛ PRO", Color.rgb(238, 185, 25)) {
            toast("DJ FULANI PRO Studio")
        }, LinearLayout.LayoutParams(dp(62), dp(32)))
        header.addView(studioButton("🎧", Color.rgb(136, 160, 206)) {
            toast("Headphone cue routing is not available on this build yet.")
        }, LinearLayout.LayoutParams(dp(40), dp(32)))
        studioRecordingClock = label("● 00:00", 10f, Color.WHITE).apply {
            gravity = Gravity.CENTER
        }
        header.addView(studioRecordingClock, LinearLayout.LayoutParams(dp(72), dp(34)))
        header.addView(studioButton("▥", Color.rgb(0, 184, 245)) { showLevelDialog() },
            LinearLayout.LayoutParams(dp(37), dp(32)))
        header.addView(studioButton("⚙", Color.rgb(145, 160, 184)) { showSettingsDialog() },
            LinearLayout.LayoutParams(dp(37), dp(32)))
        header.addView(studioButton("⛶", Color.rgb(145, 160, 184)) {
            val flag = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            window.decorView.systemUiVisibility =
                if (window.decorView.systemUiVisibility == 0) flag else 0
        }, LinearLayout.LayoutParams(dp(37), dp(32)))
        root.addView(header)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(2), dp(1), dp(2))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            addView(content)
            setBackgroundColor(Color.rgb(3, 7, 14))
        }
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val wavePanel = studioPanel(Color.rgb(4, 10, 20))
        dualWaveformView = DualWaveformView(this)
        wavePanel.addView(dualWaveformView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
        ))
        content.addView(wavePanel)

        val trackInfoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        trackInfoRow.addView(createStudioTrackInfo(0), LinearLayout.LayoutParams(
            0, dp(54), 1f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        trackInfoRow.addView(createStudioTrackInfo(1), LinearLayout.LayoutParams(
            0, dp(54), 1f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        content.addView(trackInfoRow)

        val decksRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        decksRow.addView(deckViews[0], LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        decksRow.addView(createCenterMixerPanel(), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.72f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        decksRow.addView(deckViews[1], LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        content.addView(decksRow)

        content.addView(createStudioToolsRow())

        val lower = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        lower.addView(createEffectsPanel(), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.05f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        lower.addView(createSamplerSection(), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.85f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        lower.addView(createStudioFilterPanel(), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.88f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        lower.addView(createMasterPanel(), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.88f
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        content.addView(lower)

        root.addView(createBottomNavigation())
        setContentView(root)
        applyDeckVolumes()
    }

    private fun createStudioTrackInfo(index: Int): View {
        val deck = decks[index]
        val accent = if (index == 0) Color.rgb(0, 190, 255) else Color.rgb(245, 35, 180)

        val titleParent = deck.title.parent as? ViewGroup
        titleParent?.removeView(deck.title)
        val statusParent = deck.status.parent as? ViewGroup
        statusParent?.removeView(deck.status)
        val bpmParent = deck.bpmButton.parent as? ViewGroup
        val oldMetaParent = bpmParent?.parent as? ViewGroup
        oldMetaParent?.removeView(bpmParent)
        bpmParent?.removeView(deck.bpmButton)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(3), dp(4), dp(3))
            background = GradientDrawable().apply {
                setColor(Color.rgb(8, 14, 25))
                cornerRadius = dp(7).toFloat()
                setStroke(dp(1), accent)
            }
            setOnClickListener { openDeckPicker(index) }
        }
        val artwork = TextView(this).apply {
            text = "♫"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (index == 0) intArrayOf(Color.rgb(0, 82, 190), Color.rgb(0, 207, 255))
                else intArrayOf(Color.rgb(115, 0, 130), Color.rgb(255, 28, 178))
            ).apply { cornerRadius = dp(7).toFloat() }
        }
        row.addView(artwork, LinearLayout.LayoutParams(dp(48), dp(45)))
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(3), 0)
        }
        deck.title.textSize = 13f
        deck.title.setTextColor(Color.WHITE)
        deck.title.maxLines = 1
        deck.status.textSize = 9f
        deck.status.setTextColor(Color.LTGRAY)
        deck.status.maxLines = 1
        details.addView(deck.title)
        details.addView(deck.status)
        row.addView(details, LinearLayout.LayoutParams(0, dp(44), 1f))
        deck.bpmButton.text = if (deck.bpm > 0f) "%.1f BPM".format(deck.bpm) else "BPM --"
        row.addView(deck.bpmButton, LinearLayout.LayoutParams(dp(72), dp(40)))
        return row
    }

    private fun createStudioFilterPanel(): View {
        val panel = studioPanel(Color.rgb(12, 17, 29))
        panel.addView(label("FILTER", 13f, Color.WHITE))
        panel.addView(NeonKnobView(this, "LOW PASS", Color.rgb(175, 65, 235), 0.5f) {
            // The available Android EQ exposes HIGH-band gain; a dedicated filter DSP is still future work.
            setEqBand(0, 8000f, (it * 200f).toInt())
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(108)
        ))
        panel.addView(label("Deck A • HIGH EQ tone", 8f, Color.LTGRAY))
        return panel
    }

    private fun studioPanel(color: Int = Color.rgb(12, 20, 34)): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.rgb(42, 61, 88))
            }
        }

    private fun studioButton(text: String, accent: Int, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 10f
            minHeight = dp(32)
            minimumHeight = dp(32)
            setPadding(dp(4), 0, dp(4), 0)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.rgb(18, 29, 46))
                cornerRadius = dp(7).toFloat()
                setStroke(dp(1), accent)
            }
            setOnClickListener { action() }
        }

    private fun createCenterMixerPanel(): View {
        val panel = studioPanel(Color.rgb(12, 18, 32))
        panel.addView(label("MASTER MIXER", 11f, Color.WHITE).apply { gravity = Gravity.CENTER })
        val gainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        gainRow.addView(NeonKnobView(this, "GAIN A", Color.rgb(0, 190, 255), decks[0].gain) {
            decks[0].gain = it
            applyDeckVolumes()
        }, LinearLayout.LayoutParams(0, dp(82), 1f))
        gainRow.addView(NeonKnobView(this, "MIXER", Color.rgb(84, 205, 255), masterGain) {
            masterGain = it
            sessionPrefs.edit().putFloat("master_gain", masterGain).apply()
            applyDeckVolumes()
        }, LinearLayout.LayoutParams(0, dp(82), 1f))
        gainRow.addView(NeonKnobView(this, "GAIN B", Color.rgb(255, 60, 190), decks[1].gain) {
            decks[1].gain = it
            applyDeckVolumes()
        }, LinearLayout.LayoutParams(0, dp(82), 1f))
        panel.addView(gainRow)

        for (deckIndex in 0..1) {
            val tint = if (deckIndex == 0) Color.rgb(0, 190, 255) else Color.rgb(255, 60, 190)
            panel.addView(label("DECK " + ('A' + deckIndex) + "  •  EQ", 9f, tint)
                .apply { gravity = Gravity.CENTER })
            val eqRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            listOf("HIGH" to 8000f, "MID" to 1000f, "LOW" to 80f).forEach { (name, freq) ->
                eqRow.addView(NeonKnobView(this, name, tint, 0.5f) { value ->
                    setEqBand(deckIndex, freq, (value * 200f).toInt())
                }, LinearLayout.LayoutParams(0, dp(76), 1f))
            }
            panel.addView(eqRow)
        }
        panel.addView(label("CROSSFADER   A  ◀──────▶  B", 8f, Color.rgb(130, 190, 255)))
        val cross = SeekBar(this).apply {
            max = 100
            progress = (crossfader * 100f).toInt().coerceIn(0, 100)
        }
        cross.setOnSeekBarChangeListener(simpleSeek {
            crossfader = it / 100f
            sessionPrefs.edit().putFloat("crossfader", crossfader).apply()
            applyDeckVolumes()
        })
        panel.addView(cross, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(29)
        ))
        return panel
    }

    private fun createDeck(index: Int): View {
        val accent = if (index == 0) Color.rgb(0, 190, 255) else Color.rgb(255, 50, 185)
        val player = ExoPlayer.Builder(this).build()
        val sessionId = try {
            (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        } catch (_: Exception) { 0 }
        if (sessionId > 0) {
            try { player.setAudioSessionId(sessionId) } catch (_: Exception) { }
        }
        player.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false
        )
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.playWhenReady = false

        val panel = studioPanel(Color.rgb(8, 16, 29))
        val meta = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val artwork = TextView(this).apply {
            text = if (index == 0) "♫" else "♬"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (index == 0) intArrayOf(Color.rgb(0, 180, 255), Color.rgb(38, 34, 130))
                else intArrayOf(Color.rgb(255, 30, 170), Color.rgb(92, 20, 100))
            ).apply { cornerRadius = dp(7).toFloat() }
        }
        meta.addView(artwork, LinearLayout.LayoutParams(dp(46), dp(46)))
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), 0, dp(2), 0)
        }
        val title = label("No track loaded", 11f, Color.WHITE).apply {
            maxLines = 1
            isSingleLine = true
        }
        val status = label("DECK " + ('A' + index) + "  •  READY", 8f, accent).apply { maxLines = 1 }
        info.addView(title)
        info.addView(status)
        meta.addView(info, LinearLayout.LayoutParams(0, dp(46), 1f))
        val bpmButton = studioButton("128.0 BPM", accent) { editBpm(index) }
        meta.addView(bpmButton, LinearLayout.LayoutParams(dp(68), dp(42)))
        panel.addView(meta)

        val videoView = PlayerView(this).apply {
            useController = false
            controllerAutoShow = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            this.player = player
            setShutterBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }
        panel.addView(videoView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ))

        val performance = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        actions.addView(studioButton("SYNC", accent) { syncDeck(index) },
            LinearLayout.LayoutParams(dp(56), dp(34)).apply { bottomMargin = dp(3) })
        actions.addView(studioButton("CUE", accent) { returnToCue(index) },
            LinearLayout.LayoutParams(dp(56), dp(34)).apply { bottomMargin = dp(3) })
        val play = studioButton("▶", accent) { toggleDeck(index) }
        actions.addView(play, LinearLayout.LayoutParams(dp(56), dp(38)).apply {
            bottomMargin = dp(3)
        })
        actions.addView(studioButton("LOOP", accent) { toggleLoop(index) },
            LinearLayout.LayoutParams(dp(56), dp(34)))
        performance.addView(actions)

        val turntable = TurntableView(this, accent).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }
        performance.addView(turntable, LinearLayout.LayoutParams(0, dp(164), 1f))
        val pitchPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        pitchPanel.addView(label("PITCH", 8f, Color.LTGRAY).apply { gravity = Gravity.CENTER })
        val pitchValue = label("%+.1f%%".format(0f), 8f, Color.LTGRAY).apply {
            gravity = Gravity.CENTER
        }
        pitchPanel.addView(pitchValue)
        val pitch = StudioFaderView(this, accent, 0.5f) { value ->
            val percent = value * 20f - 10f
            decks.getOrNull(index)?.let { it.pitchPercent = percent }
            pitchValue.text = "%+.1f%%".format(percent)
            applyDeckSpeed(index)
        }
        pitchPanel.addView(pitch, LinearLayout.LayoutParams(dp(28), dp(108)))
        pitchPanel.addView(studioButton("AUTO BPM", accent) { analyzeBpm(index) },
            LinearLayout.LayoutParams(dp(70), dp(32)).apply { topMargin = dp(3) })
        pitchPanel.addView(studioButton("LOAD", accent) { openDeckPicker(index) },
            LinearLayout.LayoutParams(dp(70), dp(32)).apply { topMargin = dp(3) })
        val masterBtn = studioButton(if (index == 0) "MASTER" else "SET MASTER", accent) {
            setMasterDeck(index)
        }
        pitchPanel.addView(masterBtn,
            LinearLayout.LayoutParams(dp(70), dp(32)).apply { topMargin = dp(3) })
        performance.addView(pitchPanel)
        panel.addView(performance)

        val seek = SeekBar(this).apply { max = 1000; progress = 0 }
        panel.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(23)
        ))
        val deck = DeckUi(
            player = player,
            videoView = videoView,
            title = title,
            status = status,
            bpmButton = bpmButton,
            masterButton = masterBtn,
            playButton = play,
            seek = seek,
            waveform = WaveformView(this),
            turntable = turntable,
            isMaster = index == 0
        )
        decks.add(deck)
        if (sessionId > 0) createDeckEffects(deck, sessionId)

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar?) { deck.dragging = true }
            override fun onStopTrackingTouch(bar: SeekBar?) {
                deck.dragging = false
                if (deck.loaded) {
                    if (deck.audioMode) seekAudioDeck(index, deck.seek.progress.toLong(), deck.audioPlaying)
                    else player.seekTo(deck.seek.progress.toLong())
                }
            }
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) { }
        })
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> deck.status.text = "BUFFERING…"
                    Player.STATE_READY -> {
                        if (!deck.audioMode) deck.loaded = player.currentMediaItem != null
                        if (!deck.audioMode && deck.loaded) {
                            deck.playButton.text = if (player.isPlaying) "Ⅱ" else "▶"
                            deck.status.text = "READY • " + formatTime(player.duration) + " • " +
                                if (deck.bpm > 0f) "BPM " + deck.bpm else "BPM --"
                        }
                        applyDeckVolumes()
                    }
                    Player.STATE_ENDED -> {
                        deck.playButton.text = "▶"
                        deck.status.text = "FINISHED"
                    }
                    Player.STATE_IDLE -> {
                        if (!deck.loaded) deck.status.text = "DECK " + ('A' + index) + " • READY"
                    }
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                deck.playButton.text = if (isPlaying) "Ⅱ" else "▶"
            }
            override fun onPlayerError(error: PlaybackException) {
                deck.loaded = false
                deck.playButton.text = "▶"
                deck.status.text = "FORMAT / DECODER ERROR"
                Toast.makeText(this@MainActivity,
                    "This file format may not be supported by this phone.",
                    Toast.LENGTH_LONG).show()
            }
        })
        return panel
    }

    private fun createStudioToolsRow(): View {
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(3))
        }
        val items = listOf("EQ", "FX", "SAMPLER", "LOOPS", "HOT CUES", "KEY", "AUTOMIX", "● RECORD")
        items.forEachIndexed { index, item ->
            val tint = when (index) {
                2 -> Color.rgb(145, 38, 225)
                7 -> Color.rgb(220, 28, 52)
                else -> Color.rgb(50, 68, 94)
            }
            val action: () -> Unit = {
                when (index) {
                    0 -> toast("Deck A/B EQ is available in the central mixer.")
                    1 -> toast("Choose Echo or Reverb in the Effects panel below.")
                    2 -> toast("Sampler pads are below. Tap to play, hold to load.")
                    3 -> showLoopDialog()
                    4 -> showHotCueDialog()
                    5 -> toast("Key detection and key shifting are not implemented yet.")
                    6 -> toast("Auto DJ is not implemented yet.")
                    7 -> toggleRecording()
                }
            }
            val chip = studioButton(item, tint, action)
            chip.textSize = if (index == 4 || index == 6 || index == 7) 8.5f else 10f
            if (index == 7) recordButton = chip
            tabs.addView(chip, LinearLayout.LayoutParams(0, dp(38), 1f)
                .apply { setMargins(dp(1), 0, dp(1), 0) })
        }
        return tabs
    }

    private fun createEffectsPanel(): View {
        val panel = studioPanel(Color.rgb(12, 17, 29))
        panel.addView(label("Effects", 13f, Color.WHITE))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val effectItems = listOf("Echo", "Reverb", "Flanger", "Phaser", "Filter")
        effectItems.forEach { effect ->
            list.addView(studioButton(effect, Color.rgb(155, 61, 238)) {
                when (effect) {
                    "Echo" -> toggleReverb(0)
                    "Reverb" -> toggleReverb(1)
                    "Filter" -> toast("Use the Filter / HIGH EQ control beside Master.")
                    else -> toast("$effect audio processing is not implemented yet.")
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(27))
                .apply { bottomMargin = dp(2) })
        }
        content.addView(list, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(NeonKnobView(this, "WET / DRY", Color.rgb(0, 190, 255), 0.7f) { value ->
            val target = decks.getOrNull(1)
            if (target != null && !target.audioMode && target.reverbEnabled && target.reverb != null) {
                try {
                    target.player.setAuxEffectInfo(AuxEffectInfo(target.reverb.id, value))
                } catch (_: Exception) { }
            }
        }, LinearLayout.LayoutParams(dp(78), dp(118)))
        panel.addView(content)
        panel.addView(label("Beat effect controls", 8f, Color.LTGRAY))
        return panel
    }

    private fun createMasterPanel(): View {
        val panel = studioPanel(Color.rgb(12, 17, 29))
        panel.addView(label("MASTER", 13f, Color.WHITE))
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(StudioFaderView(this, Color.rgb(0, 190, 255), masterGain) { value ->
            masterGain = value
            sessionPrefs.edit().putFloat("master_gain", masterGain).apply()
            applyDeckVolumes()
        }, LinearLayout.LayoutParams(dp(34), dp(106)))
        val meter = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }
        repeat(8) { i ->
            val meterBar = View(this).apply {
                background = GradientDrawable().apply {
                    setColor(when (i) {
                        in 0..3 -> Color.rgb(30, 205, 105)
                        in 4..5 -> Color.rgb(239, 185, 32)
                        else -> Color.rgb(242, 61, 73)
                    })
                    cornerRadius = dp(2).toFloat()
                }
                alpha = if (i < (masterGain * 8f).toInt()) 1f else 0.22f
            }
            meter.addView(meterBar, LinearLayout.LayoutParams(0, dp(26 + i * 5), 1f)
                .apply { setMargins(dp(1), 0, dp(1), 0) })
        }
        controls.addView(meter, LinearLayout.LayoutParams(0, dp(100), 1f))
        panel.addView(controls)
        panel.addView(label("MASTER VOLUME", 8f, Color.LTGRAY).apply { gravity = Gravity.CENTER })
        panel.addView(studioButton("● RECORD MIX", Color.rgb(235, 34, 62)) {
            toggleRecording()
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(32))
            .apply { topMargin = dp(3) })
        return panel
    }

    private fun createSamplerSection(): View {
        val panel = studioPanel(Color.rgb(12, 17, 29))
        panel.addView(label("PERFORMANCE SAMPLER", 13f, Color.WHITE))
        panel.addView(label("Tap to play  •  Hold to load", 8f, Color.LTGRAY))
        val names = arrayOf("KICK", "SNARE", "CLAP", "HAT", "HORN", "SCRATCH", "AIR HORN", "RISER")
        val colors = intArrayOf(
            Color.rgb(230, 18, 58), Color.rgb(238, 85, 20),
            Color.rgb(198, 158, 8), Color.rgb(14, 151, 53),
            Color.rgb(0, 94, 220), Color.rgb(125, 25, 218),
            Color.rgb(0, 151, 180), Color.rgb(205, 10, 125)
        )
        for (rowIndex in 0..1) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (column in 0..3) {
                val index = rowIndex * 4 + column
                val pad = studioButton(names[index], colors[index]) { playSampler(index) }.apply {
                    textSize = 9f
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(colors[index], Color.rgb(21, 25, 41))
                    ).apply {
                        cornerRadius = dp(8).toFloat()
                        setStroke(dp(1), colors[index])
                    }
                    setOnLongClickListener {
                        openSamplerPicker(index)
                        true
                    }
                }
                samplerPads[index].button = pad
                row.addView(pad, LinearLayout.LayoutParams(0, dp(58), 1f)
                    .apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            }
            panel.addView(row)
        }
        return panel
    }

    private fun createBottomNavigation(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
            setBackgroundColor(Color.rgb(7, 12, 22))
        }
        fun nav(text: String, weight: Float = 0.72f, action: () -> Unit) {
            bar.addView(studioButton(text, Color.rgb(64, 110, 160), action),
                LinearLayout.LayoutParams(0, dp(48), weight).apply {
                    setMargins(dp(1), 0, dp(1), 0)
                })
        }
        nav("♫\nLibrary") { showLibraryDialog() }
        nav("☷\nPlaylist") { showPlaylistDialog() }
        nav("▤\nCrates") { showCratesDialog() }

        val playing = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(2), dp(5), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.rgb(9, 17, 30))
                cornerRadius = dp(6).toFloat()
                setStroke(dp(1), Color.rgb(38, 63, 96))
            }
        }
        val cover = TextView(this).apply {
            text = "♫"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0, 145, 255), Color.rgb(126, 34, 186))
            ).apply { cornerRadius = dp(5).toFloat() }
        }
        playing.addView(cover, LinearLayout.LayoutParams(dp(38), dp(38)))
        val nowInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), 0, dp(3), 0)
        }
        nowPlayingLabel = label("Good Music Vibes", 10f, Color.WHITE).apply {
            maxLines = 1
            isSingleLine = true
        }
        nowInfo.addView(nowPlayingLabel)
        nowInfo.addView(label("DJ FULANI PRO", 8f, Color.LTGRAY))
        nowPlayingProgress = SeekBar(this).apply { max = 1000; progress = 0 }
        nowInfo.addView(nowPlayingProgress, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(18)
        ))
        nowPlayingProgress?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar?) {
                if (nowPlayingDeckIndex in decks.indices) decks[nowPlayingDeckIndex].dragging = true
            }
            override fun onStopTrackingTouch(bar: SeekBar?) {
                if (nowPlayingDeckIndex in decks.indices) {
                    val d = decks[nowPlayingDeckIndex]
                    d.dragging = false
                    val target = bar?.progress?.toLong() ?: 0L
                    if (d.loaded) {
                        if (d.audioMode) seekAudioDeck(nowPlayingDeckIndex, target, d.audioPlaying)
                        else d.player.seekTo(target)
                    }
                }
            }
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) { }
        })
        playing.addView(nowInfo, LinearLayout.LayoutParams(0, dp(44), 1f))
        nowPlayingClock = label("--:-- / --:--", 8f, Color.LTGRAY).apply {
            gravity = Gravity.CENTER
        }
        playing.addView(nowPlayingClock, LinearLayout.LayoutParams(dp(76), dp(40)))
        bar.addView(playing, LinearLayout.LayoutParams(0, dp(48), 2.1f)
            .apply { setMargins(dp(2), 0, dp(2), 0) })
        nav("Auto DJ") { toast("Auto DJ is planned; it is not active yet.") }
        nav("⚙\nSettings") { showSettingsDialog() }
        return bar
    }

    private fun showLibraryDialog() {
        val entries = (0..1).mapNotNull { i ->
            decks.getOrNull(i)?.takeIf { it.mediaUri != null }
                ?.let { "Deck " + ('A' + i) + ": " + it.title.text }
        }
        val message = if (entries.isEmpty())
            "Your library is empty. Load audio into Deck A or B using the LOAD buttons."
        else entries.joinToString("\n")
        AlertDialog.Builder(this).setTitle("Music Library").setMessage(message)
            .setPositiveButton("LOAD DECK A") { _, _ -> openDeckPicker(0) }
            .setNeutralButton("LOAD DECK B") { _, _ -> openDeckPicker(1) }
            .setNegativeButton("Close", null).show()
    }

    private fun showPlaylistDialog() {
        val entries = decks.take(2).mapIndexedNotNull { i, d ->
            d.mediaUri?.let {
                (('A' + i).toString()) + ". " + d.title.text + "  •  " +
                    if (d.loaded) "READY" else "LOADING"
            }
        }
        AlertDialog.Builder(this).setTitle("Playlist")
            .setMessage(if (entries.isEmpty()) "No tracks are loaded yet." else entries.joinToString("\n"))
            .setPositiveButton("LOAD MORE") { _, _ ->
                openDeckPicker(if (decks[0].mediaUri == null) 0 else 1)
            }.setNegativeButton("Close", null).show()
    }

    private fun showCratesDialog() {
        AlertDialog.Builder(this).setTitle("Crates")
            .setMessage("Crate folders and saved playlists are not part of this build yet. Loaded tracks remain saved in the DJ session.")
            .setPositiveButton("OK", null).show()
    }

    private fun showSettingsDialog() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
        }
        panel.addView(label("DJ FULANI PRO  •  NEXTGEN", 16f, Color.WHITE))
        panel.addView(label("Shared Oboe audio engine • SoundTouch tempo • WAV mix recording", 11f, Color.LTGRAY))
        panel.addView(studioButton("OPEN STEM SEPARATOR", Color.rgb(0, 190, 255)) {
            startActivity(Intent(this, StemSeparationActivity::class.java))
        })
        panel.addView(studioButton("RESTART AUDIO ENGINE", Color.rgb(0, 190, 255)) {
            val ok = try { NativeAudioBridge.nativeStartEngine() } catch (_: Exception) { false }
            toast(if (ok) "Audio engine ready." else "Audio engine could not start.")
        })
        AlertDialog.Builder(this).setTitle("Settings").setView(panel)
            .setPositiveButton("Close", null).show()
    }

    private fun showLevelDialog() {
        val message = "Master volume: " + (masterGain * 100).toInt() + "%\nCrossfader: " +
            (crossfader * 100).toInt() + "%"
        AlertDialog.Builder(this).setTitle("Master Output").setMessage(message)
            .setPositiveButton("OK", null).show()
    }

    private fun showLoopDialog() {
        AlertDialog.Builder(this).setTitle("Loops")
            .setItems(arrayOf("4-beat loop • Deck A", "4-beat loop • Deck B",
                "Turn off loop A", "Turn off loop B")) { _, which ->
                when (which) {
                    0 -> toggleLoop(0)
                    1 -> toggleLoop(1)
                    2 -> deckLoopOff(0)
                    3 -> deckLoopOff(1)
                }
            }.show()
    }

    private fun showHotCueDialog() {
        AlertDialog.Builder(this).setTitle("Hot Cues")
            .setItems(arrayOf("Deck A • Cue 1", "Deck A • Cue 2", "Deck A • Cue 3", "Deck A • Cue 4",
                "Deck B • Cue 1", "Deck B • Cue 2", "Deck B • Cue 3", "Deck B • Cue 4")) { _, which ->
                val deck = if (which < 4) 0 else 1
                useHotCue(deck, which % 4)
            }.show()
    }

    private fun createDeckEffects(deck: DeckUi, sessionId: Int) {
        try {
            deck.equalizer = Equalizer(0, sessionId).apply { enabled = true }
        } catch (_: Exception) { deck.equalizer = null }
        try {
            deck.reverb = PresetReverb(0, sessionId).apply {
                preset = PresetReverb.PRESET_LARGEHALL
                enabled = false
            }
            deck.player.setAuxEffectInfo(AuxEffectInfo(AuxEffectInfo.NO_AUX_EFFECT_ID, 0f))
        } catch (_: Exception) { deck.reverb = null }
        try {
            deck.bassBoost = BassBoost(0, sessionId).apply { enabled = false }
        } catch (_: Exception) { deck.bassBoost = null }
    }

    private fun setEqBand(deckIndex: Int, frequencyHz: Float, progress: Int) {
        val deck = decks.getOrNull(deckIndex) ?: return
        if (deck.audioMode) {
            val db = ((progress - 100) / 100f) * 12f
            val gain = Math.pow(10.0, (db / 20f).toDouble()).toFloat()
            when {
                frequencyHz < 200f -> deck.eqLow = gain
                frequencyHz < 3000f -> deck.eqMid = gain
                else -> deck.eqHigh = gain
            }
            val low = if (deck.bassEnabled) maxOf(deck.eqLow, 1.5f) else deck.eqLow
            NativeAudioBridge.nativeSetDeckEq(deckIndex, low, deck.eqMid, deck.eqHigh)
            return
        }
        val eq = deck.equalizer ?: return
        try {
            var nearest = 0
            var nearestDistance = Float.MAX_VALUE
            for (band in 0 until eq.numberOfBands.toInt()) {
                val centerHz = eq.getCenterFreq(band.toShort()) / 1000f
                val distance = kotlin.math.abs(centerHz - frequencyHz)
                if (distance < nearestDistance) {
                    nearest = band
                    nearestDistance = distance
                }
            }
            val range = eq.bandLevelRange
            val level = (range[0] + (range[1] - range[0]) * (progress / 200f))
                .toInt().coerceIn(range[0].toInt(), range[1].toInt())
            eq.setBandLevel(nearest.toShort(), level.toShort())
        } catch (_: Exception) { }
    }

    private fun toggleReverb(index: Int) {
        val deck = decks[index]
        if (deck.audioMode) {
            deck.reverbEnabled = !deck.reverbEnabled
            NativeAudioBridge.nativeSetDeckEcho(index, deck.reverbEnabled)
            toast(if (deck.reverbEnabled) "ECHO ON • Deck ${'A' + index}" else "ECHO OFF")
            return
        }
        val reverb = deck.reverb
        if (reverb == null) {
            toast("Reverb effect is not supported by this device.")
            return
        }
        try {
            deck.reverbEnabled = !deck.reverbEnabled
            reverb.enabled = deck.reverbEnabled
            deck.player.setAuxEffectInfo(
                if (deck.reverbEnabled) AuxEffectInfo(reverb.id, 0.65f)
                else AuxEffectInfo(AuxEffectInfo.NO_AUX_EFFECT_ID, 0f)
            )
            toast(if (deck.reverbEnabled) "Reverb ON • Deck ${'A' + index}" else "Reverb OFF")
        } catch (_: Exception) { toast("Could not enable reverb on this phone.") }
    }

    private fun toggleBassBoost(index: Int) {
        val deck = decks[index]
        if (deck.audioMode) {
            deck.bassEnabled = !deck.bassEnabled
            val low = if (deck.bassEnabled) maxOf(deck.eqLow, 1.5f) else deck.eqLow
            NativeAudioBridge.nativeSetDeckEq(index, low, deck.eqMid, deck.eqHigh)
            toast(if (deck.bassEnabled) "BASS BOOST ON" else "BASS BOOST OFF")
            return
        }
        val bass = deck.bassBoost
        if (bass == null) {
            toast("Bass Boost is not supported by this device.")
            return
        }
        try {
            deck.bassEnabled = !deck.bassEnabled
            if (deck.bassEnabled) bass.setStrength(650.toShort())
            bass.enabled = deck.bassEnabled
            toast(if (deck.bassEnabled) "Bass Boost ON" else "Bass Boost OFF")
        } catch (_: Exception) { toast("Could not change Bass Boost.") }
    }

    private fun toggleRecording() {
        if (mixRecorder != null) {
            mixRecorder?.stop()
            mixRecorder = null
            recordingStartedAtMs = 0L
            recordButton?.text = "RECORD"
            toast("Recording stopped. WAV mix saved.")
            return
        }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/wav"
            putExtra(Intent.EXTRA_TITLE, "DJ_FULANI_PRO_MIX.wav")
        }
        startActivityForResult(intent, REQUEST_RECORD_OUTPUT)
    }

    private fun simpleSeek(onValue: (Int) -> Unit) =
        object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar?) { }
            override fun onStopTrackingTouch(bar: SeekBar?) { }
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) onValue(progress)
            }
        }

    private fun openDeckPicker(deckIndex: Int) {
        pendingDeck = deckIndex
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_DECK_MEDIA)
    }

    private fun openSamplerPicker(padIndex: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_SAMPLER_BASE + padIndex)
    }

    @Deprecated("Uses the platform document picker for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_RECORD_OUTPUT) {
            if (resultCode != RESULT_OK) return
            val recordUri = data?.data ?: return
            val recorder = MixRecorder(
                this, recordUri,
                onStopped = { bytes, droppedFrames ->
                    runOnUiThread {
                        mixRecorder = null
                        recordingStartedAtMs = 0L
                        recordButton?.text = "RECORD"
                        val savedMessage = "WAV mix saved • ${bytes / 1024} KB"
                        if (droppedFrames > 0L) {
                            val lostMs = droppedFrames * 1000L /
                                NativeAudioBridge.nativeGetOutputSampleRate().coerceAtLeast(1)
                            toast("$savedMessage • WARNING: ${lostMs}ms audio buffer overflow")
                        } else {
                            toast(savedMessage)
                        }
                    }
                },
                onError = { message ->
                    runOnUiThread {
                        mixRecorder = null
                        recordButton?.text = "REC"
                        toast("Recording error: $message")
                    }
                }
            )
            if (recorder.start()) {
                mixRecorder = recorder
                recordingStartedAtMs = System.currentTimeMillis()
                recordButton?.text = "● STOP"
                toast("MASTER RECORDING STARTED")
            }
            return
        }
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) { }

        when {
            requestCode == REQUEST_DECK_MEDIA -> {
                if (pendingDeck in 0..3) loadTrack(pendingDeck, uri)
            }
            requestCode in REQUEST_SAMPLER_BASE until REQUEST_SAMPLER_BASE + 8 -> {
                loadSampler(requestCode - REQUEST_SAMPLER_BASE, uri)
            }
        }
    }

    private fun getDisplayName(uri: Uri): String {
        var name = "Media file"
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri,
                arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0) name = cursor.getString(column) ?: name
            }
        } catch (_: Exception) { } finally { cursor?.close() }
        return name
    }

    private fun loadTrack(index: Int, uri: Uri) {
        val deck = decks[index]
        deck.decoder?.stop()
        deck.decoder = null
        deck.audioPlaying = false
        NativeAudioBridge.nativeSetDeckPlaying(index, false)
        NativeAudioBridge.nativeClearDeck(index)
        deck.analysisToken++
        deck.mediaUri = uri
        sessionPrefs.edit().putString("deck_uri_$index", uri.toString()).apply()
        deck.player.stop()
        deck.player.clearMediaItems()
        deck.loaded = false
        deck.durationMs = 0L
        deck.loopEnabled = false
        deck.syncEnabled = false
        deck.syncCorrection = 1f
        deck.bpm = 0f
        deck.beatZeroMs = 0L
        deck.cueMs = 0L
        deck.hotCues = LongArray(4) { -1L }
        deck.title.text = getDisplayName(uri)
        deck.status.text = "PREPARING MEDIA…"
        deck.playButton.text = "LOADING"

        val mime = contentResolver.getType(uri).orEmpty()
        deck.audioMode = mime.startsWith("audio/")
        deck.videoView.visibility = if (mime.startsWith("video/")) View.VISIBLE else View.GONE

        if (deck.audioMode) {
            deck.status.text = "DECODING INTO SHARED MIXER…"
            val decoder = PcmDeckDecoder(
                applicationContext, index, uri, 0L,
                onReady = { duration, _ ->
                    runOnUiThread {
                        deck.durationMs = duration
                        deck.loaded = true
                        deck.playButton.text = "▶"
                        deck.status.text = "PCM DECK READY • SHARED CLOCK"
                        if (duration > 0L) deck.seek.max =
                            duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        applyDeckVolumes()
                    }
                },
                onFinished = {
                    runOnUiThread { deck.status.text = "TRACK DECODED • BUFFER DRAINING" }
                },
                onError = { message ->
                    runOnUiThread {
                        deck.loaded = false
                        deck.playButton.text = "LOAD"
                        deck.status.text = "AUDIO DECODE ERROR"
                        toast(message)
                    }
                }
            )
            deck.decoder = decoder
            decoder.start()
        } else {
            deck.audioMode = false
            deck.player.setMediaItem(MediaItem.fromUri(uri))
            deck.player.prepare()
            deck.player.playWhenReady = false
        }
        analyzeBpm(index)
    }

    private fun currentPositionMs(index: Int): Long {
        val deck = decks[index]
        return if (deck.audioMode) NativeAudioBridge.nativeGetDeckPositionMs(index)
        else deck.player.currentPosition
    }

    private fun seekAudioDeck(index: Int, targetMs: Long, resume: Boolean) {
        val deck = decks[index]
        val uri = deck.mediaUri ?: return
        deck.decoder?.stop()
        deck.decoder = null
        deck.audioPlaying = false
        NativeAudioBridge.nativeSetDeckPlaying(index, false)
        NativeAudioBridge.nativeClearDeck(index)
        deck.loaded = false
        deck.status.text = "SEEKING / REBUFFERING…"
        deck.playButton.text = "BUFFERING"
        val next = PcmDeckDecoder(
            applicationContext, index, uri, targetMs.coerceAtLeast(0L),
            onReady = { duration, _ ->
                runOnUiThread {
                    deck.durationMs = duration
                    deck.loaded = true
                    deck.audioPlaying = resume
                    NativeAudioBridge.nativeSetDeckPlaying(index, resume)
                    deck.playButton.text = if (resume) "PAUSE" else "PLAY"
                    deck.status.text = if (resume) "PLAYING • SHARED CLOCK" else "CUE / SEEK READY"
                }
            },
            onFinished = { },
            onError = { message ->
                runOnUiThread {
                    deck.loaded = false
                    deck.audioPlaying = false
                    deck.status.text = "AUDIO SEEK ERROR"
                    toast(message)
                }
            }
        )
        deck.decoder = next
        next.start()
    }

    private fun analyzeBpm(index: Int) {
        val deck = decks.getOrNull(index) ?: return
        val uri = deck.mediaUri ?: run {
            toast("Load a track before automatic BPM analysis.")
            return
        }
        val token = ++deck.analysisToken
        deck.status.text = "ANALYZING TEMPO…"
        Thread {
            val result = BpmAnalyzer.analyze(this, uri)
            runOnUiThread {
                if (isFinishing || index !in decks.indices || decks[index].analysisToken != token) return@runOnUiThread
                val current = decks[index]
                if (result == null) {
                    current.status.text = "BPM ANALYSIS FAILED • SET MANUALLY"
                    toast("Could not detect a reliable tempo. Try another section or enter BPM manually.")
                } else {
                    current.bpm = result.bpm
                    current.beatZeroMs = result.beatZeroMs
                    current.turntable.setBpm(result.bpm)
                    current.bpmButton.text = "BPM %.1f".format(result.bpm)
                    current.waveformData = result.waveform.copyOf()
                    current.waveform.setWaveform(result.waveform)
                    dualWaveformView?.setDeckData(index, result.waveform,
                        currentPositionMs(index).toFloat() / current.durationMs.coerceAtLeast(1L),
                        current.title.text.toString())
                    current.status.text = "AUTO BPM %.1f • BEAT GRID ESTIMATE".format(result.bpm)
                    applyAllDeckSpeeds()
                    toast("Detected %.1f BPM on Deck %s".format(result.bpm, 'A' + index))
                }
            }
        }.start()
    }

    private fun toggleDeck(index: Int) {
        val deck = decks[index]
        if (!deck.loaded) {
            toast("Load an audio or video file into this deck first.")
            return
        }
        if (deck.audioMode) {
            deck.audioPlaying = !deck.audioPlaying
            NativeAudioBridge.nativeSetDeckPlaying(index, deck.audioPlaying)
            deck.status.text = if (deck.audioPlaying) "PLAYING • SHARED MIXER" else "PAUSED"
            deck.playButton.text = if (deck.audioPlaying) "PAUSE" else "PLAY"
            return
        }
        if (deck.player.playbackState != Player.STATE_READY) {
            toast("Video is still preparing.")
            return
        }
        if (deck.player.isPlaying) {
            deck.player.pause()
            deck.status.text = "PAUSED"
            deck.playButton.text = "PLAY"
        } else {
            deck.player.play()
            deck.status.text = "PLAYING"
            deck.playButton.text = "PAUSE"
        }
    }

    private fun stopDeck(index: Int) {
        val deck = decks[index]
        if (!deck.loaded) return
        if (deck.audioMode) {
            seekAudioDeck(index, 0L, false)
        } else {
            deck.player.pause()
            deck.player.seekTo(0L)
            deck.playButton.text = "PLAY"
            deck.status.text = "STOPPED"
        }
    }

    private fun setCue(index: Int) {
        val deck = decks[index]
        if (!deck.loaded) {
            toast("Load a track before setting a cue point.")
            return
        }
        deck.cueMs = currentPositionMs(index)
        deck.status.text = "CUE MARKED"
        toast("Cue point saved on Deck ${'A' + index}.")
    }

    private fun setBeatZero(index: Int) {
        val deck = decks[index]
        if (!deck.loaded) {
            toast("Load a track before marking its first beat.")
            return
        }
        deck.beatZeroMs = currentPositionMs(index)
        toast("Beat marker set on Deck ${'A' + index}.")
    }

    private fun returnToCue(index: Int) {
        val deck = decks[index]
        if (!deck.loaded) return
        if (deck.audioMode) {
            seekAudioDeck(index, deck.cueMs, false)
        } else {
            deck.player.pause()
            deck.player.seekTo(deck.cueMs)
            deck.playButton.text = "PLAY"
            deck.status.text = "CUE POSITION"
        }
    }

    private fun useHotCue(index: Int, cueIndex: Int) {
        val deck = decks[index]
        if (!deck.loaded) {
            toast("Load a track first.")
            return
        }
        if (deck.hotCues[cueIndex] < 0L) {
            deck.hotCues[cueIndex] = currentPositionMs(index)
            toast("Hot Cue ${cueIndex + 1} saved.")
        } else {
            if (deck.audioMode) seekAudioDeck(index, deck.hotCues[cueIndex], deck.audioPlaying)
            else deck.player.seekTo(deck.hotCues[cueIndex])
            toast("Jumped to Hot Cue ${cueIndex + 1}.")
        }
    }

    private fun toggleLoop(index: Int) {
        val deck = decks[index]
        if (!deck.loaded) {
            toast("Load a track first.")
            return
        }
        if (deck.loopEnabled) {
            deck.loopEnabled = false
            deck.status.text = "LOOP OFF"
            return
        }
        if (deck.bpm <= 0f) {
            toast("Set this deck's BPM before using a 4-beat loop.")
            return
        }
        val beatMs = (60_000f / deck.bpm).toLong().coerceAtLeast(1L)
        val start = currentPositionMs(index)
        val duration = if (deck.audioMode) deck.durationMs else deck.player.duration
        val end = (start + beatMs * 4L).coerceAtMost(duration)
        if (end <= start) {
            toast("There is not enough track remaining for this loop.")
            return
        }
        deck.loopStartMs = start
        deck.loopEndMs = end
        deck.loopEnabled = true
        deck.status.text = "4-BEAT LOOP ON"
    }

    private fun deckLoopOff(index: Int) {
        decks[index].loopEnabled = false
        decks[index].status.text = if (decks[index].loaded) "LOOP OFF" else "READY"
    }

    private fun editBpm(index: Int) {
        val deck = decks[index]
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            hint = "Example: 128.0"
            if (deck.bpm > 0f) setText(deck.bpm.toString())
        }
        AlertDialog.Builder(this)
            .setTitle("Set BPM — Deck ${'A' + index}")
            .setMessage("Enter or correct the tempo. Use AUTO BPM to estimate the original track tempo first.")
            .setView(field)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val value = field.text.toString().toFloatOrNull()
                if (value == null || value !in 50f..240f) {
                    toast("Enter a BPM between 50 and 240.")
                } else {
                    deck.bpm = value
                    deck.bpmButton.text = "BPM %.1f".format(value)
                    deck.status.text = "BPM %.1f SET".format(value)
                    applyAllDeckSpeeds()
                }
            }
            .show()
    }

    private fun setMasterDeck(index: Int) {
        decks.forEachIndexed { i, deck ->
            deck.isMaster = i == index
            deck.masterButton.text = if (deck.isMaster) "MASTER" else "SET MASTER"
        }
        applyAllDeckSpeeds()
        toast("Deck ${'A' + index} is the tempo master.")
    }

    private fun syncDeck(index: Int) {
        val target = decks[index]
        val masterIndex = decks.indexOfFirst { it.isMaster }
        if (masterIndex < 0 || masterIndex == index) {
            toast("Choose another deck as the tempo master.")
            return
        }
        val master = decks[masterIndex]
        if (!master.loaded || !target.loaded || master.bpm <= 0f || target.bpm <= 0f) {
            toast("Load both tracks and detect BPM on both decks first.")
            return
        }
        val masterEffectiveBpm = master.bpm * (1f + master.pitchPercent / 100f)
        val targetSpeed = masterEffectiveBpm / target.bpm
        if (targetSpeed !in 0.5f..2.0f) {
            toast("The BPM difference is too large for safe sync. Adjust pitch or BPM.")
            return
        }
        target.syncEnabled = true
        target.syncCorrection = 1f
        if (target.audioMode) NativeAudioBridge.nativeSetDeckSpeed(index, targetSpeed)
        else target.player.setPlaybackParameters(PlaybackParameters(targetSpeed, 1f))

        val masterPosition = currentPositionMs(masterIndex)
        val targetPosition = currentPositionMs(index)
        // Beat markers use each track's original source timeline. Native positions
        // already advance through source time at the active tempo ratio; using the
        // master's effective BPM here would apply pitch twice and shift beat phase.
        val masterBeatMs = 60_000.0 / master.bpm.toDouble()
        val phase = (masterPosition - master.beatZeroMs).toDouble() / masterBeatMs
        val phaseWithinBeat = phase - floor(phase)
        val targetBeatMs = 60_000.0 / target.bpm.toDouble()
        val targetBeatNumber = floor((targetPosition - target.beatZeroMs).toDouble() / targetBeatMs)
        val aligned = target.beatZeroMs +
            (targetBeatNumber * targetBeatMs + phaseWithinBeat * targetBeatMs).toLong()
        if (target.audioMode) seekAudioDeck(index, aligned.coerceAtLeast(0L), target.audioPlaying)
        else target.player.seekTo(aligned.coerceAtLeast(0L))
        target.status.text = "SYNC LOCKED • PHASE TRACKING • ${masterEffectiveBpm} BPM"
        applyDeckSpeed(index)
        toast("Deck ${'A' + index} synced to Deck ${'A' + masterIndex}. Beat phase tracking is active.")
    }

    private fun applyDeckSpeed(index: Int) {
        val deck = decks[index]
        if (!deck.loaded) return
        val master = decks.firstOrNull { it.isMaster }
        val masterBpm = if (master != null && master.bpm > 0f)
            master.bpm * (1f + master.pitchPercent / 100f) else 0f
        val pitchRatio = 1f + deck.pitchPercent / 100f
        val baseSpeed = if (deck.syncEnabled && !deck.isMaster &&
            deck.bpm > 0f && masterBpm > 0f) {
            masterBpm / deck.bpm
        } else pitchRatio
        val finalSpeed = (baseSpeed * if (deck.syncEnabled && !deck.isMaster)
            deck.syncCorrection else 1f).coerceIn(0.5f, 2.0f)
        try {
            if (deck.audioMode) NativeAudioBridge.nativeSetDeckSpeed(index, finalSpeed)
            else deck.player.setPlaybackParameters(PlaybackParameters(finalSpeed, 1f))
        } catch (_: Exception) { }
    }

    /**
     * Keep synced decks aligned after the initial beat-grid seek. BPM matching
     * alone cannot prevent phase drift between independent decoder pipelines.
     * The correction is gentle and limited to +/-2% to avoid audible pumping.
     */
    private fun maintainSyncLock() {
        val masterIndex = decks.indexOfFirst { it.isMaster && it.loaded }
        if (masterIndex !in decks.indices) return
        val master = decks[masterIndex]
        val masterPlaying = if (master.audioMode) master.audioPlaying else master.player.isPlaying
        if (!masterPlaying || master.bpm <= 0f) return

        val masterBeatMs = 60_000.0 / master.bpm.toDouble()
        if (masterBeatMs <= 0.0) return
        val masterRaw = (currentPositionMs(masterIndex) - master.beatZeroMs) / masterBeatMs
        val masterPhase = masterRaw - floor(masterRaw)

        decks.forEachIndexed { index, deck ->
            if (index == masterIndex || !deck.syncEnabled || !deck.loaded || deck.bpm <= 0f) return@forEachIndexed
            val targetPlaying = if (deck.audioMode) deck.audioPlaying else deck.player.isPlaying
            if (!targetPlaying) return@forEachIndexed
            val targetBeatMs = 60_000.0 / deck.bpm.toDouble()
            if (targetBeatMs <= 0.0) return@forEachIndexed
            val targetRaw = (currentPositionMs(index) - deck.beatZeroMs) / targetBeatMs
            val targetPhase = targetRaw - floor(targetRaw)

            // Positive error means the target is ahead, so it must slow down.
            var phaseError = targetPhase - masterPhase
            if (phaseError > 0.5) phaseError -= 1.0
            if (phaseError < -0.5) phaseError += 1.0
            val desired = (1.0 - phaseError * 0.08).coerceIn(0.98, 1.02).toFloat()
            val previous = deck.syncCorrection
            deck.syncCorrection = previous * 0.85f + desired * 0.15f
            if (kotlin.math.abs(deck.syncCorrection - previous) >= 0.0005f) applyDeckSpeed(index)
        }
    }

    private fun applyAllDeckSpeeds() {
        decks.indices.forEach { applyDeckSpeed(it) }
    }

    private fun applyDeckVolumes() {
        NativeAudioBridge.nativeSetMasterGain(masterGain)
        NativeAudioBridge.nativeSetCrossfader(crossfader)
        val leftGain = cos(crossfader * Math.PI / 2.0).toFloat()
        val rightGain = sin(crossfader * Math.PI / 2.0).toFloat()
        decks.forEachIndexed { index, deck ->
            NativeAudioBridge.nativeSetDeckGain(index, deck.gain)
            val crossGain = if (index == 0 || index == 2) leftGain else rightGain
            if (!deck.audioMode) {
                try { deck.player.volume = (deck.gain * masterGain * crossGain).coerceIn(0f, 1f) }
                catch (_: IllegalStateException) { }
            }
        }
    }

    private fun loadSampler(index: Int, uri: Uri) {
        val pad = samplerPads[index]
        pad.mediaUri = uri
        sessionPrefs.edit().putString("sampler_uri_$index", uri.toString()).apply()
        try { pad.player?.release() } catch (_: Exception) { }
        pad.player = null
        pad.ready = false
        pad.name = getDisplayName(uri)
        val player = MediaPlayer()
        pad.player = player
        try {
            player.setDataSource(this, uri)
            player.setOnPreparedListener {
                pad.ready = true
                pad.button?.text = "PAD ${index + 1}\nPLAY"
                toast("Sample loaded into Pad ${index + 1}.")
            }
            player.setOnCompletionListener {
                try { it.seekTo(0) } catch (_: Exception) { }
            }
            player.setOnErrorListener { _, _, _ ->
                pad.ready = false
                pad.button?.text = "PAD ${index + 1}\nERROR"
                toast("This sample could not be decoded.")
                true
            }
            player.prepareAsync()
            pad.button?.text = "PAD ${index + 1}\nLOADING"
        } catch (_: Exception) {
            try { player.release() } catch (_: Exception) { }
            pad.player = null
            pad.button?.text = "PAD ${index + 1}\nLOAD"
            toast("Could not load this sample.")
        }
    }

    private fun playSampler(index: Int) {
        val pad = samplerPads[index]
        val player = pad.player
        if (!pad.ready || player == null) {
            openSamplerPicker(index)
            return
        }
        try {
            player.seekTo(0)
            player.start()
        } catch (_: Exception) {
            toast("Reload this sampler pad and try again.")
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun formatTime(milliseconds: Long): String {
        if (milliseconds < 0L || milliseconds == C.TIME_UNSET) return "--:--"
        val seconds = (milliseconds / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(seconds / 60L, seconds % 60L)
    }

    override fun onDestroy() {
        saveSessionState()
        mainHandler.removeCallbacks(progressTask)
        decks.forEachIndexed { index, deck ->
            try { deck.decoder?.stop() } catch (_: Exception) { }
            NativeAudioBridge.nativeSetDeckPlaying(index, false)
            try { deck.player.release() } catch (_: Exception) { }
            try { deck.equalizer?.release() } catch (_: Exception) { }
            try { deck.reverb?.release() } catch (_: Exception) { }
            try { deck.bassBoost?.release() } catch (_: Exception) { }
        }
        try { mixRecorder?.stop() } catch (_: Exception) { }
        mixRecorder = null
        samplerPads.forEach { try { it.player?.release() } catch (_: Exception) { } }
        try { NativeAudioBridge.nativeStopEngine() } catch (_: Exception) { }
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_DECK_MEDIA = 4102
        private const val REQUEST_SAMPLER_BASE = 4200
        private const val REQUEST_RECORD_OUTPUT = 4300
    }
}
