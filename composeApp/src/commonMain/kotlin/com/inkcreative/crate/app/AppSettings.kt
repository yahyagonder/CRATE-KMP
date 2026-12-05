//
//  AppSettings.kt
//  crate
//
//  Persisted preferences across platforms.
//

package com.inkcreative.crate.app

import androidx.compose.runtime.mutableStateOf
import com.inkcreative.crate.platform.PlatformPrimitives
import com.inkcreative.crate.platform.PlatformSettings

object AppSettings {
    private const val SILENT_STAGE_KEY = "crate.theme.silentStage"
    private const val INTRO_SEEN_KEY = "crate.intro.seen"
    private const val LANGUAGE_KEY = "crate.ui.language"

    val supportedLanguages = listOf("en", "tr", "es")

    private val silentStage by lazy { mutableStateOf(PlatformSettings.getBoolean(SILENT_STAGE_KEY, false)) }
    private val introSeen by lazy { mutableStateOf(PlatformSettings.getBoolean(INTRO_SEEN_KEY, false)) }
    private val languageState by lazy { mutableStateOf(PlatformSettings.getString(LANGUAGE_KEY, null)) }

    /// "SILENT STAGE": the dark theme.
    var isSilentStage: Boolean
        get() = silentStage.value
        set(value) {
            silentStage.value = value
            PlatformSettings.putBoolean(SILENT_STAGE_KEY, value)
        }

    var hasSeenIntro: Boolean
        get() = introSeen.value
        set(value) {
            introSeen.value = value
            PlatformSettings.putBoolean(INTRO_SEEN_KEY, value)
        }

    var languageOverride: String?
        get() = languageState.value
        set(value) {
            val normalized = value?.lowercase()?.takeIf { it in supportedLanguages }
            languageState.value = normalized
            PlatformSettings.putString(LANGUAGE_KEY, normalized)
        }

    val activeLanguage: String
        get() = when ((languageState.value ?: PlatformPrimitives.currentLanguage()).lowercase()) {
            "tr" -> "tr"
            "es" -> "es"
            else -> "en"
        }
}
