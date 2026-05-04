package com.example.armusik

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.armusik.ui.theme.ARMusikTheme
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {
    private var _isInPipMode = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MusicPlayerApp(_isInPipMode.value)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _isInPipMode.value = isInPictureInPictureMode
    }
}

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val uri: Uri,
)

data class TimedLyric(
    val timeMs: Long,
    val text: String
)

data class Playlist(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val songs: List<Song> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun MusicPlayerApp(isInPipMode: Boolean = false) {
    val systemTheme = isSystemInDarkTheme()
    var isDarkMode by remember { mutableStateOf(systemTheme) }
    var isSplashVisible by remember { mutableStateOf(true) }

    ARMusikTheme(darkTheme = isDarkMode) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LaunchedEffect(Unit) {
                delay(2000)
                isSplashVisible = false
            }

            // MainContent selalu ada agar state (player, songs) tidak hilang saat PiP
                MainContent(
                    isDarkMode = isDarkMode,
                    onThemeToggle = { isDarkMode = it },
                    isInPipMode = isInPipMode
                )

                // Splash screen hanya menutupi di atasnya
                AnimatedVisibility(
                    visible = isSplashVisible && !isInPipMode,
                    enter = fadeIn(),
                    exit = fadeOut(animationSpec = tween(1000))
                ) {
                    SplashContent()
                }
        }
    }
}

@Composable
fun PipPlayerScreen(
    currentSong: Song?,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = currentSong?.title ?: "Tidak ada lagu",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = currentSong?.artist ?: "Unknown",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPreviousClick, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.SkipPrevious, null, tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onPlayPauseClick, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                IconButton(onClick = onNextClick, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.SkipNext, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun SplashContent() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        var startAnim by remember { mutableStateOf(false) }
        val scale by animateFloatAsState(
            targetValue = if (startAnim) 1.1f else 0.9f,
            animationSpec = repeatable(
                iterations = Int.MAX_VALUE,
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scale"
        )
        val alpha by animateFloatAsState(
            targetValue = if (startAnim) 1f else 0f,
            animationSpec = tween(1000),
            label = "alpha"
        )

        LaunchedEffect(Unit) { startAnim = true }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer(alpha = alpha)
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier
                    .size(140.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "AR Musik",
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 2.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Harmoni dalam Genggaman",
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun MainContent(
    isDarkMode: Boolean,
    onThemeToggle: (Boolean) -> Unit,
    isInPipMode: Boolean = false
) {
    val context = LocalContext.current
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var hasPermission by remember { mutableStateOf(value = false) }
    var player by remember { mutableStateOf<Player?>(null) }
    var controllerFuture by remember { mutableStateOf<ListenableFuture<MediaController>?>(null) }
    var selectedSongForActions by remember { mutableStateOf<Song?>(null) }
    
    // Playlist & Album State
    var customPlaylists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var customAlbums by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var playCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var customLyrics by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var playlistDialogTitle by remember { mutableStateOf("Daftar Putar") }
    var selectedPlaylistForDetail by remember { mutableStateOf<Playlist?>(null) }
    var showEditLyricsDialog by remember { mutableStateOf(false) }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { installApk(context, it) }
    }

    // Persistent storage logic
    LaunchedEffect(Unit) {
        val savedPlaylists = MusicPersistence.loadPlaylists(context, "playlists")
        if (savedPlaylists.isNotEmpty()) customPlaylists = savedPlaylists
        
        val savedAlbums = MusicPersistence.loadPlaylists(context, "albums")
        if (savedAlbums.isNotEmpty()) customAlbums = savedAlbums

        playCounts = MusicPersistence.loadPlayCounts(context)
        customLyrics = MusicPersistence.loadCustomLyrics(context)
    }

    LaunchedEffect(customPlaylists) {
        MusicPersistence.savePlaylists(context, "playlists", customPlaylists)
    }
    LaunchedEffect(customAlbums) {
        MusicPersistence.savePlaylists(context, "albums", customAlbums)
    }
    LaunchedEffect(playCounts) {
        MusicPersistence.savePlayCounts(context, playCounts)
    }
    LaunchedEffect(customLyrics) {
        MusicPersistence.saveCustomLyrics(context, customLyrics)
    }

    // Drawer state
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var currentScreen by remember { mutableStateOf("Beranda") }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    
    // Sleep Timer State
    var sleepTimerMillis by remember { mutableLongStateOf(0L) }
    var isSleepTimerActive by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    // Equalizer State
    var showInternalEqualizer by remember { mutableStateOf(false) }
    var currentAudioSessionId by remember { mutableIntStateOf(0) }

    // Notifikasi Headset (Hanset)
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_HEADSET_PLUG) {
                    val state = intent.getIntExtra("state", -1)
                    when (state) {
                        1 -> Toast.makeText(context, "Headset Terhubung! Selamat menikmati musik.", Toast.LENGTH_SHORT).show()
                        0 -> Toast.makeText(context, "Headset Dicabut.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_HEADSET_PLUG)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    LaunchedEffect(isSleepTimerActive) {
        if (isSleepTimerActive) {
            while (isSleepTimerActive && sleepTimerMillis > 0) {
                delay(1000)
                sleepTimerMillis = (sleepTimerMillis - 1000).coerceAtLeast(0)
            }
            if (isSleepTimerActive) {
                player?.pause()
                (context as? android.app.Activity)?.finish()
            }
        }
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            onDismiss = { showSleepTimerDialog = false },
            onSetTimer = { millis ->
                sleepTimerMillis = millis
                isSleepTimerActive = millis > 0
            }
        )
    }

    if (showInternalEqualizer && currentAudioSessionId != 0) {
        InternalEqualizerDialog(
            audioSessionId = currentAudioSessionId,
            onDismiss = { showInternalEqualizer = false }
        )
    }

    BackHandler(enabled = isPlayerExpanded || selectedSongForActions != null) {
        if (selectedSongForActions != null) {
            selectedSongForActions = null
        } else {
            isPlayerExpanded = false
        }
    }

    // Objek untuk memantau lifecycle (untuk pemindaian otomatis)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (hasPermission) {
                    scope.launch {
                        val fetchedSongs = withContext(Dispatchers.IO) {
                            fetchLocalSongs(context)
                        }
                        songs = fetchedSongs
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionsToRequest = remember {
        mutableListOf<String>().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val storageGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            results[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            results[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        
        hasPermission = storageGranted
        if (storageGranted) {
            scope.launch {
                val fetchedSongs = withContext(Dispatchers.IO) {
                    fetchLocalSongs(context)
                }
                songs = fetchedSongs
            }
        } else {
            Toast.makeText(context, "Izin akses file diperlukan untuk memutar musik", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        val allGranted = permissionsToRequest.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            hasPermission = true
            val fetchedSongs = withContext(Dispatchers.IO) {
                fetchLocalSongs(context)
            }
            songs = fetchedSongs
        } else {
            launcher.launch(permissionsToRequest.toTypedArray())
        }

        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                player = future.get()
            }, 
            MoreExecutors.directExecutor(),
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            controllerFuture?.let { MediaController.releaseFuture(it) }
        }
    }

    var isPlaying by remember { mutableStateOf(value = false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var currentMediaId by remember { mutableStateOf<String?>(null) }
    var shuffleModeEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }

    val currentSong by remember(songs, currentMediaId) {
        derivedStateOf { songs.find { it.id.toString() == currentMediaId } }
    }

    if (showEditLyricsDialog && currentSong != null) {
        EditLyricsDialog(
            initialLyrics = customLyrics[currentSong!!.id.toString()] ?: "",
            onDismiss = { showEditLyricsDialog = false },
            onSave = { newLyrics: String ->
                customLyrics = customLyrics.toMutableMap().apply {
                    this[currentSong!!.id.toString()] = newLyrics
                }
                showEditLyricsDialog = false
            }
        )
    }

    if (isInPipMode) {
        PipPlayerScreen(
            currentSong = currentSong,
            isPlaying = isPlaying,
            onPlayPauseClick = { if (isPlaying) player?.pause() else player?.play() },
            onNextClick = { player?.seekToNext() },
            onPreviousClick = { player?.seekToPrevious() }
        )
        return
    }

    player?.let { p ->
        DisposableEffect(p) {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        duration = p.duration
                    }
                }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    currentMediaId = mediaItem?.mediaId
                    // Tambahkan jumlah putar saat lagu berganti
                    mediaItem?.mediaId?.let { id ->
                        playCounts = playCounts.toMutableMap().apply {
                            this[id] = (this[id] ?: 0) + 1
                        }
                    }
                }
                override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                    shuffleModeEnabled = enabled
                }
                override fun onRepeatModeChanged(mode: Int) {
                    repeatMode = mode
                }
            }
            p.addListener(listener)
            isPlaying = p.isPlaying
            duration = p.duration
            currentMediaId = p.currentMediaItem?.mediaId
            shuffleModeEnabled = p.shuffleModeEnabled
            repeatMode = p.repeatMode
            
            onDispose { p.removeListener(listener) }
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            currentPosition = player?.currentPosition ?: 0L
            delay(30) // Update lebih cepat untuk animasi mulus (30ms)
        }
    }

    val blurRadius by animateDpAsState(
        targetValue = if (selectedSongForActions != null) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy),
        label = "blur_animation"
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "AR Musik",
                    modifier = Modifier.padding(16.dp),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Home, null) },
                    label = { Text("Beranda") },
                    selected = currentScreen == "Beranda",
                    onClick = {
                        currentScreen = "Beranda"
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.MusicNote, null) },
                    label = { Text("Semua Lagu") },
                    selected = currentScreen == "Semua Lagu",
                    onClick = {
                        currentScreen = "Semua Lagu"
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Album, null) },
                    label = { Text("Album Saya") },
                    selected = currentScreen == "Album Saya",
                    onClick = {
                        currentScreen = "Album Saya"
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null) },
                    label = { Text("Daftar Putar") },
                    selected = currentScreen == "Daftar Putar",
                    onClick = {
                        currentScreen = "Daftar Putar"
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
                Spacer(modifier = Modifier.weight(1f))
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("Pengaturan") },
                    selected = currentScreen == "Pengaturan",
                    onClick = {
                        currentScreen = "Pengaturan"
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.blur(blurRadius),
                topBar = {
                    MyTopBar(
                        title = currentScreen,
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onRefreshClick = {
                            scope.launch {
                                val fetchedSongs = withContext(Dispatchers.IO) {
                                    fetchLocalSongs(context)
                                }
                                songs = fetchedSongs
                                Toast.makeText(context, "Daftar musik diperbarui", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                },
                bottomBar = {
                    val song = currentSong
                    if (song != null && player != null) {
                        Box(modifier = Modifier.clickable { isPlayerExpanded = true }) {
                            PlayerControlBar(
                                song = song,
                                isPlaying = isPlaying,
                                currentPosition = currentPosition,
                                duration = duration,
                                onPlayPauseClick = {
                                    if (isPlaying) player?.pause() else player?.play()
                                },
                                onNextClick = { player?.seekToNext() },
                                onPreviousClick = { player?.seekToPrevious() },
                                onSeek = { position: Float -> 
                                    player?.seekTo(position.toLong()) 
                                }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(400)) togetherWith
                                    fadeOut(animationSpec = tween(400))
                        },
                        label = "screen_transition"
                    ) { screen ->
                        val song = currentSong
                        val topSongs = remember(songs, playCounts) {
                            songs.filter { playCounts.containsKey(it.id.toString()) }
                                .sortedByDescending { playCounts[it.id.toString()] ?: 0 }
                                .take(5)
                        }

                        when (screen) {
                            "Beranda" -> {
                                HomeScreen(
                                    songs = topSongs.ifEmpty { songs.take(5) },
                                    topTracksTitle = if (topSongs.isNotEmpty()) "Sering Diputar" else "Lagu Terbaru",
                                    currentSong = song,
                                    selectedSong = selectedSongForActions,
                                    isPlaying = isPlaying,
                                    onSongClick = { song ->
                                        val mediaItems = songs.map { s ->
                                            MediaItem.Builder()
                                                .setMediaId(s.id.toString())
                                                .setUri(s.uri)
                                                .setMediaMetadata(
                                                    MediaMetadata.Builder()
                                                        .setTitle(s.title)
                                                        .setArtist(s.artist)
                                                        .build()
                                                )
                                                .build()
                                        }
                                        val startIndex = songs.indexOf(song)
                                        player?.setMediaItems(mediaItems, startIndex, 0L)
                                        player?.prepare()
                                        player?.play()
                                    },
                                    onSongLongClick = { selectedSongForActions = it },
                                    onPlayPauseClick = {
                                        if (isPlaying) player?.pause() else player?.play()
                                    },
                                    onSeeAllClick = { currentScreen = "Semua Lagu" }
                                )
                            }
                            "Semua Lagu" -> {
                                AllSongsScreen(
                                    hasPermission = hasPermission,
                                    songs = songs,
                                    currentMediaId = currentMediaId,
                                    selectedSong = selectedSongForActions,
                                    onSongClick = { song ->
                                        val mediaItems = songs.map { s ->
                                            MediaItem.Builder()
                                                .setMediaId(s.id.toString())
                                                .setUri(s.uri)
                                                .setMediaMetadata(
                                                    MediaMetadata.Builder()
                                                        .setTitle(s.title)
                                                        .setArtist(s.artist)
                                                        .build()
                                                )
                                                .build()
                                        }
                                        val startIndex = songs.indexOf(song)
                                        player?.setMediaItems(mediaItems, startIndex, 0L)
                                        player?.prepare()
                                        player?.play()
                                    },
                                    onSongLongClick = { selectedSongForActions = it },
                                    onRequestPermission = {
                                        launcher.launch(permissionsToRequest.toTypedArray())
                                    }
                                )
                            }
                            "Album Saya" -> {
                                if (selectedPlaylistForDetail != null) {
                                    PlaylistDetailScreen(
                                        playlist = selectedPlaylistForDetail!!,
                                        onBackClick = { selectedPlaylistForDetail = null },
                                        onSongClick = { song: Song ->
                                            val mediaItems = selectedPlaylistForDetail!!.songs.map { s ->
                                                MediaItem.Builder()
                                                    .setMediaId(s.id.toString())
                                                    .setUri(s.uri)
                                                    .setMediaMetadata(
                                                        MediaMetadata.Builder()
                                                            .setTitle(s.title)
                                                            .setArtist(s.artist)
                                                            .build()
                                                    )
                                                    .build()
                                            }
                                            val startIndex = selectedPlaylistForDetail!!.songs.indexOf(song)
                                            player?.setMediaItems(mediaItems, startIndex, 0L)
                                            player?.prepare()
                                            player?.play()
                                        }
                                    )
                                } else {
                                    PlaylistScreen(
                                        title = "Album Saya",
                                        playlists = customAlbums,
                                        onCreatePlaylist = { name: String ->
                                            customAlbums = customAlbums + Playlist(name = name)
                                        },
                                        onDeletePlaylist = { playlist ->
                                            customAlbums = customAlbums.filter { it.id != playlist.id }
                                        },
                                        onPlaylistClick = { playlist: Playlist -> selectedPlaylistForDetail = playlist }
                                    )
                                }
                            }
                            "Daftar Putar" -> {
                                if (selectedPlaylistForDetail != null) {
                                    PlaylistDetailScreen(
                                        playlist = selectedPlaylistForDetail!!,
                                        onBackClick = { selectedPlaylistForDetail = null },
                                        onSongClick = { song: Song ->
                                            val mediaItems = selectedPlaylistForDetail!!.songs.map { s ->
                                                MediaItem.Builder()
                                                    .setMediaId(s.id.toString())
                                                    .setUri(s.uri)
                                                    .setMediaMetadata(
                                                        MediaMetadata.Builder()
                                                            .setTitle(s.title)
                                                            .setArtist(s.artist)
                                                            .build()
                                                    )
                                                    .build()
                                            }
                                            val startIndex = selectedPlaylistForDetail!!.songs.indexOf(song)
                                            player?.setMediaItems(mediaItems, startIndex, 0L)
                                            player?.prepare()
                                            player?.play()
                                        }
                                    )
                                } else {
                                    PlaylistScreen(
                                        title = "Daftar Putar",
                                        playlists = customPlaylists,
                                        onCreatePlaylist = { name: String ->
                                            customPlaylists = customPlaylists + Playlist(name = name)
                                        },
                                        onDeletePlaylist = { playlist ->
                                            customPlaylists = customPlaylists.filter { it.id != playlist.id }
                                        },
                                        onPlaylistClick = { playlist: Playlist -> selectedPlaylistForDetail = playlist }
                                    )
                                }
                            }
                            "Pengaturan" -> SettingsScreen(
                                isDarkMode = isDarkMode,
                                onThemeToggle = onThemeToggle,
                                onInstallApk = {
                                    apkPickerLauncher.launch("application/vnd.android.package-archive")
                                },
                                onScanMusic = {
                                    scope.launch {
                                        val fetchedSongs = withContext(Dispatchers.IO) {
                                            fetchLocalSongs(context)
                                        }
                                        songs = fetchedSongs
                                        Toast.makeText(context, "Musik diperbarui. Mencari lirik...", Toast.LENGTH_SHORT).show()
                                        
                                        // Auto-fetch lirik untuk semua lagu yang belum punya lirik
                                        withContext(Dispatchers.IO) {
                                            val currentLyrics = customLyrics.toMutableMap()
                                            var foundCount = 0
                                            
                                            fetchedSongs.forEach { song ->
                                                val songId = song.id.toString()
                                                if (currentLyrics[songId].isNullOrBlank()) {
                                                    // 1. Coba lirik lokal (metadata)
                                                    val local = fetchLyrics(context, song.uri)
                                                    if (local != null) {
                                                        currentLyrics[songId] = local
                                                        foundCount++
                                                    } else {
                                                        // 2. Coba lirik online (dengan delay agar tidak terkena limit API)
                                                        delay(300) 
                                                        val online = fetchLyricsOnline(song.artist, song.title)
                                                        if (online != null) {
                                                            currentLyrics[songId] = online
                                                            foundCount++
                                                        }
                                                    }
                                                }
                                            }
                                            
                                            if (foundCount > 0) {
                                                withContext(Dispatchers.Main) {
                                                    customLyrics = currentLyrics
                                                    Toast.makeText(context, "$foundCount lirik baru berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                withContext(Dispatchers.Main) {
                                                    Toast.makeText(context, "Pencarian lirik selesai.", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                },
                                onEqualizerClick = {
                                    val controller = player as? MediaController
                                    val extras = controller?.connectedToken?.extras ?: Bundle.EMPTY
                                    val sessionId = extras.getInt("audio_session_id", 0)
                                    if (sessionId != 0) {
                                        currentAudioSessionId = sessionId
                                        showInternalEqualizer = true
                                    } else {
                                        Toast.makeText(context, "Putar musik dahulu untuk menggunakan equalizer", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = selectedSongForActions != null && !showAddToPlaylistDialog,
                enter = fadeIn(animationSpec = tween(400)) + scaleIn(
                    initialScale = 0.8f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
                ),
                exit = fadeOut(animationSpec = tween(300)) + scaleOut(targetScale = 0.8f)
            ) {
                if (selectedSongForActions != null) {
                    SongActionOverlay(
                        song = selectedSongForActions!!,
                        onDismiss = { selectedSongForActions = null },
                        onDelete = {
                            Toast.makeText(context, "Hapus: ${selectedSongForActions?.title}", Toast.LENGTH_SHORT).show()
                        },
                        onAddToPlaylist = { title ->
                            playlistDialogTitle = title
                            showAddToPlaylistDialog = true
                        }
                    )
                }
            }
            
            if (showAddToPlaylistDialog && selectedSongForActions != null) {
                AddToPlaylistDialog(
                    title = playlistDialogTitle,
                    playlists = if (playlistDialogTitle == "Album") customAlbums else customPlaylists,
                    onDismiss = { showAddToPlaylistDialog = false; selectedSongForActions = null },
                    onPlaylistSelected = { playlist: Playlist ->
                        if (playlistDialogTitle == "Album") {
                            customAlbums = customAlbums.map { p ->
                                if (p.id == playlist.id) p.copy(songs = p.songs + selectedSongForActions!!) else p
                            }
                        } else {
                            customPlaylists = customPlaylists.map { p ->
                                if (p.id == playlist.id) p.copy(songs = p.songs + selectedSongForActions!!) else p
                            }
                        }
                        showAddToPlaylistDialog = false
                        selectedSongForActions = null
                        Toast.makeText(context, "Ditambahkan ke ${playlist.name}", Toast.LENGTH_SHORT).show()
                    },
                    onCreateNew = { name: String ->
                        val newPlaylist = Playlist(name = name, songs = listOf(selectedSongForActions!!))
                        if (playlistDialogTitle == "Album") {
                            customAlbums = customAlbums + newPlaylist
                        } else {
                            customPlaylists = customPlaylists + newPlaylist
                        }
                        showAddToPlaylistDialog = false
                        selectedSongForActions = null
                        Toast.makeText(context, "$playlistDialogTitle baru dibuat: $name", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        val song = currentSong
        if (song != null && player != null) {
            AnimatedVisibility(
                visible = isPlayerExpanded,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(400)
                )
            ) {
                FullPlayerScreen(
                    song = song,
                    isPlaying = isPlaying,
                    currentPosition = currentPosition,
                    duration = duration,
                    sleepTimerMillis = sleepTimerMillis,
                    isSleepTimerActive = isSleepTimerActive,
                    shuffleModeEnabled = shuffleModeEnabled,
                    repeatMode = repeatMode,
                    onPlayPauseClick = { if (isPlaying) player?.pause() else player?.play() },
                    onNextClick = { player?.seekToNext() },
                    onPreviousClick = { player?.seekToPrevious() },
                    onSeek = { position: Float -> player?.seekTo(position.toLong()) },
                    onShuffleClick = { player?.shuffleModeEnabled = !shuffleModeEnabled },
                    onRepeatClick = {
                        val nextMode = when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        player?.repeatMode = nextMode
                    },
                    onPlaylistClick = { 
                        isPlayerExpanded = false
                        currentScreen = "Daftar Putar"
                    },
                    onSleepTimerClick = { showSleepTimerDialog = true },
                    onEqualizerClick = { 
                        val controller = player as? MediaController
                        val extras = controller?.connectedToken?.extras ?: Bundle.EMPTY
                        val sessionId = extras.getInt("audio_session_id", 0)
                        
                        if (sessionId != 0) {
                            currentAudioSessionId = sessionId
                            showInternalEqualizer = true
                        } else {
                            Toast.makeText(context, "Audio session belum siap", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onEditLyricsClick = { showEditLyricsDialog = true },
                    customLyrics = customLyrics,
                    onLyricsFetched = { fetchedLyrics ->
                        customLyrics = customLyrics.toMutableMap().apply {
                            this[song.id.toString()] = fetchedLyrics
                        }
                    },
                    onAutoCreateLyrics = {
                        scope.launch {
                            val onlineLyrics = fetchLyricsOnline(song.artist, song.title)
                            if (onlineLyrics != null) {
                                customLyrics = customLyrics.toMutableMap().apply {
                                    this[song.id.toString()] = onlineLyrics
                                }
                                Toast.makeText(context, "Lirik berhasil dibuat otomatis!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Gagal menemukan lirik otomatis", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onClose = { isPlayerExpanded = false }
                )
            }
        }
    }
}

fun installApk(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Gagal menginstal APK: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

fun launchEqualizer(context: Context) {
    // Fungsi ini sekarang jarang dipanggil karena logika pindah ke dalam Composable
    // agar bisa mengakses audioSessionId dari MediaController
    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    }
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "Equalizer sistem tidak ditemukan", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun InternalEqualizerDialog(
    audioSessionId: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val equalizer = remember(audioSessionId) {
        try {
            android.media.audiofx.Equalizer(0, audioSessionId).apply { enabled = true }
        } catch (_: Exception) {
            null
        }
    }

    DisposableEffect(equalizer) {
        onDispose {
            try {
                equalizer?.enabled = false
                equalizer?.release()
            } catch (_: Exception) {}
        }
    }

    if (equalizer == null) {
        Toast.makeText(context, "Gagal menginisialisasi Equalizer", Toast.LENGTH_SHORT).show()
        onDismiss()
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Equalizer Internal") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val numBands = equalizer.numberOfBands.toInt()
                val minLevel = equalizer.bandLevelRange[0].toFloat()
                val maxLevel = equalizer.bandLevelRange[1].toFloat()

                repeat(numBands) { band ->
                    val freq = equalizer.getCenterFreq(band.toShort()) / 1000
                    var level by remember { mutableFloatStateOf(equalizer.getBandLevel(band.toShort()).toFloat()) }

                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = if (freq < 1000) "${freq}Hz" else "${freq / 1000.0}kHz", fontSize = 12.sp)
                            Text(text = "${(level / 100).toInt()} dB", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = level,
                            onValueChange = {
                                level = it
                                equalizer.setBandLevel(band.toShort(), it.toInt().toShort())
                            },
                            valueRange = minLevel..maxLevel,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Selesai") }
        }
    )
}

@Composable
fun SleepTimerDialog(
    onDismiss: () -> Unit,
    onSetTimer: (Long) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Waktu Tidur") },
        text = {
            Column {
                val options = listOf(
                    "Matikan Timer" to 0L,
                    "15 Menit" to 15 * 60 * 1000L,
                    "30 Menit" to 30 * 60 * 1000L,
                    "60 Menit" to 60 * 60 * 1000L
                )
                options.forEach { (label, millis) ->
                    TextButton(
                        onClick = { onSetTimer(millis); onDismiss() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun FullPlayerScreen(
    song: Song,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    sleepTimerMillis: Long,
    isSleepTimerActive: Boolean,
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onSeek: (Float) -> Unit,
    onShuffleClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onPlaylistClick: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onEditLyricsClick: () -> Unit,
    onAutoCreateLyrics: () -> Unit,
    onLyricsFetched: (String) -> Unit,
    customLyrics: Map<String, String>,
    onClose: () -> Unit
) {
    var showLyrics by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var lyrics by remember { mutableStateOf<String?>(null) }
    var isLoadingLyrics by remember { mutableStateOf(false) }
    
    val timedLyrics = remember(lyrics) {
        lyrics?.let { parseLrc(it) } ?: emptyList()
    }
    
    val activeLyricIndex = remember(currentPosition, timedLyrics) {
        timedLyrics.indexOfLast { it.timeMs <= currentPosition }
    }
    
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    LaunchedEffect(song.id) {
        // Reset lirik saat lagu berganti agar tidak menampilkan lirik lagu sebelumnya
        lyrics = null
        isLoadingLyrics = false
    }

    LaunchedEffect(song.id, showLyrics, customLyrics) {
        if (showLyrics) {
            val savedLyrics = customLyrics[song.id.toString()]
            if (!savedLyrics.isNullOrBlank()) {
                lyrics = savedLyrics
            } else if (lyrics == null) {
                isLoadingLyrics = true
                // Mencoba ambil lirik lokal dulu
                val localLyrics = withContext(Dispatchers.IO) {
                    fetchLyrics(context, song.uri)
                }
                
                if (localLyrics != null) {
                    lyrics = localLyrics
                    onLyricsFetched(localLyrics) // Simpan otomatis ke perangkat
                    isLoadingLyrics = false
                } else {
                    // Jika lokal kosong, otomatis coba cari online
                    val onlineLyrics = fetchLyricsOnline(song.artist, song.title)
                    if (onlineLyrics != null) {
                        lyrics = onlineLyrics
                        onLyricsFetched(onlineLyrics) // Simpan otomatis ke perangkat agar tidak loading lagi
                    }
                    isLoadingLyrics = false
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close", modifier = Modifier.size(32.dp))
                }
                
                if (isSleepTimerActive) {
                    Text(
                        text = "Tidur: ${formatTime(sleepTimerMillis)}",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = onSleepTimerClick) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Sleep Timer",
                        tint = if (isSleepTimerActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }

                val activity = LocalContext.current as? android.app.Activity
                IconButton(onClick = { activity?.enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().build()) }) {
                    Icon(
                        imageVector = Icons.Default.PictureInPicture,
                        contentDescription = "Picture in Picture",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            
            Spacer(modifier = Modifier.weight(0.2f))
            
            Crossfade(targetState = showLyrics, label = "lyrics_fade", modifier = Modifier.weight(1f)) { isLyricsVisible ->
                if (isLyricsVisible) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { showLyrics = false },
                        contentAlignment = Alignment.Center
                    ) {
                        val boxHeightPx = with(density) { constraints.maxHeight }
                        val centerOffsetPx = -(boxHeightPx / 2)

                        LaunchedEffect(activeLyricIndex) {
                            if (activeLyricIndex != -1) {
                                listState.animateScrollToItem(activeLyricIndex, scrollOffset = centerOffsetPx)
                            }
                        }

                        if (isLoadingLyrics) {
                            CircularProgressIndicator()
                        } else if (timedLyrics.isNotEmpty()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                contentPadding = PaddingValues(vertical = with(density) { (boxHeightPx / 2).toDp() })
                            ) {
                                itemsIndexed(timedLyrics) { index: Int, timedLyric: TimedLyric ->
                                    val isActive = index == activeLyricIndex
                                    val fontSize by animateFloatAsState(if (isActive) 32f else 20f, label = "lyric_size")
                                    val alpha by animateFloatAsState(if (isActive) 1f else 0.3f, label = "lyric_alpha")
                                    val scale by animateFloatAsState(if (isActive) 1.1f else 1f, label = "lyric_scale")
                                    
                                    Text(
                                        text = timedLyric.text,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        fontSize = fontSize.sp,
                                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                        lineHeight = 44.sp,
                                        color = if (isActive) Color(0xFF007AFF) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                        modifier = Modifier
                                            .padding(vertical = 20.dp, horizontal = 28.dp)
                                            .graphicsLayer {
                                                this.alpha = alpha
                                                this.scaleX = scale
                                                this.scaleY = scale
                                            }
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = lyrics ?: "Lirik tidak ditemukan untuk lagu ini.",
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    fontSize = 18.sp,
                                    lineHeight = 28.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (lyrics == null && !isLoadingLyrics) {
                                    Spacer(modifier = Modifier.height(24.dp))
                                    Button(onClick = onAutoCreateLyrics) {
                                        Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Cari Otomatis")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        // Animasi Piringan Hitam Berputar
                        val infiniteTransition = rememberInfiniteTransition(label = "diskRotation")
                        val rotation by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 8000, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "diskRotation"
                        )

                        Card(
                            modifier = Modifier
                                .size(320.dp)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    rotationZ = if (isPlaying) rotation else 0f
                                }
                                .clickable { showLyrics = true },
                            shape = CircleShape,
                            elevation = CardDefaults.cardElevation(defaultElevation = 20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Black),
                            border = androidx.compose.foundation.BorderStroke(2.dp, Color.White.copy(alpha = 0.1f))
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                // Alur Piringan Hitam (Grooves)
                                repeat(10) { i ->
                                    Surface(
                                        modifier = Modifier.fillMaxSize(0.9f - (i * 0.08f)),
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.05f))
                                    ) {}
                                }
                                
                                // Bagian Tengah (Label)
                                Surface(
                                    modifier = Modifier.size(110.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    tonalElevation = 4.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.MusicNote, 
                                            contentDescription = null, 
                                            modifier = Modifier.size(55.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                
                                // Lubang Tengah
                                Surface(
                                    modifier = Modifier.size(14.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.background
                                ) {}
                            }
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = song.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Progress Slider Dinamis
            var isDragging by remember { mutableStateOf(false) }
            var sliderPosition by remember { mutableStateOf<Float?>(null) }
            val displayPosition = sliderPosition ?: currentPosition.toFloat()
            
            // Animasi Thumb dan Track saat disentuh
            val thumbScale by animateFloatAsState(if (isDragging) 1.5f else 1f, label = "thumbScale")
            val trackHeight by animateDpAsState(if (isDragging) 10.dp else 6.dp, label = "trackHeight")

            Box(modifier = Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) {
                Slider(
                    value = displayPosition.coerceIn(0f, if (duration > 0) duration.toFloat() else 1f),
                    onValueChange = { 
                        sliderPosition = it 
                        isDragging = true
                    },
                    onValueChangeFinished = {
                        sliderPosition?.let {
                            onSeek(it)
                            sliderPosition = null
                        }
                        isDragging = false
                    },
                    valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
                    modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    )
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = formatTime(displayPosition.toLong()), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = formatTime(duration), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Primary Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousClick, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                }
                
                Surface(
                    onClick = onPlayPauseClick,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                
                IconButton(onClick = onNextClick, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Secondary Controls (Shuffle, Repeat, Playlist)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onShuffleClick) {
                    Icon(Icons.Default.Shuffle, null, tint = if (shuffleModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onRepeatClick) {
                    Icon(if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, null, tint = if (repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onPlaylistClick) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onEqualizerClick) {
                    Icon(Icons.Default.Equalizer, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(Icons.Default.Description, null, tint = if (showLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (showLyrics) {
                    IconButton(onClick = onEditLyricsClick) {
                        Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun SettingsScreen(
    isDarkMode: Boolean,
    onThemeToggle: (Boolean) -> Unit,
    onInstallApk: () -> Unit,
    onScanMusic: () -> Unit,
    onEqualizerClick: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Card Pengaturan Umum
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pengaturan Umum",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                
                // Switch Tema
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = "Mode Gelap", fontWeight = FontWeight.Medium)
                        Text(text = "Aktifkan tema gelap", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = isDarkMode,
                        onCheckedChange = onThemeToggle
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(16.dp))

                // Baris Equalizer
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { 
                        onEqualizerClick()
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = "Equalizer", fontWeight = FontWeight.Medium)
                        Text(text = "Sesuaikan kualitas audio", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(16.dp))
                
                // Scan Musik
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Pindai Musik", fontWeight = FontWeight.Medium)
                        Text(text = "Cari lagu baru di penyimpanan", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = onScanMusic) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pindai")
                    }
                }
            }
        }

        // Card Tentang
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tentang Aplikasi",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "AR Musik adalah aplikasi pemutar musik lokal yang sederhana dan modern, dibangun menggunakan Jetpack Compose dan Media3 (ExoPlayer).",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Versi", fontWeight = FontWeight.Medium)
                    Text(text = "1.0.0", color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Pengembang", fontWeight = FontWeight.Medium)
                    Text(text = "AR Musik Team", color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onInstallApk,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Instal APK Lokal")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyTopBar(title: String, onMenuClick: () -> Unit, onRefreshClick: () -> Unit) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Default.Menu, contentDescription = "Menu")
            }
        },
        actions = {
            if (title == "Beranda" || title == "Semua Lagu") {
                IconButton(onClick = onRefreshClick) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                }
            }
        }
    )
}

@Composable
fun HomeScreen(
    songs: List<Song>,
    currentSong: Song?,
    selectedSong: Song? = null,
    isPlaying: Boolean,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onPlayPauseClick: () -> Unit,
    onSeeAllClick: () -> Unit,
    topTracksTitle: String = "Lagu Terbaru"
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Selamat Datang,",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Nikmati Musikmu",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Pemutar di Beranda (Now Playing Card)
        item {
            if (currentSong != null) {
                Text(
                    text = "Sedang Diputar",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Art Placeholder
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    shape = MaterialTheme.shapes.medium
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentSong.title,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                fontSize = 16.sp
                            )
                            Text(
                                text = currentSong.artist,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        
                        IconButton(
                            onClick = onPlayPauseClick,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    shape = CircleShape
                                )
                                .size(40.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            } else {
                // Empty state or suggestion
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.PlayCircle,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Belum ada musik yang diputar",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick Picks / Recent Songs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = topTracksTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                TextButton(onClick = onSeeAllClick) {
                    Text("Lihat Semua")
                }
            }
        }

        if (songs.isEmpty()) {
            item {
                Text(
                    "Pindai musik di Pengaturan untuk memulai",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(songs, key = { it.id }) { song ->
                SongItem(
                    song = song,
                    isSelected = song.id.toString() == currentSong?.id?.toString(),
                    isBeingLifted = song.id == selectedSong?.id,
                    onClick = { onSongClick(song) },
                    onLongClick = { onSongLongClick(song) }
                )
            }
        }
    }
}

@Composable
fun AllSongsScreen(
    hasPermission: Boolean,
    songs: List<Song>,
    currentMediaId: String?,
    selectedSong: Song? = null,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onRequestPermission: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        if (!hasPermission) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Button(onClick = onRequestPermission) {
                    Text("Izinkan Akses")
                }
            }
        } else if (songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Tidak ada lagu ditemukan.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(), 
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(songs, key = { it.id }) { song ->
                    SongItem(
                        song = song,
                        isSelected = song.id.toString() == currentMediaId,
                        isBeingLifted = song.id == selectedSong?.id,
                        onClick = { onSongClick(song) },
                        onLongClick = { onSongLongClick(song) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistScreen(
    title: String,
    playlists: List<Playlist>,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onPlaylistClick: (Playlist) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Buat $title Baru") },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Nama $title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (playlistName.isNotBlank()) {
                        onCreatePlaylist(playlistName)
                        playlistName = ""
                        showDialog = false
                    }
                }) { Text("Buat") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Batal") }
            }
        )
    }

    if (playlistToDelete != null) {
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            title = { Text("Hapus $title") },
            text = { Text("Apakah Anda yakin ingin menghapus ${playlistToDelete!!.name}?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylist(playlistToDelete!!)
                    playlistToDelete = null
                }) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) { Text("Batal") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Button(onClick = { showDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Buat Baru")
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        if (playlists.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Belum ada ${title.lowercase()} buatan sendiri.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(playlists) { playlist ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onPlaylistClick(playlist) },
                                onLongClick = { playlistToDelete = playlist }
                            ),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(50.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = MaterialTheme.colorScheme.onPrimary)
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(playlist.name, fontWeight = FontWeight.Bold)
                                Text("${playlist.songs.size} Lagu", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    onBackClick: () -> Unit,
    onSongClick: (Song) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(playlist.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        if (playlist.songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Album ini masih kosong.")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(playlist.songs) { song ->
                    SongItem(
                        song = song,
                        isSelected = false,
                        onClick = { onSongClick(song) }
                    )
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    title: String,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onPlaylistSelected: (Playlist) -> Unit,
    onCreateNew: (String) -> Unit
) {
    var showCreateNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (showCreateNew) "Buat $title Baru" else "Tambah ke $title") },
        text = {
            if (showCreateNew) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nama $title") },
                    singleLine = true
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = { showCreateNew = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buat $title Baru")
                    }
                    HorizontalDivider()
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(playlists) { playlist ->
                            ListItem(
                                headlineContent = { Text(playlist.name) },
                                modifier = Modifier.clickable { onPlaylistSelected(playlist) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (showCreateNew) {
                Button(onClick = { if (newName.isNotBlank()) onCreateNew(newName) }) {
                    Text("Buat & Tambah")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

fun fetchLyrics(context: Context, uri: Uri): String? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val lyrics = retriever.extractMetadata(1000) // 1000 is METADATA_KEY_LYRIC
        retriever.release()
        lyrics
    } catch (_: Exception) {
        try { retriever.release() } catch (_: Exception) {}
        null
    }
}

fun fetchLocalSongs(context: Context): List<Song> {
    val songs = mutableListOf<Song>()
    val projection = arrayOf(
        MediaStore.Audio.Media._ID, 
        MediaStore.Audio.Media.TITLE, 
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DISPLAY_NAME
    )
    
    // Menggunakan filter MIME type agar lebih inklusif terhadap file di folder Download
    val selection = "${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'"
    
    try {
        val query = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, 
            projection, 
            selection, 
            null, 
            "${MediaStore.Audio.Media.TITLE} ASC"
        )

        query?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                // Fallback ke nama file jika metadata judul kosong
                val title = cursor.getString(titleCol) ?: cursor.getString(displayNameCol) ?: "Lagu Tidak Dikenal"
                val artist = cursor.getString(artistCol).let { 
                    if (it == null || it == "<unknown>") "Artis Tidak Dikenal" else it 
                }
                
                songs.add(
                    Song(
                        id, 
                        title, 
                        artist, 
                        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    )
                )
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return songs
}

@Composable
fun SongActionOverlay(
    song: Song,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onAddToPlaylist: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
        ) {
            // Options (Terangkat lebih tinggi)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.extraLarge,
                elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
                modifier = Modifier
                    .width(300.dp)
                    .graphicsLayer {
                        translationY = -20f
                    }
            ) {
                Column {
                    ListItem(
                        headlineContent = { Text("Tambahkan ke Daftar Putar", fontWeight = FontWeight.Medium) },
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { onAddToPlaylist("Daftar Putar") }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text("Tambahkan ke Album", fontWeight = FontWeight.Medium) },
                        leadingContent = { Icon(Icons.Default.Album, null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { onAddToPlaylist("Album") }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text("Hapus", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium) },
                        leadingContent = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        modifier = Modifier.clickable { onDelete(); onDismiss() }
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            // Lagu yang "Terangkat" (Statik, tidak mengapung naik-turun)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = 1.08f
                        scaleY = 1.08f
                        translationY = -10f
                        shadowElevation = 50f
                    }
            ) {
                 SongItem(
                     song = song,
                     isSelected = false,
                     onClick = { onDismiss() },
                     onLongClick = { onDismiss() }
                 )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongItem(
    song: Song, 
    isSelected: Boolean, 
    isBeingLifted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.02f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "item_scale"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (isBeingLifted) 0f else 1f
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) 
                MaterialTheme.colorScheme.primaryContainer 
            else 
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isSelected) 4.dp else 0.dp
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelected) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp).padding(end = 12.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = song.artist,
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PlayerControlBar(
    song: Song, 
    isPlaying: Boolean, 
    currentPosition: Long, 
    duration: Long, 
    onPlayPauseClick: () -> Unit, 
    onNextClick: () -> Unit, 
    onPreviousClick: () -> Unit, 
    onSeek: (Float) -> Unit
) {
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    val displayPosition = sliderPosition ?: currentPosition.toFloat()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth(), 
                verticalAlignment = Alignment.CenterVertically, 
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = song.artist,
                        fontSize = 12.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPreviousClick) { 
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Prev", tint = MaterialTheme.colorScheme.primary) 
                    }
                    IconButton(onClick = onPlayPauseClick) { 
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        ) 
                    }
                    IconButton(onClick = onNextClick) { 
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = MaterialTheme.colorScheme.primary) 
                    }
                }
            }
            Slider(
                value = displayPosition.coerceIn(0f, if (duration > 0) duration.toFloat() else 1f),
                onValueChange = { sliderPosition = it },
                onValueChangeFinished = {
                    sliderPosition?.let {
                        onSeek(it)
                        sliderPosition = null
                    }
                },
                valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = formatTime(displayPosition.toLong()), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = formatTime(duration), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val min = totalSeconds / 60
    val sec = totalSeconds % 60
    return "%d:%02d".format(min, sec)
}

@Composable
fun EditLyricsDialog(
    initialLyrics: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialLyrics) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { 
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Edit Lirik")
            }
        },
        text = {
            Column {
                Text(
                    "Gunakan format [menit:detik.milidetik] untuk sinkronisasi.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().height(250.dp),
                    placeholder = { Text("Tulis lirik di sini...") }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text) }) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

suspend fun fetchLyricsOnline(artist: String, title: String): String? {
    return withContext(Dispatchers.IO) {
        try {
            val query = URLEncoder.encode("$title $artist", "UTF-8")
            val url = URL("https://lrclib.net/api/search?q=$query")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 5000
            
            if (connection.responseCode == 200) {
                val response = connection.inputStream.bufferedReader().readText()
                val jsonArray = com.google.gson.JsonParser.parseString(response).asJsonArray
                if (jsonArray.size() > 0) {
                    val firstResult = jsonArray[0].asJsonObject
                    // Ambil syncedLyrics jika ada, jika tidak ambil plainLyrics
                    val synced = firstResult.get("syncedLyrics")
                    if (synced != null && !synced.isJsonNull) {
                        return@withContext synced.asString
                    }
                    val plain = firstResult.get("plainLyrics")
                    if (plain != null && !plain.isJsonNull) {
                        return@withContext plain.asString
                    }
                }
            }
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

fun parseLrc(lrcContent: String): List<TimedLyric> {
    val lyrics = mutableListOf<TimedLyric>()
    var globalOffset = 0L
    val lines = lrcContent.lines()
    
    // Pattern untuk mencari offset: [offset:500]
    val offsetPattern = java.util.regex.Pattern.compile("\\[offset:(-?\\d+)]")
    // Pattern untuk mencari timestamp: [00:00.00]
    val timePattern = java.util.regex.Pattern.compile("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})]")

    for (line in lines) {
        // Cek offset global
        val offsetMatcher = offsetPattern.matcher(line)
        if (offsetMatcher.find()) {
            globalOffset = offsetMatcher.group(1)?.toLong() ?: 0L
            continue
        }

        val timeMatcher = timePattern.matcher(line)
        val timestamps = mutableListOf<Long>()
        var lastTimeEnd = 0
        
        // Cari semua timestamp dalam satu baris (mendukung multiple timestamps)
        while (timeMatcher.find()) {
            val min = timeMatcher.group(1)?.toLong() ?: 0L
            val sec = timeMatcher.group(2)?.toLong() ?: 0L
            val msStr = timeMatcher.group(3) ?: "00"
            val ms = msStr.toLong() * (if (msStr.length == 2) 10 else 1)
            
            timestamps.add((min * 60 * 1000) + (sec * 1000) + ms + globalOffset)
            lastTimeEnd = timeMatcher.end()
        }

        if (timestamps.isNotEmpty()) {
            val text = line.substring(lastTimeEnd).trim()
            if (text.isNotEmpty()) {
                timestamps.forEach { time ->
                    lyrics.add(TimedLyric(time, text))
                }
            }
        }
    }
    return lyrics.sortedBy { it.timeMs }
}

object MusicPersistence {
    private const val PREFS_NAME = "armusik_prefs"
    private val gson = Gson()

    fun savePlaylists(context: Context, key: String, playlists: List<Playlist>) {
        val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = gson.toJson(playlists.map { p ->
            mapOf(
                "id" to p.id,
                "name" to p.name,
                "songs" to p.songs.map { s ->
                    mapOf(
                        "id" to s.id,
                        "title" to s.title,
                        "artist" to s.artist,
                        "uri" to s.uri.toString()
                    )
                }
            )
        })
        sharedPreferences.edit().putString(key, json).apply()
    }

    fun savePlayCounts(context: Context, playCounts: Map<String, Int>) {
        val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = gson.toJson(playCounts)
        sharedPreferences.edit().putString("play_counts", json).apply()
    }

    fun loadPlayCounts(context: Context): Map<String, Int> {
        val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = sharedPreferences.getString("play_counts", null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, Int>>() {}.type
            gson.fromJson(json, type)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun loadPlaylists(context: Context, key: String): List<Playlist> {
        val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = sharedPreferences.getString(key, null) ?: return emptyList()
        
        return try {
            val type = object : TypeToken<List<Map<String, Any>>>() {}.type
            val rawList: List<Map<String, Any>> = gson.fromJson(json, type)
            
            rawList.map { p ->
                @Suppress("UNCHECKED_CAST")
                val songsRaw = p["songs"] as List<Map<String, Any>>
                Playlist(
                    id = p["id"] as String,
                    name = p["name"] as String,
                    songs = songsRaw.map { s ->
                        Song(
                            id = (s["id"] as? Number)?.toLong() ?: 0L,
                            title = s["title"] as? String ?: "Unknown",
                            artist = s["artist"] as? String ?: "Unknown",
                            uri = Uri.parse(s["uri"] as? String ?: "")
                        )
                    }
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    fun saveCustomLyrics(context: Context, customLyrics: Map<String, String>) {
        val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = gson.toJson(customLyrics)
        sharedPreferences.edit().putString("custom_lyrics", json).apply()
    }

    fun loadCustomLyrics(context: Context): Map<String, String> {
        val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = sharedPreferences.getString("custom_lyrics", null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            gson.fromJson(json, type)
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
