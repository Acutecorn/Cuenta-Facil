package com.cuentafacil

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Entity(tableName = "expenses")
data class Expense(@PrimaryKey(autoGenerate = true) val id: Long = 0, val description: String, val cents: Long, val category: String, val timestamp: Long)

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY timestamp DESC, id DESC") fun observe(): Flow<List<Expense>>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(expense: Expense)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertAll(expenses: List<Expense>)
    @Update suspend fun update(expense: Expense)
    @Delete suspend fun delete(expense: Expense)
}
@Database(entities = [Expense::class], version = 1, exportSchema = true)
abstract class ExpenseDatabase : RoomDatabase() { abstract fun expenses(): ExpenseDao }

class ExpenseViewModel(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, ExpenseDatabase::class.java, "expenses.db").build()
    private val dao = db.expenses()
    val expenses = dao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    fun save(expense: Expense, result: (Boolean) -> Unit) = execute(result) { if (expense.id == 0L) dao.insert(expense) else dao.update(expense) }
    fun saveBatch(expenses: List<Expense>, result: (Boolean) -> Unit) = execute(result) { dao.insertAll(expenses) }
    fun delete(expense: Expense, result: (Boolean) -> Unit) = execute(result) { dao.delete(expense) }
    fun restore(expense: Expense, result: (Boolean) -> Unit) = execute(result) { dao.insert(expense) }
    private fun execute(result: (Boolean) -> Unit, action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { action(); result(true) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { result(false) } finally { _busy.value = false }
        }
    }
    override fun onCleared() { db.close(); super.onCleared() }
}
