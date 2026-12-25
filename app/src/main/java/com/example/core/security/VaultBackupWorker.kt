package com.example.core.security

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.VaultBackupSchedule
import com.example.core.network.LocalNetworkAccess
import com.example.core.network.SendOutcome
import com.example.core.network.TransferClient
import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.DiscoveryChannel
import com.example.core.protocol.FluxProtocol
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.first
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object VaultBackupArchive {

    /**
     * Packages encrypted `.enc` vault blobs and `index.json` into a timestamped ZIP
     * without ever decrypting user files or exporting internal test key material.
     */
    fun createEncryptedZip(context: Context): File? {
        val appContext = context.applicationContext
        val vaultDir = File(appContext.filesDir, "kiradrop_vault")
        if (!vaultDir.exists()) return null

        val files = vaultDir.listFiles()?.filter { f ->
            f.isFile && (f.name.endsWith(".enc") || f.name == "index.json")
        }.orEmpty()
        if (files.isEmpty()) return null

        val outDir = File(appContext.cacheDir, "vault_backups").apply { mkdirs() }
        // Clean older staged backups before creating a fresh snapshot
        outDir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val zipFile = File(outDir, "kiradrop_vault_backup_$stamp.zip")
        return runCatching {
            ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
                files.forEach { entryFile ->
                    zos.putNextEntry(ZipEntry(entryFile.name))
                    entryFile.inputStream().buffered().use { input ->
                        input.copyTo(zos, 16 * 1024)
                    }
                    zos.closeEntry()
                }
                zos.finish()
            }
            zipFile
        }.getOrElse {
            zipFile.delete()
            null
        }
    }
}

class VaultBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!LocalNetworkAccess.isGranted(applicationContext)) {
            return Result.retry()
        }
        val repo = SettingsRepository(applicationContext)
        val settings = repo.settingsFlow.first()
        if (settings.vaultBackupSchedule == VaultBackupSchedule.OFF) return Result.success()
        if (settings.vaultBackupTargetUrl.isBlank()) return Result.success()

        val zipFile = VaultBackupArchive.createEncryptedZip(applicationContext) ?: return Result.success()
        val parsed = runCatching { Uri.parse(settings.vaultBackupTargetUrl) }.getOrNull() ?: return Result.failure()
        val peer = PeerDevice(
            id = settings.vaultBackupTargetFp.ifBlank { settings.vaultBackupTargetUrl },
            alias = settings.vaultBackupTargetAlias.ifBlank { "Trusted Companion" },
            ip = parsed.host.orEmpty(),
            port = if (parsed.port > 0) parsed.port else FluxProtocol.DEFAULT_PORT,
            protocol = parsed.scheme ?: "http",
            deviceModel = "Backup Companion",
            deviceType = DevicePlatform.DESKTOP,
            fingerprint = settings.vaultBackupTargetFp,
            channel = DiscoveryChannel.MANUAL,
        )
        if (peer.ip.isBlank()) return Result.failure()

        val item = QueuedItem(
            name = zipFile.name,
            mimeType = "application/zip",
            sizeBytes = zipFile.length(),
            kind = QueuedItemKind.FILE,
            uriString = Uri.fromFile(zipFile).toString(),
        )
        val selfFp = repo.getOrCreateFingerprint { "kiradrop-backup" }
        val outcome = TransferClient(applicationContext).sendItems(
            peer = peer,
            items = listOf(item),
            settings = settings,
            selfFingerprint = selfFp,
            onTransferUpdate = {},
            onTransferFinished = {},
        )
        return when (outcome) {
            is SendOutcome.Success -> {
                repo.updateVaultBackupLastMs(System.currentTimeMillis())
                Result.success()
            }
            is SendOutcome.Failed -> Result.retry()
            is SendOutcome.PinRequired -> Result.failure()
        }
    }
}

object VaultBackupScheduler {
    private const val UNIQUE_WORK_NAME = "kiradrop_vault_auto_backup"

    fun syncSchedule(context: Context, schedule: VaultBackupSchedule) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        if (schedule == VaultBackupSchedule.OFF) {
            runCatching { wm.cancelUniqueWork(UNIQUE_WORK_NAME) }
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<VaultBackupWorker>(
            schedule.intervalHours,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .build()
        runCatching {
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
