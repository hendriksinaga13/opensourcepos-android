package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "ospos_people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "person_id")
    val personId: Long = 0,
    @ColumnInfo(name = "first_name")
    val firstName: String,
    @ColumnInfo(name = "last_name")
    val lastName: String = "",
    @ColumnInfo(name = "phone_number")
    val phoneNumber: String = "",
    @ColumnInfo(name = "email")
    val email: String = "",
    @ColumnInfo(name = "address_1")
    val address1: String = "",
    @ColumnInfo(name = "city")
    val city: String = "",
    @ColumnInfo(name = "comments")
    val comments: String = ""
) {
    val fullName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

@Entity(
    tableName = "ospos_employees",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["person_id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["username"], unique = true)]
)
data class EmployeeEntity(
    @PrimaryKey
    @ColumnInfo(name = "person_id")
    val personId: Long,
    @ColumnInfo(name = "username")
    val username: String,
    @ColumnInfo(name = "password")
    val passwordHash: String,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(tableName = "ospos_permissions")
data class PermissionEntity(
    @PrimaryKey
    @ColumnInfo(name = "permission_id")
    val permissionId: String,
    @ColumnInfo(name = "module_id")
    val moduleId: String
)

@Entity(
    tableName = "ospos_grants",
    primaryKeys = ["permission_id", "person_id"],
    foreignKeys = [
        ForeignKey(
            entity = PermissionEntity::class,
            parentColumns = ["permission_id"],
            childColumns = ["permission_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["person_id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["person_id"])]
)
data class GrantEntity(
    @ColumnInfo(name = "permission_id")
    val permissionId: String,
    @ColumnInfo(name = "person_id")
    val personId: Long
)

@Entity(tableName = "ospos_app_config")
data class AppConfigEntity(
    @PrimaryKey
    @ColumnInfo(name = "key")
    val key: String,
    @ColumnInfo(name = "value")
    val value: String
)

@Entity(tableName = "ospos_stock_locations")
data class StockLocationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "location_id")
    val locationId: Long = 0,
    @ColumnInfo(name = "location_name")
    val locationName: String,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)
