//
//  AndroidAppContext.kt
//  crate
//

package com.inkcreative.crate.app

import android.app.Application

object AndroidAppContext {
    lateinit var application: Application
        private set

    fun init(app: Application) {
        application = app
    }
}
