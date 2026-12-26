package com.mmetem55.vardimi.system

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

/** In-app language: "" = follow the system (Turkish stays Turkish, everything else gets English), "tr" or "en" = fixed. */
object Lang {
    lateinit var app: Application

    fun pref(ctx: Context): String = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("lang", "") ?: ""
    fun effective(ctx: Context): String {
        val p = pref(ctx); if (p == "tr" || p == "en") return p
        return if (Resources.getSystem().configuration.locales[0].language == "tr") "tr" else "en"
    }

    /** Context whose resources use the chosen language (activity and application attachBaseContext). */
    fun wrap(base: Context): Context {
        val loc = Locale.forLanguageTag(effective(base)); Locale.setDefault(loc)
        val cfg = Configuration(base.resources.configuration); cfg.setLocale(loc)
        return base.createConfigurationContext(cfg)
    }

    fun set(activity: Activity, code: String) {
        activity.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("lang", code).apply()
        val loc = Locale.forLanguageTag(effective(activity)); Locale.setDefault(loc)
        runCatching { val r = app.resources; val cfg = Configuration(r.configuration); cfg.setLocale(loc); @Suppress("DEPRECATION") r.updateConfiguration(cfg, r.displayMetrics) }.let {}
        activity.recreate()
    }
}

/** String lookup outside composables (uses the application context, kept in sync with the chosen language). */
fun S(@StringRes id: Int, vararg args: Any): String = Lang.app.getString(id, *args)
