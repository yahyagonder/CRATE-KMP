//
//  L10n.kt
//  crate
//
//  String lookup keyed by English text, the way the iOS string catalog works.
//

package com.inkcreative.crate.utilities

import com.inkcreative.crate.app.AppSettings
import com.inkcreative.crate.platform.PlatformPrimitives

/// The localized string for an English key, e.g. `L("EXTRACT · %s", name)`.
///
/// Keys and translations come from the shared catalog (`en`, `tr`, `es`).
/// Plural keys pick their form from the first numeric argument. A key that is
/// not in the catalog is formatted as is.
fun L(key: String, vararg args: Any?): String = LForLanguage(AppSettings.activeLanguage, key, *args)

internal fun LForLanguage(language: String, key: String, vararg args: Any?): String {
    val lang = when (language.lowercase()) {
        "tr" -> "tr"
        "es" -> "es"
        else -> "en"
    }

    val plurals = when (lang) {
        "tr" -> L10nCatalog.trPlurals
        "es" -> L10nCatalog.esPlurals
        else -> L10nCatalog.enPlurals
    }
    plurals[key]?.let { forms ->
        val count = (args.firstOrNull() as? Number)?.toLong() ?: 0L
        // Turkish has no singular/plural distinction for count != 1 rules in Android resources.
        val template = if (lang != "tr" && count == 1L && forms.one != null) forms.one else forms.other
        return if (args.isEmpty()) template else PlatformPrimitives.formatTemplate(template, *args)
    }

    val singles = when (lang) {
        "tr" -> L10nCatalog.trStrings
        "es" -> L10nCatalog.esStrings
        else -> L10nCatalog.enStrings
    }
    val template = singles[key] ?: L10nCatalog.enStrings[key] ?: key
    return if (args.isEmpty()) template else PlatformPrimitives.formatTemplate(template, *args)
}

/// Uppercases in the active UI language, like Swift's `localizedUppercase`.
fun String.localizedUppercase(): String = PlatformPrimitives.localizedUppercase(this, AppSettings.activeLanguage)
