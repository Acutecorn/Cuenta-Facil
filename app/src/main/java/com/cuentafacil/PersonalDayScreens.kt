package com.cuentafacil

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val personalLocale = Locale.forLanguageTag("es-AR")
private val dayDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy", personalLocale)
private val fullDayFormat = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", personalLocale)
private val receiptTimeFormat = DateTimeFormatter.ofPattern("HH:mm", personalLocale)
private fun Expense.personalDay() =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
internal fun PersonalDayCard(date: LocalDate, today: LocalDate, count: Int, total: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fontLarge = LocalDensity.current.fontScale >= 1.3f
    val title = when (date) {
        today -> "Hoy"
        today.minusDays(1) -> "Ayer"
        else -> date.format(dayDateFormat)
    }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AppGlyph("right", tint = colors.primary)
            }
            Text(Money.format(total), style = if (fontLarge) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, color = colors.primary)
            Text(count.toString() + if (count == 1) " gasto registrado" else " gastos registrados", style = MaterialTheme.typography.bodyMedium)
            Text("Ver gastos del día", style = MaterialTheme.typography.bodyMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun PersonalDayScreen(
    modifier: Modifier, dayKey: String, expenses: List<Expense>, busy: Boolean,
    listState: LazyListState, onBack: () -> Unit, onEditExpense: (Expense) -> Unit,
    onExpenseOptions: (Expense) -> Unit, onBatchOptions: (String) -> Unit,
    onSaveProduct: (Expense, (Boolean) -> Unit) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val date = remember(dayKey) { runCatching { LocalDate.parse(dayKey) }.getOrNull() }
    val records = remember(expenses, date) {
        expenses.filter { date != null && it.personalDay() == date }
            .sortedWith(compareBy<Expense> { it.timestamp }.thenBy { it.id })
    }
    val groups = remember(records) { groupExpenses(records) }
    val today = LocalDate.now()
    val title = when (date) {
        today -> "Gastos de hoy"
        today.minusDays(1) -> "Gastos de ayer"
        else -> "Gastos del día"
    }
    var editingId by rememberSaveable(dayKey) { mutableStateOf<Long?>(null) }
    var editingPrice by rememberSaveable(dayKey) { mutableStateOf(false) }
    var draft by rememberSaveable(dayKey) { mutableStateOf("") }
    var discardDialog by rememberSaveable(dayKey) { mutableStateOf(false) }
    var inlineError by rememberSaveable(dayKey) { mutableStateOf("") }
    fun closeEditor() { editingId = null; draft = ""; inlineError = "" }
    fun backSafely() {
        if (busy) return
        if (editingId != null) discardDialog = true else onBack()
    }
    BackHandler { backSafely() }
    val current = records.firstOrNull { it.id == editingId }
    val valid = if (editingPrice) Money.parse(draft)?.let { it > 0L } == true
        else draft.trim().isNotEmpty() && draft.trim().length <= 120
    fun saveChange() {
        val expense = current ?: return
        if (busy || !valid) return
        val changed = if (editingPrice) expense.copy(cents = Money.parse(draft)!!)
            else expense.copy(description = draft.trim())
        if (changed == expense) { closeEditor(); return }
        onSaveProduct(changed) { success ->
            if (success) closeEditor() else inlineError = "No se pudo guardar el cambio."
        }
    }

    LazyColumn(modifier.padding(horizontal = 16.dp), state = listState,
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            MotionTextButton(onClick = ::backSafely, enabled = !busy) { Text("‹ Volver a los días") }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = colors.primary, contentColor = colors.onPrimary)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("GASTOS DEL DÍA", style = MaterialTheme.typography.labelLarge, color = colors.onPrimary.copy(alpha = 0.84f))
                    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(date?.format(fullDayFormat)?.replaceFirstChar { it.uppercase(personalLocale) } ?: dayKey,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Total registrado del día", style = MaterialTheme.typography.bodyMedium)
                    Text(Money.format(records.sumOf { it.cents }), style = if (LocalDensity.current.fontScale >= 1.3f)
                        MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Compras registradas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Tocá el nombre o el precio en verde para corregirlo.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (groups.isEmpty()) item { Text("Todavía no hay gastos registrados para este día.") }
        var batchNumber = 0
        for (group in groups) {
            if (group.batchId != null) batchNumber++
            val number = batchNumber
            item(key = group.key) {
                PersonalReceipt(group, number, busy, editingId, editingPrice, draft,
                    onStartEdit = { expense, price ->
                        if (!busy && editingId == null) {
                            editingId = expense.id; editingPrice = price
                            draft = if (price) Money.edit(expense.cents) else expense.description
                            inlineError = ""
                        }
                    },
                    onDraftChange = { draft = it; inlineError = "" },
                    onSave = ::saveChange,
                    onCancel = ::closeEditor,
                    error = inlineError,
                    onEditExpense = onEditExpense,
                    onExpenseOptions = onExpenseOptions,
                    onBatchOptions = onBatchOptions)
            }
        }
    }
    if (discardDialog) {
        AlertDialog(onDismissRequest = { discardDialog = false },
            title = { Text("¿Descartar el cambio?") },
            text = { Text("El nombre o precio que estás corrigiendo no se guardará.") },
            confirmButton = { TextButton(onClick = { discardDialog = false; closeEditor(); onBack() }) { Text("Descartar cambio") } },
            dismissButton = { TextButton(onClick = { discardDialog = false }) { Text("Seguir editando") } })
    }
}

@Composable
private fun PersonalReceipt(
    group: ExpenseGroup, number: Int, busy: Boolean, editingId: Long?,
    editingPrice: Boolean, draft: String,
    onStartEdit: (Expense, Boolean) -> Unit, onDraftChange: (String) -> Unit,
    onSave: () -> Unit, onCancel: () -> Unit, error: String,
    onEditExpense: (Expense) -> Unit, onExpenseOptions: (Expense) -> Unit,
    onBatchOptions: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val batch = group.batchId != null
    val label = if (batch) "Lista de compras " + number else "Gasto individual"
    val time = Instant.ofEpochMilli(group.entries.first().timestamp)
        .atZone(ZoneId.systemDefault()).format(receiptTimeFormat)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column {
            Surface(color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(label, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Text(time + " hs · " + group.entries.size + if (group.entries.size == 1) " producto" else " productos",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (expense in group.entries) {
                    Surface(shape = RoundedCornerShape(10.dp),
                        color = colors.primaryContainer,
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))) {
                        Column {
                            PersonalEditableCell(expense.description, !busy && editingId == null) {
                                onStartEdit(expense, false)
                            }
                            HorizontalDivider(color = colors.primary.copy(alpha = 0.22f))
                            PersonalEditableCell(Money.format(expense.cents), !busy && editingId == null) {
                                onStartEdit(expense, true)
                            }
                        }
                    }
                    if (expense.paid) {
                        Text("✓ Pagado", style = MaterialTheme.typography.bodySmall,
                            color = colors.primary, fontWeight = FontWeight.SemiBold)
                    }
                    if (batch) {
                        TextButton(onClick = { onExpenseOptions(expense) },
                            enabled = !busy && editingId == null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Opciones del producto")
                        }
                    }
                    if (editingId == expense.id) {
                        val focus = LocalFocusManager.current
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (editingPrice) "Editar precio de " + expense.description else "Editar nombre del producto",
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            OutlinedTextField(draft, onDraftChange, modifier = Modifier.fillMaxWidth(),
                                label = { Text(if (editingPrice) "Precio" else "Producto") },
                                keyboardOptions = KeyboardOptions(keyboardType = if (editingPrice) KeyboardType.Decimal else KeyboardType.Text,
                                    imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                singleLine = true, enabled = !busy)
                            if (error.isNotBlank()) Text(error, color = colors.error, style = MaterialTheme.typography.bodySmall)
                            val validDraft = if (editingPrice) Money.parse(draft)?.let { it > 0L } == true
                                else draft.trim().isNotEmpty() && draft.trim().length <= 120
                            Button(onClick = onSave, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                enabled = validDraft && !busy) { Text("Guardar cambio") }
                            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                enabled = !busy) { Text("Cancelar") }
                        }
                    }
                }
                HorizontalDivider()
                Text(if (batch) "Total de " + label.lowercase(personalLocale) else "Total del gasto",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Text(Money.format(group.total), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = colors.primary)
                if (batch) {
                    OutlinedButton(onClick = { group.batchId?.let(onBatchOptions) }, enabled = !busy && editingId == null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Opciones de la lista") }
                } else {
                    OutlinedButton(onClick = { onEditExpense(group.entries.first()) }, enabled = !busy && editingId == null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Editar gasto completo") }
                    TextButton(onClick = { onExpenseOptions(group.entries.first()) }, enabled = !busy && editingId == null) {
                        Text("Más opciones")
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalEditableCell(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, modifier = Modifier.weight(1f), color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        AppGlyph("edit", tint = colors.primary)
    }
}
