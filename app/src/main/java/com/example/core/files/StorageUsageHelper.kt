package com.example.core.files

import android.content.Context
import java.io.File

data class StorageUsageBreakdown(
    val cacheBytes: Long = 0L,
    val meshMediaBytes: Long = 0L,
    val vaultBytes: Long = 0L,
) {
    val totalReclaimableBytes: Long get() = cacheBytes + meshMediaBytes
}

/**
 * Inspects local app-private storage used by temporary transfer ZIPs, mesh media, and Vault files.
 */
object StorageUsageHelper {

    fun inspect(context: Context): StorageUsageBreakdown = StorageUsageBreakdown(
        cacheBytes = dirSize(context.cacheDir),
        meshMediaBytes = dirSize(File(context.filesDir, "mesh_media")),
        vaultBytes = dirSize(File(context.filesDir, "vault_encrypted")),
    )

    fun clearReclaimable(context: Context): Long {
        val before = dirSize(context.cacheDir)
        runCatching {
            context.cacheDir.listFiles()?.forEach { child ->
                if (child.isDirectory) child.deleteRecursively() else child.delete()
            }
        }
        return (before - dirSize(context.cacheDir)).coerceAtLeast(0L)
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
