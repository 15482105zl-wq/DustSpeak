package com.dustan.speak

import android.content.Context
import android.content.SharedPreferences

/**
 * All DustSpeak settings, stored in SharedPreferences so the notification
 * listener service can read them synchronously the moment a notification
 * arrives, including right after a reboot.
 */
object Prefs {
    private const val NAME = "dustspeak"

    // Guards read-modify-write of history and dedupe records, which
    // can be touched from the listener thread and the TTS callbacks.
    private val lock = Any()

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // Home
    fun masterEnabled(context: Context): Boolean =
        prefs(context).getBoolean("master_enabled", true)

    fun setMasterEnabled(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("master_enabled", value).commit()

    fun volumeStop(context: Context): Boolean =
        prefs(context).getBoolean("volume_stop", true)

    fun setVolumeStop(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("volume_stop", value).commit()

    fun shakeStop(context: Context): Boolean =
        prefs(context).getBoolean("shake_stop", true)

    fun setShakeStop(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("shake_stop", value).commit()

    /** 后台隐藏：多任务列表里不显示，默认关。 */
    fun hideFromRecents(context: Context): Boolean =
        prefs(context).getBoolean("hide_from_recents", false)

    fun setHideFromRecents(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("hide_from_recents", value).commit()

    /** Appearance: 0 = follow system (default), 1 = light, 2 = dark.
     *  Existing installs have no key, so they follow the system. */
    fun themeMode(context: Context): Int =
        prefs(context).getInt("theme_mode", 0).coerceIn(0, 2)

    fun setThemeMode(context: Context, value: Int) =
        prefs(context).edit().putInt("theme_mode", value.coerceIn(0, 2)).commit()

    // Selected apps (default: none selected)
    fun selectedApps(context: Context): Set<String> =
        prefs(context).getStringSet("selected_apps", emptySet()) ?: emptySet()

    fun setAppSelected(context: Context, packageName: String, selected: Boolean) {
        val current = selectedApps(context).toMutableSet()
        if (selected) current += packageName else current -= packageName
        prefs(context).edit().putStringSet("selected_apps", current).commit()
    }

    fun setSelectedApps(context: Context, packages: Set<String>) {
        prefs(context).edit().putStringSet("selected_apps", packages).commit()
    }

    // Step-1 guide flow persisted, so returning from the app-info
    // page still earns its tick even if the process was killed
    // while the user was in system settings.
    fun awaitingStep1Since(context: Context): Long =
        prefs(context).getLong("awaiting_step1_since", 0L)

    fun setAwaitingStep1Since(context: Context, value: Long) =
        prefs(context).edit().putLong("awaiting_step1_since", value).commit()

    // Permission celebration: last known notification-access state, so
    // an off -> on flip is noticed even if the process was killed
    // while the user was in system settings. Null until first run.
    fun lastKnownPermission(context: Context): Boolean? =
        if (prefs(context).contains("last_known_permission"))
            prefs(context).getBoolean("last_known_permission", false)
        else null

    fun setLastKnownPermission(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("last_known_permission", value).commit()

    // The "全部完成" card is shown once ever, not on every selection.
    fun allDoneCelebrated(context: Context): Boolean =
        prefs(context).getBoolean("all_done_celebrated", false)

    fun setAllDoneCelebrated(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("all_done_celebrated", value).commit()

    // In-app update: automatic check at most once a day, "稍后提示"
    // snoozes the prompt for a day, "不再提示" skips that one version
    // only (the next newer version prompts again).
    fun lastUpdateCheckAt(context: Context): Long =
        prefs(context).getLong("last_update_check_at", 0L)

    fun setLastUpdateCheckAt(context: Context, value: Long) =
        prefs(context).edit().putLong("last_update_check_at", value).commit()

    fun updateSnoozeUntil(context: Context): Long =
        prefs(context).getLong("update_snooze_until", 0L)

    fun setUpdateSnoozeUntil(context: Context, value: Long) =
        prefs(context).edit().putLong("update_snooze_until", value).commit()

    fun updateSkipVersion(context: Context): String =
        prefs(context).getString("update_skip_version", "") ?: ""

    fun setUpdateSkipVersion(context: Context, value: String) =
        prefs(context).edit().putString("update_skip_version", value).commit()

    // What to speak
    /** 0 = full content, 1 = only who sent it */
    fun readMode(context: Context): Int = prefs(context).getInt("read_mode", 0)
    fun setReadMode(context: Context, value: Int) =
        prefs(context).edit().putInt("read_mode", value).commit()

    /** 0 = no limit */
    fun maxLength(context: Context): Int = prefs(context).getInt("max_length", 60)
    fun setMaxLength(context: Context, value: Int) =
        prefs(context).edit().putInt("max_length", value).commit()

    fun ignoreWords(context: Context): String =
        prefs(context).getString("ignore_words", "") ?: ""

    fun setIgnoreWords(context: Context, value: String) =
        prefs(context).edit().putString("ignore_words", value).commit()

    // When to speak
    fun screenOnSpeak(context: Context): Boolean =
        prefs(context).getBoolean("screen_on_speak", true)

    fun setScreenOnSpeak(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("screen_on_speak", value).commit()

    fun silentNoSpeak(context: Context): Boolean =
        prefs(context).getBoolean("silent_no_speak", true)

    fun setSilentNoSpeak(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("silent_no_speak", value).commit()

    /** 勿扰时不念, on by default. Off: DND no longer blocks speech. */
    fun dndNoSpeak(context: Context): Boolean =
        prefs(context).getBoolean("dnd_no_speak", true)

    fun setDndNoSpeak(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("dnd_no_speak", value).commit()

    fun quietEnabled(context: Context): Boolean =
        prefs(context).getBoolean("quiet_enabled", false)

    fun setQuietEnabled(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("quiet_enabled", value).commit()

    /** Minutes from midnight. Default 23:00 to 07:00, feature off by default. */
    fun quietStart(context: Context): Int = prefs(context).getInt("quiet_start", 23 * 60)
    fun setQuietStart(context: Context, value: Int) =
        prefs(context).edit().putInt("quiet_start", value).commit()

    fun quietEnd(context: Context): Int = prefs(context).getInt("quiet_end", 7 * 60)
    fun setQuietEnd(context: Context, value: Int) =
        prefs(context).edit().putInt("quiet_end", value).commit()

    // Less disturbance
    fun dedupe(context: Context): Boolean =
        prefs(context).getBoolean("dedupe", true)

    fun setDedupe(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("dedupe", value).commit()

    fun skipGroupSummary(context: Context): Boolean =
        prefs(context).getBoolean("skip_group_summary", false)

    fun setSkipGroupSummary(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("skip_group_summary", value).commit()

    // Sound
    fun duckMusic(context: Context): Boolean =
        prefs(context).getBoolean("duck_music", true)

    fun setDuckMusic(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("duck_music", value).commit()

    /** 0 = low, 1 = medium, 2 = high */
    fun shakeLevel(context: Context): Int = prefs(context).getInt("shake_level", 1)
    fun setShakeLevel(context: Context, value: Int) =
        prefs(context).edit().putInt("shake_level", value).commit()

    // Repeat tracking: the most recent spoken notifications (hash +
    // when), newest first, so A-B-A inside the window is still a
    // repeat. Only notifications that really finished speaking are
    // recorded; stopped or failed ones never block a retry.
    private const val SPOKEN_MAX = 20

    fun spokenRecords(context: Context): List<Pair<Int, Long>> {
        val raw = prefs(context).getString("spoken_records", "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split(',').mapNotNull { part ->
            val bits = part.split(':')
            if (bits.size != 2) null
            else {
                val hash = bits[0].toIntOrNull()
                val at = bits[1].toLongOrNull()
                if (hash == null || at == null) null else hash to at
            }
        }
    }

    fun recordSpoken(context: Context, hash: Int, atMillis: Long) {
        synchronized(lock) {
            val records = (listOf(hash to atMillis) + spokenRecords(context))
                .take(SPOKEN_MAX)
            prefs(context).edit()
                .putString(
                    "spoken_records",
                    records.joinToString(",") { "${it.first}:${it.second}" }
                )
                .commit()
        }
    }

    // Recent notifications history (local only, newest first, capped).
    data class HistoryEntry(
        val atMillis: Long,
        val appLabel: String,
        val title: String,
        val body: String,
        val result: String,
        val id: String = ""
    )

    private const val HISTORY_KEY = "history"
    private const val FIELD = "\u0001"
    private const val RECORD = "\u0002"
    private const val HISTORY_MAX = 50

    private fun clean(value: String): String =
        value.replace(FIELD, " ").replace(RECORD, " ").replace("\n", " ").trim()

    /** Adds an entry and returns its id, so the real outcome can be
     *  written back once speaking finishes, stops or fails. */
    fun addHistory(context: Context, entry: HistoryEntry): String {
        val id = entry.id.ifEmpty {
            "${entry.atMillis}-${System.nanoTime()}"
        }
        val line = listOf(
            entry.atMillis.toString(),
            clean(entry.appLabel),
            clean(entry.title).take(80),
            clean(entry.body).take(120),
            clean(entry.result),
            id
        ).joinToString(FIELD)
        synchronized(lock) {
            val existing = prefs(context).getString(HISTORY_KEY, "") ?: ""
            val lines = (listOf(line) + existing.split(RECORD).filter { it.isNotEmpty() })
                .take(HISTORY_MAX)
            prefs(context).edit()
                .putString(HISTORY_KEY, lines.joinToString(RECORD))
                .commit()
        }
        return id
    }

    fun updateHistoryResult(context: Context, id: String, result: String) {
        if (id.isEmpty()) return
        synchronized(lock) {
            val entries = history(context).map {
                if (it.id == id) it.copy(result = result) else it
            }
            val raw = entries.joinToString(RECORD) { entry ->
                listOf(
                    entry.atMillis.toString(),
                    clean(entry.appLabel),
                    clean(entry.title).take(80),
                    clean(entry.body).take(120),
                    clean(entry.result),
                    entry.id
                ).joinToString(FIELD)
            }
            prefs(context).edit().putString(HISTORY_KEY, raw).commit()
        }
    }

    fun history(context: Context): List<HistoryEntry> {
        val raw = prefs(context).getString(HISTORY_KEY, "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split(RECORD).mapNotNull { line ->
            val parts = line.split(FIELD)
            if (parts.size < 5) null else HistoryEntry(
                atMillis = parts[0].toLongOrNull() ?: 0L,
                appLabel = parts[1],
                title = parts[2],
                body = parts[3],
                result = parts[4],
                id = parts.getOrElse(5) { "" }
            )
        }
    }
}
