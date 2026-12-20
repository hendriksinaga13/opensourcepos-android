package org.opensourcepos.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opensourcepos.android.data.local.DatabaseSeeder
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.repository.BackupRestoreRepository
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.CatalogRepository
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.FinanceAndReportRepository
import org.opensourcepos.android.data.repository.KotRepository
import org.opensourcepos.android.data.repository.PaymentDraft
import org.opensourcepos.android.data.repository.ReceivableRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.data.repository.StockOpnameRepository
import org.opensourcepos.android.data.repository.StockTransferRepository
import org.opensourcepos.android.data.repository.TransferLineInput
import org.opensourcepos.android.domain.model.OpnameStatus
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.ReceivableStatus
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType
import org.opensourcepos.android.domain.model.TransferStatus
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class Phase3WorkflowAndMigrationTest {

    private lateinit var context: Context
    private lateinit var db: OsposDatabase
    private lateinit var configRepo: ConfigRepository
    private lateinit var catalogRepo: CatalogRepository
    private lateinit var transferRepo: StockTransferRepository
    private lateinit var opnameRepo: StockOpnameRepository
    private lateinit var receivableRepo: ReceivableRepository
    private lateinit var kotRepo: KotRepository
    private lateinit var financeRepo: FinanceAndReportRepository
    private lateinit var salesRepo: SalesRepository

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OsposDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).seedIfNeeded()
        configRepo = ConfigRepository(db)
        catalogRepo = CatalogRepository(db)
        transferRepo = StockTransferRepository(db)
        opnameRepo = StockOpnameRepository(db)
        receivableRepo = ReceivableRepository(db)
        kotRepo = KotRepository(db)
        financeRepo = FinanceAndReportRepository(db)
        salesRepo = SalesRepository(db, configRepo, receivableRepository = receivableRepo)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun stockTransferTwoStepReceiveAndCancelRestoresStock() = runTest {
        val loc2 = configRepo.addStockLocation("Cabang Selatan")
        val coffee = catalogRepo.observeItemsWithStock(1L).first().first { it.item.name.contains("Kopi") }
        val startQtyLoc1 = coffee.stockQuantity

        // 1. Create IN_TRANSIT transfer of 5 units from Loc 1 -> Loc 2
        val tr1 = transferRepo.createTransfer(
            fromLocationId = 1L,
            toLocationId = loc2,
            items = listOf(TransferLineInput(coffee.item.itemId, coffee.item.name, 5.0)),
            employeeId = 1L,
            completeImmediately = false,
            note = "Kirim cabang"
        )
        assertEquals(startQtyLoc1 - 5.0, db.catalogDao().getItemQuantity(coffee.item.itemId, 1L)!!.quantity, 0.01)
        assertEquals(0.0, db.catalogDao().getItemQuantity(coffee.item.itemId, loc2)?.quantity ?: 0.0, 0.01)

        // 2. Receive transfer -> Loc 2 gains 5 units
        transferRepo.receiveTransfer(tr1, receiverEmployeeId = 1L)
        assertEquals(5.0, db.catalogDao().getItemQuantity(coffee.item.itemId, loc2)!!.quantity, 0.01)
        assertEquals(TransferStatus.RECEIVED.code, db.stockTransferDao().getTransferById(tr1)!!.status)

        // 3. Create another IN_TRANSIT transfer of 3 units and cancel -> Loc 1 stock restored
        val tr2 = transferRepo.createTransfer(
            fromLocationId = 1L,
            toLocationId = loc2,
            items = listOf(TransferLineInput(coffee.item.itemId, coffee.item.name, 3.0)),
            employeeId = 1L,
            completeImmediately = false
        )
        assertEquals(startQtyLoc1 - 8.0, db.catalogDao().getItemQuantity(coffee.item.itemId, 1L)!!.quantity, 0.01)
        transferRepo.cancelTransfer(tr2, employeeId = 1L)
        assertEquals(startQtyLoc1 - 5.0, db.catalogDao().getItemQuantity(coffee.item.itemId, 1L)!!.quantity, 0.01)
        assertEquals(TransferStatus.CANCELED.code, db.stockTransferDao().getTransferById(tr2)!!.status)
    }

    @Test
    fun stockOpnameDraftAndFinalizeAdjustsStockAndLogsVariance() = runTest {
        val coffee = catalogRepo.observeItemsWithStock(1L).first().first { it.item.name.contains("Kopi") }
        val opnameId = opnameRepo.startOpnameSession(locationId = 1L, employeeId = 1L, note = "Audit Bulanan")

        // Count physical stock as 18 (down from 25 -> variance -7)
        opnameRepo.updateCountedQuantity(opnameId, coffee.item.itemId, 18.0)
        val adjusted = opnameRepo.finalizeOpname(opnameId, employeeId = 1L)

        assertEquals(1, adjusted)
        assertEquals(OpnameStatus.FINALIZED.code, db.stockOpnameDao().getOpnameById(opnameId)!!.status)
        assertEquals(18.0, db.catalogDao().getItemQuantity(coffee.item.itemId, 1L)!!.quantity, 0.01)
    }

    @Test
    fun receivablesAutoCreatedOnDueSaleAndCashInstallmentEntersCashup() = runTest {
        val cashupId = financeRepo.openCashup(openAmountCash = 100_000.0, employeeId = 1L, description = "Shift Pagi")
        assertTrue(cashupId > 0L)

        val item = catalogRepo.observeItemsWithStock(1L).first().first()
        val saleId = salesRepo.saveSale(
            lines = listOf(CartLineDraft(item.item.itemId, item.item.name, 2.0, 50_000.0, 30_000.0)),
            payments = listOf(PaymentDraft(PaymentType.DUE.code, 100_000.0)),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS
        )

        val rec = receivableRepo.getReceivableBySaleId(saleId)
        assertNotNull(rec)
        assertEquals(ReceivableStatus.UNPAID.code, rec!!.status)
        assertEquals(100_000.0, rec.remainingAmount, 0.01)

        // Installment 1: Cash Rp40.000 -> status PARTIAL, enters Cashup expected cash
        val afterFirst = receivableRepo.recordInstallmentPayment(
            receivableId = rec.receivableId,
            amount = 40_000.0,
            paymentType = PaymentType.CASH.code,
            employeeId = 1L,
            note = "Cicilan 1"
        )
        assertEquals(ReceivableStatus.PARTIAL.code, afterFirst.status)
        assertEquals(60_000.0, afterFirst.remainingAmount, 0.01)

        val activeCashup = db.financeDao().getActiveCashup()!!
        val expected = financeRepo.computeExpectedForCashup(activeCashup)
        // Open cash 100k + AR cash collection 40k = 140k
        assertEquals(40_000.0, expected.arCashCollections, 0.01)
        assertEquals(140_000.0, expected.expectedCashInDrawer, 0.01)

        // Reject overpayment
        val overpay = runCatching {
            receivableRepo.recordInstallmentPayment(rec.receivableId, 70_000.0, PaymentType.CASH.code, 1L)
        }
        assertTrue(overpay.isFailure)

        // Installment 2: Transfer Rp60.000 -> PAID
        val afterSecond = receivableRepo.recordInstallmentPayment(
            receivableId = rec.receivableId,
            amount = 60_000.0,
            paymentType = PaymentType.TRANSFER_QRIS.code,
            employeeId = 1L,
            note = "Pelunasan"
        )
        assertEquals(ReceivableStatus.PAID.code, afterSecond.status)
        assertEquals(0.0, afterSecond.remainingAmount, 0.01)
    }

    @Test
    fun deltaKotOnlyPrintsNewlyAddedItems() = runTest {
        val saleId = 55L
        val initialCart = listOf(
            CartLineDraft(1L, "Nasi Goreng", 2.0, 25_000.0, 12_000.0),
            CartLineDraft(2L, "Es Teh", 1.0, 8_000.0, 3_000.0)
        )

        // First KOT prints 2 Nasi Goreng + 1 Es Teh
        val (delta1, isAdd1) = kotRepo.computeDeltaLines(saleId, initialCart)
        assertEquals(false, isAdd1)
        assertEquals(2, delta1.size)
        kotRepo.recordKotTicket(saleId, "Meja 1", "Admin", delta1, isAddition = isAdd1)

        // Re-sending same cart yields empty delta
        val (deltaEmpty, _) = kotRepo.computeDeltaLines(saleId, initialCart)
        assertTrue(deltaEmpty.isEmpty())

        // Customer adds 1 more Nasi Goreng + 2 Kopi -> delta contains ONLY +1 Nasi Goreng and +2 Kopi
        val updatedCart = listOf(
            CartLineDraft(1L, "Nasi Goreng", 3.0, 25_000.0, 12_000.0),
            CartLineDraft(2L, "Es Teh", 1.0, 8_000.0, 3_000.0),
            CartLineDraft(3L, "Kopi", 2.0, 15_000.0, 7_000.0)
        )
        val (delta2, isAdd2) = kotRepo.computeDeltaLines(saleId, updatedCart)
        assertTrue(isAdd2)
        assertEquals(2, delta2.size)
        assertEquals(1.0, delta2.first { it.itemId == 1L }.quantity, 0.01)
        assertEquals(2.0, delta2.first { it.itemId == 3L }.quantity, 0.01)
    }

    @Test
    fun verifiedBackupZipCreatesValidArchiveAndRejectsTamperedArchive() = runTest {
        val dbName = "backup_test_ospos.db"
        context.deleteDatabase(dbName)
        val fileDb = Room.databaseBuilder(context, OsposDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(fileDb).seedIfNeeded()
        val backupRepo = BackupRestoreRepository(context, fileDb, ConfigRepository(fileDb), dbName = dbName)

        try {
            val zipOut = ByteArrayOutputStream()
            val meta = backupRepo.createVerifiedBackupZip(zipOut).getOrThrow()
            assertEquals(3, meta.schemaVersion)
            assertEquals(64, meta.sha256.length)
            assertTrue(meta.sizeBytes > 0L)

            // Tampering with zip bytes fails restore
            val corrupted = zipOut.toByteArray().also { it[it.size - 10] = (it[it.size - 10].toInt() xor 0xFF).toByte() }
            val restoreFailed = backupRepo.verifyAndRestoreBackupZip(ByteArrayInputStream(corrupted))
            assertTrue(restoreFailed.isFailure)
        } finally {
            fileDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
