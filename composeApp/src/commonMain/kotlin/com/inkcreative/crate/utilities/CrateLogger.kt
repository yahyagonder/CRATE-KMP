//
//  CrateLogger.kt
//  crate
//

package com.inkcreative.crate.utilities

expect object CrateLogger {
    fun info(tag: String, message: String)
    fun warn(tag: String, message: String, error: Throwable? = null)
}
