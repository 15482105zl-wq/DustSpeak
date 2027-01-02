package com.dustan.speak

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.app.Activity
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.pm.ApplicationInfo
import android.media.AudioManager
import android.os.PowerManager
import java.util.Calendar
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Liquid-glass palette from boss's template: light blue-grey
// gradient with white glass by day, deep blue-black gradient with
// glowing dark glass by night. Theme follows the system by
// default; the user can pin light or dark in settings. These are
// vars swapped by applyPalette() before composition; the theme
// mode state in the root triggers recomposition on change.
private var DarkTheme = true
private var Bg = Color(0xFF0E0F11)
private var BgGradient = listOf(Color(0xFF1B2637), Color(0xFF10141D), Color(0xFF1D1729))
private var Ink = Color(0xFFF2F3F5)
private var Muted = Color(0xFFAEB6C2)
private var Silver = Color(0xFFD7DBE2)
private var OnSilver = Color(0xFF11141A)
private var Line = Color(0x24FFFFFF)
private var Panel = Color(0xFF1C2230)
private var InnerCircle = Color(0xFF2A3444)
private var CircleBrush = Brush.verticalGradient(
    listOf(Color(0xFF39465C), Color(0xFF232C3D))
)
private var CircleOuter = Color(0x14FFFFFF)
private var GlassCard = Color(0x8C2A2338)
private var GlassBorder = Color(0x2EFFFFFF)
private var CapsuleBg = Color(0x1AFFFFFF)
private var BorderStrong = Color(0x40FFFFFF)
private var SwitchOffTrack = Color(0xFF3A4150)
private var SwitchOnTrack = Color(0xFFD7DBE2)
private var SwitchOnThumb = Color(0xFF11141A)
private var SwitchOffThumb = Color(0xFF9AA3B2)
private var Faint = Color(0xFF8E97A6)
private var SearchBg = Color(0x1AFFFFFF)
private var Scrim = Color(0x99000000)
// Amber accent used only by the permission guide dialog, so it
// stands out in both themes; the text/border shade deepens in
// light mode so it stays readable on white glass.
private var Amber = Color(0xFFE8B34B)
private var AmberFill = Color(0xFFE8B34B)
private var OnAmber = Color(0xFF241A00)
// Blue underlined link in the update dialogs (official-site
// fallback when the in-app download cannot get through).
private var LinkBlue = Color(0xFF7FB2F0)
// Green tick used only by the permission-complete celebration card.
private var DoneGreen = Color(0xFF5EC77A)
// Red warning: built-in fallback version in the open-apps dialog.
private var WarnRed = Color(0xFFF0837A)
private var OnDoneGreen = Color(0xFF0B2412)

private fun applyPalette(dark: Boolean) {
    DarkTheme = dark
    if (dark) {
        Bg = Color(0xFF0E0F11)
        BgGradient = listOf(Color(0xFF1B2637), Color(0xFF10141D), Color(0xFF1D1729))
        Ink = Color(0xFFF2F3F5); Muted = Color(0xFFAEB6C2)
        Silver = Color(0xFFD7DBE2); OnSilver = Color(0xFF11141A)
        Line = Color(0x24FFFFFF); Panel = Color(0xFF1C2230)
        InnerCircle = Color(0xFF2A3444)
        CircleBrush = Brush.verticalGradient(
            listOf(Color(0xFF39465C), Color(0xFF232C3D))
        )
        CircleOuter = Color(0x14FFFFFF)
        GlassCard = Color(0x8C2A2338); GlassBorder = Color(0x2EFFFFFF)
        CapsuleBg = Color(0x1AFFFFFF); BorderStrong = Color(0x40FFFFFF)
        SwitchOffTrack = Color(0xFF3A4150)
        SwitchOnTrack = Color(0xFFD7DBE2); SwitchOnThumb = Color(0xFF11141A)
        SwitchOffThumb = Color(0xFF9AA3B2); Faint = Color(0xFF8E97A6)
        SearchBg = Color(0x1AFFFFFF); Scrim = Color(0x99000000)
        LinkBlue = Color(0xFF7FB2F0)
        Amber = Color(0xFFE8B34B); DoneGreen = Color(0xFF5EC77A)
        WarnRed = Color(0xFFF0837A)
        OnDoneGreen = Color(0xFF0B2412)
    } else {
        Bg = Color(0xFFEDF1F6)
        BgGradient = listOf(Color(0xFFF3F6F9), Color(0xFFD9E7F3), Color(0xFFE7E1F1))
        Ink = Color(0xFF1B2430); Muted = Color(0xFF55606D)
        Silver = Color(0xFF39424E); OnSilver = Color(0xFFFFFFFF)
        Line = Color(0x1F1B2430); Panel = Color(0xFFF7F9FC)
        InnerCircle = Color(0xFFFFFFFF)
        CircleBrush = Brush.verticalGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFF4F7FA))
        )
        CircleOuter = Color(0x73FFFFFF)
        GlassCard = Color(0x8CFFFFFF); GlassBorder = Color(0xD9FFFFFF)
        CapsuleBg = Color(0xBFFFFFFF); BorderStrong = Color(0xFFC3CCD8)
        SwitchOffTrack = Color(0xFFC9D2DE)
        SwitchOnTrack = Color(0xFF39424E); SwitchOnThumb = Color(0xFFFFFFFF)
        SwitchOffThumb = Color(0xFFFFFFFF); Faint = Color(0xFF6B7684)
        SearchBg = Color(0xB3FFFFFF); Scrim = Color(0x59000000)
        LinkBlue = Color(0xFF2F6FCE)
        Amber = Color(0xFF8A5E00); DoneGreen = Color(0xFF1E7A3C)
        WarnRed = Color(0xFFC62828)
        OnDoneGreen = Color(0xFFFFFFFF)
    }
    AmberFill = Color(0xFFE8B34B); OnAmber = Color(0xFF241A00)
}

private enum class Screen { HOME, APPS, SETTINGS, HISTORY, ABOUT, TUTORIAL }

/** Which congratulation card is showing over the home screen. */
private enum class Celebrate { STEP1_DONE, PERMISSION_NEEDS_APPS, ALL_DONE }

/** Which in-app update card is showing, if any. */
private enum class UpdatePhase {
    PROMPT, CHECKING, DOWNLOADING, DOWNLOAD_FAILED,
    NEED_INSTALL_PERMISSION, MESSAGE, MESSAGE_FAILED
}

private const val ONE_DAY_MILLIS = 24L * 60 * 60 * 1000

/** 后台隐藏：把当前任务从多任务列表里藏起来或恢复显示。
 *  只影响最近任务列表，不影响桌面图标和通知朗读。 */
private fun applyHideFromRecents(activity: Activity, hide: Boolean) {
    try {
        val manager = activity.getSystemService(ActivityManager::class.java)
        manager?.appTasks?.forEach { task ->
            try {
                task.setExcludeFromRecents(hide)
            } catch (e: Exception) {
                // 个别机型不让改就跳过，不影响其他功能。
            }
        }
    } catch (e: Exception) {
        // 同上，静默跳过。
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 打开应用时清理一次：最近通知只保留 24 小时。
        Prefs.pruneOldRecords(this)
        // 重启应用/手机后首次打开，按保存的选择重新隐藏。
        applyHideFromRecents(this, Prefs.hideFromRecents(this))
        setContent {
            val context = LocalContext.current
            var themeMode by remember {
                mutableStateOf(Prefs.themeMode(context))
            }
            val systemDark = isSystemInDarkTheme()
            val dark = Logic.resolveDarkTheme(themeMode, systemDark)
            applyPalette(dark)
            val window = (context as? android.app.Activity)?.window
            SideEffect {
                window?.let {
                    val controller = androidx.core.view.WindowCompat
                        .getInsetsController(it, it.decorView)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(
                colorScheme = if (dark) darkColorScheme(
                    background = Bg, surface = Panel,
                    onBackground = Ink, onSurface = Ink,
                    primary = Silver, onPrimary = OnSilver
                ) else lightColorScheme(
                    background = Bg, surface = Panel,
                    onBackground = Ink, onSurface = Ink,
                    primary = Silver, onPrimary = OnSilver
                )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(Brush.linearGradient(BgGradient))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    DustSpeakApp(
                        themeMode = themeMode,
                        onThemeMode = { mode ->
                            themeMode = mode
                            Prefs.setThemeMode(context, mode)
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 回到前台再应用一次，防止系统把隐藏状态重置。
        applyHideFromRecents(this, Prefs.hideFromRecents(this))
    }
}

@Composable
private fun DustSpeakApp(themeMode: Int, onThemeMode: (Int) -> Unit) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf(Screen.HOME) }

    // Settings mirrored in Compose state; every change is written to Prefs.
    var masterEnabled by remember { mutableStateOf(Prefs.masterEnabled(context)) }
    var volumeStop by remember { mutableStateOf(Prefs.volumeStop(context)) }
    var shakeStop by remember { mutableStateOf(Prefs.shakeStop(context)) }
    var selectedCount by remember { mutableStateOf(Prefs.selectedApps(context).size) }
    var permissionGranted by remember { mutableStateOf(hasNotificationAccess(context)) }
    val speaking by SpeakEngine.speakingState.collectAsState()
    val haptic = LocalHapticFeedback.current

    // Step-by-step celebration: each completed step gets its tick
    // confirmation as soon as the user is back on our page, instead
    // of waiting until everything is done.
    var celebrate by remember { mutableStateOf<Celebrate?>(null) }
    var pendingAllDone by remember { mutableStateOf(false) }
    // Keep-alive guide dialog, reachable from the home bottom line,
    // the all-done card and (as before) settings.
    var showKeepAlive by remember { mutableStateOf(false) }
    // Shown only when the manual test playback finds no usable
    // Chinese voice; notification failures never pop this up.
    var showNoChineseVoice by remember { mutableStateOf(false) }

    // First completed permission guide: queue the one-time keep-alive
    // auto-pop. It fires when the all-done card closes (see the
    // effect below), never stacked on top of the card.
    fun showAllDone() {
        Prefs.setAllDoneCelebrated(context, true)
        pendingAllDone = false
        if (!Prefs.keepAliveAutoShown(context)) {
            Prefs.setKeepAliveAutoPending(context, true)
        }
        celebrate = Celebrate.ALL_DONE
    }

    // Tapping "再去开保活" on the all-done card counts as that one
    // auto-pop: mark it shown so it does not pop again on close.
    fun openKeepAliveFromAllDone() {
        celebrate = null
        Prefs.setKeepAliveAutoShown(context, true)
        Prefs.setKeepAliveAutoPending(context, false)
        showKeepAlive = true
    }
    var prevSelectedCount by remember { mutableStateOf(Prefs.selectedApps(context).size) }
    // Set when the user taps guide button 1 (app info page); the
    // restricted-settings state has no public API to read, so step 1
    // counts as done when they return from that flow. The timestamp
    // is persisted, so the tick still lands if the process was
    // killed while the user was in system settings. A return within
    // two seconds is treated as "did not actually do it" and earns
    // no tick; a stale flow older than half an hour is dropped.
    var step1Since by remember {
        mutableStateOf(Prefs.awaitingStep1Since(context))
    }
    var sawPauseAfterStep1 by remember { mutableStateOf(false) }
    val restoredStep1 = remember { step1Since > 0L }

    // In-app update state. The automatic check runs at most once a
    // day and stays silent unless a newer release exists; the
    // settings row checks on demand and always answers.
    val scope = rememberCoroutineScope()
    var updatePhase by remember { mutableStateOf<UpdatePhase?>(null) }
    var updateInfo by remember {
        mutableStateOf<UpdateChecker.ReleaseInfo?>(null)
    }
    var pendingUpdate by remember {
        mutableStateOf<UpdateChecker.ReleaseInfo?>(null)
    }
    var updateMessage by remember { mutableStateOf("") }
    var downloadProgress by remember { mutableStateOf(-1) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var downloadCancelled by remember { mutableStateOf(AtomicBoolean(false)) }
    var downloadHandle by remember { mutableStateOf<UpdateChecker.DownloadHandle?>(null) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }

    fun startDownload(info: UpdateChecker.ReleaseInfo) {
        val cancelled = AtomicBoolean(false)
        downloadCancelled = cancelled
        val handle = UpdateChecker.DownloadHandle()
        downloadHandle = handle
        downloadProgress = -1
        updatePhase = UpdatePhase.DOWNLOADING
        downloadJob = scope.launch {
            val file = withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()[Job]
                UpdateChecker.download(
                    context,
                    info,
                    onProgress = { p ->
                        if (!cancelled.get()) downloadProgress = p
                    },
                    shouldContinue = {
                        !cancelled.get() && job?.isActive != false
                    },
                    handle = handle,
                    expectedPkg = "com.dustan.speak",
                    expectedVersion = info.version,
                    pinnedCerts = UpdateChecker.ownCerts()
                )
            }
            if (cancelled.get()) return@launch
            if (file == null) {
                updatePhase = UpdatePhase.DOWNLOAD_FAILED
            } else {
                downloadedFile = file
                if (UpdateChecker.canInstall(context)) {
                    UpdateChecker.install(context, file)
                    updatePhase = null
                } else {
                    updatePhase = UpdatePhase.NEED_INSTALL_PERMISSION
                }
            }
        }
    }

    fun startUpdate() {
        val info = updateInfo ?: return
        val file = downloadedFile
        when {
            file != null && file.exists() &&
                UpdateChecker.canInstall(context) -> {
                UpdateChecker.install(context, file)
                updatePhase = null
            }
            !UpdateChecker.canInstall(context) ->
                updatePhase = UpdatePhase.NEED_INSTALL_PERMISSION
            else -> startDownload(info)
        }
    }

    fun checkUpdateManually() {
        if (updatePhase != null) return
        updatePhase = UpdatePhase.CHECKING
        scope.launch {
            Prefs.setLastUpdateCheckAt(context, System.currentTimeMillis())
            val result = withContext(Dispatchers.IO) {
                UpdateChecker.check(context)
            }
            when (result) {
                is UpdateChecker.CheckResult.UpdateAvailable -> {
                    updateInfo = result.info
                    downloadedFile = null
                    updatePhase = UpdatePhase.PROMPT
                }
                UpdateChecker.CheckResult.UpToDate -> {
                    updateMessage = "已经是最新版"
                    updatePhase = UpdatePhase.MESSAGE
                }
                UpdateChecker.CheckResult.NoRelease -> {
                    updateMessage = "还没有新版"
                    updatePhase = UpdatePhase.MESSAGE
                }
                UpdateChecker.CheckResult.Failed -> {
                    updateMessage = "没查到新版，稍后再试"
                    updatePhase = UpdatePhase.MESSAGE_FAILED
                }
            }
        }
    }

    // 通知栏开关：make sure the ongoing notification matches the
    // saved switch whenever the app opens (it also restores after
    // reboot / update via BootReceiver).
    LaunchedEffect(Unit) { NotificationSwitch.refresh(context) }

    // Automatic check on open, at most once a day, silent unless a
    // newer release exists and it was not snoozed or skipped.
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        if (now - Prefs.lastUpdateCheckAt(context) >= ONE_DAY_MILLIS) {
            Prefs.setLastUpdateCheckAt(context, now)
            val result = withContext(Dispatchers.IO) {
                UpdateChecker.check(context)
            }
            if (result is UpdateChecker.CheckResult.UpdateAvailable &&
                result.info.version != Prefs.updateSkipVersion(context) &&
                now >= Prefs.updateSnoozeUntil(context)
            ) {
                pendingUpdate = result.info
            }
        }
    }

    // Do not stack the update card over the permission guide or a
    // celebration card; hold it until the home screen is clear.
    LaunchedEffect(
        pendingUpdate, permissionGranted, celebrate, updatePhase, showKeepAlive
    ) {
        val info = pendingUpdate
        if (info != null && permissionGranted && celebrate == null &&
            updatePhase == null && !showKeepAlive &&
            !Prefs.keepAliveAutoPending(context)
        ) {
            updateInfo = info
            downloadedFile = null
            pendingUpdate = null
            updatePhase = UpdatePhase.PROMPT
        }
    }

    // Returning from the install-permission settings page with the
    // permission granted continues the update on its own.
    DisposableEffect(Unit) {
        val activity = context as? ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Access granted but binding dead looks normal and
                // stays deaf; check on every open / return.
                SpeakService.ensureListenerConnected(context)
            }
            if (event == Lifecycle.Event.ON_RESUME &&
                updatePhase == UpdatePhase.NEED_INSTALL_PERMISSION &&
                UpdateChecker.canInstall(context)
            ) {
                startUpdate()
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        val activity = context as? ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE ->
                    if (step1Since > 0L) sawPauseAfterStep1 = true
                Lifecycle.Event.ON_RESUME -> {
                    val awayMillis = System.currentTimeMillis() - step1Since
                    if (step1Since > 0L &&
                        (sawPauseAfterStep1 || restoredStep1)
                    ) {
                        val since = step1Since
                        step1Since = 0L
                        sawPauseAfterStep1 = false
                        Prefs.setAwaitingStep1Since(context, 0L)
                        if (awayMillis in 2_000L..30 * 60_000L) {
                        if (hasNotificationAccess(context)) {
                            // Permission already on: skip straight to
                            // the permission-complete card.
                            val count = Prefs.selectedApps(context).size
                            if (count > 0) showAllDone()
                            else celebrate = Celebrate.PERMISSION_NEEDS_APPS
                        } else celebrate = Celebrate.STEP1_DONE
                        }
                    }
                }
                else -> Unit
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    // Keep the permission state and selected count fresh when returning
    // from system settings or the choose-apps page, and watch for the
    // two flips that earn a celebration card. The last known
    // permission state is persisted, so an off -> on flip is still
    // noticed if the process was killed while in system settings.
    // Drop ticked packages that have been uninstalled, so the home
    // count only counts apps that can actually be read.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val selected = Prefs.selectedApps(context)
            val installed = selected.filter { pkg ->
                try {
                    context.packageManager.getPackageInfo(pkg, 0)
                    true
                } catch (e: Exception) {
                    false
                }
            }.toSet()
            if (installed.size != selected.size) {
                Prefs.setSelectedApps(context, installed)
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val perm = hasNotificationAccess(context)
            val count = Prefs.selectedApps(context).size
            val stored = Prefs.lastKnownPermission(context)
            when {
                stored == null -> Prefs.setLastKnownPermission(context, perm)
                !stored && perm -> {
                    Prefs.setLastKnownPermission(context, true)
                    if (count > 0) {
                        showAllDone()
                    } else {
                        celebrate = Celebrate.PERMISSION_NEEDS_APPS
                    }
                }
                stored != perm -> Prefs.setLastKnownPermission(context, perm)
            }
            permissionGranted = perm
            // First app ticked (0 -> at least 1) with permission on:
            // queue the all-done card for the return to home, once
            // ever. Unticking everything again cancels the queue.
            if (prevSelectedCount == 0 && count >= 1 && perm &&
                !Prefs.allDoneCelebrated(context)
            ) {
                pendingAllDone = true
            }
            if (count == 0) pendingAllDone = false
            // Merge instead of stacking: if the permission card is
            // showing and the user ticks an app behind it, that same
            // card becomes the all-done card. No second card follows.
            if (celebrate == Celebrate.PERMISSION_NEEDS_APPS && count >= 1) {
                showAllDone()
            }
            prevSelectedCount = count
            selectedCount = count
            // The 通知栏开关 button flips the same preference; keep
            // the home circle in step with it.
            masterEnabled = Prefs.masterEnabled(context)
            delay(1000)
        }
    }

    // Show the queued all-done card once back on the home screen.
    LaunchedEffect(screen, pendingAllDone, permissionGranted, celebrate) {
        if (screen == Screen.HOME && pendingAllDone && permissionGranted &&
            celebrate == null
        ) {
            showAllDone()
        }
    }

    // One-time keep-alive auto-pop, right after the first completed
    // permission guide: queued by showAllDone(), fired as soon as the
    // all-done card is closed (or on the next home visit if the app
    // was killed with the card up). Marked shown the moment it pops,
    // so it can never pop twice.
    LaunchedEffect(screen, celebrate, showKeepAlive, updatePhase) {
        if (Logic.shouldAutoShowKeepAlive(
                autoShown = Prefs.keepAliveAutoShown(context),
                autoPending = Prefs.keepAliveAutoPending(context),
                onHome = screen == Screen.HOME,
                celebrateShowing = celebrate != null,
                keepAliveShowing = showKeepAlive,
                updateShowing = updatePhase != null
            )
        ) {
            Prefs.setKeepAliveAutoShown(context, true)
            Prefs.setKeepAliveAutoPending(context, false)
            showKeepAlive = true
        }
    }

    BackHandler(enabled = screen != Screen.HOME) {
        screen = when (screen) {
            Screen.HISTORY, Screen.ABOUT, Screen.TUTORIAL -> Screen.SETTINGS
            else -> Screen.HOME
        }
    }

    when (screen) {
        Screen.HOME -> HomeScreen(
            masterEnabled = masterEnabled,
            speaking = speaking,
            onCircleClick = {
                if (speaking) {
                    // Stop only the current utterance; master switch
                    // and anything queued behind it are unchanged.
                    SpeakEngine.stopCurrent()
                } else {
                    masterEnabled = !masterEnabled
                    Prefs.setMasterEnabled(context, masterEnabled)
                    if (!masterEnabled) SpeakEngine.stopAll()
                    NotificationSwitch.refresh(context)
                }
            },
            onCircleLongPress = {
                // Long press while speaking: stop the current
                // utterance and clear everything queued behind it,
                // with a light buzz so the user knows it took.
                // Not speaking: no action at all.
                if (speaking) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    SpeakEngine.stopAll()
                }
            },
            selectedCount = selectedCount,
            onOpenApps = { screen = Screen.APPS },
            volumeStop = volumeStop,
            onVolumeStop = {
                volumeStop = it
                Prefs.setVolumeStop(context, it)
                SpeakEngine.refreshSettings(context)
            },
            shakeStop = shakeStop,
            onShakeStop = {
                shakeStop = it
                Prefs.setShakeStop(context, it)
                SpeakEngine.refreshSettings(context)
            },
            onTest = {
                // Manual test is an exception to pause / quiet /
                // silent rules, but never talks over a phone call.
                if (SpeakEngine.isInCall(context)) {
                    Toast.makeText(
                        context,
                        "通话中，先不试听",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    SpeakEngine.speak(
                        context,
                        "你好，这是 DustSpeak 的试听。来通知时，我会这样念给你听。"
                    ) { outcome ->
                        if (outcome ==
                            SpeakEngine.Outcome.FAILED_NO_CHINESE_VOICE
                        ) {
                            scope.launch(Dispatchers.Main) {
                                showNoChineseVoice = true
                            }
                        }
                    }
                }
            },
            permissionGranted = permissionGranted,
            onOpenSettings = { screen = Screen.SETTINGS },
            celebrate = celebrate,
            onCelebrateDismiss = { celebrate = null },
            onOpenKeepAlive = { showKeepAlive = true },
            onAllDoneKeepAlive = { openKeepAliveFromAllDone() },
            onWentToAppDetails = {
                val now = System.currentTimeMillis()
                step1Since = now
                sawPauseAfterStep1 = false
                Prefs.setAwaitingStep1Since(context, now)
            }
        )

        Screen.APPS -> AppsScreen(onBack = { screen = Screen.HOME })
        Screen.SETTINGS -> SettingsScreen(
            onBack = { screen = Screen.HOME },
            onOpenHistory = { screen = Screen.HISTORY },
            onOpenAbout = { screen = Screen.ABOUT },
            onOpenTutorial = { screen = Screen.TUTORIAL },
            onCheckUpdate = { checkUpdateManually() },
            themeMode = themeMode,
            onThemeMode = onThemeMode
        )

        Screen.TUTORIAL -> TutorialScreen(
            onBack = { screen = Screen.SETTINGS },
            onOpenApps = { screen = Screen.APPS },
            onGoHome = { screen = Screen.HOME }
        )

        Screen.HISTORY -> HistoryScreen(onBack = { screen = Screen.SETTINGS })
        Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.SETTINGS })
    }

    if (showKeepAlive) {
        KeepAliveDialog(onDismiss = { showKeepAlive = false })
    }

    if (showNoChineseVoice) {
        NoChineseVoiceDialog(onDismiss = { showNoChineseVoice = false })
    }

    // Update card over whichever screen is showing, so a download
    // keeps its progress and cancel button in reach.
    val phase = updatePhase
    if (phase != null) {
        UpdateDialog(
            phase = phase,
            info = updateInfo,
            message = updateMessage,
            progress = downloadProgress,
            onUpdateNow = { startUpdate() },
            onSnooze = {
                Prefs.setUpdateSnoozeUntil(
                    context,
                    System.currentTimeMillis() + ONE_DAY_MILLIS
                )
                updatePhase = null
            },
            onSkipVersion = {
                updateInfo?.let {
                    Prefs.setUpdateSkipVersion(context, it.version)
                }
                updatePhase = null
            },
            onCancelDownload = {
                downloadCancelled.set(true)
                downloadHandle?.cancel()
                downloadJob?.cancel()
                updatePhase = null
            },
            onRetryDownload = {
                updateInfo?.let { startDownload(it) }
            },
            onOpenInstallPermission = {
                UpdateChecker.openInstallPermissionSettings(context)
            },
            onDismiss = { updatePhase = null }
        )
    }
}

private fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context)
        .contains(context.packageName)

private fun openNotificationAccessSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

@Composable
private fun NoChineseVoiceDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("中文语音", color = Ink, fontFamily = FontFamily.Serif) },
        text = {
            Text(
                "手机里没有可用的中文语音，装好才能念",
                color = Muted,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                openTtsSettings(context)
            }) { Text("去开启", color = Silver) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = Silver) }
        }
    )
}

private fun openAppDetailsSettings(context: Context) {
    // Straight to this app's info page, where the top-right "更多"
    // menu holds "解除设置限制" for sideloaded installs.
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.packageName)
            )
        )
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

@Composable
private fun TopBar(
    title: String,
    onBack: (() -> Unit)?,
    titleSize: Int = 26,
    horizontalPad: Int = 28,
    verticalPad: Int = 16,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = horizontalPad.dp, vertical = verticalPad.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Text(
                "‹ 返回",
                color = Muted,
                fontSize = 15.sp,
                modifier = Modifier.clickable { onBack() }.padding(end = 16.dp)
            )
        }
        Text(
            title,
            color = Ink,
            fontSize = titleSize.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
            letterSpacing = if (titleSize == 22) 2.sp else 0.sp,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        )
    } catch (e: Exception) {
        // No browser available; nothing sensible to do.
    }
}

private fun openOfficialWebsite(context: Context) {
    openUrl(context, "https://dustan.lovable.app")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeScreen(
    masterEnabled: Boolean,
    speaking: Boolean,
    onCircleClick: () -> Unit,
    onCircleLongPress: () -> Unit,
    selectedCount: Int,
    onOpenApps: () -> Unit,
    volumeStop: Boolean,
    onVolumeStop: (Boolean) -> Unit,
    shakeStop: Boolean,
    onShakeStop: (Boolean) -> Unit,
    onTest: () -> Unit,
    permissionGranted: Boolean,
    onOpenSettings: () -> Unit,
    celebrate: Celebrate?,
    onCelebrateDismiss: () -> Unit,
    onOpenKeepAlive: () -> Unit,
    onAllDoneKeepAlive: () -> Unit,
    onWentToAppDetails: () -> Unit
) {
    val context = LocalContext.current
    var muteReason by remember { mutableStateOf<String?>(null) }
    // Permission guide dialog: shown on entry while access is missing.
    // "先看看首页" dismisses it for this session only; the bottom status
    // line can reopen it, and the next app launch shows it again.
    var guideDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            muteReason = currentMuteReason(context)
            delay(1000)
        }
    }
    // One-screen home, never scrolls: circle, fonts, rows, gaps and
    // button all scale with the actual available width/height
    // (Logic.homeMetrics); tight space shrinks circle and gaps first,
    // system font scale is capped, tablet/landscape content is
    // centred with a maximum width. The status line sits below the
    // scaled column, so it can never cover the test button.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenH = maxHeight
        val m = Logic.homeMetrics(
            maxWidth.value, maxHeight.value, LocalDensity.current.fontScale
        )
        val s = m.scale
        val ff = m.fontFactor
        val rowHeight = m.rowDp.toInt()
        val titleSize = (17 * ff).toInt().coerceAtLeast(11)
        val descSize = (13 * ff).toInt().coerceAtLeast(9)

        val circle: @Composable () -> Unit = {
            // Without notification access nothing can be read, so the
            // home screen must not look switched-on and normal: grey
            // "未开启" circle, switches greyed out. Tapping the circle
            // reopens the guide instead of toggling behind the user.
            Box(
                modifier = Modifier.size(m.circleDp.dp)
                    .clip(CircleShape)
                    .background(CircleOuter)
                    .border(
                        width = 1.dp,
                        color = if (permissionGranted && masterEnabled) GlassBorder else Line,
                        shape = CircleShape
                    )
                    .combinedClickable(
                        onClick = {
                            if (permissionGranted || speaking) onCircleClick()
                            else guideDismissed = false
                        },
                        // Long press only does something while
                        // speaking (stop all); otherwise it is a
                        // no-op and never toggles the master switch.
                        onLongClick = { if (speaking) onCircleLongPress() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size((m.circleDp * 0.84f).dp)
                        .clip(CircleShape).background(CircleBrush)
                        .border(1.dp, GlassBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            speaking -> "停下"
                            !permissionGranted -> "未开启"
                            masterEnabled -> "朗读中"
                            else -> "已暂停"
                        },
                        color = if (speaking || (permissionGranted && masterEnabled)) Ink else Muted,
                        fontSize = (30 * ff).sp,
                        fontFamily = FontFamily.Serif,
                        letterSpacing = (4 * ff).sp,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height((14 * s).dp))
            Text(
                when {
                    speaking -> "点一下停这条 · 长按全部停"
                    !permissionGranted -> "通知读取权限还没开，开了才能念"
                    masterEnabled -> "来通知就念给你听 · 点圆圈暂停"
                    else -> "来通知就念给你听 · 点圆圈继续"
                },
                color = Muted,
                fontSize = (14 * ff).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val rows: @Composable () -> Unit = {
          Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape((24 * s).dp))
                .background(GlassCard)
                .border(1.dp, GlassBorder, RoundedCornerShape((24 * s).dp))
                .padding(horizontal = (18 * s).dp)
          ) {
            NavRow(
                title = "念哪些应用",
                subtitle = if (selectedCount == 0) "还没勾应用，点这里选微信这些" else "只念你勾选的，其他一律安静",
                value = "$selectedCount 个",
                onClick = onOpenApps,
                rowHeight = rowHeight,
                titleSize = titleSize,
                descSize = descSize,
                valueSize = (14 * ff).toInt().coerceAtLeast(10),
                dimmed = !permissionGranted
            )
            SwitchRow(
                title = "按音量键就停",
                subtitle = "正在念的这条，按一下音量键打住",
                checked = volumeStop,
                onCheckedChange = onVolumeStop,
                rowHeight = rowHeight,
                titleSize = titleSize,
                descSize = descSize,
                enabled = permissionGranted,
                switchScale = s.coerceIn(0.7f, 1.1f)
            )
            SwitchRow(
                title = "摇一摇就停",
                subtitle = "拿起手机晃一下，马上闭嘴",
                checked = shakeStop,
                onCheckedChange = onShakeStop,
                rowHeight = rowHeight,
                titleSize = titleSize,
                descSize = descSize,
                enabled = permissionGranted,
                switchScale = s.coerceIn(0.7f, 1.1f)
            )
            NavRow(
                title = "设置",
                subtitle = "念什么、什么时候念、声音都在这里",
                value = "",
                onClick = onOpenSettings,
                rowHeight = rowHeight,
                titleSize = titleSize,
                descSize = descSize,
                dimmed = !permissionGranted
            )
          }
        }

        val testButton: @Composable () -> Unit = {
            Box(
                modifier = Modifier.fillMaxWidth().height(m.buttonDp.dp)
                    .clip(RoundedCornerShape((28 * s).dp))
                    .background(GlassCard)
                    .border(1.dp, GlassBorder, RoundedCornerShape((28 * s).dp))
                    .clickable { onTest() },
                contentAlignment = Alignment.Center
            ) {
                Text("试听一条", color = Ink, fontSize = (16 * ff).sp, maxLines = 1)
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = m.contentMaxWidthDp.dp)
                    .fillMaxWidth().fillMaxHeight()
            ) {
                TopBar(
                    title = "DustSpeak",
                    onBack = null,
                    titleSize = (22 * ff).toInt().coerceAtLeast(15),
                    horizontalPad = m.horizontalPadDp.toInt(),
                    verticalPad = (14 * s).toInt().coerceAtLeast(8)
                ) {
                    Text(
                        "官方网站",
                        color = Ink,
                        fontSize = (14 * ff).sp,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(CapsuleBg)
                            .border(1.dp, GlassBorder, RoundedCornerShape(50))
                            .clickable { openOfficialWebsite(context) }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                if (m.landscape) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .padding(horizontal = m.horizontalPadDp.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(0.9f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) { circle() }
                        Spacer(Modifier.width((20 * s).dp))
                        Column(modifier = Modifier.weight(1.1f)) {
                            rows()
                            Spacer(Modifier.height((12 * s).dp))
                            testButton()
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .padding(horizontal = m.horizontalPadDp.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.weight(1.15f))
                        circle()
                        Spacer(Modifier.weight(0.85f))
                        Column(modifier = Modifier.fillMaxWidth()) { rows() }
                        Spacer(Modifier.weight(0.55f))
                        testButton()
                        Spacer(Modifier.weight(0.45f))
                    }
                }

                if (Logic.homeStatusLine(permissionGranted, muteReason) ==
                    Logic.HomeStatusLine.MUTE_REASON
                ) {
                    // A current "why it is not speaking" reason always
                    // wins over the keep-alive hint.
                    Text(
                        muteReason ?: "",
                        color = Faint,
                        fontSize = (12 * ff).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                            .padding(
                                horizontal = m.horizontalPadDp.dp,
                                vertical = (12 * s).dp
                            )
                    )
                } else if (permissionGranted) {
                    // Permission on and nothing blocking speech: point
                    // at the keep-alive guide. Same one line, same
                    // height as before, so the one-screen layout and
                    // its metrics are untouched; the whole line is
                    // the tap target.
                    Text(
                        buildAnnotatedString {
                            append("通知读取权限：已开启 ")
                            withStyle(SpanStyle(color = Amber)) {
                                append("· 手机老不念？去保活引导 ›")
                            }
                        },
                        color = Faint,
                        fontSize = (12 * ff).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onOpenKeepAlive() }
                            .padding(
                                horizontal = m.horizontalPadDp.dp,
                                vertical = (12 * s).dp
                            )
                    )
                } else {
                    Text(
                        "通知读取权限：未开启",
                        color = Amber,
                        fontSize = (12 * ff).sp,
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { guideDismissed = false }
                            .padding(
                                horizontal = m.horizontalPadDp.dp,
                                vertical = (12 * s).dp
                            )
                    )
                }
            }
        }

        // Centred permission guide over the home screen. Without this
        // permission the app cannot work at all, so the guide covers
        // the home screen instead of sitting in a box at the bottom.
        if (!permissionGranted && !guideDismissed) {
            PermissionGuideDialog(
                maxCardHeight = screenH - 80.dp,
                onOpenAppDetails = {
                    onWentToAppDetails()
                    openAppDetailsSettings(context)
                },
                onOpenNotificationSettings = { openNotificationAccessSettings(context) },
                onDismiss = { guideDismissed = true }
            )
        }

        // Per-step tick confirmation, over the guide/home. Dismissing
        // the step-1 card also dismisses the guide underneath, so
        // "稍后再说" really lands on the home screen.
        when (celebrate) {
            Celebrate.STEP1_DONE -> CelebrateDialog(
                kind = Celebrate.STEP1_DONE,
                maxCardHeight = screenH - 80.dp,
                onPrimary = { openNotificationAccessSettings(context) },
                onDismiss = {
                    guideDismissed = true
                    onCelebrateDismiss()
                }
            )
            Celebrate.PERMISSION_NEEDS_APPS -> CelebrateDialog(
                kind = Celebrate.PERMISSION_NEEDS_APPS,
                maxCardHeight = screenH - 80.dp,
                onPrimary = {
                    onCelebrateDismiss()
                    onOpenApps()
                },
                onDismiss = { onCelebrateDismiss() }
            )
            Celebrate.ALL_DONE -> CelebrateDialog(
                kind = Celebrate.ALL_DONE,
                maxCardHeight = screenH - 80.dp,
                onPrimary = { onCelebrateDismiss() },
                onDismiss = { onCelebrateDismiss() },
                onKeepAlive = onAllDoneKeepAlive
            )
            null -> Unit
        }
    }
}

@Composable
private fun PermissionGuideDialog(
    maxCardHeight: androidx.compose.ui.unit.Dp,
    onOpenAppDetails: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* consume touches; only the two actions dismiss */ }
            .padding(horizontal = 32.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()
                .heightIn(max = maxCardHeight)
                .clip(RoundedCornerShape(18.dp))
                .background(InnerCircle)
                .border(1.5.dp, Amber, RoundedCornerShape(18.dp))
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Scrollable middle so small screens / large fonts never
            // push the button off the card.
            Column(
                modifier = Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(2.dp))
                Image(
                    painter = painterResource(R.drawable.ic_ear_amber),
                    contentDescription = null,
                    modifier = Modifier.size(52.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "先开启通知读取权限",
                    color = Ink,
                    fontSize = 21.sp,
                    fontFamily = FontFamily.Serif,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "不开这个权限，DustSpeak 看不到通知，也就没法念给你听。",
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "按下面两步来：",
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                // Order matters: on current Android, a sideloaded app
                // cannot be granted notification access until the
                // restricted-settings block is lifted first, so send
                // people to the app info page before the listener list
                // instead of letting them hit the wall first.
                GuideStep(
                    "1",
                    "先解除设置限制",
                    "点下面第一个按钮，直达 DustSpeak 的应用信息页，点右上角「更多」，选「解除设置限制」。"
                )
                Spacer(Modifier.height(10.dp))
                GuideStep(
                    "2",
                    "再开启通知权限",
                    "点下面第二个按钮，在列表里找到 DustSpeak，打开允许就可以了。"
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "右上角暂时没有这个选项，就先做第二步；系统提示受限后，再回来做第一步。",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmberFill)
                    .clickable { onOpenAppDetails() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "1 · 去应用信息解除限制",
                    color = OnAmber,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier.fillMaxWidth().height(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.5.dp, Amber, RoundedCornerShape(10.dp))
                    .clickable { onOpenNotificationSettings() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "2 · 去开启通知权限",
                    color = Amber,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                "先看看首页",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.clickable { onDismiss() }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun GuideStep(number: String, title: String, text: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.size(22.dp).clip(CircleShape).background(AmberFill),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = OnAmber, fontSize = 14.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = Amber,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text,
                color = Ink,
                fontSize = 15.sp,
                lineHeight = 21.sp
            )
        }
    }
}
/**
 * Green-tick confirmation shown the moment each setup step is done:
 * step 1 (restricted settings lifted, judged by returning from the
 * app-info flow), step 2 (notification permission on), step 3 (apps
 * ticked). Same centred card shape as the permission guide.
 */
@Composable
private fun CelebrateDialog(
    kind: Celebrate,
    maxCardHeight: androidx.compose.ui.unit.Dp,
    onPrimary: () -> Unit,
    onDismiss: () -> Unit,
    onKeepAlive: (() -> Unit)? = null
) {
    val title = when (kind) {
        Celebrate.STEP1_DONE -> "第一步完成"
        Celebrate.PERMISSION_NEEDS_APPS -> "恭喜，权限已开启"
        Celebrate.ALL_DONE -> "恭喜，全部完成"
    }
    val description = when (kind) {
        Celebrate.STEP1_DONE -> "第一步完成，接着第二步：开启通知权限。"
        Celebrate.PERMISSION_NEEDS_APPS ->
            "还差最后一步：勾选要念的应用。只念你勾选的，其他一律安静。"
        Celebrate.ALL_DONE -> "来通知就会念给你听。"
    }
    val primaryText = when (kind) {
        Celebrate.STEP1_DONE -> "2 · 去开启通知权限"
        Celebrate.PERMISSION_NEEDS_APPS -> "去勾选应用"
        Celebrate.ALL_DONE -> "知道了"
    }
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* consume touches; only the actions dismiss */ }
            .padding(horizontal = 32.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .heightIn(max = maxCardHeight)
                .clip(RoundedCornerShape(18.dp))
                .background(InnerCircle)
                .border(1.5.dp, Amber, RoundedCornerShape(18.dp))
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier.size(88.dp).clip(CircleShape)
                        .background(DoneGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(88.dp)) {
                        val w = size.width
                        val h = size.height
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.28f, h * 0.52f)
                            lineTo(w * 0.44f, h * 0.68f)
                            lineTo(w * 0.74f, h * 0.34f)
                        }
                        drawPath(
                            path = path,
                            color = OnDoneGreen,
                            style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    title,
                    color = Ink,
                    fontSize = 23.sp,
                    fontFamily = FontFamily.Serif,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    description,
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Column(modifier = Modifier.padding(horizontal = 28.dp)) {
                    ChecklistRow(
                        text = "解除设置限制",
                        done = true,
                        pendingNumber = "1",
                        emphasised = false
                    )
                    Spacer(Modifier.height(14.dp))
                    ChecklistRow(
                        text = "开启通知权限",
                        done = kind != Celebrate.STEP1_DONE,
                        pendingNumber = "2",
                        emphasised = kind == Celebrate.STEP1_DONE
                    )
                    Spacer(Modifier.height(14.dp))
                    ChecklistRow(
                        text = "勾选要念的应用",
                        done = kind == Celebrate.ALL_DONE,
                        pendingNumber = "3",
                        emphasised = kind == Celebrate.PERMISSION_NEEDS_APPS
                    )
                }
                Spacer(Modifier.height(26.dp))
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmberFill)
                    .clickable { onPrimary() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    primaryText,
                    color = OnAmber,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (kind == Celebrate.ALL_DONE && onKeepAlive != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, Amber, RoundedCornerShape(10.dp))
                        .clickable { onKeepAlive() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "再去开保活（防止被手机停掉）",
                        color = Amber,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (kind != Celebrate.ALL_DONE) {
                Text(
                    "稍后再说",
                    color = Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/**
 * In-app update card, same centred dark card as the permission
 * guide but in the quiet silver palette. The middle scrolls and
 * the buttons stay fixed at the card bottom, so long update notes
 * never push them off screen.
 */
@Composable
private fun UpdateDialog(
    phase: UpdatePhase,
    info: UpdateChecker.ReleaseInfo?,
    message: String,
    progress: Int,
    onUpdateNow: () -> Unit,
    onSnooze: () -> Unit,
    onSkipVersion: () -> Unit,
    onCancelDownload: () -> Unit,
    onRetryDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    // Official-site fallback link (downloading / download-failed):
    // copy the app name first, show 已复制 for a moment so the user
    // knows it copied, then open the site in the browser. Guarded
    // against repeat taps; it never cancels an ongoing download.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    var openingSite by remember { mutableStateOf(false) }
    val onOfficialSiteLink: () -> Unit = {
        if (!openingSite) {
            openingSite = true
            try {
                val clipboard = context.getSystemService(
                    Context.CLIPBOARD_SERVICE
                ) as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("DustSpeak", "DustSpeak")
                )
            } catch (e: Exception) {
                // Clipboard unavailable; still open the site.
            }
            copied = true
            scope.launch {
                delay(1500)
                openOfficialWebsite(context)
                copied = false
                openingSite = false
            }
        }
    }
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* consume touches; only the buttons dismiss */ }
            .padding(horizontal = 32.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(InnerCircle)
                .border(1.dp, BorderStrong, RoundedCornerShape(18.dp))
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(10.dp))
                when (phase) {
                    UpdatePhase.PROMPT -> {
                        Text(
                            "有新版了",
                            color = Ink,
                            fontSize = 23.sp,
                            fontFamily = FontFamily.Serif
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "DustSpeak ${info?.version ?: ""}",
                            color = Silver,
                            fontSize = 16.sp
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "更新内容",
                            color = Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            info?.notes?.ifBlank { "这次更新没有写说明。" }
                                ?: "",
                            color = Muted,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    UpdatePhase.CHECKING -> {
                        CircularProgressIndicator(color = Silver)
                        Spacer(Modifier.height(16.dp))
                        Text("正在检查更新…", color = Ink, fontSize = 16.sp)
                    }
                    UpdatePhase.DOWNLOADING -> {
                        Text(
                            "正在下载新版",
                            color = Ink,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Serif
                        )
                        Spacer(Modifier.height(20.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(SwitchOffTrack)
                        ) {
                            if (progress >= 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress / 100f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Silver)
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (progress >= 0) "$progress%" else "请稍等…",
                            color = Muted,
                            fontSize = 14.sp
                        )
                    }
                    UpdatePhase.DOWNLOAD_FAILED -> {
                        Text(
                            "下载没成功",
                            color = Ink,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Serif
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "检查一下网络，再试一次。",
                            color = Muted,
                            fontSize = 15.sp,
                            lineHeight = 21.sp
                        )
                    }
                    UpdatePhase.NEED_INSTALL_PERMISSION -> {
                        Text(
                            "还差一步",
                            color = Ink,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Serif
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "手机要先允许 DustSpeak 安装应用，才能装新版。" +
                                "点下面按钮，在打开的页面里把允许打开，" +
                                "再回来就会接着更新。",
                            color = Muted,
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                        )
                    }
                    UpdatePhase.MESSAGE, UpdatePhase.MESSAGE_FAILED -> {
                        Text(
                            message,
                            color = Ink,
                            fontSize = 17.sp,
                            lineHeight = 24.sp
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
            when (phase) {
                UpdatePhase.PROMPT -> {
                    UpdatePrimaryButton("立即更新", onUpdateNow)
                    Spacer(Modifier.height(12.dp))
                    UpdateSecondaryButton("稍后提示", onSnooze)
                    Text(
                        "不再提示",
                        color = Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { onSkipVersion() }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                UpdatePhase.CHECKING -> Unit
                UpdatePhase.DOWNLOADING -> {
                    UpdateSecondaryButton("取消下载", onCancelDownload)
                    OfficialSiteUpdateLink(copied, onOfficialSiteLink)
                }
                UpdatePhase.DOWNLOAD_FAILED -> {
                    UpdatePrimaryButton("重新下载", onRetryDownload)
                    Text(
                        "取消",
                        color = Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { onDismiss() }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    OfficialSiteUpdateLink(copied, onOfficialSiteLink)
                }
                UpdatePhase.NEED_INSTALL_PERMISSION -> {
                    UpdatePrimaryButton("去开启", onOpenInstallPermission)
                    Text(
                        "稍后再说",
                        color = Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { onDismiss() }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                UpdatePhase.MESSAGE -> {
                    UpdatePrimaryButton("知道了", onDismiss)
                    Spacer(Modifier.height(6.dp))
                }
                UpdatePhase.MESSAGE_FAILED -> {
                    UpdatePrimaryButton("知道了", onDismiss)
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun UpdatePrimaryButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Silver)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = OnSilver,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun UpdateSecondaryButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, BorderStrong, RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Ink, fontSize = 16.sp)
    }
}

/**
 * Small blue underlined link under the update dialog buttons, for
 * users whose network cannot reach the in-app download. Tapping
 * copies "DustSpeak", shows 已复制 here for ~1.5s, then opens the
 * official site. Padding keeps the touch target comfortable.
 */
@Composable
private fun OfficialSiteUpdateLink(copied: Boolean, onClick: () -> Unit) {
    Text(
        if (copied) "已复制" else "无法更新？去官网搜索 DustSpeak 下载 ›",
        color = LinkBlue,
        fontSize = 13.sp,
        textDecoration = if (copied) null else TextDecoration.Underline,
        modifier = Modifier.clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

@Composable
private fun ChecklistRow(
    text: String,
    done: Boolean,
    pendingNumber: String,
    emphasised: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (done) {
            Box(
                modifier = Modifier.size(24.dp).clip(CircleShape)
                    .background(DoneGreen),
                contentAlignment = Alignment.Center
            ) {
                Text("✓", color = OnDoneGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Box(
                modifier = Modifier.size(24.dp).clip(CircleShape)
                    .border(1.5.dp, Amber, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(pendingNumber, color = Amber, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text,
            color = when {
                done -> Muted
                emphasised -> Ink
                else -> Muted
            },
            fontSize = 16.sp
        )
    }
}

/** Why DustSpeak is currently staying quiet, or null when nothing blocks it. */
private fun currentMuteReason(context: Context): String? {
    val calendar = Calendar.getInstance()
    val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 +
        calendar.get(Calendar.MINUTE)
    if (Prefs.quietEnabled(context) &&
        Logic.inQuietTime(minuteOfDay, Prefs.quietStart(context), Prefs.quietEnd(context))
    ) {
        return "夜里不打扰中，${formatMinute(Prefs.quietEnd(context))} 后恢复"
    }
    val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val doNotDisturb = try {
        notificationManager.currentInterruptionFilter >
            NotificationManager.INTERRUPTION_FILTER_ALL
    } catch (e: Exception) {
        false
    }
    if (doNotDisturb && Prefs.dndNoSpeak(context)) {
        return "勿扰模式中，关闭后继续念"
    }
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
        return "媒体音量是 0，调大后才能听见"
    }
    if (Prefs.silentNoSpeak(context) &&
        (audio.ringerMode == AudioManager.RINGER_MODE_SILENT ||
            audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE)
    ) {
        return "手机静音或震动中，恢复响铃后继续念"
    }
    val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    if (!Prefs.screenOnSpeak(context) && power.isInteractive && !keyguard.isKeyguardLocked) {
        return "亮屏时不念，锁屏后恢复"
    }
    return null
}

private fun openAutoStartSettings(context: Context) {
    // Vendor auto-start pages first (vivo/iQOO and friends), then the
    // generic app-details page where the same switches usually live.
    // Carry our package name in every spelling vendors are known to read,
    // plus a package: data URI: pages that honour it land straight on
    // DustSpeak, pages that ignore it still open the list as before.
    fun vendorIntent(pkg: String, cls: String): Intent =
        Intent().setClassName(pkg, cls).apply {
            data = Uri.parse("package:" + context.packageName)
            putExtra("packageName", context.packageName)
            putExtra("pkg_name", context.packageName)
            putExtra("package_name", context.packageName)
            putExtra("pkgname", context.packageName)
            putExtra("app_package_name", context.packageName)
            putExtra("package", context.packageName)
            putExtra("pkg", context.packageName)
        }
    val candidates = listOf(
        vendorIntent(
            "com.vivo.permissionmanager",
            "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
        ),
        vendorIntent(
            "com.iqoo.secure",
            "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
        ),
        vendorIntent(
            "com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity"
        ),
        vendorIntent(
            "com.coloros.safecenter",
            "com.coloros.safecenter.permission.startup.StartupAppListActivity"
        ),
        vendorIntent(
            "com.huawei.systemmanager",
            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
        ),
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:" + context.packageName)
        )
    )
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (e: Exception) {
            // Try the next candidate.
        }
    }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val candidates = listOf(
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:" + context.packageName)
        ),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:" + context.packageName)
        )
    )
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (e: Exception) {
            // Try the next candidate.
        }
    }
}

@Composable
private fun KeepAliveDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var hideFromRecents by remember {
        mutableStateOf(Prefs.hideFromRecents(context))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("保活引导", color = Ink, fontFamily = FontFamily.Serif) },
        text = {
            // Scrollable body so small screens / large fonts can still
            // reach the bottom switch; on a normal phone the content
            // fits under the cap and nothing scrolls.
            val maxBodyHeight =
                (LocalConfiguration.current.screenHeightDp * 0.62f).dp
            Column(
                modifier = Modifier.heightIn(max = maxBodyHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "有些手机会把后台应用停掉，停了就不念了。把下面几处打开，能稳很多。",
                    color = Muted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(16.dp))
                Text("允许自启动", color = Ink, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "点下面按钮去系统设置，找到 DustSpeak 打开自启动。跳不过去的话，在手机设置里搜「自启动」。",
                    color = Muted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { openAutoStartSettings(context) }) {
                    Text("去打开自启动", color = Silver)
                }
                Spacer(Modifier.height(12.dp))
                Text("电池优化", color = Ink, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "把 DustSpeak 设为不优化/允许后台运行，锁屏和重启后更稳。",
                    color = Muted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { openBatteryOptimizationSettings(context) }) {
                    Text("去设置电池优化", color = Silver)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("后台隐藏", color = Ink, fontSize = 15.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "多任务列表里不显示，一键清理时不容易被清掉",
                            color = Muted,
                            fontSize = 13.sp
                        )
                    }
                    QuietSwitch(
                        checked = hideFromRecents,
                        onCheckedChange = { value ->
                            hideFromRecents = value
                            Prefs.setHideFromRecents(context, value)
                            (context as? Activity)?.let { activity ->
                                applyHideFromRecents(activity, value)
                            }
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了", color = Silver) }
        }
    )
}

@Composable
private fun NavRow(
    title: String,
    subtitle: String,
    value: String,
    onClick: () -> Unit,
    rowHeight: Int = 72,
    titleSize: Int = 17,
    descSize: Int = 13,
    valueSize: Int = 14,
    dimmed: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
            .height(rowHeight.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = if (dimmed) Muted else Ink,
                fontSize = titleSize.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = if (dimmed) Faint else Muted,
                    fontSize = descSize.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (value.isNotEmpty()) {
            Text(value, color = if (dimmed) Faint else Silver, fontSize = valueSize.sp)
            Spacer(Modifier.width(8.dp))
        }
        Text("›", color = if (dimmed) Faint else Muted, fontSize = 20.sp)
    }
    HorizontalDivider(color = Line, thickness = 1.dp)
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    rowHeight: Int = 72,
    titleSize: Int = 17,
    descSize: Int = 13,
    enabled: Boolean = true,
    switchScale: Float = 1f
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(rowHeight.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) Ink else Muted,
                fontSize = titleSize.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = if (enabled) Muted else Faint,
                    fontSize = descSize.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        QuietSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            scale = switchScale
        )
    }
    HorizontalDivider(color = Line, thickness = 1.dp)
}

@Composable
private fun QuietSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    scale: Float = 1f
) {
    // Disabled keeps the knob position (the saved preference is
    // untouched) but greys the whole switch and ignores taps.
    Box(
        modifier = Modifier.size(width = (52 * scale).dp, height = (48 * scale).dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(width = (52 * scale).dp, height = (30 * scale).dp)
                .clip(RoundedCornerShape((15 * scale).dp))
                .background(
                    when {
                        !enabled -> SwitchOffTrack
                        checked -> SwitchOnTrack
                        else -> SwitchOffTrack
                    }
                )
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier.size((24 * scale).dp).clip(CircleShape)
                    .background(
                        when {
                            !enabled -> Faint
                            checked -> SwitchOnThumb
                            else -> SwitchOffThumb
                        }
                    )
            )
        }
    }
}

// ---- Choose apps ----

private data class AppEntry(val label: String, val packageName: String, val icon: Drawable?)

@Composable
private fun AppsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var selected by remember { mutableStateOf(Prefs.selectedApps(context)) }
    // Sort order is frozen at entry: ticking an app must not make it
    // jump to the top under the user's finger. Ticked-first applies
    // again next time the page is opened.
    val sortSelected = remember { Prefs.selectedApps(context) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadApps(context) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopBar(title = "念哪些应用", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(4.dp))
            Text("打开开关的才会念", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索应用", color = Muted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink,
                    focusedBorderColor = BorderStrong,
                    unfocusedBorderColor = BorderStrong,
                    focusedContainerColor = SearchBg,
                    unfocusedContainerColor = SearchBg,
                    cursorColor = Silver
                )
            )
            Spacer(Modifier.height(8.dp))
        }

        val list = apps
        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Silver)
                    Spacer(Modifier.height(16.dp))
                    Text("正在读取应用列表，稍等一下", color = Muted, fontSize = 14.sp)
                }
            }
        } else {
            val filtered = list.filter {
                query.isBlank() || it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }.sortedWith(
                compareByDescending<AppEntry> { it.packageName in sortSelected }
                    .thenBy { it.label.lowercase() }
            )
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) "没有可勾选的应用"
                        else "没找到这个应用，换个名字试试",
                        color = Muted,
                        fontSize = 14.sp
                    )
                }
            }
            LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
                items(filtered, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (app.icon != null) {
                            AndroidView(
                                factory = { ctx -> ImageView(ctx) },
                                update = { it.setImageDrawable(app.icon) },
                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Spacer(Modifier.size(36.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            app.label,
                            color = Ink,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        QuietSwitch(
                            checked = app.packageName in selected,
                            onCheckedChange = { checked ->
                                Prefs.setAppSelected(context, app.packageName, checked)
                                selected = Prefs.selectedApps(context)
                            }
                        )
                    }
                    HorizontalDivider(color = Line, thickness = 1.dp)
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

// Short-lived cache: re-entering the choose-apps page within a
// minute reuses the list instead of re-enumerating every app and
// icon. A newly installed app appears on the next entry after that.
private var cachedApps: List<AppEntry>? = null
private var cachedAppsAt = 0L

private fun loadApps(context: Context): List<AppEntry> {
    val now = System.currentTimeMillis()
    cachedApps?.let { if (now - cachedAppsAt < 60_000L) return it }
    val pm = context.packageManager
    val ticked = Prefs.selectedApps(context)
    val result = pm.getInstalledApplications(0)
        .filter { info ->
            info.packageName != context.packageName &&
                ((info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                    pm.getLaunchIntentForPackage(info.packageName) != null ||
                    // Already ticked system apps stay visible so they
                    // can be unticked even without a launcher entry.
                    info.packageName in ticked)
        }
        .map { info ->
            AppEntry(
                label = pm.getApplicationLabel(info).toString(),
                packageName = info.packageName,
                icon = try {
                    pm.getApplicationIcon(info)
                } catch (e: Exception) {
                    null
                }
            )
        }
        .distinctBy { it.packageName }
    cachedApps = result
    cachedAppsAt = now
    return result
}

// ---- Settings ----

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(26.dp))
    Text(
        text,
        color = Muted,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 2.sp
    )
    Spacer(Modifier.height(8.dp))
    HorizontalDivider(color = BorderStrong, thickness = 1.dp)
}

@Composable
private fun SettingsScreen(
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenTutorial: () -> Unit,
    onCheckUpdate: () -> Unit,
    themeMode: Int,
    onThemeMode: (Int) -> Unit
) {
    val context = LocalContext.current
    var readMode by remember { mutableStateOf(Prefs.readMode(context)) }
    var maxLength by remember { mutableStateOf(Prefs.maxLength(context)) }
    var ignoreWords by remember { mutableStateOf(Prefs.ignoreWords(context)) }
    var screenOnSpeak by remember { mutableStateOf(Prefs.screenOnSpeak(context)) }
    var silentNoSpeak by remember { mutableStateOf(Prefs.silentNoSpeak(context)) }
    var dndNoSpeak by remember { mutableStateOf(Prefs.dndNoSpeak(context)) }
    var quietEnabled by remember { mutableStateOf(Prefs.quietEnabled(context)) }
    var quietStart by remember { mutableStateOf(Prefs.quietStart(context)) }
    var quietEnd by remember { mutableStateOf(Prefs.quietEnd(context)) }
    var dedupe by remember { mutableStateOf(Prefs.dedupe(context)) }
    var skipGroup by remember { mutableStateOf(Prefs.skipGroupSummary(context)) }
    var duckMusic by remember { mutableStateOf(Prefs.duckMusic(context)) }
    var shakeLevel by remember { mutableStateOf(Prefs.shakeLevel(context)) }
    var notificationSwitch by remember {
        mutableStateOf(Prefs.notificationSwitch(context))
    }
    // Android 13+: turning 通知栏开关 on asks for the notification
    // permission first. Refused: the switch bounces back off.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            notificationSwitch = true
            Prefs.setNotificationSwitch(context, true)
            NotificationSwitch.refresh(context)
        } else {
            notificationSwitch = false
            Prefs.setNotificationSwitch(context, false)
            Toast.makeText(
                context,
                "没给通知权限，通知栏开关开不了",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    var dialog by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopBar(title = "设置", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "问题反馈",
                subtitle = "不好使、想提建议，点这里去互助专区发帖",
                value = "",
                onClick = {
                    openUrl(context, "https://dustan.lovable.app/vip?forum=1")
                }
            )
            SectionTitle("念什么")
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "念多少",
                subtitle = "念全部内容，还是只说谁发来的",
                value = if (readMode == 1) "只报是谁发的" else "全部",
                onClick = { dialog = "readMode" }
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "长消息只念开头",
                subtitle = "消息太长时，只念前面这么多字",
                value = if (maxLength == 0) "不限制" else "$maxLength 字",
                onClick = { dialog = "maxLength" }
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "不想听的词",
                subtitle = "消息里有这些词，就不念",
                value = if (ignoreWords.isBlank()) "未设置" else "已设置",
                onClick = { dialog = "ignoreWords" }
            )

            SectionTitle("什么时候念")
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "亮屏时也念",
                subtitle = "关掉后，你正看着手机时它不出声",
                checked = screenOnSpeak,
                onCheckedChange = {
                    screenOnSpeak = it
                    Prefs.setScreenOnSpeak(context, it)
                }
            )
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "静音时不念",
                subtitle = "手机调成静音或震动时，它也不出声",
                checked = silentNoSpeak,
                onCheckedChange = {
                    silentNoSpeak = it
                    Prefs.setSilentNoSpeak(context, it)
                }
            )
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "勿扰时不念",
                subtitle = "手机开了勿扰或开车模式时不出声",
                checked = dndNoSpeak,
                onCheckedChange = {
                    dndNoSpeak = it
                    Prefs.setDndNoSpeak(context, it)
                }
            )
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "夜里不打扰",
                subtitle = "睡觉时间不念，免得吵醒你",
                checked = quietEnabled,
                onCheckedChange = {
                    quietEnabled = it
                    Prefs.setQuietEnabled(context, it)
                }
            )
            if (quietEnabled) {
                NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                    title = "不打扰时段",
                    subtitle = if (Logic.quietWindowValid(quietStart, quietEnd)) {
                        "${formatMinute(quietStart)} 到 ${formatMinute(quietEnd)}"
                    } else {
                        "开始和结束一样，不会生效，请改一下"
                    },
                    value = "",
                    onClick = { dialog = "quietTime" }
                )
            }

            SectionTitle("少打扰")
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "重复的只念一次",
                subtitle = "同一条消息来好几遍，只念一遍",
                checked = dedupe,
                onCheckedChange = {
                    dedupe = it
                    Prefs.setDedupe(context, it)
                }
            )
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "合并通知不念",
                subtitle = "好几条消息叠在一起的那种，不念",
                checked = skipGroup,
                onCheckedChange = {
                    skipGroup = it
                    Prefs.setSkipGroupSummary(context, it)
                }
            )

            SectionTitle("声音")
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "语速和嗓音",
                subtitle = "念得快慢、用什么声音，在手机设置里改",
                value = "",
                onClick = { openTtsSettings(context) }
            )
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "念的时候压低音乐",
                subtitle = "念的时候把歌声放小，念完恢复",
                checked = duckMusic,
                onCheckedChange = {
                    duckMusic = it
                    Prefs.setDuckMusic(context, it)
                    SpeakEngine.refreshSettings(context)
                }
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "摇一摇的力度",
                subtitle = "晃手机停不下来就调高，老误停就调低",
                value = shakeLevelLabel(shakeLevel),
                onClick = { dialog = "shakeLevel" }
            )

            SectionTitle("外观")
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "主题",
                subtitle = "白天浅色、晚上深色，或者固定一种",
                value = themeModeLabel(themeMode),
                onClick = { dialog = "themeMode" }
            )

            SectionTitle("其他")
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "使用教程",
                subtitle = "第一次用？照着一步一步来，不用懂手机",
                value = "",
                onClick = onOpenTutorial
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "最近的通知",
                subtitle = "哪条没念、为什么没念，在这里看",
                value = "",
                onClick = onOpenHistory
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "保活引导",
                subtitle = "免得手机把 DustSpeak 停掉，停了就不念了",
                value = "",
                onClick = { dialog = "keepAlive" }
            )
            SwitchRow(rowHeight = 68, titleSize = 16, descSize = 12,
                title = "通知栏开关",
                subtitle = "下拉通知栏里显示一条，可以直接暂停或继续朗读",
                checked = notificationSwitch,
                onCheckedChange = { wantOn ->
                    if (!wantOn) {
                        notificationSwitch = false
                        Prefs.setNotificationSwitch(context, false)
                        NotificationSwitch.refresh(context)
                    } else if (NotificationSwitch.hasPermission(context)) {
                        notificationSwitch = true
                        Prefs.setNotificationSwitch(context, true)
                        NotificationSwitch.refresh(context)
                    } else {
                        // Stay off until the user grants it.
                        notificationPermissionLauncher.launch(
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                    }
                }
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "检查更新",
                subtitle = "点一下看看有没有新版",
                value = UpdateChecker.currentVersion(context),
                onClick = onCheckUpdate
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "官方网站",
                subtitle = "用浏览器打开 DustSpeak 官网",
                value = "",
                onClick = { openOfficialWebsite(context) }
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "关于",
                subtitle = "基于开源项目 Voice Notify",
                value = "",
                onClick = onOpenAbout
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "我们的开源应用",
                subtitle = "DustSkip · DustGo · DustOra 免费开源",
                value = "",
                onClick = { dialog = "openApps" }
            )
            Spacer(Modifier.height(36.dp))
        }
    }

    when (dialog) {
        "readMode" -> ChoiceDialog(
            title = "念多少",
            options = listOf("全部内容", "只报是谁发的"),
            selectedIndex = readMode,
            onDismiss = { dialog = null },
            onPick = {
                readMode = it
                Prefs.setReadMode(context, it)
                dialog = null
            }
        )

        "maxLength" -> {
            val options = listOf(30, 60, 100, 200, 0)
            ChoiceDialog(
                title = "长消息只念开头",
                options = options.map { if (it == 0) "不限制" else "$it 字" },
                selectedIndex = options.indexOf(maxLength).coerceAtLeast(0),
                onDismiss = { dialog = null },
                onPick = {
                    maxLength = options[it]
                    Prefs.setMaxLength(context, maxLength)
                    dialog = null
                }
            )
        }

        "themeMode" -> ChoiceDialog(
            title = "主题",
            options = listOf("跟随系统", "浅色", "深色"),
            selectedIndex = themeMode,
            onDismiss = { dialog = null },
            onPick = {
                onThemeMode(it)
                dialog = null
            }
        )

        "shakeLevel" -> ChoiceDialog(
            title = "摇一摇的力度",
            options = listOf("低", "中", "高"),
            selectedIndex = shakeLevel,
            onDismiss = { dialog = null },
            onPick = {
                shakeLevel = it
                Prefs.setShakeLevel(context, it)
                dialog = null
            }
        )

        "ignoreWords" -> IgnoreWordsDialog(
            initial = ignoreWords,
            onDismiss = { dialog = null },
            onSave = {
                ignoreWords = it
                Prefs.setIgnoreWords(context, it)
                dialog = null
            }
        )

        "keepAlive" -> KeepAliveDialog(onDismiss = { dialog = null })

        "openApps" -> OpenAppsDialog(onDismiss = { dialog = null })

        "quietTime" -> QuietTimeDialog(
            startMinute = quietStart,
            endMinute = quietEnd,
            onDismiss = { dialog = null },
            onSave = { start, end ->
                quietStart = start
                quietEnd = end
                Prefs.setQuietStart(context, start)
                Prefs.setQuietEnd(context, end)
                dialog = null
            }
        )
    }
}

private fun themeModeLabel(mode: Int): String = when (mode) {
    1 -> "浅色"
    2 -> "深色"
    else -> "跟随系统"
}

private fun shakeLevelLabel(level: Int): String = when (level) {
    0 -> "低"
    2 -> "高"
    else -> "中"
}

private fun formatMinute(minuteOfDay: Int): String =
    String.format(Locale.CHINA, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

private fun openTtsSettings(context: Context) {
    val candidates = listOf(
        Intent("com.android.settings.TTS_SETTINGS"),
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (e: Exception) {
            // Try the next candidate.
        }
    }
}

/** Per-app state inside the 我们的开源应用 dialog. */
private data class OpenAppUiState(
    val checking: Boolean = true,
    val latest: OpenApps.Latest? = null,
    val latestUnknown: Boolean = false,
    val installedVersion: String? = null,
    val downloading: Boolean = false,
    /** Cancel pressed, old download still winding down; the
     *  button stays shut until it has fully ended. */
    val cancelling: Boolean = false,
    /** Full pre-install check running on IO. */
    val verifying: Boolean = false,
    val progress: Int = -1,
    val readyFile: java.io.File? = null,
    val message: String = ""
)

/**
 * 我们的开源应用: one card per sibling app, formal introduction,
 * latest formal version resolved dynamically (never hardcoded;
 * unconfirmed is said plainly), download in-app with progress,
 * verified before the installer, cancel/failure/retry covered.
 * Closing the dialog cancels any download still running.
 */
@Composable
private fun OpenAppsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var states by remember {
        mutableStateOf(OpenApps.APPS.associate { it.id to OpenAppUiState() })
    }
    val handles = remember {
        mutableMapOf<String, UpdateChecker.DownloadHandle>()
    }
    val jobs = remember { mutableMapOf<String, Job>() }
    // Generation per app: progress/completion callbacks from a
    // cancelled download carry an old generation and are dropped,
    // so they cannot revive a cancelled state.
    val generations = remember { mutableMapOf<String, Int>() }

    fun update(id: String, change: (OpenAppUiState) -> OpenAppUiState) {
        states = states + (id to change(states[id] ?: OpenAppUiState()))
    }

    fun installedVersion(pkg: String): String? = try {
        context.packageManager.getPackageInfo(pkg, 0).versionName
    } catch (e: Exception) {
        null
    }

    fun checkLatest(app: OpenApps.OpenApp) {
        if (states[app.id]?.downloading == true) return
        update(app.id) {
            it.copy(
                checking = true, latestUnknown = false, message = "",
                installedVersion = installedVersion(app.pkg)
            )
        }
        scope.launch {
            val latest = withContext(Dispatchers.IO) {
                OpenApps.fetchLatest(app)
            }
            // Clean other-version packages, then a cached current
            // package is reused only after the full check (size,
            // sha256, package, version, pinned signer).
            var ready: java.io.File? = null
            if (latest != null) {
                ready = withContext(Dispatchers.IO) {
                    val fileName = "${app.repo}-${latest.version}.apk"
                    UpdateChecker.cleanOpenAppsCache(
                        context, setOf(fileName), listOf(app.repo)
                    )
                    val cached = java.io.File(
                        java.io.File(context.cacheDir, "openapps"), fileName
                    )
                    val info = UpdateChecker.ReleaseInfo(
                        version = latest.version, notes = "",
                        apkUrl = latest.apkUrl,
                        mirrorUrl = latest.mirrorUrl,
                        fileSize = latest.fileSize,
                        sha256 = latest.sha256,
                        chunks = latest.chunks
                    )
                    if (cached.exists() && UpdateChecker.verifyFileFull(
                            context, cached, info,
                            app.pkg, latest.version, app.certSha256
                        )
                    ) {
                        cached
                    } else {
                        if (cached.exists()) cached.delete()
                        null
                    }
                }
            }
            update(app.id) {
                it.copy(
                    checking = false,
                    latest = latest,
                    latestUnknown = latest == null,
                    installedVersion = installedVersion(app.pkg),
                    readyFile = ready ?: it.readyFile
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        // Opening the dialog clears residual .part files and old
        // packages, skipping anything being downloaded; current
        // caches stay for the full-check reuse below.
        withContext(Dispatchers.IO) {
            val dir = java.io.File(context.cacheDir, "openapps")
            val keep = dir.listFiles()
                ?.filter { it.name.endsWith(".apk", ignoreCase = true) }
                ?.map { it.name }?.toSet() ?: emptySet()
            UpdateChecker.cleanOpenAppsCache(context, keep)
        }
        OpenApps.APPS.forEach { checkLatest(it) }
    }

    fun cancelDownload(app: OpenApps.OpenApp) {
        if (states[app.id]?.cancelling == true) return
        generations[app.id] = (generations[app.id] ?: 0) + 1
        // Disconnect only; cancelling the job would kill the
        // completion handler that reopens the button once the
        // old download has fully wound down.
        handles[app.id]?.cancel()
        update(app.id) {
            it.copy(cancelling = true, message = "正在取消…")
        }
    }

    fun cancelAllDownloads() {
        OpenApps.APPS.forEach { app ->
            generations[app.id] = (generations[app.id] ?: 0) + 1
            handles[app.id]?.cancel()
        }
    }

    fun installReady(app: OpenApps.OpenApp, ready: java.io.File? = null) {
        val file = ready ?: states[app.id]?.readyFile ?: return
        if (states[app.id]?.verifying == true) return
        if (!file.exists()) {
            update(app.id) {
                it.copy(readyFile = null, message = "下载文件不见了，重新下载吧。")
            }
            return
        }
        val latest = states[app.id]?.latest
        if (latest == null) {
            update(app.id) {
                it.copy(message = "未能确认最新版，检查网络后重试。")
            }
            return
        }
        val info = UpdateChecker.ReleaseInfo(
            version = latest.version, notes = "",
            apkUrl = latest.apkUrl,
            mirrorUrl = latest.mirrorUrl,
            fileSize = latest.fileSize, sha256 = latest.sha256,
            chunks = latest.chunks
        )
        update(app.id) { it.copy(verifying = true, message = "正在校验…") }
        scope.launch {
            // Same full check right before the installer (size,
            // sha256, package, version, pinned signer), on IO:
            // hashing an 87MB package on the main thread froze
            // the dialog and risked an ANR.
            val ok = withContext(Dispatchers.IO) {
                UpdateChecker.verifyFileFull(
                    context, file, info,
                    app.pkg, latest.version, app.certSha256
                )
            }
            if (!ok) {
                withContext(Dispatchers.IO) { file.delete() }
                update(app.id) {
                    it.copy(
                        verifying = false, readyFile = null,
                        message = "下载文件校验没通过，已删掉，重新下载吧。"
                    )
                }
                return@launch
            }
            update(app.id) { it.copy(verifying = false, message = "") }
            if (!UpdateChecker.canInstall(context)) {
                update(app.id) {
                    it.copy(message = "先允许 DustSpeak 安装应用，回来点「继续安装」。")
                }
                UpdateChecker.openInstallPermissionSettings(context)
                return@launch
            }
            if (!UpdateChecker.install(context, file)) {
                update(app.id) {
                    it.copy(message = "没能打开安装，稍后再试。")
                }
            }
        }
    }

    fun startDownload(app: OpenApps.OpenApp) {
        val state = states[app.id] ?: return
        val latest = state.latest ?: return
        if (state.downloading) return // repeat taps do nothing
        val generation = (generations[app.id] ?: 0) + 1
        generations[app.id] = generation
        val handle = UpdateChecker.DownloadHandle()
        handles[app.id] = handle
        update(app.id) {
            it.copy(
                downloading = true, cancelling = false, verifying = false,
                progress = 0, readyFile = null, message = ""
            )
        }
        jobs[app.id] = scope.launch {
            val info = UpdateChecker.ReleaseInfo(
                version = latest.version,
                notes = "",
                apkUrl = latest.apkUrl,
                mirrorUrl = latest.mirrorUrl,
                fileSize = latest.fileSize,
                sha256 = latest.sha256,
                chunks = latest.chunks
            )
            val file = withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()[Job]
                UpdateChecker.download(
                    context, info,
                    onProgress = { p ->
                        scope.launch(Dispatchers.Main) {
                            // Dropped when cancelled meanwhile:
                            // progress never revives the state.
                            if (generations[app.id] == generation &&
                                states[app.id]?.downloading == true &&
                                states[app.id]?.cancelling != true
                            ) {
                                update(app.id) { it.copy(progress = p) }
                            }
                        }
                    },
                    shouldContinue = {
                        !handle.cancelled.get() && job?.isActive != false
                    },
                    dirName = "openapps",
                    fileName = "${app.repo}-${latest.version}.apk",
                    handle = handle,
                    expectedPkg = app.pkg,
                    expectedVersion = latest.version,
                    pinnedCerts = app.certSha256
                )
            }
            // Cancelled while downloading: the old download has
            // now fully wound down, so only here does the button
            // reopen; starting again before this point used to
            // hit the single-writer gate and fail at once.
            if (generations[app.id] != generation) {
                update(app.id) {
                    it.copy(
                        downloading = false, cancelling = false,
                        progress = -1, message = "已取消下载。"
                    )
                }
                return@launch
            }
            val cancelled = handle.cancelled.get()
            update(app.id) {
                it.copy(
                    downloading = false,
                    progress = -1,
                    readyFile = file,
                    message = when {
                        file != null -> "下载好了，点「继续安装」。"
                        cancelled -> "已取消下载。"
                        else -> "下载没成功，检查网络再试一次。"
                    }
                )
            }
            if (file != null) installReady(app, file)
        }
    }

    AlertDialog(
        onDismissRequest = {
            cancelAllDownloads()
            onDismiss()
        },
        containerColor = Panel,
        title = {
            Text("我们的开源应用", color = Ink, fontFamily = FontFamily.Serif)
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "源代码在 GitHub 公开，无广告、无内购。",
                    color = Muted, fontSize = 13.sp
                )
                OpenApps.APPS.forEach { app ->
                    val state = states[app.id] ?: OpenAppUiState()
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(InnerCircle)
                            .border(1.dp, BorderStrong, RoundedCornerShape(18.dp))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(app.iconRes),
                                contentDescription = app.name,
                                modifier = Modifier.size(44.dp)
                                    .clip(RoundedCornerShape(11.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    when {
                                        state.checking -> app.name
                                        state.latest != null ->
                                            "${app.name} ${state.latest.version} · " +
                                                Logic.formatSizeMb(
                                                    state.latest.fileSize
                                                )
                                        else -> app.name
                                    },
                                    color = Ink, fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (state.checking) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "正在确认最新版…",
                                        color = Silver, fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            app.desc, color = Muted, fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        if (!state.checking &&
                            state.latest?.builtin == true
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "未能确认最新版，以下为内置正式版 " +
                                    "${state.latest.version} · " +
                                    Logic.formatSizeMb(state.latest.fileSize) +
                                    "，可下载安装。",
                                color = WarnRed, fontSize = 12.sp
                            )
                        } else if (!state.checking &&
                            state.installedVersion != null &&
                            state.latest != null &&
                            !Logic.isNewerVersion(
                                state.latest.version,
                                state.installedVersion
                            )
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "已安装 ${state.installedVersion}，已是最新版。",
                                color = Silver, fontSize = 12.sp
                            )
                        } else if (!state.checking &&
                            state.installedVersion != null
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "已安装 ${state.installedVersion}。",
                                color = Silver, fontSize = 12.sp
                            )
                        }
                        if (state.downloading) {
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(SwitchOffTrack)
                            ) {
                                if (state.progress >= 0) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(state.progress / 100f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Silver)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (state.progress >= 0) {
                                    "正在下载 ${state.progress}%"
                                } else {
                                    "正在下载，请稍等…"
                                },
                                color = Muted, fontSize = 13.sp
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            when {
                                state.cancelling -> OpenAppPill("正在取消…") {}
                                state.downloading -> OpenAppPill("取消下载") {
                                    cancelDownload(app)
                                }
                                state.readyFile != null -> {
                                    OpenAppPill("继续安装") { installReady(app) }
                                    Spacer(Modifier.width(8.dp))
                                    OpenAppPill("重新下载") { startDownload(app) }
                                }
                                state.checking -> OpenAppPill("确认中…") {}
                                state.latestUnknown -> OpenAppPill("重试") {
                                    checkLatest(app)
                                }
                                state.latest?.builtin == true -> {
                                    OpenAppPill("下载") { startDownload(app) }
                                    Spacer(Modifier.width(8.dp))
                                    OpenAppPill("重试") { checkLatest(app) }
                                }
                                state.installedVersion != null &&
                                    state.latest != null &&
                                    !Logic.isNewerVersion(
                                        state.latest.version,
                                        state.installedVersion
                                    ) -> OpenAppPill("重新下载") {
                                    startDownload(app)
                                }
                                state.installedVersion != null ->
                                    OpenAppPill("更新") { startDownload(app) }
                                else -> OpenAppPill("下载") { startDownload(app) }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "查看源码", color = Muted, fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        openUrl(context, app.sourceUrl)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                            )
                        }
                        if (state.message.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(state.message, color = Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                cancelAllDownloads()
                onDismiss()
            }) { Text("关闭", color = Muted) }
        }
    )
}

@Composable
private fun OpenAppPill(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.heightIn(min = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, BorderStrong, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Ink, fontSize = 14.sp)
    }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(title, color = Ink, fontFamily = FontFamily.Serif) },
        text = {
            Column {
                options.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onPick(index) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(option, color = Ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (index == selectedIndex) {
                            Text("已选", color = Silver, fontSize = 13.sp)
                        }
                    }
                    if (index < options.lastIndex) {
                        HorizontalDivider(color = Line, thickness = 1.dp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Muted) }
        }
    )
}

@Composable
private fun IgnoreWordsDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("不想听的词", color = Ink, fontFamily = FontFamily.Serif) },
        text = {
            Column {
                Text(
                    "带这些词的通知不念。多个词用逗号隔开，英文短语可以带空格。",
                    color = Muted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("例如：广告，优惠，limited offer", color = Muted) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ink,
                        unfocusedTextColor = Ink,
                        focusedBorderColor = Silver,
                        unfocusedBorderColor = Line,
                        cursorColor = Silver
                    )
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }) { Text("保存", color = Silver) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Muted) }
        }
    )
}

@Composable
private fun QuietTimeDialog(
    startMinute: Int,
    endMinute: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit
) {
    var start by remember { mutableStateOf(startMinute) }
    var end by remember { mutableStateOf(endMinute) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("夜里不打扰", color = Ink, fontFamily = FontFamily.Serif) },
        text = {
            Column {
                if (!Logic.quietWindowValid(start, end)) {
                    Text(
                        "开始和结束一样，这段时间不会生效，请改一下。",
                        color = Amber,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Text("开始", color = Muted, fontSize = 13.sp)
                TimeStepper(minuteOfDay = start, onChange = { start = it })
                Spacer(Modifier.height(16.dp))
                Text("结束", color = Muted, fontSize = 13.sp)
                TimeStepper(minuteOfDay = end, onChange = { end = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(start, end) }) { Text("保存", color = Silver) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Muted) }
        }
    )
}

@Composable
private fun TimeStepper(minuteOfDay: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TextButton(onClick = { onChange((minuteOfDay - 30 + 1440) % 1440) }) {
            Text("提前半小时", color = Silver)
        }
        Text(formatMinute(minuteOfDay), color = Ink, fontSize = 20.sp)
        TextButton(onClick = { onChange((minuteOfDay + 30) % 1440) }) {
            Text("推迟半小时", color = Silver)
        }
    }
}

// ---- Recent notifications ----

@Composable
private fun HistoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // 打开记录页时清理一次：超过 24 小时的记录从存储里删掉。
    var entries by remember {
        Prefs.pruneOldRecords(context)
        mutableStateOf(Prefs.history(context))
    }
    var confirmClear by remember { mutableStateOf(false) }
    // Stay current while the page is open: new notifications and
    // real outcomes (finished / stopped / failed) appear in place.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            val fresh = Prefs.history(context)
            if (fresh != entries) entries = fresh
        }
    }
    val format = remember { SimpleDateFormat("MM月dd日 HH:mm", Locale.CHINA) }
    Column(modifier = Modifier.fillMaxSize()) {
        TopBar(title = "最近的通知", onBack = onBack)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "只保留 24 小时，仅存在本机",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { confirmClear = true },
                enabled = entries.isNotEmpty()
            ) {
                Text(
                    "清空",
                    color = if (entries.isNotEmpty()) Silver else Faint,
                    fontSize = 14.sp
                )
            }
        }
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("还没有记录", color = Muted, fontSize = 14.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
                items(entries) { entry ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                entry.appLabel,
                                color = Ink,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                format.format(Date(entry.atMillis)),
                                color = Muted,
                                fontSize = 12.sp
                            )
                        }
                        val detail = listOf(entry.title, entry.body)
                            .filter { it.isNotBlank() }.joinToString("：")
                        if (detail.isNotEmpty()) {
                            Spacer(Modifier.height(3.dp))
                            Text(detail, color = Muted, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            entry.result,
                            color = if (entry.result == "已朗读") Silver else Muted,
                            fontSize = 13.sp
                        )
                    }
                    HorizontalDivider(color = Line, thickness = 1.dp)
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Panel,
            title = { Text("清空记录？", color = Ink, fontFamily = FontFamily.Serif) },
            text = {
                Text(
                    "最近的通知记录会全部删掉，删了就找不回来了。",
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.clearHistory(context)
                    entries = emptyList()
                    confirmClear = false
                }) {
                    Text("清空", color = Silver)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("取消", color = Muted)
                }
            }
        )
    }
}


// ---- Foolproof tutorial ----

/**
 * Step-by-step tutorial in plain words. Never assume the user knows
 * phones: every step says exactly where to tap, and steps that can
 * jump straight to the right page carry a button that does.
 */
@Composable
private fun TutorialScreen(
    onBack: () -> Unit,
    onOpenApps: () -> Unit,
    onGoHome: () -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize()) {
        TopBar(title = "使用教程", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                "不用懂手机，照着下面一步一步来。做完一步，再做下一步。",
                color = Muted,
                fontSize = 16.sp,
                lineHeight = 24.sp
            )
            Spacer(Modifier.height(20.dp))

            TutorialStep(
                number = "1",
                title = "先解除设置限制",
                body = "点下面这个按钮，会打开 DustSpeak 的应用信息页。" +
                    "看页面右上角，点「更多」（有的手机是三个点），" +
                    "再点「解除设置限制」。\n" +
                    "右上角暂时没有这个选项，就先做第二步；系统提示受限后，再回来做第一步。",
                buttonText = "去应用信息解除限制",
                onButton = { openAppDetailsSettings(context) }
            )
            Text(
                "微信里要先开通知详情：微信 → 我 → 设置 → 新消息通知 → 通知显示消息详情。" +
                    "不开的话，只能念‘收到一条消息’。",
                color = Ink,
                fontSize = 16.sp,
                lineHeight = 25.sp
            )
            Spacer(Modifier.height(16.dp))
            TutorialStep(
                number = "2",
                title = "开启通知权限",
                body = "点下面这个按钮，会打开一个应用列表。" +
                    "在列表里找到 DustSpeak，点它，把「允许」打开。" +
                    "手机要是问你确不确定，点确定。\n" +
                    "这一步最重要：不开这个权限，DustSpeak 看不到通知，什么都念不了。",
                buttonText = "去开启通知权限",
                onButton = { openNotificationAccessSettings(context) }
            )
            TutorialStep(
                number = "3",
                title = "勾选要念的应用",
                body = "点下面这个按钮，打开应用列表。想念哪个应用，就把哪个应用右边的开关打开。" +
                    "比如想念微信，就找到微信，把开关打开。\n" +
                    "没打开开关的应用，来了消息也不会念。默认全是关的，所以这一步不能省。",
                buttonText = "去勾选应用",
                onButton = onOpenApps
            )
            TutorialStep(
                number = "4",
                title = "试听一下，确认有声音",
                body = "回到首页，点最下面那个「试听一条」按钮。" +
                    "听见说话，就说明声音没问题。\n" +
                    "听不见声音，先把手机音量调大，再点一次。",
                buttonText = "回首页点试听",
                onButton = onGoHome
            )
            TutorialStep(
                number = "5",
                title = "锁屏测试",
                body = "按电源键把手机锁屏、黑屏。" +
                    "让家人朋友给你发一条微信（发你勾选的那个应用）。" +
                    "手机黑着屏自己念出来，就全对了。\n" +
                    "以后开车、做饭、手忙的时候，来消息它都会念给你听。",
                buttonText = null,
                onButton = null
            )
            TutorialStep(
                number = "6",
                title = "念的时候怎么让它停",
                body = "三个办法，哪个顺手用哪个：\n" +
                    "一、点首页中间那个大圆圈。\n" +
                    "二、拿起手机晃一下。\n" +
                    "三、按一下音量键（音量加、音量减都行）。" +
                    "音量已到最大或最小时，按键停不了，可以晃一下。\n" +
                    "点一下、晃一下、按音量键，停的只是正在念的这一条，后面排队的还会接着念。" +
                    "排队的也不想听了，就长按首页大圆圈，正在念的和排队的全部停下。",
                buttonText = null,
                onButton = null
            )
            TutorialStep(
                number = "7",
                title = "不念了怎么办",
                body = "别慌，按顺序一项一项看：\n" +
                    "一、通知权限开没开？回首页看最下面一行，写「已开启」才对。没开就重做第 1、2 步。\n" +
                    "二、应用勾没勾？首页「念哪些应用」右边要是 0 个，就是没勾，重做第 3 步。\n" +
                    "三、大圆圈写的是「朗读中」还是「已暂停」？已暂停就点一下圆圈。\n" +
                    "四、手机是不是静音或震动？是的话它不出声，把铃声打开。\n" +
                    "五、是不是夜里不打扰的时间？设置里看「夜里不打扰」开没开。\n" +
                    "六、音量是不是太小？把媒体音量调大，再点「试听一条」听听。\n" +
                    "都看过了还不念，去设置里点「最近的通知」，里面写了每条为什么没念。",
                buttonText = "去勾选应用",
                onButton = onOpenApps
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "都做完了，以后来消息就念给你听了。",
                color = Muted,
                fontSize = 16.sp,
                lineHeight = 24.sp
            )
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun TutorialStep(
    number: String,
    title: String,
    body: String,
    buttonText: String?,
    onButton: (() -> Unit)?
) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Panel)
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(30.dp).clip(CircleShape).background(AmberFill),
                contentAlignment = Alignment.Center
            ) {
                Text(number, color = OnAmber, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                title,
                color = Ink,
                fontSize = 19.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(body, color = Ink, fontSize = 16.sp, lineHeight = 25.sp)
        if (buttonText != null && onButton != null) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier.fillMaxWidth().height(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmberFill)
                    .clickable { onButton() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    buttonText,
                    color = OnAmber,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

// ---- About ----

@Composable
private fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize()) {
        TopBar(title = "关于", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
        ) {
            Spacer(Modifier.height(28.dp))
            Text(
                "DustSpeak",
                color = Ink,
                fontSize = 26.sp,
                fontFamily = FontFamily.Serif
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "版本 ${UpdateChecker.currentVersion(context)}",
                color = Muted,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(24.dp))
            Text(
                "来通知就念给你听。只念你勾选的应用，其他一律安静。",
                color = Ink,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(12.dp))
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "官方网站",
                subtitle = "dustan.lovable.app",
                value = "",
                onClick = { openOfficialWebsite(context) }
            )
            NavRow(rowHeight = 68, titleSize = 16, descSize = 12, valueSize = 13,
                title = "开源仓库",
                subtitle = "github.com/15482105zl-wq/DustSpeak",
                value = "",
                onClick = {
                    openUrl(
                        context,
                        "https://github.com/15482105zl-wq/DustSpeak"
                    )
                }
            )
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Line, thickness = 1.dp)
            Spacer(Modifier.height(24.dp))
            Text("基于开源项目 Voice Notify", color = Ink, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Voice Notify 由 Mark Injerd 开发，版权所有 2011-2025，" +
                    "按 Apache License 2.0 开源。DustSpeak 在其通知朗读" +
                    "思路与摇一摇停止等做法的基础上重新实现，许可证全文见" +
                    "仓库中的 LICENSE 文件。",
                color = Muted,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(36.dp))
        }
    }
}
