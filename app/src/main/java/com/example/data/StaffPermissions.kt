package com.example.data

import android.content.Context

/**
 * Granular shop-owner-controlled privileges for Staff accounts on Android.
 * Staff see the same workspace layout as the Shop Owner — only disabled privileges are hidden/locked.
 * Staff accounts cannot view or modify this configuration.
 */
enum class ShopStaffPrivilege(val key: String, val label: String, val description: String) {
    VIEW_ORDERS("view_orders", "Orders Queue", "See incoming orders and pickup codes"),
    FILE_MANAGER("file_manager", "File Manager", "Browse, preview, mark, and search documents"),
    COUNTER_LAN("counter_lan", "Shop Wi-Fi Server", "Start/stop LAN server and show QR code"),
    SUPPLIES("supplies", "Supplies Inventory", "View and update stock counts"),
    DESKTOP_SYNC("desktop_sync", "Desktop Sync", "Send & sync documents with paired Windows PC"),
    FINANCE("finance", "Finance & Revenue", "See earnings, expenses, and cashflow reports"),
    SHOP_SETTINGS("shop_settings", "My Shop & Pricing", "Edit B&W/color rates, hours, and services"),
    DELETE_CANCEL("delete_cancel", "Cancel / Delete", "Cancel orders or delete local file copies"),
    COPILOT_AUTOPILOT("copilot_autopilot", "Copilot Autopilot", "Allow automated Copilot actions");

    companion object {
        val DEFAULT_STAFF: Set<ShopStaffPrivilege> = setOf(
            VIEW_ORDERS,
            FILE_MANAGER,
            COUNTER_LAN,
            SUPPLIES,
        )
    }
}

data class StaffPrivilegeState(
    val fullOwnerAccess: Boolean = false,
    val privileges: Set<ShopStaffPrivilege> = ShopStaffPrivilege.DEFAULT_STAFF,
) {
    fun has(priv: ShopStaffPrivilege): Boolean = fullOwnerAccess || priv in privileges
}

object StaffPrivilegeStore {
    private const val PREFS = "print_easy_staff_privileges"
    private const val KEY_FULL_ACCESS = "full_owner_access"
    private const val KEY_GRANTED = "granted_privileges"

    fun load(context: Context): StaffPrivilegeState {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val full = p.getBoolean(KEY_FULL_ACCESS, false)
        val raw = p.getStringSet(KEY_GRANTED, null)
        val set = if (raw == null) {
            ShopStaffPrivilege.DEFAULT_STAFF
        } else {
            ShopStaffPrivilege.entries.filter { it.key in raw }.toSet()
        }
        return StaffPrivilegeState(fullOwnerAccess = full, privileges = set)
    }

    fun save(context: Context, state: StaffPrivilegeState) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FULL_ACCESS, state.fullOwnerAccess)
            .putStringSet(KEY_GRANTED, state.privileges.map { it.key }.toSet())
            .apply()
    }
}
