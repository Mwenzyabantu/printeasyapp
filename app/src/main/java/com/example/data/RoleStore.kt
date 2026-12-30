package com.example.data

import android.content.Context

enum class AppRole(val key: String) {
    CUSTOMER("customer"),
    SHOP_OWNER("shop_owner"),
    SHOP_STAFF("shop_staff"),
    FOUNDER("founder");

    companion object {
        fun fromKey(key: String?): AppRole = entries.firstOrNull { it.key == key } ?: CUSTOMER
    }
}

object RoleStore {
    private const val PREFS_NAME = "print_easy_role_prefs"
    private const val KEY_ROLE = "active_role"
    private const val KEY_STAFF_SHOP_ID = "staff_shop_public_id"
    private const val KEY_STAFF_SHOP_NAME = "staff_shop_name"
    private const val KEY_STAFF_SHOP_CODE = "staff_shop_code"
    private const val KEY_APPROVED_FOUNDER_SESSION = "approved_founder_session"

    const val AUTHORIZED_FOUNDER_EMAIL = "mwenyabantumwenda@gmail.com"

    private val AUTHORIZED_FOUNDER_EMAILS = setOf(
        AUTHORIZED_FOUNDER_EMAIL,
    )

    fun load(context: Context): AppRole {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppRole.fromKey(prefs.getString(KEY_ROLE, AppRole.CUSTOMER.key))
    }

    fun save(context: Context, role: AppRole) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROLE, role.key)
            .apply()
    }

    fun setApprovedFounderSession(context: Context, approved: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_APPROVED_FOUNDER_SESSION, approved)
            .apply()
    }

    fun isApprovedFounderSession(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_APPROVED_FOUNDER_SESSION, false)

    fun saveStaffShop(context: Context, shopPublicId: String, shopName: String, shopCode: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STAFF_SHOP_ID, shopPublicId)
            .putString(KEY_STAFF_SHOP_NAME, shopName)
            .putString(KEY_STAFF_SHOP_CODE, shopCode)
            .apply()
    }

    fun loadStaffShopId(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_STAFF_SHOP_ID, "").orEmpty()

    fun loadStaffShopName(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_STAFF_SHOP_NAME, "").orEmpty()

    fun loadStaffShopCode(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_STAFF_SHOP_CODE, "").orEmpty()

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ROLE)
            .remove(KEY_STAFF_SHOP_ID)
            .remove(KEY_STAFF_SHOP_NAME)
            .remove(KEY_STAFF_SHOP_CODE)
            .remove(KEY_APPROVED_FOUNDER_SESSION)
            .apply()
    }

    fun isAuthorizedFounder(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase().orEmpty()
        return normalized.isNotEmpty() && normalized in AUTHORIZED_FOUNDER_EMAILS
    }
}
