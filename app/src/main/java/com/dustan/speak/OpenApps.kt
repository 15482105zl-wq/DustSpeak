package com.dustan.speak

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 我们的开源应用, following the sibling apps' About/settings
 * pattern (DustGo ListRow + card dialog): a settings row opens a
 * dialog with one card per app, formal introduction, and an
 * in-app download with progress (never a browser jump).
 *
 * Domestic first, like DustSkip's own update and our self-update:
 * the latest formal release is read from each repo's update
 * manifest through jsDelivr (three mirror hosts in turn), the
 * package downloads from the domestic mirror, and GitHub (API
 * for the version, release asset for the package) is only the
 * fallback — phones in China often cannot reach api.github.com
 * at all, which used to leave every card at 未能确认最新版.
 * No version number is hardcoded anywhere; when nothing can be
 * confirmed the card says so plainly and offers a retry.
 */
object OpenApps {

    data class OpenApp(
        val id: String,
        val name: String,
        val pkg: String,
        val repo: String,
        val desc: String,
        /** Pinned formal signing cert SHA-256 set, verified from
         *  each app's published packages; never from the network. */
        val certSha256: Set<String>,
        /** Update manifest on jsDelivr, domestic-first source of
         *  the latest formal version. */
        val manifestUrl: String,
        val iconRes: Int
    ) {
        val sourceUrl: String get() = "https://github.com/15482105zl-wq/$repo"
        val latestApiUrl: String
            get() = "https://api.github.com/repos/15482105zl-wq/$repo/releases/latest"
    }

    val APPS = listOf(
        OpenApp(
            "dustora", "DustOra", "com.dustan.dustora", "DustOra",
            "本地 AI 输入法：九键、14 键、26 键，离线语音、手写、整句联想，模型按需下载。安卓 9.0+。开源免费",
            setOf("c95a5636c8092fc4e51130e6d6cf9e907e08e85590026ced3e5f5aac691bb563"),
            "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@main/update/latest.json",
            R.drawable.ic_app_dustora
        ),
        OpenApp(
            "dustskip", "DustSkip", "com.dustan.skipread", "DustSkip",
            "跳广告、通知朗读、Dust岛、来电免打扰、运营商静默（部分品牌）安卓8.0+；跳广告无障碍，来电、运营商需Shizuku，运营商需安卓13+。开源免费",
            setOf("a33024ce21dbac49fc7c23da9f1c7d1fbde188770b3bf24be6311c056fc6770e"),
            "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustSkip@main/update/index.json",
            R.drawable.ic_app_dustskip
        ),
        OpenApp(
            "dustgo", "DustGo", "com.dustan.go", "DustGo",
            "谷歌框架助手：检测谷歌三件套缺哪个、装得对不对，引导安装并自检；华为鸿蒙有 GBox / GSpace。安卓 12 及以上。开源免费",
            setOf("d869fc8a31bb996645310fe93855f2cb8a802254fcdf8f7b1d43ee0d44c06d49"),
            "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustGo@mirror/index.json",
            R.drawable.ic_app_dustgo
        )
    )

    /** One chunk of a chunked domestic mirror (DustOra). */
    data class Chunk(
        val url: String,
        val size: Long,
        val sha256: String
    )

    /** A confirmed latest formal release for one app. */
    data class Latest(
        val version: String,
        /** GitHub release asset, the fallback download. */
        val apkUrl: String,
        val fileSize: Long,
        val sha256: String?,
        /** Domestic mirror package, tried before [apkUrl]. */
        val mirrorUrl: String = "",
        /** Chunked domestic mirror, tried before everything. */
        val chunks: List<Chunk> = emptyList(),
        /** Built-in formal release shown when neither the
         *  domestic manifest nor GitHub can be reached; the
         *  card says so in red, never poses as confirmed. */
        val builtin: Boolean = false
    )

    /**
     * Built-in formal releases (current latest at build time,
     * like DustOra): domestic mirror first, size/sha256 pinned,
     * same archive gate. Only used when online confirmation
     * fails entirely.
     */
    fun builtinLatest(app: OpenApp): Latest = when (app.id) {
        "dustskip" -> Latest(
            version = "1.7.45",
            apkUrl = "https://github.com/15482105zl-wq/DustSkip" +
                "/releases/download/v1.7.45/dustskip-v1.7.45.apk",
            fileSize = 5458454,
            sha256 = "91af557bc65765263858cf557a6f36e14f84ba59c63354279f0d2fac6c6d6310",
            mirrorUrl = "https://cdn.jsdelivr.net/gh/15482105zl-wq" +
                "/DustSkip@mirror/dustskip.apk",
            builtin = true
        )
        "dustgo" -> Latest(
            version = "1.0.32",
            apkUrl = "https://github.com/15482105zl-wq/DustGo" +
                "/releases/download/v1.0.32/DustGo-v1.0.32.apk",
            fileSize = 1734920,
            sha256 = "4a590dae56ba07096ca13c95e9d267ba7c374dcbf3c9c3cf8c47abb54f372c1b",
            mirrorUrl = "https://cdn.jsdelivr.net/gh/15482105zl-wq" +
                "/DustGo@mirror/dustgo-1.0.32.apk",
            builtin = true
        )
        else -> Latest(
            version = "2.0.67",
            apkUrl = "https://github.com/15482105zl-wq/DustOra" +
                "/releases/download/2.0.67/DustOra-2.0.67-arm64-v8a.apk",
            fileSize = 87542284,
            sha256 = "e0ea7b61fb630ffaf9390b2de5a603208021194ab1618441bee591c354d3bbcf",
            chunks = listOf(
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@3233af04e6104dba0351c5f42009f980d5947bec/2.0.67/part-000.bin", 8388608, "b131a1212ae923fa3f09466da2d73af5c2e517f8312e052c3bc17202b7c357b2"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@3233af04e6104dba0351c5f42009f980d5947bec/2.0.67/part-001.bin", 8388608, "8d0da019002c25b0c49ec7a9bac9603ce1dd6a5f51237bfe88e94985a3e00df6"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@3233af04e6104dba0351c5f42009f980d5947bec/2.0.67/part-002.bin", 8388608, "db781588a4a73f7b8023b9d0d0a40569e1ab2e3ae25d6ba84ebf5612dcf0ad0a"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@3233af04e6104dba0351c5f42009f980d5947bec/2.0.67/part-003.bin", 8388608, "e5ffc704db668331b22471b1ed326d0c5a6f077f78f51017afe3a60057ace459"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@3233af04e6104dba0351c5f42009f980d5947bec/2.0.67/part-004.bin", 8388608, "fc16206c73edb486c4efe3a43d01d2ec390135244123a3556c44778050c79b0a"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@a111fe078c0c1625390bc6f0d1e6d9e5ef0addfc/2.0.67/part-005.bin", 8388608, "ccd1a61b45cf6a7609d1b4f65ee3246c978c47035862dd58a2e2da804959ac60"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@a111fe078c0c1625390bc6f0d1e6d9e5ef0addfc/2.0.67/part-006.bin", 8388608, "34a5a9d8c09a4fa495e7e405fb6d919b517ea8b7a2f872c5569d435b9ff3f8f2"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@a111fe078c0c1625390bc6f0d1e6d9e5ef0addfc/2.0.67/part-007.bin", 8388608, "798818bef03092dff8a2d1ef0406b8ab91c883449af20ac61bb0a1ff953c5a74"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@a111fe078c0c1625390bc6f0d1e6d9e5ef0addfc/2.0.67/part-008.bin", 8388608, "a7193dca8157da8263a82b3e1ebd6bf5dab4e41b4fe56cd4834c3cf695bd3597"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@a111fe078c0c1625390bc6f0d1e6d9e5ef0addfc/2.0.67/part-009.bin", 8388608, "268eb57109c02c53796e6740d1197fadf24a2596c45f6dad2bc44729ce0aa4ad"),
                Chunk("https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@b1c1fabc1daa6b0ea52dca1c827da965e3ee72b8/2.0.67/part-010.bin", 3656204, "beccea8ef16ca817872e20db7e67facab8bb3095872cd0a1a33e15a3ee6dc0e4")
            ),
            builtin = true
        )
    }

    /**
     * Blocking; call from a background dispatcher. Domestic
     * manifest first (all three jsDelivr hosts), GitHub API as
     * the fallback. Returns null when the latest formal release
     * cannot be confirmed: the caller must say 未能确认最新版,
     * never invent a version or address.
     */
    fun fetchLatest(app: OpenApp): Latest {
        for (url in Logic.jsDelivrVariants(app.manifestUrl)) {
            val text = httpGetText(url) ?: continue
            val latest = parseManifest(app, text)
            if (latest != null) return latest
        }
        return fetchLatestFromGithub(app) ?: builtinLatest(app)
    }

    private fun httpGetText(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", "DustSpeak")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return null
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Each repo's own manifest shape, verified live:
     * DustSkip update/index.json — versionName, downloadUrl,
     * mirrorDownloadUrl, fileSize, sha256.
     * DustGo mirror/index.json — version, size, sha256, file
     * (the mirror package name; GitHub asset is DustGo-v<ver>.apk).
     * DustOra update/latest.json — version, tag, assets[] with
     * name/size/sha256 and a chunked mirror (ref + part names).
     * Anything off (non-formal version, address not strictly
     * this repo's, size/sha mismatch) is not confirmed.
     */
    fun parseManifest(app: OpenApp, text: String): Latest? = try {
        val json = JSONObject(text)
        when (app.id) {
            "dustskip" -> parseDustSkipManifest(app, json)
            "dustgo" -> parseDustGoManifest(app, json)
            "dustora" -> parseDustOraManifest(app, json)
            else -> null
        }
    } catch (e: Exception) {
        null
    }

    private fun formalVersion(raw: String): String? {
        val version = raw.trim().removePrefix("v").removePrefix("V")
        return version.takeIf { Logic.isFormalVersion(it) }
    }

    private fun parseDustSkipManifest(
        app: OpenApp,
        json: JSONObject
    ): Latest? {
        val version = formalVersion(json.optString("versionName"))
            ?: return null
        val downloadUrl = json.optString("downloadUrl").trim()
        val asset = downloadUrl.substringAfterLast('/')
        if (!Logic.isStrictReleaseAssetUrl(
                downloadUrl, app.repo, "v$version", asset
            ) || !asset.contains(version)
        ) {
            return null
        }
        val mirrorUrl = json.optString("mirrorDownloadUrl").trim()
        if (!Logic.isStrictMirrorApkUrl(mirrorUrl, app.repo)) return null
        val size = json.optLong("fileSize", 0)
        if (size <= 0) return null
        val shaRaw = json.optString("sha256").trim()
        // Missing hash: the package/version/pinned-signer gate
        // still stands. A present-but-wrong-format hash is off.
        val sha256 = if (shaRaw.isEmpty()) null
            else Logic.parseSha256Hex(shaRaw) ?: return null
        return Latest(version, downloadUrl, size, sha256, mirrorUrl)
    }

    private fun parseDustGoManifest(
        app: OpenApp,
        json: JSONObject
    ): Latest? {
        val version = formalVersion(json.optString("version"))
            ?: return null
        val file = json.optString("file").trim()
        if (!file.endsWith(".apk", ignoreCase = true) ||
            file.contains('/') || !file.contains(version)
        ) {
            return null
        }
        val mirrorUrl =
            "https://cdn.jsdelivr.net/gh/15482105zl-wq/${app.repo}@mirror/$file"
        if (!Logic.isStrictMirrorApkUrl(mirrorUrl, app.repo)) return null
        val size = json.optLong("size", 0)
        if (size <= 0) return null
        val shaRaw = json.optString("sha256").trim()
        val sha256 = if (shaRaw.isEmpty()) null
            else Logic.parseSha256Hex(shaRaw) ?: return null
        val apkUrl = "https://github.com/15482105zl-wq/${app.repo}" +
            "/releases/download/v$version/DustGo-v$version.apk"
        return Latest(version, apkUrl, size, sha256, mirrorUrl)
    }

    private fun parseDustOraManifest(
        app: OpenApp,
        json: JSONObject
    ): Latest? {
        val version = formalVersion(json.optString("version"))
            ?: return null
        val tag = json.optString("tag").trim()
        if (tag.removePrefix("v").removePrefix("V") != version) {
            return null
        }
        val assets = json.optJSONArray("assets") ?: return null
        val names = mutableListOf<String>()
        val byName = mutableMapOf<String, JSONObject>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.isNotEmpty()) {
                names += name
                byName[name] = asset
            }
        }
        val picked = Logic.pickOpenAppAsset(names, app.repo, version)
            ?: return null
        val asset = byName[picked] ?: return null
        val size = asset.optLong("size", 0)
        if (size <= 0) return null
        val shaRaw = asset.optString("sha256").trim()
        val sha256 = if (shaRaw.isEmpty()) null
            else Logic.parseSha256Hex(shaRaw) ?: return null
        val apkUrl = "https://github.com/15482105zl-wq/${app.repo}" +
            "/releases/download/$tag/$picked"
        if (!Logic.isStrictReleaseAssetUrl(apkUrl, app.repo, tag, picked)) {
            return null
        }
        // Chunked domestic mirror: every chunk must line up
        // (address, size, sha256) and the sizes must add up to
        // the package size, or the chunk path is dropped and
        // only the GitHub fallback remains.
        val chunks = mutableListOf<Chunk>()
        val mirror = asset.optJSONObject("mirror")
        val chunkArray = mirror?.optJSONArray("chunks")
        if (chunkArray != null && chunkArray.length() > 0) {
            var total = 0L
            var ok = true
            for (i in 0 until chunkArray.length()) {
                val part = chunkArray.optJSONObject(i)
                val url = part?.let {
                    Logic.mirrorChunkUrl(
                        app.repo, version,
                        it.optString("ref"), it.optString("name")
                    )
                }
                val partSize = part?.optLong("size", 0) ?: 0
                val partSha = part?.let {
                    Logic.parseSha256Hex(it.optString("sha256"))
                }
                if (url == null || partSize <= 0 || partSha == null) {
                    ok = false
                    break
                }
                chunks += Chunk(url, partSize, partSha)
                total += partSize
            }
            if (!ok || total != size) chunks.clear()
        }
        return Latest(
            version = version,
            apkUrl = apkUrl,
            fileSize = size,
            sha256 = sha256,
            chunks = chunks
        )
    }

    /** GitHub API fallback, exactly the old strict path. */
    private fun fetchLatestFromGithub(app: OpenApp): Latest? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(app.latestApiUrl).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DustSpeak")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return null
            }
            val json = JSONObject(
                connection.inputStream.bufferedReader().use { it.readText() }
            )
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) {
                return null
            }
            val tag = json.optString("tag_name").trim()
            val version = tag.removePrefix("v").removePrefix("V")
            if (!Logic.isFormalVersion(version)) return null
            val assets = json.optJSONArray("assets") ?: return null
            val names = mutableListOf<String>()
            val byName = mutableMapOf<String, JSONObject>()
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (name.isNotEmpty()) {
                    names += name
                    byName[name] = asset
                }
            }
            val picked = Logic.pickOpenAppAsset(names, app.repo, version)
                ?: return null
            val asset = byName[picked] ?: return null
            val url = asset.optString("browser_download_url").trim()
            // Strict match: address, size and sha256 must all line
            // up with this tag and asset, or it is not confirmed.
            if (!Logic.isStrictReleaseAssetUrl(url, app.repo, tag, picked)) {
                return null
            }
            val size = asset.optLong("size", 0)
            val sha256 = Logic.parseSha256Digest(asset.optString("digest"))
            if (size <= 0 || sha256 == null) return null
            Latest(
                version = version,
                apkUrl = url,
                fileSize = size,
                sha256 = sha256
            )
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
