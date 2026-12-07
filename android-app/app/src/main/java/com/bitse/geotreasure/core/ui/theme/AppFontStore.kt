package com.bitse.geotreasure.core.ui.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.fontDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_font_prefs")

/** 字体偏好：DataStore 唯一真源，应用重启后保留；默认标准正楷（衬线）。 */
class AppFontStore(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val key = stringPreferencesKey("font_option_key")

    val selectedKey: StateFlow<String> = appContext.fontDataStore.data
        .map { prefs -> prefs[key] ?: AppFontOptions.first().key }
        .stateIn(scope, SharingStarted.Eagerly, AppFontOptions.first().key)

    fun select(keyArg: String) {
        require(AppFontOptions.any { it.key == keyArg }) { "unknown font key: $keyArg" }
        scope.launch { appContext.fontDataStore.edit { it[key] = keyArg } }
    }
}
