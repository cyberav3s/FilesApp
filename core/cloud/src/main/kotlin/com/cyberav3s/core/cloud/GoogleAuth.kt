package com.cyberav3s.core.cloud

import android.accounts.Account
import android.content.Context
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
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

    /**
     * Drive access uses Google's Authorization API only: it shows the account picker and the Drive
     * consent screen itself, so no web client ID / ID-token sign-in is needed. What it does need is an
     * Android OAuth client (package name + SHA-1 of the signing key) in the Cloud project with the Drive API enabled.
     */
    val isConfigured: Boolean get() = true

    /** Starts the connect flow for a new account. Throws [DriveException.NeedsConsent] when Google needs to show UI. */
    suspend fun connect(): String = authorize(null)

    suspend fun authorize(email: String?): String {
        val builder = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
        if (email != null) builder.setAccount(Account(email, "com.google"))
        val result = try {
            Identity.getAuthorizationClient(context).authorize(builder.build()).await()
        } catch (e: Exception) {
            throw mapError(e)
        }
        if (result.hasResolution()) throw DriveException.NeedsConsent(result.pendingIntent!!)
        return result.accessToken ?: throw DriveException.Failed("No access token")
    }

    /** Finishes the picker/consent screen and returns the access token. */
    fun completeConsent(data: Intent?): String {
        val result = try {
            Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        } catch (e: Exception) {
            throw mapError(e)
        }
        return result.accessToken ?: throw DriveException.NotConnected()
    }

    /** Looks up who the token belongs to, so the account can be remembered and shown. */
    suspend fun accountFor(token: String): CloudAccount = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/about?fields=user(displayName,emailAddress,photoLink)")
            .header("Authorization", "Bearer $token")
            .get().build()
        val body = try {
            OkHttpClient().newCall(request).execute().use { r ->
                if (!r.isSuccessful) {
                    if (r.code == 403) throw DriveException.Misconfigured()
                    throw DriveException.Failed("Couldn't read the Google account (HTTP ${r.code})")
                }
                r.body?.string().orEmpty()
            }
        } catch (e: DriveException) {
            throw e
        } catch (e: java.io.IOException) {
            throw DriveException.Offline(e)
        }
        val user = org.json.JSONObject(body).optJSONObject("user") ?: throw DriveException.Failed("No account in response")
        val email = user.optString("emailAddress").takeIf { it.isNotBlank() } ?: throw DriveException.Failed("No email in response")
        CloudAccount(email, user.optString("displayName").ifBlank { null }, user.optString("photoLink").ifBlank { null })
    }

    private fun mapError(e: Exception): DriveException {
        android.util.Log.w("GoogleAuth", "Authorization failed", e)
        val api = e as? com.google.android.gms.common.api.ApiException
        return when {
            e is DriveException -> e
            api?.statusCode == com.google.android.gms.common.api.CommonStatusCodes.DEVELOPER_ERROR -> DriveException.Misconfigured(e)
            api?.statusCode == com.google.android.gms.common.api.CommonStatusCodes.NETWORK_ERROR -> DriveException.Offline(e)
            api?.statusCode == com.google.android.gms.common.api.CommonStatusCodes.CANCELED || api?.statusCode == 12501 -> DriveException.Cancelled()
            e is java.io.IOException -> DriveException.Offline(e)
            else -> DriveException.Failed(e.message ?: "Authorization failed", e)
        }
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
