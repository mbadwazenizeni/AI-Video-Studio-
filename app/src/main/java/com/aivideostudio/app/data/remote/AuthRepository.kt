package com.aivideostudio.app.data.remote

import com.aivideostudio.app.data.AppSettings
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AuthState(val signedIn: Boolean, val email: String?, val initializing: Boolean)

class AuthRepository {

    private fun client(settings: AppSettings) = SupabaseProvider.client(settings)

    fun state(settings: AppSettings): Flow<AuthState> =
        client(settings).auth.sessionStatus.map { status ->
            when (status) {
                is SessionStatus.Authenticated -> AuthState(true, status.session.user?.email, false)
                is SessionStatus.Initializing -> AuthState(false, null, true)
                else -> AuthState(false, null, false)
            }
        }

    /** Returns null on immediate sign-in, or a message when email confirmation is required. */
    suspend fun signUp(settings: AppSettings, email: String, password: String): String? {
        client(settings).auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        val session = client(settings).auth.currentSessionOrNull()
        return if (session != null) null else "Check your email to confirm the account, then sign in."
    }

    suspend fun signIn(settings: AppSettings, email: String, password: String) {
        client(settings).auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    suspend fun signOut(settings: AppSettings) {
        client(settings).auth.signOut()
    }

    fun userId(settings: AppSettings): String? =
        client(settings).auth.currentUserOrNull()?.id
}
