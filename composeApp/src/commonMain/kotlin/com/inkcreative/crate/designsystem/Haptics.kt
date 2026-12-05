//
//  Haptics.kt
//  crate
//

package com.inkcreative.crate.designsystem

import com.inkcreative.crate.platform.PlatformHaptics

object Haptics {
    enum class Impact { LIGHT, MEDIUM, HEAVY, RIGID }
    enum class Outcome { SUCCESS, WARNING, ERROR }

    fun impact(impact: Impact) = PlatformHaptics.impact(impact)

    fun notify(outcome: Outcome) = PlatformHaptics.notify(outcome)

    fun tick() = PlatformHaptics.tick()
}
