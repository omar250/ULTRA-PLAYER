package com.ultraplayer

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.view.WindowManager
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val AppBackground = Color(0xFF070912)
private val SurfaceColor = Color(0xFF13192A)
private val NeonCyan = Color(0xFF39E7FF)
private val NeonPurple = Color(0xFF9D70FF)
private val MutedText = Color(0xFF9AA5BC)

private data class RecentVideo(val uri: String, val name: String)

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = SessionToken(this, android.content.ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        setContent {
            UltraPlayerApp(
                controllerFuture = controllerFuture,
                onPictureInPicture = { enterPlayerPictureInPicture() }
            )
        }
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }

    private fun enterPlayerPictureInPicture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    fun setImmersiveMode(enabled: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UltraPlayerApp(
    controllerFuture: ListenableFuture<MediaController>?,
    onPictureInPicture: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val preferences = remember { context.getSharedPreferences("ultra_player_settings", Context.MODE_PRIVATE) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var recentVideos by remember { mutableStateOf(loadRecentVideos(preferences)) }
    var pendingOpen by remember { mutableStateOf<List<RecentVideo>?>(null) }
    var selectedUri by remember { mutableStateOf<String?>(null) }
    var currentName by remember { mutableStateOf("") }
    var activeTab by remember { mutableIntStateOf(0) }
    var isArabic by remember { mutableStateOf(preferences.getBoolean("arabic", true)) }
    var volume by remember { mutableFloatStateOf(1f) }
    var turboAudio by remember { mutableStateOf(preferences.getBoolean("turbo_audio", true)) }
    var brightness by remember { mutableFloatStateOf(preferences.getFloat("brightness", 0.8f)) }
    var playbackPosition by remember { mutableLongStateOf(0L) }
    var playbackDuration by remember { mutableLongStateOf(0L) }
    var currentlyPlaying by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var externalSubtitle by remember { mutableStateOf<Uri?>(null) }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var eqPreset by remember { mutableIntStateOf(0) }
    var bassLevel by remember { mutableFloatStateOf(0f) }
    var virtualizerEnabled by remember { mutableStateOf(false) }
    var effectMessage by remember { mutableStateOf("") }

    BackHandler(enabled = true) {
        when {
            isFullscreen -> isFullscreen = false
            activeTab != 0 -> activeTab = 0
            else -> {
                controller?.let { mediaController ->
                    runCatching {
                        mediaController.pause()
                        mediaController.stop()
                        mediaController.clearMediaItems()
                    }
                }
                selectedUri = null
                currentName = ""
                activity?.finish()
            }
        }
    }

    LaunchedEffect(controllerFuture) {
        val future = controllerFuture ?: return@LaunchedEffect
        try {
            controller = withContext(Dispatchers.IO) { future.get() }
        } catch (error: Exception) {
            playerError = error.message ?: "Could not connect to playback service"
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val chosen = uris.map { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                RecentVideo(uri.toString(), queryDisplayName(context, uri))
            }
            recentVideos = mergeRecentVideos(chosen, recentVideos)
            saveRecentVideos(preferences, recentVideos)
            pendingOpen = chosen
        }
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            externalSubtitle = uri
            subtitlesEnabled = true
            val player = controller
            if (player != null && player.mediaItemCount > 0) {
                val currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
                val currentPosition = player.currentPosition.coerceAtLeast(0L)
                val queue = (0 until player.mediaItemCount).map { index ->
                    val oldItem = player.getMediaItemAt(index)
                    if (index == currentIndex) mediaItemWithSubtitle(oldItem, uri) else oldItem
                }
                player.setMediaItems(queue, currentIndex, currentPosition)
                player.prepare()
                player.play()
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .build()
            }
        }
    }

    LaunchedEffect(controller, pendingOpen) {
        val player = controller
        val items = pendingOpen
        if (player != null && !items.isNullOrEmpty()) {
            val mediaItems = items.map { mediaItemFor(it, externalSubtitle) }
            val first = items.first()
            val resumePosition = preferences.getLong("resume_${first.uri.hashCode()}", 0L)
            player.setMediaItems(mediaItems, 0, resumePosition.coerceAtLeast(0L))
            player.prepare()
            player.play()
            selectedUri = first.uri
            currentName = first.name
            playerError = null
            pendingOpen = null
            activeTab = 0
        }
    }

    LaunchedEffect(controller, selectedUri) {
        val player = controller ?: return@LaunchedEffect
        while (true) {
            playbackPosition = player.currentPosition.coerceAtLeast(0L)
            playbackDuration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            currentlyPlaying = player.isPlaying
            playbackSpeed = player.playbackParameters.speed
            val uri = selectedUri
            if (uri != null && playbackPosition > 0L) {
                preferences.edit().putLong("resume_${uri.hashCode()}", playbackPosition).apply()
            }
            delay(500)
        }
    }

    LaunchedEffect(sleepMinutes, controller) {
        if (sleepMinutes > 0) {
            delay(sleepMinutes * 60_000L)
            controller?.pause()
            sleepMinutes = 0
        }
    }

    DisposableEffect(currentlyPlaying, activity) {
        if (currentlyPlaying) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    DisposableEffect(brightness, activity) {
        activity?.window?.let { window ->
            val attributes = window.attributes
            attributes.screenBrightness = brightness.coerceIn(0.05f, 1f)
            window.attributes = attributes
        }
        onDispose { }
    }

    DisposableEffect(isFullscreen, activity) {
        activity?.setImmersiveMode(isFullscreen)
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity?.setImmersiveMode(false)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(turboAudio) {
        PlaybackService.setLoudnessBoost(turboAudio)
        onDispose { }
    }

    val openVideo = { videoPicker.launch(arrayOf("video/*")) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NeonCyan,
            secondary = NeonPurple,
            background = AppBackground,
            surface = SurfaceColor,
            onPrimary = AppBackground,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = AppBackground,
            bottomBar = {
                if (activeTab != 0 || !isFullscreen) {
                    NavigationBar(containerColor = SurfaceColor, contentColor = NeonCyan) {
                        NavigationBarItem(activeTab == 0, { activeTab = 0 }, { Icon(Icons.Default.PlayArrow, null) }, label = { Text(if (isArabic) "المشغل" else "Player") })
                        NavigationBarItem(activeTab == 1, { activeTab = 1 }, { Icon(Icons.Default.VideoLibrary, null) }, label = { Text(if (isArabic) "المكتبة" else "Library") })
                        NavigationBarItem(activeTab == 2, { activeTab = 2 }, { Icon(Icons.Default.GraphicEq, null) }, label = { Text(if (isArabic) "الصوت" else "Audio") })
                        NavigationBarItem(activeTab == 3, { activeTab = 3 }, { Icon(Icons.Default.Settings, null) }, label = { Text(if (isArabic) "الإعدادات" else "Settings") })
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().background(AppBackground).then(if (isFullscreen && activeTab == 0) Modifier else Modifier.padding(padding))) {
                if (!isFullscreen || activeTab != 0) AppHeader(isArabic, currentlyPlaying)
                when (activeTab) {
                    0 -> PlayerScreen(
                        isArabic, controller, currentName, selectedUri != null,
                        playbackPosition, playbackDuration, currentlyPlaying, playbackSpeed,
                        playerError, subtitlesEnabled, isFullscreen, volume, brightness, turboAudio,
                        { value -> volume = value.coerceIn(0f, 1f); controller?.volume = value.coerceIn(0f, 1f) },
                        { value -> brightness = value.coerceIn(0.05f, 1f); preferences.edit().putFloat("brightness", brightness).apply() },
                        { enabled -> turboAudio = enabled; preferences.edit().putBoolean("turbo_audio", enabled).apply(); PlaybackService.setLoudnessBoost(enabled) },
                        openVideo,
                        { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip")) },
                        {
                            subtitlesEnabled = !subtitlesEnabled
                            controller?.let { player ->
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
                                    .build()
                            }
                        },
                        { isFullscreen = !isFullscreen },
                        onPictureInPicture,
                        { rate -> playbackSpeed = rate; controller?.setPlaybackSpeed(rate) }
                    )
                    1 -> LibraryScreen(isArabic, recentVideos, { pendingOpen = listOf(it) }, openVideo)
                    2 -> AudioScreen(
                        isArabic, volume, bassLevel, eqPreset, virtualizerEnabled,
                        controller != null, effectMessage,
                        { value -> volume = value; controller?.volume = value.coerceIn(0f, 1f) },
                        { value ->
                            eqPreset = value
                            effectMessage = if (PlaybackService.setAudioEffects(eqPreset, bassLevel.toInt(), virtualizerEnabled)) {
                                if (isArabic) "تم تطبيق المؤثر الصوتي" else "Audio effect applied"
                            } else {
                                if (isArabic) "سيُفعّل المؤثر عند بدء تشغيل الصوت" else "Effect will apply when playback audio starts"
                            }
                        },
                        { value -> bassLevel = value; PlaybackService.setAudioEffects(eqPreset, value.toInt(), virtualizerEnabled) },
                        { enabled -> virtualizerEnabled = enabled; PlaybackService.setAudioEffects(eqPreset, bassLevel.toInt(), enabled) }
                    )
                    else -> SettingsScreen(
                        isArabic, brightness, sleepMinutes,
                        {
                            isArabic = !isArabic
                            preferences.edit().putBoolean("arabic", isArabic).apply()
                        },
                        { value -> brightness = value; preferences.edit().putFloat("brightness", value).apply() },
                        { sleepMinutes = it },
                        onPictureInPicture
                    )
                }
            }
        }
    }
}

@Composable
private fun AppHeader(isArabic: Boolean, playing: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("ULTRA PLAYER", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 2.3.sp)
            Text(if (isArabic) "مشغل الوسائط الذكي" else "PREMIUM MEDIA EXPERIENCE", color = NeonCyan, fontSize = 10.sp, letterSpacing = 1.6.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (playing) NeonCyan else NeonPurple))
            Spacer(Modifier.width(8.dp))
            Text(if (playing) "PLAYING" else "READY", color = MutedText, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun PlayerScreen(
    isArabic: Boolean,
    player: MediaController?,
    videoName: String,
    hasVideo: Boolean,
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    speed: Float,
    error: String?,
    subtitlesEnabled: Boolean,
    isFullscreen: Boolean,
    volume: Float,
    brightness: Float,
    turboAudio: Boolean,
    onVolumeChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onTurboAudioChange: (Boolean) -> Unit,
    onOpenVideo: () -> Unit,
    onOpenSubtitle: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPictureInPicture: () -> Unit,
    onSpeedChange: (Float) -> Unit
) {
    var seekValue by remember { mutableFloatStateOf(0f) }
    var seeking by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_ZOOM) }
    var controlsVisible by remember { mutableStateOf(false) }
    var gestureHint by remember { mutableStateOf("") }
    var gesturePercent by remember { mutableIntStateOf(0) }
    val latestVolume by rememberUpdatedState(volume)
    val latestBrightness by rememberUpdatedState(brightness)
    val latestIsArabic by rememberUpdatedState(isArabic)
    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)
    val latestOnBrightnessChange by rememberUpdatedState(onBrightnessChange)

    LaunchedEffect(isPlaying, controlsVisible, isFullscreen) {
        if (isFullscreen && isPlaying && controlsVisible) {
            delay(3500)
            controlsVisible = false
        } else if (!isPlaying) {
            controlsVisible = true
        }
    }

    LaunchedEffect(position, seeking) {
        if (!seeking) seekValue = position.toFloat()
    }

    if (isFullscreen) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (hasVideo && player != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize()
                        .pointerInput(player) {
                            detectTapGestures(
                                onTap = { /* A normal tap leaves the video unobstructed. */ },
                                onLongPress = { controlsVisible = !controlsVisible },
                                onDoubleTap = { point ->
                                    val current = player.currentPosition.coerceAtLeast(0L)
                                    val requested = if (point.x < size.width / 2f) {
                                        (current - 10_000L).coerceAtLeast(0L)
                                    } else {
                                        current + 10_000L
                                    }
                                    val total = player.duration
                                    val target = if (total > 0L && total != C.TIME_UNSET) requested.coerceAtMost(total) else requested
                                    player.seekTo(target)
                                }
                            )
                        }
                        .pointerInput(player) {
                            var adjustVolume = false
                            var gestureMode = 0 // 1 = volume/brightness, 2 = seek
                            var startValue = 0f
                            var totalDrag = 0f
                            var startPosition = 0L
                            var seekDeltaMs = 0L
                            detectDragGestures(
                                onDragStart = { offset ->
                                    adjustVolume = offset.x >= size.width / 2f
                                    gestureMode = 0
                                    startValue = if (adjustVolume) latestVolume else latestBrightness
                                    totalDrag = 0f
                                    startPosition = player.currentPosition.coerceAtLeast(0L)
                                    seekDeltaMs = 0L
                                    gestureHint = ""
                                    gesturePercent = (startValue * 100).toInt()
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    if (gestureMode == 0) {
                                        gestureMode = if (kotlin.math.abs(dragAmount.x) > kotlin.math.abs(dragAmount.y)) 2 else 1
                                        if (gestureMode == 1) {
                                            gestureHint = if (adjustVolume) (if (latestIsArabic) "الصوت" else "VOLUME") else (if (latestIsArabic) "السطوع" else "BRIGHTNESS")
                                        }
                                    }
                                    if (gestureMode == 1) {
                                        totalDrag += -dragAmount.y / size.height.toFloat() * 1.5f
                                        val next = (startValue + totalDrag).coerceIn(if (adjustVolume) 0f else 0.05f, 1f)
                                        if (adjustVolume) latestOnVolumeChange(next) else latestOnBrightnessChange(next)
                                        gesturePercent = (next * 100).toInt()
                                    } else if (gestureMode == 2) {
                                        seekDeltaMs += (dragAmount.x / size.width.toFloat() * 60_000f).toLong()
                                    }
                                },
                                onDragEnd = {
                                    if (gestureMode == 2) {
                                        val requested = (startPosition + seekDeltaMs).coerceAtLeast(0L)
                                        val total = player.duration
                                        player.seekTo(if (total > 0L && total != C.TIME_UNSET) requested.coerceAtMost(total) else requested)
                                    }
                                    gestureHint = ""
                                },
                                onDragCancel = { gestureHint = "" }
                            )
                        },
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            this.player = player
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            this.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            keepScreenOn = true
                        }
                    },
                    update = { view -> view.player = player; view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM }
                )
            }
            if (gestureHint.isNotEmpty()) Surface(
                modifier = Modifier.align(Alignment.Center),
                color = Color(0xDD13192A),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (gestureHint == (if (isArabic) "الصوت" else "VOLUME")) Icons.Default.VolumeUp else Icons.Default.Brightness6, null, tint = NeonCyan)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(gestureHint, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("$gesturePercent%", color = NeonCyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (controlsVisible) Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xCC050711), Color.Transparent)))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(videoName, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = onToggleFullscreen) { Text(if (isArabic) "إغلاق ملء الشاشة" else "EXIT FULL SCREEN", color = NeonCyan) }
                }
            }
            if (controlsVisible) Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                color = Color(0xE613192A),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Slider(
                        value = seekValue.coerceIn(0f, duration.coerceAtLeast(1L).toFloat()),
                        onValueChange = { seeking = true; seekValue = it },
                        onValueChangeFinished = { player?.seekTo(seekValue.toLong()); seeking = false },
                        valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                        enabled = hasVideo && duration > 0L,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(if (seeking) seekValue.toLong() else position), color = MutedText, fontSize = 10.sp)
                        Text(formatTime(duration), color = MutedText, fontSize = 10.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { player?.seekToPreviousMediaItem() }, enabled = hasVideo && (player?.mediaItemCount ?: 0) > 1) {
                            Icon(Icons.Default.SkipPrevious, null, tint = Color.White)
                        }
                        FilledIconButton(
                            onClick = { if (isPlaying) player?.pause() else player?.play() },
                            enabled = hasVideo,
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = NeonCyan, contentColor = AppBackground),
                            modifier = Modifier.size(48.dp)
                        ) { Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null) }
                        IconButton(onClick = { player?.seekToNextMediaItem() }, enabled = hasVideo && (player?.mediaItemCount ?: 0) > 1) {
                            Icon(Icons.Default.SkipNext, null, tint = Color.White)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isArabic) "Turbo" else "TURBO", color = Color.White, fontSize = 11.sp, modifier = Modifier.width(62.dp))
                        Switch(checked = turboAudio, onCheckedChange = onTurboAudioChange)
                        Text(if (isArabic) "تعزيز الصوت" else "Audio boost", color = NeonCyan, fontSize = 10.sp)
                    }
                }
            }
        }
    } else {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF11182B), Color(0xFF24143C), Color(0xFF071923))))
                .pointerInput(player) {
                    detectTapGestures(onDoubleTap = { point ->
                        val mediaPlayer = player
                        if (mediaPlayer != null && hasVideo) {
                            if (point.x < size.width / 2f) mediaPlayer.seekTo((mediaPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            else mediaPlayer.seekTo(mediaPlayer.currentPosition + 10_000L)
                        }
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            if (hasVideo && player != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            this.player = player
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            this.resizeMode = resizeMode
                            keepScreenOn = true
                        }
                    },
                    update = { view -> view.player = player; view.resizeMode = resizeMode }
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(74.dp).clip(CircleShape).background(Color(0x2639E7FF)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PlayArrow, null, tint = NeonCyan, modifier = Modifier.size(52.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("ULTRA", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                    Text(if (isArabic) "افتح فيديو للبدء بالمشاهدة" else "OPEN A VIDEO TO START", color = MutedText, fontSize = 11.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onOpenVideo, colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = AppBackground)) {
                        Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(7.dp)); Text(if (isArabic) "فتح فيديو" else "OPEN VIDEO")
                    }
                }
            }
        }

        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = Color(0xFFFF8B8B), fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(videoName.ifBlank { if (isArabic) "لا يوجد فيديو محدد" else "No video selected" }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Slider(
            value = seekValue.coerceIn(0f, duration.coerceAtLeast(1L).toFloat()),
            onValueChange = { seeking = true; seekValue = it },
            onValueChangeFinished = { player?.seekTo(seekValue.toLong()); seeking = false },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            enabled = hasVideo && duration > 0L,
            colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(if (seeking) seekValue.toLong() else position), color = MutedText, fontSize = 11.sp)
            Text(formatTime(duration), color = MutedText, fontSize = 11.sp)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { player?.seekToPreviousMediaItem() }, enabled = hasVideo && (player?.mediaItemCount ?: 0) > 1) {
                Icon(Icons.Default.SkipPrevious, null, tint = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            FilledIconButton(
                onClick = { if (isPlaying) player?.pause() else player?.play() },
                enabled = hasVideo,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = NeonCyan, contentColor = AppBackground),
                modifier = Modifier.size(58.dp)
            ) { Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(32.dp)) }
            Spacer(Modifier.width(10.dp))
            IconButton(onClick = { player?.seekToNextMediaItem() }, enabled = hasVideo && (player?.mediaItemCount ?: 0) > 1) {
                Icon(Icons.Default.SkipNext, null, tint = Color.White)
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(color = SurfaceColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "سرعة التشغيل" else "PLAYBACK SPEED", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("${speed}x", color = NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { rate ->
                        FilterChip(selected = speed == rate, onClick = { onSpeedChange(rate) }, label = { Text("${rate}x") })
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenSubtitle, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)) {
                Icon(Icons.Default.Subtitles, null); Spacer(Modifier.width(5.dp)); Text(if (isArabic) "ترجمة" else "Subtitles", maxLines = 1)
            }
            OutlinedButton(onClick = onToggleSubtitles, enabled = hasVideo, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = if (subtitlesEnabled) NeonCyan else MutedText)) {
                Text(if (subtitlesEnabled) (if (isArabic) "إخفاء CC" else "Hide CC") else (if (isArabic) "إظهار CC" else "Show CC"), maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onToggleFullscreen, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonPurple)) {
                Text(if (isFullscreen) (if (isArabic) "إنهاء ملء الشاشة" else "Exit full screen") else (if (isArabic) "ملء الشاشة" else "Full screen"), maxLines = 1)
            }
            OutlinedButton(onClick = onPictureInPicture, enabled = hasVideo && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonPurple)) {
                Text("PiP", fontWeight = FontWeight.Bold); Spacer(Modifier.width(5.dp)); Text(if (isArabic) "نافذة عائمة" else "Floating", maxLines = 1)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) NeonCyan else MutedText)) { Text(if (isArabic) "ملاءمة" else "Fit") }
            OutlinedButton(onClick = { resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) NeonCyan else MutedText)) { Text(if (isArabic) "تكبير" else "Zoom") }
            OutlinedButton(onClick = { resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FILL) NeonCyan else MutedText)) { Text(if (isArabic) "ملء" else "Fill") }
        }
        Spacer(Modifier.height(10.dp))
        Surface(color = SurfaceColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "الصوت" else "VOLUME", color = Color.White, fontSize = 11.sp, modifier = Modifier.width(62.dp))
                    Slider(value = volume, onValueChange = onVolumeChange, valueRange = 0f..1f, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan))
                    Text("${(volume * 100).toInt()}%", color = NeonCyan, fontSize = 10.sp)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "السطوع" else "BRIGHTNESS", color = Color.White, fontSize = 11.sp, modifier = Modifier.width(62.dp))
                    Slider(value = brightness.coerceIn(0.05f, 1f), onValueChange = onBrightnessChange, valueRange = 0.05f..1f, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = NeonPurple, activeTrackColor = NeonPurple))
                    Text("${(brightness * 100).toInt()}%", color = NeonPurple, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
    }
}

@Composable
private fun LibraryScreen(
    isArabic: Boolean,
    videos: List<RecentVideo>,
    onOpenVideo: (RecentVideo) -> Unit,
    onPickVideos: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (isArabic) "مكتبتك" else "YOUR LIBRARY", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Button(onClick = onPickVideos, colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = AppBackground)) {
                Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text(if (isArabic) "إضافة" else "Add")
            }
        }
        if (videos.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.VideoLibrary, null, tint = NeonPurple, modifier = Modifier.size(54.dp))
                Spacer(Modifier.height(12.dp))
                Text(if (isArabic) "مكتبتك فارغة حالياً" else "Your library is empty", color = Color.White, fontWeight = FontWeight.Bold)
                Text(if (isArabic) "أضف فيديوهات من هاتفك لتظهر هنا" else "Add videos from your phone to see them here", color = MutedText, fontSize = 12.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(videos, key = { it.uri }) { video ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenVideo(video) },
                        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x2639E7FF)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, null, tint = NeonCyan, modifier = Modifier.size(30.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(video.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (isArabic) "اضغط لاستكمال التشغيل" else "Tap to play or resume", color = MutedText, fontSize = 11.sp)
                            }
                            Text(if (isArabic) "تشغيل" else "PLAY", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioScreen(
    isArabic: Boolean,
    volume: Float,
    bassLevel: Float,
    preset: Int,
    virtualizerEnabled: Boolean,
    hasPlayer: Boolean,
    effectMessage: String,
    onVolumeChange: (Float) -> Unit,
    onPresetChange: (Int) -> Unit,
    onBassChange: (Float) -> Unit,
    onVirtualizerChange: (Boolean) -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text(if (isArabic) "مركز الصوت" else "AUDIO STUDIO", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(if (isArabic) "تحكم بالصوت مع مراعاة حدود الهاتف" else "Tune the sound while respecting device limits", color = MutedText, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))

        Surface(color = SurfaceColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isArabic) "مستوى صوت المشغل" else "PLAYER VOLUME", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("${(volume * 100).toInt()}%", color = NeonCyan, fontWeight = FontWeight.Bold)
                }
                Slider(value = volume, onValueChange = onVolumeChange, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan))
                Text(if (isArabic) "هذا التحكم لا يتجاوز الحد الأقصى الذي يفرضه نظام الهاتف." else "This control never bypasses the phone's system volume limit.", color = MutedText, fontSize = 10.sp)
            }
        }

        Spacer(Modifier.height(14.dp))
        Surface(color = SurfaceColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, null, tint = NeonPurple); Spacer(Modifier.width(8.dp))
                    Text(if (isArabic) "معادل الصوت" else "EQUALIZER PRESETS", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                val labels = if (isArabic) listOf("عادي", "جهير", "بوب", "روك", "كلاسيكي") else listOf("Normal", "Bass", "Pop", "Rock", "Classical")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    labels.forEachIndexed { index, label ->
                        FilterChip(selected = preset == index, onClick = { onPresetChange(index) }, label = { Text(label) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isArabic) "تعزيز الجهير" else "BASS BOOST", color = Color.White, fontWeight = FontWeight.Medium)
                    Text("${bassLevel.toInt()}%", color = NeonCyan, fontWeight = FontWeight.Bold)
                }
                Slider(value = bassLevel, onValueChange = onBassChange, valueRange = 0f..100f, colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "الصوت المحيطي" else "VIRTUAL SURROUND", color = Color.White, fontWeight = FontWeight.Medium)
                        Text(if (isArabic) "يعتمد على دعم مؤثرات الهاتف" else "Requires device audio-effect support", color = MutedText, fontSize = 10.sp)
                    }
                    Switch(checked = virtualizerEnabled, onCheckedChange = onVirtualizerChange)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(effectMessage.ifBlank {
            if (hasPlayer) {
                if (isArabic) "اختر إعداداً صوتياً لتطبيقه على الفيديو الحالي." else "Choose an audio profile to apply it to the current video."
            } else {
                if (isArabic) "ابدأ تشغيل فيديو لتفعيل مؤثرات الصوت." else "Start a video to activate audio effects."
            }
        }, color = MutedText, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsScreen(
    isArabic: Boolean,
    brightness: Float,
    sleepMinutes: Int,
    onLanguageChange: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onSleepTimerChange: (Int) -> Unit,
    onPictureInPicture: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text(if (isArabic) "إعدادات التطبيق" else "APP SETTINGS", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        SettingCard(
            icon = { Icon(Icons.Default.Language, null, tint = NeonCyan) },
            title = if (isArabic) "لغة التطبيق" else "App language",
            subtitle = if (isArabic) "العربية / English" else "English / العربية",
            action = { TextButton(onClick = onLanguageChange) { Text(if (isArabic) "تغيير" else "Change", color = NeonCyan) } }
        )
        Spacer(Modifier.height(10.dp))
        Surface(color = SurfaceColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Brightness6, null, tint = NeonCyan); Spacer(Modifier.width(8.dp))
                    Text(if (isArabic) "سطوع الشاشة" else "SCREEN BRIGHTNESS", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("${(brightness * 100).toInt()}%", color = NeonCyan)
                }
                Slider(value = brightness, onValueChange = onBrightnessChange, valueRange = 0.1f..1f)
            }
        }
        Spacer(Modifier.height(10.dp))
        Surface(color = SurfaceColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(if (isArabic) "مؤقت إيقاف التشغيل" else "SLEEP TIMER", color = Color.White, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(0, 15, 30, 60).forEach { minutes ->
                        FilterChip(selected = sleepMinutes == minutes, onClick = { onSleepTimerChange(minutes) }, label = { Text(if (minutes == 0) (if (isArabic) "إيقاف" else "Off") else "${minutes}m") })
                    }
                }
                Text(
                    if (sleepMinutes == 0) (if (isArabic) "المؤقت غير مفعل" else "Timer is off")
                    else (if (isArabic) "سيتوقف التشغيل بعد ${sleepMinutes} دقيقة" else "Playback will stop in ${sleepMinutes} minutes"),
                    color = MutedText, fontSize = 11.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingCard(
            icon = { Icon(Icons.Default.PlayArrow, null, tint = NeonPurple) },
            title = if (isArabic) "نافذة صورة داخل صورة" else "Picture-in-picture",
            subtitle = if (isArabic) "تابع الفيديو في نافذة عائمة عند دعم النظام" else "Keep watching in a floating window on supported Android versions",
            action = { TextButton(onClick = onPictureInPicture) { Text("PiP", color = NeonCyan) } }
        )
        Spacer(Modifier.height(18.dp))
        Text(if (isArabic) "معلومات التوافق" else "COMPATIBILITY", color = NeonCyan, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        Text(
            if (isArabic) {
                "يدعم ULTRA PLAYER صيغ الفيديو التي يستطيع مفكك الترميز في جهازك تشغيلها، مثل MP4 وMKV وWebM وغيرها. تشغيل 4K و8K يعتمد على المعالج والذاكرة والترميز ومعدل الإطارات وملف الفيديو. لا يمكن للتطبيق ضمان 8K على هاتف لا يدعمه."
            } else {
                "ULTRA PLAYER plays formats supported by your device decoders, including common MP4, MKV and WebM files. 4K and 8K depend on the processor, memory, codec, frame rate and source file. The app cannot guarantee 8K on unsupported hardware."
            },
            color = MutedText, fontSize = 12.sp, lineHeight = 18.sp
        )
    }
}

@Composable
private fun SettingCard(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    action: @Composable () -> Unit
) {
    Surface(color = SurfaceColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = MutedText, fontSize = 11.sp)
            }
            action()
        }
    }
}

private fun mediaItemFor(video: RecentVideo, subtitleUri: Uri?): MediaItem {
    val builder = MediaItem.Builder()
        .setUri(Uri.parse(video.uri))
        .setMediaMetadata(MediaMetadata.Builder().setTitle(video.name).build())
    if (subtitleUri != null) builder.setSubtitleConfigurations(listOf(subtitleConfiguration(subtitleUri)))
    return builder.build()
}

private fun mediaItemWithSubtitle(item: MediaItem, subtitleUri: Uri): MediaItem {
    val uri = item.localConfiguration?.uri ?: Uri.EMPTY
    return MediaItem.Builder()
        .setUri(uri)
        .setMediaMetadata(item.mediaMetadata)
        .setSubtitleConfigurations(listOf(subtitleConfiguration(subtitleUri)))
        .build()
}

private fun subtitleConfiguration(uri: Uri): MediaItem.SubtitleConfiguration {
    val name = uri.lastPathSegment.orEmpty().lowercase()
    val mime = if (name.endsWith(".vtt")) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
    return MediaItem.SubtitleConfiguration.Builder(uri)
        .setMimeType(mime)
        .setLanguage("ar")
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
        .build()
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    var cursor: Cursor? = null
    return try {
        cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        if (cursor != null && cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) cursor.getString(index) else uri.lastPathSegment ?: "Video"
        } else {
            uri.lastPathSegment ?: "Video"
        }
    } catch (_: Exception) {
        uri.lastPathSegment ?: "Video"
    } finally {
        cursor?.close()
    }
}

private fun loadRecentVideos(preferences: android.content.SharedPreferences): List<RecentVideo> {
    return runCatching {
        val array = JSONArray(preferences.getString("recent_videos", "[]"))
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val uri = item.optString("uri")
                val name = item.optString("name")
                if (uri.isNotBlank()) add(RecentVideo(uri, name.ifBlank { "Video" }))
            }
        }
    }.getOrDefault(emptyList())
}

private fun mergeRecentVideos(incoming: List<RecentVideo>, existing: List<RecentVideo>): List<RecentVideo> =
    (incoming + existing).distinctBy { it.uri }.take(40)

private fun saveRecentVideos(preferences: android.content.SharedPreferences, videos: List<RecentVideo>) {
    val array = JSONArray()
    videos.forEach { video -> array.put(JSONObject().put("uri", video.uri).put("name", video.name)) }
    preferences.edit().putString("recent_videos", array.toString()).apply()
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000L
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) String.format("%d:%02d:%02d", hours, minutes, seconds)
    else String.format("%02d:%02d", minutes, seconds)
}