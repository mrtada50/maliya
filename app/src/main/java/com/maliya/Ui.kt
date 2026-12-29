package com.maliya
import android.content.Context
import androidx.compose.runtime.*

object Ui {
    var font by mutableStateOf(100)
    var compact by mutableStateOf(false)
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun load(c: Context) { font = prefs(c).getInt("font", 100); compact = prefs(c).getInt("compact", 0) == 1 }
    fun save(c: Context) = prefs(c).edit().putInt("font", font).putInt("compact", if (compact) 1 else 0).apply()
    fun sources(c: Context) = prefs(c).all.keys.filter { it.startsWith("s:") }.map { it.drop(2) }.sorted()
    fun addSource(c: Context, name: String) = prefs(c).edit().putLong("s:$name", 1).apply()
    fun removeSource(c: Context, name: String) = prefs(c).edit().remove("s:$name").apply()
}
