package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.ConfigKeys
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.OneTimePinEntity
import org.opensourcepos.android.data.local.entity.SecurityAuditLogEntity
import org.opensourcepos.android.domain.calculator.OneTimePinEngine
import org.opensourcepos.android.domain.model.SensitiveActionType

/**
 * Repository Keamanan Anti-Fraud:
 * - Batch PIN Sekali Pakai (burn-after-use)
 * - Offline TOTP RFC-6238 dengan kunci anti-replay
 * - Pencatatan permanen ke ospos_security_audit_logs
 */
class SecurityRepository(
    private val db: OsposDatabase,
    private val configRepository: ConfigRepository
) {
    private val dao = db.securityAuditDao()

    fun observeUnusedBatchPins(): Flow<List<OneTimePinEntity>> = dao.observeUnusedBatchPins()

    fun observeAuditLogs(): Flow<List<SecurityAuditLogEntity>> = dao.observeAuditLogs()

    suspend fun ensureTotpSecret(): String {
        val cfg = configRepository.getStoreConfig()
        if (cfg.securityTotpSecret.isNotBlank()) return cfg.securityTotpSecret
        val secret = OneTimePinEngine.generateBase32Secret()
        db.coreDao().upsertConfig(listOf(AppConfigEntity(ConfigKeys.SECURITY_TOTP_SECRET, secret)))
        return secret
    }

    suspend fun rotateTotpSecret(): String {
        val secret = OneTimePinEngine.generateBase32Secret()
        db.coreDao().upsertConfig(listOf(AppConfigEntity(ConfigKeys.SECURITY_TOTP_SECRET, secret)))
        return secret
    }

    /**
     * Membangkitkan N PIN 6-digit sekali pakai baru.
     * Plaintext dikembalikan sekali saja ke Owner (yang tersimpan di DB hanya SHA-256 hash).
     */
    suspend fun generateBatchOneTimePins(count: Int = 5): List<String> = db.withTransaction {
        val generated = mutableListOf<String>()
        repeat(count.coerceIn(1, 20)) {
            val pin = OneTimePinEngine.generateRandom6DigitPin()
            val hash = OneTimePinEngine.sha256Hex("BATCH:$pin")
            val preview = "${pin.take(2)}••${pin.takeLast(2)}"
            val id = dao.insertPin(
                OneTimePinEntity(
                    pinHash = hash,
                    pinPreview = preview,
                    pinType = "BATCH_PIN",
                    used = 0
                )
            )
            if (id > 0L) generated += pin
        }
        generated
    }

    /**
     * Memverifikasi PIN Sekali Pakai (Batch PIN atau Offline TOTP), langsung membakarnya
     * agar tidak bisa dipakai ulang, dan mencatat aksi ke Security Audit Log secara atomik.
     */
    suspend fun verifyAndConsumePin(
        inputCode: String,
        actionType: SensitiveActionType,
        employeeId: Long,
        employeeName: String,
        reason: String,
        amountAffected: Double = 0.0,
        referenceNote: String = "",
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): Result<String> = runCatching {
        val cleanCode = inputCode.trim()
        require(cleanCode.length == 6 && cleanCode.all { it.isDigit() }) {
            "Masukkan 6 digit PIN Sekali Pakai"
        }
        require(reason.isNotBlank()) { "Alasan wajib diisi untuk Audit Log" }

        val cfg = configRepository.getStoreConfig()
        db.withTransaction {
            // 1. Cek Batch One-Time PIN aktif
            val batchHash = OneTimePinEngine.sha256Hex("BATCH:$cleanCode")
            val batchRecord = dao.findPinByHash(batchHash)
            if (batchRecord != null) {
                require(batchRecord.used == 0) { "PIN Sekali Pakai ini sudah pernah digunakan (hangus)!" }
                dao.markPinUsed(batchRecord.pinId, employeeName, actionType.code)
                dao.insertAuditLog(
                    SecurityAuditLogEntity(
                        actionType = actionType.code,
                        employeeId = employeeId,
                        employeeName = employeeName,
                        reason = reason.trim(),
                        amountAffected = amountAffected,
                        approvalMethod = "BATCH_PIN (${batchRecord.pinPreview})",
                        referenceNote = referenceNote.trim()
                    )
                )
                return@withTransaction "Disetujui via Batch PIN Sekali Pakai"
            }

            // 2. Cek Offline TOTP (RFC-6238) + Anti-Replay
            val secret = cfg.securityTotpSecret
            val matchedStep = OneTimePinEngine.verifyTotpWithWindow(secret, cleanCode, nowEpochSeconds)
                ?: throw IllegalArgumentException("PIN Sekali Pakai / TOTP tidak valid atau sudah kedaluwarsa")

            val replayKey = OneTimePinEngine.sha256Hex("TOTP:$matchedStep:$cleanCode")
            if (dao.findPinByHash(replayKey) != null) {
                throw IllegalStateException("Kode TOTP ini sudah pernah digunakan (anti-replay)!")
            }
            dao.insertPin(
                OneTimePinEntity(
                    pinHash = replayKey,
                    pinPreview = "TOTP",
                    pinType = "TOTP_CONSUMED",
                    used = 1,
                    usedByEmployeeName = employeeName,
                    usedForAction = actionType.code,
                    usedAt = System.currentTimeMillis()
                )
            )
            dao.insertAuditLog(
                SecurityAuditLogEntity(
                    actionType = actionType.code,
                    employeeId = employeeId,
                    employeeName = employeeName,
                    reason = reason.trim(),
                    amountAffected = amountAffected,
                    approvalMethod = "OFFLINE_TOTP",
                    referenceNote = referenceNote.trim()
                )
            )
            "Disetujui via Offline TOTP"
        }
    }
}
