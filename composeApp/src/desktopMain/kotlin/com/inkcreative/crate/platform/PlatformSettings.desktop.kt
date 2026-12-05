//
//  PlatformSettings.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import java.util.prefs.Preferences

actual object PlatformSettings {
    private val prefs: Preferences by lazy {
        Preferences.userRoot().node("com/inkcreative/crate")
    }

    actual fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)

    actual fun putBoolean(key: String, value: Boolean) {
        prefs.putBoolean(key, value)
        try {
            prefs.flush()
        } catch (_: Exception) {
        }
    }

    actual fun getString(key: String, default: String?): String? = prefs.get(key, default)

    actual fun putString(key: String, value: String?) {
        if (value == null) prefs.remove(key) else prefs.put(key, value)
        try {
            prefs.flush()
        } catch (_: Exception) {
        }
    }
}
