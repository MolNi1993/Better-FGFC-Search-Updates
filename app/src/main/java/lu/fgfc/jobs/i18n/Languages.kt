package lu.fgfc.jobs.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import lu.fgfc.jobs.BuildConfig
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** One selectable interface language, shown with its own (native) name. */
data class AppLanguage(val tag: String, val nativeName: String)

object Languages {
    /** German first, then the ten additional languages. */
    val ALL = listOf(
        AppLanguage("de", "Deutsch"),
        AppLanguage("en", "English"),
        AppLanguage("zh", "中文（普通话）"),
        AppLanguage("hi", "हिन्दी"),
        AppLanguage("es", "Español"),
        AppLanguage("fr", "Français"),
        AppLanguage("ar", "العربية"),
        AppLanguage("bn", "বাংলা"),
        AppLanguage("pt", "Português"),
        AppLanguage("ru", "Русский"),
        AppLanguage("ur", "اردو")
    )

    fun byTag(tag: String?): AppLanguage? = ALL.firstOrNull { it.tag == tag }
}

/** The chosen interface language, stored on the device only. */
object LanguageStore {
    private const val PREFS = "fgfc_language"
    private const val KEY_TAG = "language"
    private const val KEY_CHOSEN = "language_chosen"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): String =
        prefs(context).getString(KEY_TAG, null)?.takeIf { Languages.byTag(it) != null }
            ?: BuildConfig.DEFAULT_LANGUAGE

    fun currentLanguage(context: Context): AppLanguage = Languages.byTag(current(context)) ?: Languages.ALL.first()

    /** GitHub edition: the language screen appears once, on the very first start. */
    fun needsFirstStartChoice(context: Context): Boolean =
        BuildConfig.ASK_LANGUAGE_ON_FIRST_START && !prefs(context).getBoolean(KEY_CHOSEN, false)

    fun set(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_TAG, tag).putBoolean(KEY_CHOSEN, true).commit()
        LocaleHelper.clearCache()
    }
}

/** Applies the chosen language to a context (activity, notifications, exports, scan texts). */
object LocaleHelper {
    private val cache = ConcurrentHashMap<String, Context>()

    fun wrap(base: Context): Context = wrap(base, LanguageStore.current(base))

    fun wrap(base: Context, tag: String): Context {
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /** Application-wide context in the chosen language, for code that runs outside the UI. */
    fun localized(context: Context): Context {
        val app = context.applicationContext ?: context
        val tag = LanguageStore.current(app)
        return cache.getOrPut(tag) { wrap(app, tag) }
    }

    fun clearCache() = cache.clear()
}

/** Text lookup for code without a UI context (scan engine, exports, notifications). */
object L10n {
    @Volatile
    private var app: Context? = null

    fun init(context: Context) {
        app = context.applicationContext ?: context
    }

    fun get(@StringRes id: Int, vararg args: Any): String {
        val context = app ?: error("L10n.init() was not called")
        return LocaleHelper.localized(context).getString(id, *args)
    }
}
