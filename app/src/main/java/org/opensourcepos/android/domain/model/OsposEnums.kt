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
    DUE("Due", "Tempo / Hutang"),
    GIFTCARD("Gift Card", "Giftcard"),
    REWARD_POINTS("Reward Points", "Poin Reward");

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
    ITEM_KITS("item_kits", "item_kits", "Paket Produk (Item Kits)"),
    ATTRIBUTES("attributes", "attributes", "Atribut Dinamis"),
    TAXES("taxes", "taxes", "Pajak Multi-Tier"),
    GIFTCARDS("giftcards", "giftcards", "Giftcard"),
    DINNER_TABLES("dinner_tables", "dinner_tables", "Meja & Open Tab"),
    KDS("kds", "kds", "Layar Dapur (KDS)"),
    OJOL_ORDERS("ojol_orders", "ojol_orders", "Order Online (Ojol)"),
    SELF_ORDER("self_order", "self_order", "QR Self-Order & LAN"),
    WAITING_LIST("waiting_list", "waiting_list", "Antrean / Waiting List"),
    RESERVATIONS("reservations", "reservations", "Reservasi & CFD"),
    CULINARY_ANALYTICS("culinary_analytics", "culinary_analytics", "Analitik Kuliner"),
    PROMOS("promos", "promos", "Promo & Voucher"),
    STAFF_SHIFTS("staff_shifts", "staff_shifts", "Absensi & Tips Staf"),
    SECURITY_AUDIT("security_audit", "security_audit", "Keamanan & Audit PIN"),
    MODIFIERS("modifiers", "modifiers", "Modifier & Topping"),
    RECIPES("recipes", "recipes", "Resep & Bahan Baku (BOM)"),
    CUSTOMERS("customers", "customers", "Pelanggan & Reward"),
    SUPPLIERS("suppliers", "suppliers", "Pemasok"),
    RECEIVINGS("receivings", "receivings", "Penerimaan Barang"),
    STOCK_TRANSFERS("stock_transfers", "stock_transfers", "Transfer Stok"),
    STOCK_OPNAME("stock_opname", "stock_opname", "Stock Opname"),
    RECEIVABLES("receivables", "receivables", "Piutang Tempo (AR)"),
    EXPENSES("expenses", "expenses", "Pengeluaran"),
    CASHUPS("cashups", "cashups", "Cashup / Shift"),
    REPORTS("reports", "reports", "Laporan"),
    EMPLOYEES("employees", "employees", "Karyawan & Akses"),
    SYNC("sync", "sync", "Sinkronisasi Server"),
    BACKUP_EXPORT("backup_export", "backup_export", "Backup & Export"),
    CONFIG("config", "config", "Konfigurasi Toko");

    companion object {
        fun fromId(id: String): OsposPermission? = entries.firstOrNull { it.id == id }
    }
}

enum class KitPriceOption(val code: Int, val label: String) {
    KIT_AND_ITEMS(0, "Harga Kit + Komponen"),
    KIT_ONLY(1, "Harga Kit Saja"),
    ITEMS_ONLY(2, "Harga Komponen Saja");

    companion object {
        fun fromCode(code: Int): KitPriceOption = entries.firstOrNull { it.code == code } ?: KIT_ONLY
    }
}

enum class AttributeType(val code: String, val label: String) {
    TEXT("TEXT", "Teks"),
    DROPDOWN("DROPDOWN", "Pilihan (Dropdown)"),
    DECIMAL("DECIMAL", "Angka Desimal"),
    DATE("DATE", "Tanggal"),
    CHECKBOX("CHECKBOX", "Ya / Tidak");

    companion object {
        fun fromCode(code: String): AttributeType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: TEXT
    }
}

enum class TaxRoundingCode(val code: Int, val label: String) {
    HALF_UP(1, "Half Up (Standar)"),
    HALF_DOWN(2, "Half Down"),
    HALF_EVEN(3, "Half Even (Banker's)"),
    HALF_ODD(4, "Half Odd");

    companion object {
        fun fromCode(code: Int): TaxRoundingCode = entries.firstOrNull { it.code == code } ?: HALF_UP
    }
}

enum class DinnerTableStatus(val code: Int, val label: String) {
    AVAILABLE(0, "Tersedia"),
    OCCUPIED(1, "Terisi");

    companion object {
        fun fromCode(code: Int): DinnerTableStatus = entries.firstOrNull { it.code == code } ?: AVAILABLE
    }
}

enum class SyncQueueStatus(val code: Int, val label: String) {
    PENDING(0, "Menunggu"),
    SYNCED(1, "Tersinkron"),
    FAILED(2, "Gagal");

    companion object {
        fun fromCode(code: Int): SyncQueueStatus = entries.firstOrNull { it.code == code } ?: PENDING
    }
}

enum class TransferStatus(val code: Int, val label: String) {
    IN_TRANSIT(0, "Dalam Perjalanan"),
    RECEIVED(1, "Diterima"),
    CANCELED(2, "Dibatalkan");

    companion object {
        fun fromCode(code: Int): TransferStatus = entries.firstOrNull { it.code == code } ?: IN_TRANSIT
    }
}

enum class OpnameStatus(val code: Int, val label: String) {
    DRAFT(0, "Draft"),
    FINALIZED(1, "Selesai");

    companion object {
        fun fromCode(code: Int): OpnameStatus = entries.firstOrNull { it.code == code } ?: DRAFT
    }
}

enum class ReceivableStatus(val code: Int, val label: String) {
    UNPAID(0, "Belum Lunas"),
    PARTIAL(1, "Cicilan"),
    PAID(2, "Lunas");

    companion object {
        fun fromCode(code: Int): ReceivableStatus = entries.firstOrNull { it.code == code } ?: UNPAID
    }
}

enum class PrinterConnectionType(val code: String, val label: String) {
    NONE("NONE", "Tidak Aktif"),
    BLUETOOTH("BLUETOOTH", "Bluetooth"),
    NETWORK_TCP("NETWORK_TCP", "Network TCP/IP");

    companion object {
        fun fromCode(code: String): PrinterConnectionType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: BLUETOOTH
    }
}

// ==================== CULINARY / F&B ENUMS ====================

enum class OrderType(val code: String, val label: String) {
    DINE_IN("DINE_IN", "Dine-In"),
    TAKEAWAY("TAKEAWAY", "Takeaway"),
    DELIVERY("DELIVERY", "Delivery / Ojol");

    companion object {
        fun fromCode(code: String): OrderType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DINE_IN
    }
}

enum class DeliveryChannel(val code: String, val label: String) {
    NONE("NONE", "Langsung"),
    GOFOOD("GOFOOD", "GoFood"),
    GRABFOOD("GRABFOOD", "GrabFood"),
    SHOPEEFOOD("SHOPEEFOOD", "ShopeeFood"),
    OWN_COURIER("OWN_COURIER", "Kurir Toko");

    companion object {
        fun fromCode(code: String): DeliveryChannel =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: NONE
    }
}

enum class KitchenStation(val code: String, val label: String) {
    KITCHEN("KITCHEN", "Dapur"),
    BAR("BAR", "Bar / Minuman"),
    NONE("NONE", "Tanpa Dapur");

    companion object {
        fun fromCode(code: String): KitchenStation =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: KITCHEN
    }
}

enum class KdsStatus(val code: Int, val label: String) {
    QUEUED(0, "Antre"),
    PREPARING(1, "Dimasak"),
    READY(2, "Siap Saji"),
    SERVED(3, "Selesai");

    fun next(): KdsStatus = when (this) {
        QUEUED -> PREPARING
        PREPARING -> READY
        READY -> SERVED
        SERVED -> SERVED
    }

    companion object {
        fun fromCode(code: Int): KdsStatus = entries.firstOrNull { it.code == code } ?: QUEUED
    }
}

enum class ItemKind(val code: Int, val label: String) {
    MENU_ITEM(0, "Menu Jual"),
    INGREDIENT(1, "Bahan Baku");

    companion object {
        fun fromCode(code: Int): ItemKind = entries.firstOrNull { it.code == code } ?: MENU_ITEM
    }
}

enum class OjolOrderStatus(val code: String, val label: String) {
    NEW("NEW", "Order Baru"),
    ACCEPTED("ACCEPTED", "Diterima / Dimasak"),
    READY_FOR_PICKUP("READY_FOR_PICKUP", "Siap Diambil Driver"),
    COMPLETED("COMPLETED", "Selesai"),
    REJECTED("REJECTED", "Ditolak"),
    CANCELED("CANCELED", "Dibatalkan");

    fun isActive(): Boolean = this == NEW || this == ACCEPTED || this == READY_FOR_PICKUP

    companion object {
        fun fromCode(code: String): OjolOrderStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: NEW
    }
}

enum class OjolRejectReason(val code: String, val label: String) {
    OUT_OF_STOCK("OUT_OF_STOCK", "Stok menu habis"),
    STORE_BUSY("STORE_BUSY", "Dapur sedang penuh"),
    STORE_CLOSED("STORE_CLOSED", "Toko sedang tutup"),
    OTHER("OTHER", "Alasan lain");

    companion object {
        fun fromCode(code: String): OjolRejectReason =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: OTHER
    }
}

enum class TableShape(
    val code: String,
    val label: String,
    val defaultWidthRatio: Float,
    val defaultHeightRatio: Float
) {
    SQUARE("SQUARE", "Kotak", 0.22f, 0.16f),
    ROUND("ROUND", "Bulat", 0.20f, 0.16f),
    RECTANGLE("RECTANGLE", "Panjang", 0.30f, 0.16f);

    companion object {
        fun fromCode(code: String): TableShape =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SQUARE
    }
}

// ==================== ENTERPRISE v5.0 ENUMS ====================

enum class SelfOrderStatus(val code: String, val label: String) {
    PENDING_APPROVAL("PENDING_APPROVAL", "Menunggu Konfirmasi"),
    APPROVED("APPROVED", "Disetujui (Masuk Dapur)"),
    REJECTED("REJECTED", "Ditolak");

    companion object {
        fun fromCode(code: String): SelfOrderStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PENDING_APPROVAL
    }
}

enum class WaitingListStatus(val code: String, val label: String) {
    WAITING("WAITING", "Menunggu"),
    CALLED("CALLED", "Dipanggil"),
    SEATED("SEATED", "Sudah Duduk"),
    CANCELED("CANCELED", "Batal");

    companion object {
        fun fromCode(code: String): WaitingListStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: WAITING
    }
}

enum class MenuEngineeringQuadrant(val code: String, val label: String, val advice: String) {
    STAR("STAR", "Star (Andalan)", "Pertahankan kualitas & promosikan"),
    PLOWHORSE("PLOWHORSE", "Plowhorse (Laris)", "Laris tapi margin tipis — cek porsi/harga"),
    PUZZLE("PUZZLE", "Puzzle (Potensial)", "Margin tinggi — naikkan visibilitas menu"),
    DOG("DOG", "Dog (Evaluasi)", "Pertimbangkan ganti resep atau hapus")
}

enum class ReservationStatus(val code: String, val label: String) {
    CONFIRMED("CONFIRMED", "Terkonfirmasi"),
    CHECKED_IN("CHECKED_IN", "Check-In"),
    COMPLETED("COMPLETED", "Selesai"),
    NO_SHOW("NO_SHOW", "Tidak Hadir"),
    CANCELED("CANCELED", "Dibatalkan");

    companion object {
        fun fromCode(code: String): ReservationStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: CONFIRMED
    }
}

enum class PromoType(val code: String, val label: String) {
    HAPPY_HOUR("HAPPY_HOUR", "Happy Hour (Jam Tertentu)"),
    BUY_X_GET_Y("BUY_X_GET_Y", "Beli X Gratis Y"),
    MIN_SPEND("MIN_SPEND", "Diskon Min. Belanja"),
    VOUCHER_CODE("VOUCHER_CODE", "Kode Voucher");

    companion object {
        fun fromCode(code: String): PromoType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: HAPPY_HOUR
    }
}

enum class ShiftStatus(val code: String, val label: String) {
    CLOCKED_IN("CLOCKED_IN", "Sedang Bekerja"),
    CLOCKED_OUT("CLOCKED_OUT", "Selesai Shift");

    companion object {
        fun fromCode(code: String): ShiftStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: CLOCKED_IN
    }
}

enum class SensitiveActionType(val code: String, val label: String) {
    VOID_ITEM("VOID_ITEM", "Void / Hapus Item"),
    REFUND_SALE("REFUND_SALE", "Retur / Refund"),
    MANUAL_DISCOUNT("MANUAL_DISCOUNT", "Diskon Manual > Batas"),
    PRICE_OVERRIDE("PRICE_OVERRIDE", "Edit Harga Manual"),
    OPEN_DRAWER("OPEN_DRAWER", "Buka Laci Kas");

    companion object {
        fun fromCode(code: String): SensitiveActionType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: VOID_ITEM
    }
}
