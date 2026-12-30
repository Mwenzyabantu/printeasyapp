package com.printeasy.desktop.data

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Granular shop-owner-controlled privileges for Staff accounts.
 * Owners can grant ALL access (mirroring Owner UI) or toggle individual privileges.
 * Staff accounts are never allowed to open or edit this privilege matrix.
 */
@Serializable
enum class StaffPrivilege(val label: String, val description: String) {
    VIEW_ORDERS("Orders Queue", "See incoming orders and pickup codes"),
    MANAGE_ORDERS("Manage Orders", "Accept, quote, update status, and complete jobs"),
    PRINT_DOCUMENTS("Print Studio & Printers", "Open files, configure print settings, and print"),
    FILE_MANAGER("File Manager", "Browse, preview, search, and tag stored documents"),
    SYNC_WITH_PHONE("Phone ↔ Desktop Sync", "Transfer files and monitor paired phone status"),
    CUSTOMER_CHAT("Customer Chat", "Reply to customer order messages"),
    SUPPLIES("Supplies Inventory", "View and update paper, toner, and stock counts"),
    FINANCE("Finance & Revenue", "View earnings, cashflow charts, and log expenses"),
    EDIT_PRICING_SHOP("Shop Settings & Pricing", "Edit B&W/color rates, services, and hours"),
    DELETE_OR_REFUND("Cancel / Delete / Refund", "Delete files, cancel orders, or issue refunds"),
    COPILOT_AUTOPILOT("Copilot Autopilot", "Allow PrintEasy Copilot to auto-run print jobs");

    companion object {
        val defaultStaffPrivileges: Set<StaffPrivilege> = setOf(
            VIEW_ORDERS,
            MANAGE_ORDERS,
            PRINT_DOCUMENTS,
            FILE_MANAGER,
            CUSTOMER_CHAT,
            SUPPLIES,
        )
    }
}

@Serializable
data class StaffMemberPrivilegeProfile(
    val staffId: String = UUID.randomUUID().toString(),
    val displayName: String,
    val email: String = "",
    val fullOwnerAccess: Boolean = false,
    val privileges: Set<StaffPrivilege> = StaffPrivilege.defaultStaffPrivileges,
) {
    fun has(privilege: StaffPrivilege): Boolean = fullOwnerAccess || privilege in privileges
}

@Serializable
enum class SyncConnectionMode(val label: String) {
    LAN_WIFI("Same Wi-Fi / Hotspot (Fast & Free)"),
    MOBILE_DATA_RELAY("Mobile Network (Uses Data Bundle)"),
    DISCONNECTED("Not Connected"),
}

@Serializable
data class DesktopFileRecord(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val storedPath: String,
    val mimeType: String = "application/pdf",
    val fileSizeBytes: Long = 0L,
    val totalPages: Int = 0,
    val bwPages: Int = 0,
    val colorPages: Int = 0,
    val source: String = "desktop", // mobile_sync | lan | online | walk_in | desktop
    val senderName: String = "",
    val recipientName: String = "",
    val pickupCode: String = "",
    val isSynced: Boolean = false,
    val syncedPeerName: String = "",
    val isMarked: Boolean = false,
    val notes: String = "",
    val receivedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class DesktopOrderRecord(
    val id: String = UUID.randomUUID().toString(),
    val pickupCode: String,
    val customerName: String,
    val fileName: String,
    val filePath: String = "",
    val source: String = "online", // online | lan | walk_in | mobile_sync
    val status: String = "requested", // requested | quoted | printing | ready_for_pickup | completed | cancelled
    val bwPages: Int = 1,
    val colorPages: Int = 0,
    val copies: Int = 1,
    val totalZmw: Double = 0.0,
    val note: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class PairedDeviceRecord(
    val deviceId: String,
    val deviceName: String,
    val lastIpAddress: String = "",
    val connectionMode: String = SyncConnectionMode.LAN_WIFI.name,
    val lastSeenAtMillis: Long = System.currentTimeMillis(),
    val filesReceivedCount: Int = 0,
)

@Serializable
data class SyncEventRecord(
    val id: String = UUID.randomUUID().toString(),
    val type: String, // paired | file_received | file_sent | order_updated | warning
    val message: String,
    val timestampMs: Long = System.currentTimeMillis(),
)
