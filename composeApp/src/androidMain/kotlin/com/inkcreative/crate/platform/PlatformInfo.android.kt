//
//  PlatformInfo.android.kt
//  crate
//

package com.inkcreative.crate.platform

import com.inkcreative.crate.app.AndroidAppContext
import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.libarchive.LibArchiveComponents
import com.inkcreative.crate.engine.libarchive.LibArchiveEngine
import com.inkcreative.crate.engine.plzma.PLzmaComponents
import com.inkcreative.crate.engine.plzma.PLzmaEngine
import com.inkcreative.crate.engine.unrar.UnrarComponents
import com.inkcreative.crate.engine.unrar.UnrarEngine
import com.inkcreative.crate.utilities.L

actual object PlatformInfo {
    actual fun appVersion(): String {
        val context = AndroidAppContext.application
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—"
        } catch (_: Exception) {
            "—"
        }
    }

    actual fun aboutComponents(): List<AboutComponent> = listOfNotNull(
        AboutComponent("libarchive", LibArchiveComponents.version, "BSD 2-CLAUSE", "ZIP · TAR · GZ · XZ · BZ2", "License-libarchive"),
        AboutComponent("PLzmaSDK", PLzmaComponents.version, L("MIT · LZMA SDK PUBLIC DOMAIN"), "7Z", "License-PLzmaSDK"),
        AboutComponent("UnRAR", UnrarComponents.version, L("UNRAR LICENSE"), L("RAR · READ/EXTRACT ONLY"), "License-UnRAR"),
        LibArchiveComponents.linked("liblzma")?.let { AboutComponent("XZ Utils", "LIBLZMA $it", "0BSD", "XZ · LZMA", "License-xz") },
        LibArchiveComponents.linked("bz2lib")?.let { AboutComponent("bzip2", "BZIP2 $it", "BZIP2 LICENSE", "BZ2", "License-bzip2") },
        LibArchiveComponents.linked("mbedtls")?.let { AboutComponent("Mbed TLS", "MBED TLS $it", "APACHE 2.0", "ZIP AES-256", "License-MbedTLS") },
        AboutComponent("JetBrains Mono", "2.304", "SIL OFL 1.1", L("TYPEFACE"), "License-JetBrainsMono"),
        AboutComponent("Material Symbols", "ROUNDED", "APACHE 2.0", L("ICONS"), "License-MaterialSymbols")
    )

    actual fun platformArchiveEngines(): List<ArchiveEngine> = listOf(
        LibArchiveEngine(),
        PLzmaEngine(),
        UnrarEngine()
    )
}
