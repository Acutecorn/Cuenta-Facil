package com.cuentafacil

import android.app.Activity
import android.content.Intent
import android.content.ActivityNotFoundException
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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

private data class BatchRow(val name: String, val amount: String, val category: String)
private val rowSaver = listSaver<List<BatchRow>, String>(
    save = { rows -> rows.flatMap { listOf(it.name, it.amount, it.category) } },
    restore = { values -> values.chunked(3).map { BatchRow(it[0], it[1], it[2]) } }
)
private val batchCategories = listOf("Comida", "Transporte", "Salud", "Servicios", "Hogar", "Otros")

@Composable
fun BatchEditor(modifier: Modifier, history: List<Expense>, busy: Boolean, autoStart: Boolean = false, onCancel: () -> Unit, onSave: (List<Expense>) -> Unit) {
    var rows by rememberSaveable(stateSaver = rowSaver) { mutableStateOf(emptyList<BatchRow>()) }
    var transcript by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var lastTranscript by rememberSaveable { mutableStateOf("") }
    var showTranscript by rememberSaveable { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun process(text: String) {
        if (text.isBlank() || processing || busy) return
        processing = true
        lastTranscript = text
        scope.launch {
            try {
                val result = BatchAI.parse(text)
                rows = rows + result.drafts.map { d ->
                    BatchRow(d.description.take(120), d.cents?.let { Money.edit(it) } ?: "", history.firstOrNull { it.description.trim().equals(d.description.trim(), true) }?.category ?: "Otros")
                }
                status = "${result.drafts.size} productos · ${result.source}. Revisá los datos."
                transcript = ""
            } finally { processing = false }
        }
    }
    val focus = LocalFocusManager.current
    var started by rememberSaveable { mutableStateOf(false) }
    val (voice, startVoice) = rememberVoiceSession(autoStart = autoStart && !started) { text ->
        transcript = text
        process(text)
    }
    LaunchedEffect(Unit) { started = true }
    val enabled = !busy && !processing && !voice.active && !voice.finishing
    val largeFont = LocalDensity.current.fontScale >= 1.3f
    Column(modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onCancel, enabled = !busy) { Text("‹ Volver") }
        Text("Lista de compras", style = MaterialTheme.typography.headlineMedium)
        VoiceControls(voice, { focus.clearFocus(); startVoice() }, enabled, if(rows.isEmpty()) "🎙 Dictar compras" else "🎙 Seguir dictando")
        OutlinedTextField(transcript, { transcript = it }, enabled = enabled, label = { Text("O escribí una lista") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { process(transcript) }, enabled = enabled && transcript.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Procesar texto") }
        if (processing) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotBlank()) Text(status)
        if(lastTranscript.isNotBlank()) {
            TextButton(onClick = { showTranscript = !showTranscript }) { Text(if(showTranscript) "Ocultar texto reconocido" else "Ver texto reconocido") }
            if(showTranscript) Text(lastTranscript)
        }
        rows.forEachIndexed { index, row ->
            fun edit(value: BatchRow) { rows = rows.mapIndexed { i, old -> if (i == index) value else old } }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(row.name, { edit(row.copy(name = it.take(120))) }, enabled = enabled, label = { Text("Producto") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(row.amount, { edit(row.copy(amount = it.take(24))) }, enabled = enabled, label = { Text("Precio") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }), singleLine = true, isError = Money.parse(row.amount) == null, modifier = Modifier.fillMaxWidth())
                    batchCategories.chunked(if(largeFont) 1 else 2).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            group.forEach { c -> FilterChip(selected = row.category == c, onClick = { edit(row.copy(category = c)) }, enabled = enabled, label = { Text(c) }, modifier = Modifier.weight(1f)) }
                        }
                    }
                    TextButton(onClick = { rows = rows.filterIndexed { i, _ -> i != index } }, enabled = enabled) { Text("Quitar producto") }
                }
            }
        }
        OutlinedButton(onClick = { rows = rows + BatchRow("", "", "Otros") }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Agregar producto") }
        Text("Total: ${Money.format(rows.sumOf { Money.parse(it.amount) ?: 0L })}", style = MaterialTheme.typography.headlineSmall)
        Button(onClick = {
            val now = System.currentTimeMillis()
            onSave(rows.map { Expense(description = it.name.trim(), cents = Money.parse(it.amount)!!, category = it.category, timestamp = now) })
        }, enabled = enabled && rows.isNotEmpty() && rows.all { it.name.isNotBlank() && Money.parse(it.amount) != null }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("Guardar ${rows.size} gastos", fontSize = 18.sp, textAlign = TextAlign.Center) }
    }
}
