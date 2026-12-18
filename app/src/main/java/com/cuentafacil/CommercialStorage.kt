package com.cuentafacil

import android.app.Application
import android.net.Uri
import android.util.AtomicFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

internal object CommercialCodec {
    const val MAX_BYTES = 16 * 1024 * 1024
    private fun <T> array(values: List<T>,encode: (T)->JSONObject) = JSONArray().apply { values.forEach { put(encode(it)) } }
    private fun objects(array: JSONArray): List<JSONObject> {
        require(array.length() <= 100000)
        return (0 until array.length()).map { array.getJSONObject(it) }
    }
    private fun id(o: JSONObject,key: String): String = (o.get(key) as String).also { require(UUID.fromString(it).toString() == it) }
    private fun number(o: JSONObject,key: String): Long {
        val value = o.get(key)
        require(value is Int || value is Long)
        return (value as Number).toLong()
    }
    fun encode(ledger: CommercialLedger): ByteArray {
        val root = JSONObject().put("format","cuenta-facil-comercio").put("version",1)
        root.put("customers",array(ledger.customers) { c -> JSONObject().put("id",c.id).put("name",c.name).put("phone",c.phone).put("notes",c.notes).put("archived",c.archived) })
        root.put("sales",array(ledger.sales) { s -> JSONObject().put("id",s.id).put("customerId",s.customerId ?: JSONObject.NULL).put("timestamp",s.timestamp).put("received",s.received).put("method",s.method).put("products",array(s.products) { p -> JSONObject().put("description",p.description).put("cents",p.cents) }) })
        root.put("payments",array(ledger.payments) { p -> JSONObject().put("id",p.id).put("customerId",p.customerId).put("timestamp",p.timestamp).put("cents",p.cents).put("method",p.method) })
        return root.toString().toByteArray(Charsets.UTF_8).also { require(it.size <= MAX_BYTES) }
    }
    fun read(input: InputStream): CommercialLedger {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while(true) {
            val n = input.read(buffer)
            if(n < 0) break
            require(out.size() + n <= MAX_BYTES)
            out.write(buffer,0,n)
        }
        return decode(out.toByteArray())
    }
    fun decode(bytes: ByteArray): CommercialLedger {
        require(bytes.size <= MAX_BYTES)
        val root = JSONObject(bytes.toString(Charsets.UTF_8))
        require(root.getString("format") == "cuenta-facil-comercio" && root.getInt("version") == 1)
        val customers = objects(root.getJSONArray("customers")).map { c ->
            Customer(id(c,"id"),c.get("name") as String,c.get("phone") as String,c.get("notes") as String,c.get("archived") as Boolean)
        }
        require(customers.map { it.id }.toSet().size == customers.size)
        val sales = objects(root.getJSONArray("sales")).map { s ->
            CommercialSale(id(s,"id"),if(s.isNull("customerId")) null else id(s,"customerId"),number(s,"timestamp"),
                objects(s.getJSONArray("products")).map { SaleProduct(it.get("description") as String,number(it,"cents")) },
                number(s,"received"),s.get("method") as String)
        }
        val payments = objects(root.getJSONArray("payments")).map { p ->
            CommercialPayment(id(p,"id"),id(p,"customerId"),number(p,"timestamp"),number(p,"cents"),p.get("method") as String)
        }
        val customerIds = customers.mapTo(HashSet()) { it.id }
        val transactionIds = HashSet<String>()
        val balances = HashMap<String,Long>()
        customers.forEach { require(it.name.isNotBlank() && it.name.length <= 120 && it.phone.length <= 80 && it.notes.length <= 1000) }
        sales.forEach { s ->
            require(transactionIds.add(s.id) && s.timestamp >= 0 && s.method in paymentMethods)
            require(s.products.isNotEmpty() && s.products.size <= 1000 && s.products.all { it.description.isNotBlank() && it.description.length <= 120 && it.cents in 1..999999999999L })
            require(s.received in 0..s.total && (s.credit == 0L || s.customerId != null))
            s.customerId?.let { require(it in customerIds); balances[it] = Math.addExact(balances[it] ?: 0L,s.credit) }
        }
        payments.forEach { p ->
            require(transactionIds.add(p.id) && p.timestamp >= 0 && p.method in paymentMethods && p.customerId in customerIds && p.cents > 0)
            balances[p.customerId] = Math.subtractExact(balances[p.customerId] ?: 0L,p.cents)
        }
        require(balances.values.all { it >= 0 })
        require(customers.none { it.archived && (balances[it.id] ?: 0L) != 0L })
        val ledger = CommercialLedger(customers,sales,payments)
        require(ledger.revenue >= 0 && ledger.collected >= 0 && ledger.outstanding >= 0)
        return ledger
    }
}

internal class CommercialViewModel(app: Application): AndroidViewModel(app) {
    private val file = AtomicFile(File(app.filesDir,"commercial-ledger.json"))
    private val recovery = AtomicFile(File(app.filesDir,"commercial-before-restore.json"))
    private val _ledger = MutableStateFlow(CommercialLedger())
    val ledger = _ledger.asStateFlow()
    private val _busy = MutableStateFlow(true)
    val busy = _busy.asStateFlow()
    private val _ready = MutableStateFlow(false)
    val ready = _ready.asStateFlow()
    private val _error = MutableStateFlow("")
    val error = _error.asStateFlow()
    init {
        viewModelScope.launch {
            try {
                _ledger.value = withContext(Dispatchers.IO) {
                    if(file.baseFile.exists() || File(file.baseFile.path+".bak").exists()) file.openRead().use { CommercialCodec.read(it) }
                    else CommercialLedger()
                }
                _ready.value = true
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { _error.value = "No se pudo abrir la cuenta comercial. Restaurá una copia válida." }
            finally { _busy.value = false }
        }
    }
    private fun write(target: AtomicFile,ledger: CommercialLedger) {
        val bytes = CommercialCodec.encode(ledger)
        val stream = target.startWrite()
        try { stream.write(bytes); target.finishWrite(stream) }
        catch(e: Exception) { target.failWrite(stream); throw e }
    }
    private fun change(result: (Boolean)->Unit,transform: (CommercialLedger)->CommercialLedger) {
        if(_busy.value || !_ready.value) { result(false); return }
        _busy.value = true
        viewModelScope.launch {
            var ok = false
            try {
                val next = withContext(Dispatchers.IO) { transform(_ledger.value).also { write(file,it) } }
                _ledger.value = next
                ok = true
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { }
            finally { _busy.value = false }
            result(ok)
        }
    }
    fun saveCustomer(c: Customer,result: (Boolean)->Unit) = change(result) { it.saveCustomer(c) }
    fun saveSale(s: CommercialSale,result: (Boolean)->Unit) = change(result) { if(it.sales.any { old -> old.id == s.id }) it.replaceSale(s) else it.addSale(s) }
    fun savePayment(p: CommercialPayment,result: (Boolean)->Unit) = change(result) { if(it.payments.any { old -> old.id == p.id }) it.replacePayment(p) else it.addPayment(p) }
    fun export(uri: Uri,result: (Boolean)->Unit) = operation(result) {
        check(_ready.value)
        val resolver = getApplication<Application>().contentResolver
        resolver.openOutputStream(uri,"wt")?.use { it.write(CommercialCodec.encode(_ledger.value)) } ?: error("write")
        check(resolver.openInputStream(uri)?.use { CommercialCodec.read(it) } == _ledger.value)
    }
    fun restore(uri: Uri,result: (Boolean)->Unit) {
        if(_busy.value) { result(false); return }
        _busy.value = true
        viewModelScope.launch {
            var ok = false
            try {
                val next = withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val candidate = resolver.openInputStream(uri)?.use { CommercialCodec.read(it) } ?: error("read")
                    if(_ready.value) write(recovery,_ledger.value)
                    else if(file.baseFile.exists()) {
                        // Do not overwrite an unreadable ledger without preserving the original bytes.
                        val stream = recovery.startWrite()
                        try { file.openRead().use { it.copyTo(stream) }; recovery.finishWrite(stream) }
                        catch(e: Exception) { recovery.failWrite(stream); throw e }
                    }
                    write(file,candidate)
                    candidate
                }
                _ledger.value = next
                _ready.value = true
                _error.value = ""
                ok = true
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { }
            finally { _busy.value = false }
            result(ok)
        }
    }
    private fun operation(result: (Boolean)->Unit,block: ()->Unit) {
        if(_busy.value) { result(false); return }
        _busy.value = true
        viewModelScope.launch {
            var ok = false
            try { withContext(Dispatchers.IO) { block() }; ok = true }
            catch(e: CancellationException) { throw e }
            catch(_: Exception) { }
            finally { _busy.value = false }
            result(ok)
        }
    }
}
