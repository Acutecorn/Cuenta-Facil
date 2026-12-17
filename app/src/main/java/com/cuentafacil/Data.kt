package com.cuentafacil

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Entity(tableName = "expenses")
data class Expense(@PrimaryKey(autoGenerate = true) val id: Long = 0, val description: String, val cents: Long, val category: String, val timestamp: Long, @ColumnInfo(defaultValue = "0") val paid: Boolean = false, val batchId: String? = null)

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY timestamp DESC, id DESC") fun observe(): Flow<List<Expense>>
    @Query("SELECT * FROM expenses ORDER BY timestamp DESC, id DESC") suspend fun snapshot(): List<Expense>
    @Query("DELETE FROM expenses") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(expense: Expense)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertAll(expenses: List<Expense>)
    @Query("UPDATE expenses SET paid = :paid WHERE id = :id") suspend fun setPaid(id: Long, paid: Boolean)
    @Query("UPDATE expenses SET paid = :paid WHERE batchId = :batchId") suspend fun setBatchPaid(batchId: String, paid: Boolean)
    @Query("UPDATE expenses SET timestamp = :timestamp WHERE batchId = :batchId") suspend fun setBatchDate(batchId: String, timestamp: Long)
    @Update suspend fun update(expense: Expense)
    @Delete suspend fun delete(expense: Expense)
}
@Database(entities = [Expense::class], version = 3, exportSchema = true)
abstract class ExpenseDatabase : RoomDatabase() { abstract fun expenses(): ExpenseDao }

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN paid INTEGER NOT NULL DEFAULT 0")
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN batchId TEXT")
    }
}

data class BackupState(val configured: Boolean, val automatic: Boolean, val lastSuccess: Long, val failed: Boolean)

class ExpenseViewModel(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, ExpenseDatabase::class.java, "expenses.db").addMigrations(MIGRATION_1_2,MIGRATION_2_3).build()
    private val dao = db.expenses()
    private val storage = BackupStorage(app)
    private val _backupState = MutableStateFlow(readBackupState())
    val backupState = _backupState.asStateFlow()
    private fun readBackupState() = BackupState(storage.folder != null,storage.automatic,storage.lastSuccess,storage.failure)
    private fun refreshBackup() { _backupState.value = readBackupState() }
    private suspend fun autoBackup() {
        if (!storage.automatic) return
        try { val rows = dao.snapshot(); if (rows.isNotEmpty()) withContext(Dispatchers.IO) { storage.snapshot(rows); storage.record(true) } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { storage.record(false) }
        refreshBackup()
    }
    internal fun configureBackup(uri: Uri, result: (Boolean, List<BackupPreview>) -> Unit) {
        var copies = emptyList<BackupPreview>()
        execute({ ok -> result(ok,copies) }, backup = false) {
            val rows = dao.snapshot()
            copies = withContext(Dispatchers.IO) {
                val existing = storage.discover(uri)
                storage.configure(uri)
                existing
            }
            if (rows.isNotEmpty()) autoBackup()
            refreshBackup()
        }
    }
    internal fun toggleBackup(enabled: Boolean, result: (Boolean) -> Unit) = execute(result, backup = false) {
        storage.setAutomatic(enabled)
        if (enabled) autoBackup()
        refreshBackup()
    }
    internal fun exportBackup(uri: Uri, result: (Boolean) -> Unit) = execute(result, backup = false) {
        val rows = dao.snapshot()
        withContext(Dispatchers.IO) { storage.write(uri,rows) }
    }
    internal fun discoverBackups(uri: Uri?, result: (List<BackupPreview>?) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val tree = uri ?: storage.folder ?: error("Sin carpeta")
                result(withContext(Dispatchers.IO) { storage.discover(tree) })
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { result(null) }
            finally { _busy.value = false }
        }
    }
    internal fun inspectBackup(uri: Uri, result: (BackupPreview?) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { result(withContext(Dispatchers.IO) { storage.read(uri) }) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { result(null) }
            finally { _busy.value = false }
        }
    }
    internal fun importBackup(preview: BackupPreview, result: (Boolean) -> Unit) = execute(result) {
        val previous = dao.snapshot()
        // Existing records must have a verified recovery copy before replacing them.
        if (previous.isNotEmpty()) {
            check(storage.folder != null)
            withContext(Dispatchers.IO) { storage.snapshot(previous, protected = true) }
        }
        db.withTransaction {
            dao.clear()
            dao.insertAll(preview.expenses)
        }
    }
    val expenses = dao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    fun save(expense: Expense, result: (Boolean) -> Unit) = execute(result) { if (expense.id == 0L) dao.insert(expense) else dao.update(expense) }
    fun saveBatch(expenses: List<Expense>, result: (Boolean) -> Unit) = execute(result) {
        require(expenses.isNotEmpty() && expenses.all { it.id == 0L && it.timestamp == expenses.first().timestamp })
        val batchId = java.util.UUID.randomUUID().toString()
        db.withTransaction { dao.insertAll(expenses.map { it.copy(batchId = batchId) }) }
    }
    fun setBatchPaid(batchId: String, paid: Boolean, result: (Boolean) -> Unit) = execute(result) { dao.setBatchPaid(batchId,paid) }
    fun setBatchDate(batchId: String, timestamp: Long, result: (Boolean) -> Unit) = execute(result) { dao.setBatchDate(batchId,timestamp) }
    fun setPaid(expense: Expense, result: (Boolean) -> Unit) = execute(result) { dao.setPaid(expense.id, !expense.paid) }
    fun delete(expense: Expense, result: (Boolean) -> Unit) = execute(result) { dao.delete(expense) }
    fun restore(expense: Expense, result: (Boolean) -> Unit) = execute(result) { dao.insert(expense) }
    private fun execute(result: (Boolean) -> Unit, backup: Boolean = true, action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { action(); if (backup) autoBackup(); result(true) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { result(false) } finally { _busy.value = false }
        }
    }
    override fun onCleared() { db.close(); super.onCleared() }
}
