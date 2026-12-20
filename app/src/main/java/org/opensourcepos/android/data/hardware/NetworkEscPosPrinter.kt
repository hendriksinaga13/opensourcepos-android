package org.opensourcepos.android.data.hardware

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.domain.calculator.EscPosCommandBuilder
import org.opensourcepos.android.domain.calculator.KotTicketData
import org.opensourcepos.android.domain.calculator.ReceiptData
import org.opensourcepos.android.domain.model.PrinterConnectionType
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Driver printer thermal ESC/POS jaringan (LAN / Wi-Fi) via raw TCP/IP Socket (default port 9100).
 */
class NetworkEscPosPrinter {

    suspend fun printBytes(
        host: String,
        port: Int = 9100,
        data: ByteArray,
        timeoutMs: Int = 5_000
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (host.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Alamat IP printer jaringan belum diisi"))
        }
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host.trim(), port.coerceIn(1, 65535)), timeoutMs)
                socket.soTimeout = timeoutMs
                socket.getOutputStream().use { out ->
                    out.write(data)
                    out.flush()
                }
            }
        }
    }
}

/**
 * Router multi-printer yang mengarahkan cetak struk ke Receipt Printer
 * dan cetak tiket dapur ke Kitchen Printer (Bluetooth maupun Network TCP/IP).
 */
class PrinterRouter(
    private val bluetoothPrinter: BluetoothEscPosPrinter,
    private val networkPrinter: NetworkEscPosPrinter,
    private val configRepository: ConfigRepository
) {

    suspend fun printReceipt(receipt: ReceiptData): Result<String> {
        val cfg = configRepository.getStoreConfig()
        val type = PrinterConnectionType.fromCode(cfg.receiptPrinterType)
        val bytes = EscPosCommandBuilder.buildReceiptBytes(receipt, cfg.btPaperWidthMm)
        return when (type) {
            PrinterConnectionType.NONE -> Result.failure(IllegalStateException("Printer struk tidak aktif"))
            PrinterConnectionType.BLUETOOTH -> {
                bluetoothPrinter.printBytes(cfg.btPrinterAddress, bytes)
                    .map { "Struk dicetak ke BT ${cfg.btPrinterName}" }
            }
            PrinterConnectionType.NETWORK_TCP -> {
                networkPrinter.printBytes(cfg.receiptNetHost, cfg.receiptNetPort, bytes)
                    .map { "Struk dicetak ke ${cfg.receiptNetHost}:${cfg.receiptNetPort}" }
            }
        }
    }

    suspend fun testPrintReceipt(): Result<String> {
        val cfg = configRepository.getStoreConfig()
        val type = PrinterConnectionType.fromCode(cfg.receiptPrinterType)
        val bytes = EscPosCommandBuilder.buildTestPrintBytes(cfg.companyName, cfg.btPaperWidthMm)
        return when (type) {
            PrinterConnectionType.NONE -> Result.failure(IllegalStateException("Printer struk tidak aktif"))
            PrinterConnectionType.BLUETOOTH -> {
                bluetoothPrinter.printBytes(cfg.btPrinterAddress, bytes)
                    .map { "Test print struk terkirim ke BT ${cfg.btPrinterName}" }
            }
            PrinterConnectionType.NETWORK_TCP -> {
                networkPrinter.printBytes(cfg.receiptNetHost, cfg.receiptNetPort, bytes)
                    .map { "Test print struk terkirim ke ${cfg.receiptNetHost}:${cfg.receiptNetPort}" }
            }
        }
    }

    suspend fun printKot(kot: KotTicketData): Result<String> {
        val cfg = configRepository.getStoreConfig()
        val type = PrinterConnectionType.fromCode(cfg.kitchenPrinterType)
        val bytes = EscPosCommandBuilder.buildKotBytes(kot, cfg.kitchenPaperWidthMm)
        return when (type) {
            PrinterConnectionType.NONE -> Result.failure(IllegalStateException("Printer dapur belum dikonfigurasi"))
            PrinterConnectionType.BLUETOOTH -> {
                bluetoothPrinter.printBytes(cfg.kitchenBtAddress, bytes)
                    .map { "KOT #${kot.kotNumber} dicetak ke BT ${cfg.kitchenBtName}" }
            }
            PrinterConnectionType.NETWORK_TCP -> {
                networkPrinter.printBytes(cfg.kitchenNetHost, cfg.kitchenNetPort, bytes)
                    .map { "KOT #${kot.kotNumber} dicetak ke ${cfg.kitchenNetHost}:${cfg.kitchenNetPort}" }
            }
        }
    }

    suspend fun testPrintKitchen(): Result<String> {
        val cfg = configRepository.getStoreConfig()
        val type = PrinterConnectionType.fromCode(cfg.kitchenPrinterType)
        val bytes = EscPosCommandBuilder.buildTestPrintBytes("${cfg.companyName} - DAPUR", cfg.kitchenPaperWidthMm)
        return when (type) {
            PrinterConnectionType.NONE -> Result.failure(IllegalStateException("Printer dapur belum diaktifkan"))
            PrinterConnectionType.BLUETOOTH -> {
                bluetoothPrinter.printBytes(cfg.kitchenBtAddress, bytes)
                    .map { "Test print dapur terkirim ke BT ${cfg.kitchenBtName}" }
            }
            PrinterConnectionType.NETWORK_TCP -> {
                networkPrinter.printBytes(cfg.kitchenNetHost, cfg.kitchenNetPort, bytes)
                    .map { "Test print dapur terkirim ke ${cfg.kitchenNetHost}:${cfg.kitchenNetPort}" }
            }
        }
    }
}
