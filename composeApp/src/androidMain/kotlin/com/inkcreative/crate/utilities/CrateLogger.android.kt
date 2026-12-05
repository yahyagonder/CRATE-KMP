//
//  CrateLogger.android.kt
//  crate
//

package com.inkcreative.crate.utilities

import android.util.Log

actual object CrateLogger {
    actual fun info(tag: String, message: String) {
        Log.i(tag, message)
    }

    actual fun warn(tag: String, message: String, error: Throwable?) {
        if (error != null) Log.w(tag, message, error) else Log.w(tag, message)
    }
}
