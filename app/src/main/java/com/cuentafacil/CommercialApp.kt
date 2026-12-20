package com.cuentafacil

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val commercialDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm",Locale.forLanguageTag("es-AR"))
private fun commercialDate(timestamp: Long) = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(commercialDateFormat)
private fun localDay(timestamp: Long) = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
private val draftSaver = listSaver<List<Expense>,String>(
    save = { rows -> rows.flatMap { listOf(it.description,it.cents.toString(),it.category,it.timestamp.toString()) } },
    restore = { values -> values.chunked(4).map { Expense(description = it[0],cents = it[1].toLong(),category = it[2],timestamp = it[3].toLong()) } }
)

@Composable
internal fun ModeSwitch(commercial: Boolean,switch: ()->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if(commercial) {
            MotionOutlinedButton(switch,Modifier.weight(1f)) { Text("Personal",textAlign = TextAlign.Center) }
            Surface(Modifier.weight(1f).heightIn(min = 48.dp),shape = RoundedCornerShape(12.dp),color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.padding(8.dp),contentAlignment = Alignment.Center) { Text("Comercio",fontWeight = FontWeight.SemiBold,textAlign = TextAlign.Center) }
            }
        } else {
            Surface(Modifier.weight(1f).heightIn(min = 48.dp),shape = RoundedCornerShape(12.dp),color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.padding(8.dp),contentAlignment = Alignment.Center) { Text("Personal",fontWeight = FontWeight.SemiBold,textAlign = TextAlign.Center) }
            }
            MotionOutlinedButton(switch,Modifier.weight(1f)) { Text("Comercio",textAlign = TextAlign.Center) }
        }
    }
}

@Composable
internal fun CommercialApp(onPersonal: ()->Unit,vm: CommercialViewModel = viewModel()) {
    val ledger by vm.ledger.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun message(s: String) { scope.launch { snackbar.showSnackbar(s) } }
    var tab by rememberSaveable { mutableStateOf("Inicio") }
    var screen by rememberSaveable { mutableStateOf("") }
    var customerId by rememberSaveable { mutableStateOf<String?>(null) }
    var saleCustomer by rememberSaveable { mutableStateOf<String?>(null) }
    var saleType by rememberSaveable { mutableStateOf("paid") }
    var editSaleId by rememberSaveable { mutableStateOf<String?>(null) }
    var editPaymentId by rememberSaveable { mutableStateOf<String?>(null) }
    var saleReturn by rememberSaveable { mutableStateOf("") }
    var paymentAmount by rememberSaveable { mutableStateOf("") }
    var method by rememberSaveable { mutableStateOf("Efectivo") }
    var draft by rememberSaveable(stateSaver = draftSaver) { mutableStateOf(emptyList<Expense>()) }
    var autoDictate by rememberSaveable { mutableStateOf(false) }
    var pickerPurpose by rememberSaveable { mutableStateOf("") }
    var editingCustomer by rememberSaveable { mutableStateOf<String?>(null) }
    var customerReturn by rememberSaveable { mutableStateOf("") }
    var confirmCancelList by rememberSaveable { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val balances = remember(ledger) { ledger.customers.associate { it.id to ledger.balance(it.id) } }
    val customers = remember(ledger) { ledger.customers.sortedBy { it.name.lowercase() } }
    val customer = customers.firstOrNull { it.id == customerId }
    val selectedSaleCustomer = customers.firstOrNull { it.id == saleCustomer }
    val history = remember(ledger) { ledger.sales.asReversed().flatMap { sale -> sale.products.map { Expense(description = it.description,cents = it.cents,category = "Otros",timestamp = sale.timestamp) } } }
    fun openAccount(id: String) { customerId = id; screen = "account" }
    fun startSale(type: String,id: String? = null) {
        editSaleId = null; editPaymentId = null
        saleReturn = screen
        saleCustomer = id
        saleType = type
        paymentAmount = ""
        method = "Efectivo"
        draft = emptyList()
        autoDictate = id != null
        if(type == "fiado" && id == null) { pickerPurpose = "sale"; screen = "picker" }
        else screen = "products"
    }
    fun startPayment(id: String? = null) {
        editSaleId = null; editPaymentId = null
        saleReturn = screen
        saleCustomer = id
        paymentAmount = ""
        method = "Efectivo"
        autoDictate = id != null
        if(id == null) { pickerPurpose = "payment"; screen = "picker" }
        else screen = "payment"
    }
    fun editMovement(m: Movement) {
        if(busy) return
        saleReturn = screen; autoDictate = false; editSaleId = m.sale?.id; editPaymentId = m.payment?.id
        m.sale?.let { s ->
            saleCustomer = s.customerId; saleType = if(s.credit == 0L) "paid" else if(s.received == 0L) "fiado" else "partial"
            paymentAmount = Money.edit(s.received); method = s.method
            draft = s.products.map { Expense(description = it.description,cents = it.cents,category = "Otros",timestamp = s.timestamp) }
            screen = "products"
        }
        m.payment?.let { p -> saleCustomer = p.customerId; paymentAmount = Money.edit(p.cents); method = p.method; screen = "payment" }
    }
    fun finish() { editSaleId = null; editPaymentId = null; screen = saleReturn; draft = emptyList(); paymentAmount = ""; autoDictate = false }
    fun back() {
        if(busy) return
        when(screen) {
            "confirmation" -> { autoDictate = false; screen = "products" }
            "picker" -> screen = when(pickerPurpose) { "confirm" -> "confirmation"; else -> saleReturn }
            "customer" -> screen = customerReturn
            "products" -> confirmCancelList = true
            "payment" -> finish()
            "" -> if(tab != "Inicio") tab = "Inicio"
            else -> screen = ""
        }
    }
    BackHandler(screen.isNotEmpty() || tab != "Inicio") { back() }
    if(confirmCancelList) AlertDialog(
        onDismissRequest = { confirmCancelList = false },
        title = { Text("¿Cancelar la lista?") },
        text = { Text("Si salís ahora, se perderán los cambios de esta lista que todavía no guardaste.") },
        confirmButton = { MotionTextButton(onClick = { confirmCancelList = false; finish() }) { Text("Sí, descartar lista") } },
        dismissButton = { MotionTextButton(onClick = { confirmCancelList = false }) { Text("Seguir con la lista") } }
    )
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri != null) vm.export(uri) { message(if(it) "Copia comercial guardada y verificada" else "No se pudo guardar la copia") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    restoreUri?.let { uri ->
        AlertDialog(onDismissRequest = { restoreUri = null },title = { Text("¿Restaurar comercio?") },
            text = { Text("Se reemplazarán los clientes, ventas y cobros comerciales actuales. Los gastos personales no se modifican. Se conserva una copia interna previa.") },
            confirmButton = { MotionTextButton(onClick = { restoreUri = null; vm.restore(uri) { ok -> if(ok) { screen = ""; tab = "Inicio"; customerId = null }; message(if(ok) "Comercio restaurado" else "No se pudo restaurar") } },enabled = !busy) { Text("Restaurar") } },
            dismissButton = { MotionTextButton(onClick = { restoreUri = null }) { Text("Cancelar") } })
    }
    Scaffold(bottomBar = {
        if(screen.isEmpty() && ready) NavigationBar {
            listOf("Inicio" to "⌂","Clientes" to "♙","Movimientos" to "≡","Resumen" to "▥").forEach { (label,symbol) ->
                NavigationBarItem(selected = tab == label,onClick = { if(!busy) tab = label },icon = { Text(symbol,style = MaterialTheme.typography.titleLarge) },
                    label = { Text(label,style = MaterialTheme.typography.labelSmall,maxLines = 2,textAlign = TextAlign.Center) })
            }
        }
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SnackbarHost(snackbar)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if(!ready && screen != "backup") {
                    Column(Modifier.fillMaxSize().padding(20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Mi comercio",style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
                        if(busy) CircularProgressIndicator()
                        else {
                            Text(error,color = colors.error)
                            MotionButton(onClick = { screen = "backup" }) { Text("Respaldo") }
                        }
                    }
                } else when(screen) {
                    "products" -> BatchEditor(Modifier.fillMaxSize(),history,busy,autoStart = autoDictate,
                        onCancel = { back() },onSave = { draft = it; screen = "confirmation" },initial = draft,saleCustomer = selectedSaleCustomer?.name,commercial = true)
                    "confirmation" -> {
                        val total = remember(draft) { draft.sumOf { it.cents } }
                        val partial = Money.parse(paymentAmount)
                        val received = when(saleType) { "paid" -> total; "partial" -> partial ?: 0L; else -> 0L }
                        val valid = total > 0 && received in 0..total && (saleType != "partial" || (received > 0 && received < total)) &&
                            (saleType == "paid" || selectedSaleCustomer?.archived == false)
                        CommercialPage(if(editSaleId != null) "Editar venta" else "Confirmar venta",::back) {
                            Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                                Column(Modifier.padding(12.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(selectedSaleCustomer?.name ?: "Sin cliente",style = MaterialTheme.typography.titleMedium)
                                    MotionOutlinedButton(onClick = { pickerPurpose = "confirm"; screen = "picker" },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("Elegir cliente") }
                                    if(saleType == "paid" && saleCustomer != null) MotionTextButton(onClick = { saleCustomer = null },enabled = !busy) { Text("Sin cliente") }
                                    Text(draft.size.toString()+" productos")
                                    draft.forEach { Text(it.description+" · "+Money.format(it.cents),style = MaterialTheme.typography.bodyMedium,modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { autoDictate = false; screen = "products" }.padding(vertical = 8.dp)) }
                                    MotionOutlinedButton(onClick = { autoDictate = false; screen = "products" },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("Editar productos y precios") }
                                }
                            }
                            Text("Tipo de venta",fontWeight = FontWeight.Bold)
                            listOf(Triple("paid","Pagado","Cobro completo"),Triple("fiado","Fiado","Anotar en la cuenta"),Triple("partial","Pago parcial","Cobrar una parte")).forEach { (value,label,description) ->
                                val selected = saleType == value
                                val accent = if(value == "fiado") debtColor() else colors.primary
                                Surface(onClick = { saleType = value; if(value != "paid" && saleCustomer == null) { pickerPurpose = "confirm"; screen = "picker" } },
                                    enabled = !busy,modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(12.dp),
                                    color = if(selected) colors.secondaryContainer else colors.surfaceContainer,border = BorderStroke(if(selected) 2.dp else 1.dp,if(selected) accent else colors.outline.copy(alpha = 0.3f))) {
                                    Row(Modifier.padding(12.dp),verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) { Text(label,fontWeight = FontWeight.Bold,color = accent); Text(description,style = MaterialTheme.typography.bodySmall) }
                                        RadioButton(selected = selected,onClick = null)
                                    }
                                }
                            }
                            if(saleType == "partial") MoneyField(paymentAmount,{ paymentAmount = it },"Importe recibido",busy)
                            if(saleType != "fiado") PaymentMethods(method,{ method = it },busy)
                            BalancePanel("Total de la venta",total) {
                                AmountLine("Cobrado",received)
                                AmountLine("Fiado",(total-received).coerceAtLeast(0),debtColor())
                                if(saleType != "paid" && saleCustomer != null) AmountLine("Nueva deuda",(balances[saleCustomer] ?: 0L)-(ledger.sales.find { it.id == editSaleId && it.customerId == saleCustomer }?.credit ?: 0L)+(total-received).coerceAtLeast(0),debtColor())
                                MotionButton(onClick = {
                                    val sale = CommercialSale(customerId = saleCustomer,timestamp = draft.first().timestamp,
                                        products = draft.map { SaleProduct(it.description,it.cents) },received = received,method = method)
                                    val old = ledger.sales.find { it.id == editSaleId }
                                    vm.saveSale(if(old == null) sale else sale.copy(id = old.id)) { ok -> if(ok) finish(); message(if(ok) "Venta guardada" else "No se pudo guardar. Revisá los cobros y la deuda del cliente.") }
                                },enabled = valid && !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                    Text(if(editSaleId != null) "Guardar cambios" else when(saleType) { "fiado" -> "Guardar fiado"; "partial" -> "Guardar venta y deuda"; else -> "Guardar venta" },textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    "picker" -> CustomerDirectory(customers,balances,onlyDebt = pickerPurpose == "payment",pick = true,busy = busy,
                        back = ::back,add = { editingCustomer = null; customerReturn = "picker"; screen = "customer" },
                        select = { id ->
                            saleCustomer = id
                            screen = when(pickerPurpose) { "payment" -> "payment"; "confirm" -> "confirmation"; else -> "products" }
                        })
                    "customer" -> CustomerEditor(customers.firstOrNull { it.id == editingCustomer },busy,::back) { c ->
                        vm.saveCustomer(c) { ok -> if(ok) {
                            if(customerReturn == "picker") {
                                saleCustomer = c.id
                                screen = if(pickerPurpose == "confirm") "confirmation" else if(pickerPurpose == "payment") "payment" else "products"
                            } else { customerId = c.id; screen = "account" }
                        }; message(if(ok) "Cliente guardado" else "No se pudo guardar el cliente") }
                    }
                    "payment" -> {
                        val oldPayment = ledger.payments.find { it.id == editPaymentId }
                        val balance = (balances[saleCustomer] ?: 0L) + (oldPayment?.cents ?: 0L)
                        val amount = Money.parse(paymentAmount)
                        var paymentVoiceStarted by rememberSaveable { mutableStateOf(false) }
                        val (paymentVoice,startPaymentVoice) = rememberVoiceSession(autoStart = autoDictate && !paymentVoiceStarted) { spoken ->
                            val parsed = Money.parse(spoken) ?: BatchParser.parse("cobro " + spoken).mapNotNull { it.cents }.singleOrNull()
                            if(parsed != null) paymentAmount = Money.edit(parsed) else message("No se reconoció el monto. Ingresalo manualmente.")
                        }
                        LaunchedEffect(Unit) { paymentVoiceStarted = true }
                        CommercialPage(if(oldPayment != null) "Editar cobro" else "Registrar cobro",::back) {
                            VoiceControls(paymentVoice,startPaymentVoice,!busy,"Dictar monto",compact = true)
                            BalancePanel(selectedSaleCustomer?.name ?: "Cliente",balance) { Text("Deuda actual",style = MaterialTheme.typography.bodyMedium) }
                            MoneyField(paymentAmount,{ paymentAmount = it },"Monto recibido",busy)
                            MotionOutlinedButton(onClick = { paymentAmount = Money.edit(balance) },enabled = balance > 0 && !busy,modifier = Modifier.fillMaxWidth()) { Text("Pagar toda la deuda") }
                            PaymentMethods(method,{ method = it },busy)
                            BalancePanel("Saldo restante",(balance-(amount ?: 0)).coerceAtLeast(0)) {
                                if(amount != null && amount > balance) Text("El importe supera la deuda.",color = colors.error)
                                MotionButton(onClick = {
                                    val id = saleCustomer ?: return@MotionButton
                                    val p = CommercialPayment(customerId = id,timestamp = System.currentTimeMillis(),cents = amount ?: return@MotionButton,method = method)
                                    vm.savePayment(if(oldPayment == null) p else p.copy(id = oldPayment.id,timestamp = oldPayment.timestamp)) { ok -> if(ok) finish(); message(if(ok) "Cobro guardado" else "No se pudo guardar. Revisá el monto y la deuda.") }
                                },enabled = !busy && !paymentVoice.active && !paymentVoice.finishing && amount != null && amount in 1L..balance && saleCustomer != null,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if(oldPayment != null) "Guardar cambios" else "Confirmar pago") }
                            }
                        }
                    }
                    "account" -> if(customer != null) {
                        val c = customer
                        val balance = balances[c.id] ?: 0L
                        val sales = remember(ledger,c.id) { ledger.sales.filter { it.customerId == c.id } }
                        val payments = remember(ledger,c.id) { ledger.payments.filter { it.customerId == c.id } }
                        val movements = remember(sales,payments) { movements(sales,payments) }
                        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),contentPadding = PaddingValues(vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item { MotionTextButton(::back) { Text("‹ Clientes") } }
                            item {
                                Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(c.name,style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
                                        if(c.phone.isNotBlank()) Text(c.phone)
                                        if(c.notes.isNotBlank()) Text(c.notes,style = MaterialTheme.typography.bodyMedium)
                                        if(c.archived) Text("Archivado")
                                        MotionTextButton(onClick = { editingCustomer = c.id; customerReturn = "account"; screen = "customer" },enabled = !busy) { Text("Editar cliente") }
                                    }
                                }
                            }
                            item { BalancePanel("Saldo pendiente",balance) {
                                AmountLine("Total comprado",sales.sumOf { it.total })
                                AmountLine("Total pagado",sales.sumOf { it.received }+payments.sumOf { it.cents })
                            } }
                            if(!c.archived) item { CommercialAction("Registrar fiado",{ startSale("fiado",c.id) },busy) }
                            if(balance > 0) item { CommercialAction("Registrar cobro",{ startPayment(c.id) },busy,secondary = true) }
                            item {
                                MotionOutlinedButton(onClick = {
                                    val statement = buildString {
                                        append("Cuenta corriente — "+c.name+"\n\n")
                                        movements.asReversed().forEach { movement ->
                                            append(commercialDate(movement.timestamp)+" · ")
                                            if(movement.sale != null) append("Compra "+Money.format(movement.sale.total)+" · Cobrado "+Money.format(movement.sale.received)+"\n")
                                            else append("Pago "+Money.format(movement.payment!!.cents)+"\n")
                                        }
                                        append("\nSaldo pendiente: "+Money.format(balance))
                                    }
                                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,statement),"Compartir cuenta"))
                                },modifier = Modifier.fillMaxWidth()) { Text("Compartir cuenta") }
                            }
                            item { SectionLabel("Movimientos") }
                            commercialMovementItems(movements,emptyMap(),::editMovement)
                        }
                    } else Box(Modifier.fillMaxSize(),contentAlignment = Alignment.Center) { Text("Cliente no encontrado") }
                    "backup" -> CommercialPage("Respaldo comercial",::back) {
                        Text("Las copias comerciales contienen clientes, ventas y cobros. No incluyen gastos personales.")
                        Text("Guardá una copia después de registrar movimientos importantes. Los archivos no están cifrados.")
                        CommercialAction("Guardar copia",{ export.launch("cuenta-facil-comercio-"+LocalDate.now()+".json") },busy || !ready)
                        CommercialAction("Restaurar copia",{ restore.launch(arrayOf("application/json","text/plain","*/*")) },busy,secondary = true)
                        if(error.isNotBlank()) Text(error,color = colors.error)
                    }
                    else -> when(tab) {
                        "Clientes" -> CustomerDirectory(customers,balances,busy = busy,back = { tab = "Inicio" },add = { editingCustomer = null; customerReturn = ""; screen = "customer" },select = ::openAccount)
                        "Movimientos" -> {
                            val all = remember(ledger) { movements(ledger.sales,ledger.payments) }
                            val names = remember(customers) { customers.associate { it.id to it.name } }
                            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),contentPadding = PaddingValues(vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { SectionLabel("Movimientos") }
                                if(all.isEmpty()) item { Text("Todavía no hay movimientos.") }
                                commercialMovementItems(all,names,::editMovement)
                            }
                        }
                        "Resumen" -> CommercialSummary(ledger) { tab = "Inicio" }
                        else -> {
                            val today = LocalDate.now()
                            val dailySales = remember(ledger,today) { ledger.sales.filter { localDay(it.timestamp) == today } }
                            val dailyPayments = remember(ledger,today) { ledger.payments.filter { localDay(it.timestamp) == today } }
                            val debtors = remember(customers,balances) { customers.filter { (balances[it.id] ?: 0L) > 0 }.sortedByDescending { balances[it.id] ?: 0L } }
                            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),contentPadding = PaddingValues(vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                item {
                                    Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                                        Column(Modifier.padding(12.dp)) {

                                            Text("Mi comercio",style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
                                            MotionTextButton(onClick = { screen = "backup" },enabled = !busy) { AppGlyph("backup"); Spacer(Modifier.width(6.dp)); Text("Respaldo") }
                                        }
                                    }
                                }
                                item { BalancePanel("Total por cobrar",ledger.outstanding) {
                                    Text(debtors.size.toString()+" clientes con deuda",style = MaterialTheme.typography.bodyMedium)
                                    AmountLine("Cobrado hoy",dailySales.sumOf { it.received }+dailyPayments.sumOf { it.cents })
                                    AmountLine("Fiado hoy",dailySales.sumOf { it.credit },debtColor())
                                } }



                                item {
                                    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                                        Text("Clientes con deuda",modifier = Modifier.weight(1f),fontWeight = FontWeight.Bold,style = MaterialTheme.typography.titleMedium)
                                        MotionTextButton(onClick = { tab = "Clientes" }) { Text("Ver todos") }
                                    }
                                }
                                item { CommercialAction("+ Agregar un cliente nuevo",{ editingCustomer = null; customerReturn = ""; screen = "customer" },busy) }
                                if(debtors.isEmpty()) item { Text("No hay clientes con deuda.") }
                                items(debtors.take(10),key = { it.id },contentType = { "customer" }) { c -> CustomerCard(c,balances[c.id] ?: 0L) { openAccount(c.id) } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun debtColor(): Color = if(isSystemInDarkTheme()) Color(0xFFEAC49B) else Color(0xFF825020)

@Composable
private fun CommercialPage(title: String,back: ()->Unit,content: @Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MotionTextButton(back) { Text("‹ Volver") }
        SectionLabel(title)
        content()
    }
}
@Composable private fun SectionLabel(title: String) {
    Surface(Modifier.fillMaxWidth(),shape = RoundedCornerShape(10.dp),color = MaterialTheme.colorScheme.surfaceContainer) {
        Text(title,modifier = Modifier.padding(12.dp),style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
    }
}
@Composable private fun BalancePanel(label: String,cents: Long,content: @Composable ColumnScope.()->Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(),shape = RoundedCornerShape(18.dp),colors = CardDefaults.cardColors(containerColor = colors.primaryContainer,contentColor = colors.onPrimaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label,Modifier.fillMaxWidth(),textAlign = TextAlign.Center,style = MaterialTheme.typography.bodyMedium)
            Text(Money.format(cents),Modifier.fillMaxWidth(),textAlign = TextAlign.Center,style = if(LocalDensity.current.fontScale >= 1.3f) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,fontWeight = FontWeight.Bold)
            HorizontalDivider(color = colors.onPrimaryContainer.copy(alpha = 0.22f))
            content()
        }
    }
}
@Composable private fun AmountLine(label: String,cents: Long,color: Color = LocalContentColor.current) {
    Column(Modifier.fillMaxWidth()) {
        Text(label,style = MaterialTheme.typography.bodySmall)
        Text(Money.format(cents),fontWeight = FontWeight.SemiBold,color = color,style = MaterialTheme.typography.bodyLarge)
    }
}
@Composable private fun CommercialAction(label: String,action: ()->Unit,busy: Boolean,secondary: Boolean = false,amber: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    if(amber) OutlinedButton(onClick = action,enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),shape = RoundedCornerShape(12.dp),border = BorderStroke(1.dp,debtColor()),colors = ButtonDefaults.outlinedButtonColors(contentColor = debtColor())) { Text(label,textAlign = TextAlign.Center,style = MaterialTheme.typography.titleMedium) }
    else Button(onClick = action,enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),shape = RoundedCornerShape(12.dp),
        colors = if(secondary) ButtonDefaults.buttonColors(containerColor = colors.secondaryContainer,contentColor = colors.onSecondaryContainer) else ButtonDefaults.buttonColors()) {
        Text(label,textAlign = TextAlign.Center,style = MaterialTheme.typography.titleMedium)
    }
}
@Composable private fun MoneyField(value: String,change: (String)->Unit,label: String,busy: Boolean) {
    val focus = LocalFocusManager.current
    OutlinedTextField(value,{ change(it.take(24)) },modifier = Modifier.fillMaxWidth(),label = { Text(label) },enabled = !busy,singleLine = true,keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal,imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
}
@Composable private fun PaymentMethods(method: String,change: (String)->Unit,busy: Boolean) {
    Text("Forma de pago",fontWeight = FontWeight.Medium)
    paymentMethods.forEach { value ->
        Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { change(value) }.heightIn(min = 48.dp),verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = method == value,onClick = null,enabled = !busy,modifier = Modifier.padding(horizontal = 12.dp))
            Text(value)
        }
    }
}

@Composable private fun CustomerCard(c: Customer,balance: Long,select: ()->Unit) {
    val colors = MaterialTheme.colorScheme
    Card(onClick = select,modifier = Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Row(Modifier.padding(14.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(c.name,style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.SemiBold)
                Text(if(c.archived) "Archivado" else if(balance > 0) Money.format(balance) else "Al día",color = if(balance > 0) debtColor() else colors.primary,fontWeight = FontWeight.Medium)
            }
            AppGlyph("right",tint = colors.primary)
        }
    }
}
@Composable private fun CustomerDirectory(customers: List<Customer>,balances: Map<String,Long>,onlyDebt: Boolean = false,pick: Boolean = false,busy: Boolean,back: ()->Unit,add: ()->Unit,select: (String)->Unit) {
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Todos") }
    val matches = remember(customers,balances,query,filter,onlyDebt,pick) {
        customers.filter { c -> c.name.contains(query.trim(),true) && (!pick || !c.archived) && (!onlyDebt || (balances[c.id] ?: 0L) > 0) &&
            (onlyDebt || when(filter) { "Con deuda" -> !c.archived && (balances[c.id] ?: 0L)>0; "Al día" -> !c.archived && (balances[c.id] ?: 0L)==0L; "Archivados" -> c.archived; else -> !c.archived }) }
    }
    LazyColumn(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),contentPadding = PaddingValues(vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { MotionTextButton(back,enabled = !busy) { Text("‹ Volver") } }
        item { SectionLabel(if(pick) "Elegir cliente" else "Clientes") }
        if(!onlyDebt) item { CommercialAction("+ Nuevo cliente",add,busy) }
        item { OutlinedTextField(query,{ query = it },modifier = Modifier.fillMaxWidth(),label = { Text("Buscar cliente") },singleLine = true,keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { focus.clearFocus() })) }
        if(!onlyDebt && !pick) item {
            var open by remember { mutableStateOf(false) }
            Box {
                MotionOutlinedButton(onClick = { open = true },modifier = Modifier.fillMaxWidth()) { Text(filter); Spacer(Modifier.width(8.dp)); AppGlyph("down") }
                DropdownMenu(expanded = open,onDismissRequest = { open = false }) {
                    listOf("Todos","Con deuda","Al día","Archivados").forEach { value -> DropdownMenuItem(text = { Text(value) },onClick = { filter = value; open = false }) }
                }
            }
        }
        if(matches.isEmpty()) item { Text(if(onlyDebt) "No hay clientes con deuda." else "No se encontraron clientes.") }
        items(matches,key = { it.id },contentType = { "customer" }) { c -> CustomerCard(c,balances[c.id] ?: 0L) { if(!busy) select(c.id) } }
    }
}
@Composable private fun CustomerEditor(original: Customer?,busy: Boolean,back: ()->Unit,save: (Customer)->Unit) {
    val focus = LocalFocusManager.current
    var name by rememberSaveable { mutableStateOf(original?.name ?: "") }
    var phone by rememberSaveable { mutableStateOf(original?.phone ?: "") }
    var notes by rememberSaveable { mutableStateOf(original?.notes ?: "") }
    var archived by rememberSaveable { mutableStateOf(original?.archived ?: false) }
    CommercialPage(if(original == null) "Nuevo cliente" else "Editar cliente",back) {
        OutlinedTextField(name,{ name = it.take(120) },label = { Text("Nombre") },modifier = Modifier.fillMaxWidth(),enabled = !busy,singleLine = true,keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
        OutlinedTextField(phone,{ phone = it.take(80) },label = { Text("Teléfono (opcional)") },modifier = Modifier.fillMaxWidth(),enabled = !busy,singleLine = true,keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone,imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
        OutlinedTextField(notes,{ notes = it.take(1000) },label = { Text("Notas (opcional)") },modifier = Modifier.fillMaxWidth(),enabled = !busy,singleLine = true,keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
        if(original != null) Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = archived,onCheckedChange = { archived = it },enabled = !busy); Text("Archivar cliente (sin deuda)") }
        MotionButton(onClick = { save((original ?: Customer(name = name.trim())).copy(name = name.trim(),phone = phone.trim(),notes = notes.trim(),archived = archived)) },
            enabled = !busy && name.isNotBlank(),modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Guardar cliente") }
    }
}
private data class Movement(val id: String,val timestamp: Long,val sale: CommercialSale? = null,val payment: CommercialPayment? = null)
private fun movements(sales: List<CommercialSale>,payments: List<CommercialPayment>) =
    (sales.map { Movement(it.id,it.timestamp,sale = it) }+payments.map { Movement(it.id,it.timestamp,payment = it) }).sortedByDescending { it.timestamp }

private fun androidx.compose.foundation.lazy.LazyListScope.commercialMovementItems(rows: List<Movement>,names: Map<String,String>,edit: (Movement)->Unit) {
    for((day,entries) in rows.groupBy { localDay(it.timestamp) }) {
        item(key = "date-"+day,contentType = "date") { Text(day.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),fontWeight = FontWeight.SemiBold) }
        for(entry in entries) {
            item(key = entry.id,contentType = "movement") { MovementCard(entry,names,edit) }
        }
    }
}
@Composable private fun MovementCard(m: Movement,names: Map<String,String>,edit: (Movement)->Unit) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    val s = m.sale
    val p = m.payment
    Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.padding(12.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if(s != null) {
                Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 48.dp),verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if(s.credit == 0L) "Venta pagada" else if(s.received == 0L) "Compra fiada" else "Venta con pago parcial",fontWeight = FontWeight.Bold)
                        Text(Money.format(s.total),style = MaterialTheme.typography.titleLarge,color = if(s.credit > 0) debtColor() else colors.primary)
                    }
                    Text(if(open) "Ocultar productos" else "Ver productos",color = colors.primary)
                }
                s.customerId?.let { names[it] }?.let { Text(it) }
                Text(commercialDate(s.timestamp),style = MaterialTheme.typography.bodySmall)
                if(s.credit > 0 && s.received > 0) Text("Saldo fiado: "+Money.format(s.credit),color = debtColor())
                if(s.received > 0) Text("Cobrado: "+Money.format(s.received)+" · "+s.method)
                if(open) s.products.forEach { product -> HorizontalDivider(); Column(Modifier.fillMaxWidth().clickable { edit(m) }.padding(vertical = 8.dp)) { Text(product.description); Text(Money.format(product.cents),fontWeight = FontWeight.Medium) } }
                MotionOutlinedButton(onClick = { edit(m) },modifier = Modifier.fillMaxWidth()) { Text("Editar venta y productos") }
            } else if(p != null) {
                Text("Pago recibido",fontWeight = FontWeight.Bold,color = colors.primary)
                names[p.customerId]?.let { Text(it) }
                Text(Money.format(p.cents),style = MaterialTheme.typography.titleLarge,color = colors.primary)
                Text(p.method+" · "+commercialDate(p.timestamp),style = MaterialTheme.typography.bodySmall)
                MotionOutlinedButton(onClick = { edit(m) },modifier = Modifier.fillMaxWidth()) { Text("Editar cobro") }
            }
        }
    }
}
@Composable private fun CommercialSummary(ledger: CommercialLedger,back: ()->Unit) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.now().plusMonths(offset.toLong())
    val sales = remember(ledger,month) { ledger.sales.filter { YearMonth.from(localDay(it.timestamp)) == month } }
    val payments = remember(ledger,month) { ledger.payments.filter { YearMonth.from(localDay(it.timestamp)) == month } }
    CommercialPage("Resumen comercial",back) {
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            MotionTextButton(onClick = { offset-- }) { Text("‹") }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy",Locale.forLanguageTag("es-AR"))),modifier = Modifier.weight(1f),textAlign = TextAlign.Center)
            MotionTextButton(onClick = { offset++ }) { Text("›") }
        }
        BalancePanel("Total cobrado",sales.sumOf { it.received }+payments.sumOf { it.cents }) {
            AmountLine("Ventas del mes",sales.sumOf { it.total })
            AmountLine("Fiado del mes",sales.sumOf { it.credit },debtColor())
            AmountLine("Cobros de deudas",payments.sumOf { it.cents })
        }
        BalancePanel("Por cobrar acumulado",ledger.outstanding) {
            Text(ledger.customers.count { ledger.balance(it.id)>0 }.toString()+" clientes con deuda")
        }
    }
}
