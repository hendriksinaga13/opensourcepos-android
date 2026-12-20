package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.dao.CustomerWithPerson
import org.opensourcepos.android.data.local.dao.ItemWithStock
import org.opensourcepos.android.data.local.dao.SupplierWithPerson
import org.opensourcepos.android.data.local.entity.CustomerEntity
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.ItemTaxEntity
import org.opensourcepos.android.data.local.entity.PersonEntity
import org.opensourcepos.android.data.local.entity.SupplierEntity

class CatalogRepository(private val db: OsposDatabase) {

    private val catalogDao = db.catalogDao()
    private val coreDao = db.coreDao()

    // --- Items ---
    fun observeItemsWithStock(locationId: Long): Flow<List<ItemWithStock>> =
        catalogDao.observeItemsWithStock(locationId)

    fun searchItemsWithStock(locationId: Long, query: String): Flow<List<ItemWithStock>> =
        if (query.isBlank()) catalogDao.observeItemsWithStock(locationId)
        else catalogDao.searchItemsWithStock(locationId, query.trim())

    fun observeCategories(): Flow<List<String>> = catalogDao.observeCategories()

    fun observeAllItemTaxes(): Flow<List<ItemTaxEntity>> = catalogDao.observeAllItemTaxes()

    fun observeInventoryLogs(itemId: Long): Flow<List<InventoryEntity>> =
        catalogDao.observeInventoryLogsForItem(itemId)

    suspend fun getItemByBarcode(barcode: String): ItemEntity? =
        catalogDao.getItemByBarcode(barcode.trim())

    suspend fun getTaxesForItem(itemId: Long): List<ItemTaxEntity> =
        catalogDao.getTaxesForItem(itemId)

    suspend fun toggleFavorite(itemId: Long, isFavorite: Boolean) {
        catalogDao.updateFavorite(itemId, if (isFavorite) 1 else 0)
    }

    suspend fun saveProductOrder(orderedItemIds: List<Long>) = db.withTransaction {
        val pairs = org.opensourcepos.android.domain.calculator.ProductReorderCalculator
            .normalizeSortOrders(orderedItemIds)
        for ((itemId, sortOrder) in pairs) {
            catalogDao.updateSortOrder(itemId, sortOrder)
        }
    }

    suspend fun resetProductOrder() {
        catalogDao.resetAllSortOrders()
    }

    suspend fun saveItem(
        item: ItemEntity,
        taxName: String?,
        taxPercent: Double,
        initialOrAdjustedQty: Double?,
        locationId: Long,
        employeeId: Long
    ): Long = db.withTransaction {
        val itemId = if (item.itemId == 0L) {
            catalogDao.insertItem(item)
        } else {
            catalogDao.updateItem(item)
            item.itemId
        }

        catalogDao.deleteItemTaxes(itemId)
        if (!taxName.isNullOrBlank() && taxPercent > 0.0) {
            catalogDao.insertItemTaxes(
                listOf(ItemTaxEntity(itemId = itemId, name = taxName.trim(), percent = taxPercent))
            )
        }

        if (initialOrAdjustedQty != null) {
            val current = catalogDao.getItemQuantity(itemId, locationId)?.quantity ?: 0.0
            val delta = initialOrAdjustedQty - current
            catalogDao.upsertItemQuantity(
                ItemQuantityEntity(itemId = itemId, locationId = locationId, quantity = initialOrAdjustedQty)
            )
            if (delta != 0.0) {
                catalogDao.insertInventoryLog(
                    InventoryEntity(
                        transItems = itemId,
                        transUser = employeeId,
                        transComment = if (item.itemId == 0L) "Stok Awal" else "Penyesuaian Manual",
                        transLocation = locationId,
                        transInventory = delta
                    )
                )
            }
        }
        itemId
    }

    suspend fun adjustStock(
        itemId: Long,
        locationId: Long,
        delta: Double,
        employeeId: Long,
        comment: String
    ) = db.withTransaction {
        val current = catalogDao.getItemQuantity(itemId, locationId)?.quantity ?: 0.0
        val newQty = current + delta
        catalogDao.upsertItemQuantity(
            ItemQuantityEntity(itemId = itemId, locationId = locationId, quantity = newQty)
        )
        catalogDao.insertInventoryLog(
            InventoryEntity(
                transItems = itemId,
                transUser = employeeId,
                transComment = comment.ifBlank { "Penyesuaian Stok" },
                transLocation = locationId,
                transInventory = delta
            )
        )
    }

    suspend fun deleteItem(itemId: Long) {
        catalogDao.softDeleteItem(itemId)
    }

    // --- Customers ---
    fun observeCustomers(): Flow<List<CustomerWithPerson>> = catalogDao.observeCustomers()

    suspend fun saveCustomer(
        existingPersonId: Long?,
        firstName: String,
        lastName: String,
        phone: String,
        email: String,
        address: String,
        companyName: String,
        accountNumber: String?,
        taxable: Boolean,
        discountPercent: Double,
        taxCodeId: Long? = null,
        packageId: Long? = null
    ): Long = db.withTransaction {
        val existingCustomer = existingPersonId?.let { catalogDao.getCustomerById(it)?.customer }
        val personId = if (existingPersonId == null) {
            coreDao.insertPerson(
                PersonEntity(
                    firstName = firstName.trim(),
                    lastName = lastName.trim(),
                    phoneNumber = phone.trim(),
                    email = email.trim(),
                    address1 = address.trim()
                )
            )
        } else {
            val existing = coreDao.getPersonById(existingPersonId)
                ?: PersonEntity(personId = existingPersonId, firstName = firstName.trim())
            coreDao.updatePerson(
                existing.copy(
                    firstName = firstName.trim(),
                    lastName = lastName.trim(),
                    phoneNumber = phone.trim(),
                    email = email.trim(),
                    address1 = address.trim()
                )
            )
            existingPersonId
        }

        catalogDao.insertCustomer(
            CustomerEntity(
                personId = personId,
                companyName = companyName.trim(),
                accountNumber = accountNumber?.trim()?.ifBlank { null },
                taxable = if (taxable) 1 else 0,
                discountPercent = discountPercent.coerceIn(0.0, 100.0),
                points = existingCustomer?.points ?: 0.0,
                taxCodeId = taxCodeId,
                packageId = packageId
            )
        )
        personId
    }

    suspend fun deleteCustomer(personId: Long) {
        catalogDao.softDeleteCustomer(personId)
    }

    // --- Suppliers ---
    fun observeSuppliers(): Flow<List<SupplierWithPerson>> = catalogDao.observeSuppliers()

    suspend fun saveSupplier(
        existingPersonId: Long?,
        companyName: String,
        agencyName: String,
        firstName: String,
        lastName: String,
        phone: String,
        email: String,
        address: String,
        category: Int
    ): Long = db.withTransaction {
        val personId = if (existingPersonId == null) {
            coreDao.insertPerson(
                PersonEntity(
                    firstName = firstName.trim().ifBlank { companyName.trim() },
                    lastName = lastName.trim(),
                    phoneNumber = phone.trim(),
                    email = email.trim(),
                    address1 = address.trim()
                )
            )
        } else {
            val existing = coreDao.getPersonById(existingPersonId)
                ?: PersonEntity(personId = existingPersonId, firstName = firstName.trim())
            coreDao.updatePerson(
                existing.copy(
                    firstName = firstName.trim().ifBlank { companyName.trim() },
                    lastName = lastName.trim(),
                    phoneNumber = phone.trim(),
                    email = email.trim(),
                    address1 = address.trim()
                )
            )
            existingPersonId
        }

        catalogDao.insertSupplier(
            SupplierEntity(
                personId = personId,
                companyName = companyName.trim(),
                agencyName = agencyName.trim(),
                category = category
            )
        )
        personId
    }

    suspend fun deleteSupplier(personId: Long) {
        catalogDao.softDeleteSupplier(personId)
    }
}
