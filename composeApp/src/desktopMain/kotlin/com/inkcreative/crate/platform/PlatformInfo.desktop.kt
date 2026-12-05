//
//  PlatformInfo.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.desktop.DesktopCommonsEngine
import com.inkcreative.crate.engine.desktop.DesktopRarEngine
import com.inkcreative.crate.engine.desktop.DesktopZipEngine
import com.inkcreative.crate.utilities.L

actual object PlatformInfo {
    actual fun appVersion(): String = "1.0"

    actual fun aboutComponents(): List<AboutComponent> = listOf(
        AboutComponent("Apache Commons Compress", "1.28.0", "APACHE 2.0", "7Z · TAR · GZ · XZ · BZ2", "License-Apache2"),
        AboutComponent("Zip4j", "2.11.6", "APACHE 2.0", "ZIP · AES-256", "License-Apache2"),
        AboutComponent("XZ for Java", "1.12", "0BSD", "XZ · LZMA2", "License-xz"),
        AboutComponent("Junrar", "8.1.2", L("UNRAR LICENSE"), L("RAR · READ/EXTRACT ONLY"), "License-Junrar"),
        AboutComponent("JetBrains Mono", "2.304", "SIL OFL 1.1", L("TYPEFACE"), "License-JetBrainsMono"),
        AboutComponent("Material Symbols", "ROUNDED", "APACHE 2.0", L("ICONS"), "License-MaterialSymbols")
    )

    actual fun platformArchiveEngines(): List<ArchiveEngine> = listOf(
        DesktopZipEngine(),
        DesktopCommonsEngine(),
        DesktopRarEngine()
    )
}
