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
import java.security.MessageDigest

/**
 * In-app update. First read update/index.json from the repository
 * through the jsDelivr mirror (reachable from China, where GitHub
 * itself often is not): it carries the version, notes, file size,
 * sha256 and both download addresses, mirror first and GitHub as
 * the fallback. When the index cannot be read, fall back to the
 * GitHub Releases API exactly as before, so older builds and a
 * broken mirror keep working. A download is handed to the system
 * installer only after its size and sha256 check out (the GitHub
 * asset digest when the API path was used; PK header only when no
 * hash is known at all).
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

    /** update/index.json on main, read through jsDelivr. */
    private const val UPDATE_INDEX_URL =
        "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustSpeak@main/update/index.json"

    data class ReleaseInfo(
        val version: String,
        val notes: String,
        val apkUrl: String,
        /** Domestic mirror address, tried before [apkUrl]. */
        val mirrorUrl: String = "",
        val versionCode: Long = 0,
        /** Expected apk size in bytes; 0 when unknown. */
        val fileSize: Long = 0,
        /** Expected sha256 hex; null when unknown (PK check only). */
        val sha256: String? = null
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
            .getPackageInfo(context.packageName, 0).versionName
            ?: BuildConfig.VERSION_NAME
    } catch (e: Exception) {
        BuildConfig.VERSION_NAME
    }

    private fun currentVersionCode(context: Context): Long = try {
        val info = context.packageManager
            .getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    } catch (e: Exception) {
        BuildConfig.VERSION_CODE.toLong()
    }

    /** Blocking; call from a background dispatcher. */
    fun check(context: Context): CheckResult {
        // Mirror index first; any trouble reading it falls back to
        // the GitHub API, never to "no update".
        val fetched = fetchIndex().takeIf { it is FetchResult.Ok }
            ?: fetchLatest()
        return when (fetched) {
            is FetchResult.Ok ->
                if (Logic.isNewerUpdate(
                        fetched.info.versionCode,
                        fetched.info.version,
                        currentVersionCode(context),
                        currentVersion(context)
                    )
                ) {
                    CheckResult.UpdateAvailable(fetched.info)
                } else {
                    CheckResult.UpToDate
                }
            FetchResult.NoRelease -> CheckResult.NoRelease
            FetchResult.Failed -> CheckResult.Failed
        }
    }

    /** update/index.json via jsDelivr. Failed on any trouble; the
     *  caller then tries the GitHub API. */
    private fun fetchIndex(): FetchResult {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(UPDATE_INDEX_URL).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", "DustSpeak")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return FetchResult.Failed
            }
            val json = JSONObject(
                connection.inputStream.bufferedReader().use { it.readText() }
            )
            val version = json.optString("versionName").trim()
                .removePrefix("v").removePrefix("V")
            val apkUrl = json.optString("downloadUrl").trim()
            if (version.isEmpty() || apkUrl.isEmpty()) {
                return FetchResult.Failed
            }
            FetchResult.Ok(
                ReleaseInfo(
                    version = version,
                    notes = json.optString("notes").trim()
                        .ifEmpty { json.optString("releaseNotes").trim() },
                    apkUrl = apkUrl,
                    mirrorUrl = json.optString("mirrorDownloadUrl").trim(),
                    versionCode = json.optLong("versionCode", 0),
                    fileSize = json.optLong("fileSize", 0),
                    sha256 = json.optString("sha256").trim()
                        .lowercase().ifEmpty { null }
                )
            )
        } catch (e: Exception) {
            FetchResult.Failed
        } finally {
            connection?.disconnect()
        }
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
            var fileSize = 0L
            var sha256: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                val url = asset.optString("browser_download_url")
                if (url.isEmpty()) continue
                // Prefer our own package name if several apks ride along.
                if (name.contains("DustSpeak", ignoreCase = true)) {
                    apkUrl = url
                    fileSize = asset.optLong("size", 0)
                    sha256 = Logic.parseSha256Digest(
                        asset.optString("digest")
                    )
                    break
                }
                if (apkUrl.isEmpty()) {
                    apkUrl = url
                    fileSize = asset.optLong("size", 0)
                    sha256 = Logic.parseSha256Digest(
                        asset.optString("digest")
                    )
                }
            }
            if (apkUrl.isEmpty()) return FetchResult.Failed
            FetchResult.Ok(
                ReleaseInfo(
                    version = version, notes = notes, apkUrl = apkUrl,
                    fileSize = fileSize, sha256 = sha256
                )
            )
        } catch (e: Exception) {
            FetchResult.Failed
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Download the update apk into the app cache, mirror first and
     * GitHub as the fallback. Blocking; call from a background
     * dispatcher. [onProgress] receives 0-100, or -1 when the
     * server does not say how big the file is. [shouldContinue]
     * returning false aborts everything and deletes the partial
     * file. Each finished download is verified (size + sha256,
     * or the PK header when no hash is known) before it counts;
     * a failed check deletes the file and tries the next address.
     * Returns the verified file, or null when every address
     * failed or the user cancelled. Nothing unverified is ever
     * handed to the installer.
     */
    fun download(
        context: Context,
        info: ReleaseInfo,
        onProgress: (Int) -> Unit,
        shouldContinue: () -> Boolean
    ): File? {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "DustSpeak-${info.version}.apk")
        // Clear out leftovers from other versions so the cache
        // does not grow an apk per release.
        dir.listFiles()?.forEach { file ->
            if (file.name != target.name) file.delete()
        }
        val candidates = Logic.downloadCandidates(info.mirrorUrl, info.apkUrl)
        var cancelled = false
        val downloaded = Logic.firstSuccessfulDownload(candidates) { url ->
            if (cancelled) return@firstSuccessfulDownload null
            when (val result = downloadOne(
                url, target, info, onProgress, shouldContinue
            )) {
                is DownloadOneResult.Done -> result.file
                DownloadOneResult.Cancelled -> {
                    cancelled = true
                    null
                }
                DownloadOneResult.Failed -> null
            }
        }
        if (downloaded == null) target.delete()
        return downloaded
    }

    private sealed class DownloadOneResult {
        data class Done(val file: File) : DownloadOneResult()
        object Cancelled : DownloadOneResult()
        object Failed : DownloadOneResult()
    }

    /** One address: download to a .part file, verify, then move
     *  into place. Any failure deletes the partial file. */
    private fun downloadOne(
        url: String,
        target: File,
        info: ReleaseInfo,
        onProgress: (Int) -> Unit,
        shouldContinue: () -> Boolean
    ): DownloadOneResult {
        val partial = File(target.parentFile, target.name + ".part")
        var connection: HttpURLConnection? = null
        return try {
            onProgress(0)
            connection = (URL(url).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DustSpeak")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return DownloadOneResult.Failed
            }
            val total = connection.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var headerOk = false
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (!shouldContinue()) {
                            partial.delete()
                            return DownloadOneResult.Cancelled
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (done == 0L && read >= 2) {
                            // A real apk is a zip; an error page that
                            // slipped through with HTTP 200 is not.
                            headerOk = buffer[0] == 'P'.code.toByte() &&
                                buffer[1] == 'K'.code.toByte()
                        }
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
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
            val actualSha256 = digest.digest()
                .joinToString("") { "%02x".format(it) }
            val verified = Logic.verifyDownload(
                actualSize = partial.length(),
                expectedSize = info.fileSize,
                actualSha256 = actualSha256,
                expectedSha256 = info.sha256,
                pkHeaderOk = headerOk
            )
            if (!verified) {
                partial.delete()
                return DownloadOneResult.Failed
            }
            if (target.exists()) target.delete()
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            DownloadOneResult.Done(target)
        } catch (e: Exception) {
            partial.delete()
            DownloadOneResult.Failed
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
