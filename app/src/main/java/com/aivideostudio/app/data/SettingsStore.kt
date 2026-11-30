package com.aivideostudio.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AppSettings(
    val supabaseUrl: String = DEFAULT_SUPABASE_URL,
    val supabaseAnonKey: String = DEFAULT_SUPABASE_ANON_KEY,
    val defaultPlatform: String = "tiktok",
    val autoSaveToGallery: Boolean = true,
    val aiEnabled: Boolean = true,
    /** Opt-in cloud backup of timeline specs (metadata only; media stays on device). */
    val cloudSyncEnabled: Boolean = false,
) {
    val backendConfigured: Boolean get() = supabaseUrl.isNotBlank() && supabaseAnonKey.isNotBlank()

    companion object {
        // Public client credentials for the project's Supabase backend.
        // The anon key is safe to embed: Row-Level Security protects all data.
        const val DEFAULT_SUPABASE_URL = "https://lxhkkseiqfajcildpgmu.supabase.co"
        const val DEFAULT_SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imx4aGtrc2VpcWZhamNpbGRwZ211Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTUzNDI5NzQsImV4cCI6MjExMDkxODk3NH0.ycvBVJ1pY0C7RGfieFad2QM8kY6bvzKj8g-U7Ja3taQ"
    }
}

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val URL = stringPreferencesKey("supabase_url")
        val KEY = stringPreferencesKey("supabase_anon_key")
        val PLATFORM = stringPreferencesKey("default_platform")
        val GALLERY = booleanPreferencesKey("auto_gallery")
        val AI = booleanPreferencesKey("ai_enabled")
        val CLOUD_SYNC = booleanPreferencesKey("cloud_sync_enabled")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            supabaseUrl = prefs[Keys.URL] ?: AppSettings.DEFAULT_SUPABASE_URL,
            supabaseAnonKey = prefs[Keys.KEY] ?: AppSettings.DEFAULT_SUPABASE_ANON_KEY,
            defaultPlatform = prefs[Keys.PLATFORM] ?: "tiktok",
            autoSaveToGallery = prefs[Keys.GALLERY] ?: true,
            aiEnabled = prefs[Keys.AI] ?: true,
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC] ?: false,
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                supabaseUrl = prefs[Keys.URL] ?: AppSettings.DEFAULT_SUPABASE_URL,
                supabaseAnonKey = prefs[Keys.KEY] ?: AppSettings.DEFAULT_SUPABASE_ANON_KEY,
                defaultPlatform = prefs[Keys.PLATFORM] ?: "tiktok",
                autoSaveToGallery = prefs[Keys.GALLERY] ?: true,
                aiEnabled = prefs[Keys.AI] ?: true,
                cloudSyncEnabled = prefs[Keys.CLOUD_SYNC] ?: false,
            )
            val next = transform(current)
            prefs[Keys.URL] = next.supabaseUrl
            prefs[Keys.KEY] = next.supabaseAnonKey
            prefs[Keys.PLATFORM] = next.defaultPlatform
            prefs[Keys.GALLERY] = next.autoSaveToGallery
            prefs[Keys.AI] = next.aiEnabled
            prefs[Keys.CLOUD_SYNC] = next.cloudSyncEnabled
        }
    }
}
