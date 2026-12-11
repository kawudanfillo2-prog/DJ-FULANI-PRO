@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.djfulanipro

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.view.WindowManager
import android.text.style.ForegroundColorSpan
import android.text.Spanned
import android.text.SpannableString
import android.graphics.Typeface
import android.content.res.ColorStateList
import android.content.pm.ActivityInfo
import android.content.ClipData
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
import android.view.DragEvent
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
import androidx.documentfile.provider.DocumentFile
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
        val syncButton: Button,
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
        var beatTimesMs: LongArray = longArrayOf(),
        var downbeatTimesMs: LongArray = longArrayOf(),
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
    private val browserPrefs by lazy { getSharedPreferences("dj_fulani_browser", MODE_PRIVATE) }
    private var mixRecorder: MixRecorder? = null
    private val deckViews = ArrayList<View>(4)
    private var pageHost: LinearLayout? = null
    private var recordButton: Button? = null
    private var dualWaveformView: DualWaveformView? = null
    private var activePage = "WORKSPACE"
    private val deckTimeLabels = arrayOfNulls<TextView>(4)
    private var activeEqDeck = 0
    private var mixerEqHost: LinearLayout? = null
    private var mixerDeckAButton: Button? = null
    private var mixerDeckBButton: Button? = null
    private val workspaceModuleIds = listOf("WAVEFORM", "DECK_A", "DECK_B", "SAMPLER", "CUES", "TOOLS")
    private val workspaceModuleTitles = mapOf(
        "WAVEFORM" to "DUAL WAVEFORM",
        "DECK_A" to "DECK A",
        "DECK_B" to "DECK B",
        "SAMPLER" to "PERFORMANCE SAMPLER",
        "CUES" to "HOT CUES",
        "TOOLS" to "MEDIA TOOLS"
    )
    private var workspaceOrder = mutableListOf("WAVEFORM", "DECK_A", "DECK_B", "SAMPLER", "TOOLS", "CUES")
    private var hiddenWorkspaceModules = mutableSetOf("CUES")
    private var workspaceHost: LinearLayout? = null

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
                deckTimeLabels.getOrNull(index)?.text = formatDeckTime(position)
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
                if (playing) deck.playButton.text = "Ⅱ\nPAUSE"
            }
            maintainSyncLock()
            mainHandler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.statusBarColor = Color.rgb(5, 9, 16)
        window.navigationBarColor = Color.rgb(5, 9, 16)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        val audioReady = try { NativeAudioBridge.nativeStartEngine() } catch (_: Exception) { false }
        if (!audioReady) Toast.makeText(this, "Native audio engine could not start on this device.", Toast.LENGTH_LONG).show()
        buildConsole()
        mainHandler.post(progressTask)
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

    private fun button(text: String, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 10f
            minHeight = dp(34)
            setPadding(dp(5), 0, dp(5), 0)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.rgb(20, 31, 47))
                cornerRadius = dp(9).toFloat()
                setStroke(dp(1), Color.rgb(39, 157, 219))
            }
            setOnClickListener { action() }
        }

    private fun consoleButton(text: String, accent: Int = BLUE, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text; isAllCaps = false; textSize = 9f
            minHeight = dp(34); setPadding(dp(4), 0, dp(4), 0); setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.rgb(14, 23, 37)); cornerRadius = dp(7).toFloat()
                setStroke(dp(1), accent)
            }
            setOnClickListener { action() }
        }

    private fun setConsoleSeekColors(seek: SeekBar, accent: Int) {
        seek.progressTintList = ColorStateList.valueOf(accent)
        seek.thumbTintList = ColorStateList.valueOf(Color.rgb(230, 237, 247))
        seek.progressBackgroundTintList = ColorStateList.valueOf(Color.rgb(48, 60, 78))
    }

    private fun buildConsole() {
        decks.clear()
        deckViews.clear()
        deckTimeLabels.fill(null)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(3), dp(4), dp(3))
            setBackgroundColor(Color.rgb(5, 9, 16))
            clipChildren = false
        }
        root.addView(createVirtualHeader(), LinearLayout.LayoutParams(-1, dp(48)))
        val decksRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
        }
        decksRow.addView(createDeck(0), LinearLayout.LayoutParams(0, -1, 1.08f))
        decksRow.addView(createVirtualMixerPanel(), LinearLayout.LayoutParams(dp(188), -1))
        decksRow.addView(createDeck(1), LinearLayout.LayoutParams(0, -1, 1.08f))
        root.addView(decksRow, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(createBottomToolbar(), LinearLayout.LayoutParams(-1, dp(60)))
        setContentView(root)
    }

    private fun createVirtualHeader(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            setBackgroundColor(Color.rgb(7, 12, 21))
        }
        header.addView(consoleButton("☰", Color.rgb(105, 126, 154)) { showVirtualToolsDialog() },
            LinearLayout.LayoutParams(dp(43), dp(40)))
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_dj_fulani_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(38), dp(38)).apply { setMargins(dp(6), 0, dp(4), 0) })
        val brand = TextView(this).apply {
            text = SpannableString("DJ FULANI PRO").apply {
                setSpan(ForegroundColorSpan(Color.WHITE), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(Color.rgb(255, 220, 0)), 3, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(Color.rgb(245, 36, 54)), 10, 13, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            textSize = 19f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL; maxLines = 1
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(42), 1f))
        header.addView(consoleButton("♛ VIRTUAL DJ STYLE", Color.rgb(54, 72, 98)) {
            toast("DJ FULANI PRO • Two-deck Virtual DJ console.")
        }, LinearLayout.LayoutParams(dp(164), dp(38)).apply { setMargins(dp(5), 0, dp(5), 0) })
        header.addView(consoleButton("▣", BLUE) { showBrowserDialog() }, LinearLayout.LayoutParams(dp(38), dp(36)))
        header.addView(consoleButton("⚙", Color.rgb(126, 145, 171)) { showSettingsDialog() }, LinearLayout.LayoutParams(dp(38), dp(36)))
        header.addView(consoleButton("▥", RED) {
            startActivity(Intent(this, StemSeparationActivity::class.java))
        }, LinearLayout.LayoutParams(dp(42), dp(40)))
        return header
    }

    private fun createVirtualMixerPanel(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(3), dp(2), dp(3), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.rgb(14, 21, 33)); cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.rgb(45, 62, 84))
            }
        }
        panel.addView(label("MIXER", 11f, Color.rgb(180, 199, 221)).apply {
            gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(-1, dp(20)))
        val deckSelect = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        }
        mixerDeckAButton = consoleButton("A", BLUE) { selectMixerDeck(0) }
        mixerDeckBButton = consoleButton("B", RED) { selectMixerDeck(1) }
        deckSelect.addView(mixerDeckAButton, LinearLayout.LayoutParams(0, dp(32), 1f))
        deckSelect.addView(consoleButton("🎧", Color.rgb(88, 112, 145)) {
            returnToCue(activeEqDeck)
        }, LinearLayout.LayoutParams(0, dp(38), 1f))
        deckSelect.addView(mixerDeckBButton, LinearLayout.LayoutParams(0, dp(38), 1f))
        panel.addView(deckSelect)
        mixerEqHost = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        }
        panel.addView(mixerEqHost, LinearLayout.LayoutParams(-1, dp(70)))
        refreshMixerEqControls()

        val faderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }
        faderRow.addView(createChannelFader(0, BLUE), LinearLayout.LayoutParams(0, -1, 1f))
        faderRow.addView(createLedMeter(), LinearLayout.LayoutParams(dp(25), -1))
        faderRow.addView(createChannelFader(1, RED), LinearLayout.LayoutParams(0, -1, 1f))
        panel.addView(faderRow, LinearLayout.LayoutParams(-1, 0, 1f))

        panel.addView(label("MASTER", 7f, Color.rgb(170, 188, 210)).apply { gravity = Gravity.CENTER })
        val masterSeek = SeekBar(this).apply { max = 100; progress = 90; setPadding(dp(2), 0, dp(2), 0) }
        setConsoleSeekColors(masterSeek, Color.rgb(56, 190, 220))
        masterSeek.setOnSeekBarChangeListener(simpleSeek {
            masterGain = it / 100f; applyDeckVolumes()
        })
        panel.addView(masterSeek, LinearLayout.LayoutParams(-1, dp(20)))
        panel.addView(label("CROSSFADER", 7f, Color.rgb(52, 198, 255)).apply { gravity = Gravity.CENTER })
        val crossSeek = SeekBar(this).apply { max = 100; progress = 50; setPadding(dp(2), 0, dp(2), 0) }
        setConsoleSeekColors(crossSeek, Color.rgb(50, 190, 245))
        crossSeek.setOnSeekBarChangeListener(simpleSeek {
            crossfader = it / 100f; applyDeckVolumes()
        })
        panel.addView(crossSeek, LinearLayout.LayoutParams(-1, dp(22)))
        return panel
    }

    private fun createChannelFader(index: Int, accent: Int): View {
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        }
        holder.addView(label(if (index == 0) "A VOL" else "B VOL", 9f, accent).apply {
            gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD
        })
        val fader = VerticalFaderView(this, accent, 100,
            initialProgress = (decks.getOrNull(index)?.gain?.times(100f)?.toInt() ?: 82).coerceIn(0, 100)
        ) { value ->
            val deck = decks.getOrNull(index) ?: return@VerticalFaderView
            deck.gain = value / 100f; applyDeckVolumes()
        }
        holder.addView(fader, LinearLayout.LayoutParams(dp(46), 0, 1f))
        return holder
    }

    private fun createLedMeter(): View = TextView(this).apply {
        text = "▮\n▮\n▮\n▮\n▮\n▮\n▮\n▮"
        textSize = 11f; setTextColor(Color.rgb(36, 225, 95))
        gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD
    }

    private fun selectMixerDeck(index: Int) {
        activeEqDeck = index.coerceIn(0, 1)
        mixerDeckAButton?.alpha = if (activeEqDeck == 0) 1f else 0.45f
        mixerDeckBButton?.alpha = if (activeEqDeck == 1) 1f else 0.45f
        refreshMixerEqControls()
    }

    private fun refreshMixerEqControls() {
        val host = mixerEqHost ?: return
        host.removeAllViews()
        val accent = if (activeEqDeck == 0) BLUE else RED
        listOf("LOW" to 80f, "MID" to 1000f, "HIGH" to 8000f).forEach { (name, frequency) ->
            host.addView(VirtualKnobView(this, name, accent) { progress ->
                setEqBand(activeEqDeck, frequency, progress)
            }, LinearLayout.LayoutParams(0, -1, 1f))
        }
    }

    private fun createBottomToolbar(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(1), dp(3), dp(1), dp(2))
            setBackgroundColor(Color.rgb(11, 18, 29))
        }
        fun tile(icon: String, title: String, accent: Int = Color.rgb(65, 83, 108),
                  action: () -> Unit): Button = consoleButton("$icon\n$title", accent, action).apply {
            textSize = 8f; minHeight = dp(62); maxLines = 3
            setPadding(dp(1), dp(1), dp(1), dp(1))
            background = GradientDrawable().apply {
                setColor(Color.rgb(15, 23, 36)); cornerRadius = dp(7).toFloat()
                setStroke(dp(1), accent)
            }
        }
        val items = listOf(
            tile("★", "HOT CUES") { showHotCueDialog() },
            tile("▦", "SAMPLER") { showSamplerDialog() },
            tile("▥", "EFFECTS") { showEffectsDialog() },
            tile("⚒", "TOOLS") { showVirtualToolsDialog() },
            tile("⌃", "MORE\nCONTROLS", BLUE) { showMoreControlsDialog() },
            tile("▱", "BROWSER") { showBrowserDialog() },
            tile("●", "RECORD", RED) { toggleRecording() },
            tile("⚙", "SETTINGS") { showSettingsDialog() },
            tile("⏻", "EXIT", Color.rgb(105, 118, 137)) { finish() }
        )
        items.forEachIndexed { index, view ->
            if (index == 4) view.background = GradientDrawable().apply {
                setColor(Color.rgb(6, 50, 145)); cornerRadius = dp(8).toFloat()
                setStroke(dp(2), Color.rgb(0, 170, 255))
            }
            row.addView(view, LinearLayout.LayoutParams(0, -1,
                if (index == 4) 1.18f else 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) })
        }
        recordButton = items[6]
        return row
    }

    private fun showBrowserDialog() {
        AlertDialog.Builder(this).setTitle("IN-APP MUSIC BROWSER")
            .setItems(arrayOf("BROWSE FOLDERS • LOAD TO DECK A", "BROWSE FOLDERS • LOAD TO DECK B")) { _, which ->
                openDeckPicker(which)
            }
            .setNegativeButton("CANCEL", null).show()
    }

    private fun chooseDeck(title: String, action: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title)
            .setItems(arrayOf("DECK A", "DECK B")) { _, which -> action(which) }
            .setNegativeButton("CANCEL", null).show()
    }

    private fun showHotCueDialog() {
        chooseDeck("HOT CUES") { deckIndex ->
            AlertDialog.Builder(this).setTitle("DECK ${'A' + deckIndex} • HOT CUES")
                .setItems(arrayOf("HOT CUE 1", "HOT CUE 2", "HOT CUE 3", "HOT CUE 4")) { _, cue ->
                    useHotCue(deckIndex, cue)
                }.show()
        }
    }

    private fun showSamplerDialog() {
        AlertDialog.Builder(this).setTitle("PERFORMANCE SAMPLER")
            .setView(createSamplerSection()).setPositiveButton("DONE", null).show()
    }

    private fun showEffectsDialog() {
        chooseDeck("EFFECTS") { index ->
            AlertDialog.Builder(this).setTitle("DECK ${'A' + index} • EFFECTS")
                .setItems(arrayOf("REVERB / ECHO ON-OFF", "BASS BOOST ON-OFF")) { _, which ->
                    if (which == 0) toggleReverb(index) else toggleBassBoost(index)
                }.show()
        }
    }

    private fun showVirtualToolsDialog() {
        AlertDialog.Builder(this).setTitle("DJ FULANI PRO • TOOLS")
            .setItems(arrayOf("VIDEO DJ", "STEM SEPARATION", "BPM / BEAT ANALYSIS", "AUDIO SETTINGS")) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, VideoDjActivity::class.java))
                    1 -> startActivity(Intent(this, StemSeparationActivity::class.java))
                    2 -> chooseDeck("AUTO BPM ANALYSIS") { analyzeBpm(it) }
                    3 -> showSettingsDialog()
                }
            }.show()
    }

    private fun showMoreControlsDialog() {
        chooseDeck("MORE CONTROLS") { index ->
            val commands = arrayOf("AUTO BPM", "SET BPM", "SET MASTER DECK", "SET CUE POINT",
                "SET BEAT / DOWNBEAT", "RETURN TO CUE", "STOP / REWIND", "4-BEAT LOOP ON / OFF",
                "LOOP OFF", "HOT CUE 1", "HOT CUE 2", "HOT CUE 3", "HOT CUE 4",
                "REVERB / ECHO", "BASS BOOST", "PITCH RESET")
            AlertDialog.Builder(this).setTitle("DECK ${'A' + index} • ADVANCED CONTROLS")
                .setItems(commands) { _, which ->
                    when (which) {
                        0 -> analyzeBpm(index)
                        1 -> editBpm(index)
                        2 -> setMasterDeck(index)
                        3 -> setCue(index)
                        4 -> setBeatZero(index)
                        5 -> returnToCue(index)
                        6 -> stopDeck(index)
                        7 -> toggleLoop(index)
                        8 -> deckLoopOff(index)
                        in 9..12 -> useHotCue(index, which - 9)
                        13 -> toggleReverb(index)
                        14 -> toggleBassBoost(index)
                        15 -> { decks[index].pitchPercent = 0f; applyDeckSpeed(index); toast("Pitch reset to 0%.") }
                    }
                }.show()
        }
    }

    private fun showSettingsDialog() {
        AlertDialog.Builder(this).setTitle("DJ FULANI PRO • SETTINGS")
            .setView(createSettingsPage()).setPositiveButton("DONE", null).show()
    }

    private fun formatDeckTime(milliseconds: Long): String {
        if (milliseconds < 0L) return "00:00.0"
        val tenths = milliseconds / 100L
        return "%02d:%02d.%d".format(tenths / 600L, (tenths / 10L) % 60L, tenths % 10L)
    }

    private fun showModeMenu() {
        val choices = arrayOf("CUSTOM WORKSPACE", "CLASSIC TWO-DECK", "FOUR-DECK PRO", "SETTINGS")
        AlertDialog.Builder(this)
            .setTitle("DJ FULANI PRO")
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> showPage("WORKSPACE")
                    1 -> showPage("CLASSIC")
                    2 -> showPage("4 DECK")
                    3 -> showPage("SETTINGS")
                }
            }
            .show()
    }

    private fun addDeckToRow(row: LinearLayout, index: Int) {
        val deckView = deckViews[index]
        (deckView.parent as? ViewGroup)?.removeView(deckView)
        row.addView(
            deckView,
            LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            }
        )
    }

    private fun showPage(page: String) {
        activePage = page
        val host = pageHost ?: return
        host.removeAllViews()
        when (page) {
            "WORKSPACE" -> renderWorkspace(host)
            "CLASSIC" -> {
                host.addView(label("CLASSIC • TWO-DECK PERFORMANCE", 11f, Color.rgb(42, 194, 255)))
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (index in 0..1) addDeckToRow(row, index)
                host.addView(row)
            }
            "4 DECK" -> {
                host.addView(label("FOUR-DECK PERFORMANCE MODE", 11f, Color.rgb(42, 194, 255)))
                for (rowIndex in 0..1) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    for (column in 0..1) {
                        val index = rowIndex * 2 + column
                        addDeckToRow(row, index)
                    }
                    host.addView(row)
                }
            }
            "WAVEFORM" -> host.addView(createDualWaveformPage())
            "MIXER" -> {
                host.addView(label("MIXER • EQ / FILTER / MASTER", 11f, Color.rgb(42, 194, 255)))
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (index in 0..1) addDeckToRow(row, index)
                host.addView(row)
            }
            "SAMPLER" -> host.addView(createSamplerSection())
            "CUE" -> host.addView(createCuePage())
            "SETTINGS" -> host.addView(createSettingsPage())
            else -> host.addView(label("Choose a DJ mode.", 14f))
        }
    }


    private fun loadWorkspacePreferences() {
        val prefs = getSharedPreferences("dj_fulani_workspace", MODE_PRIVATE)
        val savedOrder = prefs.getString("module_order", null)
        if (!savedOrder.isNullOrBlank()) {
            val parsed = savedOrder.split(",").filter { it in workspaceModuleIds }
            workspaceOrder = (parsed + workspaceModuleIds.filterNot { it in parsed }).toMutableList()
        }
        hiddenWorkspaceModules = prefs.getStringSet("hidden_modules", setOf("CUES"))
            ?.filter { it in workspaceModuleIds }?.toMutableSet() ?: mutableSetOf("CUES")
    }

    private fun saveWorkspacePreferences() {
        getSharedPreferences("dj_fulani_workspace", MODE_PRIVATE).edit()
            .putString("module_order", workspaceOrder.joinToString(","))
            .putStringSet("hidden_modules", hiddenWorkspaceModules.toSet())
            .apply()
    }

    private fun showWorkspaceLayoutDialog() {
        val labels = workspaceModuleIds.map { workspaceModuleTitles[it] ?: it }.toTypedArray()
        val checked = BooleanArray(workspaceModuleIds.size) { index ->
            workspaceModuleIds[index] !in hiddenWorkspaceModules
        }
        AlertDialog.Builder(this)
            .setTitle("CUSTOMIZE WORKSPACE")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val id = workspaceModuleIds[which]
                if (isChecked) hiddenWorkspaceModules.remove(id) else hiddenWorkspaceModules.add(id)
            }
            .setPositiveButton("SAVE LAYOUT") { _, _ ->
                saveWorkspacePreferences()
                if (activePage == "WORKSPACE") showPage("WORKSPACE")
            }
            .setNegativeButton("CANCEL", null)
            .setNeutralButton("RESET") { _, _ ->
                workspaceOrder = mutableListOf("WAVEFORM", "DECK_A", "DECK_B", "SAMPLER", "TOOLS", "CUES")
                hiddenWorkspaceModules = mutableSetOf("CUES")
                saveWorkspacePreferences()
                if (activePage == "WORKSPACE") showPage("WORKSPACE")
            }
            .show()
    }

    private fun moveWorkspaceModule(moduleId: String, delta: Int) {
        val from = workspaceOrder.indexOf(moduleId)
        val to = (from + delta).coerceIn(0, workspaceOrder.lastIndex)
        if (from < 0 || from == to) return
        val item = workspaceOrder.removeAt(from)
        workspaceOrder.add(to, item)
        saveWorkspacePreferences()
        if (activePage == "WORKSPACE") showPage("WORKSPACE")
    }

    private fun showWorkspacePanelMenu(moduleId: String) {
        val from = workspaceOrder.indexOf(moduleId)
        val choices = arrayListOf<String>()
        val actions = arrayListOf<Int>()
        if (from > 0) { choices.add("MOVE UP"); actions.add(-1) }
        if (from in 0 until workspaceOrder.lastIndex) { choices.add("MOVE DOWN"); actions.add(1) }
        choices.add("HIDE PANEL")
        actions.add(2)
        AlertDialog.Builder(this)
            .setTitle(workspaceModuleTitles[moduleId] ?: moduleId)
            .setItems(choices.toTypedArray()) { _, which ->
                when (actions[which]) {
                    -1 -> moveWorkspaceModule(moduleId, -1)
                    1 -> moveWorkspaceModule(moduleId, 1)
                    2 -> {
                        hiddenWorkspaceModules.add(moduleId)
                        saveWorkspacePreferences()
                        showPage("WORKSPACE")
                    }
                }
            }
            .show()
    }

    private fun renderWorkspace(host: LinearLayout) {
        workspaceHost = host
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setBackgroundColor(Color.rgb(12, 23, 38))
        }
        toolbar.addView(label("DJ WORKSPACE • PERSONAL LAYOUT", 11f, Color.rgb(42, 194, 255)),
            LinearLayout.LayoutParams(0, dp(36), 1f))
        toolbar.addView(button("EDIT") { showWorkspaceLayoutDialog() })
        host.addView(toolbar)

        workspaceOrder.filterNot { it in hiddenWorkspaceModules }.forEach { moduleId ->
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(5), dp(4), dp(5), dp(5))
                setBackgroundColor(Color.rgb(16, 27, 42))
            }
            val head = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val handle = label("☰  ${workspaceModuleTitles[moduleId] ?: moduleId}", 11f,
                Color.rgb(80, 205, 255)).apply {
                setPadding(dp(6), dp(5), dp(6), dp(5))
            }
            head.addView(handle, LinearLayout.LayoutParams(0, dp(34), 1f))
            head.addView(button("⋮") { showWorkspacePanelMenu(moduleId) })
            panel.addView(head)
            panel.addView(createWorkspaceModule(moduleId))
            panel.setOnDragListener { _, event ->
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED -> event.localState is String
                    DragEvent.ACTION_DRAG_ENTERED -> {
                        panel.alpha = 0.72f
                        true
                    }
                    DragEvent.ACTION_DRAG_EXITED -> {
                        panel.alpha = 1f
                        true
                    }
                    DragEvent.ACTION_DROP -> {
                        val draggedId = event.localState as? String
                        if (draggedId != null && draggedId != moduleId) {
                            val oldIndex = workspaceOrder.indexOf(draggedId)
                            val targetIndex = workspaceOrder.indexOf(moduleId)
                            if (oldIndex >= 0 && targetIndex >= 0) {
                                workspaceOrder.removeAt(oldIndex)
                                val insertIndex = if (oldIndex < targetIndex) targetIndex - 1 else targetIndex
                                workspaceOrder.add(insertIndex.coerceIn(0, workspaceOrder.size), draggedId)
                                saveWorkspacePreferences()
                                showPage("WORKSPACE")
                            }
                        }
                        true
                    }
                    DragEvent.ACTION_DRAG_ENDED -> {
                        panel.alpha = 1f
                        true
                    }
                    else -> true
                }
            }
            handle.setOnLongClickListener {
                val clip = ClipData.newPlainText("workspace-module", moduleId)
                panel.startDragAndDrop(clip, View.DragShadowBuilder(panel), moduleId, 0)
            }
            host.addView(panel, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(4), 0, dp(4)) })
        }
        if (workspaceOrder.all { it in hiddenWorkspaceModules }) {
            host.addView(label("No panels are visible. Tap EDIT to add panels.", 12f, Color.LTGRAY))
        }
    }

    private fun createWorkspaceModule(moduleId: String): View {
        return when (moduleId) {
            "WAVEFORM" -> createDualWaveformPage()
            "DECK_A" -> createDeckWorkspaceView(0)
            "DECK_B" -> createDeckWorkspaceView(1)
            "SAMPLER" -> createSamplerSection()
            "CUES" -> createCuePage()
            "TOOLS" -> createWorkspaceTools()
            else -> label("Unknown workspace panel.", 10f, Color.LTGRAY)
        }
    }

    private fun createDeckWorkspaceView(index: Int): View {
        val deckView = deckViews[index]
        (deckView.parent as? ViewGroup)?.removeView(deckView)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(deckView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    private fun createWorkspaceTools(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setBackgroundColor(Color.rgb(8, 15, 25))
        }
        panel.addView(label("MEDIA & EXTRA TOOLS", 10f, Color.rgb(42, 194, 255)))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("LOAD DECK A") { openDeckPicker(0) },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        row.addView(button("LOAD DECK B") { openDeckPicker(1) },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        panel.addView(row)
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tools.addView(button("VIDEO DJ") {
            startActivity(Intent(this@MainActivity, VideoDjActivity::class.java))
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        tools.addView(button("STEM SEPARATOR") {
            startActivity(Intent(this@MainActivity, StemSeparationActivity::class.java))
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        panel.addView(tools)
        return panel
    }

    private fun createDualWaveformPage(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 13, 22))
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
        panel.addView(label("DUAL WAVEFORM • DECK A / DECK B", 12f,
            Color.rgb(42, 194, 255)))
        val wave = DualWaveformView(this)
        dualWaveformView = wave
        val waveHeight = (resources.displayMetrics.heightPixels * 0.43f).toInt().coerceAtLeast(dp(250))
        panel.addView(wave, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, waveHeight
        ))
        for (index in 0..1) {
            val deck = decks.getOrNull(index)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(label("DECK ${'A' + index}", 10f,
                if (index == 0) Color.rgb(0, 190, 255) else Color.rgb(255, 75, 110)),
                LinearLayout.LayoutParams(0, dp(40), 1f))
            row.addView(button("LOAD") { openDeckPicker(index) })
            row.addView(button("PLAY / PAUSE") { toggleDeck(index) })
            row.addView(button("AUTO BPM") { analyzeBpm(index) })
            panel.addView(row)
            if (deck != null) {
                val duration = if (deck.audioMode) deck.durationMs else deck.player.duration
                val pos = currentPositionMs(index)
                val frac = if (duration > 0L) pos.toFloat() / duration else 0f
                wave.setDeckData(index, deck.waveformData, frac, deck.title.text.toString())
            }
        }
        return panel
    }

    private fun createCuePage(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setBackgroundColor(Color.rgb(15, 24, 38))
        }
        panel.addView(label("PERFORMANCE CUES • HOT CUE / SLICE READY", 12f,
            Color.rgb(42, 194, 255)))
        for (deckIndex in 0..1) {
            panel.addView(label("DECK ${'A' + deckIndex}", 10f, Color.LTGRAY))
            val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (cue in 0..3) {
                row1.addView(button("HOT CUE ${cue + 1}") { useHotCue(deckIndex, cue) },
                    LinearLayout.LayoutParams(0, dp(58), 1f).apply {
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    })
            }
            panel.addView(row1)
            panel.addView(button("SET BEAT / DOWNBEAT") { setBeatZero(deckIndex) })
        }
        panel.addView(label("SLICE mode is not implemented yet; these pads are real hot-cue points.", 9f, Color.LTGRAY))
        return panel
    }

    private fun createSettingsPage(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundColor(Color.rgb(15, 24, 38))
        }
        panel.addView(label("DJ FULANI PRO • SETTINGS", 16f, Color.WHITE))
        panel.addView(label("AUDIO ENGINE", 11f, Color.rgb(42, 194, 255)))
        panel.addView(label("Shared Oboe output • stereo • low-latency mode with device fallback", 10f, Color.LTGRAY))
        panel.addView(label("TEMPO ENGINE", 11f, Color.rgb(42, 194, 255)))
        panel.addView(label("SoundTouch time-stretch • tempo changes preserve pitch", 10f, Color.LTGRAY))
        panel.addView(label("RECORDING", 11f, Color.rgb(42, 194, 255)))
        panel.addView(label("Master-output WAV recording is available from the REC button.", 10f, Color.LTGRAY))
        panel.addView(label("VIDEO DJ", 11f, Color.rgb(42, 194, 255)))
        panel.addView(label("Video playback uses a separate screen and the phone's supported decoders.", 10f, Color.LTGRAY))
        panel.addView(label("STEM SEPARATION", 11f, Color.rgb(42, 194, 255)))
        panel.addView(label("Demucs v4.1.0 • 6 stems • 55 MB model downloaded on demand; substantial RAM is needed during separation.", 10f, Color.LTGRAY))
        panel.addView(button("OPEN STEM SEPARATOR") {
            startActivity(Intent(this, StemSeparationActivity::class.java))
        })
        panel.addView(button("RESTART AUDIO ENGINE") {
            val ok = try { NativeAudioBridge.nativeStartEngine() } catch (_: Exception) { false }
            toast(if (ok) "Audio engine ready." else "Audio engine could not start.")
        })
        return panel
    }

    private fun createTransportStrip(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(4), dp(5), dp(4))
            setBackgroundColor(Color.rgb(22, 28, 39))
        }
        panel.addView(label("QUICK DECK CONTROL", 9f, Color.rgb(48, 160, 255)))
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(button("LOAD A") { openDeckPicker(0) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        controls.addView(button("PLAY A") { toggleDeck(0) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        controls.addView(button("SYNC B") { syncDeck(1) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        controls.addView(button("PLAY B") { toggleDeck(1) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        controls.addView(button("LOAD B") { openDeckPicker(1) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        panel.addView(controls)
        return panel
    }

    private fun createDeck(index: Int): View {
        val isLeft = index == 0
        val accent = if (isLeft) BLUE else RED
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(3), dp(3), dp(3), dp(3))
            setBackgroundColor(Color.rgb(13, 21, 34))
        }
        val trackCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(7), dp(5), dp(7), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.rgb(7, 13, 23)); cornerRadius = dp(8).toFloat()
                setStroke(dp(1), accent)
            }
        }
        val title = label("NO TRACK LOADED", 13f, Color.WHITE).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
        }
        val timeLabel = label("00:00.0", 18f, accent).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL; typeface = Typeface.DEFAULT_BOLD
        }
        deckTimeLabels[index] = timeLabel
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(title, LinearLayout.LayoutParams(0, dp(22), 1f))
        top.addView(timeLabel, LinearLayout.LayoutParams(dp(77), dp(22)))
        trackCard.addView(top)

        val status = label(if (isLeft) "DECK A • READY" else "DECK B • READY", 8f, accent).apply { maxLines = 1 }
        val bpmButton = consoleButton("BPM --", accent) { editBpm(index) }.apply { textSize = 8f }
        val masterButton = consoleButton(if (isLeft) "MASTER" else "SET MASTER", accent) {
            setMasterDeck(index)
        }.apply { textSize = 7f }
        val loadButton = consoleButton("LOAD ▣", accent) { openDeckPicker(index) }.apply { textSize = 8f }
        val infoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        infoRow.addView(status, LinearLayout.LayoutParams(0, dp(22), 1f))
        infoRow.addView(bpmButton, LinearLayout.LayoutParams(dp(63), dp(23)))
        infoRow.addView(masterButton, LinearLayout.LayoutParams(dp(65), dp(23)))
        infoRow.addView(loadButton, LinearLayout.LayoutParams(dp(56), dp(23)))
        trackCard.addView(infoRow)

        val waveform = WaveformView(this, accent).apply {
            setBackgroundColor(Color.rgb(5, 10, 19))
            setWaveform(FloatArray(180) { i ->
                (0.24f + 0.68f * kotlin.math.abs(kotlin.math.sin(i * 0.37f)) *
                    (0.5f + 0.5f * kotlin.math.sin(i * 0.083f))).coerceIn(0.06f, 0.94f)
            })
        }
        trackCard.addView(waveform, LinearLayout.LayoutParams(-1, dp(38)))
        val seek = SeekBar(this).apply { max = 1000; progress = 0; setPadding(dp(1), 0, dp(1), 0) }
        setConsoleSeekColors(seek, accent)
        trackCard.addView(seek, LinearLayout.LayoutParams(-1, dp(12)))
        panel.addView(trackCard)

        val player = ExoPlayer.Builder(this).build()
        val sessionId = try {
            (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        } catch (_: Exception) { 0 }
        if (sessionId > 0) try { player.setAudioSessionId(sessionId) } catch (_: Exception) { }
        player.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false
        )
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.playWhenReady = false
        val videoView = PlayerView(this).apply {
            useController = false; controllerAutoShow = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            this.player = player; setShutterBackgroundColor(Color.BLACK); visibility = View.GONE
        }

        val jogArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(2), dp(3), dp(2), dp(3)); clipChildren = false
        }
        val turntable = TurntableView(this, accent).apply { setBackgroundColor(Color.rgb(7, 12, 20)) }
        val pitchPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        pitchPanel.addView(label("PITCH", 8f, Color.WHITE).apply { gravity = Gravity.CENTER })
        pitchPanel.addView(label("±8%", 8f, accent).apply { gravity = Gravity.CENTER })
        val pitchFader = VerticalFaderView(this, accent, maximum = 200, initialProgress = 100, neutralProgress = 100) { value ->
            if (index in decks.indices) {
                decks[index].pitchPercent = (value - 100) / 10f
                applyDeckSpeed(index)
            }
        }
        pitchPanel.addView(pitchFader, LinearLayout.LayoutParams(dp(45), 0, 1f))
        val syncButton = consoleButton("SYNC", accent) { syncDeck(index) }.apply { textSize = 8f }
        pitchPanel.addView(syncButton, LinearLayout.LayoutParams(-1, dp(32)))

        if (isLeft) {
            jogArea.addView(pitchPanel, LinearLayout.LayoutParams(dp(51), -1))
            jogArea.addView(turntable, LinearLayout.LayoutParams(0, -1, 1f))
        } else {
            jogArea.addView(turntable, LinearLayout.LayoutParams(0, -1, 1f))
            jogArea.addView(pitchPanel, LinearLayout.LayoutParams(dp(51), -1))
        }
        panel.addView(jogArea, LinearLayout.LayoutParams(-1, 0, 1f))

        val play = consoleButton("▶\nPLAY", accent) { toggleDeck(index) }.apply {
            textSize = 10f; minHeight = dp(46)
        }
        val cueButton = consoleButton("CUE", Color.rgb(96, 111, 132)) { returnToCue(index) }
        val loopButton = consoleButton("↻ LOOP", accent) { toggleLoop(index) }
        val setCueButton = consoleButton("⟲", Color.rgb(96, 111, 132)) { setCue(index) }
        val transport = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val transportViews = if (isLeft) listOf(play, cueButton, setCueButton, loopButton)
            else listOf(loopButton, setCueButton, cueButton, play)
        transportViews.forEach { view ->
            transport.addView(view, LinearLayout.LayoutParams(0, dp(43), 1f).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        panel.addView(transport, LinearLayout.LayoutParams(-1, dp(47)))
        panel.addView(videoView, LinearLayout.LayoutParams(-1, dp(62)))

        val deck = DeckUi(
            player = player, videoView = videoView, title = title, status = status,
            bpmButton = bpmButton, masterButton = masterButton, syncButton = syncButton, playButton = play,
            seek = seek, waveform = waveform, turntable = turntable, isMaster = index == 0
        )
        if (sessionId > 0) createDeckEffects(deck, sessionId)
        decks.add(deck)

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
                            deck.playButton.text = if (player.isPlaying) "Ⅱ\nPAUSE" else "▶\nPLAY"
                            deck.status.text = "READY • ${formatTime(player.duration)}"
                        }
                        applyDeckVolumes()
                    }
                    Player.STATE_ENDED -> { deck.playButton.text = "▶\nPLAY"; deck.status.text = "FINISHED" }
                    Player.STATE_IDLE -> if (!deck.loaded) deck.status.text = "READY • LOAD TRACK"
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                deck.playButton.text = if (isPlaying) "Ⅱ\nPAUSE" else "▶\nPLAY"
            }
            override fun onPlayerError(error: PlaybackException) {
                deck.loaded = false; deck.playButton.text = "▶\nPLAY"
                deck.status.text = "FORMAT / DECODER ERROR"
                Toast.makeText(this@MainActivity,
                    "This file format may not be supported by this phone.", Toast.LENGTH_LONG).show()
            }
        })
        return panel
    }

    private fun createEqControl(deckIndex: Int, name: String, frequency: Float): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        container.addView(label(name, 8f, Color.rgb(50, 205, 255)))
        val control = SeekBar(this).apply { max = 200; progress = 100 }
        control.setOnSeekBarChangeListener(simpleSeek { progress ->
            setEqBand(deckIndex, frequency, progress)
        })
        container.addView(control, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(26)
        ))
        return container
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

    private fun createMasterStrip(): View {
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(5), dp(7), dp(5))
            setBackgroundColor(Color.rgb(13, 22, 35))
        }
        val master = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        master.addView(label("MASTER VOL", 9f))
        val masterBar = SeekBar(this).apply { max = 100; progress = 90 }
        masterBar.setOnSeekBarChangeListener(simpleSeek {
            masterGain = it / 100f
            applyDeckVolumes()
        })
        master.addView(masterBar, LinearLayout.LayoutParams(dp(110), dp(28)))
        strip.addView(master)

        val cross = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, 0, 0)
        }
        cross.addView(label("CROSSFADER   A/C  ◀────●────▶  B/D", 9f,
            Color.rgb(45, 205, 255)))
        val crossBar = SeekBar(this).apply { max = 100; progress = 50 }
        crossBar.setOnSeekBarChangeListener(simpleSeek {
            crossfader = it / 100f
            applyDeckVolumes()
        })
        cross.addView(crossBar, LinearLayout.LayoutParams(0, dp(28), 1f))
        strip.addView(cross, LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        recordButton = button(if (mixRecorder == null) "REC" else "STOP REC") {
            toggleRecording()
        }
        strip.addView(recordButton, LinearLayout.LayoutParams(dp(88), dp(42)))
        return strip
    }

    private fun toggleRecording() {
        if (mixRecorder != null) {
            mixRecorder?.stop()
            mixRecorder = null
            recordButton?.text = "REC"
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

    private fun rebuildConsole() {
        recordButton?.text = if (mixRecorder == null) "REC" else "STOP REC"
    }

    private fun createSamplerSection(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(7), dp(7), dp(7))
            setBackgroundColor(Color.rgb(18, 28, 43))
        }
        panel.addView(label("PERFORMANCE SAMPLER • 8 PADS", 13f,
            Color.rgb(255, 205, 50)))
        panel.addView(label("Tap a pad to play. Hold a pad to load a sample.", 9f, Color.LTGRAY))
        for (row in 0..1) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (column in 0..3) {
                val index = row * 4 + column
                val pad = button("PAD ${index + 1}\nLOAD") { playSampler(index) }
                pad.setOnLongClickListener {
                    openSamplerPicker(index)
                    true
                }
                samplerPads[index].button = pad
                rowLayout.addView(pad, LinearLayout.LayoutParams(0, dp(52), 1f)
                    .apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            }
            panel.addView(rowLayout)
        }
        return panel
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
        val savedRoot = browserPrefs.getString(KEY_BROWSER_ROOT, null)
        if (savedRoot.isNullOrBlank()) {
            requestBrowserFolderAccess()
            return
        }
        val root = DocumentFile.fromTreeUri(this, Uri.parse(savedRoot))
        if (root == null || !root.canRead()) {
            browserPrefs.edit().remove(KEY_BROWSER_ROOT).apply()
            requestBrowserFolderAccess()
            return
        }
        showInAppFolder(root, root, emptyList())
    }

    private fun requestBrowserFolderAccess() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_BROWSER_TREE)
    }

    private fun showInAppFolder(
        root: DocumentFile,
        current: DocumentFile,
        parents: List<DocumentFile>
    ) {
        val folders = ArrayList<DocumentFile>()
        val mediaFiles = ArrayList<DocumentFile>()
        try {
            current.listFiles().forEach { item ->
                if (item.isDirectory && item.canRead()) folders.add(item)
                else if (item.isFile && item.canRead() && isPlayableMedia(item)) mediaFiles.add(item)
            }
        } catch (_: SecurityException) {
            toast("This folder cannot be read. Choose another folder.")
            return
        }
        folders.sortBy { it.name.orEmpty().lowercase() }
        mediaFiles.sortBy { it.name.orEmpty().lowercase() }
        val labels = ArrayList<String>()
        if (current.uri != root.uri) labels.add("⬆  ..  BACK TO PREVIOUS FOLDER")
        folders.forEach { labels.add("📁  " + (it.name ?: "Folder") + "/") }
        mediaFiles.forEach { file ->
            val size = if (file.length() > 0L) " • " + (file.length() / 1024) + " KB" else ""
            labels.add("♫  " + (file.name ?: "Audio file") + size)
        }
        if (labels.isEmpty()) labels.add("This folder has no audio/video files or subfolders.")
        val folderTitle = current.name ?: "Selected music folder"
        AlertDialog.Builder(this)
            .setTitle("DJ FULANI PRO • DECK " + ('A' + pendingDeck) + "\n" + folderTitle)
            .setItems(labels.toTypedArray()) { _, selected ->
                if (labels.size == 1 && labels[0].startsWith("This folder")) return@setItems
                var offset = 0
                if (current.uri != root.uri) {
                    if (selected == 0) {
                        val parent = parents.lastOrNull() ?: root
                        showInAppFolder(root, parent, parents.dropLast(1))
                        return@setItems
                    }
                    offset = 1
                }
                val relative = selected - offset
                when {
                    relative in folders.indices -> {
                        val next = folders[relative]
                        showInAppFolder(root, next, parents + current)
                    }
                    relative - folders.size in mediaFiles.indices -> {
                        val file = mediaFiles[relative - folders.size]
                        loadTrack(pendingDeck, file.uri)
                        toast("Loading " + (file.name ?: "track") + " into Deck " + ('A' + pendingDeck) + ".")
                    }
                }
            }
            .setNeutralButton("CHANGE ROOT FOLDER") { _, _ -> requestBrowserFolderAccess() }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun isPlayableMedia(file: DocumentFile): Boolean {
        val mime = file.type.orEmpty()
        if (mime.startsWith("audio/") || mime.startsWith("video/")) return true
        val name = file.name.orEmpty().lowercase()
        return name.endsWith(".mp3") || name.endsWith(".wav") ||
            name.endsWith(".flac") || name.endsWith(".m4a") ||
            name.endsWith(".aac") || name.endsWith(".ogg") ||
            name.endsWith(".opus") || name.endsWith(".mp4") ||
            name.endsWith(".mkv") || name.endsWith(".webm") ||
            name.endsWith(".3gp")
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
        if (requestCode == REQUEST_BROWSER_TREE) {
            if (resultCode != RESULT_OK) return
            val treeUri = data?.data ?: return
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            try {
                contentResolver.takePersistableUriPermission(treeUri, flags)
                browserPrefs.edit().putString(KEY_BROWSER_ROOT, treeUri.toString()).apply()
                val root = DocumentFile.fromTreeUri(this, treeUri)
                if (root != null) showInAppFolder(root, root, emptyList())
                else toast("Could not open the selected folder.")
            } catch (_: Exception) {
                toast("Folder permission could not be saved. Please choose the folder again.")
            }
            return
        }
        if (requestCode == REQUEST_RECORD_OUTPUT) {
            if (resultCode != RESULT_OK) return
            val recordUri = data?.data ?: return
            val recorder = MixRecorder(
                this, recordUri,
                onStopped = { bytes, droppedFrames ->
                    runOnUiThread {
                        mixRecorder = null
                        recordButton?.text = "REC"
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
                recordButton?.text = "STOP REC"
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
        deck.player.stop()
        deck.player.clearMediaItems()
        deck.loaded = false
        deck.durationMs = 0L
        deck.loopEnabled = false
        deck.syncEnabled = false
        deck.syncButton.text = "SYNC"
        deck.syncCorrection = 1f
        deck.bpm = 0f
        deck.beatTimesMs = longArrayOf()
        deck.downbeatTimesMs = longArrayOf()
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
                        deck.playButton.text = "▶\nPLAY"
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
        deck.status.text = "AI BEAT / DOWNBEAT ANALYSIS…"
        Thread {
            val result = try { BeatThisBpmAnalyzer.analyze(this, uri) } catch (_: Throwable) { null }
                ?: BpmAnalyzer.analyze(this, uri)
            runOnUiThread {
                if (isFinishing || index !in decks.indices || decks[index].analysisToken != token) return@runOnUiThread
                val current = decks[index]
                if (result == null) {
                    current.status.text = "BPM ANALYSIS FAILED • SET MANUALLY"
                    toast("Could not detect a reliable tempo. Try another section or enter BPM manually.")
                } else {
                    current.bpm = result.bpm
                    current.beatZeroMs = result.beatZeroMs
                    current.beatTimesMs = result.beatTimesMs
                    current.downbeatTimesMs = result.downbeatTimesMs
                    current.bpmButton.text = "BPM %.1f".format(result.bpm)
                    current.waveformData = result.waveform.copyOf()
                    current.waveform.setWaveform(result.waveform)
                    dualWaveformView?.setDeckData(index, result.waveform,
                        currentPositionMs(index).toFloat() / current.durationMs.coerceAtLeast(1L),
                        current.title.text.toString())
                    current.status.text = "%.1f BPM • %s • BEAT GRID READY".format(result.bpm, result.detector)
                    applyAllDeckSpeeds()
                    toast("Detected %.1f BPM on Deck %s • %d beats".format(result.bpm, 'A' + index, result.beatTimesMs.size))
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
            if (deck.audioPlaying) ensurePlayingDeckIsMaster(index)
            NativeAudioBridge.nativeSetDeckPlaying(index, deck.audioPlaying)
            deck.status.text = if (deck.audioPlaying) "PLAYING • SHARED MIXER" else "PAUSED"
            deck.playButton.text = if (deck.audioPlaying) "Ⅱ\nPAUSE" else "▶\nPLAY"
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
            ensurePlayingDeckIsMaster(index)
            deck.player.play()
            deck.status.text = "PLAYING"
            deck.playButton.text = "Ⅱ\nPAUSE"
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

    private fun ensurePlayingDeckIsMaster(index: Int) {
        val activeMaster = decks.indexOfFirst { deck ->
            deck.isMaster && deck.loaded &&
                (if (deck.audioMode) deck.audioPlaying else deck.player.isPlaying)
        }
        if (activeMaster < 0) setMasterDeck(index, announce = false)
    }

    private fun setMasterDeck(index: Int, announce: Boolean = true) {
        decks.forEachIndexed { i, deck ->
            deck.isMaster = i == index
            deck.masterButton.text = if (deck.isMaster) "MASTER" else "SET MASTER"
        }
        applyAllDeckSpeeds()
        if (announce) toast("Deck ${'A' + index} is the tempo master.")
    }

    private fun syncDeck(index: Int) {
        val target = decks[index]
        if (target.syncEnabled) {
            target.syncEnabled = false
            target.syncCorrection = 1f
            target.syncButton.text = "SYNC"
            target.status.text = "SYNC RELEASED • MANUAL TEMPO"
            applyDeckSpeed(index)
            toast("Deck ${'A' + index} sync lock released.")
            return
        }
        val masterIndex = decks.indexOfFirst { it.isMaster && it.loaded }
        if (masterIndex < 0 || masterIndex == index) {
            toast("Play the track you want to follow first, then tap SYNC on the other deck.")
            return
        }
        val master = decks[masterIndex]
        if (!master.loaded || !target.loaded || master.bpm <= 0f || target.bpm <= 0f) {
            toast("Load both tracks and detect BPM on both decks first.")
            return
        }
        val targetSpeed = TempoSyncMath.speedRatio(
            master.bpm, master.pitchPercent, target.bpm
        ) ?: run {
            toast("The BPM difference is too large for safe sync. Adjust pitch or BPM.")
            return
        }
        target.syncEnabled = true
        target.syncCorrection = 1f
        target.syncButton.text = "LOCKED"
        if (target.audioMode) NativeAudioBridge.nativeSetDeckSpeed(index, targetSpeed)
        else target.player.setPlaybackParameters(PlaybackParameters(targetSpeed, 1f))

        val masterPosition = currentPositionMs(masterIndex)
        val targetPosition = currentPositionMs(index)
        val aiGridAlignment = TempoSyncMath.alignUsingBeatGrids(
            masterPosition, master.beatTimesMs, targetPosition, target.beatTimesMs
        )
        val aligned = aiGridAlignment ?: TempoSyncMath.alignedTargetPositionMs(
            masterPositionMs = masterPosition,
            masterBeatZeroMs = master.beatZeroMs,
            masterBpm = master.bpm,
            targetPositionMs = targetPosition,
            targetBeatZeroMs = target.beatZeroMs,
            targetBpm = target.bpm
        ) ?: run {
            target.syncEnabled = false
            target.syncButton.text = "SYNC"
            toast("Could not calculate a reliable beat alignment.")
            return
        }
        if (target.audioMode) seekAudioDeck(index, aligned, target.audioPlaying)
        else target.player.seekTo(aligned)
        val masterEffectiveBpm = master.bpm * (1f + master.pitchPercent / 100f)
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
        val masterPosition = currentPositionMs(masterIndex)
        val masterPhase = TempoSyncMath.phaseAtPosition(masterPosition, master.beatTimesMs)
            ?: run {
                val raw = (masterPosition - master.beatZeroMs) / masterBeatMs
                raw - floor(raw)
            }

        decks.forEachIndexed { index, deck ->
            if (index == masterIndex || !deck.syncEnabled || !deck.loaded || deck.bpm <= 0f) return@forEachIndexed
            val targetPlaying = if (deck.audioMode) deck.audioPlaying else deck.player.isPlaying
            if (!targetPlaying) return@forEachIndexed
            val targetBeatMs = 60_000.0 / deck.bpm.toDouble()
            if (targetBeatMs <= 0.0) return@forEachIndexed
            val targetPosition = currentPositionMs(index)
            val targetPhase = TempoSyncMath.phaseAtPosition(targetPosition, deck.beatTimesMs)
                ?: run {
                    val raw = (targetPosition - deck.beatZeroMs) / targetBeatMs
                    raw - floor(raw)
                }

            // Positive wrapped error means the target is ahead and must slow down.
            val previous = deck.syncCorrection
            deck.syncCorrection = TempoSyncMath.phaseCorrection(
                previous, targetPhase, masterPhase
            )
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
        try { BeatThisBpmAnalyzer.close() } catch (_: Exception) { }
        super.onDestroy()
    }

    companion object {
        private val BLUE = Color.rgb(0, 160, 255)
        private val RED = Color.rgb(245, 27, 55)
        private const val REQUEST_DECK_MEDIA = 4102
        private const val REQUEST_SAMPLER_BASE = 4200
        private const val REQUEST_RECORD_OUTPUT = 4300
        private const val REQUEST_BROWSER_TREE = 4400
        private const val KEY_BROWSER_ROOT = "music_root_tree_uri"
    }
}
