package org.opensourcepos.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.data.local.ProductImageStorage
import org.opensourcepos.android.data.remote.WaiterLanStateManager
import org.opensourcepos.android.domain.calculator.CulinaryAnalyticsCalculator
import org.opensourcepos.android.domain.calculator.IngredientAvailability
import org.opensourcepos.android.domain.calculator.MenuPerformanceInput
import org.opensourcepos.android.domain.calculator.OneTimePinEngine
import org.opensourcepos.android.domain.calculator.PromoCartLineInput
import org.opensourcepos.android.domain.calculator.PromoEngineCalculator
import org.opensourcepos.android.domain.calculator.PromoRuleInput
import org.opensourcepos.android.domain.calculator.QrMatrixEncoder
import org.opensourcepos.android.domain.calculator.ReservationCalculator
import org.opensourcepos.android.domain.calculator.StaffShiftCalculator
import org.opensourcepos.android.domain.model.MenuEngineeringQuadrant
import org.opensourcepos.android.domain.model.PromoType

class EnterpriseV5DomainTest {

    @Test
    fun bomPortionEstimationUsesLimitingIngredient() {
        val portions = CulinaryAnalyticsCalculator.estimateAvailablePortions(
            listOf(
                IngredientAvailability(1L, "Beras", availableQuantity = 5.0, requiredPerPortion = 0.25), // 20
                IngredientAvailability(2L, "Telur", availableQuantity = 7.0, requiredPerPortion = 1.0),  // 7 (limiting)
                IngredientAvailability(3L, "Minyak", availableQuantity = 2.0, requiredPerPortion = 0.05) // 40
            )
        )
        assertEquals(7, portions)
        assertNull(CulinaryAnalyticsCalculator.estimateAvailablePortions(emptyList()))
    }

    @Test
    fun menuEngineeringClassifiesAllFourQuadrants() {
        val classified = CulinaryAnalyticsCalculator.classifyMenuEngineering(
            listOf(
                MenuPerformanceInput(1L, "Star Menu", "Makanan", 100.0, 50_000.0, 15_000.0),      // High qty, high margin
                MenuPerformanceInput(2L, "Plowhorse Menu", "Minuman", 100.0, 15_000.0, 12_000.0), // High qty, low margin
                MenuPerformanceInput(3L, "Puzzle Menu", "Steak", 10.0, 90_000.0, 30_000.0),       // Low qty, high margin
                MenuPerformanceInput(4L, "Dog Menu", "Snack", 10.0, 12_000.0, 10_000.0)           // Low qty, low margin
            )
        )
        assertEquals(MenuEngineeringQuadrant.STAR, classified.first { it.itemId == 1L }.quadrant)
        assertEquals(MenuEngineeringQuadrant.PLOWHORSE, classified.first { it.itemId == 2L }.quadrant)
        assertEquals(MenuEngineeringQuadrant.PUZZLE, classified.first { it.itemId == 3L }.quadrant)
        assertEquals(MenuEngineeringQuadrant.DOG, classified.first { it.itemId == 4L }.quadrant)
    }

    @Test
    fun reservationOverlapAndQrSvgRenderCorrectly() {
        val base = 1_700_000_000_000L
        assertTrue(ReservationCalculator.hasTimeOverlap(base, 120, base + 60 * 60_000L, 120))
        assertFalse(ReservationCalculator.hasTimeOverlap(base, 120, base + 120 * 60_000L, 120))

        val svg = ReservationCalculator.renderQrMatrixToSvg(QrMatrixEncoder.encode("https://pos.local/cfd"))
        assertTrue(svg.startsWith("<svg ") && svg.endsWith("</svg>"))
    }

    @Test
    fun promoEnginePicksBestAutoPromoWithoutStackingAndValidatesVoucher() {
        val lines = listOf(
            PromoCartLineInput(1L, "Minuman", 2.0, 25_000.0), // 50k
            PromoCartLineInput(2L, "Makanan", 1.0, 40_000.0)  // 40k (subtotal 90k)
        )
        val rules = listOf(
            PromoRuleInput(1L, "Happy Hour 15%", PromoType.HAPPY_HOUR, discountPercent = 15.0, startHour = 14, endHour = 17, targetCategory = "Minuman"), // 7.5k
            PromoRuleInput(2L, "Beli 1 Gratis 1 Minuman", PromoType.BUY_X_GET_Y, buyQty = 1, freeQty = 1, targetCategory = "Minuman"), // 25k (best!)
            PromoRuleInput(3L, "Voucher 10rb", PromoType.VOUCHER_CODE, voucherCode = "HEMAT10", discountAmount = 10_000.0, minSpend = 50_000.0)
        )
        val best = PromoEngineCalculator.evaluateBestAutoPromo(lines, rules, currentHourOfDay = 15)
        assertNotNull(best)
        assertEquals(2L, best!!.promoId)
        assertEquals(25_000.0, best.discountAmount, 0.01)

        val voucher = PromoEngineCalculator.evaluateVoucherCode(90_000.0, "hemat10", rules)
        assertNotNull(voucher)
        assertEquals(10_000.0, voucher!!.discountAmount, 0.01)
    }

    @Test
    fun staffTipsDistributionPreservesExactTotalAndTotpVerifies() {
        val dist = StaffShiftCalculator.distributeTipsByMinutes(100_000.0, listOf(1L to 120L, 2L to 120L, 3L to 120L))
        assertEquals(3, dist.size)
        assertEquals(100_000.0, dist.values.sum(), 0.001)

        val secret = "JBSWY3DPEHPK3PXP"
        val nowSec = 1_700_000_000L
        val code = OneTimePinEngine.generateTotp(secret, nowSec, 60L)
        assertEquals(6, code.length)
        assertNotNull(OneTimePinEngine.verifyTotpWithWindow(secret, code, nowSec, 60L))
        assertNull(OneTimePinEngine.verifyTotpWithWindow(secret, "000000", nowSec, 60L))
    }

    @Test
    fun productCenterCropAndWaiterSessionWorkCorrectly() {
        val crop = ProductImageStorage.computeCenterCropRect(1200, 800)
        assertEquals(200, crop.left)
        assertEquals(0, crop.top)
        assertEquals(800, crop.size)

        val mgr = WaiterLanStateManager()
        val s = mgr.createSession(1L, "Andi")
        assertNotNull(mgr.validateToken(s.token))
        mgr.requestBill(3L, "Meja 3", "Andi")
        assertEquals(1, mgr.billRequests.value.size)
        mgr.dismissBillRequest(3L)
        assertTrue(mgr.billRequests.value.isEmpty())
    }
}
