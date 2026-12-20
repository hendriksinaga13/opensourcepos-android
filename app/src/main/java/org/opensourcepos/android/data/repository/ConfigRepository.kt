package org.opensourcepos.android.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.opensourcepos.android.data.local.ConfigKeys
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.StockLocationEntity

data class StoreConfig(
    val companyName: String = "OpenSourcePOS Store",
    val address: String = "",
    val phone: String = "",
    val currencySymbol: String = "Rp",
    val taxIncluded: Boolean = false,
    val defaultTaxName: String = "PPN",
    val defaultTaxRate: Double = 11.0,
    val receiptHeader: String = "",
    val receiptFooter: String = "Terima kasih telah berbelanja!",
    val invoicePrefix: String = "POS"
)

class ConfigRepository(private val db: OsposDatabase) {

    private val coreDao = db.coreDao()

    fun observeStoreConfig(): Flow<StoreConfig> =
        coreDao.observeAllConfig().map { rows -> mapToConfig(rows) }

    suspend fun getStoreConfig(): StoreConfig = mapToConfig(coreDao.getAllConfig())

    suspend fun saveStoreConfig(config: StoreConfig) {
        coreDao.upsertConfig(
            listOf(
                AppConfigEntity(ConfigKeys.COMPANY, config.companyName.trim()),
                AppConfigEntity(ConfigKeys.ADDRESS, config.address.trim()),
                AppConfigEntity(ConfigKeys.PHONE, config.phone.trim()),
                AppConfigEntity(ConfigKeys.CURRENCY_SYMBOL, config.currencySymbol.trim().ifBlank { "Rp" }),
                AppConfigEntity(ConfigKeys.TAX_INCLUDED, config.taxIncluded.toString()),
                AppConfigEntity(ConfigKeys.DEFAULT_TAX_NAME, config.defaultTaxName.trim()),
                AppConfigEntity(ConfigKeys.DEFAULT_TAX_RATE, config.defaultTaxRate.toString()),
                AppConfigEntity(ConfigKeys.RECEIPT_HEADER, config.receiptHeader.trim()),
                AppConfigEntity(ConfigKeys.RECEIPT_FOOTER, config.receiptFooter.trim()),
                AppConfigEntity(ConfigKeys.INVOICE_PREFIX, config.invoicePrefix.trim().ifBlank { "POS" })
            )
        )
    }

    fun observeStockLocations(): Flow<List<StockLocationEntity>> = coreDao.observeStockLocations()

    suspend fun addStockLocation(name: String): Long =
        coreDao.insertStockLocation(StockLocationEntity(locationName = name.trim()))

    suspend fun deleteStockLocation(locationId: Long) {
        coreDao.softDeleteStockLocation(locationId)
    }

    private fun mapToConfig(rows: List<AppConfigEntity>): StoreConfig {
        val map = rows.associate { it.key to it.value }
        return StoreConfig(
            companyName = map[ConfigKeys.COMPANY] ?: "OpenSourcePOS Store",
            address = map[ConfigKeys.ADDRESS] ?: "",
            phone = map[ConfigKeys.PHONE] ?: "",
            currencySymbol = map[ConfigKeys.CURRENCY_SYMBOL] ?: "Rp",
            taxIncluded = map[ConfigKeys.TAX_INCLUDED]?.toBooleanStrictOrNull() ?: false,
            defaultTaxName = map[ConfigKeys.DEFAULT_TAX_NAME] ?: "PPN",
            defaultTaxRate = map[ConfigKeys.DEFAULT_TAX_RATE]?.toDoubleOrNull() ?: 11.0,
            receiptHeader = map[ConfigKeys.RECEIPT_HEADER] ?: "",
            receiptFooter = map[ConfigKeys.RECEIPT_FOOTER] ?: "Terima kasih telah berbelanja!",
            invoicePrefix = map[ConfigKeys.INVOICE_PREFIX] ?: "POS"
        )
    }
}
