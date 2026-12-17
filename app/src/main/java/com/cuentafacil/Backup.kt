package com.cuentafacil

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

internal data class BackupPreview(val expenses: List<Expense>, val createdAt: Long)
internal object BackupCodec {
    const val MAX_BYTES = 16 * 1024 * 1024
    fun encode(rows: List<Expense>): ByteArray {
        val array = JSONArray()
        rows.forEach { e -> array.put(JSONObject().put("id",e.id).put("description",e.description).put("cents",e.cents).put("category",e.category).put("timestamp",e.timestamp).put("paid",e.paid).put("batchId",e.batchId ?: JSONObject.NULL)) }
        return JSONObject().put("format","cuenta-facil").put("version",2).put("createdAt",System.currentTimeMillis()).put("expenses",array).toString(2).toByteArray(Charsets.UTF_8).also { require(it.size <= MAX_BYTES) }
    }
    fun decode(bytes: ByteArray): BackupPreview {
        require(bytes.size <= MAX_BYTES)
        val root = JSONObject(bytes.toString(Charsets.UTF_8))
        require(root.getString("format") == "cuenta-facil" && root.getInt("version") in 1..2)
        val array = root.getJSONArray("expenses")
        require(array.length() <= 100000)
        val ids = HashSet<Long>()
        fun integer(o: JSONObject, key: String): Long {
            val n = o.get(key)
            require(n is Int || n is Long)
            return (n as Number).toLong()
        }
        val rows = (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val id = integer(o,"id")
            val description = o.get("description") as? String ?: error("description")
            val category = o.get("category") as? String ?: error("category")
            val cents = integer(o,"cents")
            val timestamp = integer(o,"timestamp")
            val paid = o.get("paid") as? Boolean ?: error("paid")
            require(id > 0 && ids.add(id) && description.isNotBlank() && description.length <= 120 && category in setOf("Comida","Transporte","Salud","Servicios","Hogar","Otros") && cents in 1..999999999999L && timestamp in 0..253402300799999L)
            val batchId = if(root.getInt("version") == 1 || o.isNull("batchId")) null else {
                val value = o.get("batchId") as? String ?: error("batchId")
                require(UUID.fromString(value).toString() == value)
                value
            }
            Expense(id,description,cents,category,timestamp,paid,batchId)
        }
        return BackupPreview(rows,integer(root,"createdAt"))
    }
}
internal class BackupStorage(private val context: Context) {
    private val resolver = context.contentResolver
    private val prefs = context.getSharedPreferences("backup_settings", Context.MODE_PRIVATE)
    val folder: Uri? get() = prefs.getString("folder",null)?.let(Uri::parse)
    val automatic: Boolean get() = prefs.getBoolean("automatic",false)
    val lastSuccess: Long get() = prefs.getLong("lastSuccess",0)
    val failure: Boolean get() = prefs.getBoolean("failure",false)
    fun configure(uri: Uri) {
        resolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        check(prefs.edit().putString("folder",uri.toString()).putBoolean("automatic",true).putBoolean("failure",false).putLong("lastSuccess",0).commit())
    }
    fun setAutomatic(enabled: Boolean) { check(!enabled || folder != null); prefs.edit().putBoolean("automatic",enabled).apply() }
    fun record(ok: Boolean) { prefs.edit().putBoolean("failure",!ok).apply { if(ok) putLong("lastSuccess",System.currentTimeMillis()) }.apply() }
    fun read(uri: Uri): BackupPreview {
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if(n < 0) break
                require(out.size() + n <= BackupCodec.MAX_BYTES)
                out.write(buf,0,n)
            }
            out.toByteArray()
        } ?: error("No se pudo abrir el archivo")
        return BackupCodec.decode(bytes)
    }
    // Read-only discovery: never create, overwrite or prune a backup while looking for recovery data.
    fun discover(tree: Uri): List<BackupPreview> {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val candidates = mutableListOf<BackupPreview>()
        fun scan(id: String, depth: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,id)
            val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
            resolver.query(children,columns,null,null,null)?.use { cursor ->
                while(cursor.moveToNext()) {
                    val child = cursor.getString(0)
                    val name = cursor.getString(1).orEmpty()
                    val mime = cursor.getString(2)
                    if(mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if(depth == 0 && name.replace("é","e").equals("Cuenta Facil",ignoreCase = true)) scan(child,1)
                    } else if(name.endsWith(".json",ignoreCase = true) && (name.startsWith("cuenta-facil",ignoreCase = true) || name.startsWith("respaldo",ignoreCase = true))) {
                        runCatching { read(DocumentsContract.buildDocumentUriUsingTree(tree,child)) }.getOrNull()?.let { candidates.add(it) }
                    }
                }
            } ?: error("No se pudo leer la carpeta")
        }
        scan(rootId,0)
        return candidates.sortedWith(compareByDescending<BackupPreview> { it.expenses.isNotEmpty() }.thenByDescending { it.createdAt })
    }
    fun write(uri: Uri, rows: List<Expense>) {
        val bytes = BackupCodec.encode(rows)
        resolver.openOutputStream(uri,"wt")?.use { it.write(bytes); it.flush() } ?: error("No se pudo escribir")
        check(read(uri).expenses == rows) { "No se pudo verificar la copia" }
    }
    private val autoName = Regex("^cuenta-facil-auto-\\d{4}-\\d{2}-\\d{2}_\\d{6}_\\d{3}-[a-f0-9]{8}\\.json$")
    fun snapshot(rows: List<Expense>, protected: Boolean = false) {
        val tree = folder ?: error("Seleccioná una carpeta")
        val root = DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss_SSS"))
        val prefix = if (protected) "cuenta-facil-antes-de-restaurar-" else "cuenta-facil-auto-"
        val name = prefix + stamp + "-" + UUID.randomUUID().toString().take(8) + ".json"
        val doc = DocumentsContract.createDocument(resolver,root,"application/json",name) ?: error("No se pudo crear la copia")
        try { write(doc,rows) } catch (e: Exception) { runCatching { DocumentsContract.deleteDocument(resolver,doc) }; throw e }
        if (!protected) runCatching { prune(tree) }
    }
    private fun prune(tree: Uri) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
        val id = DocumentsContract.Document.COLUMN_DOCUMENT_ID
        val name = DocumentsContract.Document.COLUMN_DISPLAY_NAME
        val docs = mutableListOf<Pair<String,String>>()
        resolver.query(children,arrayOf(id,name),null,null,null)?.use { cursor ->
            while(cursor.moveToNext()) {
                val n = cursor.getString(1) ?: continue
                if(autoName.matches(n)) docs.add(n to cursor.getString(0))
            }
        }
        val sorted = docs.sortedByDescending { it.first }
        // Keep seven latest snapshots plus one snapshot from each of seven latest backup dates.
        val keep = (sorted.take(7) + sorted.distinctBy { it.first.substring(18,28) }.take(7)).map { it.second }.toSet()
        sorted.filterNot { it.second in keep }.forEach { (_,docId) ->
            runCatching { DocumentsContract.deleteDocument(resolver,DocumentsContract.buildDocumentUriUsingTree(tree,docId)) }
        }
    }
}
