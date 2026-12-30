package com.dustan.speak

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 我们的开源应用, following the sibling apps' About/settings
 * pattern (DustGo ListRow + card dialog): a settings row opens a
 * dialog with one card per app, formal introduction, and an
 * in-app download with progress (never a browser jump). The
 * latest formal release is resolved dynamically from GitHub at
 * open/download time; no version number is hardcoded anywhere.
 * When the latest version cannot be confirmed the card says so
 * plainly and offers a retry instead of guessing.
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
        val certSha256: Set<String>
    ) {
        val sourceUrl: String get() = "https://github.com/15482105zl-wq/$repo"
        val latestApiUrl: String
            get() = "https://api.github.com/repos/15482105zl-wq/$repo/releases/latest"
    }

    val APPS = listOf(
        OpenApp(
            "dustskip", "DustSkip", "com.dustan.skipread", "DustSkip",
            "四项功能：自动跳广告、通知朗读、来电免打扰、运营商组件静默（支持部分品牌）；" +
                "外加 Dust 岛，通知、来电、听歌、充电都能上岛显示，岛默认关闭。" +
                "来电免打扰与运营商静默需要 Shizuku、安卓 13 以上，默认关闭。" +
                "通知朗读与 DustSpeak 二选一，不要两个同时开。开源免费",
            setOf("a33024ce21dbac49fc7c23da9f1c7d1fbde188770b3bf24be6311c056fc6770e")
        ),
        OpenApp(
            "dustgo", "DustGo", "com.dustan.go", "DustGo",
            "谷歌框架助手：一键检测谷歌三件套缺哪个、装得对不对，一步步引导安装，" +
                "装完自检打勾；华为鸿蒙有 GBox / GSpace 方案。开源免费",
            setOf("d869fc8a31bb996645310fe93855f2cb8a802254fcdf8f7b1d43ee0d44c06d49")
        ),
        OpenApp(
            "dustora", "DustOra 输入法", "com.dustan.dustora", "DustOra",
            "本地语音输入法：按住说话转文字，离线识别，语音不出手机；" +
                "自动加标点、智能整理口语，还有 AI 改写。仅支持 arm64 机型。开源免费",
            setOf("c95a5636c8092fc4e51130e6d6cf9e907e08e85590026ced3e5f5aac691bb563")
        )
    )

    /** A confirmed latest formal release for one app. */
    data class Latest(
        val version: String,
        val apkUrl: String,
        val fileSize: Long,
        val sha256: String?
    )

    /**
     * Blocking; call from a background dispatcher. Returns null
     * when the latest formal release cannot be confirmed (no
     * network, no release, no usable apk asset): the caller must
     * say 未能确认最新版, never invent a version or address.
     */
    fun fetchLatest(app: OpenApp): Latest? {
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
