package com.dustan.speak

/**
 * Pure decision logic for DustSpeak, kept free of Android types so it can be
 * unit tested on the JVM. Behaviour follows the original Voice Notify
 * (Apache-2.0, Copyright 2011-2025 Mark Injerd) notification-reading rules,
 * reduced to the settings DustSpeak keeps.
 */
object Logic {

    /** Shake sensitivity mapping kept from DustSkip / Voice Notify:
     *  sensitivity 70 (the middle setting) gives a jerk threshold of 30. */
    fun shakeThresholdForSensitivity(sensitivity: Int): Int =
        (100 - sensitivity).coerceIn(15, 100)

    /** DustSpeak exposes shake strength as low / medium / high. */
    fun shakeSensitivityForLevel(level: Int): Int = when (level) {
        0 -> 40   // low: threshold 60, hard to trigger by accident
        2 -> 85   // high: threshold 15
        else -> 70 // medium: threshold 30, the original default
    }

    fun shakeThresholdForLevel(level: Int): Int =
        shakeThresholdForSensitivity(shakeSensitivityForLevel(level))

    /** True when [minuteOfDay] falls inside the quiet window, which may wrap
     *  past midnight (for example 22:00 to 07:00). */
    fun inQuietTime(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        if (startMinute == endMinute) return false
        return if (startMinute < endMinute) {
            minuteOfDay in startMinute until endMinute
        } else {
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        }
    }

    /**
     * Split on commas / semicolons / newlines only, so an English phrase
     * such as "limited offer" stays one entry instead of two words.
     */
    fun parseIgnoreWords(raw: String): List<String> =
        raw.split(',', '，', '\n', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /**
     * ASCII words/phrases must match on word boundaries (so "ad" does
     * not hit "download"); CJK entries match as substrings, since
     * Chinese text has no word boundaries to anchor on.
     */
    fun containsIgnoreWord(text: String, words: List<String>): Boolean =
        words.any { word ->
            if (word.all { it.code < 128 }) {
                val pattern = Regex(
                    "(?<![A-Za-z0-9])" + Regex.escape(word) + "(?![A-Za-z0-9])",
                    RegexOption.IGNORE_CASE
                )
                pattern.containsMatchIn(text)
            } else {
                text.contains(word, ignoreCase = true)
            }
        }

    /** True when the quiet window is usable (start != end). */
    fun quietWindowValid(startMinute: Int, endMinute: Int): Boolean =
        startMinute != endMinute

    /**
     * Repeat check against the most recent spoken notifications, not
     * just the last one, so A-B-A inside the window is still a repeat.
     * [records] holds (hash, spokenAtMillis) pairs, newest first.
     */
    fun isRepeat(
        hash: Int,
        records: List<Pair<Int, Long>>,
        nowMillis: Long,
        windowMillis: Long
    ): Boolean = records.any { (h, at) ->
        h == hash && nowMillis - at in 0..windowMillis
    }

    /**
     * Ongoing / progress notifications (downloads, music transport,
     * navigation) update themselves constantly; speaking every update
     * is noise. Plain ongoing notifications without progress or a
     * progress-like category are left alone.
     */
    fun isProgressLike(
        isOngoing: Boolean,
        category: String?,
        hasProgress: Boolean
    ): Boolean {
        if (hasProgress) return true
        if (!isOngoing) return false
        return category == "progress" || category == "transport" ||
            category == "service" || category == "navigation"
    }

    /** Truncate by code points so emoji are never cut in half. */
    fun truncateSpeech(text: String, maxLength: Int): String {
        if (maxLength <= 0) return text
        val count = text.codePointCount(0, text.length)
        if (count <= maxLength) return text
        if (maxLength == 1) return "…"
        val end = text.offsetByCodePoints(0, maxLength - 1)
        return text.substring(0, end) + "…"
    }

    /**
     * Compose the sentence to speak.
     * @param mode 0 = full content, 1 = only who sent it
     * @param maxLength 0 = no limit, otherwise speak only the beginning
     */
    fun composeSpeech(
        appLabel: String,
        title: String,
        body: String,
        mode: Int,
        maxLength: Int
    ): String {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        val text = if (mode == 1) {
            if (cleanTitle.isNotEmpty()) {
                "$appLabel，${cleanTitle}发来消息"
            } else {
                "$appLabel 发来通知"
            }
        } else {
            val parts = mutableListOf(appLabel)
            if (cleanTitle.isNotEmpty()) parts += cleanTitle
            if (cleanBody.isNotEmpty() && cleanBody != cleanTitle) parts += cleanBody
            parts.joinToString("。")
        }
        return truncateSpeech(text, maxLength)
    }

    /**
     * Compare dotted version numbers ("1.0.0", "v1.0.1", "1.2").
     * A leading v/V is ignored, missing parts count as 0, and any
     * non-numeric tail on a part (for example "1.0.0-beta") is cut.
     * Returns negative / zero / positive like [Comparable.compareTo].
     */
    fun compareVersions(a: String, b: String): Int {
        fun parts(version: String): List<Int> =
            version.trim().removePrefix("v").removePrefix("V")
                .split('.')
                .map { part ->
                    part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                }
        val left = parts(a)
        val right = parts(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val l = left.getOrElse(i) { 0 }
            val r = right.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }
        return 0
    }

    /** True when [remote] is strictly newer than [current]. */
    fun isNewerVersion(remote: String, current: String): Boolean =
        compareVersions(remote, current) > 0

    /** Inputs for one notification decision. */
    data class Input(
        val masterEnabled: Boolean,
        val appSelected: Boolean,
        val isGroupSummary: Boolean,
        val skipGroupSummary: Boolean,
        val quietEnabled: Boolean,
        val inQuietWindow: Boolean,
        val screenOnSpeak: Boolean,
        val screenInteractiveAndUnlocked: Boolean,
        val silentNoSpeak: Boolean,
        val ringerSilentOrVibrate: Boolean,
        val inCall: Boolean,
        val hasIgnoreWord: Boolean,
        val dedupeEnabled: Boolean,
        val isRepeat: Boolean,
        val hasContent: Boolean,
        val isProgressLike: Boolean = false
    )

    /** Returns null when the notification should be spoken, otherwise the
     *  Simplified Chinese reason shown in the recent-notifications list. */
    fun ignoreReason(input: Input): String? = when {
        !input.masterEnabled -> "总开关已暂停"
        !input.appSelected -> "不是勾选的应用"
        input.skipGroupSummary && input.isGroupSummary -> "合并通知，已跳过"
        input.quietEnabled && input.inQuietWindow -> "夜里不打扰时段"
        !input.screenOnSpeak && input.screenInteractiveAndUnlocked -> "亮屏时不念"
        input.silentNoSpeak && input.ringerSilentOrVibrate -> "手机静音或震动"
        input.inCall -> "通话中"
        input.hasIgnoreWord -> "带不想听的词"
        input.isProgressLike -> "进行中的通知，已跳过"
        input.dedupeEnabled && input.isRepeat -> "重复的通知"
        !input.hasContent -> "没有可念的内容"
        else -> null
    }
}
