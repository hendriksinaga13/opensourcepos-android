package org.opensourcepos.android.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.domain.export.BackupChecksumUtil
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupMetadata(
    val schemaVersion: Int,
    val createdAt: Long,
    val companyName: String,
    val sha256: String,
    val sizeBytes: Long
)

/**
 * Backup & Restore database SQLite terverifikasi (WAL checkpoint + ZIP + manifest.json + SHA-256).
 */
class BackupRestoreRepository(
    private val context: Context,
    private val db: OsposDatabase,
    private val configRepository: ConfigRepository,
    private val dbName: String = "ospos.db"
) {

    suspend fun createVerifiedBackupZip(outputStream: OutputStream): Result<BackupMetadata> =
        withContext(Dispatchers.IO) {
            runCatching {
                // Force WAL checkpoint so ospos.db contains all committed transactions
                db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
                    cursor.moveToFirst()
                }
                val dbFile = context.getDatabasePath(dbName)
                require(dbFile.exists()) { "Berkas database '$dbName' tidak ditemukan" }

                val dbBytes = dbFile.readBytes()
                val sha256 = BackupChecksumUtil.sha256Hex(dbBytes)
                val cfg = configRepository.getStoreConfig()
                val now = System.currentTimeMillis()
                val schemaVersion = db.openHelper.readableDatabase.version

                val manifest = JSONObject().apply {
                    put("app", "opensourcepos-android")
                    put("schema_version", schemaVersion)
                    put("created_at", now)
                    put("company_name", cfg.companyName)
                    put("db_file", dbName)
                    put("sha256", sha256)
                    put("size_bytes", dbBytes.size)
                }.toString(2)

                ZipOutputStream(outputStream).use { zip ->
                    zip.putNextEntry(ZipEntry("manifest.json"))
                    zip.write(manifest.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()

                    zip.putNextEntry(ZipEntry(dbName))
                    zip.write(dbBytes)
                    zip.closeEntry()
                }

                BackupMetadata(
                    schemaVersion = schemaVersion,
                    createdAt = now,
                    companyName = cfg.companyName,
                    sha256 = sha256,
                    sizeBytes = dbBytes.size.toLong()
                )
            }
        }

    suspend fun verifyAndRestoreBackupZip(
        inputStream: InputStream,
        maxSupportedSchemaVersion: Int = 3
    ): Result<BackupMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            var manifestText: String? = null
            var dbBytes: ByteArray? = null

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val buf = ByteArrayOutputStream()
                    zis.copyTo(buf)
                    when (entry.name) {
                        "manifest.json" -> manifestText = buf.toString(Charsets.UTF_8.name())
                        dbName -> dbBytes = buf.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val rawManifest = manifestText ?: throw IllegalArgumentException("Arsip backup tidak memiliki manifest.json")
            val rawDb = dbBytes ?: throw IllegalArgumentException("Arsip backup tidak memiliki berkas $dbName")

            val json = JSONObject(rawManifest)
            val schemaVersion = json.optInt("schema_version", -1)
            val expectedSha = json.optString("sha256", "")
            val companyName = json.optString("company_name", "")
            val createdAt = json.optLong("created_at", 0L)

            require(schemaVersion in 1..maxSupportedSchemaVersion) {
                "Versi skema backup ($schemaVersion) tidak didukung (maks: $maxSupportedSchemaVersion)"
            }
            require(BackupChecksumUtil.verifySha256(rawDb, expectedSha)) {
                "Verifikasi checksum SHA-256 gagal! Berkas backup rusak atau telah diubah."
            }

            // Close active Room connection & create safety backup before overwriting
            val dbFile = context.getDatabasePath(dbName)
            val backupBeforeRestore = File(dbFile.parentFile, "$dbName.pre_restore.bak")
            OsposDatabase.resetInstance()
            if (dbFile.exists()) {
                dbFile.copyTo(backupBeforeRestore, overwrite = true)
            }
            // Clean WAL / SHM sidecars
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()

            dbFile.parentFile?.mkdirs()
            dbFile.writeBytes(rawDb)

            BackupMetadata(
                schemaVersion = schemaVersion,
                createdAt = createdAt,
                companyName = companyName,
                sha256 = expectedSha,
                sizeBytes = rawDb.size.toLong()
            )
        }
    }
}
