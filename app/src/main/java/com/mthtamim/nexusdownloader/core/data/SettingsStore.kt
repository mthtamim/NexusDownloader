package com.mthtamim.nexusdownloader.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mthtamim.nexusdownloader.core.model.DownloadEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nexus_settings")

/**
 * App settings (DataStore Preferences 1.3.0).
 *
 * The aria2 RPC secret is generated once per install, stored here, and
 * NEVER logged. It is passed to aria2c as a process argument and to the
 * RPC as `token:<secret>`; both are local-only (127.0.0.1:6800).
 */
@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val ARIA2_RPC_SECRET = stringPreferencesKey("aria2_rpc_secret")
        val DEFAULT_ENGINE = stringPreferencesKey("default_engine")
        val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
    }

    val defaultEngine: Flow<DownloadEngine> =
        context.dataStore.data.map { prefs ->
            val raw = prefs[Keys.DEFAULT_ENGINE] ?: DownloadEngine.YT_DLP.name
            runCatching { DownloadEngine.valueOf(raw) }.getOrDefault(DownloadEngine.YT_DLP)
        }

    val maxConcurrentDownloads: Flow<Int> =
        context.dataStore.data.map { prefs ->
            (prefs[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 3).coerceIn(1, 5)
        }

    /** Returns the stored secret, generating a random one on first use. */
    suspend fun getOrCreateRpcSecret(): String {
        val existing = context.dataStore.data.first()[Keys.ARIA2_RPC_SECRET]
        if (existing != null) return existing
        val generated = UUID.randomUUID().toString()
        context.dataStore.edit { prefs -> prefs[Keys.ARIA2_RPC_SECRET] = generated }
        return generated
    }

    suspend fun setDefaultEngine(engine: DownloadEngine) {
        context.dataStore.edit { prefs -> prefs[Keys.DEFAULT_ENGINE] = engine.name }
    }

    suspend fun setMaxConcurrentDownloads(value: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MAX_CONCURRENT_DOWNLOADS] = value.coerceIn(1, 5)
        }
    }
}
