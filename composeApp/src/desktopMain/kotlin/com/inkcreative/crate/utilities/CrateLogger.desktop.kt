//
//  CrateLogger.desktop.kt
//  crate
//

package com.inkcreative.crate.utilities

actual object CrateLogger {
    actual fun info(tag: String, message: String) {
        println("[$tag] $message")
    }

    actual fun warn(tag: String, message: String, error: Throwable?) {
        System.err.println("[$tag] WARN: $message")
        error?.printStackTrace(System.err)
    }
}
