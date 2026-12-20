package org.opensourcepos.android.domain.calculator

import org.opensourcepos.android.domain.model.MenuEngineeringQuadrant
import org.opensourcepos.android.domain.model.PromoType
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.floor

// ==================== 1. CULINARY ANALYTICS & BOM SMART STOCK ====================

data class IngredientAvailability(
    val ingredientItemId: Long,
    val ingredientName: String,
    val availableQuantity: Double,
    val requiredPerPortion: Double
)

data class MenuPerformanceInput(
    val itemId: Long,
    val itemName: String,
    val category: String,
    val quantitySold: Double,
    val unitPrice: Double,
    val foodCost: Double
)

data class MenuEngineeringItem(
    val itemId: Long,
    val itemName: String,
    val category: String,
    val quantitySold: Double,
    val unitMargin: Double,
    val totalContribution: Double,
    val quadrant: MenuEngineeringQuadrant
)

object CulinaryAnalyticsCalculator {

    /**
     * Menghitung estimasi sisa porsi yang dapat dimasak berdasarkan bahan baku pembatas (BOM).
     * Mengembalikan null jika menu tidak memiliki resep.
     */
    fun estimateAvailablePortions(ingredients: List<IngredientAvailability>): Int? {
        if (ingredients.isEmpty()) return null
        var minPortions = Int.MAX_VALUE
        for (ing in ingredients) {
            if (ing.requiredPerPortion <= 0.0) continue
            val portions = floor((ing.availableQuantity.coerceAtLeast(0.0)) / ing.requiredPerPortion).toInt()
            if (portions < minPortions) minPortions = portions
        }
        return if (minPortions == Int.MAX_VALUE) null else minPortions.coerceAtLeast(0)
    }

    /**
     * Klasifikasi 4 kuadran Menu Engineering (Star, Plowhorse, Puzzle, Dog)
     * berdasarkan rata-rata popularitas (qty terjual) & rata-rata margin kontribusi per porsi.
     */
    fun classifyMenuEngineering(items: List<MenuPerformanceInput>): List<MenuEngineeringItem> {
        if (items.isEmpty()) return emptyList()
        val avgQty = items.map { it.quantitySold }.average()
        val avgMargin = items.map { (it.unitPrice - it.foodCost) }.average()

        return items.map { item ->
            val margin = TaxAndDiscountCalculator.roundMoney(item.unitPrice - item.foodCost)
            val contribution = TaxAndDiscountCalculator.roundMoney(margin * item.quantitySold)
            val highPop = item.quantitySold >= avgQty
            val highMargin = margin >= avgMargin
            val quadrant = when {
                highPop && highMargin -> MenuEngineeringQuadrant.STAR
                highPop && !highMargin -> MenuEngineeringQuadrant.PLOWHORSE
                !highPop && highMargin -> MenuEngineeringQuadrant.PUZZLE
                else -> MenuEngineeringQuadrant.DOG
            }
            MenuEngineeringItem(
                itemId = item.itemId,
                itemName = item.itemName,
                category = item.category,
                quantitySold = item.quantitySold,
                unitMargin = margin,
                totalContribution = contribution,
                quadrant = quadrant
            )
        }.sortedByDescending { it.totalContribution }
    }

    fun formatQueueCode(sequenceNumber: Int): String =
        "A-${sequenceNumber.coerceAtLeast(1).toString().padStart(3, '0')}"

    fun buildWaitlistCallMessage(storeName: String, guestName: String, queueCode: String): String =
        "Halo $guestName, antrean *$queueCode* di *$storeName* sudah dipanggil! Meja Anda sudah siap, silakan menuju area resepsionis. Terima kasih."
}

// ==================== 2. RESERVATIONS & CFD QR SVG ====================

object ReservationCalculator {

    /**
     * Mendeteksi apakah dua jadwal reservasi pada meja yang sama saling beririsan.
     */
    fun hasTimeOverlap(
        startA: Long,
        durationMinA: Int,
        startB: Long,
        durationMinB: Int
    ): Boolean {
        val endA = startA + durationMinA.coerceAtLeast(15) * 60_000L
        val endB = startB + durationMinB.coerceAtLeast(15) * 60_000L
        return startA < endB && startB < endA
    }

    fun buildReservationWhatsAppMessage(
        storeName: String,
        guestName: String,
        tableName: String,
        dateTimeText: String,
        partySize: Int,
        depositAmount: Double,
        currencySymbol: String = "Rp"
    ): String = buildString {
        appendLine("Halo *$guestName*, reservasi Anda di *$storeName* telah *TERKONFIRMASI*:")
        appendLine("• Meja: $tableName ($partySize orang)")
        appendLine("• Jadwal: $dateTimeText")
        if (depositAmount > 0.0) {
            appendLine("• DP Diterima: ${ReceiptFormatter.formatMoney(depositAmount, currencySymbol)} (otomatis memotong tagihan saat Check-In)")
        }
        append("Kami tunggu kehadirannya. Terima kasih!")
    }

    /**
     * Merender QrMatrix menjadi string SVG bersih untuk ditampilkan di halaman web CFD (/cfd).
     */
    fun renderQrMatrixToSvg(matrix: QrMatrix, quietZone: Int = 4): String {
        val total = matrix.size + quietZone * 2
        val sb = StringBuilder()
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $total $total\" shape-rendering=\"crispEdges\">")
        sb.append("<rect width=\"100%\" height=\"100%\" fill=\"#FFFFFF\"/>")
        sb.append("<path fill=\"#111827\" d=\"")
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix.get(x, y)) {
                    sb.append("M${x + quietZone},${y + quietZone}h1v1h-1z")
                }
            }
        }
        sb.append("\"/></svg>")
        return sb.toString()
    }
}

// ==================== 3. PROMO, VOUCHER & HAPPY HOUR ENGINE ====================

data class PromoCartLineInput(
    val itemId: Long,
    val category: String,
    val quantity: Double,
    val unitPrice: Double
)

data class PromoRuleInput(
    val promoId: Long,
    val name: String,
    val promoType: PromoType,
    val voucherCode: String = "",
    val discountPercent: Double = 0.0,
    val discountAmount: Double = 0.0,
    val minSpend: Double = 0.0,
    val startHour: Int = 0,
    val endHour: Int = 23,
    val buyQty: Int = 1,
    val freeQty: Int = 1,
    val targetCategory: String = "",
    val active: Boolean = true
)

data class PromoEvaluationResult(
    val promoId: Long,
    val promoName: String,
    val discountAmount: Double
)

object PromoEngineCalculator {

    /**
     * Memilih 1 promo otomatis terbaik (diskon terbesar) dari promo aktif:
     * HAPPY_HOUR, BUY_X_GET_Y, dan MIN_SPEND (mencegah tumpuk diskon berlebihan).
     */
    fun evaluateBestAutoPromo(
        lines: List<PromoCartLineInput>,
        rules: List<PromoRuleInput>,
        currentHourOfDay: Int
    ): PromoEvaluationResult? {
        if (lines.isEmpty()) return null
        val subtotal = lines.sumOf { it.unitPrice * it.quantity }
        var best: PromoEvaluationResult? = null

        for (rule in rules) {
            if (!rule.active || rule.promoType == PromoType.VOUCHER_CODE) continue
            val eligibleLines = if (rule.targetCategory.isBlank()) {
                lines
            } else {
                lines.filter { it.category.equals(rule.targetCategory, ignoreCase = true) }
            }
            if (eligibleLines.isEmpty()) continue
            val eligibleSubtotal = eligibleLines.sumOf { it.unitPrice * it.quantity }

            val discount = when (rule.promoType) {
                PromoType.HAPPY_HOUR -> {
                    val inWindow = if (rule.startHour <= rule.endHour) {
                        currentHourOfDay in rule.startHour..rule.endHour
                    } else {
                        currentHourOfDay >= rule.startHour || currentHourOfDay <= rule.endHour
                    }
                    if (!inWindow) 0.0
                    else if (rule.discountPercent > 0.0) eligibleSubtotal * (rule.discountPercent / 100.0)
                    else rule.discountAmount
                }
                PromoType.MIN_SPEND -> {
                    if (subtotal < rule.minSpend) 0.0
                    else if (rule.discountPercent > 0.0) eligibleSubtotal * (rule.discountPercent / 100.0)
                    else rule.discountAmount
                }
                PromoType.BUY_X_GET_Y -> {
                    val bundleSize = (rule.buyQty.coerceAtLeast(1) + rule.freeQty.coerceAtLeast(1))
                    eligibleLines.sumOf { line ->
                        val bundles = (line.quantity.toInt() / bundleSize)
                        bundles * rule.freeQty.coerceAtLeast(1) * line.unitPrice
                    }
                }
                PromoType.VOUCHER_CODE -> 0.0
            }

            val rounded = TaxAndDiscountCalculator.roundMoney(discount.coerceIn(0.0, subtotal))
            if (rounded > 0.0 && (best == null || rounded > best.discountAmount)) {
                best = PromoEvaluationResult(rule.promoId, rule.name, rounded)
            }
        }
        return best
    }

    /**
     * Memvalidasi 1 kode voucher kasir terhadap subtotal transaksi.
     */
    fun evaluateVoucherCode(
        cartSubtotal: Double,
        voucherCode: String,
        rules: List<PromoRuleInput>
    ): PromoEvaluationResult? {
        val code = voucherCode.trim()
        if (code.isBlank() || cartSubtotal <= 0.0) return null
        val match = rules.firstOrNull {
            it.active &&
                it.promoType == PromoType.VOUCHER_CODE &&
                it.voucherCode.equals(code, ignoreCase = true) &&
                cartSubtotal >= it.minSpend
        } ?: return null

        val raw = if (match.discountPercent > 0.0) {
            cartSubtotal * (match.discountPercent / 100.0)
        } else {
            match.discountAmount
        }
        val rounded = TaxAndDiscountCalculator.roundMoney(raw.coerceIn(0.0, cartSubtotal))
        return if (rounded > 0.0) PromoEvaluationResult(match.promoId, match.name, rounded) else null
    }
}

// ==================== 4. STAFF SHIFT & TIPS DISTRIBUTION ====================

object StaffShiftCalculator {

    fun calculateDurationMinutes(clockInMillis: Long, clockOutMillis: Long): Long =
        ((clockOutMillis - clockInMillis).coerceAtLeast(0L)) / 60_000L

    /**
     * Membagi pool tips / service charge secara proporsional berdasarkan menit kerja
     * tanpa selisih pembulatan (sisa sen diberikan ke staf pertama).
     */
    fun distributeTipsByMinutes(totalPool: Double, staffMinutes: List<Pair<Long, Long>>): Map<Long, Double> {
        val valid = staffMinutes.filter { it.second > 0L }
        if (totalPool <= 0.0 || valid.isEmpty()) return emptyMap()
        val totalMin = valid.sumOf { it.second }.toDouble()
        val poolBd = BigDecimal.valueOf(totalPool).setScale(2, RoundingMode.HALF_UP)

        val result = linkedMapOf<Long, Double>()
        var allocated = BigDecimal.ZERO
        valid.forEachIndexed { idx, (shiftId, mins) ->
            val share = if (idx == valid.lastIndex) {
                poolBd.subtract(allocated)
            } else {
                poolBd.multiply(BigDecimal.valueOf(mins))
                    .divide(BigDecimal.valueOf(totalMin), 2, RoundingMode.DOWN)
            }
            allocated = allocated.add(share)
            result[shiftId] = share.toDouble()
        }
        return result
    }
}
