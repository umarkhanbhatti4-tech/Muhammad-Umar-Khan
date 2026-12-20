package com.example.data.prefs

import android.content.Context
import com.example.core.i18n.AppLanguage

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("veriglobe_prefs", Context.MODE_PRIVATE)

    fun getLanguage(): AppLanguage =
        AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.EN.code) ?: AppLanguage.EN.code)

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun isDemoMode(): Boolean = prefs.getBoolean(KEY_DEMO_MODE, true)

    fun setDemoMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEMO_MODE, enabled).apply()
    }

    fun getLastCountryIso(): String = prefs.getString(KEY_COUNTRY_ISO, "US") ?: "US"

    fun setLastCountryIso(iso: String) {
        prefs.edit().putString(KEY_COUNTRY_ISO, iso).apply()
    }

    companion object {
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_DEMO_MODE = "demo_mode_enabled"
        private const val KEY_COUNTRY_ISO = "last_country_iso"
    }
}
