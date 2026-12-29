package com.maliya
import android.Manifest
import android.app.LocaleManager
import android.content.Context
import android.media.*
import android.os.LocaleList
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.io.File
import kotlinx.coroutines.delay

fun voiceDir(c: Context) = File(c.filesDir, "voice").apply { mkdirs() }

@Composable fun VoiceDialog(id: Long, close: () -> Unit) {
    val c = LocalContext.current
    val file = remember { File(voiceDir(c), "$id.ogg") }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var exists by remember { mutableStateOf(file.exists()) }
    var position by remember { mutableStateOf(0f) }
    var denied by remember { mutableStateOf(false) }
    fun release() { player?.release(); player = null; position = 0f }
    fun stop() {
        recorder?.let { r -> runCatching { r.stop() }.onFailure { file.delete() }; r.release() }
        recorder = null; exists = file.exists()
    }
    fun record() {
        release()
        recorder = MediaRecorder(c).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.OGG)
            setAudioEncoder(MediaRecorder.AudioEncoder.OPUS); setAudioEncodingBitRate(32_000)
            setOutputFile(file); prepare(); start()
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) record() else denied = true }
    DisposableEffect(Unit) { onDispose { stop(); player?.release() } }
    LaunchedEffect(player) { while (player != null) { position = player?.currentPosition?.toFloat() ?: 0f; delay(200) } }
    AlertDialog(onDismissRequest = close, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        text = { Column {
            TextButton({ if (recorder == null) permission.launch(Manifest.permission.RECORD_AUDIO) else stop() }) {
                Text(stringResource(if (recorder == null) R.string.record else R.string.stop))
            }
            if (denied) Text(stringResource(R.string.mic_denied))
            if (exists && recorder == null) {
                TextButton({
                    val p = player ?: MediaPlayer().apply { setDataSource(file.path); prepare() }.also { player = it }
                    if (p.isPlaying) p.pause() else p.start()
                }) { Text(stringResource(R.string.play_pause)) }
                player?.let { p ->
                    Text("${position.toInt() / 1000} / ${p.duration / 1000} s")
                    Slider(position, { position = it; p.seekTo(it.toInt()) }, valueRange = 0f..p.duration.toFloat().coerceAtLeast(1f))
                }
                TextButton({ release(); file.delete(); exists = false }) { Text(stringResource(R.string.delete)) }
            }
        } })
}

fun uiPrefs(c: Context) = c.getSharedPreferences("ui", Context.MODE_PRIVATE)

@Composable fun ExtraSettings() {
    val c = LocalContext.current
    Row { listOf("ar" to "العربية", "en" to "English").forEach { (tag, name) ->
        TextButton({ c.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag) }) { Text(name) }
    } }
    HomeSettings()
    listOf("w_balance" to R.string.w_balance, "w_income" to R.string.w_income, "w_expense" to R.string.w_expense, "w_remaining" to R.string.w_remaining,
        "w_add_expense" to R.string.add_expense, "w_add_income" to R.string.add_income, "w_open" to R.string.show_balance).forEach { (key, title) ->
        var hidden by remember { mutableStateOf(uiPrefs(c).getBoolean(key, false)) }
        Row { Switch(!hidden, { hidden = !it; uiPrefs(c).edit().putBoolean(key, !it).apply(); Widget.refresh(c) }); Text(stringResource(title)) }
    }
    var voice by remember { mutableStateOf(uiPrefs(c).getBoolean("backup_voice", false)) }
    Row { Switch(voice, { voice = it; uiPrefs(c).edit().putBoolean("backup_voice", it).apply() }); Text(stringResource(R.string.backup_voice)) }
}

@Composable fun Onboarding(save: (Tx) -> Unit) {
    val c = LocalContext.current
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = !uiPrefs(c).getBoolean("onboarded", false) && Db.get(c).dao().list().isEmpty() }
    var balance by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("1") }
    fun done() { uiPrefs(c).edit().putBoolean("onboarded", true).apply(); show = false }
    if (show) AlertDialog(onDismissRequest = {}, dismissButton = { TextButton({ done() }) { Text(stringResource(R.string.cancel)) } },
        confirmButton = { TextButton({
            balance.toLongOrNull()?.takeIf { it > 0 }?.let { save(Tx(type = Type.OPENING, amount = it, category = "", note = "", at = System.currentTimeMillis())) }
            if (source.isNotBlank()) Ui.addSource(c, source.trim())
            day.toIntOrNull()?.takeIf { it in 1..28 }?.let { c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putInt("startDay", it).apply() }
            done()
        }) { Text(stringResource(R.string.save)) } },
        text = { Column {
            OutlinedTextField(balance, { balance = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.opening)) })
            OutlinedTextField(source, { source = it }, label = { Text(stringResource(R.string.source)) })
            OutlinedTextField(day, { day = it.filter(Char::isDigit).take(2) }, label = { Text(stringResource(R.string.month)) })
        } })
}
