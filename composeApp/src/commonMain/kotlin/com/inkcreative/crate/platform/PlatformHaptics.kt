//
//  PlatformHaptics.kt
//  crate
//

package com.inkcreative.crate.platform

import com.inkcreative.crate.designsystem.Haptics

expect object PlatformHaptics {
    fun impact(impact: Haptics.Impact)
    fun notify(outcome: Haptics.Outcome)
    fun tick()
}
