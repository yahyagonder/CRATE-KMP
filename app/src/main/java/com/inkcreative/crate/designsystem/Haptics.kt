//
//  Haptics.kt
//  crate
//
//  Haptic feedback through the system's own feedback constants, so it follows
//  the user's touch-feedback setting and needs no VIBRATE permission.
//

package com.inkcreative.crate.designsystem

import android.os.Build
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import java.lang.ref.WeakReference

object Haptics {
    enum class Impact { LIGHT, MEDIUM, HEAVY, RIGID }
    enum class Outcome { SUCCESS, WARNING, ERROR }

    private var view = WeakReference<View>(null)

    /// The activity hands over its root view; feedback is performed through it.
    fun attach(root: View) {
        view = WeakReference(root)
    }

    fun impact(impact: Impact) = perform(
        when (impact) {
            Impact.LIGHT -> HapticFeedbackConstants.KEYBOARD_TAP
            Impact.MEDIUM -> HapticFeedbackConstants.VIRTUAL_KEY
            Impact.HEAVY -> HapticFeedbackConstants.LONG_PRESS
            Impact.RIGID -> HapticFeedbackConstants.CONTEXT_CLICK
        }
    )

    fun notify(outcome: Outcome) = perform(
        when (outcome) {
            Outcome.SUCCESS -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            Outcome.WARNING -> HapticFeedbackConstants.LONG_PRESS
            Outcome.ERROR -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        }
    )

    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    private fun perform(constant: Int) {
        val root = view.get() ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            root.performHapticFeedback(constant)
        } else {
            root.post { root.performHapticFeedback(constant) }
        }
    }
}
