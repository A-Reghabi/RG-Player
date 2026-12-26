package com.rgplayer.desktop.sync

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

data class OAuthLoopbackResult(
    val code: String,
    val redirectUri: String,
    val state: String? = null,
)

/**
 * Ephemeral local loopback OAuth 2.0 helper for Windows / macOS / Linux desktop apps.
 * Binds a temporary [HttpServer] on `127.0.0.1:0`, opens the user's default browser to the
 * OAuth consent URL, receives the `/callback` authorization code, serves a dark-themed confirmation
 * page, and shuts down the loopback server cleanly.
 */
object DesktopOAuthHelper {

    private const val DEFAULT_TIMEOUT_MS = 180_000L
    private const val CALLBACK_PATH = "/callback"

    /**
     * Runs a full loopback OAuth authorization flow.
     *
     * @param buildAuthUrl Receives the dynamically bound redirect URI (`http://127.0.0.1:<port>/callback`)
     *                     and returns the full authorization URL to open in the user's browser.
     * @param timeoutMs Maximum time to wait for the user to complete sign-in in the browser.
     * @param expectedState Optional CSRF `state` token to verify on callback.
     * @param onBrowserOpened Optional callback invoked once the browser launch has been triggered.
     */
    suspend fun authorize(
        buildAuthUrl: (redirectUri: String) -> String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        expectedState: String? = null,
        onBrowserOpened: ((authUrl: String, redirectUri: String) -> Unit)? = null,
    ): Result<OAuthLoopbackResult> = withContext(Dispatchers.IO) {
        val deferred = CompletableDeferred<Result<OAuthLoopbackResult>>()
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "rgplayer-oauth-loopback").apply { isDaemon = true }
        }
        var server: HttpServer? = null

        try {
            val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server = httpServer
            val port = httpServer.address.port
            val redirectUri = "http://127.0.0.1:$port$CALLBACK_PATH"

            httpServer.createContext(CALLBACK_PATH) { exchange ->
                handleCallback(
                    exchange = exchange,
                    redirectUri = redirectUri,
                    expectedState = expectedState,
                    deferred = deferred,
                )
            }
            httpServer.executor = executor
            httpServer.start()

            val authUrl = buildAuthUrl(redirectUri)
            openInSystemBrowser(authUrl)
            onBrowserOpened?.invoke(authUrl, redirectUri)

            val result = withTimeoutOrNull(timeoutMs) {
                deferred.await()
            } ?: Result.failure(IllegalStateException("OAuth sign-in timed out. Please try again."))

            result
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { server?.stop(1) }
            runCatching { executor.shutdownNow() }
        }
    }

    private fun handleCallback(
        exchange: HttpExchange,
        redirectUri: String,
        expectedState: String?,
        deferred: CompletableDeferred<Result<OAuthLoopbackResult>>,
    ) {
        try {
            val params = parseQueryParams(exchange.requestURI.rawQuery)
            val error = params["error"]
            val errorDescription = params["error_description"]
            val code = params["code"]
            val state = params["state"]

            when {
                !error.isNullOrBlank() -> {
                    val detail = errorDescription?.takeIf { it.isNotBlank() } ?: error
                    sendHtmlResponse(
                        exchange = exchange,
                        statusCode = 400,
                        html = buildHtmlPage(
                            title = "Authorization Cancelled",
                            heading = "Could not connect to RG Player",
                            body = "Authorization returned an error: ${escapeHtml(detail)}. You can close this tab and try again in RG Player.",
                            isSuccess = false,
                        ),
                    )
                    deferred.complete(Result.failure(IllegalStateException("OAuth error: $detail")))
                }

                expectedState != null && state != expectedState -> {
                    sendHtmlResponse(
                        exchange = exchange,
                        statusCode = 400,
                        html = buildHtmlPage(
                            title = "Invalid State",
                            heading = "Security check failed",
                            body = "The OAuth state parameter did not match. Please close this tab and restart sign-in from RG Player.",
                            isSuccess = false,
                        ),
                    )
                    deferred.complete(Result.failure(SecurityException("OAuth state mismatch")))
                }

                code.isNullOrBlank() -> {
                    sendHtmlResponse(
                        exchange = exchange,
                        statusCode = 400,
                        html = buildHtmlPage(
                            title = "Missing Code",
                            heading = "No authorization code received",
                            body = "The callback did not include an authorization code. You can close this tab and try again.",
                            isSuccess = false,
                        ),
                    )
                    deferred.complete(Result.failure(IllegalStateException("OAuth callback missing authorization code")))
                }

                else -> {
                    sendHtmlResponse(
                        exchange = exchange,
                        statusCode = 200,
                        html = buildHtmlPage(
                            title = "Connected to RG Player",
                            heading = "Connected to RG Player — you can close this tab",
                            body = "Your account has been authorized. Return to the RG Player desktop app to continue syncing your library.",
                            isSuccess = true,
                        ),
                    )
                    deferred.complete(
                        Result.success(
                            OAuthLoopbackResult(
                                code = code,
                                redirectUri = redirectUri,
                                state = state,
                            ),
                        ),
                    )
                }
            }
        } catch (t: Throwable) {
            runCatching {
                sendHtmlResponse(
                    exchange = exchange,
                    statusCode = 500,
                    html = buildHtmlPage(
                        title = "RG Player Sign-In Error",
                        heading = "Something went wrong",
                        body = "Please close this tab and retry connecting from RG Player.",
                        isSuccess = false,
                    ),
                )
            }
            deferred.complete(Result.failure(t))
        }
    }

    private fun openInSystemBrowser(url: String) {
        val uri = URI(url)
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(uri)
            return
        }

        val os = System.getProperty("os.name").orEmpty().lowercase()
        val command = when {
            os.contains("win") -> listOf("rundll32", "url.dll,FileProtocolHandler", url)
            os.contains("mac") -> listOf("open", url)
            else -> listOf("xdg-open", url)
        }
        ProcessBuilder(command).start()
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val value = if (eq >= 0) pair.substring(eq + 1) else ""
            val decodedKey = URLDecoder.decode(key, StandardCharsets.UTF_8)
            val decodedValue = URLDecoder.decode(value, StandardCharsets.UTF_8)
            result[decodedKey] = decodedValue
        }
        return result
    }

    private fun sendHtmlResponse(exchange: HttpExchange, statusCode: Int, html: String) {
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "text/html; charset=utf-8")
        exchange.responseHeaders.set("Cache-Control", "no-store")
        exchange.sendResponseHeaders(statusCode, bytes.size.toLong())
        exchange.responseBody.use { out ->
            out.write(bytes)
            out.flush()
        }
    }

    private fun buildHtmlPage(
        title: String,
        heading: String,
        body: String,
        isSuccess: Boolean,
    ): String {
        val badgeColor = if (isSuccess) "#1D9BF0" else "#E91429"
        val icon = if (isSuccess) "&#10003;" else "&#10005;"
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>$title</title>
              <style>
                * { box-sizing: border-box; margin: 0; padding: 0; }
                body {
                  min-height: 100vh;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  background: #121212;
                  color: #FFFFFF;
                  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
                  padding: 24px;
                }
                .card {
                  width: 100%;
                  max-width: 440px;
                  background: #181818;
                  border: 1px solid #282828;
                  border-radius: 16px;
                  padding: 36px 32px;
                  text-align: center;
                  box-shadow: 0 18px 48px rgba(0, 0, 0, 0.45);
                }
                .badge {
                  width: 56px;
                  height: 56px;
                  margin: 0 auto 20px;
                  border-radius: 50%;
                  background: $badgeColor;
                  color: #000000;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  font-size: 28px;
                  font-weight: 700;
                }
                h1 {
                  font-size: 20px;
                  font-weight: 700;
                  line-height: 1.35;
                  margin-bottom: 12px;
                }
                p {
                  font-size: 14px;
                  line-height: 1.6;
                  color: #B3B3B3;
                }
              </style>
            </head>
            <body>
              <div class="card">
                <div class="badge">$icon</div>
                <h1>$heading</h1>
                <p>$body</p>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
