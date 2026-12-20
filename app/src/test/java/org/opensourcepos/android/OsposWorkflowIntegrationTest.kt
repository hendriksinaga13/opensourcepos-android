package org.opensourcepos.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.repository.AuthRepository
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.CatalogRepository
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.FinanceAndReportRepository
import org.opensourcepos.android.data.repository.PaymentDraft
import org.opensourcepos.android.data.repository.ReceivingLineDraft
import org.opensourcepos.android.data.repository.ReceivingRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.domain.model.OsposPermission
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.ReceivingMode
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OsposWorkflowIntegrationTest {

    private lateinit var db: OsposDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var configRepo: ConfigRepository
    private lateinit var catalogRepo: CatalogRepository
    private lateinit var salesRepo: SalesRepository
    private lateinit var receivingRepo: ReceivingRepository
    private lateinit var financeRepo: FinanceAndReportRepository

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OsposDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).seedIfNeeded()

        authRepo = AuthRepository(db)
        configRepo = ConfigRepository(db)
        catalogRepo = CatalogRepository(db)
        salesRepo = SalesRepository(db, configRepo)
        receivingRepo = ReceivingRepository(db)
        financeRepo = FinanceAndReportRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun endToEndPosReceivingCashupAndReportingWorkflow() = runTest {
        // 1. Admin login & RBAC
        val loginRes = authRepo.login("admin", "pointofsale")
        assertTrue(loginRes.isSuccess)
        val admin = loginRes.getOrThrow()
        assertTrue(admin.hasPermission(OsposPermission.SALES))
        assertTrue(admin.hasPermission(OsposPermission.CONFIG))

        // 2. Open Cashup shift
        financeRepo.openCashup(openAmountCash = 200_000.0, employeeId = admin.personId, description = "Shift Pagi")
        val activeShift = db.financeDao().getActiveCashup()
        assertNotNull(activeShift)

        // 3. Create new item with 10 stock
        val itemId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Gula Aren 500g",
                category = "Bahan",
                itemNumber = "8999990001",
                costPrice = 20_000.0,
                unitPrice = 30_000.0,
                reorderLevel = 3.0
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 10.0,
            locationId = 1L,
            employeeId = admin.personId
        )

        // 4. Receive +5 stock
        receivingRepo.saveReceiving(
            lines = listOf(ReceivingLineDraft(itemId, "Gula Aren 500g", 5.0, 20_000.0, 30_000.0)),
            supplierId = null,
            employeeId = admin.personId,
            locationId = 1L,
            mode = ReceivingMode.RECEIVE,
            paymentType = PaymentType.CASH.code,
            reference = "SJ-01",
            comment = "Restock"
        )
        assertEquals(15.0, db.catalogDao().getItemQuantity(itemId, 1L)!!.quantity, 0.001)

        // 5. Suspend a sale -> stock must NOT change
        val suspendedId = salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Gula Aren 500g", 2.0, 30_000.0, 20_000.0)),
            payments = emptyList(),
            employeeId = admin.personId,
            customerId = null,
            customerTaxable = true,
            locationId = 1L,
            saleStatus = SaleStatus.SUSPENDED,
            saleType = SaleType.POS
        )
        assertEquals(15.0, db.catalogDao().getItemQuantity(itemId, 1L)!!.quantity, 0.001)

        // 6. Complete suspended sale (qty 2, total 60,000) -> stock drops to 13
        val saleId = salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Gula Aren 500g", 2.0, 30_000.0, 20_000.0)),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 60_000.0)),
            employeeId = admin.personId,
            customerId = null,
            customerTaxable = true,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS,
            replacingSuspendedSaleId = suspendedId
        )
        assertEquals(13.0, db.catalogDao().getItemQuantity(itemId, 1L)!!.quantity, 0.001)
        val receipt = salesRepo.buildReceiptData(saleId)
        assertNotNull(receipt)
        assertEquals(60_000.0, receipt!!.grandTotal, 0.01)

        // 7. Record a cash expense of 15,000
        financeRepo.addExpense(15_000.0, PaymentType.CASH.code, 1L, "Beli plastik", admin.personId)

        // 8. Check Cashup expected cash: 200k + 60k - 15k = 245k
        val expected = financeRepo.computeExpectedForCashup(activeShift!!)
        assertEquals(245_000.0, expected.expectedCashInDrawer, 0.01)

        // 9. Check Reports snapshot: revenue 60k, COGS 40k, gross profit 20k
        val report = financeRepo.loadFullReport(0L, System.currentTimeMillis() + 10_000L, 1L)
        assertEquals(1, report.salesSummary.transactionCount)
        assertEquals(60_000.0, report.salesSummary.grandTotal, 0.01)
        assertEquals(40_000.0, report.totalCogs, 0.01)
        assertEquals(20_000.0, report.grossProfit, 0.01)
        assertEquals(15_000.0, report.totalExpenses, 0.01)
    }
}
