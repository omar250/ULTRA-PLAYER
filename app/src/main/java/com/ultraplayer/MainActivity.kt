package com.ultraplayer

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture

private val Night = Color(0xFF080A12)
private val Panel = Color(0xFF141827)
private val Neon = Color(0xFF32E6FF)
private val Violet = Color(0xFF9B5CFF)

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
    }
    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onStop()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { UltraPlayerApp(controllerFuture) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UltraPlayerApp(future: ListenableFuture<MediaController>?) {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf("لم يتم اختيار فيديو بعد") }
    var isArabic by remember { mutableStateOf(true) }
    var activeTab by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(future) {
        if (future != null) {
            try { controller = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { future.get() } } catch (_: Exception) { }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            selectedUri = uri
            videoName = uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
            controller?.apply { setMediaItem(MediaItem.fromUri(uri)); prepare(); play() }
            activeTab = 0
        }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Neon, secondary = Violet, background = Night, surface = Panel, onPrimary = Night, onBackground = Color.White, onSurface = Color.White)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = activeTab == 0, onClick = { activeTab = 0 }, icon = { Icon(Icons.Default.PlayArrow, null) }, label = { Text(if (isArabic) "المشغل" else "Player") })
                NavigationBarItem(selected = activeTab == 1, onClick = { activeTab = 1 }, icon = { Icon(Icons.Default.VideoLibrary, null) }, label = { Text(if (isArabic) "المكتبة" else "Library") })
                NavigationBarItem(selected = activeTab == 2, onClick = { activeTab = 2 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text(if (isArabic) "الإعدادات" else "Settings") })
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().background(Night).padding(padding)) {
                Header(isArabic)
                when (activeTab) {
                    0 -> PlayerHome(isArabic, videoName, controller, selectedUri != null, volume, { volume = it; controller?.volume = it }, { picker.launch(arrayOf("video/*")) })
                    1 -> LibraryHome(isArabic, videoName, selectedUri != null) { picker.launch(arrayOf("video/*")) }
                    else -> SettingsHome(isArabic) { isArabic = !isArabic }
                }
            }
        }
    }
}

@Composable
private fun Header(isArabic: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text("ULTRA PLAYER", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
            Text(if (isArabic) "مشغل الوسائط المتطور" else "NEXT-GEN MEDIA PLAYER", color = Neon, fontSize = 10.sp, letterSpacing = 2.sp)
        }
        Surface(shape = RoundedCornerShape(14.dp), color = Panel) { Icon(Icons.Default.VideoLibrary, null, tint = Neon, modifier = Modifier.padding(12.dp).size(24.dp)) }
    }
}

@Composable
private fun PlayerHome(isArabic: Boolean, videoName: String, controller: MediaController?, hasVideo: Boolean, volume: Float, onVolume: (Float) -> Unit, onPick: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f).background(Brush.linearGradient(listOf(Color(0xFF11182A), Color(0xFF21153A), Color(0xFF09151F))), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            if (hasVideo && controller != null) {
                AndroidView(factory = { ctx -> PlayerView(ctx).apply { player = controller; useController = true; setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS) } }, update = { it.player = controller }, modifier = Modifier.fillMaxSize())
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.PlayArrow, null, tint = Neon, modifier = Modifier.size(76.dp))
                    Text("ULTRA", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                    Text(if (isArabic) "اختر فيديو لبدء المشاهدة" else "SELECT A VIDEO TO START", color = Color.LightGray, fontSize = 12.sp)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onPick, colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Night)) {
                        Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text(if (isArabic) "فتح فيديو" else "OPEN VIDEO")
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(videoName, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(10.dp))
        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "مستوى صوت المشغل" else "PLAYER VOLUME", color = Color.White, fontWeight = FontWeight.Medium)
                    Text("${(volume * 100).toInt()}%", color = Neon, fontWeight = FontWeight.Bold)
                }
                Slider(value = volume, onValueChange = onVolume, valueRange = 0f..1f, enabled = hasVideo, colors = SliderDefaults.colors(thumbColor = Neon, activeTrackColor = Neon))
                Text(if (isArabic) "دقة التشغيل تعتمد على معالج الهاتف وملف الفيديو" else "Resolution depends on your device decoder and source video.", color = Color.Gray, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onPick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Neon)) {
            Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text(if (isArabic) "اختيار فيديو آخر" else "CHOOSE ANOTHER VIDEO")
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun LibraryHome(isArabic: Boolean, videoName: String, hasVideo: Boolean, onPick: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text(if (isArabic) "مكتبة الفيديو" else "VIDEO LIBRARY", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onPick)) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderOpen, null, tint = Neon, modifier = Modifier.size(34.dp)); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (hasVideo) videoName else if (isArabic) "لا توجد فيديوهات مختارة" else "No videos selected", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(if (isArabic) "اضغط لاختيار ملف من جهازك" else "Tap to browse your device", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsHome(isArabic: Boolean, onLanguage: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text(if (isArabic) "الإعدادات" else "SETTINGS", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onLanguage)) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Language, null, tint = Neon); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (isArabic) "لغة التطبيق" else "App language", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(if (isArabic) "العربية" else "English", color = Color.Gray, fontSize = 12.sp)
                }
                Text(if (isArabic) "تغيير" else "CHANGE", color = Neon, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(if (isArabic) "معلومات التشغيل" else "PLAYBACK INFO", color = Neon, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(if (isArabic) "يدعم التطبيق صيغ الفيديو التي يتوفر لها ترميز مناسب على أندرويد. تشغيل 4K و8K يعتمد على قدرة الجهاز والملف." else "Playback formats depend on Android codecs. 4K and 8K depend on device hardware and the source file.", color = Color.LightGray, fontSize = 13.sp)
    }
}
