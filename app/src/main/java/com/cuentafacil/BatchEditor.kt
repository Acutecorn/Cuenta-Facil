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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
fun BatchEditor(modifier: Modifier, history: List<Expense>, busy: Boolean, onCancel: () -> Unit, onSave: (List<Expense>) -> Unit) {
    var rows by rememberSaveable(stateSaver = rowSaver) { mutableStateOf(emptyList<BatchRow>()) }
    var transcript by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("voice_preferences", 0) }
    var cloud by remember { mutableStateOf(prefs.getBoolean("cloud_consent", false)) }
    val cloudAvailable = remember { BatchAI.cloudConfigured() }
    val scope = rememberCoroutineScope()
    fun process(text: String) {
        if (text.isBlank() || processing || busy) return
        processing = true
        scope.launch {
            try {
                val result = BatchAI.parse(text, cloud)
                rows = rows + result.drafts.map { d ->
                    BatchRow(d.description.take(120), d.cents?.let { Money.edit(it) } ?: "", history.firstOrNull { it.description.trim().equals(d.description.trim(), true) }?.category ?: "Otros")
                }
                status = "${result.drafts.size} productos · ${result.source}. Revisá los datos."
                transcript = ""
            } finally { processing = false }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
                transcript = it
                process(it)
            }
        }
    }
    val enabled = !busy && !processing
    Column(modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onCancel, enabled = !busy) { Text("‹ Volver") }
        Text("Lista de compras", style = MaterialTheme.typography.headlineMedium)
        if (cloudAvailable) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(checked = cloud, enabled = enabled, onCheckedChange = { cloud = it; prefs.edit().putBoolean("cloud_consent", it).apply() })
                Text("Permitir enviar el texto dictado a Google Gemini si la IA del teléfono no está disponible.", modifier = Modifier.weight(1f))
            }
        }
        Button(onClick = {
            try {
                launcher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Pan por 2000, leche por 1500")
                })
            } catch (_: ActivityNotFoundException) { status = "No hay reconocimiento de voz. Podés escribir la lista." }
              catch (_: SecurityException) { status = "No se pudo abrir el reconocimiento de voz." }
        }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(if (rows.isEmpty()) "🎙 Dictar compras" else "🎙 Seguir dictando", fontSize = 19.sp)
        }
        OutlinedTextField(transcript, { transcript = it }, enabled = enabled, label = { Text("O escribí una lista") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { process(transcript) }, enabled = enabled && transcript.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Procesar texto") }
        if (processing) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotBlank()) Text(status)
        rows.forEachIndexed { index, row ->
            fun edit(value: BatchRow) { rows = rows.mapIndexed { i, old -> if (i == index) value else old } }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(row.name, { edit(row.copy(name = it.take(120))) }, enabled = enabled, label = { Text("Producto") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(row.amount, { edit(row.copy(amount = it.take(24))) }, enabled = enabled, label = { Text("Precio") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = Money.parse(row.amount) == null, modifier = Modifier.fillMaxWidth())
                    batchCategories.chunked(2).forEach { group ->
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
        }, enabled = enabled && rows.isNotEmpty() && rows.all { it.name.isNotBlank() && Money.parse(it.amount) != null }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("Guardar ${rows.size} gastos", fontSize = 20.sp) }
    }
}
