package com.vxncius.authx.data
import androidx.room.*
import kotlinx.coroutines.flow.Flow
@Dao
interface VaultDao {
    @Query("SELECT * FROM passkeys WHERE rpId = :rp")
    suspend fun forRp(rp: String): List<Passkey>

    @Query("SELECT * FROM passkeys")
    suspend fun passkeys(): List<Passkey>

    @Insert
    suspend fun createPasskey(record: Passkey)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun restorePasskeys(records: List<Passkey>): List<Long>

    @Query("UPDATE passkeys SET backedUp = 1 WHERE credentialId = :id")
    suspend fun markBackedUp(id: String)

    @Transaction
    suspend fun restore(items: List<VaultItem>, records: List<Passkey>): Int {
        items.forEach { insertItem(it) }
        return restorePasskeys(records).count { it != -1L }
    }

    @Query("SELECT * FROM vault_items ORDER BY title ASC")
    fun getAllItems(): Flow<List<VaultItem>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: VaultItem)
    @Delete
    suspend fun deleteItem(item: VaultItem)
    @Update
    suspend fun updateItem(item: VaultItem)
}

