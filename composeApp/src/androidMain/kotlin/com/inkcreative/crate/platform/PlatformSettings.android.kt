//
//  PlatformSettings.android.kt
//  crate
//

package com.inkcreative.crate.platform

import android.content.Context
import com.inkcreative.crate.app.AndroidAppContext

actual object PlatformSettings {
    private val preferences by lazy {
        AndroidAppContext.application.getSharedPreferences("crate", Context.MODE_PRIVATE)
    }

    actual fun getBoolean(key: String, default: Boolean): Boolean = preferences.getBoolean(key, default)

    actual fun putBoolean(key: String, value: Boolean) {
        preferences.edit().putBoolean(key, value).apply()
    }

    actual fun getString(key: String, default: String?): String? = preferences.getString(key, default)

    actual fun putString(key: String, value: String?) {
        preferences.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }
}
