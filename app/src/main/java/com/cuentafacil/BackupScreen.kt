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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupScreen(modifier: Modifier, vm: ExpenseViewModel, state: BackupState, busy: Boolean, count: Int, back: () -> Unit, message: (String) -> Unit) {
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.configureBackup(uri) { ok -> message(if(ok) "Carpeta seleccionada. Revisá el estado de la copia." else "No se pudo acceder a la carpeta") }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri) { ok -> message(if(ok) "Copia guardada y verificada" else "No se pudo guardar la copia") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.inspectBackup(uri) { p -> if (p == null) message("El archivo no es una copia válida de Cuenta Fácil") else preview = p }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = back, enabled = !busy) { Text("‹ Volver",fontSize = 18.sp) }
        Text("Copias de seguridad",style = MaterialTheme.typography.headlineMedium,fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if(state.failed) "No se pudo actualizar la copia" else if(state.lastSuccess > 0) "Última copia verificada" else "Sin copia automática verificada",fontWeight = FontWeight.Bold,color = if(state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                if(state.lastSuccess > 0) Text(DateFormat.getDateTimeInstance().format(Date(state.lastSuccess)))
                Text("Elegí una carpeta en Documentos, fuera de los datos de la aplicación. Las copias permanecen al desinstalar.")
            }
        }
        Button(onClick = { folder.launch(null) },enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if(state.configured) "Cambiar carpeta de respaldo" else "Elegir carpeta de respaldo",fontSize = 18.sp) }
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Copia automática",fontSize = 18.sp); Text("Después de cada cambio",style = MaterialTheme.typography.bodySmall) }
            Switch(checked = state.automatic,onCheckedChange = { vm.toggleBackup(it) { ok -> if(!ok) message("No se pudo cambiar la opción") } },enabled = state.configured && !busy)
        }
        OutlinedButton(onClick = { export.launch("cuenta-facil-"+java.time.LocalDate.now()+".json") },enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Crear copia de seguridad",fontSize = 18.sp) }
        OutlinedButton(onClick = { restore.launch(arrayOf("application/json","text/plain","application/octet-stream","*/*")) },enabled = !busy,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Restaurar datos",fontSize = 18.sp) }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text("Se conservan las últimas 7 copias automáticas y una por cada uno de los últimos 7 días con respaldo. Las copias manuales no se eliminan automáticamente.")
        Text("Los archivos contienen datos privados sin cifrar. Guardalos en un lugar seguro y copiá uno a otro dispositivo si querés protegerte de la pérdida del teléfono.")
    }
    preview?.let { p ->
        AlertDialog(onDismissRequest = { if(!busy) preview = null },title = { Text("¿Restaurar copia?") },text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("La copia contiene ${p.expenses.size} gastos.")
                Text("Pendiente: ${Money.format(p.expenses.filterNot { it.paid }.sumOf { it.cents })}")
                Text("Pagado: ${Money.format(p.expenses.filter { it.paid }.sumOf { it.cents })}")
                Text("Esto reemplaza los datos actuales. No se combinan las listas.")
                if(count > 0 && !state.configured) Text("Primero elegí una carpeta de respaldo para proteger tus datos actuales.",color = MaterialTheme.colorScheme.error)
            }
        },confirmButton = {
            TextButton(enabled = !busy && (count == 0 || state.configured),onClick = {
                preview = null
                vm.importBackup(p) { ok -> message(if(ok) "Datos restaurados" else "No se pudo restaurar. Los datos no se reemplazaron.") }
            }) { Text("Restaurar") }
        },dismissButton = { TextButton(onClick = { preview = null },enabled = !busy) { Text("Cancelar") } })
    }
}
