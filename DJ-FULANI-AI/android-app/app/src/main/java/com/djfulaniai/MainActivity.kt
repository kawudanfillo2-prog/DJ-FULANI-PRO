package com.djfulaniai

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val SongCyan = Color(0xFF00BCD4)
private val BeatAmber = Color(0xFFFFA000)
private val AiPurple = Color(0xFF7E57C2)
private val ReadyGreen = Color(0xFF2E7D32)
private val ErrorRed = Color(0xFFC62828)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { DjFulaniScreen() } }
    }

    @Composable
    private fun DjFulaniScreen() {
        var apiUrl by remember { mutableStateOf("https://your-api-host.example") }
        var apiKey by remember { mutableStateOf("") }
        var songUri by remember { mutableStateOf<Uri?>(null) }
        var beatUri by remember { mutableStateOf<Uri?>(null) }
        var songName by remember { mutableStateOf("No song selected") }
        var beatName by remember { mutableStateOf("No beat selected") }
        var responseText by remember { mutableStateOf("Select a song and a beat to begin.") }
        var busy by remember { mutableStateOf(false) }
        var audioBusy by remember { mutableStateOf(false) }
        var isError by remember { mutableStateOf(false) }
        var audioStatus by remember { mutableStateOf("Local decks are stopped.") }
        var crossfader by remember { mutableFloatStateOf(0f) }
        var songGain by remember { mutableFloatStateOf(1f) }
        var beatGain by remember { mutableFloatStateOf(1f) }
        val scope = rememberCoroutineScope()
        val audioEngine = remember { runCatching { NativeAudioEngine() }.getOrNull() }
        DisposableEffect(audioEngine) { onDispose { runCatching { audioEngine?.close() } } }

        val songPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                songUri = uri
                songName = displayName(uri)
                responseText = "Song ready for cloud analysis and local deck loading."
            }
        }
        val beatPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                beatUri = uri
                beatName = displayName(uri)
                responseText = "Beat ready for cloud analysis and local deck loading."
            }
        }

        fun loadIntoDeck(uri: Uri?, deck: Int, label: String) {
            if (uri == null) { audioStatus = "Choose the " + label + " file first."; return }
            val engine = audioEngine
            if (engine == null || !engine.isReady()) {
                audioStatus = "Native audio engine could not start on this device/build."
                return
            }
            scope.launch {
                audioBusy = true
                try {
                    val rate = engine.outputSampleRate()
                    require(rate > 0) { "Audio output sample rate is unavailable." }
                    val pcm = withContext(Dispatchers.IO) {
                        AudioFileDecoder.decodeToStereoFloat(this@MainActivity, uri, rate)
                    }
                    val loaded = withContext(Dispatchers.IO) { engine.loadPcm(deck, pcm) }
                    require(loaded) { "Deck rejected PCM. Stop the deck and try loading again." }
                    require(engine.startOutput()) { "Could not start the audio output stream." }
                    engine.play(deck)
                    audioStatus = label + " loaded and playing locally (" + (pcm.size / 2) + " stereo frames at " + rate + " Hz)."
                } catch (e: Exception) {
                    audioStatus = "Local playback error: " + (e.message ?: "Unsupported or unreadable audio")
                } finally { audioBusy = false }
            }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("DJ FULANI AI", style = MaterialTheme.typography.headlineMedium, color = AiPurple)
            Text("ONLINE AI ANALYSIS • LOCAL TWO-DECK AUDIO", style = MaterialTheme.typography.labelMedium)
            OutlinedTextField(value = apiUrl, onValueChange = { apiUrl = it.trim() },
                label = { Text("Secure AI server URL (HTTPS)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = apiKey, onValueChange = { apiKey = it },
                label = { Text("AI server API key (if required)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            DeckCard("SONG DECK", songName, SongCyan, "Choose Song") { songPicker.launch(arrayOf("audio/*")) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { loadIntoDeck(songUri, NativeAudioEngine.SONG_DECK, "Song") },
                    enabled = !audioBusy && songUri != null, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = SongCyan)) { Text("LOAD + PLAY SONG") }
                OutlinedButton(onClick = { audioEngine?.stop(NativeAudioEngine.SONG_DECK); audioStatus = "Song deck stopped." },
                    enabled = audioEngine != null) { Text("STOP") }
            }
            DeckCard("BEAT DECK", beatName, BeatAmber, "Choose Beat") { beatPicker.launch(arrayOf("audio/*")) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { loadIntoDeck(beatUri, NativeAudioEngine.BEAT_DECK, "Beat") },
                    enabled = !audioBusy && beatUri != null, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = BeatAmber)) { Text("LOAD + PLAY BEAT") }
                OutlinedButton(onClick = { audioEngine?.stop(NativeAudioEngine.BEAT_DECK); audioStatus = "Beat deck stopped." },
                    enabled = audioEngine != null) { Text("STOP") }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF263238))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("CROSSFADER", color = Color.White, style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SONG", color = SongCyan)
                        Text("BEAT", color = BeatAmber)
                    }
                    Slider(value = crossfader, onValueChange = { value ->
                        crossfader = value
                        audioEngine?.setCrossfader(value)
                    }, valueRange = 0f..1f, enabled = audioEngine != null)
                    Text(if (crossfader < 0.05f) "Song deck" else if (crossfader > 0.95f) "Beat deck" else "Both decks",
                        color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SONG GAIN", color = SongCyan)
                        Text((songGain * 100).toInt().toString() + "%", color = Color.White)
                    }
                    Slider(value = songGain, onValueChange = { value ->
                        songGain = value
                        audioEngine?.setGain(NativeAudioEngine.SONG_DECK, value)
                    }, valueRange = 0f..1.5f, enabled = audioEngine != null)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("BEAT GAIN", color = BeatAmber)
                        Text((beatGain * 100).toInt().toString() + "%", color = Color.White)
                    }
                    Slider(value = beatGain, onValueChange = { value ->
                        beatGain = value
                        audioEngine?.setGain(NativeAudioEngine.BEAT_DECK, value)
                    }, valueRange = 0f..1.5f, enabled = audioEngine != null)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = AiPurple.copy(alpha = .07f))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LOCAL AUDIO ENGINE", color = AiPurple, style = MaterialTheme.typography.titleSmall)
                    Text(audioStatus)
                    Text("Preview decoder currently has a short buffer limit; full-song streaming is still under development.",
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
            Button(onClick = {
                val s = songUri
                val b = beatUri
                if (s == null || b == null) {
                    isError = true; responseText = "Choose both the song and beat first."
                } else if (!apiUrl.startsWith("https://")) {
                    isError = true; responseText = "Use a valid HTTPS server URL. HTTP is disabled for security."
                } else {
                    scope.launch {
                        busy = true; isError = false
                        responseText = "Uploading tracks securely for AI analysis…"
                        try {
                            val result = withContext(Dispatchers.IO) { uploadPair(apiUrl.trimEnd('/'), apiKey.trim(), s, b) }
                            responseText = JSONObject(result).toString(2)
                        } catch (e: Exception) {
                            isError = true; responseText = "Analysis failed: " + (e.message ?: "Network or server error")
                        } finally { busy = false }
                    }
                }
            }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AiPurple)) {
                Text(if (busy) "ANALYZING ONLINE…" else "AI ANALYZE SONG + BEAT")
            }
            Card(colors = CardDefaults.cardColors(containerColor =
                if (isError) ErrorRed.copy(alpha = .08f) else ReadyGreen.copy(alpha = .08f))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isError) "CHECK REQUIRED" else "AI ANALYSIS STATUS",
                        color = if (isError) ErrorRed else ReadyGreen, style = MaterialTheme.typography.titleSmall)
                    Text(responseText)
                }
            }
            Text("Online AI analysis requires internet. Local preview playback runs on the phone after decoding; automatic BPM matching and live sync are not implemented yet.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }

    @Composable
    private fun DeckCard(title: String, file: String, color: Color, action: String, onClick: () -> Unit) {
        Card(colors = CardDefaults.cardColors(containerColor = color.copy(alpha = .10f))) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, color = color, style = MaterialTheme.typography.titleMedium)
                Text(file, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = color)) { Text(action) }
            }
        }
    }

    private fun displayName(uri: Uri): String {
        val cursor = contentResolver.query(uri, null, null, null, null)
        return cursor?.use {
            val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (it.moveToFirst() && index >= 0) it.getString(index) else "Selected audio"
        } ?: "Selected audio"
    }

    private fun uploadPair(baseUrl: String, apiKey: String, song: Uri, beat: Uri): String {
        val boundary = "DJFulaniBoundary" + System.nanoTime()
        val connection = (java.net.URL("$baseUrl/v1/analyze/song-beat").openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20_000; readTimeout = 180_000; doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            connection.outputStream.use { output ->
                fun addPart(field: String, uri: Uri) {
                    val name = displayName(uri).replace("\"", "").replace("\r", "").replace("\n", "")
                    output.write("--$boundary\r\n".toByteArray())
                    output.write("Content-Disposition: form-data; name=\"$field\"; filename=\"$name\"\r\n".toByteArray())
                    output.write("Content-Type: application/octet-stream\r\n\r\n".toByteArray())
                    contentResolver.openInputStream(uri)?.use { input -> input.copyTo(output) }
                        ?: error("Cannot open selected audio file: $name")
                    output.write("\r\n".toByteArray())
                }
                addPart("song", song); addPart("beat", beat)
                output.write("--$boundary--\r\n".toByteArray()); output.flush()
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Server HTTP $code: $body")
            return body
        } finally { connection.disconnect() }
    }
}
