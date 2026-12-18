package com.dustan.speak

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app update against the GitHub Releases of the DustSpeak
 * repository. The latest release's tag is the version, its body is
 * shown as the update notes, and its .apk asset is what gets
 * downloaded and handed to the system installer.
 *
 * Everything fails soft so the automatic daily check can stay
 * silent. "No release yet" (404) is told apart from a real
 * failure (no network, server error, release without an .apk
 * asset) so a manual check does not blame the network when
 * there simply is no newer version published.
 */
object UpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/15482105zl-wq/DustSpeak/releases/latest"

    data class ReleaseInfo(
        val version: String,
        val notes: String,
        val apkUrl: String
    )

    sealed class CheckResult {
        object UpToDate : CheckResult()
        data class UpdateAvailable(val info: ReleaseInfo) : CheckResult()
        /** The repository has no release published yet (404). */
        object NoRelease : CheckResult()
        /** Network or server trouble; nothing could be checked. */
        object Failed : CheckResult()
    }

    private sealed class FetchResult {
        data class Ok(val info: ReleaseInfo) : FetchResult()
        object NoRelease : FetchResult()
        object Failed : FetchResult()
    }

    fun currentVersion(context: Context): String = try {
        context.packageManager
            .getPackageInfo(context.packageName, 0).versionName ?: "1.0.14"
    } catch (e: Exception) {
        "1.0.14"
    }

    /** Blocking; call from a background dispatcher. */
    fun check(context: Context): CheckResult =
        when (val fetched = fetchLatest()) {
            is FetchResult.Ok ->
                if (Logic.isNewerVersion(
                        fetched.info.version, currentVersion(context)
                    )
                ) {
                    CheckResult.UpdateAvailable(fetched.info)
                } else {
                    CheckResult.UpToDate
                }
            FetchResult.NoRelease -> CheckResult.NoRelease
            FetchResult.Failed -> CheckResult.Failed
        }

    private fun fetchLatest(): FetchResult {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(LATEST_RELEASE_URL).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DustSpeak")
            }
            if (connection.responseCode ==
                HttpURLConnection.HTTP_NOT_FOUND
            ) {
                return FetchResult.NoRelease
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return FetchResult.Failed
            }
            val json = JSONObject(
                connection.inputStream.bufferedReader().use { it.readText() }
            )
            val version = json.optString("tag_name").trim()
                .removePrefix("v").removePrefix("V")
            if (version.isEmpty()) return FetchResult.Failed
            val notes = json.optString("body").trim()
            val assets = json.optJSONArray("assets") ?: return FetchResult.Failed
            var apkUrl = ""
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                val url = asset.optString("browser_download_url")
                if (url.isEmpty()) continue
                // Prefer our own package name if several apks ride along.
                if (name.contains("DustSpeak", ignoreCase = true)) {
                    apkUrl = url
                    break
                }
                if (apkUrl.isEmpty()) apkUrl = url
            }
            if (apkUrl.isEmpty()) return FetchResult.Failed
            FetchResult.Ok(ReleaseInfo(version = version, notes = notes, apkUrl = apkUrl))
        } catch (e: Exception) {
            FetchResult.Failed
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Download the release apk into the app cache. Blocking; call
     * from a background dispatcher. [onProgress] receives 0-100, or
     * -1 when the server does not say how big the file is.
     * [shouldContinue] returning false aborts and deletes the
     * partial file. Returns the finished file, or null on failure.
     */
    fun download(
        context: Context,
        info: ReleaseInfo,
        onProgress: (Int) -> Unit,
        shouldContinue: () -> Boolean
    ): File? {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "DustSpeak-${info.version}.apk")
        val partial = File(dir, target.name + ".part")
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(info.apkUrl).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DustSpeak")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return null
            }
            val total = connection.contentLengthLong
            var done = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (!shouldContinue()) {
                            partial.delete()
                            return null
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(
                            if (total > 0) {
                                (done * 100 / total).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                        )
                    }
                }
            }
            // A real apk is a zip; anything else (an error page that
            // slipped through with HTTP 200) is not handed to the
            // installer.
            val header = ByteArray(2)
            val headerOk = partial.inputStream().use {
                it.read(header) == 2 &&
                    header[0] == 'P'.code.toByte() &&
                    header[1] == 'K'.code.toByte()
            }
            if (!headerOk || partial.length() == 0L) {
                partial.delete()
                return null
            }
            if (target.exists()) target.delete()
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            target
        } catch (e: Exception) {
            partial.delete()
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Android 8+ asks per app before it may install packages. */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (ignored: Exception) {
                // Nothing sensible left to open.
            }
        }
    }

    /** Hand the downloaded apk to the system installer. */
    fun install(context: Context, file: File): Boolean = try {
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    } catch (e: Exception) {
        false
    }
}
