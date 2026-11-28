//
//  L10n.kt
//  crate
//
//  String lookup keyed by English text, the way the iOS string catalog works.
//

package com.inkcreative.crate.utilities

import com.inkcreative.crate.app.CrateApp
import java.util.Locale

/// The localized string for an English key, e.g. `L("EXTRACT · %s", name)`.
///
/// Keys and translations come from the iOS app's `Localizable.xcstrings` through
/// `tools/sync_strings.py`, so both apps share one catalog. Plural keys pick their
/// form from the first numeric argument. A key that is not in the catalog is
/// formatted as is.
fun L(key: String, vararg args: Any?): String {
    val entry = L10nTable.entries[key]
        ?: return if (args.isEmpty()) key else String.format(Locale.getDefault(), key, *args)
    val resources = CrateApp.instance.resources
    return when {
        entry.isPlural -> resources.getQuantityString(entry.id, (args.firstOrNull() as? Number)?.toInt() ?: 0, *args)
        args.isEmpty() -> resources.getString(entry.id)
        else -> resources.getString(entry.id, *args)
    }
}

/// Uppercases in the user's language, like Swift's `localizedUppercase`.
fun String.localizedUppercase(): String = uppercase(Locale.getDefault())
