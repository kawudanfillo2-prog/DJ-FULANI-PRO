package com.djfulanipro

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

/** A portrait, in-app MediaStore browser. No external file-manager screen is opened. */
class MusicLibraryActivity : Activity() {
    private data class Track(
        val uri: Uri,
        val title: String,
        val artist: String,
        val album: String,
        val albumId: Long,
        val durationMs: Long,
        val mime: String,
        val size: Long,
        val video: Boolean = false
    )

    private data class Genre(val id: Long, val name: String)

    private lateinit var listHost: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var searchBox: EditText
    private lateinit var searchHost: LinearLayout
    private var searchOpen = false
    private var activeTab = "Library"
    private var songsMode = "AUDIO"
    private var detailTitle: String? = null
    private var libraryCollection: String? = null
    private var detailTracks: List<Track> = emptyList()
    private var detailType = ""
    private var deckIndex = 0
    private var loading = false
    private val audioTracks = mutableListOf<Track>()
    private val videoTracks = mutableListOf<Track>()
    private val genres = mutableListOf<Genre>()
    private val playlists = mutableListOf<Pair<Long, String>>()
    private val prefs by lazy { getSharedPreferences("dj_fulani_media_library", MODE_PRIVATE) }
    private val queue = mutableListOf<Track>()
    private val history = mutableListOf<Track>()

    private val bg = Color.rgb(16, 17, 18)
    private val headerBg = Color.rgb(34, 36, 38)
    private val footerBg = Color.rgb(29, 31, 33)
    private val accent = Color.rgb(255, 153, 0)
    private val muted = Color.rgb(158, 162, 168)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deckIndex = intent.getIntExtra(EXTRA_DECK, 0).coerceIn(0, 1)
        loadSavedLists()
        buildShell()
        requestMediaAccess()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int = 10): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun text(value: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

    private fun iconButton(value: String, onClick: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 27f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            setBackgroundColor(headerBg)
        }
        header.addView(iconButton("‹") {
            if (detailTitle != null) {
                detailTitle = null
                detailTracks = emptyList()
                detailType = ""
                render()
            } else if (libraryCollection != null) {
                libraryCollection = null
                render()
            } else finish()
        }, LinearLayout.LayoutParams(dp(42), dp(56)))
        titleView = text("Library", 19f, Color.WHITE, true)
        header.addView(titleView, LinearLayout.LayoutParams(0, dp(56), 1f))
        val deckButton = text("DECK ${'A' + deckIndex}  ▾", 11f, accent, true).apply {
            tag = "deck-chip"
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = rounded(Color.rgb(48, 39, 25), 18)
            setOnClickListener { chooseDeck() }
        }
        header.addView(deckButton, LinearLayout.LayoutParams(-2, dp(34)).apply {
            setMargins(dp(4), 0, dp(5), 0)
        })
        header.addView(iconButton("⌕") { toggleSearch() }, LinearLayout.LayoutParams(dp(45), dp(56)))
        root.addView(header)

        searchHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(7))
            visibility = View.GONE
            setBackgroundColor(headerBg)
        }
        searchBox = EditText(this).apply {
            hint = "Search songs, artists, albums…"
            textSize = 14f
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(Color.rgb(51, 53, 55), 9)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        searchHost.addView(searchBox, LinearLayout.LayoutParams(-1, dp(42)))
        root.addView(searchHost)

        val contentScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        listHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(12))
        }
        contentScroll.addView(listHost)
        root.addView(contentScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(buildBottomNavigation(), LinearLayout.LayoutParams(-1, dp(72)))
        setContentView(root)
    }

    private fun buildBottomNavigation(): View {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(footerBg)
            elevation = dp(8).toFloat()
        }
        val items = listOf(
            Triple("Playlists", "☷", "Playlists"),
            Triple("Songs", "♫", "Songs"),
            Triple("Library", "▣", "Library"),
            Triple("Queue", "☷", "Queue"),
            Triple("History", "◷", "History")
        )
        items.forEach { (tab, glyph, label) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(3))
                setOnClickListener {
                    activeTab = tab
                    detailTitle = null
                    libraryCollection = null
                    detailTracks = emptyList()
                    detailType = ""
                    render()
                }
            }
            val selected = tab == activeTab
            val symbol = text(glyph, 25f, if (selected) accent else Color.WHITE, true).apply {
                gravity = Gravity.CENTER
            }
            item.addView(symbol, LinearLayout.LayoutParams(-1, dp(34)))
            item.addView(text(label, 10f, if (selected) accent else Color.WHITE).apply {
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, dp(22)))
            if (selected) {
                val indicator = View(this).apply { setBackgroundColor(accent) }
                item.addView(indicator, LinearLayout.LayoutParams(dp(66), dp(2)))
            } else item.addView(View(this), LinearLayout.LayoutParams(dp(66), dp(2)))
            nav.addView(item, LinearLayout.LayoutParams(0, -1, 1f))
        }
        return nav
    }

    private fun chooseDeck() {
        AlertDialog.Builder(this)
            .setTitle("LOAD TRACK INTO")
            .setItems(arrayOf("DECK A", "DECK B")) { _, which ->
                deckIndex = which
                (window.decorView.findViewWithTag<TextView>("deck-chip"))?.text = "DECK ${'A' + deckIndex}  ▾"
                render()
            }
            .setNegativeButton("CANCEL", null).show()
    }

    private fun toggleSearch() {
        searchOpen = !searchOpen
        searchHost.visibility = if (searchOpen) View.VISIBLE else View.GONE
        if (searchOpen) {
            searchBox.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.showSoftInput(searchBox, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        } else {
            searchBox.setText("")
            val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(searchBox.windowToken, 0)
        }
    }

    @Deprecated("Use the in-app library back control")
    override fun onBackPressed() {
        when {
            detailTitle != null -> {
                detailTitle = null
                detailTracks = emptyList()
                detailType = ""
                render()
            }
            libraryCollection != null -> {
                libraryCollection = null
                render()
            }
            else -> super.onBackPressed()
        }
    }

    private fun requestMediaAccess() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_MEDIA_AUDIO)
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_MEDIA_VIDEO)
            if (Build.VERSION.SDK_INT >= 34 &&
                checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (needed.isEmpty()) loadMedia()
        else requestPermissions(needed.toTypedArray(), REQUEST_MEDIA_ACCESS)
    }

    @Deprecated("Android permission callback")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MEDIA_ACCESS) loadMedia()
    }

    private fun hasAudioAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 33)
            checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    private fun hasVideoAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 33)
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                (Build.VERSION.SDK_INT >= 34 &&
                    checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
        else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    private fun loadMedia() {
        if (loading) return
        loading = true
        Thread {
            val audio = if (hasAudioAccess()) queryAudio() else emptyList()
            val videos = if (hasVideoAccess()) queryVideos() else emptyList()
            val genreList = if (hasAudioAccess()) queryGenres() else emptyList()
            val playlistList = if (hasAudioAccess()) queryPlaylists() else emptyList()
            runOnUiThread {
                audioTracks.clear(); audioTracks.addAll(audio)
                videoTracks.clear(); videoTracks.addAll(videos)
                genres.clear(); genres.addAll(genreList)
                playlists.clear(); playlists.addAll(playlistList)
                loading = false
                render()
            }
        }.start()
    }

    private fun queryAudio(uri: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI): List<Track> {
        val result = ArrayList<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.SIZE
        )
        val selection: String? = null
        try {
            contentResolver.query(uri, projection, selection, null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.longValue(MediaStore.Audio.Media._ID)
                    result.add(
                        Track(
                            ContentUris.withAppendedId(uri, id),
                            cursor.stringValue(MediaStore.Audio.Media.TITLE, "Unknown title"),
                            cursor.stringValue(MediaStore.Audio.Media.ARTIST, "Unknown artist"),
                            cursor.stringValue(MediaStore.Audio.Media.ALBUM, "Unknown album"),
                            cursor.longValue(MediaStore.Audio.Media.ALBUM_ID, -1L),
                            cursor.longValue(MediaStore.Audio.Media.DURATION),
                            cursor.stringValue(MediaStore.Audio.Media.MIME_TYPE, "audio/*"),
                            cursor.longValue(MediaStore.Audio.Media.SIZE)
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return result
    }

    private fun queryVideos(): List<Track> {
        val result = ArrayList<Track>()
        val uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION, MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.SIZE
        )
        try {
            contentResolver.query(uri, projection, null, null, "${MediaStore.Video.Media.TITLE} COLLATE NOCASE ASC")?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.longValue(MediaStore.Video.Media._ID)
                    result.add(
                        Track(
                            ContentUris.withAppendedId(uri, id),
                            cursor.stringValue(MediaStore.Video.Media.TITLE, "Unknown video"),
                            "Video",
                            "",
                            -1L,
                            cursor.longValue(MediaStore.Video.Media.DURATION),
                            cursor.stringValue(MediaStore.Video.Media.MIME_TYPE, "video/*"),
                            cursor.longValue(MediaStore.Video.Media.SIZE),
                            true
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return result
    }

    private fun queryGenres(): List<Genre> {
        val result = ArrayList<Genre>()
        try {
            contentResolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null, null, "${MediaStore.Audio.Genres.NAME} COLLATE NOCASE ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(Genre(
                        cursor.longValue(MediaStore.Audio.Genres._ID),
                        cursor.stringValue(MediaStore.Audio.Genres.NAME, "Unknown genre")
                    ))
                }
            }
        } catch (_: Exception) {}
        return result
    }

    private fun queryPlaylists(): List<Pair<Long, String>> {
        val result = ArrayList<Pair<Long, String>>()
        try {
            contentResolver.query(
                MediaStore.Audio.Playlists.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Playlists._ID, MediaStore.Audio.Playlists.NAME),
                null, null, "${MediaStore.Audio.Playlists.NAME} COLLATE NOCASE ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) result.add(
                    cursor.longValue(MediaStore.Audio.Playlists._ID) to
                        cursor.stringValue(MediaStore.Audio.Playlists.NAME, "Playlist")
                )
            }
        } catch (_: Exception) {}
        return result
    }

    private fun queryMembers(uri: Uri): List<Track> = queryAudio(uri)

    private fun render() {
        if (!::listHost.isInitialized) return
        listHost.removeAllViews()
        titleView.text = detailTitle ?: activeTab
        if (loading) {
            addMessage("Scanning music on this device…")
            return
        }
        val query = if (searchOpen) searchBox.text.toString().trim().lowercase() else ""
        when {
            detailTitle != null -> renderTracks(detailTracks.filter { matches(it, query) })
            libraryCollection != null -> when (libraryCollection) {
                "ARTISTS" -> showArtists()
                "ALBUMS" -> showAlbums()
                "GENRES" -> showGenres()
            }
            activeTab == "Library" -> renderLibrary(query)
            activeTab == "Songs" -> renderSongs(query)
            activeTab == "Playlists" -> renderPlaylists(query)
            activeTab == "Queue" -> renderTracks(queue.filter { matches(it, query) }, "Your queue is empty.")
            activeTab == "History" -> renderTracks(history.filter { matches(it, query) }, "No tracks played from this library yet.")
        }
    }

    private fun renderLibrary(query: String) {
        if (!hasAudioAccess() && !hasVideoAccess()) {
            addPermissionMessage()
            return
        }
        val categories = listOf(
            Triple("Artists", "🎤", audioTracks.map { it.artist }.distinct().size),
            Triple("Albums", "▣", audioTracks.map { it.albumId }.distinct().size),
            Triple("Genres", "🎸", genres.size),
            Triple("Videos", "▶", videoTracks.size)
        ).filter { it.first.lowercase().contains(query) || query.isEmpty() }
        categories.forEach { (name, icon, count) ->
            addCategoryRow(icon, name, "$count items") {
                when (name) {
                    "Artists" -> { libraryCollection = "ARTISTS"; render() }
                    "Albums" -> { libraryCollection = "ALBUMS"; render() }
                    "Genres" -> { libraryCollection = "GENRES"; render() }
                    "Videos" -> {
                        activeTab = "Songs"; songsMode = "VIDEO"; render()
                    }
                }
            }
        }
        if (categories.isEmpty()) addMessage("No library categories found.")
    }

    private fun renderSongs(query: String) {
        val switch = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(5), dp(6), dp(10))
        }
        listOf("AUDIO", "VIDEO").forEach { mode ->
            val selected = songsMode == mode
            val chip = text(if (mode == "AUDIO") "♫  SONGS" else "▶  VIDEOS", 12f,
                if (selected) accent else Color.WHITE, selected).apply {
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(9), dp(16), dp(9))
                background = rounded(if (selected) Color.rgb(61, 43, 19) else Color.rgb(38, 40, 42), 20)
                setOnClickListener { songsMode = mode; render() }
            }
            switch.addView(chip, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            })
        }
        listHost.addView(switch)
        val tracks = if (songsMode == "VIDEO") videoTracks else audioTracks
        if (tracks.isEmpty()) {
            addMessage(if (songsMode == "VIDEO") "No videos found or video permission is not granted." else "No songs found or audio permission is not granted.")
        } else renderTracks(tracks.filter { matches(it, query) })
    }

    private fun renderPlaylists(query: String) {
        playlists.filter { it.second.lowercase().contains(query) }.forEach { (id, name) ->
            addCategoryRow("☷", name, "Playlist") {
                val uri = MediaStore.Audio.Playlists.Members.getContentUri("external", id)
                showDetail(name, "PLAYLIST", queryMembers(uri))
            }
        }
        if (playlists.isEmpty()) addMessage("No Android playlists found. You can still add songs to Queue with a long press.")
    }

    private fun showArtists() {
        titleView.text = "Artists"
        val items = audioTracks.groupBy { it.artist.ifBlank { "Unknown artist" } }
            .toList().sortedBy { it.first.lowercase() }
        items.forEach { (name, tracks) ->
            if (name.isNotBlank()) addCategoryRow("🎤", name, "${tracks.size} songs") {
                showDetail(name, "ARTIST", tracks)
            }
        }
    }

    private fun showAlbums() {
        titleView.text = "Albums"
        val items = audioTracks.groupBy { it.albumId to it.album }
            .toList().sortedBy { it.first.second.lowercase() }
        items.forEach { (key, tracks) ->
            val name = key.second.ifBlank { "Unknown album" }
            addMediaRow(name, tracks.firstOrNull()?.artist ?: "Unknown artist",
                tracks.size.toString() + " tracks", tracks.firstOrNull(), "▣", {
                    showDetail(name, "ALBUM", tracks)
                }, null)
        }
    }

    private fun showGenres() {
        titleView.text = "Genres"
        genres.forEach { genre ->
            addCategoryRow("🎸", genre.name, "Genre") {
                val members = MediaStore.Audio.Genres.Members.getContentUri("external", genre.id)
                showDetail(genre.name, "GENRE", queryMembers(members))
            }
        }
        if (genres.isEmpty()) addMessage("No genres are indexed by Android yet.")
    }

    private fun showDetail(title: String, type: String, tracks: List<Track>) {
        detailTitle = title
        detailType = type
        detailTracks = tracks
        render()
    }

    private fun renderTracks(tracks: List<Track>, emptyMessage: String = "No tracks to show.") {
        if (tracks.isEmpty()) {
            addMessage(emptyMessage)
            return
        }
        tracks.forEach { track ->
            addMediaRow(
                track.title,
                if (track.video) "VIDEO • ${formatDuration(track.durationMs)}" else
                    "${track.artist}  •  ${formatDuration(track.durationMs)}",
                formatBytes(track.size),
                track,
                if (track.video) "▶" else "♫",
                { selectTrack(track) },
                { addToQueue(track) }
            )
        }
    }

    private fun addCategoryRow(glyph: String, title: String, subtitle: String, click: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(5), dp(8), dp(5))
            minimumHeight = dp(82)
            setOnClickListener { click() }
        }
        val badge = TextView(this).apply {
            text = glyph; textSize = 25f; gravity = Gravity.CENTER
            setTextColor(accent); background = rounded(Color.rgb(29, 31, 33), 9)
        }
        row.addView(badge, LinearLayout.LayoutParams(dp(54), dp(54)))
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        labels.addView(text(title, 15f, Color.WHITE))
        labels.addView(text(subtitle, 11f, muted))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply {
            setMargins(dp(15), 0, dp(8), 0)
        })
        row.addView(text("›", 30f, Color.WHITE))
        listHost.addView(row)
    }

    private fun addMediaRow(
        title: String,
        subtitle: String,
        detail: String,
        track: Track?,
        glyph: String,
        click: () -> Unit,
        longClick: (() -> Unit)?
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(5), dp(8), dp(5))
            minimumHeight = dp(77)
            setOnClickListener { click() }
            if (longClick != null) setOnLongClickListener {
                longClick()
                true
            }
        }
        val thumb = FrameLayout(this).apply { background = rounded(Color.rgb(34, 36, 38), 9) }
        val fallback = text(glyph, 27f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        thumb.addView(fallback, FrameLayout.LayoutParams(-1, -1))
        if (track != null && !track.video && track.albumId > 0L) {
            val art = Uri.parse("content://media/external/audio/albumart/${track.albumId}")
            val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            thumb.addView(image, FrameLayout.LayoutParams(-1, -1))
            image.setImageURI(art)
        } else if (track?.video == true && Build.VERSION.SDK_INT >= 29) {
            val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            thumb.addView(image, FrameLayout.LayoutParams(-1, -1))
            thread(name = "library-video-thumb") {
                val bitmap: Bitmap? = try {
                    contentResolver.loadThumbnail(track.uri, Size(dp(120), dp(120)), null)
                } catch (_: Exception) { null }
                runOnUiThread { if (bitmap != null && image.parent != null) image.setImageBitmap(bitmap) }
            }
        }
        row.addView(thumb, LinearLayout.LayoutParams(dp(60), dp(60)))
        val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        textColumn.addView(text(title, 14f, Color.WHITE))
        textColumn.addView(text(subtitle, 11f, Color.rgb(195, 197, 200)))
        if (detail.isNotBlank()) textColumn.addView(text(detail, 10f, muted))
        row.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f).apply {
            setMargins(dp(13), 0, dp(8), 0)
        })
        row.addView(text("›", 28f, Color.WHITE))
        listHost.addView(row)
    }

    private fun addMessage(message: String) {
        listHost.addView(text(message, 13f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(30), dp(16), dp(30))
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun addPermissionMessage() {
        addMessage("Allow Music and Video access so DJ FULANI PRO can show the songs and videos already on your phone.")
        val button = text("GRANT MEDIA ACCESS", 13f, accent, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = rounded(Color.rgb(49, 38, 21), 9)
            setOnClickListener { requestMediaAccess() }
        }
        listHost.addView(button)
    }

    private fun selectTrack(track: Track) {
        addHistory(track)
        val result = Intent().apply {
            data = track.uri
            putExtra(EXTRA_IS_VIDEO, track.video)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        setResult(RESULT_OK, result)
        Toast.makeText(this, "Loading into Deck ${'A' + deckIndex}", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun addToQueue(track: Track) {
        queue.removeAll { it.uri == track.uri }
        queue.add(track)
        saveList("queue", queue)
        Toast.makeText(this, "Added to Queue • ${track.title}", Toast.LENGTH_SHORT).show()
    }

    private fun addHistory(track: Track) {
        history.removeAll { it.uri == track.uri }
        history.add(0, track)
        while (history.size > 100) history.removeAt(history.lastIndex)
        saveList("history", history)
    }

    private fun loadSavedLists() {
        loadList("queue", queue)
        loadList("history", history)
    }

    private fun saveList(key: String, list: List<Track>) {
        val json = JSONArray()
        list.forEach { track ->
            json.put(JSONObject().apply {
                put("uri", track.uri.toString())
                put("title", track.title)
                put("artist", track.artist)
                put("album", track.album)
                put("albumId", track.albumId)
                put("duration", track.durationMs)
                put("mime", track.mime)
                put("size", track.size)
                put("video", track.video)
            })
        }
        prefs.edit().putString(key, json.toString()).apply()
    }

    private fun loadList(key: String, list: MutableList<Track>) {
        try {
            val json = JSONArray(prefs.getString(key, "[]") ?: "[]")
            for (i in 0 until json.length()) {
                val item = json.getJSONObject(i)
                list.add(Track(
                    Uri.parse(item.getString("uri")),
                    item.optString("title", "Unknown"),
                    item.optString("artist", ""),
                    item.optString("album", ""),
                    item.optLong("albumId", -1L),
                    item.optLong("duration", 0L),
                    item.optString("mime", "*/*"),
                    item.optLong("size", 0L),
                    item.optBoolean("video", false)
                ))
            }
        } catch (_: Exception) {}
    }

    private fun matches(track: Track, query: String): Boolean {
        if (query.isBlank()) return true
        return track.title.lowercase().contains(query) ||
            track.artist.lowercase().contains(query) ||
            track.album.lowercase().contains(query)
    }

    private fun Cursor.stringValue(column: String, fallback: String): String {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getString(index) ?: fallback else fallback
    }

    private fun Cursor.longValue(column: String, fallback: Long = 0L): Long {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getLong(index) else fallback
    }

    private fun formatDuration(ms: Long): String {
        val seconds = (ms / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(seconds / 60L, seconds % 60L)
    }

    private fun formatBytes(bytes: Long): String =
        if (bytes <= 0L) "" else "%.1f MB".format(bytes / (1024.0 * 1024.0))

    companion object {
        const val EXTRA_DECK = "library_deck_index"
        const val EXTRA_IS_VIDEO = "library_is_video"
        private const val REQUEST_MEDIA_ACCESS = 8601
    }
}
