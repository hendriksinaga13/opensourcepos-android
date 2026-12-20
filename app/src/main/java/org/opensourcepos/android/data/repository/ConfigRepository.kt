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
    val invoicePrefix: String = "POS",
    // Phase 2
    val btPrinterName: String = "",
    val btPrinterAddress: String = "",
    val btPaperWidthMm: Int = 58,
    val rewardsEnabled: Boolean = true,
    val rewardPointValue: Double = 1000.0,
    val dinnerTablesEnabled: Boolean = true,
    val syncEnabled: Boolean = false,
    val syncBaseUrl: String = "",
    val syncApiToken: String = "",
    val syncLastSuccess: Long = 0L,
    // Phase 3 Multi-Printer
    val receiptPrinterType: String = "BLUETOOTH", // NONE, BLUETOOTH, NETWORK_TCP
    val receiptNetHost: String = "",
    val receiptNetPort: Int = 9100,
    val kitchenPrinterType: String = "NONE", // NONE, BLUETOOTH, NETWORK_TCP
    val kitchenBtName: String = "",
    val kitchenBtAddress: String = "",
    val kitchenNetHost: String = "",
    val kitchenNetPort: Int = 9100,
    val kitchenPaperWidthMm: Int = 58,
    // Culinary F&B (v4)
    val serviceChargeEnabled: Boolean = false,
    val serviceChargePercent: Double = 5.0,
    val serviceChargeDineInOnly: Boolean = true,
    val pb1CascadeServiceCharge: Boolean = true,
    // QRIS Dynamic (v4.4)
    val qrisStaticPayload: String = "",
    val qrisMerchantName: String = "",
    val qrisGatewayStatusUrl: String = "",
    val qrisGatewayToken: String = "",
    // Enterprise v5.0 (Self-Order & Anti-Fraud One-Time PIN)
    val selfOrderPort: Int = 8088,
    val selfOrderCloudUrl: String = "",
    val selfOrderAutoApprove: Boolean = false,
    val securityPinEnabled: Boolean = false,
    val securityTotpSecret: String = "",
    val securityRequireVoid: Boolean = true,
    val securityRequireRefund: Boolean = true,
    val securityRequireDiscount: Boolean = true,
    val securityMaxFreeDiscountPct: Double = 10.0,
    val securityRequirePriceEdit: Boolean = true,
    val securityRequireDrawer: Boolean = true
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
                AppConfigEntity(ConfigKeys.INVOICE_PREFIX, config.invoicePrefix.trim().ifBlank { "POS" }),
                AppConfigEntity(ConfigKeys.BT_PRINTER_NAME, config.btPrinterName.trim()),
                AppConfigEntity(ConfigKeys.BT_PRINTER_ADDRESS, config.btPrinterAddress.trim()),
                AppConfigEntity(ConfigKeys.BT_PAPER_WIDTH_MM, config.btPaperWidthMm.toString()),
                AppConfigEntity(ConfigKeys.REWARDS_ENABLED, config.rewardsEnabled.toString()),
                AppConfigEntity(ConfigKeys.REWARD_POINT_VALUE, config.rewardPointValue.toString()),
                AppConfigEntity(ConfigKeys.DINNER_TABLES_ENABLED, config.dinnerTablesEnabled.toString()),
                AppConfigEntity(ConfigKeys.SYNC_ENABLED, config.syncEnabled.toString()),
                AppConfigEntity(ConfigKeys.SYNC_BASE_URL, config.syncBaseUrl.trim()),
                AppConfigEntity(ConfigKeys.SYNC_API_TOKEN, config.syncApiToken.trim()),
                AppConfigEntity(ConfigKeys.RECEIPT_PRINTER_TYPE, config.receiptPrinterType),
                AppConfigEntity(ConfigKeys.RECEIPT_NET_HOST, config.receiptNetHost.trim()),
                AppConfigEntity(ConfigKeys.RECEIPT_NET_PORT, config.receiptNetPort.toString()),
                AppConfigEntity(ConfigKeys.KITCHEN_PRINTER_TYPE, config.kitchenPrinterType),
                AppConfigEntity(ConfigKeys.KITCHEN_BT_NAME, config.kitchenBtName.trim()),
                AppConfigEntity(ConfigKeys.KITCHEN_BT_ADDRESS, config.kitchenBtAddress.trim()),
                AppConfigEntity(ConfigKeys.KITCHEN_NET_HOST, config.kitchenNetHost.trim()),
                AppConfigEntity(ConfigKeys.KITCHEN_NET_PORT, config.kitchenNetPort.toString()),
                AppConfigEntity(ConfigKeys.KITCHEN_PAPER_WIDTH_MM, config.kitchenPaperWidthMm.toString()),
                AppConfigEntity(ConfigKeys.SERVICE_CHARGE_ENABLED, config.serviceChargeEnabled.toString()),
                AppConfigEntity(ConfigKeys.SERVICE_CHARGE_PERCENT, config.serviceChargePercent.toString()),
                AppConfigEntity(ConfigKeys.SERVICE_CHARGE_DINE_IN_ONLY, config.serviceChargeDineInOnly.toString()),
                AppConfigEntity(ConfigKeys.PB1_CASCADE_SERVICE_CHARGE, config.pb1CascadeServiceCharge.toString()),
                AppConfigEntity(ConfigKeys.QRIS_STATIC_PAYLOAD, config.qrisStaticPayload.trim()),
                AppConfigEntity(ConfigKeys.QRIS_MERCHANT_NAME, config.qrisMerchantName.trim()),
                AppConfigEntity(ConfigKeys.QRIS_GATEWAY_STATUS_URL, config.qrisGatewayStatusUrl.trim()),
                AppConfigEntity(ConfigKeys.QRIS_GATEWAY_TOKEN, config.qrisGatewayToken.trim()),
                AppConfigEntity(ConfigKeys.SELF_ORDER_PORT, config.selfOrderPort.toString()),
                AppConfigEntity(ConfigKeys.SELF_ORDER_CLOUD_URL, config.selfOrderCloudUrl.trim()),
                AppConfigEntity(ConfigKeys.SELF_ORDER_AUTO_APPROVE, config.selfOrderAutoApprove.toString()),
                AppConfigEntity(ConfigKeys.SECURITY_PIN_ENABLED, config.securityPinEnabled.toString()),
                AppConfigEntity(ConfigKeys.SECURITY_TOTP_SECRET, config.securityTotpSecret.trim()),
                AppConfigEntity(ConfigKeys.SECURITY_REQUIRE_VOID, config.securityRequireVoid.toString()),
                AppConfigEntity(ConfigKeys.SECURITY_REQUIRE_REFUND, config.securityRequireRefund.toString()),
                AppConfigEntity(ConfigKeys.SECURITY_REQUIRE_DISCOUNT, config.securityRequireDiscount.toString()),
                AppConfigEntity(ConfigKeys.SECURITY_MAX_FREE_DISCOUNT_PCT, config.securityMaxFreeDiscountPct.toString()),
                AppConfigEntity(ConfigKeys.SECURITY_REQUIRE_PRICE_EDIT, config.securityRequirePriceEdit.toString()),
                AppConfigEntity(ConfigKeys.SECURITY_REQUIRE_DRAWER, config.securityRequireDrawer.toString())
            )
        )
    }

    suspend fun applyIndonesianCulinaryPreset() {
        coreDao.upsertConfig(
            listOf(
                AppConfigEntity(ConfigKeys.DEFAULT_TAX_NAME, "PB1"),
                AppConfigEntity(ConfigKeys.DEFAULT_TAX_RATE, "10"),
                AppConfigEntity(ConfigKeys.TAX_INCLUDED, "false"),
                AppConfigEntity(ConfigKeys.SERVICE_CHARGE_ENABLED, "true"),
                AppConfigEntity(ConfigKeys.SERVICE_CHARGE_PERCENT, "5"),
                AppConfigEntity(ConfigKeys.SERVICE_CHARGE_DINE_IN_ONLY, "true"),
                AppConfigEntity(ConfigKeys.PB1_CASCADE_SERVICE_CHARGE, "true"),
                AppConfigEntity(ConfigKeys.DINNER_TABLES_ENABLED, "true")
            )
        )
    }

    suspend fun saveBluetoothPrinter(name: String, address: String, paperWidthMm: Int) {
        coreDao.upsertConfig(
            listOf(
                AppConfigEntity(ConfigKeys.RECEIPT_PRINTER_TYPE, "BLUETOOTH"),
                AppConfigEntity(ConfigKeys.BT_PRINTER_NAME, name.trim()),
                AppConfigEntity(ConfigKeys.BT_PRINTER_ADDRESS, address.trim()),
                AppConfigEntity(ConfigKeys.BT_PAPER_WIDTH_MM, paperWidthMm.toString())
            )
        )
    }

    suspend fun saveReceiptNetworkPrinter(host: String, port: Int, paperWidthMm: Int) {
        coreDao.upsertConfig(
            listOf(
                AppConfigEntity(ConfigKeys.RECEIPT_PRINTER_TYPE, "NETWORK_TCP"),
                AppConfigEntity(ConfigKeys.RECEIPT_NET_HOST, host.trim()),
                AppConfigEntity(ConfigKeys.RECEIPT_NET_PORT, port.coerceIn(1, 65535).toString()),
                AppConfigEntity(ConfigKeys.BT_PAPER_WIDTH_MM, paperWidthMm.toString())
            )
        )
    }

    suspend fun saveKitchenPrinter(
        type: String,
        btName: String = "",
        btAddress: String = "",
        netHost: String = "",
        netPort: Int = 9100,
        paperWidthMm: Int = 58
    ) {
        coreDao.upsertConfig(
            listOf(
                AppConfigEntity(ConfigKeys.KITCHEN_PRINTER_TYPE, type),
                AppConfigEntity(ConfigKeys.KITCHEN_BT_NAME, btName.trim()),
                AppConfigEntity(ConfigKeys.KITCHEN_BT_ADDRESS, btAddress.trim()),
                AppConfigEntity(ConfigKeys.KITCHEN_NET_HOST, netHost.trim()),
                AppConfigEntity(ConfigKeys.KITCHEN_NET_PORT, netPort.coerceIn(1, 65535).toString()),
                AppConfigEntity(ConfigKeys.KITCHEN_PAPER_WIDTH_MM, paperWidthMm.toString())
            )
        )
    }

    suspend fun saveSyncConfig(enabled: Boolean, baseUrl: String, apiToken: String) {
        coreDao.upsertConfig(
            listOf(
                AppConfigEntity(ConfigKeys.SYNC_ENABLED, enabled.toString()),
                AppConfigEntity(ConfigKeys.SYNC_BASE_URL, baseUrl.trim()),
                AppConfigEntity(ConfigKeys.SYNC_API_TOKEN, apiToken.trim())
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
            invoicePrefix = map[ConfigKeys.INVOICE_PREFIX] ?: "POS",
            btPrinterName = map[ConfigKeys.BT_PRINTER_NAME] ?: "",
            btPrinterAddress = map[ConfigKeys.BT_PRINTER_ADDRESS] ?: "",
            btPaperWidthMm = map[ConfigKeys.BT_PAPER_WIDTH_MM]?.toIntOrNull() ?: 58,
            rewardsEnabled = map[ConfigKeys.REWARDS_ENABLED]?.toBooleanStrictOrNull() ?: true,
            rewardPointValue = map[ConfigKeys.REWARD_POINT_VALUE]?.toDoubleOrNull() ?: 1000.0,
            dinnerTablesEnabled = map[ConfigKeys.DINNER_TABLES_ENABLED]?.toBooleanStrictOrNull() ?: true,
            syncEnabled = map[ConfigKeys.SYNC_ENABLED]?.toBooleanStrictOrNull() ?: false,
            syncBaseUrl = map[ConfigKeys.SYNC_BASE_URL] ?: "",
            syncApiToken = map[ConfigKeys.SYNC_API_TOKEN] ?: "",
            syncLastSuccess = map[ConfigKeys.SYNC_LAST_SUCCESS]?.toLongOrNull() ?: 0L,
            receiptPrinterType = map[ConfigKeys.RECEIPT_PRINTER_TYPE] ?: "BLUETOOTH",
            receiptNetHost = map[ConfigKeys.RECEIPT_NET_HOST] ?: "",
            receiptNetPort = map[ConfigKeys.RECEIPT_NET_PORT]?.toIntOrNull() ?: 9100,
            kitchenPrinterType = map[ConfigKeys.KITCHEN_PRINTER_TYPE] ?: "NONE",
            kitchenBtName = map[ConfigKeys.KITCHEN_BT_NAME] ?: "",
            kitchenBtAddress = map[ConfigKeys.KITCHEN_BT_ADDRESS] ?: "",
            kitchenNetHost = map[ConfigKeys.KITCHEN_NET_HOST] ?: "",
            kitchenNetPort = map[ConfigKeys.KITCHEN_NET_PORT]?.toIntOrNull() ?: 9100,
            kitchenPaperWidthMm = map[ConfigKeys.KITCHEN_PAPER_WIDTH_MM]?.toIntOrNull() ?: 58,
            serviceChargeEnabled = map[ConfigKeys.SERVICE_CHARGE_ENABLED]?.toBooleanStrictOrNull() ?: false,
            serviceChargePercent = map[ConfigKeys.SERVICE_CHARGE_PERCENT]?.toDoubleOrNull() ?: 5.0,
            serviceChargeDineInOnly = map[ConfigKeys.SERVICE_CHARGE_DINE_IN_ONLY]?.toBooleanStrictOrNull() ?: true,
            pb1CascadeServiceCharge = map[ConfigKeys.PB1_CASCADE_SERVICE_CHARGE]?.toBooleanStrictOrNull() ?: true,
            qrisStaticPayload = map[ConfigKeys.QRIS_STATIC_PAYLOAD] ?: "",
            qrisMerchantName = map[ConfigKeys.QRIS_MERCHANT_NAME] ?: "",
            qrisGatewayStatusUrl = map[ConfigKeys.QRIS_GATEWAY_STATUS_URL] ?: "",
            qrisGatewayToken = map[ConfigKeys.QRIS_GATEWAY_TOKEN] ?: "",
            selfOrderPort = map[ConfigKeys.SELF_ORDER_PORT]?.toIntOrNull() ?: 8088,
            selfOrderCloudUrl = map[ConfigKeys.SELF_ORDER_CLOUD_URL] ?: "",
            selfOrderAutoApprove = map[ConfigKeys.SELF_ORDER_AUTO_APPROVE]?.toBooleanStrictOrNull() ?: false,
            securityPinEnabled = map[ConfigKeys.SECURITY_PIN_ENABLED]?.toBooleanStrictOrNull() ?: false,
            securityTotpSecret = map[ConfigKeys.SECURITY_TOTP_SECRET] ?: "",
            securityRequireVoid = map[ConfigKeys.SECURITY_REQUIRE_VOID]?.toBooleanStrictOrNull() ?: true,
            securityRequireRefund = map[ConfigKeys.SECURITY_REQUIRE_REFUND]?.toBooleanStrictOrNull() ?: true,
            securityRequireDiscount = map[ConfigKeys.SECURITY_REQUIRE_DISCOUNT]?.toBooleanStrictOrNull() ?: true,
            securityMaxFreeDiscountPct = map[ConfigKeys.SECURITY_MAX_FREE_DISCOUNT_PCT]?.toDoubleOrNull() ?: 10.0,
            securityRequirePriceEdit = map[ConfigKeys.SECURITY_REQUIRE_PRICE_EDIT]?.toBooleanStrictOrNull() ?: true,
            securityRequireDrawer = map[ConfigKeys.SECURITY_REQUIRE_DRAWER]?.toBooleanStrictOrNull() ?: true
        )
    }
}
