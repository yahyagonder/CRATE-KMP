//
//  PlatformInfo.kt
//  crate
//

package com.inkcreative.crate.platform

import com.inkcreative.crate.engine.ArchiveEngine

data class AboutComponent(
    val name: String,
    val version: String,
    val license: String,
    val role: String,
    val resource: String,
)

expect object PlatformInfo {
    fun appVersion(): String
    fun aboutComponents(): List<AboutComponent>
    fun platformArchiveEngines(): List<ArchiveEngine>
}
