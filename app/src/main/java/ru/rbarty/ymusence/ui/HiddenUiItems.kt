package ru.rbarty.ymusence.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object HiddenUiItems {
    private const val PREFS = "hidden_ui_items"
    private const val KEY = "hidden_keys"
    private val lock = Any()
    private val mutableItems = MutableStateFlow<Set<String>>(emptySet())
    private var initialized = false

    fun key(page: String, title: String): String = "$page|$title"

    fun observe(context: Context): StateFlow<Set<String>> = synchronized(lock) {
        initialize(context)
        mutableItems.asStateFlow()
    }

    fun hide(context: Context, itemKey: String) = synchronized(lock) {
        initialize(context)
        persist(context, mutableItems.value + itemKey)
    }

    fun restorePage(context: Context, page: String) = synchronized(lock) {
        initialize(context)
        val prefix = "$page|"
        persist(context, mutableItems.value.filterNot { it.startsWith(prefix) }.toSet())
    }

    private fun initialize(context: Context) {
        if (initialized) return
        val saved = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet())
            .orEmpty()
        mutableItems.value = saved.toSet()
        initialized = true
    }

    private fun persist(context: Context, values: Set<String>) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY, values.toSet()).apply()
        mutableItems.value = values
    }
}
