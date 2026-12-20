package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.EmployeeEntity
import org.opensourcepos.android.data.local.entity.GrantEntity
import org.opensourcepos.android.data.local.entity.PermissionEntity
import org.opensourcepos.android.data.local.entity.PersonEntity
import org.opensourcepos.android.data.local.entity.StockLocationEntity

data class EmployeeWithPerson(
    @Embedded val employee: EmployeeEntity,
    @Embedded(prefix = "p_") val person: PersonEntity
)

@Dao
interface CoreDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPerson(person: PersonEntity): Long

    @Update
    suspend fun updatePerson(person: PersonEntity)

    @Query("SELECT * FROM ospos_people WHERE person_id = :personId LIMIT 1")
    suspend fun getPersonById(personId: Long): PersonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmployee(employee: EmployeeEntity)

    @Update
    suspend fun updateEmployee(employee: EmployeeEntity)

    @Query("SELECT * FROM ospos_employees WHERE username = :username AND deleted = 0 LIMIT 1")
    suspend fun getEmployeeByUsername(username: String): EmployeeEntity?

    @Query("SELECT * FROM ospos_employees WHERE person_id = :personId AND deleted = 0 LIMIT 1")
    suspend fun getEmployeeById(personId: Long): EmployeeEntity?

    @Query("SELECT COUNT(*) FROM ospos_employees")
    suspend fun countEmployees(): Int

    @Query(
        """
        SELECT e.*,
               p.person_id AS p_person_id,
               p.first_name AS p_first_name,
               p.last_name AS p_last_name,
               p.phone_number AS p_phone_number,
               p.email AS p_email,
               p.address_1 AS p_address_1,
               p.city AS p_city,
               p.comments AS p_comments
        FROM ospos_employees e
        INNER JOIN ospos_people p ON e.person_id = p.person_id
        WHERE e.deleted = 0
        ORDER BY p.first_name ASC
        """
    )
    fun observeEmployees(): Flow<List<EmployeeWithPerson>>

    @Query("UPDATE ospos_employees SET deleted = 1 WHERE person_id = :personId")
    suspend fun softDeleteEmployee(personId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPermissions(permissions: List<PermissionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrants(grants: List<GrantEntity>)

    @Query("DELETE FROM ospos_grants WHERE person_id = :personId")
    suspend fun deleteGrantsForEmployee(personId: Long)

    @Query("SELECT permission_id FROM ospos_grants WHERE person_id = :personId")
    suspend fun getGrantIdsForEmployee(personId: Long): List<String>

    @Query("SELECT permission_id FROM ospos_grants WHERE person_id = :personId")
    fun observeGrantIdsForEmployee(personId: Long): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(entries: List<AppConfigEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfigEntry(entry: AppConfigEntity)

    @Query("SELECT * FROM ospos_app_config")
    fun observeAllConfig(): Flow<List<AppConfigEntity>>

    @Query("SELECT * FROM ospos_app_config")
    suspend fun getAllConfig(): List<AppConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockLocation(location: StockLocationEntity): Long

    @Query("SELECT * FROM ospos_stock_locations WHERE deleted = 0 ORDER BY location_id ASC")
    fun observeStockLocations(): Flow<List<StockLocationEntity>>

    @Query("SELECT * FROM ospos_stock_locations WHERE deleted = 0 ORDER BY location_id ASC")
    suspend fun getStockLocations(): List<StockLocationEntity>

    @Query("UPDATE ospos_stock_locations SET deleted = 1 WHERE location_id = :locationId")
    suspend fun softDeleteStockLocation(locationId: Long)
}
