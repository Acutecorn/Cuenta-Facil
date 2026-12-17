package com.cuentafacil

import android.os.Bundle
import android.content.Intent
import android.content.ActivityNotFoundException
import android.app.Activity
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.delay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val categories = listOf("Comida", "Transporte", "Salud", "Servicios", "Hogar", "Otros")
private val locale = Locale.forLanguageTag("es-AR")
private fun Expense.localDate() = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
private fun Expense.dateText() = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm", locale))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF99D5B8), onPrimary = Color(0xFF103B2A), primaryContainer = Color(0xFF214D3B), onPrimaryContainer = Color(0xFFD7F5E3), secondaryContainer = Color(0xFF294C3C), onSecondaryContainer = Color(0xFFD7F5E3), secondary = Color(0xFFB5CCBF), onSecondary = Color(0xFF20382C), background = Color(0xFF111814), surface = Color(0xFF111814), onSurface = Color(0xFFE2EBE4), onBackground = Color(0xFFE2EBE4), surfaceContainer = Color(0xFF202A24), surfaceContainerHigh = Color(0xFF29352D), outline = Color(0xFF85988B)) else lightColorScheme(primary = Color(0xFF24694F), background = Color(0xFFF6F7F9), surface = Color(0xFFF6F7F9), primaryContainer = Color(0xFFD5EBDD))) {
                ExpenseApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseApp(vm: ExpenseViewModel = viewModel()) {
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val backupState by vm.backupState.collectAsStateWithLifecycle()
    var homeDay by rememberSaveable { mutableStateOf<String?>(LocalDate.now().toString()) }
    var historyDay by rememberSaveable { mutableStateOf<String?>(LocalDate.now().toString()) }
    var tab by rememberSaveable { mutableStateOf("Inicio") }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<Expense?>(null) }
    var selected by remember { mutableStateOf<Expense?>(null) }
    var selectedBatch by remember { mutableStateOf<String?>(null) }
    var dateBatch by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
    BackHandler(editingId != null || tab != "Inicio") { if (!busy) { if (editingId != null) editingId = null else tab = "Inicio" } }
    Scaffold(
        bottomBar = {
            if (editingId == null) NavigationBar {
                listOf("Inicio" to "⌂", "Historial" to "≡", "Resumen" to "▥").forEach { (name, symbol) ->
                    NavigationBarItem(selected = tab == name, onClick = { tab = name }, icon = { Text(symbol, fontSize = 25.sp) }, label = { Text(name, fontSize = 13.sp) })
                }
            }
        }
    ) { padding ->
        // Reserve layout space for notifications instead of overlaying editor buttons.
        Column(Modifier.padding(padding).fillMaxSize()) {
            SnackbarHost(snackbar, modifier = Modifier.fillMaxWidth())
            Box(Modifier.weight(1f).fillMaxWidth()) {
        val modifier = Modifier.fillMaxSize()
        val id = editingId
        if (id == -1L) {
            BatchEditor(modifier, expenses, busy, autoStart = true, onCancel = { editingId = null }, onSave = { list -> vm.saveBatch(list) { ok -> if (ok) { editingId = null; message("Gastos guardados") } else message("No se pudieron guardar los gastos") } })
        } else if (id != null) {
            val expense = expenses.find { it.id == id }
            if (id == 0L || expense != null) key(id) {
                Editor(modifier, expense, expenses, busy, onCancel = { editingId = null }, onSave = { e -> vm.save(e) { ok -> if (ok) { editingId = null; message("Gasto guardado") } else message("No se pudo guardar. Intentá nuevamente.") } }, onDelete = { deleting = expense })
            } else Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else when (tab) {
            "Respaldo" -> BackupScreen(modifier, vm, backupState, busy, expenses.size, { tab = "Inicio" }, ::message)
            "Inicio" -> Home(modifier, expenses, { editingId = 0L }, { editingId = it.id }, { editingId = -1L }, { if (!busy) selected = it }, homeDay, { homeDay = it }, backupState, { tab = "Respaldo" }, { if(!busy) selectedBatch = it })
            "Historial" -> History(modifier, expenses, { editingId = it.id }, { editingId = 0L }, { if (!busy) selected = it }, historyDay, { historyDay = it }, { if(!busy) selectedBatch = it })
            else -> Summary(modifier, expenses)
        }
            }
        }
    }
    selectedBatch?.let { id ->
        val members = expenses.filter { it.batchId == id }
        if(members.isNotEmpty()) {
            val allPaid = members.all { it.paid }
            AlertDialog(onDismissRequest = { selectedBatch = null }, title = { Text("Lista de compras") },
                text = { Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Money.format(members.sumOf { it.cents }))
                    MotionButton(onClick = {
                        selectedBatch = null
                        vm.setBatchPaid(id,!allPaid) { ok -> message(if(ok) "Lista actualizada" else "No se pudo actualizar la lista") }
                    },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text(if(allPaid) "Todo pendiente" else "Todo pagado",textAlign = TextAlign.Center) }
                    MotionOutlinedButton(onClick = { selectedBatch = null; dateBatch = id },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("Cambiar fecha",textAlign = TextAlign.Center) }
                } }, confirmButton = { MotionTextButton(onClick = { selectedBatch = null }) { Text("Cerrar") } })
        }
    }
    dateBatch?.let { id ->
        val original = expenses.firstOrNull { it.batchId == id }
        if(original != null) {
            val local = Instant.ofEpochMilli(original.timestamp).atZone(ZoneId.systemDefault())
            val state = rememberDatePickerState(initialSelectedDateMillis = local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog(onDismissRequest = { dateBatch = null },
                confirmButton = { MotionTextButton(enabled = !busy,onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val chosen = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        val timestamp = chosen.atTime(local.toLocalTime()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        vm.setBatchDate(id,timestamp) { ok -> message(if(ok) "Fecha actualizada" else "No se pudo cambiar la fecha") }
                    }
                    dateBatch = null
                }) { Text("Aceptar") } },
                dismissButton = { MotionTextButton(onClick = { dateBatch = null }) { Text("Cancelar") } }
            ) { DatePicker(state) }
        }
    }
    selected?.let { e ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(e.description) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Money.format(e.cents))
                    MotionButton(onClick = {
                        selected = null
                        vm.setPaid(e) { ok -> message(if (!ok) "No se pudo actualizar el gasto" else if (e.paid) "Gasto marcado como pendiente" else "Gasto marcado como pagado") }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(if (e.paid) "Marcar como pendiente" else "Pagado", fontSize = 18.sp)
                    }
                    MotionOutlinedButton(onClick = { selected = null; deleting = e }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text("Eliminar", color = MaterialTheme.colorScheme.error, fontSize = 18.sp)
                    }
                }
            },
            confirmButton = { MotionTextButton(onClick = { selected = null }) { Text("Cancelar") } }
        )
    }
    deleting?.let { e ->
        AlertDialog(onDismissRequest = { if (!busy) deleting = null }, title = { Text("¿Eliminar gasto?") }, text = { Text("${e.description} · ${Money.format(e.cents)}") }, confirmButton = {
            MotionTextButton(enabled = !busy, onClick = { vm.delete(e) { ok -> if (ok) { deleting = null; editingId = null; scope.launch { if (snackbar.showSnackbar("Gasto eliminado", "Deshacer", withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) vm.restore(e) { restored -> message(if (restored) "Gasto restaurado" else "No se pudo restaurar") } } } else message("No se pudo eliminar") } }) { Text("Eliminar") }
        }, dismissButton = { MotionTextButton(enabled = !busy, onClick = { deleting = null }) { Text("Cancelar") } })
    }
}

@Composable private fun Heading(text: String) { Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
@Composable private fun AddButton(onClick: () -> Unit) { MotionButton(onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("＋ Agregar gasto", fontSize = 18.sp, textAlign = TextAlign.Center) } }

@Composable private fun Home(modifier: Modifier, expenses: List<Expense>, add: () -> Unit, edit: (Expense) -> Unit, batch: () -> Unit, actions: (Expense) -> Unit, expanded: String?, expand: (String?) -> Unit, backupState: BackupState, backup: () -> Unit, batchActions: (String) -> Unit) {
    val largeFont = LocalDensity.current.fontScale >= 1.3f
    val pending = expenses.filterNot { it.paid }.sumOf { it.cents }
    val paid = expenses.filter { it.paid }.sumOf { it.cents }
    LazyColumn(modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp,vertical = 8.dp)) {
                    Text("Mis gastos",style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth().clickable(onClick = backup).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppGlyph("backup",tint = MaterialTheme.colorScheme.primary)
                        Text("Respaldo",modifier = Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.primary)
                        AppGlyph("right",tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        if (backupState.failed || !backupState.configured) item { MotionOutlinedButton(onClick = backup, modifier = Modifier.fillMaxWidth()) { Text(if(backupState.failed) "Revisar respaldo" else if(expenses.isEmpty()) "Recuperar datos / Respaldo" else "Configurar respaldo", textAlign = TextAlign.Center) } }
        item {
            val colors = MaterialTheme.colorScheme
            Card(colors = CardDefaults.cardColors(containerColor = colors.primaryContainer,contentColor = colors.onPrimaryContainer),
                modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(if(largeFont) 12.dp else 16.dp),verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Pendiente de pago",modifier = Modifier.fillMaxWidth(),textAlign = TextAlign.Center,style = MaterialTheme.typography.bodyMedium)
                    Text(animatedMoney(pending),modifier = Modifier.fillMaxWidth(),textAlign = TextAlign.Center,
                        style = if(largeFont) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,fontWeight = FontWeight.Bold)
                    HorizontalDivider(color = colors.onPrimaryContainer.copy(alpha = 0.22f))
                    if(largeFont) {
                        Text("Pagado",style = MaterialTheme.typography.bodySmall)
                        Text(animatedMoney(paid),style = MaterialTheme.typography.bodyMedium,fontWeight = FontWeight.Medium)
                        Text("Total registrado",style = MaterialTheme.typography.bodySmall)
                        Text(animatedMoney(pending + paid),style = MaterialTheme.typography.bodyMedium,fontWeight = FontWeight.Medium)
                    } else {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("Pagado",style = MaterialTheme.typography.bodySmall)
                                Text(animatedMoney(paid),style = MaterialTheme.typography.bodyMedium,fontWeight = FontWeight.Medium)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Total registrado",style = MaterialTheme.typography.bodySmall)
                                Text(animatedMoney(pending + paid),style = MaterialTheme.typography.bodyMedium,fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        item {
            Button(onClick = add,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),shape = RoundedCornerShape(12.dp)) {
                Text("+ Agregar gasto",style = MaterialTheme.typography.titleMedium,textAlign = TextAlign.Center)
            }
        }
        item {
            Button(onClick = batch,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
                AppGlyph("mic")
                Spacer(Modifier.width(8.dp))
                Text("Dictar compras",style = MaterialTheme.typography.titleMedium,textAlign = TextAlign.Center)
            }
        }
        item {
            Surface(modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(10.dp),color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.padding(horizontal = 12.dp,vertical = 9.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppGlyph("calendar",tint = MaterialTheme.colorScheme.primary)
                    Text("Gastos por día",modifier = Modifier.weight(1f),style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.SemiBold)
                }
            }
        }
        dailyExpenses(expenses, expanded, expand, edit, actions, batchActions, includeToday = true)
    }
}

private fun LazyListScope.dailyExpenses(expenses: List<Expense>, expanded: String?, expand: (String?) -> Unit, edit: (Expense) -> Unit, actions: (Expense) -> Unit, batchActions: (String) -> Unit, includeToday: Boolean = false, expandAll: Boolean = false) {
    val today = LocalDate.now()
    val groups = expenses.groupBy { it.localDate() }.toMutableMap()
    if (includeToday) groups.putIfAbsent(today, emptyList())
    for ((date, entries) in groups.toSortedMap(reverseOrder())) {
        val dayKey = date.toString()
        val open = expanded == dayKey || expandAll
        item(key = "day-$dayKey") {
            DayGroup(date, today, entries, open, { expand(if(open) null else dayKey) }, edit, actions, batchActions,
                Modifier.animateItem(fadeInSpec = tween(180), placementSpec = null, fadeOutSpec = tween(220)))
        }
    }
}

@Composable
private fun DayGroup(date: LocalDate, today: LocalDate, entries: List<Expense>, open: Boolean, toggle: () -> Unit, edit: (Expense) -> Unit, actions: (Expense) -> Unit, batchActions: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        val rotation by animateFloatAsState(if(open) 180f else 0f, animationSpec = tween(300, easing = FastOutSlowInEasing), label = "dayArrow")
        Card(
            onClick = toggle,
            modifier = Modifier.fillMaxWidth().semantics { stateDescription = if(open) "Expandido" else "Contraído" },
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f))
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(when (date) { today -> "Hoy"; today.minusDays(1) -> "Ayer"; else -> date.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { it.uppercase(locale) } }, modifier = Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    // Draw a real chevron rather than scaling a font glyph with system text size.
                    Canvas(Modifier.size(24.dp).rotate(rotation)) {
                        val stroke = 2.4.dp.toPx()
                        drawLine(colors.primary, Offset(size.width * 0.23f, size.height * 0.38f), Offset(size.width * 0.5f, size.height * 0.65f), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(colors.primary, Offset(size.width * 0.5f, size.height * 0.65f), Offset(size.width * 0.77f, size.height * 0.38f), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                Text(date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " · ${entries.size} gastos", style = MaterialTheme.typography.bodyMedium)
                Text("Pendiente: " + animatedMoney(entries.filterNot { it.paid }.sumOf { it.cents }), color = colors.primary,fontWeight = FontWeight.SemiBold)
            }
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(animationSpec = tween(320, easing = FastOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(tween(160)),
            exit = shrinkVertically(animationSpec = tween(280, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(180))
        ) {
            val railColor = colors.primary.copy(alpha = 0.4f)
            Column(Modifier.fillMaxWidth().padding(start = 9.dp, top = 6.dp).drawBehind {
                drawLine(railColor, Offset(0f,0f), Offset(0f,size.height), strokeWidth = 2.dp.toPx())
            }.padding(start = 12.dp, bottom = 3.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedDayEntries(entries, edit, actions, batchActions)
            }
        }
    }
}

@Composable
private fun AnimatedDayEntries(entries: List<Expense>, edit: (Expense) -> Unit, actions: (Expense) -> Unit, batchActions: (String) -> Unit) {
    val groups = remember(entries) { groupExpenses(entries) }
    if(groups.isEmpty()) Text("No hay gastos registrados para este día.", modifier = Modifier.padding(12.dp))
    groups.forEach { group ->
        key(group.key) {
            if(group.batchId == null) ExpenseRow(group.entries.first(),edit,actions)
            else ShoppingGroup(group,edit,actions,batchActions)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShoppingGroup(group: ExpenseGroup, edit: (Expense) -> Unit, actions: (Expense) -> Unit, batchActions: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(if(open) 180f else 0f,tween(250),label = "listArrow")
    val id = group.batchId ?: return
    Card(modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp,colors.primary.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column {
            Column(Modifier.fillMaxWidth().combinedClickable(onClick = { open = !open },onLongClick = { batchActions(id) },onLongClickLabel = "Opciones de la lista").semantics { stateDescription = if(open) "Expandido" else "Contraído" }.padding(12.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Text("Lista de compras",modifier = Modifier.weight(1f),style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.Bold)
                    Canvas(Modifier.size(24.dp).rotate(rotation)) {
                        val stroke = 2.4.dp.toPx()
                        drawLine(colors.primary,Offset(size.width*.23f,size.height*.38f),Offset(size.width*.5f,size.height*.65f),strokeWidth = stroke,cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(colors.primary,Offset(size.width*.5f,size.height*.65f),Offset(size.width*.77f,size.height*.38f),strokeWidth = stroke,cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                Text(Instant.ofEpochMilli(group.entries.first().timestamp).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) + " · " + group.entries.size + if(group.entries.size == 1) " producto" else " productos",style = MaterialTheme.typography.bodySmall)
                Text("Subtotal: " + animatedMoney(group.total),color = colors.primary,fontWeight = FontWeight.Bold,style = MaterialTheme.typography.titleLarge)
                if(group.pending == 0L) Text("✓ Pagado",color = colors.primary)
                else if(group.paid > 0L) Text("Pendiente: " + animatedMoney(group.pending),style = MaterialTheme.typography.bodyMedium)
            }
            AnimatedVisibility(open,enter = expandVertically(tween(280)) + fadeIn(tween(160)),exit = shrinkVertically(tween(220)) + fadeOut(tween(150))) {
                Column(Modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp)) {
                    group.entries.forEach { expense ->
                        key(expense.id) {
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
                            Column(Modifier.fillMaxWidth().combinedClickable(onClick = { edit(expense) },onLongClick = { actions(expense) },onLongClickLabel = "Opciones del gasto").padding(vertical = 12.dp,horizontal = 4.dp),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                val decoration = if(expense.paid) TextDecoration.LineThrough else TextDecoration.None
                                Text(expense.description,fontSize = 18.sp,fontWeight = FontWeight.SemiBold,textDecoration = decoration)
                                Text(Money.format(expense.cents),fontSize = 17.sp,fontWeight = FontWeight.Medium,textDecoration = decoration)
                                if(expense.paid) Text("✓ Pagado",color = colors.primary,style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun ExpenseRow(e: Expense, edit: (Expense) -> Unit, actions: (Expense) -> Unit, modifier: Modifier = Modifier) {
    val cardColor by animateColorAsState(
        targetValue = if(e.paid) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(250), label = "paidCard"
    )
    val entryColor by animateColorAsState(
        targetValue = if(e.paid) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(250), label = "paidText"
    )
    Card(modifier = modifier.fillMaxWidth().combinedClickable(onClick = { edit(e) }, onLongClick = { actions(e) }, onLongClickLabel = "Opciones del gasto"), colors = CardDefaults.cardColors(containerColor = cardColor, contentColor = entryColor)) {
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(e.description, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textDecoration = if (e.paid) TextDecoration.LineThrough else TextDecoration.None)
                Text(e.dateText(), style = MaterialTheme.typography.bodySmall)
                Text(e.category, style = MaterialTheme.typography.bodySmall)
                AnimatedContent(targetState = e.paid, transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.92f)).togetherWith(fadeOut(tween(100)))
                }, label = "paidStatus") { paid ->
                    if (paid) Text("✓ Pagado", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    else Text("Pendiente", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(Money.format(e.cents), fontSize = 17.sp, fontWeight = FontWeight.Bold, textDecoration = if (e.paid) TextDecoration.LineThrough else TextDecoration.None)
        }
    }
}

@Composable private fun History(modifier: Modifier, expenses: List<Expense>, edit: (Expense) -> Unit, add: () -> Unit, actions: (Expense) -> Unit, expanded: String?, expand: (String?) -> Unit, batchActions: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    val filtered = expenses.filter { it.description.contains(search.trim(), ignoreCase = true) || it.category.contains(search.trim(), ignoreCase = true) }
    LazyColumn(modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
        item { Heading("Historial") }
        item { OutlinedTextField(search, { search = it }, label = { Text("Buscar gasto") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { AddButton(add) }
        if (filtered.isEmpty()) item { Text("No hay gastos para mostrar.") }
        if (search.isNotBlank()) items(filtered, key = { it.id }) { ExpenseRow(it, edit, actions, Modifier.animateItem(fadeInSpec = tween(250), placementSpec = tween(300), fadeOutSpec = tween(250))) }
        else dailyExpenses(filtered, expanded, expand, edit, actions, batchActions)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Editor(modifier: Modifier, expense: Expense?, history: List<Expense>, busy: Boolean, onCancel: () -> Unit, onSave: (Expense) -> Unit, onDelete: () -> Unit) {
    var description by rememberSaveable { mutableStateOf(expense?.description ?: "") }
    var amount by rememberSaveable { mutableStateOf(expense?.let { Money.edit(it.cents) } ?: "") }
    var category by rememberSaveable { mutableStateOf(expense?.category ?: "Otros") }
    var timestamp by rememberSaveable { mutableLongStateOf(expense?.timestamp ?: System.currentTimeMillis()) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var voiceMessage by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val (voice, startVoice) = rememberVoiceSession { spoken ->
        val draft = VoiceExpense.parse(spoken)
        description = draft.description.take(120)
        amount = draft.cents?.let { Money.edit(it) } ?: ""
        category = history.firstOrNull { it.description.equals(description, ignoreCase = true) }?.category ?: "Otros"
        voiceMessage = if (draft.cents == null) "No pude identificar el importe. Revisá el texto e ingresá el precio." else "Revisá los datos antes de guardar."
    }
    val suggestions = remember(history, description) { frequentItems(history, description) }
    val parsed = Money.parse(amount)
    Column(modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        MotionTextButton(onClick = onCancel, enabled = !busy) { Text("‹  Volver", fontSize = 18.sp) }
        Heading(if (expense == null) "Nuevo gasto" else "Editar gasto")
        if (expense == null) {
            VoiceControls(voice, { focus.clearFocus(); voiceMessage = ""; startVoice() }, !busy, "🎙 Dictar gasto")
            if (voiceMessage.isNotBlank()) Text(voiceMessage, fontSize = 15.sp)
        }
        Text("¿Qué compraste?", fontSize = 19.sp, fontWeight = FontWeight.Medium)
        OutlinedTextField(description, { if (it.length <= 120) description = it }, placeholder = { Text("Ej: Pan, leche, carne") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
        if (expense == null && suggestions.isNotEmpty()) {
            Text("Compras frecuentes", fontSize = 17.sp, fontWeight = FontWeight.Medium)
            suggestions.forEach { suggestion ->
                MotionOutlinedButton(onClick = {
                    description = suggestion.description
                    category = suggestion.category
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(suggestion.description, fontSize = 17.sp)
                }
            }
        }
        Text("¿Cuánto gastaste?", fontSize = 19.sp, fontWeight = FontWeight.Medium)
        OutlinedTextField(amount, { if (it.length <= 24) amount = it }, prefix = { Text("$ ") }, placeholder = { Text("0,00") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }), singleLine = true, enabled = !busy, isError = amount.isNotBlank() && parsed == null, supportingText = { if (amount.isNotBlank() && parsed == null) Text("Ingresá un importe mayor a cero") }, modifier = Modifier.fillMaxWidth())
        Text("Categoría (opcional)", fontSize = 18.sp)
        categories.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { c -> FilterChip(selected = category == c, onClick = { category = c }, enabled = !busy, label = { Text(c, fontSize = 16.sp) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) } } }
        val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        MotionOutlinedButton(onClick = { showDate = true }, enabled = !busy && expense?.batchId == null, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Fecha: ${date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", fontSize = 17.sp) }
        if(expense?.batchId != null) Text("Para cambiar la fecha, mantené presionada la lista de compras.",style = MaterialTheme.typography.bodySmall)
        MotionButton(onClick = { parsed?.let { onSave(Expense(expense?.id ?: 0, description.trim(), it, category, timestamp, expense?.paid ?: false, expense?.batchId)) } }, enabled = !busy && !voice.active && !voice.finishing && description.isNotBlank() && parsed != null, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text(if (busy) "Guardando…" else "Guardar gasto", fontSize = 18.sp, textAlign = TextAlign.Center) }
        if (expense != null) MotionOutlinedButton(onClick = onDelete, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Eliminar gasto", color = MaterialTheme.colorScheme.error) }
    }
    if (showDate) {
        val local = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        val state = rememberDatePickerState(initialSelectedDateMillis = local.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { showDate = false }, confirmButton = { MotionTextButton(onClick = { state.selectedDateMillis?.let { millis -> val chosen = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(); val oldTime = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalTime(); timestamp = chosen.atTime(oldTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }; showDate = false }) { Text("Aceptar") } }, dismissButton = { MotionTextButton(onClick = { showDate = false }) { Text("Cancelar") } }) { DatePicker(state) }
    }
}

@Composable private fun Summary(modifier: Modifier, expenses: List<Expense>) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.now().plusMonths(offset.toLong())
    val current = expenses.filter { YearMonth.from(it.localDate()) == month }
    val total = current.sumOf { it.cents }
    LazyColumn(modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
        item { Heading("Resumen") }
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { MotionOutlinedButton(onClick = { offset-- }) { Text("‹", fontSize = 22.sp) }; Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)).replaceFirstChar { it.uppercase(locale) }, fontWeight = FontWeight.Bold); MotionOutlinedButton(onClick = { offset++ }) { Text("›", fontSize = 22.sp) } } }
        item { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Total del mes"); Text(animatedMoney(total), fontSize = 32.sp, fontWeight = FontWeight.Bold); Text("Pendiente: ${animatedMoney(current.filterNot { it.paid }.sumOf { it.cents })}"); Text("Pagado: ${animatedMoney(current.filter { it.paid }.sumOf { it.cents })}"); Text("${current.size} gastos registrados") } } }
        item { Text("Gastos por categoría", style = MaterialTheme.typography.titleLarge) }
        items(categories) { category -> val value = current.filter { it.category == category }.sumOf { it.cents }; Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(category, fontSize = 17.sp); Text(Money.format(value), fontWeight = FontWeight.Medium) }; LinearProgressIndicator(progress = { if (total == 0L) 0f else (value.toDouble() / total).toFloat() }, modifier = Modifier.fillMaxWidth().height(10.dp)) } }
    }
}
