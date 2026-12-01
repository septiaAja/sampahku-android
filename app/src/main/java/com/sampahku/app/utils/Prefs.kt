package com.sampahku.app.utils

import android.content.Context

object Prefs {
    private const val NAME = "sampahku_prefs"
    private const val KEY_ONBOARDED = "onboarded"
    fun isOnboarded(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean(KEY_ONBOARDED, false)
    fun setOnboarded(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ONBOARDED, true).apply()
}
