package com.example.data

import android.content.Context

enum class AppRole(val key: String) {
    CUSTOMER("customer"),
    SHOP_OWNER("shop_owner"),
    FOUNDER("founder");

    companion object {
        fun fromKey(key: String?): AppRole = entries.firstOrNull { it.key == key } ?: CUSTOMER
    }
}

object RoleStore {
    private const val PREFS_NAME = "print_easy_role_prefs"
    private const val KEY_ROLE = "active_role"

    private val AUTHORIZED_FOUNDER_EMAILS = setOf(
        "mwenyabantumwenda@gmail.com",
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

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ROLE)
            .apply()
    }

    fun isAuthorizedFounder(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase().orEmpty()
        return normalized.isNotEmpty() && normalized in AUTHORIZED_FOUNDER_EMAILS
    }
}
