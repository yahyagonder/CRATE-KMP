//
//  AppSettings.kt
//  crate
//
//  The two persisted preferences, stored under the same keys the iOS app
//  uses with @AppStorage.
//

package com.inkcreative.crate.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object AppSettings {
    private const val SILENT_STAGE_KEY = "crate.theme.silentStage"
    private const val INTRO_SEEN_KEY = "crate.intro.seen"

    private val preferences by lazy { CrateApp.instance.getSharedPreferences("crate", Context.MODE_PRIVATE) }

    private val silentStage by lazy { mutableStateOf(preferences.getBoolean(SILENT_STAGE_KEY, false)) }
    private val introSeen by lazy { mutableStateOf(preferences.getBoolean(INTRO_SEEN_KEY, false)) }

    /// "SILENT STAGE": the dark theme.
    var isSilentStage: Boolean
        get() = silentStage.value
        set(value) {
            silentStage.value = value
            preferences.edit().putBoolean(SILENT_STAGE_KEY, value).apply()
        }

    var hasSeenIntro: Boolean
        get() = introSeen.value
        set(value) {
            introSeen.value = value
            preferences.edit().putBoolean(INTRO_SEEN_KEY, value).apply()
        }
}
