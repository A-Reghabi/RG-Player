package com.rgplayer.shared.update

import com.rgplayer.shared.model.RgPlayerAppInfo
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class UpdatePlatform {
    ANDROID_ARM64,
    ANDROID_ARMV7,
    ANDROID_UNIVERSAL,
    WINDOWS,
    MACOS,
    MACOS_ARM64,
    MACOS_X64,
    LINUX,
}

enum class UpdateCheckStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    ERROR,
}

data class UpdateCheckState(
    val status: UpdateCheckStatus = UpdateCheckStatus.IDLE,
    val currentVersion: String = RgPlayerAppInfo.VERSION_NAME,
    val latestVersion: String? = null,
    val releaseUrl: String = "${RgPlayerAppInfo.GITHUB_REPO_URL}/releases/latest",
    val directDownloadUrl: String = "${RgPlayerAppInfo.GITHUB_REPO_URL}/releases/latest",
    val releaseNotes: String = "",
    val errorMessage: String? = null,
)

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

@Serializable
private data class GitHubLatestReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList(),
)

/**
 * Checks the official public GitHub Releases API for newer versions of RG Player
 * and resolves the best direct download URL for the current platform/ABI.
 */
class UpdateCheckerService(
    private val owner: String = RgPlayerAppInfo.GITHUB_OWNER,
    private val repo: String = RgPlayerAppInfo.GITHUB_REPO_NAME,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 12_000
            connectTimeoutMillis = 8_000
            socketTimeoutMillis = 12_000
        }
    }

    suspend fun checkLatestRelease(
        currentVersion: String = RgPlayerAppInfo.VERSION_NAME,
        platform: UpdatePlatform = UpdatePlatform.WINDOWS,
    ): UpdateCheckState {
        val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val fallbackReleaseUrl = "https://github.com/$owner/$repo/releases/latest"

        return runCatching {
            val response = client.get(apiUrl) {
                header(HttpHeaders.Accept, "application/vnd.github+json")
                header(HttpHeaders.UserAgent, "RGPlayer/$currentVersion")
            }
            if (!response.status.isSuccess()) {
                return UpdateCheckState(
                    status = UpdateCheckStatus.ERROR,
                    currentVersion = currentVersion,
                    releaseUrl = fallbackReleaseUrl,
                    directDownloadUrl = fallbackReleaseUrl,
                    errorMessage = "GitHub returned HTTP ${response.status.value}. You can check Releases manually.",
                )
            }

            val payload = json.decodeFromString(
                GitHubLatestReleaseResponse.serializer(),
                response.bodyAsText(),
            )
            val latestVersion = normalizeVersion(payload.tagName.ifBlank { payload.name })
            val releaseUrl = payload.htmlUrl.ifBlank { fallbackReleaseUrl }
            val downloadUrl = selectDownloadUrl(payload.assets, platform, releaseUrl)
            val notesSnippet = payload.body
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("**Full Changelog**") }
                .take(4)
                .joinToString("\n")

            if (latestVersion.isBlank()) {
                UpdateCheckState(
                    status = UpdateCheckStatus.ERROR,
                    currentVersion = currentVersion,
                    releaseUrl = releaseUrl,
                    directDownloadUrl = downloadUrl,
                    errorMessage = "Could not parse latest release version.",
                )
            } else if (isNewerVersion(currentVersion, latestVersion)) {
                UpdateCheckState(
                    status = UpdateCheckStatus.UPDATE_AVAILABLE,
                    currentVersion = normalizeVersion(currentVersion),
                    latestVersion = latestVersion,
                    releaseUrl = releaseUrl,
                    directDownloadUrl = downloadUrl,
                    releaseNotes = notesSnippet,
                )
            } else {
                UpdateCheckState(
                    status = UpdateCheckStatus.UP_TO_DATE,
                    currentVersion = normalizeVersion(currentVersion),
                    latestVersion = latestVersion,
                    releaseUrl = releaseUrl,
                    directDownloadUrl = downloadUrl,
                )
            }
        }.getOrElse { err ->
            UpdateCheckState(
                status = UpdateCheckStatus.ERROR,
                currentVersion = normalizeVersion(currentVersion),
                releaseUrl = fallbackReleaseUrl,
                directDownloadUrl = fallbackReleaseUrl,
                errorMessage = "Unable to check for updates: ${err.message ?: "Check your internet connection"}",
            )
        }
    }

    fun close() {
        runCatching { client.close() }
    }

    companion object {
        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")

        /**
         * Numeric semantic version comparison (e.g. `1.10.0 > 1.2.0`, `v1.0.1 > 1.0.0`).
         */
        fun isNewerVersion(current: String, latest: String): Boolean {
            val curParts = parseVersionNumbers(current)
            val latParts = parseVersionNumbers(latest)
            if (curParts.isEmpty() || latParts.isEmpty()) return false
            val maxLen = maxOf(curParts.size, latParts.size)
            for (i in 0 until maxLen) {
                val c = curParts.getOrElse(i) { 0 }
                val l = latParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }

        private fun parseVersionNumbers(raw: String): List<Int> {
            val core = normalizeVersion(raw).substringBefore('-').substringBefore('+')
            return core.split('.').mapNotNull { it.trim().toIntOrNull() }
        }

        fun selectDownloadUrl(
            assets: List<GitHubReleaseAsset>,
            platform: UpdatePlatform,
            fallbackReleaseUrl: String,
        ): String {
            fun findByExact(name: String): String? =
                assets.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    ?.browserDownloadUrl?.takeIf { it.isNotBlank() }

            fun findByContains(part: String, ext: String): String? =
                assets.firstOrNull {
                    it.name.contains(part, ignoreCase = true) && it.name.endsWith(ext, ignoreCase = true)
                }?.browserDownloadUrl?.takeIf { it.isNotBlank() }

            return when (platform) {
                UpdatePlatform.ANDROID_ARM64 ->
                    findByExact("RG-Player-android-arm64-v8a.apk")
                        ?: findByContains("arm64-v8a", ".apk")
                        ?: findByExact("RG-Player-android-universal.apk")
                        ?: findByContains("universal", ".apk")
                        ?: fallbackReleaseUrl

                UpdatePlatform.ANDROID_ARMV7 ->
                    findByExact("RG-Player-android-armeabi-v7a.apk")
                        ?: findByContains("armeabi-v7a", ".apk")
                        ?: findByExact("RG-Player-android-universal.apk")
                        ?: findByContains("universal", ".apk")
                        ?: fallbackReleaseUrl

                UpdatePlatform.ANDROID_UNIVERSAL ->
                    findByExact("RG-Player-android-universal.apk")
                        ?: findByContains("universal", ".apk")
                        ?: fallbackReleaseUrl

                UpdatePlatform.WINDOWS ->
                    findByExact("RG-Player-windows-setup.exe")
                        ?: findByContains("windows-setup", ".exe")
                        ?: findByExact("RG-Player-windows-setup.msi")
                        ?: findByContains("windows", ".msi")
                        ?: fallbackReleaseUrl

                UpdatePlatform.MACOS_ARM64 ->
                    findByExact("RG-Player-macos-arm64.dmg")
                        ?: findByContains("macos-arm64", ".dmg")
                        ?: findByContains("macos", ".dmg")
                        ?: fallbackReleaseUrl

                UpdatePlatform.MACOS_X64 ->
                    findByExact("RG-Player-macos-x64.dmg")
                        ?: findByContains("macos-x64", ".dmg")
                        ?: findByContains("macos", ".dmg")
                        ?: fallbackReleaseUrl

                UpdatePlatform.MACOS ->
                    findByExact("RG-Player-macos-arm64.dmg")
                        ?: findByContains("macos", ".dmg")
                        ?: fallbackReleaseUrl

                UpdatePlatform.LINUX -> fallbackReleaseUrl
            }
        }
    }
}
