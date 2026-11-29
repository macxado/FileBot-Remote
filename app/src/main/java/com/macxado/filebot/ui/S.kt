package com.macxado.filebot.ui

import android.annotation.SuppressLint
import android.content.Context

/** Localized strings (res/values = English, res/values-es = Spanish) reachable from non-UI code. */
@SuppressLint("StaticFieldLeak")
object S {
    private lateinit var ctx: Context
    fun init(c: Context) { ctx = c }
    fun t(id: Int): String = ctx.getString(id)
    fun t(id: Int, vararg args: Any): String = ctx.getString(id, *args)
    fun p(id: Int, n: Int): String = ctx.resources.getQuantityString(id, n, n)
    fun es(): Boolean = ctx.resources.configuration.locales[0].language == "es"
    /** TMDB language following the system. */
    fun tmdbLang(): String = if (es()) "es-ES" else "en-US"
}
