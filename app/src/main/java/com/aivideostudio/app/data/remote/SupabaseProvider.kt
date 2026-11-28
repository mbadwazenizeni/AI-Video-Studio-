package com.aivideostudio.app.data.remote

import com.aivideostudio.app.data.AppSettings
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.json.Json

/** Lazily builds (and rebuilds on config change) the Supabase client. */
object SupabaseProvider {

    @Volatile private var client: SupabaseClient? = null
    @Volatile private var signature: String = ""

    fun client(settings: AppSettings): SupabaseClient {
        val sig = settings.supabaseUrl + "|" + settings.supabaseAnonKey
        val existing = client
        if (existing != null && sig == signature) return existing
        synchronized(this) {
            if (client == null || signature != sig) {
                signature = sig
                client = createSupabaseClient(
                    supabaseUrl = settings.supabaseUrl.trim().trimEnd('/'),
                    supabaseKey = settings.supabaseAnonKey.trim(),
                ) {
                    httpEngine = OkHttp.create()
                    install(Auth)
                    install(Postgrest)
                    install(Storage)
                    install(Functions) {
                        // kotlinx.serialization omits default-valued fields by default,
                        // which would drop `action` ("create"/"poll"/"cancel") from every
                        // request body. Force defaults to be encoded so the backend routes
                        // each call correctly.
                        serializer = KotlinXSerializer(
                            Json {
                                encodeDefaults = true
                                ignoreUnknownKeys = true
                                explicitNulls = false
                            },
                        )
                    }
                }
            }
            return client!!
        }
    }
}
