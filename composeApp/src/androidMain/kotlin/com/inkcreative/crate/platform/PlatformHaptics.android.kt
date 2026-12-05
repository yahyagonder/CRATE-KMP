//
//  PlatformHaptics.android.kt
//  crate
//

package com.inkcreative.crate.platform

import android.os.Build
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import com.inkcreative.crate.designsystem.Haptics
import java.lang.ref.WeakReference

actual object PlatformHaptics {
    private var view = WeakReference<View>(null)

    /// The activity hands over its root view; feedback is performed through it.
    fun attach(root: View) {
        view = WeakReference(root)
    }

    actual fun impact(impact: Haptics.Impact) = perform(
        when (impact) {
            Haptics.Impact.LIGHT -> HapticFeedbackConstants.KEYBOARD_TAP
            Haptics.Impact.MEDIUM -> HapticFeedbackConstants.VIRTUAL_KEY
            Haptics.Impact.HEAVY -> HapticFeedbackConstants.LONG_PRESS
            Haptics.Impact.RIGID -> HapticFeedbackConstants.CONTEXT_CLICK
        }
    )

    actual fun notify(outcome: Haptics.Outcome) = perform(
        when (outcome) {
            Haptics.Outcome.SUCCESS -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            Haptics.Outcome.WARNING -> HapticFeedbackConstants.LONG_PRESS
            Haptics.Outcome.ERROR -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        }
    )

    actual fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    private fun perform(constant: Int) {
        val root = view.get() ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            root.performHapticFeedback(constant)
        } else {
            root.post { root.performHapticFeedback(constant) }
        }
    }
}
