//
//  CrateApp.kt
//  crate
//
//  Application entry point.
//
//  CRATE: ARCHIVE INSPECTOR & PACKER
//  Zero-telemetry, 100% on-device archive inspector. The Android build of the
//  iOS/macOS app, with the same layout (MVVM) and the same decoder libraries:
//
//    app/           entry point, activity and root view
//    designsystem/  theme, haptics and reusable mechanical components
//    models/        value types: formats, entries, descriptors, staging
//    engine/        ArchiveEngine interface + registry; libarchive (ZIP/TAR/GZ),
//                   plzma (7z), unrar (RAR), probe (headers); Documents (SAF)
//    viewmodels/    observable state and intents per screen
//    views/         screens and sheets, grouped by feature
//    utilities/     formatting, localization, checksums
//

package com.inkcreative.crate.app

import android.app.Application
import com.inkcreative.crate.engine.Documents
import kotlin.concurrent.thread

class CrateApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        AndroidAppContext.init(this)
        // Scratch files never outlive the process that made them.
        thread(name = "crate-cache-purge") { Documents.purgeCaches() }
    }

    companion object {
        lateinit var instance: CrateApp
            private set
    }
}
