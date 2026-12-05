//
//  PlatformHaptics.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import com.inkcreative.crate.designsystem.Haptics

actual object PlatformHaptics {
    actual fun impact(impact: Haptics.Impact) = Unit
    actual fun notify(outcome: Haptics.Outcome) = Unit
    actual fun tick() = Unit
}
