    private fun createDeck(index: Int): View {
        val isLeft = index == 0
        val accent = if (isLeft) BLUE else RED
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(3), dp(3), dp(3), dp(3))
            setBackgroundColor(Color.rgb(13, 21, 34))
        }

        val trackCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(5), dp(7), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.rgb(7, 13, 23))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), accent)
            }
        }
        val title = label("NO TRACK LOADED", 13f, Color.WHITE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
        }
        val timeLabel = label("00:00.0", 18f, accent).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            typeface = Typeface.DEFAULT_BOLD
        }
        deckTimeLabels[index] = timeLabel
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(title, LinearLayout.LayoutParams(0, dp(28), 1f))
        top.addView(timeLabel, LinearLayout.LayoutParams(dp(77), dp(28)))
        trackCard.addView(top)

        val status = label(if (isLeft) "DECK A • READY" else "DECK B • READY", 8f, accent).apply {
            maxLines = 1
        }
        val bpmButton = consoleButton("BPM --", accent) { editBpm(index) }.apply {
            textSize = 8f
        }
        val masterButton = consoleButton(if (isLeft) "MASTER" else "SET MASTER", accent) {
            setMasterDeck(index)
        }.apply { textSize = 7f }
        val loadButton = consoleButton("LOAD ▣", accent) { openDeckPicker(index) }.apply {
            textSize = 8f
        }
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(status, LinearLayout.LayoutParams(0, dp(26), 1f))
            addView(bpmButton, LinearLayout.LayoutParams(dp(63), dp(27)))
            addView(masterButton, LinearLayout.LayoutParams(dp(65), dp(27)))
            addView(loadButton, LinearLayout.LayoutParams(dp(56), dp(27)))
        }
        trackCard.addView(infoRow)

        val waveform = WaveformView(this, accent).apply {
            setBackgroundColor(Color.rgb(5, 10, 19))
            setWaveform(FloatArray(180) { i ->
                val envelope = (0.24f + 0.68f * kotlin.math.abs(kotlin.math.sin(i * 0.37f)) *
                    (0.5f + 0.5f * kotlin.math.sin(i * 0.083f))).coerceIn(0.06f, 0.94f)
                envelope
            })
        }
        trackCard.addView(waveform, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(51)
        ))
        val seek = SeekBar(this).apply {
            max = 1000
            progress = 0
            setPadding(dp(1), 0, dp(1), 0)
        }
        setConsoleSeekColors(seek, accent)
        trackCard.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(17)
        ))
        panel.addView(trackCard)

        val videoView = PlayerView(this).apply {
            useController = false
            controllerAutoShow = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            player = ExoPlayer.Builder(this@MainActivity).build()
            setShutterBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }
        // The deck's actual player is attached below after it is created.

        val player = (videoView.player as? ExoPlayer) ?: ExoPlayer.Builder(this).build()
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
        videoView.player = player

        val jogArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(3), dp(2), dp(3))
            clipChildren = false
        }
        val turntable = TurntableView(this, accent).apply {
            setBackgroundColor(Color.rgb(7, 12, 20))
        }
        val pitchPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        pitchPanel.addView(label("PITCH", 8f, Color.WHITE).apply { gravity = Gravity.CENTER })
        pitchPanel.addView(label("±8%", 8f, accent).apply { gravity = Gravity.CENTER })
        val pitchFader = VerticalFaderView(
            this, accent, maximum = 200, initialProgress = 100, neutralProgress = 100
        ) { progress ->
            if (index in decks.indices) {
                decks[index].pitchPercent = (progress - 100) / 10f
                applyDeckSpeed(index)
            }
        }
        pitchPanel.addView(pitchFader, LinearLayout.LayoutParams(
            dp(45), 0, 1f
        ))
        val syncButton = consoleButton("SYNC", accent) { syncDeck(index) }.apply {
            textSize = 8f
        }
        pitchPanel.addView(syncButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(32)
        ))
        if (isLeft) {
            jogArea.addView(pitchPanel, LinearLayout.LayoutParams(dp(51),
                LinearLayout.LayoutParams.MATCH_PARENT))
            jogArea.addView(turntable, LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        } else {
            jogArea.addView(turntable, LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            jogArea.addView(pitchPanel, LinearLayout.LayoutParams(dp(51),
                LinearLayout.LayoutParams.MATCH_PARENT))
        }
        panel.addView(jogArea, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val play = consoleButton("▶\nPLAY", accent) { toggleDeck(index) }.apply {
            textSize = 10f
            minHeight = dp(46)
        }
        val cueButton = consoleButton("CUE", Color.rgb(96, 111, 132)) { returnToCue(index) }
        val loopButton = consoleButton("↻  LOOP", accent) { toggleLoop(index) }
        val setCueButton = consoleButton("⟲", Color.rgb(96, 111, 132)) { setCue(index) }
        val transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val transportViews = if (isLeft) listOf(play, cueButton, setCueButton, loopButton)
            else listOf(loopButton, setCueButton, cueButton, play)
        transportViews.forEachIndexed { i, view ->
            transport.addView(view, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        panel.addView(transport, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ))

        panel.addView(videoView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(62)
        ))

        val deck = DeckUi(
            player = player,
            videoView = videoView,
            title = title,
            status = status,
            bpmButton = bpmButton,
            masterButton = masterButton,
            playButton = play,
            seek = seek,
            waveform = waveform,
            turntable = turntable,
            isMaster = index == 0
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
                    Player.STATE_ENDED -> {
                        deck.playButton.text = "▶\nPLAY"
                        deck.status.text = "FINISHED"
                    }
                    Player.STATE_IDLE -> if (!deck.loaded) deck.status.text = "READY • LOAD TRACK"
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                deck.playButton.text = if (isPlaying) "Ⅱ\nPAUSE" else "▶\nPLAY"
            }

            override fun onPlayerError(error: PlaybackException) {
                deck.loaded = false
                deck.playButton.text = "▶\nPLAY"
                deck.status.text = "FORMAT / DECODER ERROR"
                Toast.makeText(this@MainActivity,
                    "This file format may not be supported by this phone.",
                    Toast.LENGTH_LONG).show()
            }
        })
        return panel
    }

    private fun createVirtualMixerPanel(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(5), dp(4), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.rgb(14, 21, 33))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.rgb(45, 62, 84))
            }
        }
        panel.addView(label("MIXER", 11f, Color.rgb(180, 199, 221)).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(24)
        ))

        val deckSelect = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        mixerDeckAButton = consoleButton("A", BLUE) { selectMixerDeck(0) }
        mixerDeckBButton = consoleButton("B", RED) { selectMixerDeck(1) }
        deckSelect.addView(mixerDeckAButton, LinearLayout.LayoutParams(0, dp(38), 1f))
        deckSelect.addView(consoleButton("🎧", Color.rgb(88, 112, 145)) {
            returnToCue(activeEqDeck)
        }, LinearLayout.LayoutParams(0, dp(38), 1f))
        deckSelect.addView(mixerDeckBButton, LinearLayout.LayoutParams(0, dp(38), 1f))
        panel.addView(deckSelect)

        mixerEqHost = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        panel.addView(mixerEqHost, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(95)
        ))
        refreshMixerEqControls()

        val faderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }
        faderRow.addView(createChannelFader(0, BLUE), LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        faderRow.addView(createLedMeter(), LinearLayout.LayoutParams(dp(25),
            LinearLayout.LayoutParams.MATCH_PARENT))
        faderRow.addView(createChannelFader(1, RED), LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        panel.addView(faderRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        panel.addView(label("MASTER", 8f, Color.rgb(170, 188, 210)).apply {
            gravity = Gravity.CENTER
        })
        val masterSeek = SeekBar(this).apply { max = 100; progress = 90; setPadding(dp(2), 0, dp(2), 0) }
        setConsoleSeekColors(masterSeek, Color.rgb(56, 190, 220))
        masterSeek.setOnSeekBarChangeListener(simpleSeek {
            masterGain = it / 100f
            applyDeckVolumes()
        })
        panel.addView(masterSeek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(25)
        ))

        panel.addView(label("CROSSFADER", 8f, Color.rgb(52, 198, 255)).apply {
            gravity = Gravity.CENTER
        })
        val crossSeek = SeekBar(this).apply { max = 100; progress = 50; setPadding(dp(2), 0, dp(2), 0) }
        setConsoleSeekColors(crossSeek, Color.rgb(50, 190, 245))
        crossSeek.setOnSeekBarChangeListener(simpleSeek {
            crossfader = it / 100f
            applyDeckVolumes()
        })
        panel.addView(crossSeek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(30)
        ))
        return panel
    }

    private fun createChannelFader(index: Int, accent: Int): View {
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        holder.addView(label(if (index == 0) "A" else "B", 9f, accent).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        })
        val fader = VerticalFaderView(this, accent, 100,
            initialProgress = (decks.getOrNull(index)?.gain?.times(100f)?.toInt() ?: 82)
                .coerceIn(0, 100)
        ) { value ->
            val deck = decks.getOrNull(index) ?: return@VerticalFaderView
            deck.gain = value / 100f
            applyDeckVolumes()
        }
        holder.addView(fader, LinearLayout.LayoutParams(dp(46), 0, 1f))
        return holder
    }

    private fun createLedMeter(): View {
        return TextView(this).apply {
            text = "▮\n▮\n▮\n▮\n▮\n▮\n▮\n▮"
            textSize = 11f
            setTextColor(Color.rgb(36, 225, 95))
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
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
            val knob = VirtualKnobView(this, name, accent) { progress ->
                setEqBand(activeEqDeck, frequency, progress)
            }
            host.addView(knob, LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun createBottomToolbar(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(1), dp(3), dp(1), dp(2))
            setBackgroundColor(Color.rgb(11, 18, 29))
        }
        fun tile(icon: String, title: String, accent: Int = Color.rgb(65, 83, 108),
                  action: () -> Unit): Button {
            return consoleButton("$icon\n$title", accent, action).apply {
                textSize = 8f
                minHeight = dp(62)
                maxLines = 3
                setPadding(dp(1), dp(1), dp(1), dp(1))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(15, 23, 36))
                    cornerRadius = dp(7).toFloat()
                    setStroke(dp(1), accent)
                }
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
            if (index == 4) {
                view.background = GradientDrawable().apply {
                    setColor(Color.rgb(6, 50, 145))
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(2), Color.rgb(0, 170, 255))
                }
                view.setTextColor(Color.WHITE)
            }
            row.addView(view, LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(dp(2), dp(1), dp(2), dp(1))
            })
            if (index == 4) {
                // Give the central More Controls tile a little more prominence.
                (view.layoutParams as LinearLayout.LayoutParams).weight = 1.18f
            }
        }
        recordButton = items[6]
        return row
    }

    private fun showBrowserDialog() {
        AlertDialog.Builder(this)
            .setTitle("LOAD TRACK")
            .setItems(arrayOf("LOAD TO DECK A", "LOAD TO DECK B")) { _, which ->
                openDeckPicker(which)
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun chooseDeck(title: String, action: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(arrayOf("DECK A", "DECK B")) { _, which -> action(which) }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun showHotCueDialog() {
        chooseDeck("HOT CUES") { deckIndex ->
            AlertDialog.Builder(this)
                .setTitle("DECK ${'A' + deckIndex} • HOT CUES")
                .setItems(arrayOf("HOT CUE 1", "HOT CUE 2", "HOT CUE 3", "HOT CUE 4")) { _, cue ->
                    useHotCue(deckIndex, cue)
                }
                .show()
        }
    }

    private fun showSamplerDialog() {
        AlertDialog.Builder(this)
            .setTitle("PERFORMANCE SAMPLER")
            .setView(createSamplerSection())
            .setPositiveButton("DONE", null)
            .show()
    }

    private fun showEffectsDialog() {
        chooseDeck("EFFECTS") { index ->
            AlertDialog.Builder(this)
                .setTitle("DECK ${'A' + index} • EFFECTS")
                .setItems(arrayOf("REVERB / ECHO ON-OFF", "BASS BOOST ON-OFF")) { _, which ->
                    if (which == 0) toggleReverb(index) else toggleBassBoost(index)
                }
                .show()
        }
    }

    private fun showVirtualToolsDialog() {
        AlertDialog.Builder(this)
            .setTitle("DJ FULANI PRO • TOOLS")
            .setItems(arrayOf("VIDEO DJ", "STEM SEPARATION", "BPM / BEAT ANALYSIS", "AUDIO SETTINGS")) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, VideoDjActivity::class.java))
                    1 -> startActivity(Intent(this, StemSeparationActivity::class.java))
                    2 -> chooseDeck("AUTO BPM ANALYSIS") { analyzeBpm(it) }
                    3 -> showSettingsDialog()
                }
            }
            .show()
    }

    private fun showMoreControlsDialog() {
        chooseDeck("MORE CONTROLS") { index ->
            val commands = arrayOf(
                "AUTO BPM", "SET BPM", "SET MASTER DECK", "SET CUE POINT",
                "SET BEAT / DOWNBEAT", "RETURN TO CUE", "STOP / REWIND",
                "4-BEAT LOOP ON / OFF", "LOOP OFF", "HOT CUE 1", "HOT CUE 2",
                "HOT CUE 3", "HOT CUE 4", "REVERB / ECHO", "BASS BOOST", "PITCH RESET"
            )
            AlertDialog.Builder(this)
                .setTitle("DECK ${'A' + index} • ADVANCED CONTROLS")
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
                        15 -> {
                            decks[index].pitchPercent = 0f
                            applyDeckSpeed(index)
                            toast("Pitch reset to 0%.")
                        }
                    }
                }
                .show()
        }
    }

    private fun showSettingsDialog() {
        AlertDialog.Builder(this)
            .setTitle("DJ FULANI PRO • SETTINGS")
            .setView(createSettingsPage())
            .setPositiveButton("DONE", null)
            .show()
    }

    private fun formatDeckTime(milliseconds: Long): String {
        if (milliseconds < 0L) return "00:00.0"
        val tenths = milliseconds / 100L
        val minutes = tenths / 600L
        val seconds = (tenths / 10L) % 60L
        val tenth = tenths % 10L
        return "%02d:%02d.%d".format(minutes, seconds, tenth)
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
        val accents = intArrayOf(
            Color.rgb(0, 190, 255),
            Color.rgb(255, 75, 110),
            Color.rgb(55, 220, 125),
            Color.rgb(180, 105, 255)
        )
        val accent = accents[index]
        val player = ExoPlayer.Builder(this).build()
        val sessionId = try {
            (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        } catch (_: Exception) { 0 }

        if (sessionId > 0) {
            try { player.setAudioSessionId(sessionId) } catch (_: Exception) { }
        }
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            false
        )
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.playWhenReady = false

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(6), dp(7), dp(6))
            setBackgroundColor(Color.rgb(20, 30, 44))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(label("DECK ${'A' + index}", 16f, accent),
            LinearLayout.LayoutParams(0, dp(32), 1f))

        val bpmButton = button("BPM --") { editBpm(index) }
        top.addView(bpmButton)
        val masterButton = button(if (index == 0) "MASTER" else "SET MASTER") {
            setMasterDeck(index)
        }
        top.addView(masterButton)
        panel.addView(top)

        val title = label("No track loaded", 10f, Color.WHITE).apply {
            maxLines = 1
            setPadding(0, dp(2), 0, dp(2))
        }
        panel.addView(title)
        val status = label("READY • AUDIO / VIDEO", 9f, accent)
        panel.addView(status)
        val waveform = WaveformView(this).apply {
            setBackgroundColor(Color.rgb(7, 12, 20))
        }
        panel.addView(waveform, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(58)
        ))
        val turntable = TurntableView(this, accent).apply {
            setBackgroundColor(Color.rgb(7, 12, 20))
        }
        panel.addView(turntable, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(126)
        ))

        val videoView = PlayerView(this).apply {
            useController = false
            controllerAutoShow = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            this.player = player
            setShutterBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }
        panel.addView(videoView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(62)
        ))

        val seek = SeekBar(this).apply { max = 1000; progress = 0 }
        panel.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(23)
        ))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val play = button("PLAY") { toggleDeck(index) }
        controls.addView(play, LinearLayout.LayoutParams(0, dp(35), 1f))
        controls.addView(button("CUE") { returnToCue(index) },
            LinearLayout.LayoutParams(0, dp(35), 1f))
        controls.addView(button("SET CUE") { setCue(index) },
            LinearLayout.LayoutParams(0, dp(35), 1f))
        controls.addView(button("SET BEAT") { setBeatZero(index) },
            LinearLayout.LayoutParams(0, dp(35), 1f))
        controls.addView(button("SYNC") { syncDeck(index) },
            LinearLayout.LayoutParams(0, dp(35), 1f))
        panel.addView(controls)

        val secondRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        secondRow.addView(button("AUTO BPM") { analyzeBpm(index) },
            LinearLayout.LayoutParams(0, dp(33), 1.15f))
        secondRow.addView(button("STOP") { stopDeck(index) },
            LinearLayout.LayoutParams(0, dp(33), 0.8f))
        secondRow.addView(button("4 BEAT LOOP") { toggleLoop(index) },
            LinearLayout.LayoutParams(0, dp(33), 1.3f))
        secondRow.addView(button("LOOP OFF") { deckLoopOff(index) },
            LinearLayout.LayoutParams(0, dp(33), 1f))
        val advanced = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(3), 0, 0)
        }
        advanced.addView(secondRow)

        val hotCueRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for (cue in 0..3) {
            hotCueRow.addView(button("HOT ${cue + 1}") {
                useHotCue(index, cue)
            }, LinearLayout.LayoutParams(0, dp(31), 1f))
        }
        advanced.addView(hotCueRow)

        val volumeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        volumeRow.addView(label("VOL", 8f, Color.LTGRAY))
        val volume = SeekBar(this).apply { max = 100; progress = 82 }
        volumeRow.addView(volume, LinearLayout.LayoutParams(0, dp(22), 1f))
        advanced.addView(volumeRow)

        val pitchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pitchRow.addView(label("PITCH", 8f, Color.LTGRAY))
        val pitch = SeekBar(this).apply { max = 200; progress = 100 }
        pitchRow.addView(pitch, LinearLayout.LayoutParams(0, dp(22), 1f))
        advanced.addView(pitchRow)

        val eqRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val eqLow = createEqControl(index, "LOW", 80f)
        val eqMid = createEqControl(index, "MID", 1000f)
        val eqHigh = createEqControl(index, "HIGH", 8000f)
        eqRow.addView(eqLow, LinearLayout.LayoutParams(0, dp(40), 1f))
        eqRow.addView(eqMid, LinearLayout.LayoutParams(0, dp(40), 1f))
        eqRow.addView(eqHigh, LinearLayout.LayoutParams(0, dp(40), 1f))
        advanced.addView(eqRow)

        val fxRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fxRow.addView(button("REVERB") { toggleReverb(index) },
            LinearLayout.LayoutParams(0, dp(31), 1f))
        fxRow.addView(button("BASS BOOST") { toggleBassBoost(index) },
            LinearLayout.LayoutParams(0, dp(31), 1.3f))
        advanced.addView(fxRow)

        panel.addView(button("LOAD TRACK / VIDEO") { openDeckPicker(index) })
        lateinit var advancedToggle: Button
        advancedToggle = button("MORE CONTROLS  ▾") {
            val show = advanced.visibility != View.VISIBLE
            advanced.visibility = if (show) View.VISIBLE else View.GONE
            advancedToggle.text = if (show) "LESS CONTROLS  ▴" else "MORE CONTROLS  ▾"
        }
        panel.addView(advancedToggle)
        panel.addView(advanced)

        val deck = DeckUi(
            player = player,
            videoView = videoView,
            title = title,
            status = status,
            bpmButton = bpmButton,
            masterButton = masterButton,
            playButton = play,
            seek = seek,
            waveform = waveform,
            turntable = turntable,
            isMaster = index == 0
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
        volume.setOnSeekBarChangeListener(simpleSeek {
            deck.gain = it / 100f
            applyDeckVolumes()
        })
        pitch.setOnSeekBarChangeListener(simpleSeek {
            deck.pitchPercent = (it - 100) / 10f
            applyDeckSpeed(index)
        })

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> deck.status.text = "BUFFERING…"
                    Player.STATE_READY -> {
                        if (!deck.audioMode) deck.loaded = player.currentMediaItem != null
                        if (!deck.audioMode && deck.loaded) {
                            deck.playButton.text = if (player.isPlaying) "PAUSE" else "PLAY"
                            deck.status.text = "READY • ${formatTime(player.duration)} • " +
                                if (deck.bpm > 0f) "BPM ${deck.bpm}" else "BPM --"
                        }
                        applyDeckVolumes()
                    }
                    Player.STATE_ENDED -> {
                        deck.playButton.text = "PLAY"
                        deck.status.text = "FINISHED"
                    }
                    Player.STATE_IDLE -> {
                        if (!deck.loaded) deck.status.text = "READY • AUDIO / VIDEO"
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                deck.playButton.text = if (isPlaying) "PAUSE" else "PLAY"
            }

            override fun onPlayerError(error: PlaybackException) {
                deck.loaded = false
                deck.playButton.text = "PLAY"
                deck.status.text = "FORMAT / DECODER ERROR"
                Toast.makeText(
                    this@MainActivity,
                    "This file format may not be supported by this phone.",
                    Toast.LENGTH_LONG
                ).show()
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
                        deck.playButton.text = "PLAY"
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
        val targetSpeed = TempoSyncMath.speedRatio(
            master.bpm, master.pitchPercent, target.bpm
        ) ?: run {
            toast("The BPM difference is too large for safe sync. Adjust pitch or BPM.")
            return
        }
        target.syncEnabled = true
        target.syncCorrection = 1f
        if (target.audioMode) NativeAudioBridge.nativeSetDeckSpeed(index, targetSpeed)
        else target.player.setPlaybackParameters(PlaybackParameters(targetSpeed, 1f))

        val aligned = TempoSyncMath.alignedTargetPositionMs(
            masterPositionMs = currentPositionMs(masterIndex),
            masterBeatZeroMs = master.beatZeroMs,
            masterBpm = master.bpm,
            targetPositionMs = currentPositionMs(index),
            targetBeatZeroMs = target.beatZeroMs,
            targetBpm = target.bpm
        ) ?: run {
            target.syncEnabled = false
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
        super.onDestroy()
    }

    companion object {
        private val BLUE = Color.rgb(0, 160, 255)
        private val RED = Color.rgb(245, 27, 55)
        private const val REQUEST_DECK_MEDIA = 4102
        private const val REQUEST_SAMPLER_BASE = 4200
        private const val REQUEST_RECORD_OUTPUT = 4300
    }
}
    private fun createDeck(index: Int): View {
        val isLeft = index == 0
        val accent = if (isLeft) BLUE else RED
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(3), dp(3), dp(3), dp(3))
            setBackgroundColor(Color.rgb(13, 21, 34))
        }

        val trackCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(5), dp(7), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.rgb(7, 13, 23))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), accent)
            }
        }
        val title = label("NO TRACK LOADED", 13f, Color.WHITE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
        }
        val timeLabel = label("00:00.0", 18f, accent).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            typeface = Typeface.DEFAULT_BOLD
        }
        deckTimeLabels[index] = timeLabel
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(title, LinearLayout.LayoutParams(0, dp(28), 1f))
        top.addView(timeLabel, LinearLayout.LayoutParams(dp(77), dp(28)))
        trackCard.addView(top)

        val status = label(if (isLeft) "DECK A • READY" else "DECK B • READY", 8f, accent).apply {
            maxLines = 1
        }
        val bpmButton = consoleButton("BPM --", accent) { editBpm(index) }.apply { textSize = 8f }
        val masterButton = consoleButton(if (isLeft) "MASTER" else "SET MASTER", accent) {
            setMasterDeck(index)
        }.apply { textSize = 7f }
        val loadButton = consoleButton("LOAD ▣", accent) { openDeckPicker(index) }.apply { textSize = 8f }
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        infoRow.addView(status, LinearLayout.LayoutParams(0, dp(26), 1f))
        infoRow.addView(bpmButton, LinearLayout.LayoutParams(dp(63), dp(27)))
        infoRow.addView(masterButton, LinearLayout.LayoutParams(dp(65), dp(27)))
        infoRow.addView(loadButton, LinearLayout.LayoutParams(dp(56), dp(27)))
        trackCard.addView(infoRow)

        val waveform = WaveformView(this, accent).apply {
            setBackgroundColor(Color.rgb(5, 10, 19))
            setWaveform(FloatArray(180) { i ->
                (0.24f + 0.68f * kotlin.math.abs(kotlin.math.sin(i * 0.37f)) *
                    (0.5f + 0.5f * kotlin.math.sin(i * 0.083f))).coerceIn(0.06f, 0.94f)
            })
        }
        trackCard.addView(waveform, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(51)
        ))
        val seek = SeekBar(this).apply {
            max = 1000
            progress = 0
            setPadding(dp(1), 0, dp(1), 0)
        }
        setConsoleSeekColors(seek, accent)
        trackCard.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(17)
        ))
        panel.addView(trackCard)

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

        val videoView = PlayerView(this).apply {
            useController = false
            controllerAutoShow = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            this.player = player
            setShutterBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }

        val jogArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(3), dp(2), dp(3))
            clipChildren = false
        }
        val turntable = TurntableView(this, accent).apply {
            setBackgroundColor(Color.rgb(7, 12, 20))
        }
        val pitchPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        pitchPanel.addView(label("PITCH", 8f, Color.WHITE).apply { gravity = Gravity.CENTER })
        pitchPanel.addView(label("±8%", 8f, accent).apply { gravity = Gravity.CENTER })
        val pitchFader = VerticalFaderView(
            this, accent, maximum = 200, initialProgress = 100, neutralProgress = 100
        ) { value ->
            if (index in decks.indices) {
                decks[index].pitchPercent = (value - 100) / 10f
                applyDeckSpeed(index)
            }
        }
        pitchPanel.addView(pitchFader, LinearLayout.LayoutParams(dp(45), 0, 1f))
        pitchPanel.addView(consoleButton("SYNC", accent) { syncDeck(index) }.apply {
            textSize = 8f
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(32)))

        if (isLeft) {
            jogArea.addView(pitchPanel, LinearLayout.LayoutParams(dp(51),
                LinearLayout.LayoutParams.MATCH_PARENT))
            jogArea.addView(turntable, LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        } else {
            jogArea.addView(turntable, LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            jogArea.addView(pitchPanel, LinearLayout.LayoutParams(dp(51),
                LinearLayout.LayoutParams.MATCH_PARENT))
        }
        panel.addView(jogArea, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val play = consoleButton("▶\nPLAY", accent) { toggleDeck(index) }.apply {
            textSize = 10f
            minHeight = dp(46)
        }
        val cueButton = consoleButton("CUE", Color.rgb(96, 111, 132)) { returnToCue(index) }
        val loopButton = consoleButton("↻  LOOP", accent) { toggleLoop(index) }
        val setCueButton = consoleButton("⟲", Color.rgb(96, 111, 132)) { setCue(index) }
        val transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val transportViews = if (isLeft) listOf(play, cueButton, setCueButton, loopButton)
            else listOf(loopButton, setCueButton, cueButton, play)
        transportViews.forEach { view ->
            transport.addView(view, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        panel.addView(transport, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ))
        panel.addView(videoView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(62)
        ))

        val deck = DeckUi(
            player = player,
            videoView = videoView,
            title = title,
            status = status,
            bpmButton = bpmButton,
            masterButton = masterButton,
            playButton = play,
            seek = seek,
            waveform = waveform,
            turntable = turntable,
            isMaster = index == 0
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
                    Player.STATE_ENDED -> {
                        deck.playButton.text = "▶\nPLAY"
                        deck.status.text = "FINISHED"
                    }
                    Player.STATE_IDLE -> if (!deck.loaded) deck.status.text = "READY • LOAD TRACK"
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                deck.playButton.text = if (isPlaying) "Ⅱ\nPAUSE" else "▶\nPLAY"
            }

            override fun onPlayerError(error: PlaybackException) {
                deck.loaded = false
                deck.playButton.text = "▶\nPLAY"
                deck.status.text = "FORMAT / DECODER ERROR"
                Toast.makeText(this@MainActivity,
                    "This file format may not be supported by this phone.",
                    Toast.LENGTH_LONG).show()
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
                        deck.playButton.text = "PLAY"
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
        val targetSpeed = TempoSyncMath.speedRatio(
            master.bpm, master.pitchPercent, target.bpm
        ) ?: run {
            toast("The BPM difference is too large for safe sync. Adjust pitch or BPM.")
            return
        }
        target.syncEnabled = true
        target.syncCorrection = 1f
        if (target.audioMode) NativeAudioBridge.nativeSetDeckSpeed(index, targetSpeed)
        else target.player.setPlaybackParameters(PlaybackParameters(targetSpeed, 1f))

        val aligned = TempoSyncMath.alignedTargetPositionMs(
            masterPositionMs = currentPositionMs(masterIndex),
            masterBeatZeroMs = master.beatZeroMs,
            masterBpm = master.bpm,
            targetPositionMs = currentPositionMs(index),
            targetBeatZeroMs = target.beatZeroMs,
            targetBpm = target.bpm
        ) ?: run {
            target.syncEnabled = false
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
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_DECK_MEDIA = 4102
        private const val REQUEST_SAMPLER_BASE = 4200
        private const val REQUEST_RECORD_OUTPUT = 4300
    }
}
