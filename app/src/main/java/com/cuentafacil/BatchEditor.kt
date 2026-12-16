package com.cuentafacil

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.content.ActivityNotFoundException
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import java.util.UUID
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private data class BatchRow(val name: String, val amount: String, val category: String, val id: String = UUID.randomUUID().toString())
private val rowSaver = listSaver<List<BatchRow>, String>(
    save = { rows -> rows.flatMap { listOf(it.name, it.amount, it.category,it.id) } },
    restore = { values -> values.chunked(4).map { BatchRow(it[0], it[1], it[2],it[3]) } }
)
private val batchCategories = listOf("Comida", "Transporte", "Salud", "Servicios", "Hogar", "Otros")

@Composable
fun BatchEditor(modifier: Modifier, history: List<Expense>, busy: Boolean, autoStart: Boolean = false, initialImport: String? = null, onCancel: () -> Unit, onSave: (List<Expense>) -> Unit) {
    var rows by rememberSaveable(stateSaver = rowSaver) { mutableStateOf(emptyList<BatchRow>()) }
    var transcript by rememberSaveable { mutableStateOf(initialImport.orEmpty()) }
    var status by rememberSaveable { mutableStateOf("") }
    var lastTranscript by rememberSaveable { mutableStateOf("") }
    var showTranscript by rememberSaveable { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val removalNotice = remember { SnackbarHostState() }
    val context = LocalContext.current
    fun addDrafts(drafts: List<VoiceDraft>, source: String) {
        rows = rows + drafts.map { d -> BatchRow(d.description.take(120), d.cents?.let { Money.edit(it) } ?: "", history.firstOrNull { it.description.trim().equals(d.description.trim(),true) }?.category ?: "Otros") }
        status = "${drafts.size} productos · $source. Revisá los datos."
        transcript = ""
    }
    fun process(text: String) {
        if (text.isBlank() || processing || busy) return
        if(text.length > ListImport.MAX_TEXT || ListImport.isLinkOnly(text)) { status = "Copiá una lista de texto, no un enlace. Máximo 24.000 caracteres."; return }
        val imported = ListImport.decode(text)
        if(imported != null) { lastTranscript = text; addDrafts(imported,"Lista importada"); return }
        if(ListImport.looksStructured(text)) { status = "Formato incorrecto. Usá una línea por producto: producto | precio (sin separador de miles)."; return }
        processing = true
        lastTranscript = text
        scope.launch {
            try {
                val result = BatchAI.parse(text)
                addDrafts(result.drafts,result.source)
            } finally { processing = false }
        }
    }
    val focus = LocalFocusManager.current
    var started by rememberSaveable { mutableStateOf(false) }
    val (voice, startVoice) = rememberVoiceSession(autoStart = autoStart && !started) { text ->
        transcript = text
        process(text)
    }
    var importHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        started = true
        if(!importHandled && !initialImport.isNullOrBlank()) {
            importHandled = true
            val parsed = ListImport.decode(initialImport)
            if(parsed != null) process(initialImport) else status = "Revisá el texto recibido y tocá Procesar texto."
        }
    }
    val enabled = !busy && !processing && !voice.active && !voice.finishing
    val largeFont = LocalDensity.current.fontScale >= 1.3f
    LazyColumn(modifier.imePadding().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MotionTextButton(onClick = onCancel, enabled = !busy) { Text("‹ Volver") }
        Text("Lista de compras", style = MaterialTheme.typography.headlineMedium)
        VoiceControls(voice, { focus.clearFocus(); startVoice() }, enabled, if(rows.isEmpty()) "🎙 Dictar compras" else "🎙 Seguir dictando")
        if(initialImport != null) Text("Copiá la respuesta de Gemini y pegala acá. Revisá los datos antes de guardarlos.")
        MotionOutlinedButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = runCatching { clipboard?.primaryClip }.getOrNull()
            val text = if(clip != null && clip.itemCount > 0) clip.getItemAt(0).text?.toString() else null
            when {
                text.isNullOrBlank() -> status = "No hay texto copiado."
                text.length > ListImport.MAX_TEXT || ListImport.isLinkOnly(text) -> status = "Copiá el texto de la lista, no el enlace."
                else -> { transcript = text; if(ListImport.decode(text) != null) process(text) else status = "Texto pegado. Revisalo y tocá Procesar texto." }
            }
        }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Pegar lista copiada") }
        OutlinedTextField(transcript, { if(it.length <= ListImport.MAX_TEXT) transcript = it }, enabled = enabled, label = { Text("O escribí una lista") }, modifier = Modifier.fillMaxWidth())
        MotionOutlinedButton(onClick = { process(transcript) }, enabled = enabled && transcript.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Procesar texto") }
        if (processing) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotBlank()) Text(status)
        if(lastTranscript.isNotBlank()) {
            MotionTextButton(onClick = { showTranscript = !showTranscript }) { Text(if(showTranscript) "Ocultar texto reconocido" else "Ver texto reconocido") }
            if(showTranscript) Text(lastTranscript)
        }
        } }
        items(rows, key = { it.id }) { row ->
            fun edit(value: BatchRow) { rows = rows.map { old -> if (old.id == row.id) value else old } }
            Card(Modifier.animateItem(fadeInSpec = tween(250), placementSpec = tween(300), fadeOutSpec = tween(250)).fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(row.name, { edit(row.copy(name = it.take(120))) }, enabled = enabled, label = { Text("Producto") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(row.amount, { edit(row.copy(amount = it.take(24))) }, enabled = enabled, label = { Text("Precio") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }), singleLine = true, isError = Money.parse(row.amount) == null, modifier = Modifier.fillMaxWidth())
                    batchCategories.chunked(if(largeFont) 1 else 2).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            group.forEach { c -> FilterChip(selected = row.category == c, onClick = { edit(row.copy(category = c)) }, enabled = enabled, label = { Text(c) }, modifier = Modifier.weight(1f)) }
                        }
                    }
                    MotionTextButton(onClick = { val index = rows.indexOfFirst { it.id == row.id }; if(index >= 0) { val entry = rows[index]; rows = rows.filterNot { it.id == row.id }; removalNotice.currentSnackbarData?.dismiss(); scope.launch { removalNotice.showSnackbar("Producto quitado", "Deshacer", withDismissAction = true, duration = SnackbarDuration.Long) .let { result -> if(result == SnackbarResult.ActionPerformed && rows.none { it.id == entry.id }) rows = rows.toMutableList().apply { add(index.coerceIn(0,size),entry) } } } } }, enabled = enabled) { Text("Quitar producto",color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item(key = "footer") { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SnackbarHost(removalNotice)
        MotionOutlinedButton(onClick = { rows = rows + BatchRow("", "", "Otros") }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Agregar producto") }
        Text("Total: ${animatedMoney(rows.sumOf { Money.parse(it.amount) ?: 0L })}", style = MaterialTheme.typography.headlineSmall)
        MotionButton(onClick = {
            val now = System.currentTimeMillis()
            onSave(rows.map { Expense(description = it.name.trim(), cents = Money.parse(it.amount)!!, category = it.category, timestamp = now) })
        }, enabled = enabled && rows.isNotEmpty() && rows.all { it.name.isNotBlank() && Money.parse(it.amount) != null }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("Guardar ${rows.size} gastos", fontSize = 18.sp, textAlign = TextAlign.Center) }
        } }
    }
}
