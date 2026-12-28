package ru.rbarty.ymusence.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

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

@Composable
internal fun HideableUiSection(title: String, modifier: Modifier = Modifier, stableKey: String = title, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val page = LocalCurrentPage.current
    val hiddenItems by HiddenUiItems.observe(context).collectAsState()
    val canHide = !page.startsWith("settings")
    val itemKey = HiddenUiItems.key(page, stableKey)
    if (canHide && itemKey in hiddenItems) return
    Box(modifier.fillMaxWidth()) {
        content()
        if (canHide) {
            Text("×", color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = .88f))
                    .clickable { HiddenUiItems.hide(context, itemKey) }
                    .padding(horizontal = 7.dp, vertical = 2.dp))
        }
    }
}
