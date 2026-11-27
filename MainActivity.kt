package com.xeus.music

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val Ink = Color(0xFF070A12)
private val Glass = Color(0x25FFFFFF)
private val Cyan = Color(0xFF79E8F5)
private val Violet = Color(0xFF9C86FF)

data class MediaTrack(val id: Long, val title: String, val artist: String, val album: String,
                      val duration: Long, val uri: android.net.Uri, val isVideo: Boolean = false,
                      val path: String = "")

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    private var audio by mutableStateOf<List<MediaTrack>>(emptyList())
    private var videos by mutableStateOf<List<MediaTrack>>(emptyList())
    private var granted by mutableStateOf(false)
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = it.values.any { value -> value }
        if (granted) scanLibrary()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        val perms = if (Build.VERSION.SDK_INT >= 33)
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        granted = perms.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        if (granted) scanLibrary()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Ink, surface = Color(0xFF171B2B), primary = Cyan,
                onBackground = Color.White, onSurface = Color.White
            )) {
                XeusApp(audio, videos, player, granted, { permissionLauncher.launch(perms) })
            }
        }
    }

    private fun scanLibrary() {
        audio = queryMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, false)
        videos = queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
    }

    private fun queryMedia(collection: android.net.Uri, video: Boolean): List<MediaTrack> {
        val result = mutableListOf<MediaTrack>()
        val projection = if (video) arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION, MediaStore.Video.Media.DATA)
        else arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA)
        contentResolver.query(collection, projection, null, null, MediaStore.MediaColumns.TITLE + " COLLATE NOCASE ASC")?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val title = c.getColumnIndexOrThrow(MediaStore.MediaColumns.TITLE)
            val duration = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val data = c.getColumnIndex(MediaStore.MediaColumns.DATA)
            while (c.moveToNext()) {
                val mediaId = c.getLong(id)
                val uri = ContentUris.withAppendedId(collection, mediaId)
                val artist = if (video) "Video" else c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)) ?: "Unknown artist"
                val album = if (video) "Videos" else c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)) ?: "Unknown album"
                result += MediaTrack(mediaId, c.getString(title) ?: "Untitled", artist, album,
                    c.getLong(duration), uri, video, if (data >= 0) c.getString(data) ?: "" else "")
            }
        }
        return result
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

@Composable
private fun XeusApp(audio: List<MediaTrack>, videos: List<MediaTrack>, player: ExoPlayer,
                    granted: Boolean, requestPermission: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("xeus_library", Context.MODE_PRIVATE) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()) }
    var playlists by remember { mutableStateOf(prefs.getStringSet("playlist", emptySet())?.toSet() ?: emptySet()) }
    var query by remember { mutableStateOf("") }
    var section by remember { mutableStateOf("MUSIC") }
    var filter by remember { mutableStateOf("All songs") }
    var current by remember { mutableStateOf<MediaTrack?>(null) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var timerMinutes by remember { mutableStateOf(0) }
    var timerRunning by remember { mutableStateOf(false) }
    var showEffects by remember { mutableStateOf(false) }
    var bass by remember { mutableFloatStateOf(0f) }
    var virtual by remember { mutableFloatStateOf(0f) }
    var eqBand by remember { mutableFloatStateOf(0f) }
    var equalizer by remember { mutableStateOf<Equalizer?>(null) }
    var bassBoost by remember { mutableStateOf<BassBoost?>(null) }
    var virtualizer by remember { mutableStateOf<Virtualizer?>(null) }
    val scope = rememberCoroutineScope()

    DisposableEffect(player.audioSessionId) {
        try {
            equalizer = Equalizer(0, player.audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, player.audioSessionId).apply { enabled = true }
            virtualizer = Virtualizer(0, player.audioSessionId).apply { enabled = true }
        } catch (_: Exception) { }
        onDispose {
            equalizer?.release(); bassBoost?.release(); virtualizer?.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            playing = player.isPlaying
            if (player.duration > 0) progress = player.currentPosition.toFloat() / player.duration
            delay(400)
        }
    }
    LaunchedEffect(timerRunning, timerMinutes) {
        if (timerRunning && timerMinutes > 0) {
            delay(timerMinutes * 60_000L)
            player.pause()
            timerRunning = false
            timerMinutes = 0
        }
    }

    val source = if (section == "VIDEO") videos else audio
    val visible = source.filter { it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true) }
        .filter { when (filter) {
            "Favorites" -> it.id.toString() in favorites
            "Playlists" -> it.id.toString() in playlists
            "Folders" -> true
            else -> true
        } }

    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF111B38), Ink, Color(0xFF21163B))))) {
        Box(Modifier.size(260.dp).offset(x = 210.dp, y = 40.dp).blur(80.dp).background(Violet.copy(.32f), CircleShape))
        Box(Modifier.size(230.dp).offset(x = (-100).dp, y = 430.dp).blur(80.dp).background(Cyan.copy(.20f), CircleShape))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("XEUS", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                    Text("MUSIC  •  SOUND WITHOUT LIMITS", color = Cyan, fontSize = 9.sp, letterSpacing = 1.8.sp)
                }
                GlassIcon(Icons.Default.GraphicEq) { showEffects = true }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                placeholder = { Text("Search your library…", color = Color.LightGray) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Cyan) }, singleLine = true,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Cyan, unfocusedBorderColor = Color.White.copy(.15f),
                    focusedContainerColor = Glass, unfocusedContainerColor = Glass, focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("MUSIC", "VIDEO").forEach { label ->
                    FilterChip(section == label, { section = label; filter = "All songs" }, { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Cyan.copy(.22f), selectedLabelColor = Cyan, labelColor = Color.White))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { filter = "Favorites" }) { Text("♥ Faves", color = if (filter == "Favorites") Cyan else Color.White) }
                TextButton(onClick = { filter = "Playlists" }) { Text("♫ Queue", color = if (filter == "Playlists") Cyan else Color.White) }
            }
            if (!granted) {
                GlassCard { Text("Give XEUS access to your local media library.", color = Color.White); Button(onClick = requestPermission) { Text("Grant access") } }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (section == "VIDEO") "YOUR VIDEOS" else "YOUR MUSIC", color = Color.LightGray, fontSize = 10.sp, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                    Text("${visible.size} items", color = Color.LightGray, fontSize = 11.sp)
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                    items(visible, key = { "${section}-${it.id}" }) { item ->
                        MediaRow(item, current?.id == item.id, item.id.toString() in favorites,
                            { favorites = if (item.id.toString() in favorites) favorites - item.id.toString() else favorites + item.id.toString()
                              prefs.edit().putStringSet("favorites", favorites).apply() },
                            { playlists = playlists + item.id.toString(); prefs.edit().putStringSet("playlist", playlists).apply() },
                            {
                                current = item
                                player.setMediaItem(MediaItem.fromUri(item.uri)); player.prepare(); player.play()
                            })
                    }
                }
            }
            current?.let { track ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Brush.linearGradient(listOf(Cyan, Violet)), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Icon(if (track.isVideo) Icons.Default.Movie else Icons.Default.MusicNote, null, tint = Ink)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                            Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = Color.LightGray, fontSize = 11.sp)
                        }
                        IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Cyan)
                        }
                        IconButton(onClick = { showEffects = true }) { Icon(Icons.Default.Tune, null, tint = Color.White) }
                    }
                    Slider(progress.coerceIn(0f, 1f), { progress = it }, onValueChangeFinished = {
                        if (player.duration > 0) player.seekTo((progress * player.duration).toLong())
                    }, colors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Sleep timer", color = Color.LightGray, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { timerMinutes = if (timerMinutes == 0) 15 else if (timerMinutes == 15) 30 else if (timerMinutes == 30) 60 else 0
                            timerRunning = timerMinutes > 0 }) {
                            Text(if (timerRunning) "${timerMinutes} min active" else "Off / Set", color = Cyan)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showEffects) {
        AlertDialog(onDismissRequest = { showEffects = false },
            title = { Text("XEUS SOUND LAB", color = Color.White) },
            text = {
                Column {
                    Text("Equalizer", color = Cyan)
                    Text("Master tone", color = Color.White, fontSize = 12.sp)
                    Slider(eqBand, { value -> eqBand = value
                        try {
                            val eq = equalizer
                            if (eq != null && eq.numberOfBands > 0) {
                                val band = 0.toShort()
                                val range = eq.bandLevelRange
                                eq.setBandLevel(band, (range[0] + (range[1] - range[0]) * value).toInt().toShort())
                            }
                        } catch (_: Exception) {}
                    })
                    Text("Bass boost", color = Color.White, fontSize = 12.sp)
                    Slider(bass, { value -> bass = value; try { bassBoost?.setStrength((value * 1000).toInt().toShort()) } catch (_: Exception) {} })
                    Text("3D virtualizer", color = Color.White, fontSize = 12.sp)
                    Slider(virtual, { value -> virtual = value; try { virtualizer?.setStrength((value * 1000).toInt().toShort()) } catch (_: Exception) {} })
                    Text("Effects availability depends on the Android device.", color = Color.LightGray, fontSize = 10.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showEffects = false }) { Text("Done", color = Cyan) } },
            containerColor = Color(0xFF171B2B), titleContentColor = Color.White)
    }
}

@Composable
private fun MediaRow(track: MediaTrack, active: Boolean, favorite: Boolean,
                     onFavorite: () -> Unit, onQueue: () -> Unit, onPlay: () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(43.dp).background(Brush.linearGradient(listOf(Cyan.copy(.8f), Violet)), RoundedCornerShape(13.dp))
                .clickable { onPlay() }, contentAlignment = Alignment.Center) {
                Icon(if (track.isVideo) Icons.Default.PlayCircle else Icons.Default.MusicNote, null, tint = Ink)
            }
            Column(Modifier.weight(1f).padding(horizontal = 11.dp).clickable { onPlay() }) {
                Text(track.title, color = if (active) Cyan else Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${track.artist}  •  ${track.album}", color = Color.LightGray, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onQueue) { Icon(Icons.Default.PlaylistAdd, null, tint = Color.LightGray) }
            IconButton(onClick = onFavorite) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = if (favorite) Color(0xFFFF7DAA) else Color.LightGray) }
        }
    }
}

@Composable
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color.White.copy(.14f), Color.White.copy(.045f))),
        RoundedCornerShape(22.dp)).padding(12.dp), content = content)
}

@Composable
private fun GlassIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).background(Glass, CircleShape).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Cyan)
    }
}
