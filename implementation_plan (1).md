# Implementation Plan: OpenSourcePOS Android (Kotlin Offline-First — Fase 1 MVP)

## Goal Description

Membangun aplikasi **OpenSourcePOS Android** (`opensourcepos-android`) dari awal menggunakan **Kotlin**, **Jetpack Compose (Material 3)**, dan **Room SQLite (Offline-First)** di direktori terpisah `/home/antigravity/opensourcepos-android`.

Aplikasi ini mengadaptasi skema database, enum bisnis, dan alur kerja inti dari [opensourcepos](file:///home/antigravity/opensourcepos) (v3.4 / CodeIgniter 4) secara mandiri di perangkat Android tanpa membutuhkan server PHP.

**Cakupan Fase 1 (MVP Inti):**
1. **Autentikasi & RBAC**: Login karyawan (`admin` / `pointofsale` sebagai default awal seperti demo OSPOS), manajemen karyawan, dan kontrol hak akses per modul (`ospos_people`, `ospos_employees`, `ospos_permissions`, `ospos_grants`).
2. **Konfigurasi Toko & Lokasi Stok**: Profil toko, mata uang, pengaturan pajak default (inklusif/eksklusif), header/footer struk, dan lokasi stok (`ospos_app_config`, `ospos_stock_locations`).
3. **Master Produk, Stok & Barcode**: CRUD item, pajak per item, stok per lokasi, log mutasi inventaris (`ospos_items`, `ospos_items_taxes`, `ospos_item_quantities`, `ospos_inventory`), serta pemindai barcode via CameraX + MLKit.
4. **Kasir / Sales Register & Struk**: Transaksi penjualan (`POS`), retur penjualan (`RETURN`), tahan & lanjutkan keranjang (`SUSPENDED`), diskon per item (`%` atau nominal tetap), pajak inklusif/eksklusif, pembayaran terpisah (*split payment*: Tunai, Kartu, Transfer/QRIS, Cek, Tempo/Due), hitung kembalian otomatis, pemotongan stok atomik, serta pratinjau/cetak/bagikan struk.
5. **Pelanggan (Customers)**: CRUD pelanggan, status kena pajak (`taxable`), diskon default pelanggan, dan riwayat transaksi.
6. **Pemasok & Penerimaan Barang (Suppliers & Receivings)**: CRUD pemasok (`Goods` / `Cost`), transaksi barang masuk (`RECEIVE`) dan retur ke pemasok (`RETURN`) yang otomatis memperbarui stok dan mencatat `ospos_inventory`.
7. **Pengeluaran (Expenses)**: Kategori pengeluaran dan pencatatan biaya operasional (`ospos_expense_categories`, `ospos_expenses`).
8. **Cashup / Rekonsiliasi Shift**: Buka kasir dengan modal awal, rekap otomatis penerimaan tunai/kartu/cek/tempo dan pengeluaran tunai selama shift, serta tutup kasir dengan perhitungan selisih (*variance*) (`ospos_cash_up`).
9. **Laporan Dasar (Reports)**: Ringkasan penjualan per rentang tanggal (omzet, diskon, pajak, HPP/COGS, laba kotor), item terlaris, rincian metode pembayaran, stok menipis & valuasi inventaris, serta ringkasan pengeluaran.

> [!NOTE]
> **Roadmap Fase 2 (di luar cakupan implementasi awal ini):** Item Kits, Dynamic Attributes, Multi-Tier Tax/VAT/GST Jurisdictions, Giftcards, Customer Rewards, Dinner Tables, Driver langsung printer thermal Bluetooth ESC/POS, dan sinkronisasi opsional ke server OSPOS via REST API.

---

## User Review Required

> [!IMPORTANT]
> Mohon tinjau beberapa keputusan teknis berikut sebelum implementasi dimulai:
> 1. **Package & Lokasi Proyek**: Proyek baru dibuat di `/home/antigravity/opensourcepos-android` dengan package `org.opensourcepos.android` dan `applicationId = "org.opensourcepos.android"`.
> 2. **Dependency Injection**: Menggunakan *Manual DI Container* (`AppContainer`) alih-alih Hilt agar waktu kompilasi cepat, bebas konflik KAPT/KSP, dan mudah diuji dengan unit test.
> 3. **Konfigurasi Build**: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`, Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28, Room 2.6.1, Compose BOM `2024.10.01` (selaras dengan Android SDK 35 & OpenJDK 21 yang sudah terpasang di VM ini).
> 4. **Mata Uang & Akun Default**: Default mata uang diatur ke `Rp` (IDR, dapat diubah di menu Konfigurasi Toko) dan akun awal `admin` / `pointofsale` (sesuai standar OSPOS, password di-hash dengan PBKDF2-HMAC-SHA256 + salt).

---

## Architecture Overview

```mermaid
flowchart TD
    UI["Jetpack Compose UI (Material 3)<br/>Login, Dashboard, POS Register, Items, Customers,<br/>Suppliers, Receivings, Expenses, Cashup, Reports, Config"]
    VM["ViewModels (StateFlow / UiState)"]
    DOM["Domain Layer<br/>Enums (OSPOS Constants), TaxAndDiscountCalculator,<br/>CashupCalculator, ReceiptFormatter, PasswordHasher"]
    REPO["Repositories<br/>Auth, Item, Sales, Receiving, Customer,<br/>Supplier, Expense, Cashup, Report, Config"]
    DB["Room SQLite Database (OsposDatabase)<br/>17 Entities + DAOs + Atomic @Transaction"]
    PREF["DataStore Preferences<br/>Active Session & Selected Stock Location"]
    CAM["CameraX + MLKit<br/>Barcode Scanner"]

    UI --> VM
    UI --> CAM
    VM --> DOM
    VM --> REPO
    REPO --> DB
    REPO --> PREF
```

### Database Schema (Mirroring OpenSourcePOS 3.4)

```mermaid
erDiagram
    ospos_people ||--o| ospos_employees : "person_id"
    ospos_people ||--o| ospos_customers : "person_id"
    ospos_people ||--o| ospos_suppliers : "person_id"
    ospos_employees ||--o{ ospos_grants : "person_id"
    ospos_permissions ||--o{ ospos_grants : "permission_id"

    ospos_suppliers ||--o{ ospos_items : "supplier_id"
    ospos_items ||--o{ ospos_items_taxes : "item_id"
    ospos_items ||--o{ ospos_item_quantities : "item_id"
    ospos_stock_locations ||--o{ ospos_item_quantities : "location_id"
    ospos_items ||--o{ ospos_inventory : "trans_items"

    ospos_customers ||--o{ ospos_sales : "customer_id"
    ospos_employees ||--o{ ospos_sales : "employee_id"
    ospos_sales ||--o{ ospos_sales_items : "sale_id"
    ospos_sales_items ||--o{ ospos_sales_items_taxes : "sale_id,item_id,line"
    ospos_sales ||--o{ ospos_sales_payments : "sale_id"

    ospos_suppliers ||--o{ ospos_receivings : "supplier_id"
    ospos_employees ||--o{ ospos_receivings : "employee_id"
    ospos_receivings ||--o{ ospos_receivings_items : "receiving_id"

    ospos_expense_categories ||--o{ ospos_expenses : "expense_category_id"
    ospos_employees ||--o{ ospos_expenses : "employee_id"
    ospos_employees ||--o{ ospos_cash_up : "open/close_employee_id"
```

---

## Proposed Changes

Seluruh file berikut adalah file baru (`[NEW]`) di dalam `/home/antigravity/opensourcepos-android`.

---

### 1. Project Scaffolding & Gradle Configuration

Menyiapkan struktur proyek Android Gradle Kotlin DSL dengan Version Catalog dan Android Manifest (termasuk izin kamera opsional untuk scan barcode).

#### [NEW] `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`
- Mengonfigurasi `rootProject.name = "OpenSourcePOS"`, repository `google()` & `mavenCentral()`, serta dependensi: Compose Material 3, Navigation Compose, Room + KSP, DataStore Preferences, CameraX + MLKit Barcode Scanning, Coroutines, JUnit 4, Robolectric, dan Coroutines Test.

#### [NEW] `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/proguard-rules.pro`
- `namespace = "org.opensourcepos.android"`, `compileSdk = 35`, `minSdk = 24`, `targetSdk = 35`.
- `testOptions { unitTests { isIncludeAndroidResources = true } }` untuk menjalankan test Room/Robolectric di JVM.

---

### 2. Domain Layer (Constants, Calculators & Security)

Mengadaptasi konstanta dari [Constants.php](file:///home/antigravity/opensourcepos/app/Config/Constants.php) serta logika perhitungan pajak, diskon, cashup, dan format struk yang murni Kotlin (mudah diuji tanpa dependensi Android).

#### [NEW] `app/src/main/java/org/opensourcepos/android/domain/model/OsposEnums.kt`
- `SaleStatus`: `COMPLETED(0)`, `SUSPENDED(1)`, `CANCELED(2)`
- `SaleType`: `POS(0)`, `INVOICE(1)`, `WORK_ORDER(2)`, `QUOTE(3)`, `RETURN(4)`
- `DiscountType`: `PERCENT(0)`, `FIXED(1)`
- `SupplierCategory`: `GOODS(0)`, `COST(1)`
- `PaymentType`: `CASH`, `DEBIT_CARD`, `CREDIT_CARD`, `TRANSFER_QRIS`, `CHECK`, `DUE`
- `OsposPermission`: `SALES`, `ITEMS`, `CUSTOMERS`, `SUPPLIERS`, `RECEIVINGS`, `EXPENSES`, `CASHUPS`, `REPORTS`, `EMPLOYEES`, `CONFIG`

#### [NEW] `app/src/main/java/org/opensourcepos/android/domain/calculator/TaxAndDiscountCalculator.kt`
- Menggunakan `BigDecimal` (`RoundingMode.HALF_UP`, scale 2) untuk menghitung:
  - Subtotal item sebelum diskon, nilai diskon (% atau nominal tetap), subtotal setelah diskon.
  - Pajak per item: mendukung mode **Tax Exclusive** (`tax = net * rate / 100`) dan **Tax Inclusive** (`tax = net - net / (1 + rate / 100)`).
  - Total keranjang, total pajak terkelompok berdasarkan nama pajak, total dibayar, kembalian (*change due*), dan sisa tagihan (*amount due*).

#### [NEW] `app/src/main/java/org/opensourcepos/android/domain/calculator/CashupCalculator.kt`
- Menghitung total kas yang diharapkan di laci (`openAmountCash + cashSales - cashRefunds - cashExpenses - transferAmountCash`) dan selisih (`closedAmountCash - expectedCash`).

#### [NEW] `app/src/main/java/org/opensourcepos/android/domain/calculator/ReceiptFormatter.kt`
- Menghasilkan teks struk monospaced (32/48 kolom siap cetak ESC/POS & Android PrintManager) dan HTML struk untuk cetak PDF/Share.

#### [NEW] `app/src/main/java/org/opensourcepos/android/domain/security/PasswordHasher.kt`
- Hashing password menggunakan `PBKDF2WithHmacSHA256` dengan random salt 16-byte + verifikasi constant-time.

---

### 3. Data Layer — Room Database, Entities, DAOs & Seeder

#### [NEW] `app/src/main/java/org/opensourcepos/android/data/local/entity/CoreEntities.kt`
- `PersonEntity` (`ospos_people`)
- `EmployeeEntity` (`ospos_employees`)
- `PermissionEntity` (`ospos_permissions`)
- `GrantEntity` (`ospos_grants`)
- `AppConfigEntity` (`ospos_app_config`)
- `StockLocationEntity` (`ospos_stock_locations`)

#### [NEW] `app/src/main/java/org/opensourcepos/android/data/local/entity/CatalogEntities.kt`
- `CustomerEntity` (`ospos_customers`)
- `SupplierEntity` (`ospos_suppliers`)
- `ItemEntity` (`ospos_items`)
- `ItemTaxEntity` (`ospos_items_taxes`)
- `ItemQuantityEntity` (`ospos_item_quantities`)
- `InventoryEntity` (`ospos_inventory`)

#### [NEW] `app/src/main/java/org/opensourcepos/android/data/local/entity/TransactionEntities.kt`
- `SaleEntity` (`ospos_sales` — mencakup `saleStatus`, `saleType`, `invoiceNumber`, `comment`, `saleTime`)
- `SaleItemEntity` (`ospos_sales_items`)
- `SaleItemTaxEntity` (`ospos_sales_items_taxes`)
- `SalePaymentEntity` (`ospos_sales_payments`)
- `ReceivingEntity` (`ospos_receivings`)
- `ReceivingItemEntity` (`ospos_receivings_items`)
- `ExpenseCategoryEntity` (`ospos_expense_categories`)
- `ExpenseEntity` (`ospos_expenses`)
- `CashupEntity` (`ospos_cash_up`)

#### [NEW] `app/src/main/java/org/opensourcepos/android/data/local/dao/`
- `CoreDao.kt` (People, Employees, Grants, AppConfig, StockLocations)
- `CatalogDao.kt` (Items + Join Stock Quantity + Search by name/barcode/category, ItemTaxes, Inventory logs, Customers, Suppliers)
- `SalesDao.kt` (Sales, SaleItems, SaleItemTaxes, SalePayments, Suspended Sales query)
- `ReceivingDao.kt` (Receivings, ReceivingItems)
- `FinanceDao.kt` (Expenses, ExpenseCategories, Cashups)
- `ReportDao.kt` (Agregasi SQL: Sales Summary by Date Range, Top Items, Payment Breakdown, Low Stock, Expense Summary)

#### [NEW] `app/src/main/java/org/opensourcepos/android/data/local/OsposDatabase.kt` & `DatabaseSeeder.kt`
- Inisialisasi database Room (`ospos.db`) dengan pre-seed otomatis saat pertama kali dibuat:
  - Lokasi stok default: `"Utama"` (`location_id = 1`)
  - Semua `ospos_permissions` standar + akun default `admin` / `pointofsale` dengan semua grant
  - Konfigurasi toko default (`company`, `currency_symbol`, `tax_included`, `receipt_footer`, dll.)
  - Kategori pengeluaran default (`Operasional`, `Listrik & Air`, `Perlengkapan`, `Lain-lain`)
  - Beberapa item contoh (opsional/dapat dihapus) agar kasir bisa langsung dicoba.

#### [NEW] `app/src/main/java/org/opensourcepos/android/data/preferences/SessionPreferences.kt`
- Menyimpan `loggedInEmployeeId` dan `activeLocationId` via Jetpack DataStore.

---

### 4. Repository Layer & DI Container

#### [NEW] `app/src/main/java/org/opensourcepos/android/data/repository/`
- `AuthRepository.kt`: Login, logout, verifikasi permission (`hasPermission`), CRUD karyawan & pengaturan grant.
- `ConfigRepository.kt`: Baca/tulis `ospos_app_config` dan `ospos_stock_locations`.
- `ItemRepository.kt`: CRUD item + pajak + penyesuaian stok manual (mencatat `ospos_inventory` secara atomik).
- `SalesRepository.kt`: Menyimpan transaksi (`COMPLETED` / `SUSPENDED` / `RETURN`) dalam satu `database.withTransaction`:
  - Menyimpan `ospos_sales`, `ospos_sales_items`, `ospos_sales_items_taxes`, `ospos_sales_payments`.
  - Jika `COMPLETED`: mengurangi stok di `ospos_item_quantities` (atau menambah jika `RETURN`) dan menulis log `ospos_inventory`.
  - Jika `SUSPENDED`: menyimpan tanpa memotong stok, bisa di-*unsuspend* kembali ke keranjang POS.
- `ReceivingRepository.kt`: Menyimpan penerimaan barang (`RECEIVE` menambah stok, `RETURN` mengurangi stok) dan log `ospos_inventory` secara atomik.
- `CustomerRepository.kt`, `SupplierRepository.kt`, `ExpenseRepository.kt`, `CashupRepository.kt`, `ReportRepository.kt`.

#### [NEW] `app/src/main/java/org/opensourcepos/android/di/AppContainer.kt` & `OsposApplication.kt`
- Menyediakan singleton database, preferences, dan seluruh repository untuk ViewModelFactory.

---

### 5. UI Layer — Jetpack Compose (Material 3)

Desain antarmuka modern, responsif untuk layar ponsel maupun tablet (menggunakan *Navigation Rail / Bottom Bar* & tata letak kasir yang cepat digunakan):

#### [NEW] `app/src/main/java/org/opensourcepos/android/ui/theme/` (`Color.kt`, `Type.kt`, `Theme.kt`)
- Skema warna Material 3 profesional bernuansa biru-slate khas OSPOS dengan kontras tinggi untuk penggunaan kasir harian.

#### [NEW] `app/src/main/java/org/opensourcepos/android/ui/components/`
- `BarcodeScannerDialog.kt`: Dialog pemindai barcode menggunakan CameraX + MLKit Barcode Scanning (EAN-13, EAN-8, UPC-A, Code-128, QR).
- `CommonComponents.kt`: Format mata uang, *confirm dialog*, *empty state*, *search bar*, dan kartu metrik KPI.

#### [NEW] `app/src/main/java/org/opensourcepos/android/ui/navigation/OsposNavGraph.kt`
- Routing berbasis state autentikasi & RBAC (menu yang tidak memiliki grant disembunyikan/dikunci).

#### [NEW] `app/src/main/java/org/opensourcepos/android/ui/screens/` & `ui/viewmodel/`
1. `LoginScreen.kt` + `AuthViewModel.kt`: Form login dengan tombol *demo hint* (`admin` / `pointofsale`).
2. `DashboardScreen.kt`: Ringkasan hari ini (penjualan, transaksi, status shift cashup, stok menipis) dan grid pintasan modul OSPOS sesuai hak akses.
3. `PosRegisterScreen.kt` + `PosViewModel.kt`:
   - Pencarian cepat / scan barcode, daftar katalog produk, mode `Penjualan` / `Retur`, pilih pelanggan, keranjang interaktif (ubah qty, edit harga, diskon `%`/`Rp`), tombol **Tahan (Suspend)** & **Daftar Tertahan**, panel pembayaran (*split payment*, tombol nominal cepat, kembalian), dan dialog **Struk** (salin teks / bagikan / cetak via `PrintManager`).
4. `ItemsScreen.kt` + `ItemsViewModel.kt`: Daftar item, filter kategori & stok menipis, tambah/edit item + scan barcode + tarif pajak, penyesuaian stok manual, dan riwayat mutasi inventaris.
5. `CustomersScreen.kt` + `CustomersViewModel.kt`: Manajemen pelanggan & riwayat belanja.
6. `SuppliersScreen.kt` + `SuppliersViewModel.kt`: Manajemen pemasok (`Barang` / `Biaya`).
7. `ReceivingsScreen.kt` + `ReceivingsViewModel.kt`: Keranjang penerimaan barang / retur pemasok & riwayat penerimaan.
8. `ExpensesScreen.kt` + `ExpensesViewModel.kt`: Pencatatan pengeluaran & manajemen kategori pengeluaran.
9. `CashupScreen.kt` + `CashupViewModel.kt`: Buka shift, monitor angka sistem berjalan, tutup shift dengan input uang fisik & perhitungan selisih, serta riwayat cashup.
10. `ReportsScreen.kt` + `ReportsViewModel.kt`: Filter rentang tanggal (Hari Ini, 7 Hari, Bulan Ini, Kustom), tab Ringkasan Penjualan & Laba, Item Terlaris, Metode Pembayaran, Stok & Valuasi, dan Pengeluaran.
11. `EmployeesScreen.kt` + `EmployeesViewModel.kt`: Tambah/edit karyawan dan checklist hak akses (`ospos_grants`).
12. `ConfigScreen.kt` + `ConfigViewModel.kt`: Pengaturan profil toko, simbol mata uang, mode pajak inklusif/eksklusif, header/footer struk, dan manajemen lokasi stok.

---

## Verification Plan

### Automated Tests
Setelah implementasi selesai, kita akan menjalankan seluruh pengujian otomatis di `/home/antigravity/opensourcepos-android`:

1. **Unit Tests (Domain Calculators & Security)**:
   - `TaxAndDiscountCalculatorTest`: Uji pajak eksklusif, pajak inklusif, diskon persen, diskon nominal, retur (qty negatif), split payment, dan kembalian.
   - `CashupCalculatorTest`: Uji perhitungan kas yang diharapkan (modal + penjualan tunai - pengeluaran tunai - transfer) dan selisih.
   - `ReceiptFormatterTest` & `PasswordHasherTest`: Uji format struk dan verifikasi hash password.
2. **Database & Repository Integration Tests (Room In-Memory + Robolectric)**:
   - `OsposWorkflowIntegrationTest`:
     - Uji seeding awal (`admin` login & RBAC grants).
     - Uji transaksi `Receiving` menambah `ospos_item_quantities` & mencatat `ospos_inventory`.
     - Uji transaksi `Sale (COMPLETED)` mengurangi stok & mencatat `ospos_inventory`, `ospos_sales_payments`, `ospos_sales_items_taxes`.
     - Uji `Sale (SUSPENDED)` tidak memotong stok dan bisa dilanjutkan (*unsuspend*).
     - Uji `Sale (RETURN)` mengembalikan stok.
     - Uji `Cashup` & `ReportDao` mengembalikan agregasi omzet, HPP, laba, dan metode pembayaran yang akurat.
3. **Perintah Verifikasi**:
   ```bash
   ./gradlew testDebugUnitTest
   ./gradlew assembleDebug
   ```

### Manual Verification
Jika dijalankan di perangkat Android atau Emulator:
1. Login dengan `admin` / `pointofsale`, pastikan semua modul muncul di Dashboard.
2. Tambah item baru (dengan barcode & pajak 11%) dan lakukan penerimaan stok di modul **Receivings**.
3. Lakukan penjualan di **POS Register** (termasuk uji diskon, split payment, dan tahan/lanjutkan transaksi), lalu verifikasi pratinjau/cetak struk dan pengurangan stok di **Items**.
4. Catat pengeluaran di **Expenses**, buka & tutup shift di **Cashup**, lalu cek kesesuaian angka di **Reports**.
5. Buat akun kasir baru di **Employees** dengan izin terbatas (hanya `Sales`), login ulang dengan akun tersebut, dan pastikan menu konfigurasi/laporan terkunci.
