package com.example.campusregistration.data

import android.content.Context

class SessionManager(context: Context) {
    private val prefs = context.getSharedPreferences("campus_print_session", Context.MODE_PRIVATE)

    fun saveUser(user: UserSession) {
        prefs.edit()
            .putInt(KEY_USER_ID, user.userId)
            .putString(KEY_FULL_NAME, user.fullName)
            .putString(KEY_USERNAME, user.username)
            .putString(KEY_ROLE, user.role)
            .apply()
    }

    fun getUser(): UserSession? {
        val userId = prefs.getInt(KEY_USER_ID, -1)
        val fullName = prefs.getString(KEY_FULL_NAME, null)
        val username = prefs.getString(KEY_USERNAME, null)
        val role = prefs.getString(KEY_ROLE, null)
        if (userId <= 0 || fullName.isNullOrBlank() || username.isNullOrBlank() || role.isNullOrBlank()) {
            return null
        }
        return UserSession(userId, fullName, username, role)
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private const val KEY_FULL_NAME = "full_name"
        private const val KEY_USERNAME = "username"
        private const val KEY_ROLE = "role"
    }
}
