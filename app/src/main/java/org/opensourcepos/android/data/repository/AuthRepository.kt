package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.dao.EmployeeWithPerson
import org.opensourcepos.android.data.local.entity.EmployeeEntity
import org.opensourcepos.android.data.local.entity.GrantEntity
import org.opensourcepos.android.data.local.entity.PersonEntity
import org.opensourcepos.android.domain.model.OsposPermission
import org.opensourcepos.android.domain.security.PasswordHasher

data class LoggedInUser(
    val personId: Long,
    val username: String,
    val fullName: String,
    val permissions: Set<OsposPermission>
) {
    fun hasPermission(permission: OsposPermission): Boolean = permission in permissions
}

class AuthRepository(private val db: OsposDatabase) {

    private val coreDao = db.coreDao()

    fun observeEmployees(): Flow<List<EmployeeWithPerson>> = coreDao.observeEmployees()

    fun observePermissionIds(personId: Long): Flow<List<String>> =
        coreDao.observeGrantIdsForEmployee(personId)

    suspend fun login(username: String, password: String): Result<LoggedInUser> {
        val employee = coreDao.getEmployeeByUsername(username.trim())
            ?: return Result.failure(IllegalArgumentException("Username tidak ditemukan"))
        if (!PasswordHasher.verify(password, employee.passwordHash)) {
            return Result.failure(IllegalArgumentException("Password salah"))
        }
        val user = loadUserById(employee.personId)
            ?: return Result.failure(IllegalStateException("Profil karyawan tidak ditemukan"))
        return Result.success(user)
    }

    suspend fun loadUserById(personId: Long): LoggedInUser? {
        val employee = coreDao.getEmployeeById(personId) ?: return null
        val person = coreDao.getPersonById(personId) ?: return null
        val grantIds = coreDao.getGrantIdsForEmployee(personId)
        val permissions = grantIds.mapNotNull { OsposPermission.fromId(it) }.toSet()
        return LoggedInUser(
            personId = personId,
            username = employee.username,
            fullName = person.fullName.ifBlank { employee.username },
            permissions = permissions
        )
    }

    suspend fun saveEmployee(
        existingPersonId: Long?,
        firstName: String,
        lastName: String,
        phone: String,
        email: String,
        username: String,
        newPassword: String?,
        permissions: Set<OsposPermission>
    ): Result<Long> = runCatching {
        require(firstName.isNotBlank()) { "Nama depan wajib diisi" }
        require(username.isNotBlank()) { "Username wajib diisi" }

        db.withTransaction {
            val personId = if (existingPersonId == null) {
                require(!newPassword.isNullOrBlank()) { "Password wajib diisi untuk karyawan baru" }
                val id = coreDao.insertPerson(
                    PersonEntity(
                        firstName = firstName.trim(),
                        lastName = lastName.trim(),
                        phoneNumber = phone.trim(),
                        email = email.trim()
                    )
                )
                coreDao.insertEmployee(
                    EmployeeEntity(
                        personId = id,
                        username = username.trim(),
                        passwordHash = PasswordHasher.hash(newPassword)
                    )
                )
                id
            } else {
                val existingPerson = coreDao.getPersonById(existingPersonId)
                    ?: error("Karyawan tidak ditemukan")
                val existingEmp = coreDao.getEmployeeById(existingPersonId)
                    ?: error("Akun karyawan tidak ditemukan")
                coreDao.updatePerson(
                    existingPerson.copy(
                        firstName = firstName.trim(),
                        lastName = lastName.trim(),
                        phoneNumber = phone.trim(),
                        email = email.trim()
                    )
                )
                coreDao.updateEmployee(
                    existingEmp.copy(
                        username = username.trim(),
                        passwordHash = if (!newPassword.isNullOrBlank()) {
                            PasswordHasher.hash(newPassword)
                        } else {
                            existingEmp.passwordHash
                        }
                    )
                )
                existingPersonId
            }

            coreDao.deleteGrantsForEmployee(personId)
            coreDao.insertGrants(permissions.map { GrantEntity(it.id, personId) })
            personId
        }
    }

    suspend fun deleteEmployee(personId: Long) {
        coreDao.softDeleteEmployee(personId)
    }
}
