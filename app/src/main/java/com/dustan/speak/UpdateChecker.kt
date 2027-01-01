package com.dustan.speak

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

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

    /** Own formal signing cert, pinned; self-update gate. */
    private val OWN_CERTS = setOf(
        "8526a9d3ef728d0952caf56f946a420be48e082cca55025f712a418f47c6af71"
    )

    /**
     * Cancellation handle for one download: cancelling disconnects
     * the live connection at once instead of waiting for the next
     * read, and the partial file is deleted by the download loop.
     */
    class DownloadHandle {
        val cancelled = AtomicBoolean(false)
        @Volatile var connection: HttpURLConnection? = null
        fun cancel() {
            cancelled.set(true)
            try { connection?.disconnect() } catch (e: Exception) { }
        }
    }

    /** Single writer per app: keys of downloads now running. */
    private val activeDownloads: MutableSet<String> =
        ConcurrentHashMap.newKeySet()
    /** Absolute paths being written; cleanup must skip these. */
    private val activeTargets: MutableSet<String> =
        ConcurrentHashMap.newKeySet()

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
        val sha256: String? = null,
        /** Chunked domestic mirror (DustOra), tried first. */
        val chunks: List<OpenApps.Chunk> = emptyList()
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
        shouldContinue: () -> Boolean,
        dirName: String = "updates",
        fileName: String = "DustSpeak-${info.version}.apk",
        handle: DownloadHandle? = null,
        expectedPkg: String? = null,
        expectedVersion: String? = null,
        pinnedCerts: Set<String>? = null
    ): File? {
        val dir = File(context.cacheDir, dirName).apply { mkdirs() }
        val target = File(dir, fileName)
        val prefix = fileName.substringBefore('-')
        // Single writer per app. A start right after cancelling
        // the previous download waits for that one to finish
        // winding down instead of failing at once; only a start
        // that is itself cancelled, or one still blocked after
        // the wait, gives up.
        val writerKey = "$dirName/$prefix"
        var waitedMs = 0L
        while (!activeDownloads.add(writerKey)) {
            if (!shouldContinue() ||
                handle?.cancelled?.get() == true ||
                waitedMs >= 15_000
            ) {
                return null
            }
            try {
                Thread.sleep(100)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }
            waitedMs += 100
        }
        activeTargets += target.absolutePath
        activeTargets += File(dir, target.name + ".part").absolutePath
        try {
            // Clear leftovers of the same app from other versions
            // and residual .part files, skipping anything a live
            // download is writing. Other apps are left alone.
            dir.listFiles()?.forEach { file ->
                if (file.name != target.name &&
                    file.absolutePath !in activeTargets &&
                    file.name.startsWith("$prefix-")
                ) {
                    file.delete()
                }
            }
            fun alive() = shouldContinue() &&
                handle?.cancelled?.get() != true
            // Cache reuse goes through the very same full check
            // (size, sha256, package, version, pinned signer).
            if (target.exists()) {
                if (verifyFileFull(
                        context, target, info,
                        expectedPkg, expectedVersion, pinnedCerts
                    )
                ) {
                    onProgress(100)
                    return target
                }
                target.delete()
            }
            val candidates =
                Logic.downloadCandidates(info.mirrorUrl, info.apkUrl)
            var cancelled = false
            // Chunked domestic mirror first (DustOra), then the
            // mirror package, GitHub last. Every path faces the
            // same size+hash+archive gate before it counts.
            if (info.chunks.isNotEmpty() && alive()) {
                when (val result = downloadChunks(
                    info.chunks, target, info, onProgress, ::alive, handle
                )) {
                    is DownloadOneResult.Done -> {
                        if (verifyArchive(
                                context, result.file,
                                expectedPkg, expectedVersion,
                                pinnedCerts
                            )
                        ) {
                            return result.file
                        }
                        result.file.delete()
                    }
                    DownloadOneResult.Cancelled -> cancelled = true
                    DownloadOneResult.Failed -> { }
                }
            }
            val downloaded =
                Logic.firstSuccessfulDownload(candidates) { url ->
                    if (cancelled || !alive()) {
                        cancelled = true
                        return@firstSuccessfulDownload null
                    }
                    when (val result = downloadOne(
                        url, target, info, onProgress, ::alive, handle
                    )) {
                        is DownloadOneResult.Done -> {
                            // Archive gate on top of size+hash:
                            // package, version, pinned signer.
                            if (verifyArchive(
                                    context, result.file,
                                    expectedPkg, expectedVersion,
                                    pinnedCerts
                                )
                            ) {
                                result.file
                            } else {
                                result.file.delete()
                                null
                            }
                        }
                        DownloadOneResult.Cancelled -> {
                            cancelled = true
                            null
                        }
                        DownloadOneResult.Failed -> null
                    }
                }
            if (downloaded == null) {
                target.delete()
                File(dir, target.name + ".part").delete()
            }
            return downloaded
        } finally {
            activeDownloads -= writerKey
            activeTargets -= target.absolutePath
            activeTargets -= File(dir, target.name + ".part").absolutePath
        }
    }

    /** Full check of a file already on disk: size + sha256 (or PK
     *  header when no hash is known) plus the archive gate. */
    fun verifyFileFull(
        context: Context,
        file: File,
        info: ReleaseInfo,
        expectedPkg: String?,
        expectedVersion: String?,
        pinnedCerts: Set<String>?
    ): Boolean {
        if (!file.exists() || file.length() <= 0) return false
        val digest = MessageDigest.getInstance("SHA-256")
        var headerOk = false
        try {
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var first = true
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (first && read >= 2) {
                        headerOk = buffer[0] == 'P'.code.toByte() &&
                            buffer[1] == 'K'.code.toByte()
                    }
                    first = false
                    digest.update(buffer, 0, read)
                }
            }
        } catch (e: Exception) {
            return false
        }
        val actualSha256 = digest.digest()
            .joinToString("") { "%02x".format(it) }
        if (!Logic.verifyDownload(
                file.length(), info.fileSize,
                actualSha256, info.sha256, headerOk
            )
        ) {
            return false
        }
        return verifyArchive(
            context, file, expectedPkg, expectedVersion, pinnedCerts
        )
    }

    /**
     * Archive gate: when an expected package is given, the apk's
     * own package name and version name must match exactly and
     * every current signer must be in the pinned set. No expected
     * package (legacy callers) keeps the old behaviour.
     */
    fun verifyArchive(
        context: Context,
        file: File,
        expectedPkg: String?,
        expectedVersion: String?,
        pinnedCerts: Set<String>?
    ): Boolean {
        if (expectedPkg == null) return true
        val info = archiveInfo(context, file) ?: return false
        return Logic.verifyOpenAppPackage(
            expectedPkg = expectedPkg,
            expectedVersion = expectedVersion.orEmpty(),
            archivePkg = info.first,
            archiveVersion = info.second,
            certSha256 = info.third,
            pinnedCerts = pinnedCerts.orEmpty()
        )
    }

    /**
     * Archive package name, version name and current signer
     * SHA-256 list. Android 9+ reads signingInfo; Android 8
     * (API 26-27) has no signingInfo, so it falls back to
     * GET_SIGNATURES instead of treating the package as unsigned
     * and deleting it. The same fallback covers an empty
     * signingInfo on newer systems.
     */
    private fun archiveInfo(
        context: Context,
        file: File
    ): Triple<String?, String?, List<String>>? {
        fun certHashes(sigs: Array<Signature>?): List<String> =
            sigs?.map { sig ->
                MessageDigest.getInstance("SHA-256")
                    .digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            } ?: emptyList()
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                ) ?: return null
                val certs = certHashes(
                    info.signingInfo?.apkContentsSigners
                )
                if (certs.isNotEmpty()) {
                    return Triple(info.packageName, info.versionName, certs)
                }
                // Empty signingInfo: fall through to signatures
                // rather than rejecting a good package outright.
            }
            @Suppress("DEPRECATION")
            val info = pm.getPackageArchiveInfo(
                file.absolutePath, PackageManager.GET_SIGNATURES
            ) ?: return null
            @Suppress("DEPRECATION")
            Triple(
                info.packageName, info.versionName,
                certHashes(info.signatures)
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Opening the open-apps dialog: clear old packages and
     * residual .part files, skipping anything being downloaded.
     * [keepNames] holds the current-version caches worth reusing;
     * they still face the full check before any install.
     */
    fun cleanOpenAppsCache(
        context: Context,
        keepNames: Set<String>,
        prefixes: List<String> = OpenApps.APPS.map { it.repo }
    ) {
        val dir = File(context.cacheDir, "openapps")
        val files = dir.listFiles() ?: return
        val names = files.map { it.name }
        val keep = keepNames + files
            .filter { it.absolutePath in activeTargets }
            .map { it.name }
        Logic.openAppCacheToClean(names, keep, prefixes)
            .forEach { name -> File(dir, name).delete() }
    }

    /** Own pinned certs for the self-update archive gate. */
    fun ownCerts(): Set<String> = OWN_CERTS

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
        shouldContinue: () -> Boolean,
        handle: DownloadHandle? = null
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
            handle?.connection = connection
            if (!shouldContinue()) {
                return DownloadOneResult.Cancelled
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return if (!shouldContinue()) {
                    DownloadOneResult.Cancelled
                } else {
                    DownloadOneResult.Failed
                }
            }
            val total = connection.contentLengthLong
            if (total > Logic.downloadWriteCap(info.fileSize)) {
                return DownloadOneResult.Failed
            }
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
                        // Never write past the expected size (or
                        // the fallback ceiling): truncate here and
                        // fail, instead of filling the storage.
                        if (Logic.exceedsWriteCap(done, read, info.fileSize)) {
                            partial.delete()
                            return DownloadOneResult.Failed
                        }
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
            if (!shouldContinue()) {
                partial.delete()
                return DownloadOneResult.Cancelled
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
            // A disconnect from cancel lands here as an IO error;
            // report it as cancelled, never as a plain failure.
            if (!shouldContinue() || handle?.cancelled?.get() == true) {
                DownloadOneResult.Cancelled
            } else {
                DownloadOneResult.Failed
            }
        } finally {
            if (handle?.connection === connection) {
                handle?.connection = null
            }
            connection?.disconnect()
        }
    }

    /**
     * Chunked domestic mirror (DustOra): fetch each chunk in
     * order (three jsDelivr hosts per chunk), verify every
     * chunk's size+sha256 as it lands, append to the .part file,
     * then the same whole-package check as a single download.
     * Cancel disconnects the live chunk and deletes the partial.
     */
    private fun downloadChunks(
        chunks: List<OpenApps.Chunk>,
        target: File,
        info: ReleaseInfo,
        onProgress: (Int) -> Unit,
        shouldContinue: () -> Boolean,
        handle: DownloadHandle? = null
    ): DownloadOneResult {
        val partial = File(target.parentFile, target.name + ".part")
        val total = chunks.sumOf { it.size }
        if (total <= 0 || total > Logic.downloadWriteCap(info.fileSize)) {
            return DownloadOneResult.Failed
        }
        var done = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        var headerOk = false
        try {
            onProgress(0)
            partial.outputStream().use { output ->
                for (chunk in chunks) {
                    var chunkDone = false
                    for (url in Logic.jsDelivrVariants(chunk.url)) {
                        if (!shouldContinue()) {
                            partial.delete()
                            return DownloadOneResult.Cancelled
                        }
                        var connection: HttpURLConnection? = null
                        val chunkDigest =
                            MessageDigest.getInstance("SHA-256")
                        var chunkBytes = 0L
                        // Buffer one chunk (8MB) so a failed host
                        // never leaves half a chunk in the file.
                        val buffer = java.io.ByteArrayOutputStream()
                        try {
                            connection = (URL(url).openConnection()
                                as HttpURLConnection).apply {
                                connectTimeout = 15_000
                                readTimeout = 30_000
                                instanceFollowRedirects = true
                                setRequestProperty("User-Agent", "DustSpeak")
                            }
                            handle?.connection = connection
                            if (connection.responseCode !=
                                HttpURLConnection.HTTP_OK
                            ) {
                                continue
                            }
                            connection.inputStream.use { input ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    if (!shouldContinue()) {
                                        partial.delete()
                                        return DownloadOneResult.Cancelled
                                    }
                                    val read = input.read(buf)
                                    if (read < 0) break
                                    if (chunkBytes + read > chunk.size) {
                                        break
                                    }
                                    buffer.write(buf, 0, read)
                                    chunkDigest.update(buf, 0, read)
                                    chunkBytes += read
                                    onProgress(
                                        ((done + chunkBytes) * 100 / total)
                                            .toInt().coerceIn(0, 100)
                                    )
                                }
                            }
                        } catch (e: Exception) {
                            if (!shouldContinue() ||
                                handle?.cancelled?.get() == true
                            ) {
                                partial.delete()
                                return DownloadOneResult.Cancelled
                            }
                            continue
                        } finally {
                            if (handle?.connection === connection) {
                                handle?.connection = null
                            }
                            connection?.disconnect()
                        }
                        val chunkSha = chunkDigest.digest()
                            .joinToString("") { "%02x".format(it) }
                        if (chunkBytes == chunk.size &&
                            chunkSha == chunk.sha256.lowercase()
                        ) {
                            val bytes = buffer.toByteArray()
                            if (done == 0L && bytes.size >= 2) {
                                headerOk =
                                    bytes[0] == 'P'.code.toByte() &&
                                        bytes[1] == 'K'.code.toByte()
                            }
                            output.write(bytes)
                            digest.update(bytes)
                            done += chunkBytes
                            chunkDone = true
                            break
                        }
                    }
                    if (!chunkDone) {
                        partial.delete()
                        return DownloadOneResult.Failed
                    }
                }
            }
        } catch (e: Exception) {
            partial.delete()
            return if (!shouldContinue() ||
                handle?.cancelled?.get() == true
            ) {
                DownloadOneResult.Cancelled
            } else {
                DownloadOneResult.Failed
            }
        }
        if (!shouldContinue()) {
            partial.delete()
            return DownloadOneResult.Cancelled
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
        onProgress(100)
        return DownloadOneResult.Done(target)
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
        // Never silent: a missing file_paths entry once made
        // every sibling-app install fail with no trace.
        android.util.Log.e(
            "DustSpeak", "install failed for ${file.absolutePath}", e
        )
        false
    }
}
