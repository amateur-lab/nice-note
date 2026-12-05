package lab.amateur.note.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import lab.amateur.note.data.local.entity.CounterpartyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CounterpartyDao {

    @Query("SELECT * FROM counterparties ORDER BY name ASC, id ASC")
    fun observeAll(): Flow<List<CounterpartyEntity>>

    @Query("SELECT * FROM counterparties ORDER BY name ASC, id ASC")
    suspend fun getAll(): List<CounterpartyEntity>

    @Query("SELECT * FROM counterparties WHERE id = :id")
    suspend fun getById(id: String): CounterpartyEntity?

    /**
     * 按名称查找往来对象。名称不唯一；存在同名时固定复用同一条，避免重复创建。
     */
    @Query("SELECT * FROM counterparties WHERE name = :name ORDER BY id ASC LIMIT 1")
    suspend fun getByName(name: String): CounterpartyEntity?

    @Insert
    suspend fun insert(counterparty: CounterpartyEntity)

    @Insert
    suspend fun insertAll(counterparties: List<CounterpartyEntity>)

    @Query("DELETE FROM counterparties")
    suspend fun deleteAll(): Int

    @Query("SELECT COUNT(*) FROM counterparties")
    suspend fun count(): Int
}
