package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.ReceivingEntity
import org.opensourcepos.android.data.local.entity.ReceivingItemEntity

@Dao
interface ReceivingDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceiving(receiving: ReceivingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceivingItems(items: List<ReceivingItemEntity>)

    @Query("SELECT * FROM ospos_receivings ORDER BY receiving_time DESC LIMIT 100")
    fun observeRecentReceivings(): Flow<List<ReceivingEntity>>

    @Query("SELECT * FROM ospos_receivings_items WHERE receiving_id = :receivingId ORDER BY line ASC")
    suspend fun getReceivingItems(receivingId: Long): List<ReceivingItemEntity>
}
