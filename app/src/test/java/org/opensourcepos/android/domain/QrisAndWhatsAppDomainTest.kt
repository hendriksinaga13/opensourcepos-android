package org.opensourcepos.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.domain.calculator.QrMatrixEncoder
import org.opensourcepos.android.domain.calculator.QrisDynamicGenerator
import org.opensourcepos.android.domain.calculator.ReceiptData
import org.opensourcepos.android.domain.calculator.ReceiptLineItem
import org.opensourcepos.android.domain.calculator.ReceiptPaymentItem
import org.opensourcepos.android.domain.calculator.WhatsAppReceiptHelper

class QrisAndWhatsAppDomainTest {

    @Test
    fun crc16CcittMatchesStandardVector() {
        // Standard CRC-16/CCITT-FALSE check value for "123456789" is 0x29B1
        assertEquals("29B1", QrisDynamicGenerator.crc16Ccitt("123456789"))
    }

    @Test
    fun generateDynamicQrisConvertsStaticToDynamicWithAmountAndValidCrc() {
        // Build a valid static QRIS payload
        val staticBody = "00020101021126280014ID.CO.QRIS.WWW01061234565204581253033605802ID5916WARUNG NUSANTARA6007JAKARTA6304"
        val staticQris = staticBody + QrisDynamicGenerator.crc16Ccitt(staticBody)
        assertTrue(QrisDynamicGenerator.isValidQrisPayload(staticQris))
        assertEquals("WARUNG NUSANTARA", QrisDynamicGenerator.extractMerchantName(staticQris))

        // Convert to dynamic QRIS for Rp45.000
        val dynamicQris = QrisDynamicGenerator.generateDynamicQris(staticQris, 45_000.0)
        assertTrue(QrisDynamicGenerator.isValidQrisPayload(dynamicQris))
        assertTrue(dynamicQris.contains("010212")) // Dynamic initiation
        assertTrue(dynamicQris.contains("540545000")) // Tag 54, length 05, value 45000
        assertFalse(dynamicQris.contains("010211"))

        // Tampered payload fails CRC16 check
        val tampered = dynamicQris.dropLast(1) + if (dynamicQris.last() == '0') '1' else '0'
        assertFalse(QrisDynamicGenerator.isValidQrisPayload(tampered))
    }

    @Test
    fun qrMatrixEncoderEncodesLongQrisPayloadWithValidFinderPatterns() {
        val sampleDynamicQris =
            "00020101021226610014COM.GO-JEK.WWW01189360091431234567890210G1234567890303UMI51440014ID.CO.QRIS.WWW0215ID10200123456780303UMI5204581253033605405450005802ID5916WARUNG NUSANTARA6007JAKARTA6105101106304ABCD"
        val matrix = QrMatrixEncoder.encode(sampleDynamicQris)
        // ~205 bytes in Byte mode ECC-L fits in Version 9 (size 53) or higher
        assertTrue(matrix.size >= 49)
        assertEquals(matrix.size * matrix.size, matrix.modules.size)
        // Top-left finder center (3,3) is dark, separator (7,3) is light
        assertTrue(matrix.get(3, 3))
        assertFalse(matrix.get(7, 3))
        // Top-right finder center (size-4, 3) is dark
        assertTrue(matrix.get(matrix.size - 4, 3))
        // Bottom-left finder center (3, size-4) is dark
        assertTrue(matrix.get(3, matrix.size - 4))
    }

    @Test
    fun whatsAppHelperNormalizesIndonesianNumbersAndFormatsReceipt() {
        assertEquals("628123456789", WhatsAppReceiptHelper.normalizeIndonesianPhone("0812-3456-789"))
        assertEquals("628123456789", WhatsAppReceiptHelper.normalizeIndonesianPhone("+62 812 3456 789"))
        assertEquals("628123456789", WhatsAppReceiptHelper.normalizeIndonesianPhone("8123456789"))

        val receipt = ReceiptData(
            companyName = "Warung Nusantara",
            companyAddress = "Jl. Merdeka 10",
            companyPhone = "08123456789",
            receiptHeader = "",
            receiptFooter = "Terima kasih!",
            currencySymbol = "Rp",
            saleId = 25L,
            invoiceNumber = "POS-25",
            saleTimeMillis = 1_700_000_000_000L,
            cashierName = "Kasir",
            customerName = "Budi",
            saleTypeLabel = "Penjualan",
            items = listOf(
                ReceiptLineItem("Ayam Geprek", 2.0, 22_000.0, 0.0, 44_000.0, "Pedas", "Sambal pisah")
            ),
            subtotal = 44_000.0,
            totalDiscount = 0.0,
            totalTax = 4_400.0,
            grandTotal = 48_400.0,
            payments = listOf(ReceiptPaymentItem("Transfer/QRIS", 48_400.0)),
            changeDue = 0.0,
            amountDue = 0.0,
            orderTypeLabel = "Dine-In"
        )
        val text = WhatsAppReceiptHelper.formatWhatsAppText(receipt)
        assertTrue(text.contains("*WARUNG NUSANTARA*"))
        assertTrue(text.contains("Ayam Geprek"))
        assertTrue(text.contains("Pedas"))
        assertTrue(text.contains("*TOTAL:"))

        val uri = WhatsAppReceiptHelper.buildWhatsAppUri("0812-999-888", text)
        assertTrue(uri.startsWith("https://wa.me/62812999888?text="))
    }
}
