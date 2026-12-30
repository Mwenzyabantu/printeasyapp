package com.example.domain

import android.content.Context
import com.example.data.OrderEntity
import java.io.File

data class CleanupResult(
    val deletedFiles: Int,
    val freedBytes: Long,
)

/**
 * Safely deletes old completed/cancelled LAN print uploads strictly confined
 * inside the app's upload directory while leaving order receipts intact.
 */
object FileCleanupManager {
    private val TERMINAL_STATUSES = setOf("completed", "cancelled")

    fun cleanupExpiredFiles(
        context: Context,
        orders: List<OrderEntity>,
        retentionHours: Int,
        includeCompletedNow: Boolean = false,
    ): CleanupResult {
        val uploadsRoot = File(context.filesDir, "lan_uploads").canonicalFile
        if (!uploadsRoot.exists()) return CleanupResult(0, 0L)

        val cutoff = System.currentTimeMillis() - (retentionHours.coerceAtLeast(1) * 3600_000L)
        val rootPrefix = uploadsRoot.path + File.separator
        var count = 0
        var bytes = 0L

        for (order in orders) {
            val path = order.filePath ?: continue
            val isTerminal = order.status in TERMINAL_STATUSES
            val expired = includeCompletedNow && isTerminal || (isTerminal && order.updatedAtMillis <= cutoff)
            if (!expired) continue
            val candidate = runCatching { File(path).canonicalFile }.getOrNull() ?: continue
            if (!candidate.path.startsWith(rootPrefix)) continue
            if (candidate.exists() && candidate.isFile) {
                val len = candidate.length()
                if (candidate.delete()) {
                    count += 1
                    bytes += len
                }
            }
        }
        return CleanupResult(deletedFiles = count, freedBytes = bytes)
    }

    fun measureUploadsUsageBytes(context: Context): Long {
        val uploadsRoot = File(context.filesDir, "lan_uploads")
        if (!uploadsRoot.exists()) return 0L
        return uploadsRoot.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
