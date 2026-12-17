package com.dustan.speak

import android.content.Context
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Speaks notification text with the system text-to-speech engine.
 *
 * Stop mechanisms, active only while speaking:
 * - Shake: accelerometer jerk detection with the same formula and threshold
 *   mapping as the original Voice Notify Shake class.
 * - Volume keys: DustSpeak has no accessibility service, so it cannot see
 *   key presses. Instead it watches the system media volume while speaking;
 *   any change stops the current utterance. The key press itself is never
 *   intercepted. Known limit: at maximum or minimum volume a press does not
 *   change the volume, so nothing is detected.
 * - Phone calls and ringing: speaking stops when the audio mode
 *   enters a call or starts ringing (MODE_RINGTONE). The one
 *   exception is the incoming-call announcement itself, which is
 *   spoken once while ringing and stopped if the call is answered.
 *   The mode is polled while speaking, so this works on every Android
 *   version DustSpeak supports, not only Android 12+.
 *
 * Reliability rules:
 * - Every utterance carries an id; late callbacks for an old utterance
 *   are ignored instead of killing the state of the current one.
 * - A watchdog ends an utterance whose done/error callback never
 *   arrives, rebuilds the engine and moves on to the next item.
 * - Engine init failure retries a few times; queued items are only
 *   reported failed after that, never dropped silently.
 * - Stopping (circle tap / volume / shake) ends the current
 *   utterance only. The queue is cleared for a call, the master
 *   switch, or a long press on the circle.
 */
object SpeakEngine {

    enum class Outcome { DONE, STOPPED, FAILED }

    private class Item(
        val text: String,
        val dedupeHash: Int?,
        val isCallAnnouncement: Boolean = false,
        val onResult: (Outcome) -> Unit
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitAttempts = 0
    private val queue = ArrayDeque<Item>()
    private var current: Item? = null
    private var currentUtteranceId: String? = null
    private var utteranceCounter = 0
    private var utteranceStartedAt = 0L
    private val _speakingState = MutableStateFlow(false)

    /** True while an utterance is being spoken (test playback included). */
    val speakingState: StateFlow<Boolean> = _speakingState

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var sensorManager: SensorManager? = null
    private var accelCurrent = 0f
    private var accelLast = 0f
    private var volumeObserver: ContentObserver? = null
    private var baselineVolume = -1

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val watchdog = Runnable { onWatchdogTimeout() }
    private val initWatchdog = Runnable { onInitTimeout() }
    private val callPoll = object : Runnable {
        override fun run() {
            val ctx = appContext ?: return
            val item = current ?: return
            // Ringing stops ordinary speech but not the call
            // announcement; answering the call stops everything.
            if (Logic.shouldStopForAudioMode(audioMode(ctx), item.isCallAnnouncement)) {
                stopAll()
                return
            }
            mainHandler.postDelayed(this, CALL_POLL_MS)
        }
    }

    @Synchronized
    fun speak(
        context: Context,
        text: String,
        dedupeHash: Int? = null,
        isCallAnnouncement: Boolean = false,
        onResult: (Outcome) -> Unit = {}
    ) {
        if (text.isBlank()) {
            onResult(Outcome.FAILED)
            return
        }
        val ctx = context.applicationContext
        appContext = ctx
        if (isCallAnnouncement) {
            // The call announcement preempts ordinary speech: ringing
            // is about to silence it anyway, and the announcement
            // must not sit in the queue behind it (the call poll
            // would drop it together with everything else). Queued
            // ordinary items are dropped, not held until after the
            // call. An announcement already speaking is left alone.
            val queued = queue.filter { !it.isCallAnnouncement }
            queue.removeAll(queued.toSet())
            queued.forEach { it.onResult(Outcome.STOPPED) }
            val item = current
            if (item != null && !item.isCallAnnouncement) {
                finishCurrent(Outcome.STOPPED, stopEngine = true)
            }
            queue.addFirst(Item(text, dedupeHash, true, onResult))
        } else {
            // Bound the queue so a notification flood cannot build up
            // an endless backlog; the oldest waiting item is
            // reported stopped.
            while (queue.size >= MAX_QUEUE) {
                queue.removeFirst().onResult(Outcome.STOPPED)
            }
            queue.addLast(Item(text, dedupeHash, false, onResult))
        }
        ensureTts(ctx)
        if (ttsReady) speakNext()
    }

    /** True while an identical notification is speaking or queued. */
    @Synchronized
    fun isActiveHash(hash: Int): Boolean =
        current?.dedupeHash == hash || queue.any { it.dedupeHash == hash }

    /**
     * Stop only the current utterance; anything queued behind it is
     * spoken next. This is what the circle, volume keys and shake do.
     */
    @Synchronized
    fun stopCurrent() {
        if (current == null) {
            // Engine is rebuilding between utterances; the circle
            // still shows "停下", so honour it by dropping the queue.
            if (queue.isNotEmpty()) {
                val queued = queue.toList()
                queue.clear()
                _speakingState.value = false
                onSpeakingEnded()
                queued.forEach { it.onResult(Outcome.STOPPED) }
            }
            return
        }
        finishCurrent(Outcome.STOPPED, stopEngine = true)
        speakNext()
    }

    /**
     * Stop everything and drop the queue; queued items are reported
     * stopped, so their history reads "没念完：被停下". Used for a
     * phone call, turning the master switch off, and long-pressing
     * the home circle while speaking.
     */
    @Synchronized
    fun stopAll() {
        val queued = queue.toList()
        queue.clear()
        val item = current
        if (item != null) {
            finishCurrent(Outcome.STOPPED, stopEngine = true)
        }
        queued.forEach { it.onResult(Outcome.STOPPED) }
        if (current == null) onSpeakingEnded()
    }

    /**
     * Re-read the stop/duck switches right now, so toggling one in the
     * middle of an utterance takes effect immediately instead of from
     * the next notification.
     */
    @Synchronized
    fun refreshSettings(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (current == null) return
        syncListeners(ctx)
    }

    fun audioMode(context: Context): Int {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return manager.mode
    }

    /** Ringing or answered call; used where nothing may speak. */
    fun isInCall(context: Context): Boolean =
        Logic.isCallAudioMode(audioMode(context))

    // ---- Engine lifecycle ----

    private fun ensureTts(ctx: Context) {
        if (tts != null) return
        ttsReady = false
        mainHandler.removeCallbacks(initWatchdog)
        mainHandler.postDelayed(initWatchdog, INIT_TIMEOUT_MS)
        tts = TextToSpeech(ctx) { status ->
            mainHandler.post {
                synchronized(this) {
                    mainHandler.removeCallbacks(initWatchdog)
                    val engine = tts ?: return@post
                    if (status == TextToSpeech.SUCCESS) {
                        ttsInitAttempts = 0
                        val result = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
                        if (result == TextToSpeech.LANG_MISSING_DATA ||
                            result == TextToSpeech.LANG_NOT_SUPPORTED
                        ) {
                            val fallback = engine.setLanguage(Locale.CHINESE)
                            if (fallback == TextToSpeech.LANG_MISSING_DATA ||
                                fallback == TextToSpeech.LANG_NOT_SUPPORTED
                            ) {
                                engine.language = Locale.getDefault()
                            }
                        }
                        engine.setAudioAttributes(audioAttributes)
                        engine.setOnUtteranceProgressListener(
                            object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {}
                                override fun onDone(utteranceId: String?) {
                                    mainHandler.post {
                                        onUtteranceFinished(utteranceId, Outcome.DONE)
                                    }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    mainHandler.post {
                                        onUtteranceFinished(utteranceId, Outcome.FAILED)
                                    }
                                }

                                override fun onError(
                                    utteranceId: String?,
                                    errorCode: Int
                                ) {
                                    mainHandler.post {
                                        onUtteranceFinished(utteranceId, Outcome.FAILED)
                                    }
                                }
                            }
                        )
                        ttsReady = true
                        speakNext()
                    } else {
                        onEngineDead()
                    }
                }
            }
        }
    }

    /** Init never answered: treat the engine as dead and rebuild. */
    @Synchronized
    private fun onInitTimeout() {
        if (ttsReady) return
        onEngineDead()
    }

    /**
     * Engine failed to initialise or died mid-utterance. Retry a few
     * times before reporting the queued items as failed, so a flaky
     * engine does not silently swallow notifications.
     */
    @Synchronized
    private fun onEngineDead() {
        mainHandler.removeCallbacks(initWatchdog)
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            // Already dead; nothing to shut down.
        }
        tts = null
        ttsReady = false
        val ctx = appContext
        if (ctx != null && (queue.isNotEmpty() || current != null) &&
            ttsInitAttempts < MAX_INIT_ATTEMPTS
        ) {
            ttsInitAttempts += 1
            mainHandler.postDelayed(
                { synchronized(this) { appContext?.let { ensureTts(it) } } },
                INIT_RETRY_DELAY_MS * ttsInitAttempts
            )
            return
        }
        ttsInitAttempts = 0
        val item = current
        current = null
        currentUtteranceId = null
        _speakingState.value = false
        val queued = queue.toList()
        queue.clear()
        onSpeakingEnded()
        item?.onResult(Outcome.FAILED)
        queued.forEach { it.onResult(Outcome.FAILED) }
    }

    // ---- Speaking state machine ----

    @Synchronized
    private fun speakNext() {
        val ctx = appContext ?: return
        val engine = tts ?: return
        if (!ttsReady || current != null) return
        // Nothing ordinary may start while ringing, and nothing at
        // all once the call is answered. Items that were queued
        // before the phone started ringing are dropped here instead
        // of speaking over the ringtone; a queued call announcement
        // behind them still gets its turn.
        while (true) {
            val head = queue.firstOrNull() ?: break
            if (Logic.canSpeakInAudioMode(audioMode(ctx), head.isCallAnnouncement)) {
                break
            }
            queue.removeFirst().onResult(Outcome.STOPPED)
        }
        val next = queue.removeFirstOrNull()
        if (next == null) {
            onSpeakingEnded()
            return
        }
        current = next
        _speakingState.value = true
        utteranceStartedAt = SystemClock.elapsedRealtime()
        utteranceCounter += 1
        val utteranceId = "dustspeak-$utteranceCounter"
        currentUtteranceId = utteranceId
        syncListeners(ctx)
        startCallPoll()
        // Watchdog: generous per-character allowance, so a callback
        // that never arrives cannot wedge the queue forever.
        val timeout = (WATCHDOG_BASE_MS +
            next.text.length * WATCHDOG_PER_CHAR_MS)
            .coerceAtMost(WATCHDOG_MAX_MS)
        mainHandler.removeCallbacks(watchdog)
        mainHandler.postDelayed(watchdog, timeout)
        val result = try {
            engine.speak(next.text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (e: Exception) {
            TextToSpeech.ERROR
        }
        if (result == TextToSpeech.ERROR) {
            val item = current
            current = null
            currentUtteranceId = null
            mainHandler.removeCallbacks(watchdog)
            item?.onResult(Outcome.FAILED)
            // The engine refused the utterance; rebuild it for the
            // next item instead of trusting it again.
            onEngineDead()
        }
    }

    @Synchronized
    private fun onUtteranceFinished(utteranceId: String?, outcome: Outcome) {
        // Ignore late callbacks from an utterance that was already
        // stopped or replaced; they must not kill the current one.
        if (utteranceId == null || utteranceId != currentUtteranceId) return
        finishCurrent(outcome, stopEngine = false)
        if (outcome == Outcome.FAILED) {
            // A mid-utterance engine error often means the engine is
            // gone; rebuild before speaking the next item.
            onEngineDead()
        } else {
            speakNext()
        }
    }

    @Synchronized
    private fun onWatchdogTimeout() {
        val item = current ?: return
        finishCurrent(Outcome.FAILED, stopEngine = true)
        // No callback at all: the engine is wedged. Rebuild it, then
        // carry on with whatever is queued behind.
        onEngineDead()
    }

    /**
     * End the current utterance exactly once. The utterance id is
     * invalidated first, so the stop() below cannot re-enter through
     * a late done/error callback.
     */
    private fun finishCurrent(outcome: Outcome, stopEngine: Boolean) {
        val item = current ?: return
        current = null
        currentUtteranceId = null
        mainHandler.removeCallbacks(watchdog)
        if (stopEngine) {
            try {
                tts?.stop()
            } catch (e: Exception) {
                // Engine already gone.
            }
        }
        if (queue.isEmpty()) {
            _speakingState.value = false
            onSpeakingEnded()
        }
        item.onResult(outcome)
    }

    // ---- Listeners that live only while speaking ----

    private fun syncListeners(ctx: Context) {
        val manager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager = manager

        // Duck other audio while speaking, if enabled. Ducking does
        // not change the stream volume index, so it cannot trip the
        // volume-change stop below.
        if (Prefs.duckMusic(ctx)) {
            if (focusRequest == null) {
                val request = AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
                    .setAudioAttributes(audioAttributes)
                    .setWillPauseWhenDucked(false)
                    .build()
                focusRequest = request
                manager.requestAudioFocus(request)
            }
        } else {
            abandonFocus()
        }

        if (Prefs.shakeStop(ctx)) startShakeListener(ctx) else stopShakeListener()
        if (Prefs.volumeStop(ctx)) {
            startVolumeObserver(ctx, manager)
            // Re-baseline at the start of every utterance (and on
            // refresh): the press that stopped the previous item
            // changed the volume, and that new level is the normal
            // one for the queued item behind it. Without this, the
            // next observer callback would stop the queued item too.
            baselineVolume = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        } else {
            stopVolumeObserver()
        }
    }

    private fun abandonFocus() {
        val request = focusRequest ?: return
        audioManager?.abandonAudioFocusRequest(request)
        focusRequest = null
    }

    private fun startCallPoll() {
        mainHandler.removeCallbacks(callPoll)
        mainHandler.postDelayed(callPoll, CALL_POLL_MS)
    }

    private fun onSpeakingEnded() {
        mainHandler.removeCallbacks(watchdog)
        mainHandler.removeCallbacks(callPoll)
        stopShakeListener()
        stopVolumeObserver()
        abandonFocus()
    }

    // ---- Shake to stop (same jerk formula as the original) ----

    private val shakeListener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        override fun onSensorChanged(event: SensorEvent) {
            val ctx = appContext ?: return
            if (current == null || !Prefs.shakeStop(ctx)) return
            // Grace period: picking the phone up as the utterance
            // starts must not stop it instantly.
            if (SystemClock.elapsedRealtime() - utteranceStartedAt < SHAKE_GRACE_MS) {
                accelLast = 0f
                return
            }
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            accelCurrent = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
            val jerk = if (accelLast != 0f) abs(accelCurrent - accelLast) * 10 else 0f
            val threshold = Logic.shakeThresholdForLevel(Prefs.shakeLevel(ctx))
            if (jerk >= threshold) {
                stopCurrent()
            }
            accelLast = accelCurrent
        }
    }

    private fun startShakeListener(ctx: Context) {
        if (sensorManager != null) return
        val manager = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        accelCurrent = 0f
        accelLast = 0f
        sensorManager = manager
        manager.registerListener(shakeListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    private fun stopShakeListener() {
        sensorManager?.unregisterListener(shakeListener)
        sensorManager = null
        accelCurrent = 0f
        accelLast = 0f
    }

    // ---- Volume-change to stop (no key interception) ----

    private fun startVolumeObserver(ctx: Context, manager: AudioManager) {
        if (volumeObserver != null) return
        baselineVolume = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                val context = appContext ?: return
                if (current == null || !Prefs.volumeStop(context)) return
                val currentVolume = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (Logic.volumeChanged(baselineVolume, currentVolume)) {
                    // Record the new level before stopping, so the
                    // queued next item is not stopped by this same
                    // press when its own callbacks arrive.
                    baselineVolume = currentVolume
                    stopCurrent()
                }
            }
        }
        volumeObserver = observer
        ctx.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer
        )
    }

    private fun stopVolumeObserver() {
        val ctx = appContext
        val observer = volumeObserver
        if (ctx != null && observer != null) {
            ctx.contentResolver.unregisterContentObserver(observer)
        }
        volumeObserver = null
        baselineVolume = -1
    }

    private const val MAX_QUEUE = 20
    private const val MAX_INIT_ATTEMPTS = 3
    private const val INIT_TIMEOUT_MS = 10_000L
    private const val INIT_RETRY_DELAY_MS = 1_000L
    private const val WATCHDOG_BASE_MS = 10_000L
    private const val WATCHDOG_PER_CHAR_MS = 600L
    private const val WATCHDOG_MAX_MS = 120_000L
    private const val SHAKE_GRACE_MS = 800L
    private const val CALL_POLL_MS = 500L
}
