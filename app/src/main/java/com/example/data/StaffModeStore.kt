package com.example.data

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Manages Owner-PIN-protected Staff Counter Mode on a shared counter phone.
 * Stores only a per-device random salt + SHA-256 digest (never plaintext PIN).
 */
object StaffModeStore {
    private const val PREFS_NAME = "print_easy_staff_mode_prefs"
    private const val KEY_PIN_HASH = "owner_pin_hash"
    private const val KEY_PIN_SALT = "owner_pin_salt"
    private const val KEY_STAFF_LOCKED = "staff_mode_locked"

    fun hasPin(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()
    }

    fun isStaffModeLocked(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_STAFF_LOCKED, false) && hasPin(context)
    }

    fun setPin(context: Context, rawPin: String): Boolean {
        val pin = rawPin.trim()
        if (pin.length < 4 || pin.length > 8 || !pin.all { it.isDigit() }) return false
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hash = hashPin(pin, saltBytes)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .apply()
        return true
    }

    fun verifyPin(context: Context, rawPin: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val saltBytes = runCatching { Base64.decode(salt, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actual = hashPin(rawPin.trim(), saltBytes)
        return MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())
    }

    fun lockForStaff(context: Context): Boolean {
        if (!hasPin(context)) return false
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_STAFF_LOCKED, true)
            .apply()
        return true
    }

    fun unlockWithPin(context: Context, rawPin: String): Boolean {
        if (!verifyPin(context, rawPin)) return false
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_STAFF_LOCKED, false)
            .apply()
        return true
    }

    fun clearPin(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .putBoolean(KEY_STAFF_LOCKED, false)
            .apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(md.digest(), Base64.NO_WRAP)
    }
}
