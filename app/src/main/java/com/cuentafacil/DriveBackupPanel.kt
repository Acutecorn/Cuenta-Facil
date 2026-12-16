package com.cuentafacil

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DriveBackupPanel(busy: Boolean, message: (String)->Unit, onFound: (List<BackupPreview>)->Unit) {
    val context = LocalContext.current
    val prefs = remember { DriveSettings.prefs(context) }
    val scope = rememberCoroutineScope()
    var connected by remember { mutableStateOf(DriveSettings.enabled(context)) }
    var status by remember { mutableStateOf(prefs.getString("status","Sin conectar").orEmpty()) }
    var last by remember { mutableLongStateOf(prefs.getLong("lastSuccess",0)) }
    var loading by remember { mutableStateOf(false) }
    var confirmEnable by remember { mutableStateOf(false) }
    var action by remember { mutableStateOf("connect") }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,_ ->
            connected = DriveSettings.enabled(context)
            status = prefs.getString("status","Sin conectar").orEmpty()
            last = prefs.getLong("lastSuccess",0)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun authorized(token: String) {
        scope.launch {
            try {
                val copies = withContext(Dispatchers.IO) { DriveBackup.discover(token) }
                if(action == "restore") {
                    if(copies.isEmpty()) message("No se encontraron copias en Drive.") else onFound(copies)
                } else {
                    // Never automatically upload an empty/new installation before offering existing backups.
                    if(copies.isNotEmpty()) onFound(copies)
                    confirmEnable = true
                }
            } catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(_: Exception) { message("No se pudo consultar Google Drive.") }
            finally { loading = false }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if(result.resultCode != android.app.Activity.RESULT_OK) { loading = false; message("Conexión cancelada.") }
        else try {
            val auth = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data)
            val token = auth.accessToken
            if(token != null) authorized(token) else { loading = false; message("No se obtuvo autorización.") }
        } catch(_: Exception) { loading = false; message("No se pudo conectar Google Drive.") }
    }
    fun connect(purpose: String) {
        action = purpose; loading = true
        Identity.getAuthorizationClient(context).authorize(DriveBackup.request())
            .addOnSuccessListener { auth ->
                if(auth.hasResolution()) {
                    val pending = auth.pendingIntent
                    if(pending != null) launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    else { loading = false; message("No se pudo solicitar autorización.") }
                } else {
                    val token = auth.accessToken
                    if(token != null) authorized(token) else { loading = false; message("No se obtuvo autorización.") }
                }
            }.addOnFailureListener { loading = false; message("No se pudo conectar. Revisá tu cuenta y la configuración de Google.") }
    }
    Text("Copia automática en Drive",style = MaterialTheme.typography.titleLarge)
    Text(status)
    if(last > 0) Text("Última copia: "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last)))
    Text("Las copias privadas de Cuenta Fácil no aparecen en Mis archivos. No se accede a otros documentos de tu cuenta.")
    if(!connected) Button(onClick = { connect("connect") },enabled = !busy && !loading,modifier = Modifier.fillMaxWidth()) { Text("Conectar Google Drive",textAlign = TextAlign.Center) }
    else {
        OutlinedButton(onClick = { DriveSettings.enqueue(context); message("Copia solicitada") },enabled = !busy && !loading,modifier = Modifier.fillMaxWidth()) { Text("Guardar en Drive ahora",textAlign = TextAlign.Center) }
        TextButton(onClick = { connect("connect") },enabled = !busy && !loading,modifier = Modifier.fillMaxWidth()) { Text("Volver a conectar") }
        TextButton(onClick = { DriveSettings.disconnect(context) },enabled = !busy && !loading,modifier = Modifier.fillMaxWidth()) { Text("Desactivar copia en Drive") }
    }
    OutlinedButton(onClick = { connect("restore") },enabled = !busy && !loading,modifier = Modifier.fillMaxWidth()) { Text("Buscar copias en Drive",textAlign = TextAlign.Center) }
    if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(confirmEnable) AlertDialog(onDismissRequest = { confirmEnable = false },title = { Text("Activar copia automática") },text = { Text("Se guardarán tus gastos en tu cuenta de Google. Si ya hay copias anteriores, podés recuperarlas antes de activar esta opción. Las copias existentes no se borrarán.") },confirmButton = { TextButton(onClick = {
        confirmEnable = false
        prefs.edit().putBoolean("enabled",true).putString("status","Copia pendiente").commit()
        DriveSettings.enqueue(context)
    }) { Text("Activar") } },dismissButton = { TextButton(onClick = { confirmEnable = false }) { Text("Ahora no") } })
}
