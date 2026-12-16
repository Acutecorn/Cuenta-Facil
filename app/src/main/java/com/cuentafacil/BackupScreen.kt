package com.cuentafacil

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupScreen(modifier: Modifier, vm: ExpenseViewModel, state: BackupState, busy: Boolean, count: Int, back: () -> Unit, message: (String) -> Unit) {
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var found by remember { mutableStateOf<List<BackupPreview>?>(null) }
    var showAll by remember { mutableStateOf(false) }
    var driveHelp by remember { mutableStateOf(false) }
    val initialDocuments = android.net.Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADocuments")
    fun discovered(items: List<BackupPreview>?) {
        if(items == null) message("No se pudo leer la carpeta.")
        else if(items.isEmpty()) message("No se encontraron copias válidas. Probá otra carpeta.")
        else { found = items; showAll = false }
    }
    val scanFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if(uri != null) vm.discoverBackups(uri, ::discovered)
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.configureBackup(uri) { ok, copies -> if(!ok) message("No se pudo acceder a la carpeta") else if(copies.any { it.expenses.isNotEmpty() }) discovered(copies) else message("Carpeta seleccionada. La copia automática se hará al guardar gastos.") }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri) { ok -> message(if(ok) "Copia guardada y verificada" else "No se pudo guardar la copia") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.inspectBackup(uri) { p -> if (p == null) message("El archivo no es una copia válida de Cuenta Fácil") else preview = p }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MotionTextButton(onClick = back, enabled = !busy) { Text("‹ Volver",fontSize = 18.sp) }
        Text("Copias de seguridad",style = MaterialTheme.typography.headlineMedium,fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if(state.failed) "No se pudo actualizar la copia" else if(state.lastSuccess > 0) "Última copia verificada" else "Sin copia automática verificada",fontWeight = FontWeight.Bold,color = if(state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                if(state.lastSuccess > 0) Text(DateFormat.getDateTimeInstance().format(Date(state.lastSuccess)))
                Text("Elegí una carpeta en Documentos, fuera de los datos de la aplicación. Las copias permanecen al desinstalar.")
            }
        }
        MotionButton(onClick = { folder.launch(initialDocuments) },enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if(state.configured) "Cambiar carpeta" else "Elegir carpeta",fontSize = 17.sp,textAlign = TextAlign.Center) }
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Copia automática",fontSize = 18.sp); Text("Después de cada cambio",style = MaterialTheme.typography.bodySmall) }
            Switch(checked = state.automatic,onCheckedChange = { vm.toggleBackup(it) { ok -> if(!ok) message("No se pudo cambiar la opción") } },enabled = state.configured && !busy)
        }
        MotionOutlinedButton(onClick = { export.launch("cuenta-facil-"+java.time.LocalDate.now()+".json") },enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Guardar copia",fontSize = 17.sp,textAlign = TextAlign.Center) }
        MotionButton(onClick = { if(state.configured) vm.discoverBackups(null, ::discovered) else scanFolder.launch(initialDocuments) },enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Buscar copias",fontSize = 17.sp,textAlign = TextAlign.Center) }
        MotionTextButton(onClick = { scanFolder.launch(initialDocuments) },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("Buscar en otra carpeta",textAlign = TextAlign.Center) }
        MotionTextButton(onClick = { restore.launch(arrayOf("application/json","text/plain","application/octet-stream","*/*")) },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("Elegir archivo manualmente",textAlign = TextAlign.Center) }
        HorizontalDivider()
        Text("Google Drive",style = MaterialTheme.typography.titleLarge)
        Text("Guardá una copia adicional en Drive. No es una sincronización automática.")
        MotionOutlinedButton(onClick = { driveHelp = true },enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Guardar en Drive",fontSize = 17.sp,textAlign = TextAlign.Center) }
        MotionTextButton(onClick = { restore.launch(arrayOf("application/json","text/plain","application/octet-stream","*/*")) },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("Recuperar desde Drive",textAlign = TextAlign.Center) }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text("Se conservan las últimas 7 copias automáticas y una por cada uno de los últimos 7 días con respaldo. Las copias manuales no se eliminan automáticamente.")
        Text("Los archivos contienen datos privados sin cifrar. Guardalos en un lugar seguro y copiá uno a otro dispositivo si querés protegerte de la pérdida del teléfono.")
    }
    if(driveHelp) AlertDialog(onDismissRequest = { driveHelp = false },title = { Text("Guardar en Google Drive") },text = { Text("En el selector de archivos, abrí el menú lateral, elegí Drive y tocá Guardar. Si Drive no aparece, podés guardar en Documentos y subir el archivo desde la aplicación Google Drive.") },confirmButton = { MotionTextButton(onClick = { driveHelp = false; export.launch("cuenta-facil-"+java.time.LocalDate.now()+".json") }) { Text("Continuar") } },dismissButton = { MotionTextButton(onClick = { driveHelp = false }) { Text("Cancelar") } })
    found?.let { copies ->
        AlertDialog(onDismissRequest = { found = null },title = { Text("Copia encontrada") },text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for(p in if(showAll) copies else copies.take(1)) {
                    MotionOutlinedButton(onClick = { found = null; preview = p },modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(DateFormat.getDateTimeInstance().format(Date(p.createdAt)),fontWeight = FontWeight.Bold)
                            Text(if(p.expenses.isEmpty()) "Copia vacía · Sin gastos" else "${p.expenses.size} gastos · Pendiente: ${Money.format(p.expenses.filterNot { it.paid }.sumOf { it.cents })}")
                            if(p.expenses.isNotEmpty()) Text("Total registrado: ${Money.format(p.expenses.sumOf { it.cents })}")
                        }
                    }
                }
                if(!showAll && copies.size > 1) MotionTextButton(onClick = { showAll = true }) { Text("Ver otras copias (${copies.size-1})") }
            }
        },confirmButton = { MotionTextButton(onClick = { val p = copies.first(); found = null; preview = p }) { Text("Recuperar") } },dismissButton = { MotionTextButton(onClick = { found = null }) { Text("Cancelar") } })
    }
    preview?.let { p ->
        AlertDialog(onDismissRequest = { if(!busy) preview = null },title = { Text("¿Restaurar copia?") },text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(DateFormat.getDateTimeInstance().format(Date(p.createdAt)))
                Text(if(p.expenses.isEmpty()) "Esta copia está vacía. No contiene gastos." else "La copia contiene ${p.expenses.size} gastos.")
                if(p.expenses.isEmpty() && count > 0) Text("Restaurarla eliminará todos los gastos actuales.",color = MaterialTheme.colorScheme.error)
                Text("Pendiente: ${Money.format(p.expenses.filterNot { it.paid }.sumOf { it.cents })}")
                Text("Pagado: ${Money.format(p.expenses.filter { it.paid }.sumOf { it.cents })}")
                Text("Esto reemplaza los datos actuales. No se combinan las listas.")
                if(count > 0 && !state.configured) Text("Primero elegí una carpeta de respaldo para proteger tus datos actuales.",color = MaterialTheme.colorScheme.error)
            }
        },confirmButton = {
            MotionTextButton(enabled = !busy && (count == 0 || state.configured),onClick = {
                preview = null
                vm.importBackup(p) { ok -> message(if(ok) "Datos restaurados" else "No se pudo restaurar. Los datos no se reemplazaron.") }
            }) { Text("Restaurar") }
        },dismissButton = { MotionTextButton(onClick = { preview = null },enabled = !busy) { Text("Cancelar") } })
    }
}
