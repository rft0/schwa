package app.schwa.voice

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * The language of the app's own texts, which is separate from the language people dictate in.
 * Android 13 and later remember the choice themselves and also show it in the phone's settings.
 */
object AppLanguage {

    /** Keep in step with the values-xx folders and localeFilters in build.gradle.kts. */
    val names = linkedMapOf(
        "cs" to "Čeština",
        "da" to "Dansk",
        "de" to "Deutsch",
        "et" to "Eesti",
        "en" to "English",
        "es" to "Español",
        "fr" to "Français",
        "hr" to "Hrvatski",
        "it" to "Italiano",
        "lv" to "Latviešu",
        "lt" to "Lietuvių",
        "hu" to "Magyar",
        "mt" to "Malti",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "pt" to "Português (Brasil)",
        "ro" to "Română",
        "sk" to "Slovenčina",
        "sl" to "Slovenščina",
        "fi" to "Suomi",
        "sv" to "Svenska",
        "tr" to "Türkçe",
        "el" to "Ελληνικά",
        "bg" to "Български",
        "ru" to "Русский",
        "uk" to "Українська",
    )

    private const val KEY = "tag"
    private fun prefs(context: Context) = context.getSharedPreferences("app_language", Context.MODE_PRIVATE)

    /** Null means the app follows the phone. */
    fun current(context: Context): String? {
        val tag = if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales
                .takeIf { !it.isEmpty }?.get(0)?.language
        } else {
            prefs(context).getString(KEY, null)
        }
        return tag?.takeIf { it in names }
    }

    fun set(activity: Activity, tag: String?) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            prefs(activity).edit().putString(KEY, tag).apply()
            activity.recreate()
        }
    }

    /** Applies the choice on older versions of Android. Call it from attachBaseContext. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = prefs(base).getString(KEY, null)
        val locale = if (tag == null) Resources.getSystem().configuration.locales[0] else Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        if (tag == null) return base
        return base.createConfigurationContext(Configuration().apply {
            fontScale = 0f // Zero means: keep the phone's own text size.
            setLocale(locale)
        })
    }
}
