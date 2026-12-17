package com.cuentafacil

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal class VoiceSession(private val context: Context) {
    var active by mutableStateOf(false); private set
    var finishing by mutableStateOf(false); private set
    var ready by mutableStateOf(false); private set
    var committed by mutableStateOf(""); private set
    var partial by mutableStateOf(""); private set
    var status by mutableStateOf(""); private set
    val transcript get() = listOf(committed,partial).filter { it.isNotBlank() }.joinToString(" ")
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var callback: ((String) -> Unit)? = null
    private var generation = 0
    private var retries = 0
    private var deadline = 0L
    private var stopping = false
    private var useSegments = false
    private var receivedSegments = false

    fun start(onResult: (String) -> Unit) {
        if(active || finishing) return
        committed = ""; partial = ""; status = ""; retries = 0; ready = false
        useSegments = Build.VERSION.SDK_INT >= 33
        if(!SpeechRecognizer.isRecognitionAvailable(context)) {
            status = "No hay reconocimiento de voz disponible. Podés escribir el texto."; return
        }
        callback = onResult; active = true; stopping = false
        deadline = android.os.SystemClock.elapsedRealtime() + 180000
        listen()
        handler.postDelayed({ if(active) finish() },180000)
    }
    private fun append(s: String) {
        if(s.isNotBlank()) committed = listOf(committed,s.trim()).filter { it.isNotBlank() }.joinToString(" ")
        partial = ""
    }
    private fun closeRecognizer() {
        generation++
        val old = recognizer; recognizer = null
        runCatching { old?.cancel(); old?.destroy() }
    }
    private fun listen() {
        if(!active || stopping) return
        if(android.os.SystemClock.elapsedRealtime() >= deadline) { complete(); return }
        closeRecognizer()
        ready = false
        receivedSegments = false
        val current = generation
        try {
            val r = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = r
            status = "Preparando micrófono…"
            r.setRecognitionListener(object : RecognitionListener {
                private fun valid() = current == generation && (active || finishing)
                override fun onReadyForSpeech(params: Bundle?) { if(valid() && !stopping) { ready = true; status = "Escuchando… Hablá cuando quieras." } }
                override fun onBeginningOfSpeech() { if(valid() && !stopping) { ready = true; status = "Escuchando…" } }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { if(valid() && !stopping) { ready = false; status = "Procesando voz… Esperá un momento." } }
                override fun onPartialResults(results: Bundle?) {
                    if(valid()) partial = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                }
                override fun onSegmentResults(segmentResults: Bundle) {
                    if(!valid()) return
                    receivedSegments = true
                    append(segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
                    retries = 0
                    if(!stopping && ready) status = "Escuchando… Podés seguir hablando."
                }
                override fun onEndOfSegmentedSession() {
                    if(!valid()) return
                    append(partial)
                    if(stopping) complete() else restart(0)
                }
                override fun onResults(results: Bundle?) {
                    if(!valid()) return
                    if(!receivedSegments) append(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() } ?: partial)
                    else append(partial)
                    retries = 0
                    if(stopping) complete() else restart(0)
                }
                override fun onError(error: Int) {
                    if(!valid()) return
                    if(stopping) { append(partial); complete(); return }
                    if(useSegments && (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)) {
                        useSegments = false; append(partial); restart(100); return
                    }
                    if(error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        append(partial); retries = 0; restart(0)
                    } else if(error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                        append(partial)
                        if(++retries <= 2) restart(700) else fail()
                    } else fail()
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE,"es-AR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,12000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,9000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,15000L)
                if(Build.VERSION.SDK_INT >= 33 && useSegments) {
                    putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS)
                }
            })
        } catch(_: Exception) { fail() }
    }
    private fun restart(delay: Long) {
        closeRecognizer()
        ready = false
        status = "Reconectando micrófono… Esperá a que diga Escuchando."
        handler.postDelayed({ listen() },delay)
    }
    private fun fail() {
        append(partial)
        if(committed.isNotBlank()) complete()
        else { cancel(); status = "No se pudo escuchar. Volvé a intentar o escribí el texto." }
    }
    fun finish() {
        if(!active || stopping) return
        stopping = true; finishing = true; ready = false; status = "Procesando voz…"
        val r = recognizer
        if(r == null) { complete(); return }
        try { r.stopListening() } catch(_: Exception) { append(partial); complete(); return }
        handler.postDelayed({ if(finishing) { append(partial); complete() } },2500)
    }
    private fun complete() {
        val text = transcript.trim()
        val cb = callback
        cancel()
        if(text.isNotBlank()) cb?.invoke(text) else status = "No se detectó voz. Volvé a intentar."
    }
    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        closeRecognizer()
        active = false; finishing = false; stopping = false; ready = false; callback = null
        committed = ""; partial = ""; status = ""
    }
}

@Composable
internal fun rememberVoiceSession(autoStart: Boolean = false, onResult: (String) -> Unit): Pair<VoiceSession, () -> Unit> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val session = remember(context) { VoiceSession(context) }
    val latest by rememberUpdatedState(onResult)
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if(granted && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) session.start { latest(it) }
    }
    val start: () -> Unit = {
        denied = false
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) session.start { latest(it) }
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    DisposableEffect(session,lifecycle) {
        val observer = LifecycleEventObserver { _,event -> if(event == Lifecycle.Event.ON_STOP) session.cancel() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); session.cancel() }
    }
    LaunchedEffect(autoStart) { if(autoStart) start() }
    if(denied) Text("Permití el acceso al micrófono para dictar. También podés escribir.",color = MaterialTheme.colorScheme.error)
    return session to start
}

@Composable
internal fun VoiceControls(session: VoiceSession, start: () -> Unit, enabled: Boolean, label: String, compact: Boolean = false) {
    if(session.active || session.finishing) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(session.status,style = MaterialTheme.typography.titleMedium,color = if(session.ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                if(!session.ready && !session.finishing) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(!compact && session.transcript.isNotBlank()) Text(session.transcript)
                MotionButton(onClick = session::finish,enabled = !session.finishing,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("■ Terminar dictado") }
                MotionTextButton(onClick = session::cancel,modifier = Modifier.fillMaxWidth()) { Text("Cancelar dictado") }
            }
        }
    } else {
        if(compact) Button(onClick = start,enabled = enabled,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
            AppGlyph("mic"); Spacer(Modifier.width(8.dp)); Text("Dictar",style = MaterialTheme.typography.titleMedium)
        } else MotionOutlinedButton(onClick = start,enabled = enabled,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(label,style = MaterialTheme.typography.titleMedium) }
        if(session.status.isNotBlank()) Text(session.status)
    }
}
