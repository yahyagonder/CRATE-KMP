//
//  PlatformSettings.kt
//  crate
//

package com.inkcreative.crate.platform

expect object PlatformSettings {
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getString(key: String, default: String?): String?
    fun putString(key: String, value: String?)
}
