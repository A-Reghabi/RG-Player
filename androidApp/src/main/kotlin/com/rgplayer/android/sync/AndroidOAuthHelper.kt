package com.rgplayer.android.sync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withTimeoutOrNull

data class OAuthCallbackResult(
    val code: String?,
    val state: String? = null,
    val error: String? = null,
    val errorDescription: String? = null,
) {
    val isSuccess: Boolean get() = !code.isNullOrBlank() && error.isNullOrBlank()
}

/**
 * Handles Google Drive OAuth2 PKCE browser launch and redirect callback capture
 * for the `com.rgplayer.app://oauth2callback` intent filter declared in AndroidManifest.xml.
 */
object AndroidOAuthHelper {
    const val CALLBACK_SCHEME = "com.rgplayer.app"
    const val CALLBACK_HOST = "oauth2callback"
    const val REDIRECT_URI = "$CALLBACK_SCHEME:/oauth2redirect"

    private val _authCodes = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val authCodes: SharedFlow<String> = _authCodes.asSharedFlow()

    private val _callbackResults = MutableSharedFlow<OAuthCallbackResult>(extraBufferCapacity = 4)
    val callbackResults: SharedFlow<OAuthCallbackResult> = _callbackResults.asSharedFlow()

    @Volatile
    var onAuthCodeReceived: ((String) -> Unit)? = null

    @Volatile
    var onAuthError: ((String) -> Unit)? = null

    private val lock = Any()
    private var pendingCodeDeferred: CompletableDeferred<Result<String>>? = null

    /**
     * Opens the OAuth2 authorization URL in the user's default browser.
     */
    fun launchBrowserAuth(context: Context, authUrl: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    }

    /**
     * Launches the browser for OAuth2 PKCE login and suspends until `handleIntent`
     * delivers the redirect callback code or error (or the timeout elapses).
     */
    suspend fun launchAndAwaitAuthCode(
        context: Context,
        authUrl: String,
        timeoutMs: Long = 180_000L,
    ): Result<String> {
        val deferred = CompletableDeferred<Result<String>>()
        synchronized(lock) {
            pendingCodeDeferred?.cancel()
            pendingCodeDeferred = deferred
        }

        return try {
            launchBrowserAuth(context, authUrl)
            withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: Result.failure(IllegalStateException("Google sign-in timed out before callback was received."))
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            synchronized(lock) {
                if (pendingCodeDeferred === deferred) {
                    pendingCodeDeferred = null
                }
            }
        }
    }

    /**
     * Call from `MainActivity.onCreate` and `MainActivity.onNewIntent` to intercept
     * `com.rgplayer.app://oauth2callback?code=...`.
     *
     * @return `true` if the intent was an RG Player OAuth2 callback, `false` otherwise.
     */
    fun handleIntent(intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        val schemeMatches = uri.scheme.equals(CALLBACK_SCHEME, ignoreCase = true)
        val pathMatches = uri.host.equals(CALLBACK_HOST, ignoreCase = true) ||
            uri.path.equals("/oauth2redirect", ignoreCase = true)
        if (!schemeMatches || !pathMatches) {
            return false
        }

        val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
        val state = uri.getQueryParameter("state")?.takeIf { it.isNotBlank() }
        val error = uri.getQueryParameter("error")?.takeIf { it.isNotBlank() }
        val errorDescription = uri.getQueryParameter("error_description")?.takeIf { it.isNotBlank() }

        val result = OAuthCallbackResult(
            code = code,
            state = state,
            error = error,
            errorDescription = errorDescription,
        )
        _callbackResults.tryEmit(result)

        val deferred = synchronized(lock) {
            val current = pendingCodeDeferred
            pendingCodeDeferred = null
            current
        }

        if (code != null) {
            _authCodes.tryEmit(code)
            onAuthCodeReceived?.invoke(code)
            deferred?.complete(Result.success(code))
        } else {
            val message = errorDescription ?: error ?: "OAuth callback did not include an authorization code."
            onAuthError?.invoke(message)
            deferred?.complete(Result.failure(IllegalStateException(message)))
        }

        return true
    }
}
