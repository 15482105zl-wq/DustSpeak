package com.dustan.speak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {

    @Test
    fun shakeThresholdKeepsOriginalMapping() {
        // Middle setting is sensitivity 80 -> threshold 20, so one
        // deliberate shake stops; low/high unchanged.
        assertEquals(80, Logic.shakeSensitivityForLevel(1))
        assertEquals(20, Logic.shakeThresholdForSensitivity(80))
        assertEquals(20, Logic.shakeThresholdForLevel(1))
        assertEquals(60, Logic.shakeThresholdForLevel(0))
        assertEquals(15, Logic.shakeThresholdForLevel(2))
    }

    @Test
    fun quietTimeWrapsPastMidnight() {
        val start = 23 * 60
        val end = 7 * 60
        assertTrue(Logic.inQuietTime(23 * 60 + 30, start, end))
        assertTrue(Logic.inQuietTime(2 * 60, start, end))
        assertFalse(Logic.inQuietTime(12 * 60, start, end))
        assertFalse(Logic.inQuietTime(7 * 60, start, end))
    }

    @Test
    fun composeFullAndSenderOnly() {
        assertEquals(
            "微信。张三。晚上一起吃饭吗",
            Logic.composeSpeech("微信", "张三", "晚上一起吃饭吗", mode = 0, maxLength = 0)
        )
        assertEquals(
            "微信，张三发来消息",
            Logic.composeSpeech("微信", "张三", "晚上一起吃饭吗", mode = 1, maxLength = 0)
        )
        // Limit counts message content only: 6 chars of body,
        // app name and sender are extra.
        assertEquals(
            "微信。张三。晚上一起吃…",
            Logic.composeSpeech("微信", "张三", "晚上一起吃饭吗", mode = 0, maxLength = 6)
        )
        assertEquals(
            "很长的应用名字。很长很长的发送人名字。晚上…",
            Logic.composeSpeech(
                "很长的应用名字", "很长很长的发送人名字",
                "晚上一起吃饭吗", mode = 0, maxLength = 3
            )
        )
        // No body: the title is the content and gets truncated.
        assertEquals(
            "微信。晚上一起…",
            Logic.composeSpeech("微信", "晚上一起吃饭吗", "", mode = 0, maxLength = 5)
        )
    }

    @Test
    fun ignoreWordsParseAndMatch() {
        val words = Logic.parseIgnoreWords("广告，优惠，抽奖")
        assertEquals(listOf("广告", "优惠", "抽奖"), words)
        assertTrue(Logic.containsIgnoreWord("限时优惠来了", words))
        assertFalse(Logic.containsIgnoreWord("晚上一起吃饭吗", words))
    }

    @Test
    fun ignorePhraseStaysWholeAndAsciiNeedsBoundaries() {
        // English phrases keep their space; ASCII words do not match
        // inside a longer word.
        val words = Logic.parseIgnoreWords("limited offer, ad")
        assertEquals(listOf("limited offer", "ad"), words)
        assertTrue(Logic.containsIgnoreWord("a Limited Offer today", words))
        assertFalse(Logic.containsIgnoreWord("limited time offer", words))
        assertTrue(Logic.containsIgnoreWord("see this ad now", words))
        assertFalse(Logic.containsIgnoreWord("download finished", words))
    }

    @Test
    fun quietSameStartEndNeverActive() {
        assertFalse(Logic.inQuietTime(23 * 60, 23 * 60, 23 * 60))
        assertFalse(Logic.quietWindowValid(23 * 60, 23 * 60))
        assertTrue(Logic.quietWindowValid(23 * 60, 7 * 60))
        // Non-wrapping window.
        assertTrue(Logic.inQuietTime(13 * 60, 12 * 60, 14 * 60))
        assertFalse(Logic.inQuietTime(14 * 60, 12 * 60, 14 * 60))
    }

    @Test
    fun truncationKeepsEmojiWhole() {
        val text = "你好😀😀😀世界"
        assertEquals("你好😀…", Logic.truncateSpeech(text, 4))
        assertEquals(text, Logic.truncateSpeech(text, 0))
        assertEquals(text, Logic.truncateSpeech(text, 20))
        assertEquals("…", Logic.truncateSpeech(text, 1))
    }

    @Test
    fun dedupeRemembersMoreThanLast() {
        val now = 1_000_000L
        val records = listOf(222 to now - 60_000L, 111 to now - 120_000L)
        // A-B-A inside the window is still a repeat.
        assertTrue(Logic.isRepeat(111, records, now, 5 * 60_000L))
        assertTrue(Logic.isRepeat(222, records, now, 5 * 60_000L))
        assertFalse(Logic.isRepeat(333, records, now, 5 * 60_000L))
        // Outside the window it may be spoken again.
        assertFalse(
            Logic.isRepeat(111, listOf(111 to now - 6 * 60_000L), now, 5 * 60_000L)
        )
    }

    @Test
    fun repeatWindowIsThirtySeconds() {
        assertEquals(30_000L, Logic.REPEAT_WINDOW_MS)
        val now = 1_000_000L
        assertTrue(
            Logic.isRepeat(111, listOf(111 to now - 29_000L), now, Logic.REPEAT_WINDOW_MS)
        )
        assertFalse(
            Logic.isRepeat(111, listOf(111 to now - 31_000L), now, Logic.REPEAT_WINDOW_MS)
        )
    }

    @Test
    fun volumeBaselineChangeDetection() {
        assertFalse(Logic.volumeChanged(5, 5))
        assertTrue(Logic.volumeChanged(5, 6))
        assertTrue(Logic.volumeChanged(5, 4))
        assertFalse(Logic.volumeChanged(-1, 5))
    }

    @Test
    fun ringingCountsAsCall() {
        assertTrue(Logic.isCallAudioMode(Logic.AUDIO_MODE_RINGTONE))
        assertTrue(Logic.isCallAudioMode(Logic.AUDIO_MODE_IN_CALL))
        assertTrue(Logic.isCallAudioMode(Logic.AUDIO_MODE_IN_COMMUNICATION))
        assertFalse(Logic.isCallAudioMode(0)) // MODE_NORMAL
    }

    @Test
    fun callAnnouncementWhileRinging() {
        // Category recognition.
        assertTrue(Logic.isCallCategory("call"))
        assertFalse(Logic.isCallCategory("msg"))
        assertFalse(Logic.isCallCategory(null))
        // Ringing: call notification announces, ordinary message waits.
        assertNull(
            Logic.ignoreReason(
                baseInput().copy(ringing = true, isCallNotification = true)
            )
        )
        assertEquals(
            "响铃中",
            Logic.ignoreReason(baseInput().copy(ringing = true))
        )
        // Answered: everything stops, announcement included.
        assertEquals(
            "通话中",
            Logic.ignoreReason(
                baseInput().copy(inCall = true, isCallNotification = true)
            )
        )
        // Call announcement still obeys silent / DND / volume rules.
        assertEquals(
            "手机静音或震动",
            Logic.ignoreReason(
                baseInput().copy(
                    ringing = true, isCallNotification = true,
                    ringerSilentOrVibrate = true
                )
            )
        )
        assertEquals(
            "勿扰模式",
            Logic.ignoreReason(
                baseInput().copy(
                    ringing = true, isCallNotification = true,
                    doNotDisturb = true
                )
            )
        )
        assertEquals(
            "媒体音量是 0",
            Logic.ignoreReason(
                baseInput().copy(
                    ringing = true, isCallNotification = true,
                    mediaVolumeZero = true
                )
            )
        )
        // Engine gate: ringing lets only the announcement speak,
        // answered lets nothing speak, normal lets everything.
        assertTrue(Logic.canSpeakInAudioMode(Logic.AUDIO_MODE_RINGTONE, true))
        assertFalse(Logic.canSpeakInAudioMode(Logic.AUDIO_MODE_RINGTONE, false))
        assertFalse(Logic.canSpeakInAudioMode(Logic.AUDIO_MODE_IN_CALL, true))
        assertFalse(
            Logic.canSpeakInAudioMode(Logic.AUDIO_MODE_IN_COMMUNICATION, true)
        )
        assertTrue(Logic.canSpeakInAudioMode(0, false))
        assertFalse(Logic.shouldStopForAudioMode(Logic.AUDIO_MODE_RINGTONE, true))
        assertTrue(Logic.shouldStopForAudioMode(Logic.AUDIO_MODE_RINGTONE, false))
        assertTrue(Logic.shouldStopForAudioMode(Logic.AUDIO_MODE_IN_CALL, true))
        // Who is calling, once.
        assertEquals("微信，张三来电", Logic.composeCallSpeech("微信", "张三", "语音通话"))
        assertEquals("电话，李四来电", Logic.composeCallSpeech("电话", "李四", ""))
        assertEquals("微信，语音通话", Logic.composeCallSpeech("微信", "", "语音通话"))
        assertEquals("电话 来电", Logic.composeCallSpeech("电话", "", ""))
    }

    @Test
    fun dndSwitchControlsBlocking() {
        // Default on: DND blocks.
        assertEquals(
            "勿扰模式",
            Logic.ignoreReason(baseInput().copy(doNotDisturb = true))
        )
        // Switched off: DND no longer blocks, call or message.
        assertNull(
            Logic.ignoreReason(
                baseInput().copy(doNotDisturb = true, dndNoSpeak = false)
            )
        )
        assertNull(
            Logic.ignoreReason(
                baseInput().copy(
                    doNotDisturb = true, dndNoSpeak = false,
                    ringing = true, isCallNotification = true
                )
            )
        )
        // Switch off does not disable other rules.
        assertEquals(
            "手机静音或震动",
            Logic.ignoreReason(
                baseInput().copy(
                    doNotDisturb = true, dndNoSpeak = false,
                    ringerSilentOrVibrate = true
                )
            )
        )
    }

    @Test
    fun listenerRecoveryDecision() {
        assertEquals(
            Logic.ListenerRecovery.NONE,
            Logic.listenerRecovery(accessGranted = false, connected = false, rebindAlreadyTried = false)
        )
        assertEquals(
            Logic.ListenerRecovery.NONE,
            Logic.listenerRecovery(accessGranted = true, connected = true, rebindAlreadyTried = false)
        )
        assertEquals(
            Logic.ListenerRecovery.REBIND,
            Logic.listenerRecovery(accessGranted = true, connected = false, rebindAlreadyTried = false)
        )
        assertEquals(
            Logic.ListenerRecovery.TOGGLE_COMPONENT,
            Logic.listenerRecovery(accessGranted = true, connected = false, rebindAlreadyTried = true)
        )
    }

    @Test
    fun groupSummarySkippedOnlyWithChildrenOrSetting() {
        // Children present: summary always skipped, setting or not.
        assertTrue(Logic.shouldSkipGroupSummary(true, skipSetting = false, hasChildInGroup = true))
        assertTrue(Logic.shouldSkipGroupSummary(true, skipSetting = true, hasChildInGroup = true))
        // Lone summary follows the setting.
        assertFalse(Logic.shouldSkipGroupSummary(true, skipSetting = false, hasChildInGroup = false))
        assertTrue(Logic.shouldSkipGroupSummary(true, skipSetting = true, hasChildInGroup = false))
        // Children themselves are never skipped by this rule.
        assertFalse(Logic.shouldSkipGroupSummary(false, skipSetting = true, hasChildInGroup = true))
        assertEquals(
            "合并通知，已跳过",
            Logic.ignoreReason(
                baseInput().copy(isGroupSummary = true, groupHasChildren = true)
            )
        )
        assertNull(
            Logic.ignoreReason(baseInput().copy(isGroupSummary = true))
        )
    }

    @Test
    fun progressLikeFiltering() {
        assertTrue(Logic.isProgressLike(isOngoing = true, category = "progress", hasProgress = false))
        assertTrue(Logic.isProgressLike(isOngoing = false, category = null, hasProgress = true))
        assertTrue(Logic.isProgressLike(isOngoing = true, category = "transport", hasProgress = false))
        assertFalse(Logic.isProgressLike(isOngoing = true, category = "msg", hasProgress = false))
        assertFalse(Logic.isProgressLike(isOngoing = false, category = "msg", hasProgress = false))
        assertEquals(
            "进行中的通知，已跳过",
            Logic.ignoreReason(baseInput().copy(isProgressLike = true))
        )
    }

    @Test
    fun versionCompare() {
        // Plain newer / older / same.
        assertTrue(Logic.isNewerVersion("1.0.1", "1.0.0"))
        assertFalse(Logic.isNewerVersion("1.0.0", "1.0.1"))
        assertFalse(Logic.isNewerVersion("1.0.0", "1.0.0"))
        assertEquals(0, Logic.compareVersions("1.0.0", "1.0.0"))
        // v prefix on either side, as GitHub tags usually carry it.
        assertTrue(Logic.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(Logic.isNewerVersion("V2.0.0", "v1.9.9"))
        assertFalse(Logic.isNewerVersion("v1.0.0", "1.0.0"))
        // Different part counts: missing parts count as 0.
        assertTrue(Logic.isNewerVersion("1.1", "1.0.9"))
        assertTrue(Logic.isNewerVersion("1.0.0.1", "1.0.0"))
        assertFalse(Logic.isNewerVersion("1.0", "1.0.0"))
        assertFalse(Logic.isNewerVersion("1.0.0", "1.0"))
        assertTrue(Logic.isNewerVersion("2", "1.9.9"))
        // Numeric, not lexicographic: 10 beats 9.
        assertTrue(Logic.isNewerVersion("1.10.0", "1.9.0"))
        // Non-numeric tails are cut, blanks never count as newer.
        assertFalse(Logic.isNewerVersion("1.0.0-beta", "1.0.0"))
        assertFalse(Logic.isNewerVersion("", "1.0.0"))
    }

    private fun baseInput() = Logic.Input(
        masterEnabled = true,
        appSelected = true,
        isGroupSummary = false,
        skipGroupSummary = false,
        quietEnabled = false,
        inQuietWindow = false,
        screenOnSpeak = true,
        screenInteractiveAndUnlocked = false,
        silentNoSpeak = true,
        ringerSilentOrVibrate = false,
        inCall = false,
        hasIgnoreWord = false,
        dedupeEnabled = true,
        isRepeat = false,
        hasContent = true
    )

    @Test
    fun decisionReasons() {
        assertNull(Logic.ignoreReason(baseInput()))
        assertEquals(
            "总开关已暂停",
            Logic.ignoreReason(baseInput().copy(masterEnabled = false))
        )
        assertEquals(
            "不是勾选的应用",
            Logic.ignoreReason(baseInput().copy(appSelected = false))
        )
        assertEquals(
            "手机静音或震动",
            Logic.ignoreReason(baseInput().copy(ringerSilentOrVibrate = true))
        )
        assertEquals(
            "重复的通知",
            Logic.ignoreReason(baseInput().copy(isRepeat = true))
        )
        assertEquals(
            "媒体音量是 0",
            Logic.ignoreReason(baseInput().copy(mediaVolumeZero = true))
        )
        assertEquals(
            "勿扰模式",
            Logic.ignoreReason(baseInput().copy(doNotDisturb = true))
        )
        // Group summaries are spoken unless the user turns the skip on.
        assertNull(Logic.ignoreReason(baseInput().copy(isGroupSummary = true)))
        assertEquals(
            "合并通知，已跳过",
            Logic.ignoreReason(
                baseInput().copy(isGroupSummary = true, skipGroupSummary = true)
            )
        )
    }

    @Test
    fun homeFitsOneScreenAtTestSizes() {
        // Small phone, common phone, tablet: fixed height (incl.
        // minimum gaps) must leave room, so nothing scrolls and the
        // test button is never covered by the status line.
        for ((w, h) in listOf(360f to 640f, 393f to 873f, 800f to 1280f)) {
            val m = Logic.homeMetrics(w, h, 1f)
            assertFalse(m.landscape)
            assertTrue(
                "fixed ${Logic.homePortraitFixedHeight(m)} > $h",
                Logic.homePortraitFixedHeight(m) <= h
            )
            assertTrue(m.circleDp >= 64f)
        }
        // Tablet content is centred and width-capped, not stretched.
        assertEquals(520f, Logic.homeMetrics(800f, 1280f, 1f).contentMaxWidthDp, 0.01f)
        // Small screen scales down instead of clipping.
        assertTrue(Logic.homeMetrics(360f, 640f, 1f).scale < 1f)
        assertTrue(
            Logic.homeMetrics(360f, 640f, 1f).circleDp <
                Logic.homeMetrics(393f, 873f, 1f).circleDp
        )
    }

    @Test
    fun homeLandscapeAndHugeFonts() {
        val land = Logic.homeMetrics(873f, 393f, 1f)
        assertTrue(land.landscape)
        assertEquals(760f, land.contentMaxWidthDp, 0.01f)
        // Right column (4 rows + button + gaps) fits the height
        // left after top bar and status line.
        assertTrue(land.rowDp * 4 + land.buttonDp + 60f <= 393f)
        // Huge system font is capped at 1.15x effective.
        val huge = Logic.homeMetrics(393f, 873f, 1.3f)
        assertEquals(1.15f, huge.fontFactor * 1.3f, 0.02f)
        assertTrue(Logic.homePortraitFixedHeight(huge) <= 873f)
    }

    @Test
    fun historyPruneKeepsExactly24Hours() {
        val now = 1_700_000_000_000L
        val day = Logic.HISTORY_RETENTION_MS
        assertEquals(24L * 60 * 60 * 1000, day)
        // Newest first: fresh, exactly 24h old, 1ms older, ancient.
        val stamps = listOf(now, now - day, now - day - 1, now - 7 * day)
        val kept = Logic.pruneRecentRecords(
            stamps, now, Logic.HISTORY_MAX_ENTRIES
        ) { it }
        assertEquals(listOf(now, now - day), kept)
    }

    @Test
    fun historyPruneCapsAt50() {
        val now = 1_700_000_000_000L
        // 60 fresh records, newest first: only the newest 50 stay.
        val stamps = (0 until 60).map { now - it * 60_000L }
        val kept = Logic.pruneRecentRecords(
            stamps, now, Logic.HISTORY_MAX_ENTRIES
        ) { it }
        assertEquals(50, kept.size)
        assertEquals(now, kept.first())
        assertEquals(now - 49 * 60_000L, kept.last())
        // Cap and age together: old ones go even under the cap.
        val mixed = (0 until 10).map { now - it * 60_000L } +
            listOf(now - Logic.HISTORY_RETENTION_MS - 1)
        assertEquals(
            10,
            Logic.pruneRecentRecords(
                mixed, now, Logic.HISTORY_MAX_ENTRIES
            ) { it }.size
        )
    }

    @Test
    fun spokenRecordsPruneSameRetention() {
        val now = 1_700_000_000_000L
        val day = Logic.HISTORY_RETENTION_MS
        val records = listOf(1 to now, 2 to now - day, 3 to now - day - 1)
        val kept = Logic.pruneRecentRecords(records, now, 20) { it.second }
        assertEquals(listOf(1, 2), kept.map { it.first })
    }

    @Test
    fun preStartFailureRetriesOnceOnly() {
        // Failed before starting, never retried: rebuild and retry.
        assertEquals(
            Logic.PreStartFailureAction.RETRY_ONCE,
            Logic.preStartFailureAction(started = false, alreadyRetried = false)
        )
        // Second pre-start failure: give up, report failed.
        assertEquals(
            Logic.PreStartFailureAction.FAIL,
            Logic.preStartFailureAction(started = false, alreadyRetried = true)
        )
    }

    @Test
    fun startedUtteranceNeverRetried() {
        assertEquals(
            Logic.PreStartFailureAction.FAIL,
            Logic.preStartFailureAction(started = true, alreadyRetried = false)
        )
        assertEquals(
            Logic.PreStartFailureAction.FAIL,
            Logic.preStartFailureAction(started = true, alreadyRetried = true)
        )
    }

    @Test
    fun engineShutsDownOnlyWhenQueueEmpty() {
        assertTrue(Logic.shouldShutdownEngine(queueEmpty = true, hasCurrent = false))
        assertFalse(Logic.shouldShutdownEngine(queueEmpty = false, hasCurrent = false))
        assertFalse(Logic.shouldShutdownEngine(queueEmpty = true, hasCurrent = true))
        assertFalse(Logic.shouldShutdownEngine(queueEmpty = false, hasCurrent = true))
    }

    @Test
    fun staleEngineCallbacksIgnored() {
        // Current generation + current utterance: counts.
        assertTrue(Logic.isCurrentEngineCallback(3, 3, "dustspeak-7", "dustspeak-7"))
        // Late callback from the shut-down previous engine.
        assertFalse(Logic.isCurrentEngineCallback(2, 3, "dustspeak-7", "dustspeak-7"))
        // Old utterance on the current engine.
        assertFalse(Logic.isCurrentEngineCallback(3, 3, "dustspeak-6", "dustspeak-7"))
        // Null ids never count.
        assertFalse(Logic.isCurrentEngineCallback(3, 3, null, "dustspeak-7"))
        assertFalse(Logic.isCurrentEngineCallback(3, 3, "dustspeak-7", null))
    }

    @Test
    fun callAnnouncementDroppedAfterRingingEnds() {
        // While ringing the announcement speaks, ordinary drops.
        assertFalse(
            Logic.shouldDropQueuedItem(Logic.AUDIO_MODE_RINGTONE, true)
        )
        assertTrue(
            Logic.shouldDropQueuedItem(Logic.AUDIO_MODE_RINGTONE, false)
        )
        // Ringing over: announcement is not made up late.
        assertTrue(Logic.shouldDropQueuedItem(0, true))
        assertFalse(Logic.shouldDropQueuedItem(0, false))
        // Answered call drops everything.
        assertTrue(
            Logic.shouldDropQueuedItem(Logic.AUDIO_MODE_IN_CALL, true)
        )
        assertTrue(
            Logic.shouldDropQueuedItem(Logic.AUDIO_MODE_IN_CALL, false)
        )
    }

    @Test
    fun homeStatusLineSelection() {
        // Permission off: amber reopen-guide line, reason or not.
        assertEquals(
            Logic.HomeStatusLine.PERMISSION_OFF,
            Logic.homeStatusLine(false, null)
        )
        assertEquals(
            Logic.HomeStatusLine.PERMISSION_OFF,
            Logic.homeStatusLine(false, "手机静音或震动")
        )
        // Permission on with a mute reason: the reason wins.
        assertEquals(
            Logic.HomeStatusLine.MUTE_REASON,
            Logic.homeStatusLine(true, "媒体音量是 0，调大后才能听见")
        )
        // Permission on, nothing blocking: keep-alive hint.
        assertEquals(
            Logic.HomeStatusLine.KEEP_ALIVE_HINT,
            Logic.homeStatusLine(true, null)
        )
        assertEquals(
            Logic.HomeStatusLine.KEEP_ALIVE_HINT,
            Logic.homeStatusLine(true, "")
        )
    }

    @Test
    fun keepAliveAutoShowOnlyOnceAfterFirstCompletion() {
        fun auto(
            shown: Boolean = false,
            pending: Boolean = true,
            home: Boolean = true,
            celebrate: Boolean = false,
            keepAlive: Boolean = false,
            update: Boolean = false
        ) = Logic.shouldAutoShowKeepAlive(
            shown, pending, home, celebrate, keepAlive, update
        )
        // Queued by the first completed guide, card closed: pop.
        assertTrue(auto())
        // Already popped once: never again, even if still pending.
        assertFalse(auto(shown = true))
        // Existing user (setup finished long ago, nothing queued).
        assertFalse(auto(pending = false))
        // Not stacked over the all-done card, the guide or an update.
        assertFalse(auto(celebrate = true))
        assertFalse(auto(keepAlive = true))
        assertFalse(auto(update = true))
        // Only on the home screen.
        assertFalse(auto(home = false))
    }

    @Test
    fun notificationSwitchTextFollowsMaster() {
        assertEquals(
            "朗读中" to "暂停朗读",
            Logic.notificationSwitchText(masterEnabled = true)
        )
        assertEquals(
            "已暂停" to "继续朗读",
            Logic.notificationSwitchText(masterEnabled = false)
        )
    }

    @Test
    fun notificationSwitchOnPostsOffCancels() {
        // Switch on: the notification stays, master paused or not.
        assertEquals(
            Logic.NotificationSwitchAction.POST,
            Logic.notificationSwitchAction(switchOn = true)
        )
        // Switch off: cancel it, whatever the master state.
        assertEquals(
            Logic.NotificationSwitchAction.CANCEL,
            Logic.notificationSwitchAction(switchOn = false)
        )
    }

    @Test
    fun notificationSwitchForegroundWhenServiceRunning() {
        // On + listener running: foreground notification, which the
        // system guarantees to show (plain ones get hidden on vivo).
        assertEquals(
            Logic.NotificationSwitchMode.FOREGROUND,
            Logic.notificationSwitchMode(switchOn = true, serviceRunning = true)
        )
        // On but service not up yet: plain for now, upgraded when
        // the listener connects.
        assertEquals(
            Logic.NotificationSwitchMode.PLAIN,
            Logic.notificationSwitchMode(switchOn = true, serviceRunning = false)
        )
        // Off: cancel and stop foreground, service running or not;
        // never start foreground with the switch off.
        assertEquals(
            Logic.NotificationSwitchMode.CANCEL,
            Logic.notificationSwitchMode(switchOn = false, serviceRunning = true)
        )
        assertEquals(
            Logic.NotificationSwitchMode.CANCEL,
            Logic.notificationSwitchMode(switchOn = false, serviceRunning = false)
        )
    }

    @Test
    fun cleanSpeechDropsLeadingCount() {
        assertEquals("张三", Logic.cleanSpeechText("[3条]张三"))
        assertEquals("张三", Logic.cleanSpeechText("[12条] 张三"))
        assertEquals("张三", Logic.cleanSpeechText("［3条］张三"))
        // Only at the start; a count later in the text stays.
        assertEquals("共[3条]消息", Logic.cleanSpeechText("共[3条]消息"))
        // Composed speech cleans title and body, original untouched
        // (history keeps the raw title/body).
        assertEquals(
            "微信。张三。在吗",
            Logic.composeSpeech("微信", "[3条]张三", "[2条]在吗", 0, 0)
        )
    }

    @Test
    fun cleanSpeechReadsUrlAsLink() {
        assertEquals(
            "看这个：链接",
            Logic.cleanSpeechText("看这个：https://example.com/a/b?x=1")
        )
        assertEquals(
            "链接",
            Logic.cleanSpeechText("http://example.com/path")
        )
        // Sentence punctuation after the address is kept.
        assertEquals(
            "地址是链接。",
            Logic.cleanSpeechText("地址是https://example.com/a。")
        )
        assertEquals(
            "微信。张三。链接",
            Logic.composeSpeech(
                "微信", "张三", "https://example.com/x", 0, 0
            )
        )
    }

    @Test
    fun cleanSpeechCollapsesRepeatedPunctuation() {
        assertEquals("真的吗？", Logic.cleanSpeechText("真的吗？？？"))
        assertEquals("好！", Logic.cleanSpeechText("好！！！"))
        assertEquals("嗯。", Logic.cleanSpeechText("嗯。。。"))
        // Different punctuation side by side is left alone.
        assertEquals("什么？！", Logic.cleanSpeechText("什么？！"))
    }

    @Test
    fun cleanSpeechDropsEmoji() {
        assertEquals("你好", Logic.cleanSpeechText("你好😀😀"))
        assertEquals("收到", Logic.cleanSpeechText("👍收到❤️"))
        assertEquals("好。", Logic.cleanSpeechText("好 🎉。"))
        assertEquals("", Logic.cleanSpeechText("😀🎉"))
    }

    @Test
    fun cleanSpeechLeavesNormalTextAlone() {
        assertEquals(
            "明天下午三点在公司楼下见，带上身份证。",
            Logic.cleanSpeechText("明天下午三点在公司楼下见，带上身份证。")
        )
        assertEquals(
            "Your code is 123456.",
            Logic.cleanSpeechText("Your code is 123456.")
        )
        assertEquals(
            "微信。张三。晚上一起吃饭吗？",
            Logic.composeSpeech("微信", "张三", "晚上一起吃饭吗？", 0, 0)
        )
    }

    @Test
    fun chineseVoiceDetectionIsGenerous() {
        // Any of the three setLanguage attempts available counts:
        // 0 = available, 1/2 = country/variant available.
        assertTrue(Logic.hasChineseVoice(listOf(0), emptyList()))
        assertTrue(Logic.hasChineseVoice(listOf(-1, 1), emptyList()))
        assertTrue(Logic.hasChineseVoice(listOf(-2, -1, 2), emptyList()))
        // All three missing/not-supported, but the engine lists a
        // zh language: still counts as having Chinese.
        assertTrue(
            Logic.hasChineseVoice(listOf(-1, -2, -1), listOf("en", "zh"))
        )
        assertTrue(
            Logic.hasChineseVoice(listOf(-1, -1, -1), listOf("ZH"))
        )
        // Nothing anywhere: no Chinese detected. Speech is still
        // attempted with the default voice; this alone is not a
        // failure (see below).
        assertFalse(
            Logic.hasChineseVoice(listOf(-1, -2, -1), listOf("en", "ja"))
        )
        assertFalse(Logic.hasChineseVoice(emptyList(), emptyList()))
    }

    @Test
    fun noChineseVoiceOnlyBlamedWhenSpeakingFails() {
        // No Chinese detected + speak() ERROR / onError: the
        // missing voice is named as the reason.
        assertTrue(
            Logic.isNoChineseVoiceFailure(
                chineseVoiceDetected = false, speakOrErrorFailed = true
            )
        )
        // No Chinese detected but speech worked (or only timed
        // out): not a missing-voice failure.
        assertFalse(
            Logic.isNoChineseVoiceFailure(
                chineseVoiceDetected = false, speakOrErrorFailed = false
            )
        )
        // Chinese detected and speaking failed: plain engine error.
        assertFalse(
            Logic.isNoChineseVoiceFailure(
                chineseVoiceDetected = true, speakOrErrorFailed = true
            )
        )
        assertFalse(
            Logic.isNoChineseVoiceFailure(
                chineseVoiceDetected = true, speakOrErrorFailed = false
            )
        )
    }

    @Test
    fun updateVersionComparison() {
        // versionCode is authoritative when both sides have one.
        assertTrue(Logic.isNewerUpdate(10015, "1.0.15", 10014, "1.0.14"))
        assertFalse(Logic.isNewerUpdate(10014, "1.0.14", 10014, "1.0.14"))
        assertFalse(Logic.isNewerUpdate(10013, "9.9.9", 10014, "1.0.14"))
        // No remote code (GitHub API path): compare names.
        assertTrue(Logic.isNewerUpdate(0, "1.0.15", 10014, "1.0.14"))
        assertFalse(Logic.isNewerUpdate(0, "1.0.14", 10014, "1.0.14"))
        assertFalse(Logic.isNewerUpdate(0, "1.0.13", 10014, "1.0.14"))
    }

    @Test
    fun downloadHashVerification() {
        val sha = "a".repeat(64)
        // Exact size + hash passes; either one off fails.
        assertTrue(Logic.verifyDownload(100, 100, sha, sha, pkHeaderOk = true))
        assertTrue(Logic.verifyDownload(100, 100, sha.uppercase(), sha, pkHeaderOk = false))
        assertFalse(Logic.verifyDownload(99, 100, sha, sha, pkHeaderOk = true))
        assertFalse(Logic.verifyDownload(100, 100, "b".repeat(64), sha, pkHeaderOk = true))
        assertFalse(Logic.verifyDownload(100, 100, null, sha, pkHeaderOk = true))
        // Unknown expected size: hash alone decides.
        assertTrue(Logic.verifyDownload(100, 0, sha, sha, pkHeaderOk = false))
        // No hash known at all: old PK-header fallback.
        assertTrue(Logic.verifyDownload(100, 0, null, null, pkHeaderOk = true))
        assertFalse(Logic.verifyDownload(100, 0, null, null, pkHeaderOk = false))
        assertFalse(Logic.verifyDownload(0, 0, null, null, pkHeaderOk = true))
        // GitHub asset digest parsing.
        assertEquals(sha, Logic.parseSha256Digest("sha256:$sha"))
        assertEquals(sha, Logic.parseSha256Digest("SHA256:${sha.uppercase()}"))
        assertNull(Logic.parseSha256Digest(null))
        assertNull(Logic.parseSha256Digest(""))
        assertNull(Logic.parseSha256Digest("md5:$sha"))
        assertNull(Logic.parseSha256Digest("sha256:xyz"))
    }

    @Test
    fun mirrorFirstThenGithubFallback() {
        val mirror = "https://cdn.jsdelivr.net/gh/x/y@mirror/dustspeak.apk"
        val github = "https://github.com/x/y/releases/download/v1/DustSpeak.apk"
        // Domestic mirror first: all three jsDelivr hosts in
        // turn (a stale edge cache falls through), GitHub last.
        val variants = listOf(
            mirror,
            "https://fastly.jsdelivr.net/gh/x/y@mirror/dustspeak.apk",
            "https://gcore.jsdelivr.net/gh/x/y@mirror/dustspeak.apk"
        )
        assertEquals(
            variants + github,
            Logic.downloadCandidates(mirror, github)
        )
        assertEquals(listOf(github), Logic.downloadCandidates("", github))
        assertEquals(listOf(github), Logic.downloadCandidates(null, github))
        assertEquals(variants, Logic.downloadCandidates(mirror, mirror))
        // Mirror fails (or hash mismatches): GitHub is tried next.
        val tried = mutableListOf<String>()
        val result = Logic.firstSuccessfulDownload(
            Logic.downloadCandidates(mirror, github)
        ) { url ->
            tried += url
            if (url == github) "apk" else null
        }
        assertEquals("apk", result)
        assertEquals(variants + github, tried)
        // Mirror works: GitHub is never touched.
        val tried2 = mutableListOf<String>()
        assertEquals(
            "apk",
            Logic.firstSuccessfulDownload(
                Logic.downloadCandidates(mirror, github)
            ) { url -> tried2 += url; "apk" }
        )
        assertEquals(listOf(mirror), tried2)
        // Everything fails: null, nothing handed to the installer.
        assertNull(
            Logic.firstSuccessfulDownload(
                Logic.downloadCandidates(mirror, github)
            ) { null }
        )
    }

    @Test
    fun announcedCallKeysExpireAndPrune() {
        val now = 1_000_000L
        val ttl = Logic.ANNOUNCED_CALL_TTL_MS
        val announced = mapOf(
            "fresh" to now - 1_000,
            "stale" to now - ttl,
            "gone" to now - 1_000,
            "future" to now + 1_000
        )
        assertTrue(Logic.isCallAnnounced(announced, "fresh", now))
        // Exactly at the TTL the key no longer blocks.
        assertFalse(Logic.isCallAnnounced(announced, "stale", now))
        assertFalse(Logic.isCallAnnounced(announced, "never", now))
        // A timestamp in the future (clock moved) is not an
        // announcement and must not block or survive a prune.
        assertFalse(Logic.isCallAnnounced(announced, "future", now))
        // Reconnect prune: only still-active, unexpired keys stay.
        assertEquals(
            mapOf("fresh" to now - 1_000),
            Logic.pruneAnnouncedCallKeys(
                announced, setOf("fresh", "stale", "future"), now
            )
        )
        assertEquals(
            emptyMap<String, Long>(),
            Logic.pruneAnnouncedCallKeys(announced, emptySet(), now)
        )
    }

    @Test
    fun stopCurrentWhileRebuildingPopsOnlyQueueHead() {
        val queue = ArrayDeque(listOf("first", "second", "third"))
        assertEquals("first", Logic.popQueueHead(queue))
        // Everything behind the head stays queued, in order.
        assertEquals(listOf("second", "third"), queue.toList())
        assertEquals("second", Logic.popQueueHead(queue))
        assertEquals("third", Logic.popQueueHead(queue))
        assertNull(Logic.popQueueHead(queue))
        assertTrue(queue.isEmpty())
    }

    @Test
    fun openAppFormalVersionAndAssetPick() {
        assertTrue(Logic.isFormalVersion("1.7.20"))
        assertTrue(Logic.isFormalVersion("2.0.60"))
        assertFalse(Logic.isFormalVersion("1.7.20-beta"))
        assertFalse(Logic.isFormalVersion("v1.7.20"))
        assertFalse(Logic.isFormalVersion(""))
        assertFalse(Logic.isFormalVersion(null))
        // Own name + arm64 wins; non-apk assets never picked.
        assertEquals(
            "DustOra-2.0.60-arm64-v8a.apk",
            Logic.pickOpenAppAsset(
                listOf(
                    "notes.txt", "other.apk",
                    "DustOra-2.0.60-arm64-v8a.apk", "DustOra-2.0.60.apk"
                ),
                "DustOra"
            )
        )
        assertEquals(
            "dustskip-v1.7.20.apk",
            Logic.pickOpenAppAsset(listOf("dustskip-v1.7.20.apk"), "DustSkip")
        )
        assertNull(Logic.pickOpenAppAsset(listOf("a.zip"), "DustGo"))
        assertNull(Logic.pickOpenAppAsset(emptyList(), "DustGo"))
    }

    @Test
    fun themeModeResolution() {
        assertTrue(Logic.resolveDarkTheme(0, systemDark = true))
        assertFalse(Logic.resolveDarkTheme(0, systemDark = false))
        assertFalse(Logic.resolveDarkTheme(1, systemDark = true))
        assertTrue(Logic.resolveDarkTheme(2, systemDark = false))
        assertTrue(Logic.resolveDarkTheme(9, systemDark = true))
    }

    @Test
    fun openAppPackageGateAndStrictLatest() {
        val pinned = setOf("a33024ce21dbac49fc7c23da9f1c7d1fbde188770b3bf24be6311c056fc6770e")
        assertTrue(
            Logic.verifyOpenAppPackage(
                "com.dustan.skipread", "1.7.20",
                "com.dustan.skipread", "1.7.20",
                listOf("A33024CE21DBAC49FC7C23DA9F1C7D1FBDE188770B3BF24BE6311C056FC6770E"),
                pinned
            )
        )
        // Wrong package, wrong version, wrong or empty signer: no.
        assertFalse(Logic.verifyOpenAppPackage(
            "com.dustan.skipread", "1.7.20", "com.evil", "1.7.20",
            pinned.toList(), pinned))
        assertFalse(Logic.verifyOpenAppPackage(
            "com.dustan.skipread", "1.7.20",
            "com.dustan.skipread", "1.7.19", pinned.toList(), pinned))
        assertFalse(Logic.verifyOpenAppPackage(
            "com.dustan.skipread", "1.7.20",
            "com.dustan.skipread", "1.7.20", listOf("00"), pinned))
        assertFalse(Logic.verifyOpenAppPackage(
            "com.dustan.skipread", "1.7.20",
            "com.dustan.skipread", "1.7.20", emptyList(), pinned))
        // Strict asset address: owner, repo, tag, name all exact.
        assertTrue(Logic.isStrictReleaseAssetUrl(
            "https://github.com/15482105zl-wq/DustSkip/releases/download/v1.7.20/dustskip-v1.7.20.apk",
            "DustSkip", "v1.7.20", "dustskip-v1.7.20.apk"))
        assertFalse(Logic.isStrictReleaseAssetUrl(
            "https://github.com/evil/DustSkip/releases/download/v1.7.20/dustskip-v1.7.20.apk",
            "DustSkip", "v1.7.20", "dustskip-v1.7.20.apk"))
        assertFalse(Logic.isStrictReleaseAssetUrl(
            "https://github.com/15482105zl-wq/DustSkip/releases/download/v1.7.19/dustskip-v1.7.20.apk",
            "DustSkip", "v1.7.20", "dustskip-v1.7.20.apk"))
        // Test assets and other-version assets are never picked.
        assertNull(Logic.pickOpenAppAsset(
            listOf("dustskip-v1.7.20-test1.apk"), "DustSkip", "1.7.20"))
        assertNull(Logic.pickOpenAppAsset(
            listOf("dustskip-v1.7.19.apk"), "DustSkip", "1.7.20"))
        assertEquals(
            "dustskip-v1.7.20.apk",
            Logic.pickOpenAppAsset(
                listOf("dustskip-v1.7.20-test1.apk", "dustskip-v1.7.20.apk"),
                "DustSkip", "1.7.20"))
    }

    @Test
    fun downloadWriteCapTruncates() {
        // Known size: writing exactly up to it is fine, one byte
        // past it must stop the download.
        assertEquals(1000L, Logic.downloadWriteCap(1000))
        assertFalse(Logic.exceedsWriteCap(900, 100, 1000))
        assertTrue(Logic.exceedsWriteCap(900, 101, 1000))
        assertTrue(Logic.exceedsWriteCap(1000, 1, 1000))
        // Unknown size still has a ceiling, never unbounded.
        assertEquals(512L * 1024 * 1024, Logic.downloadWriteCap(0))
        assertFalse(Logic.exceedsWriteCap(0, 65536, 0))
        assertTrue(
            Logic.exceedsWriteCap(512L * 1024 * 1024, 1, 0)
        )
    }

    @Test
    fun openAppCacheCleanupSelection() {
        val clean = Logic.openAppCacheToClean(
            listOf(
                "DustSkip-1.7.20.apk", "DustSkip-1.7.19.apk",
                "DustSkip-1.7.20.apk.part", "DustGo-1.0.28.apk.part",
                "DustGo-1.0.28.apk", "other.txt"
            ),
            keepNames = setOf("DustSkip-1.7.20.apk", "DustGo-1.0.28.apk"),
            appPrefixes = listOf("DustOra", "DustSkip", "DustGo")
        )
        assertEquals(
            listOf(
                "DustSkip-1.7.19.apk", "DustSkip-1.7.20.apk.part",
                "DustGo-1.0.28.apk.part"
            ),
            clean
        )
    }

    @Test
    fun jsDelivrVariantsAndManifestGuards() {
        val url = "https://fastly.jsdelivr.net/gh/15482105zl-wq/DustSkip@main/update/index.json"
        assertEquals(
            listOf(
                url,
                "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustSkip@main/update/index.json",
                "https://gcore.jsdelivr.net/gh/15482105zl-wq/DustSkip@main/update/index.json"
            ),
            Logic.jsDelivrVariants(url)
        )
        assertEquals(
            listOf("https://github.com/x/y.apk"),
            Logic.jsDelivrVariants("https://github.com/x/y.apk")
        )
        assertTrue(
            Logic.isStrictMirrorApkUrl(
                "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustGo@mirror/dustgo-1.0.32.apk",
                "DustGo"
            )
        )
        assertFalse(
            Logic.isStrictMirrorApkUrl(
                "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustSkip@mirror/dustskip.apk",
                "DustGo"
            )
        )
        assertFalse(
            Logic.isStrictMirrorApkUrl(
                "https://evil.example.com/DustGo.apk", "DustGo"
            )
        )
        val ref = "3233af04e6104dba0351c5f42009f980d5947bec"
        assertEquals(
            "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustOra@$ref/2.0.67/part-000.bin",
            Logic.mirrorChunkUrl("DustOra", "2.0.67", ref, "2.0.67/part-000.bin")
        )
        assertNull(
            Logic.mirrorChunkUrl("DustOra", "2.0.67", "main", "2.0.67/part-000.bin")
        )
        assertNull(
            Logic.mirrorChunkUrl("DustOra", "2.0.67", ref, "../part-000.bin")
        )
        assertNull(
            Logic.mirrorChunkUrl("DustOra", "2.0.67", ref, "2.0.66/part-000.bin")
        )
        assertEquals(
            "a".repeat(64), Logic.parseSha256Hex("A".repeat(64))
        )
        assertNull(Logic.parseSha256Hex("xyz"))
        assertNull(Logic.parseSha256Hex(""))
    }

    @Test
    fun builtinFallbacksArePinnedDomesticFirst() {
        // Built-in formal releases: domestic mirror (or chunked
        // mirror) first, size+sha256 pinned, marked builtin so
        // the card says 未能确认最新版 in red.
        for (app in OpenApps.APPS) {
            val latest = OpenApps.builtinLatest(app)
            assertTrue(latest.builtin)
            assertTrue(Logic.isFormalVersion(latest.version))
            assertTrue(latest.fileSize > 0)
            assertEquals(64, latest.sha256?.length)
            assertTrue(
                latest.mirrorUrl.contains("jsdelivr") ||
                    latest.chunks.isNotEmpty()
            )
            if (latest.chunks.isNotEmpty()) {
                assertEquals(
                    latest.fileSize,
                    latest.chunks.sumOf { it.size }
                )
            }
        }
    }

    @Test
    fun openAppCardSizeAndIntros() {
        assertEquals("5.2 MB", Logic.formatSizeMb(5458454))
        assertEquals("1.7 MB", Logic.formatSizeMb(1734920))
        assertEquals("83.5 MB", Logic.formatSizeMb(87542284))
        assertEquals("", Logic.formatSizeMb(0))
        assertEquals(
            listOf("DustOra", "DustSkip", "DustGo"),
            OpenApps.APPS.map { it.name }
        )
        assertEquals(
            "跳广告、通知朗读、Dust岛、来电免打扰、运营商静默（部分品牌）安卓8.0+；跳广告无障碍，来电、运营商需Shizuku，运营商需安卓13+。开源免费",
            OpenApps.APPS[1].desc
        )
        assertEquals(
            "谷歌框架助手：检测谷歌三件套缺哪个、装得对不对，引导安装并自检；华为鸿蒙有 GBox / GSpace。安卓 12 及以上。开源免费",
            OpenApps.APPS[2].desc
        )
        assertEquals("本地 AI 输入法：九键、14 键、26 键，离线语音、手写、整句联想，模型按需下载。安卓 9.0+。开源免费", OpenApps.APPS[0].desc)
    }
}
