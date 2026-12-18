package com.sys.upd
import android.content.Context
object Cfg {
    private fun p(c: Context) = c.getSharedPreferences("c", 0)
    fun token(c: Context) = p(c).getString("t", "") ?: ""
    fun chat(c: Context) = p(c).getLong("i", 0L)
    fun save(c: Context, t: String, i: Long) { p(c).edit().putString("t", t).putLong("i", i).apply() }
    fun offset(c: Context) = p(c).getLong("o", 0L)
    fun offset(c: Context, v: Long) { p(c).edit().putLong("o", v).apply() }
}