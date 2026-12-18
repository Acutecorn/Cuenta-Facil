package com.cuentafacil

import android.app.Activity
import android.content.Intent
import android.content.ActivityNotFoundException
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import java.util.UUID
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchEditor(modifier: Modifier, history: List<Expense>, busy: Boolean, autoStart: Boolean = false, onCancel: () -> Unit, onSave: (List<Expense>) -> Unit, initial: List<Expense> = emptyList(), saleCustomer: String? = null, commercial: Boolean = false) {
    var rows by rememberSaveable(stateSaver = rowSaver) { mutableStateOf(initial.map { BatchRow(it.description,Money.edit(it.cents),it.category) }) }
    var transcript by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var lastTranscript by rememberSaveable { mutableStateOf("") }
    var showTranscript by rememberSaveable { mutableStateOf(false) }
    var showManual by rememberSaveable { mutableStateOf(false) }
    var timestamp by rememberSaveable { mutableLongStateOf(initial.firstOrNull()?.timestamp ?: System.currentTimeMillis()) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val removalNotice = remember { SnackbarHostState() }
    val context = LocalContext.current
    var geminiKey by remember { mutableStateOf(GeminiKey.load(context)) }
    var localOnly by rememberSaveable { mutableStateOf(false) }
    var showGeminiSettings by remember { mutableStateOf(false) }
    val gemini = rememberGeminiRecorder()
    val useGemini = geminiKey.isNotBlank() && !localOnly
    fun receiveGemini(result: GeminiAudio.Result) {
        rows = rows + result.drafts.map { d -> BatchRow(d.description, d.cents?.let { Money.edit(it) } ?: "", history.firstOrNull { it.description.trim().equals(d.description.trim(),true) }?.category ?: "Otros") }
        lastTranscript = result.transcript
        status = result.drafts.size.toString() + " productos · Gemini. Revisá los datos."
    }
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
    val (voice, startVoice) = rememberVoiceSession(autoStart = autoStart && !started && !useGemini) { text ->
        transcript = text
        process(text)
    }
    // Auto-start is captured before the header's first composition.
    var autoGemini by rememberSaveable { mutableStateOf(autoStart && !started && useGemini) }
    LaunchedEffect(Unit) { started = true }
    val enabled = !busy && !processing && !voice.active && !voice.finishing && !gemini.recording && !gemini.processing
    val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
    val amounts = remember(rows) { rows.map { Money.parse(it.amount) } }
    val validRows = remember(rows,amounts) { rows.isNotEmpty() && rows.all { it.name.isNotBlank() } && amounts.all { it != null } }
    val totalCents = remember(amounts) { amounts.sumOf { it ?: 0L } }
    val canSave = enabled && validRows
    val latestEnabled by rememberUpdatedState(enabled)
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val largeFont = LocalDensity.current.fontScale >= 1.3f
    val dictating = voice.active || voice.finishing || gemini.recording || gemini.processing
    if(showGeminiSettings) GeminiSettings(onDismiss = { showGeminiSettings = false }, onSaved = { geminiKey = it; localOnly = false; showGeminiSettings = false })
    if(showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { showDate = false },
            confirmButton = { MotionTextButton(onClick = {
                state.selectedDateMillis?.let { millis ->
                    val chosen = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    val oldTime = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalTime()
                    timestamp = chosen.atTime(oldTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
                showDate = false
            }) { Text("Aceptar") } },
            dismissButton = { MotionTextButton(onClick = { showDate = false }) { Text("Cancelar") } }
        ) { DatePicker(state) }
    }
    Column(modifier.imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MotionTextButton(onClick = onCancel, enabled = !busy) { Text("‹ Volver") }
                    Card(modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp,vertical = 8.dp)) {
                            Text(if(commercial) "Registrar venta" else "Lista de compras",style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
                            if(commercial) Text(saleCustomer ?: "Sin cliente",style = MaterialTheme.typography.bodyMedium)
                            Row(Modifier.fillMaxWidth().clickable(enabled = enabled,onClick = { focus.clearFocus(); showDate = true }).heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppGlyph("calendar",tint = MaterialTheme.colorScheme.primary)
                                Text(date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),modifier = Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium)
                                AppGlyph("right",tint = MaterialTheme.colorScheme.primary)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            Row(Modifier.fillMaxWidth().clickable(enabled = enabled,onClick = { showManual = !showManual }).heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Opciones",modifier = Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.primary)
                                AppGlyph(if(showManual) "up" else "down",tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if(processing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(status.isNotBlank() && (!status.endsWith("Revisá los datos.") || rows.isEmpty()))
                        Text(status,style = MaterialTheme.typography.bodyMedium)
                    if(rows.isNotEmpty() && !validRows)
                        Text("Completá los productos y precios.",color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodyMedium)
                    if(voice.active && voice.transcript.isNotBlank()) Text(voice.transcript)
                    AnimatedVisibility(showManual) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(transcript, { transcript = it }, enabled = enabled, label = { Text("Escribí una lista") }, modifier = Modifier.fillMaxWidth(),singleLine = true,keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                            MotionOutlinedButton(onClick = { process(transcript) }, enabled = enabled && transcript.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Procesar texto") }
                            MotionTextButton(onClick = { showGeminiSettings = true },enabled = enabled) { Text("Configurar Gemini") }
                            if(geminiKey.isNotBlank()) MotionTextButton(onClick = { if(useGemini) gemini.discard(); localOnly = useGemini },enabled = enabled) { Text(if(useGemini) "Usar dictado normal" else "Usar Gemini") }
                            if(lastTranscript.isNotBlank()) {
                                MotionTextButton(onClick = { showTranscript = !showTranscript }) { Text(if(showTranscript) "Ocultar texto reconocido" else "Ver texto reconocido") }
                                if(showTranscript) Text(lastTranscript)
                            }
                        }
                    }
                }
            }
            items(rows, key = { it.id }) { row ->
                fun edit(value: BatchRow) { rows = rows.map { old -> if (old.id == row.id) value else old } }
                var categoryOpen by remember { mutableStateOf(false) }
                var editing by rememberSaveable { mutableStateOf(row.name.isBlank() || Money.parse(row.amount) == null) }
                var target by remember { mutableStateOf("") }
                val nameFocus = remember { FocusRequester() }
                val priceFocus = remember { FocusRequester() }
                val keyboard = LocalSoftwareKeyboardController.current
                LaunchedEffect(editing,target) {
                    if(commercial && editing && target.isNotEmpty()) {
                        if(target == "name") nameFocus.requestFocus() else priceFocus.requestFocus()
                        keyboard?.show()
                        target = ""
                    }
                }
                val parsedAmount = remember(row.amount) { Money.parse(row.amount) }
                val valid = row.name.isNotBlank() && parsedAmount != null
                fun remove() {
                    val index = rows.indexOfFirst { it.id == row.id }
                    if(index < 0) return
                    val entry = rows[index]
                    focus.clearFocus()
                    rows = rows.filterNot { it.id == row.id }
                    removalNotice.currentSnackbarData?.dismiss()
                    scope.launch {
                        val result = removalNotice.showSnackbar("Producto quitado","Deshacer",withDismissAction = true,duration = SnackbarDuration.Long)
                        if(result == SnackbarResult.ActionPerformed && latestEnabled && rows.none { it.id == entry.id })
                            rows = rows.toMutableList().apply { add(index.coerceIn(0,size),entry) }
                    }
                }
                val colors = MaterialTheme.colorScheme
                Card(Modifier.animateItem(fadeInSpec = tween(180),placementSpec = null,fadeOutSpec = tween(120)).fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                    Column(Modifier.padding(horizontal = 12.dp,vertical = 6.dp),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if(valid && !editing) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                                Text(row.name,modifier = Modifier.weight(1f).clickable(enabled = enabled,onClick = { target = "name"; editing = true }).padding(vertical = 8.dp),
                                    style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.SemiBold)
                                if(commercial) MotionTextButton(onClick = { remove() },enabled = enabled) { Text("Borrar",color = colors.error) } else IconButton(onClick = { remove() },enabled = enabled,modifier = Modifier.size(48.dp).semantics { contentDescription = "Quitar producto" }) {
                                    AppGlyph("close",tint = if(enabled) colors.error else colors.onSurface.copy(alpha = 0.38f))
                                }
                            }
                            Surface(modifier = Modifier.fillMaxWidth().clickable(enabled = enabled,onClick = { target = "price"; editing = true }),shape = RoundedCornerShape(9.dp),
                                color = colors.secondaryContainer,contentColor = colors.onSecondaryContainer) {
                                Text(remember(parsedAmount) { Money.format(parsedAmount!!) },modifier = Modifier.padding(horizontal = 12.dp,vertical = 7.dp),
                                    style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            OutlinedTextField(row.name,{ edit(row.copy(name = it.take(120))) },enabled = enabled,label = { Text("Producto") },modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),singleLine = true,keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); if(valid) editing = false }))
                            OutlinedTextField(row.amount,{ edit(row.copy(amount = it.take(24))) },enabled = enabled,label = { Text("Precio") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal,imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); if(valid) editing = false }),
                                singleLine = true,isError = parsedAmount == null,modifier = Modifier.fillMaxWidth().focusRequester(priceFocus))
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if(commercial) Spacer(Modifier.weight(1f)) else Box(Modifier.weight(1f)) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled,onClick = { categoryOpen = true }),
                                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(row.category,style = MaterialTheme.typography.bodyMedium,color = colors.onSurfaceVariant,modifier = Modifier.weight(1f,fill = false))
                                    AppGlyph("down",tint = colors.primary)
                                }
                                DropdownMenu(expanded = categoryOpen && enabled,onDismissRequest = { categoryOpen = false }) {
                                    batchCategories.forEach { category ->
                                        DropdownMenuItem(text = { Text(if(row.category == category) "✓ " + category else category) },
                                            onClick = { edit(row.copy(category = category)); categoryOpen = false })
                                    }
                                }
                            }
                            if(valid && !editing) {
                                if(commercial) MotionTextButton(onClick = { target = "name"; editing = true },enabled = enabled) { Text("Editar") } else IconButton(onClick = { editing = true },enabled = enabled,modifier = Modifier.size(48.dp).semantics { contentDescription = "Editar producto y precio" }) {
                                    AppGlyph("edit",tint = if(enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f))
                                }
                            } else {
                                if(editing && valid) MotionTextButton(onClick = { focus.clearFocus(); editing = false },enabled = enabled) { Text("Listo") }
                                if(commercial) MotionTextButton(onClick = { remove() },enabled = enabled) { Text("Borrar",color = colors.error) } else IconButton(onClick = { remove() },enabled = enabled,modifier = Modifier.size(48.dp).semantics { contentDescription = "Quitar producto" }) {
                                    AppGlyph("close",tint = if(enabled) colors.error else colors.onSurface.copy(alpha = 0.38f))
                                }
                            }
                        }
                    }
                }
            }
            item(key = "add") {
                MotionOutlinedButton(onClick = { rows = rows + BatchRow("", "", "Otros") }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Agregar producto") }
            }
        }
        // Keep the actions in reach independently of the number of products.
        // Hide them during text entry to leave room for the keyboard.
        Surface(tonalElevation = 3.dp, shadowElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if(!keyboardOpen) {
                    SnackbarHost(removalNotice)
                    if(useGemini) GeminiRecordingControls(gemini,geminiKey,enabled,autoGemini,::receiveGemini, onAutoStarted = { autoGemini = false }, compact = true) { localOnly = true }
                    else VoiceControls(voice, { focus.clearFocus(); startVoice() }, enabled, if(rows.isEmpty()) "🎙 Dictar compras" else "🎙 Seguir dictando", compact = true)
                    if(!dictating && rows.isNotEmpty()) {
                        Card(modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer,contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
                            Column(Modifier.fillMaxWidth().padding(if(largeFont) 6.dp else 10.dp),horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(if(largeFont) "Total · " + rows.size + if(rows.size == 1) " producto" else " productos" else if(commercial) "Total de la venta" else "Total de compras",style = MaterialTheme.typography.bodyMedium,textAlign = TextAlign.Center)
                                Text(animatedMoney(totalCents),style = if(largeFont) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,fontWeight = FontWeight.Bold,textAlign = TextAlign.Center)
                                if(!largeFont) Text(rows.size.toString() + if(rows.size == 1) " producto" else " productos",style = MaterialTheme.typography.bodySmall)
                                MotionButton(onClick = {
                                    focus.clearFocus()
                                    removalNotice.currentSnackbarData?.dismiss()
                                    onSave(rows.map { Expense(description = it.name.trim(), cents = Money.parse(it.amount)!!, category = it.category, timestamp = timestamp) })
                                },enabled = canSave,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                    Text(if(commercial) "Continuar" else "Guardar lista",fontSize = 18.sp,textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                } else {
                    MotionTextButton(onClick = { focus.clearFocus() },modifier = Modifier.fillMaxWidth()) { Text("Listo") }
                }
            }
        }
    }
}
