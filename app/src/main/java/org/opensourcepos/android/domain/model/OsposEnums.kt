package org.opensourcepos.android.domain.model

enum class SaleStatus(val code: Int) {
    COMPLETED(0),
    SUSPENDED(1),
    CANCELED(2);

    companion object {
        fun fromCode(code: Int): SaleStatus = entries.firstOrNull { it.code == code } ?: COMPLETED
    }
}

enum class SaleType(val code: Int, val label: String) {
    POS(0, "Penjualan"),
    INVOICE(1, "Faktur"),
    WORK_ORDER(2, "Work Order"),
    QUOTE(3, "Penawaran"),
    RETURN(4, "Retur");

    companion object {
        fun fromCode(code: Int): SaleType = entries.firstOrNull { it.code == code } ?: POS
    }
}

enum class DiscountType(val code: Int, val symbol: String) {
    PERCENT(0, "%"),
    FIXED(1, "Nominal");

    companion object {
        fun fromCode(code: Int): DiscountType = entries.firstOrNull { it.code == code } ?: PERCENT
    }
}

enum class SupplierCategory(val code: Int, val label: String) {
    GOODS(0, "Pemasok Barang"),
    COST(1, "Pemasok Biaya/Jasa");

    companion object {
        fun fromCode(code: Int): SupplierCategory = entries.firstOrNull { it.code == code } ?: GOODS
    }
}

enum class PaymentType(val code: String, val label: String) {
    CASH("Cash", "Tunai"),
    DEBIT_CARD("Debit Card", "Kartu Debit"),
    CREDIT_CARD("Credit Card", "Kartu Kredit"),
    TRANSFER_QRIS("Transfer/QRIS", "Transfer / QRIS"),
    CHECK("Check", "Cek"),
    DUE("Due", "Tempo / Hutang");

    companion object {
        fun fromCode(code: String): PaymentType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: CASH
    }
}

enum class ReceivingMode(val code: String, val label: String) {
    RECEIVE("receive", "Terima Barang"),
    RETURN("return", "Retur Pemasok")
}

enum class OsposPermission(val id: String, val moduleId: String, val label: String) {
    SALES("sales", "sales", "Kasir / Penjualan"),
    ITEMS("items", "items", "Master Produk & Stok"),
    CUSTOMERS("customers", "customers", "Pelanggan"),
    SUPPLIERS("suppliers", "suppliers", "Pemasok"),
    RECEIVINGS("receivings", "receivings", "Penerimaan Barang"),
    EXPENSES("expenses", "expenses", "Pengeluaran"),
    CASHUPS("cashups", "cashups", "Cashup / Shift"),
    REPORTS("reports", "reports", "Laporan"),
    EMPLOYEES("employees", "employees", "Karyawan & Akses"),
    CONFIG("config", "config", "Konfigurasi Toko");

    companion object {
        fun fromId(id: String): OsposPermission? = entries.firstOrNull { it.id == id }
    }
}
