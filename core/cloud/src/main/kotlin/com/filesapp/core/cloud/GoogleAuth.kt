package com.filesapp.core.cloud

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class GoogleAuth @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs = context.getSharedPreferences("cloud_account", Context.MODE_PRIVATE)
    private val _account = MutableStateFlow(readAccount())
    val account: StateFlow<CloudAccount?> = _account.asStateFlow()

    private val webClientId: String get() = context.getString(R.string.google_web_client_id)
    val isConfigured: Boolean get() = !webClientId.startsWith("REPLACE")

    suspend fun signIn(activity: Activity): CloudAccount {
        if (!isConfigured) throw DriveException.NotConfigured()
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val result = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw DriveException.Failed("Unexpected credential")
        val google = GoogleIdTokenCredential.createFrom(cred.data)
        return CloudAccount(google.id, google.displayName, google.profilePictureUri?.toString())
    }

    suspend fun authorize(email: String): String {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
            .setAccount(Account(email, "com.google"))
            .build()
        val result = try {
            Identity.getAuthorizationClient(context).authorize(request).await()
        } catch (e: Exception) {
            throw if (e is java.io.IOException) DriveException.Offline(e) else DriveException.Failed(e.message ?: "Authorization failed", e)
        }
        if (result.hasResolution()) throw DriveException.NeedsConsent(result.pendingIntent!!)
        return result.accessToken ?: throw DriveException.Failed("No access token")
    }

    fun completeConsent(data: Intent?, pending: CloudAccount): String {
        val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        val token = result.accessToken ?: throw DriveException.NotConnected()
        save(pending)
        return token
    }

    fun save(account: CloudAccount) {
        prefs.edit().putString(K_EMAIL, account.email).putString(K_NAME, account.displayName).putString(K_PHOTO, account.photoUrl).apply()
        _account.value = account
    }

    suspend fun token(): String = authorize(account.value?.email ?: throw DriveException.NotConnected())

    suspend fun invalidate(token: String) = withContext(Dispatchers.IO) { runCatching { GoogleAuthUtil.clearToken(context, token) } }

    suspend fun disconnect() {
        val token = runCatching { token() }.getOrNull()
        if (token != null) withContext(Dispatchers.IO) {
            runCatching {
                OkHttpClient().newCall(Request.Builder().url("https://oauth2.googleapis.com/revoke").post(FormBody.Builder().add("token", token).build()).build())
                    .execute().close()
            }
            runCatching { GoogleAuthUtil.clearToken(context, token) }
        }
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        prefs.edit().clear().apply()
        _account.value = null
    }

    private fun readAccount(): CloudAccount? =
        prefs.getString(K_EMAIL, null)?.let { CloudAccount(it, prefs.getString(K_NAME, null), prefs.getString(K_PHOTO, null)) }

    companion object {
        const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"
        private const val K_EMAIL = "email"; private const val K_NAME = "name"; private const val K_PHOTO = "photo"
    }
}
