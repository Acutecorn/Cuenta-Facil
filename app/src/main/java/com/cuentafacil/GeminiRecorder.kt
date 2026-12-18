package com.cuentafacil

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import java.io.File

internal class GeminiRecorder(private val context: Context) {
    var recording by mutableStateOf(false); private set
    var processing by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    var elapsed by mutableIntStateOf(0); private set
    var hasAudio by mutableStateOf(false); private set
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var timer: Job? = null
    private var request: Job? = null
    private var generation = 0
    fun start(scope: CoroutineScope,key: String,onResult: (GeminiAudio.Result)->Unit) {
        if(recording || processing || key.isBlank()) return
        discard()
        try {
            val output = File.createTempFile("gemini-dictation-",".m4a",context.cacheDir)
            file = output
            @Suppress("DEPRECATION")
            val r = if(Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            recorder = r
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16000)
            r.setAudioEncodingBitRate(48000)
            r.setOutputFile(output.absolutePath)
            r.setOnErrorListener { _,_,_ -> discard(); status = "No se pudo grabar. Volvé a intentar." }
            r.prepare()
            r.start()
            recording = true
            elapsed = 0
            status = "Grabando… Podés hacer pausas."
            timer = scope.launch {
                val began = android.os.SystemClock.elapsedRealtime()
                while(recording) {
                    delay(250)
                    elapsed = ((android.os.SystemClock.elapsedRealtime()-began)/1000).toInt()
                    if(elapsed >= 180) { finish(scope,key,onResult); break }
                }
            }
        } catch(_: Exception) { discard(); status = "No se pudo iniciar el micrófono. Probá el dictado normal." }
    }
    fun finish(scope: CoroutineScope,key: String,onResult: (GeminiAudio.Result)->Unit) {
        if(!recording) return
        timer?.cancel(); timer = null
        recording = false
        val r = recorder; recorder = null
        val stopped = runCatching { r?.stop() }.isSuccess
        runCatching { r?.release() }
        val f = file
        if(!stopped || f == null || f.length() <= 0) { discard(); status = "La grabación está vacía. Volvé a intentar."; return }
        hasAudio = true
        upload(scope,key,onResult)
    }
    fun upload(scope: CoroutineScope,key: String,onResult: (GeminiAudio.Result)->Unit) {
        val audio = file ?: return
        if(processing || recording || key.isBlank()) return
        processing = true
        status = "Procesando compras con Gemini…"
        val current = ++generation
        request = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { GeminiAudio.process(audio,key) }
                if(current != generation) return@launch
                if(result.drafts.isEmpty()) { status = "No se identificaron compras. Podés reintentar o usar el dictado normal."; return@launch }
                audio.delete(); file = null; hasAudio = false
                status = ""
                onResult(result)
            } catch(e: CancellationException) { throw e }
            catch(e: GeminiAudio.Failure) { if(current == generation) status = e.explanation }
            catch(_: Exception) { if(current == generation) status = "No se pudo procesar el audio. Revisá Internet y reintentá, o usá el dictado normal." }
            finally { if(current == generation) processing = false }
        }
    }
    fun discard() {
        generation++
        timer?.cancel(); timer = null
        request?.cancel(); request = null
        val r = recorder; recorder = null
        if(recording) runCatching { r?.stop() }
        runCatching { r?.release() }
        recording = false; processing = false; hasAudio = false; elapsed = 0
        file?.delete(); file = null; status = ""
    }
}

@Composable
internal fun rememberGeminiRecorder(): GeminiRecorder {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val recorder = remember(context) { GeminiRecorder(context) }
    DisposableEffect(recorder,lifecycle) {
        val observer = LifecycleEventObserver { _,event -> if(event == Lifecycle.Event.ON_STOP) recorder.discard() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); recorder.discard() }
    }
    return recorder
}

@Composable
internal fun GeminiSettings(onDismiss: ()->Unit,onSaved: (String)->Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var confirmed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Configurar Gemini (prueba)") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Usá una clave de Google AI Studio de un proyecto sin facturación. El audio se envía a Google al terminar el dictado; Google puede usarlo para mejorar sus servicios.")
            OutlinedTextField(input,{ input = it.take(512) },label = { Text("Clave API") },singleLine = true,visualTransformation = PasswordVisualTransformation(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password,imeAction = ImeAction.Done),modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Checkbox(checked = confirmed,onCheckedChange = { confirmed = it })
                Text("Confirmo que el proyecto no tiene facturación y acepto el envío de audio.")
            }
            if(error) Text("No se pudo guardar la clave.",color = MaterialTheme.colorScheme.error)
            MotionTextButton(onClick = { if(GeminiKey.save(context,"")) onSaved("") else error = true }) { Text("Quitar clave y usar dictado normal") }
        } },
        confirmButton = { MotionTextButton(enabled = confirmed && input.trim().length >= 20,onClick = {
            val key = input.trim()
            if(GeminiKey.save(context,key)) onSaved(key) else error = true
        }) { Text("Guardar") } },
        dismissButton = { MotionTextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable
internal fun GeminiRecordingControls(recorder: GeminiRecorder,key: String,enabled: Boolean,autoStart: Boolean,onResult: (GeminiAudio.Result)->Unit,onAutoStarted: ()->Unit,compact: Boolean = false,onLocal: ()->Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onResult)
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if(granted) recorder.start(scope,key) { latest(it) }
    }
    fun start() {
        denied = false
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) recorder.start(scope,key) { latest(it) }
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) { if(autoStart) { onAutoStarted(); start() } }
    if(recorder.recording) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if(compact) "Grabando… " + "%02d:%02d".format(recorder.elapsed/60,recorder.elapsed%60) else recorder.status,style = MaterialTheme.typography.titleMedium,color = MaterialTheme.colorScheme.primary)
                if(!compact) Text("%02d:%02d".format(recorder.elapsed/60,recorder.elapsed%60))
                MotionButton(onClick = { recorder.finish(scope,key) { latest(it) } },modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("■ Terminar dictado") }
                MotionTextButton(onClick = recorder::discard) { Text("Cancelar dictado") }
            }
        }
    } else if(recorder.processing) {
        Text(recorder.status)
        LinearProgressIndicator(Modifier.fillMaxWidth())
        MotionTextButton(onClick = recorder::discard) { Text("Cancelar") }
    } else {
        if(recorder.status.isNotBlank()) Text(recorder.status)
        if(recorder.hasAudio) {
            MotionButton(onClick = { recorder.upload(scope,key) { latest(it) } },enabled = enabled,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Reintentar audio") }
            MotionTextButton(onClick = recorder::discard) { Text("Descartar grabación") }
         } else if(compact) Button(onClick = { start() },enabled = enabled,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
            AppGlyph("mic"); Spacer(Modifier.width(8.dp)); Text("Dictar",style = MaterialTheme.typography.titleMedium)
        } else MotionButton(onClick = { start() },enabled = enabled,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("🎙 Dictar compras") }
        if(!compact || recorder.hasAudio || recorder.status.isNotBlank()) MotionTextButton(onClick = { recorder.discard(); onLocal() },enabled = enabled) { Text("Usar dictado normal") }
    }
    if(denied) Text("Permití el micrófono para grabar.",color = MaterialTheme.colorScheme.error)
}
