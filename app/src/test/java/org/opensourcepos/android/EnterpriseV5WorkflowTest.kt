package org.opensourcepos.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opensourcepos.android.data.local.DatabaseSeeder
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.DinnerTableRepository
import org.opensourcepos.android.data.repository.KdsRepository
import org.opensourcepos.android.data.repository.ReservationRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.data.repository.SecurityRepository
import org.opensourcepos.android.data.repository.SelfOrderRepository
import org.opensourcepos.android.data.repository.SelfOrderSubmitLine
import org.opensourcepos.android.data.repository.StaffShiftRepository
import org.opensourcepos.android.data.repository.WaitingListRepository
import org.opensourcepos.android.domain.calculator.OneTimePinEngine
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.ReservationStatus
import org.opensourcepos.android.domain.model.SelfOrderStatus
import org.opensourcepos.android.domain.model.SensitiveActionType
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EnterpriseV5WorkflowTest {

    private lateinit var context: Context
    private lateinit var db: OsposDatabase
    private lateinit var configRepo: ConfigRepository
    private lateinit var tableRepo: DinnerTableRepository
    private lateinit var kdsRepo: KdsRepository
    private lateinit var salesRepo: SalesRepository
    private lateinit var selfOrderRepo: SelfOrderRepository
    private lateinit var waitlistRepo: WaitingListRepository
    private lateinit var reservationRepo: ReservationRepository
    private lateinit var shiftRepo: StaffShiftRepository
    private lateinit var securityRepo: SecurityRepository

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OsposDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).seedIfNeeded()
        configRepo = ConfigRepository(db)
        tableRepo = DinnerTableRepository(db)
        kdsRepo = KdsRepository(db)
        salesRepo = SalesRepository(db, configRepo, dinnerTableRepository = tableRepo)
        selfOrderRepo = SelfOrderRepository(db, configRepo, tableRepo, salesRepo, kdsRepo)
        waitlistRepo = WaitingListRepository(db, tableRepo)
        reservationRepo = ReservationRepository(db, tableRepo)
        shiftRepo = StaffShiftRepository(db)
        securityRepo = SecurityRepository(db, configRepo)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun selfOrderManualApproveCreatesOpenTabAndKdsTicket() = runTest {
        val table = tableRepo.observeTables().first().first()
        val item = db.catalogDao().observeItemsWithStock(1L).first().first().item

        val orderId = selfOrderRepo.submitCustomerOrder(
            tableId = table.dinnerTableId,
            customerName = "Budi QR",
            orderNote = "Tanpa micin",
            lines = listOf(SelfOrderSubmitLine(item.itemId, 2.0, "Pedas"))
        )
        assertEquals(SelfOrderStatus.PENDING_APPROVAL.code, db.selfOrderDao().getOrderById(orderId)!!.status)

        val saleId = selfOrderRepo.approveOrder(orderId, employeeId = 1L, cashierName = "Kasir", locationId = 1L)
        assertTrue(saleId > 0L)
        assertEquals(SelfOrderStatus.APPROVED.code, db.selfOrderDao().getOrderById(orderId)!!.status)
        assertEquals(DinnerTableStatus.OCCUPIED.code, tableRepo.getTableById(table.dinnerTableId)!!.status)
        assertTrue(kdsRepo.observeActiveKdsTickets().first().isNotEmpty())
    }

    @Test
    fun waitingListAndReservationConflictCheckAndCheckInWork() = runTest {
        val tables = tableRepo.observeTables().first()
        val t1 = tables[0]
        val t2 = tables[1]

        // Waiting list: add A-001 & seat at t1
        val wl = waitlistRepo.addGuest("Siti", "08123456", 4, "Indoor")
        assertEquals("A-001", wl.queueCode)
        waitlistRepo.seatGuest(wl.waitlistId, t1.dinnerTableId)
        assertEquals(DinnerTableStatus.OCCUPIED.code, tableRepo.getTableById(t1.dinnerTableId)!!.status)

        // Reservation: create on t2, reject overlapping booking, check-in succeeds
        val time = System.currentTimeMillis() + 3_600_000L
        val resId = reservationRepo.createReservation(t2.dinnerTableId, "Andi", "0899", 4, time, 120, 100_000.0)
        val conflict = runCatching {
            reservationRepo.createReservation(t2.dinnerTableId, "Joko", "0888", 2, time + 1_800_000L, 120, 0.0)
        }
        assertTrue(conflict.isFailure)

        val checkedIn = reservationRepo.checkInReservation(resId)
        assertEquals(ReservationStatus.CHECKED_IN.code, checkedIn.status)
        assertEquals(100_000.0, checkedIn.depositAmount, 0.01)
        assertEquals(DinnerTableStatus.OCCUPIED.code, tableRepo.getTableById(t2.dinnerTableId)!!.status)
    }

    @Test
    fun oneTimePinBurnAfterUseAndTotpAntiReplayEnforcedWithAuditLog() = runTest {
        // 1. Batch PIN burn-after-use
        val pins = securityRepo.generateBatchOneTimePins(2)
        assertEquals(2, pins.size)
        val firstPin = pins[0]

        val ok1 = securityRepo.verifyAndConsumePin(
            firstPin, SensitiveActionType.VOID_ITEM, 1L, "Kasir", "Salah ketik", 35_000.0
        )
        assertTrue(ok1.isSuccess)

        // Reusing the same batch PIN MUST fail
        val replay1 = securityRepo.verifyAndConsumePin(
            firstPin, SensitiveActionType.VOID_ITEM, 1L, "Kasir", "Coba ulang", 35_000.0
        )
        assertTrue(replay1.isFailure)

        // 2. Offline TOTP anti-replay
        val secret = securityRepo.ensureTotpSecret()
        val nowSec = 1_700_000_000L
        val totp = OneTimePinEngine.generateTotp(secret, nowSec, 60L)
        val okTotp = securityRepo.verifyAndConsumePin(
            totp, SensitiveActionType.REFUND_SALE, 1L, "Kasir", "Retur pelanggan", 50_000.0, nowEpochSeconds = nowSec
        )
        assertTrue(okTotp.isSuccess)
        val replayTotp = securityRepo.verifyAndConsumePin(
            totp, SensitiveActionType.REFUND_SALE, 1L, "Kasir", "Replay TOTP", 50_000.0, nowEpochSeconds = nowSec
        )
        assertTrue(replayTotp.isFailure)

        // Verify 2 audit log entries recorded
        assertEquals(2, securityRepo.observeAuditLogs().first().size)

        // 3. Staff Shift clock-in / clock-out / tips distribution
        val sid = shiftRepo.clockIn(1L, "Kasir")
        shiftRepo.clockOut(sid, System.currentTimeMillis() + 3_600_000L)
        val shares = shiftRepo.distributeTipsForToday(50_000.0)
        assertEquals(50_000.0, shares[sid]!!, 0.01)
    }
}
