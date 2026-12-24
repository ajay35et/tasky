package com.example.ui.overlay

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.ColorDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.MuteStorage
import com.example.data.preference.SnoozeStorage
import com.example.receiver.TaskAlarmReceiver
import com.example.receiver.TaskAlarmScheduler
import com.example.ui.components.CategoryIcon
import com.example.ui.components.categoryColorFor
import com.example.ui.components.isKnownCategory
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelGreen
import com.example.ui.theme.PastelInk
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.TaskyCardDark
import com.example.ui.theme.TaskyCardSubtleDark
import com.example.ui.theme.TaskyInkDark
import com.example.ui.theme.TaskyMutedDark
import com.example.ui.theme.TaskyOutlineDark
import com.example.ui.theme.TaskyPurple
import com.example.ui.theme.TaskyPurpleLight
import com.example.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class OverlayReminderPayload(
    val taskId: Int,
    val title: String,
    val category: String?,
    val startTimeMillis: Long,
    val endTimeMillis: Long = 0L,
    val hasTime: Boolean = false,
    val attemptCount: Int = 1,
    val triggerInstanceId: Long = 0L
)

private enum class OverlayActionState {
    IDLE,
    COMPLETING,
    SNOOZING,
    IGNORING,
    DISMISSING
}

class ReminderOverlayActivity : ComponentActivity() {

    companion object {
        private const val TAG = "ReminderOverlayActivity"
        internal const val BURN_IN_SHIFT_INTERVAL_MS = 60_000L
        internal const val INACTIVITY_TIMEOUT_MS = 60_000L
    }

    private val reminderQueue = mutableStateListOf<OverlayReminderPayload>()
    private var isLockedOrScreenOff by mutableStateOf(false)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var fadeOutJob: Job? = null

    private val closeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == TaskAlarmScheduler.ACTION_CLOSE_OVERLAY) {
                if (intent.getBooleanExtra(TaskAlarmScheduler.EXTRA_CLOSE_ALL, false)) {
                    stopAlarmFeedback(fadeOut = false)
                    reminderQueue.clear()
                    finish()
                    return
                }
                val closeTaskId = intent.getIntExtra("TASK_ID", -1)
                if (closeTaskId != -1) {
                    reminderQueue.removeAll { it.taskId == closeTaskId }
                    if (reminderQueue.isEmpty()) {
                        stopAlarmFeedback(fadeOut = false)
                        finish()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AppActiveStorage.isActive(this) || MuteStorage.isMuted(this)) {
            finish()
            return
        }
        isLockedOrScreenOff = isDeviceLockedOrScreenOff()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )
        configureLockScreenWindow(isLockedOrScreenOff)
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )

        ContextCompat.registerReceiver(
            this,
            closeReceiver,
            IntentFilter(TaskAlarmScheduler.ACTION_CLOSE_OVERLAY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        extractPayload(intent)?.let { payload ->
            if (payload.endTimeMillis <= 0L || System.currentTimeMillis() <= payload.endTimeMillis) {
                reminderQueue.add(payload)
            }
        }

        if (reminderQueue.isNotEmpty()) {
            startAlarmFeedback(intent)
        }

        setContent {
            MyApplicationTheme(theme = "DARK") {
                val activeReminder = reminderQueue.firstOrNull()
                if (activeReminder == null) {
                    LaunchedEffect(Unit) { finish() }
                } else {
                    val queuedExtraCount = (reminderQueue.size - 1).coerceAtLeast(0)
                    ReminderOverlayScreen(
                        reminder = activeReminder,
                        queuedExtraCount = queuedExtraCount,
                        isLockedOrScreenOff = isLockedOrScreenOff,
                        onComplete = { payload ->
                            stopAlarmFeedback(fadeOut = false)
                            NotificationManagerCompat.from(this).cancel(payload.taskId)
                            TaskAlarmScheduler.cancelTaskNotification(this, payload.taskId)
                            TaskAlarmScheduler.markTaskAnswered(this, payload.taskId)
                            sendReceiverAction(TaskAlarmReceiver.ACTION_COMPLETE, payload.taskId)
                        },
                        onSnooze = { payload ->
                            stopAlarmFeedback(fadeOut = false)
                            NotificationManagerCompat.from(this).cancel(payload.taskId)
                            TaskAlarmScheduler.cancelTaskNotification(this, payload.taskId)
                            TaskAlarmScheduler.markTaskAnswered(this, payload.taskId)
                            sendReceiverAction(
                                action = TaskAlarmReceiver.ACTION_SNOOZE,
                                taskId = payload.taskId,
                                snoozeMinutes = 10
                            )
                        },
                        onIgnore = { payload ->
                            stopAlarmFeedback(fadeOut = false)
                            NotificationManagerCompat.from(this).cancel(payload.taskId)
                            TaskAlarmScheduler.cancelTaskNotification(this, payload.taskId)
                            TaskAlarmScheduler.markTaskAnswered(this, payload.taskId)
                            sendReceiverAction(TaskAlarmReceiver.ACTION_IGNORE, payload.taskId)
                        },
                        onExpiredEndTime = { payload ->
                            stopAlarmFeedback(fadeOut = false)
                            SnoozeStorage.clearSnooze(this, payload.taskId)
                            SnoozeStorage.clearAttemptCount(this, payload.taskId)
                            TaskAlarmScheduler.cancelTaskNotification(this, payload.taskId)
                            TaskAlarmScheduler.markTaskAnswered(this, payload.taskId)
                            reminderQueue.removeAll { it.taskId == payload.taskId }
                            if (reminderQueue.isEmpty()) {
                                finish()
                            }
                        },
                        onFinishedStep = {
                            if (reminderQueue.isNotEmpty()) {
                                reminderQueue.removeAt(0)
                            }
                            if (reminderQueue.isEmpty()) {
                                stopAlarmFeedback(fadeOut = false)
                                finish()
                            }
                        },
                        onDismissAll = {
                            stopAlarmFeedback(fadeOut = false)
                            reminderQueue.clear()
                            finish()
                        },
                        onInactivityTimeout = { payload ->
                            handleInactivityTimeout(payload)
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        stopAlarmFeedback(fadeOut = false)
        try {
            unregisterReceiver(closeReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!AppActiveStorage.isActive(this) || MuteStorage.isMuted(this)) {
            stopAlarmFeedback(fadeOut = false)
            reminderQueue.clear()
            finish()
            return
        }
        setIntent(intent)
        isLockedOrScreenOff = isDeviceLockedOrScreenOff()
        configureLockScreenWindow(isLockedOrScreenOff)
        extractPayload(intent)?.let { payload ->
            if (payload.endTimeMillis > 0L && System.currentTimeMillis() > payload.endTimeMillis) {
                return@let
            }
            val existingIdx = reminderQueue.indexOfFirst { it.taskId == payload.taskId }
            if (existingIdx == -1) {
                reminderQueue.add(payload)
            } else {
                reminderQueue[existingIdx] = payload
            }
            startAlarmFeedback(intent)
        }
    }

    private fun extractPayload(intent: Intent?): OverlayReminderPayload? {
        if (intent == null) return null
        val taskId = intent.getIntExtra("TASK_ID", -1)
        if (taskId == -1) return null
        val title = intent.getStringExtra("TASK_TITLE") ?: "Task Reminder"
        val category = intent.getStringExtra("TASK_CATEGORY")
        val startTime = intent.getLongExtra("TASK_START_TIME", System.currentTimeMillis())
        val endTime = intent.getLongExtra("TASK_END_TIME", 0L)
        val hasTime = intent.getBooleanExtra("TASK_HAS_TIME", false)
        val attemptCount = intent.getIntExtra("ATTEMPT_COUNT", 1).coerceAtLeast(1)
        val triggerInstanceId = intent.getLongExtra("TRIGGER_INSTANCE_ID", System.currentTimeMillis())
        return OverlayReminderPayload(
            taskId = taskId,
            title = title,
            category = category,
            startTimeMillis = if (startTime > 0L) startTime else System.currentTimeMillis(),
            endTimeMillis = endTime,
            hasTime = hasTime,
            attemptCount = attemptCount,
            triggerInstanceId = triggerInstanceId
        )
    }

    private fun sendReceiverAction(action: String, taskId: Int, snoozeMinutes: Int? = null) {
        val intent = Intent(this, TaskAlarmReceiver::class.java).apply {
            this.action = action
            putExtra("TASK_ID", taskId)
            if (snoozeMinutes != null) {
                putExtra("SNOOZE_MINUTES", snoozeMinutes)
            }
        }
        sendBroadcast(intent)
    }

    private fun isDeviceLockedOrScreenOff(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return (km?.isKeyguardLocked == true) || (pm?.isInteractive == false)
    }

    private fun startAlarmFeedback(intent: Intent?) {
        // Always respect DND / silent mode live so the overlay stays completely silent when active.
        val dndActive = TaskAlarmReceiver.isDndOrSilentActive(this)
        if (dndActive || MuteStorage.isMuted(this)) {
            Log.d(TAG, "DND or silent/mute is active; showing overlay completely silently")
            stopAlarmFeedback(fadeOut = false)
            return
        }

        val soundPref = intent?.getStringExtra("TASK_SOUND") ?: "DEFAULT"
        val shouldVibrate = intent?.getBooleanExtra("VIBRATE", true) ?: true

        stopAlarmFeedback(fadeOut = false)

        if (shouldVibrate) {
            try {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                vibrator = vib
                val pattern = longArrayOf(0, 500, 400, 500, 900)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vib?.vibrate(pattern, 0)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not start overlay vibration", e)
            }
        }

        // Loop audio in the overlay only for continuous alarm/ringtone reminders; default chimes play once via notification.
        val shouldLoopAudio = soundPref == "ALARM" || soundPref == "RINGTONE"
        if (shouldLoopAudio) {
            val uri = when (soundPref) {
                "ALARM" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                "RINGTONE" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                else -> null
            } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

            if (uri != null) {
                try {
                    val isAlarm = soundPref == "ALARM"
                    mediaPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .setUsage(
                                    if (isAlarm) AudioAttributes.USAGE_ALARM
                                    else AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                                )
                                .build()
                        )
                        setDataSource(this@ReminderOverlayActivity, uri)
                        isLooping = true
                        prepare()
                        start()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not start overlay alarm audio", e)
                    releaseMediaPlayer()
                }
            }
        }
    }

    private fun stopAlarmFeedback(fadeOut: Boolean, onComplete: (() -> Unit)? = null) {
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null

        fadeOutJob?.cancel()
        fadeOutJob = null

        val mp = mediaPlayer
        if (mp == null) {
            onComplete?.invoke()
            return
        }

        if (fadeOut) {
            fadeOutJob = lifecycleScope.launch {
                try {
                    val steps = 6
                    for (i in steps downTo 0) {
                        val vol = i.toFloat() / steps
                        mp.setVolume(vol, vol)
                        delay(50L)
                    }
                } catch (_: Exception) {
                } finally {
                    releaseMediaPlayer()
                    onComplete?.invoke()
                }
            }
        } else {
            releaseMediaPlayer()
            onComplete?.invoke()
        }
    }

    private fun releaseMediaPlayer() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    private fun handleInactivityTimeout(payload: OverlayReminderPayload) {
        Log.d(TAG, "60s lock-screen inactivity timeout reached for taskId=${payload.taskId}")
        stopAlarmFeedback(fadeOut = true) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (!TaskAlarmScheduler.wasRecentlyAnswered(this, payload.taskId)) {
                TaskAlarmReceiver.postSilentNotification(
                    context = this,
                    taskId = payload.taskId,
                    title = payload.title,
                    category = payload.category,
                    endTime = payload.endTimeMillis
                )
            }
            reminderQueue.clear()
            finish()
        }
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenWindow(lockedOrScreenOff: Boolean) {
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val lp = window.attributes
        lp.dimAmount = 0f
        lp.screenBrightness = if (lockedOrScreenOff) {
            0.15f
        } else {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        window.attributes = lp
    }
}

private fun Modifier.overlayPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): Modifier = composed {
    val animationsEnabled = rememberAnimationsEnabled()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && animationsEnabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "overlay_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
private fun OverlayStaggerItem(
    index: Int,
    resetKey: Any,
    content: @Composable () -> Unit
) {
    val animationsEnabled = rememberAnimationsEnabled()
    var visible by remember(resetKey) { mutableStateOf(!animationsEnabled) }

    LaunchedEffect(resetKey, animationsEnabled) {
        if (animationsEnabled) {
            visible = false
            delay((index * 60).toLong())
            visible = true
        } else {
            visible = true
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 240 else 0),
        label = "overlay_stagger_alpha_$index"
    )
    val offsetY by animateDpAsState(
        targetValue = if (visible) 0.dp else 12.dp,
        animationSpec = tween(durationMillis = if (animationsEnabled) 240 else 0),
        label = "overlay_stagger_y_$index"
    )

    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            this.translationY = offsetY.toPx()
        }
    ) {
        content()
    }
}

@Composable
private fun ReminderOverlayScreen(
    reminder: OverlayReminderPayload,
    queuedExtraCount: Int,
    isLockedOrScreenOff: Boolean,
    onComplete: (OverlayReminderPayload) -> Unit,
    onSnooze: (OverlayReminderPayload) -> Unit,
    onIgnore: (OverlayReminderPayload) -> Unit,
    onExpiredEndTime: (OverlayReminderPayload) -> Unit,
    onFinishedStep: () -> Unit,
    onDismissAll: () -> Unit,
    onInactivityTimeout: (OverlayReminderPayload) -> Unit
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val hasKnownCat = remember(reminder.category) { isKnownCategory(reminder.category) }
    val categoryColor = remember(reminder.category) { categoryColorFor(reminder.category) }
    val isFullScreenStage = !isLockedOrScreenOff && reminder.attemptCount >= 2

    val stateKey = remember(reminder.taskId, reminder.attemptCount, reminder.triggerInstanceId) {
        "${reminder.taskId}_${reminder.attemptCount}_${reminder.triggerInstanceId}"
    }

    var actionState by remember(stateKey) { mutableStateOf(OverlayActionState.IDLE) }
    var nowMillis by remember(stateKey) { mutableLongStateOf(System.currentTimeMillis()) }
    var interactionCounter by remember(stateKey) { mutableIntStateOf(0) }
    var burnInOffsetX by remember(stateKey) { mutableStateOf(0.dp) }
    var burnInOffsetY by remember(stateKey) { mutableStateOf(0.dp) }

    // AMOLED burn-in protection: subtly shift card offset by -4..+4 dp every 60 seconds while locked
    LaunchedEffect(stateKey, isLockedOrScreenOff) {
        if (isLockedOrScreenOff) {
            while (true) {
                delay(ReminderOverlayActivity.BURN_IN_SHIFT_INTERVAL_MS)
                burnInOffsetX = Random.nextInt(-4, 5).dp
                burnInOffsetY = Random.nextInt(-4, 5).dp
            }
        } else {
            burnInOffsetX = 0.dp
            burnInOffsetY = 0.dp
        }
    }

    // Auto-close overlay right when endTime passes, and refresh snooze eligibility
    LaunchedEffect(stateKey, reminder.endTimeMillis) {
        if (reminder.endTimeMillis > 0L) {
            while (true) {
                val now = System.currentTimeMillis()
                nowMillis = now
                val remaining = reminder.endTimeMillis - now
                if (remaining <= 0L) {
                    onExpiredEndTime(reminder)
                    break
                }
                delay(remaining.coerceAtMost(10_000L))
            }
        }
    }

    val scrimAlpha = remember(stateKey) { Animatable(if (animationsEnabled) 0f else 1f) }
    val contentAlpha = remember(stateKey) { Animatable(1f) }
    val contentSlideY = remember(stateKey) { Animatable(0f) }

    val iconEntryScale = remember(stateKey) {
        Animatable(if (animationsEnabled) 0.72f else 1f)
    }
    val checkDrawProgress = remember(stateKey) { Animatable(1f) }
    val confettiProgress = remember(stateKey) { Animatable(0f) }
    val completeButtonExpand = remember(stateKey) { Animatable(1f) }
    val snoozeTimerRotation = remember(stateKey) { Animatable(0f) }

    LaunchedEffect(stateKey) {
        if (animationsEnabled) {
            scrimAlpha.animateTo(1f, tween(200))
        } else {
            scrimAlpha.snapTo(1f)
        }
    }

    // 60-second inactivity auto-timeout while locked so the AMOLED screen turns back off
    LaunchedEffect(stateKey, isLockedOrScreenOff, interactionCounter) {
        if (isLockedOrScreenOff && actionState == OverlayActionState.IDLE) {
            delay(ReminderOverlayActivity.INACTIVITY_TIMEOUT_MS)
            if (actionState == OverlayActionState.IDLE) {
                actionState = OverlayActionState.DISMISSING
                if (animationsEnabled) {
                    contentAlpha.animateTo(0f, tween(250))
                }
                onInactivityTimeout(reminder)
            }
        }
    }

    LaunchedEffect(stateKey, animationsEnabled) {
        if (animationsEnabled) {
            iconEntryScale.snapTo(0.72f)
            iconEntryScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else {
            iconEntryScale.snapTo(1f)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "overlay_idle")
    val floatOffsetDp by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "icon_float"
    )
    val haloPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_pulse"
    )
    val greenGlowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.24f,
        targetValue = 0.44f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "green_glow"
    )
    val shimmerPhase by infiniteTransition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "complete_shimmer"
    )

    fun dismissOverlayOnly() {
        if (actionState != OverlayActionState.IDLE) return
        actionState = OverlayActionState.DISMISSING
        scope.launch {
            if (animationsEnabled) {
                contentAlpha.animateTo(0f, tween(180))
            }
            onDismissAll()
        }
    }

    BackHandler(enabled = actionState == OverlayActionState.IDLE) {
        dismissOverlayOnly()
    }

    val snoozeAllowed = if (reminder.endTimeMillis <= 0L) {
        true
    } else {
        nowMillis + 10 * 60_000L <= reminder.endTimeMillis
    }

    fun triggerDone() {
        if (actionState != OverlayActionState.IDLE) return
        actionState = OverlayActionState.COMPLETING
        onComplete(reminder)
        scope.launch {
            if (animationsEnabled) {
                launch {
                    checkDrawProgress.snapTo(0f)
                    checkDrawProgress.animateTo(1f, tween(320))
                }
                launch {
                    completeButtonExpand.animateTo(
                        1.05f,
                        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)
                    )
                    completeButtonExpand.animateTo(1f, tween(160))
                }
                launch {
                    confettiProgress.snapTo(0f)
                    confettiProgress.animateTo(1f, tween(520))
                }
                delay(560)
                contentAlpha.animateTo(0f, tween(180))
            } else {
                delay(400)
            }
            onFinishedStep()
        }
    }

    fun triggerSnooze() {
        if (actionState != OverlayActionState.IDLE || !snoozeAllowed) return
        actionState = OverlayActionState.SNOOZING
        onSnooze(reminder)
        scope.launch {
            if (animationsEnabled) {
                snoozeTimerRotation.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(durationMillis = 380, easing = EaseInOutSine)
                )
                delay(380)
                contentAlpha.animateTo(0f, tween(200))
            } else {
                delay(450)
            }
            onFinishedStep()
        }
    }

    fun triggerIgnore() {
        if (actionState != OverlayActionState.IDLE) return
        actionState = OverlayActionState.IGNORING
        onIgnore(reminder)
        scope.launch {
            if (animationsEnabled) {
                launch { contentAlpha.animateTo(0f, tween(450)) }
                contentSlideY.animateTo(24f, tween(450))
            } else {
                delay(150)
            }
            onFinishedStep()
        }
    }

    if (!isFullScreenStage) {
        // STAGE 1 / Lock-screen AMOLED mode: Centered compact floating card on pure black #000000.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF000000))
                .pointerInput(stateKey) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            interactionCounter++
                        }
                    }
                }
                .graphicsLayer { alpha = scrimAlpha.value }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = actionState == OverlayActionState.IDLE,
                    onClick = { dismissOverlayOnly() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = TaskyCardDark,
                border = BorderStroke(1.dp, categoryColor.copy(alpha = 0.36f)),
                tonalElevation = 8.dp,
                shadowElevation = if (isLockedOrScreenOff) 0.dp else 24.dp,
                modifier = Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 48.dp)
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .wrapContentHeight()
                    .offset {
                        IntOffset(
                            x = with(density) { burnInOffsetX.roundToPx() },
                            y = with(density) { burnInOffsetY.roundToPx() }
                        )
                    }
                    .graphicsLayer {
                        alpha = contentAlpha.value
                        translationY = contentSlideY.value
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("overlay_compact_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        categoryColor.copy(alpha = 0.18f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width / 2f, size.height * 0.28f),
                                    radius = size.minDimension * 0.55f
                                ),
                                radius = size.minDimension * 0.55f,
                                center = Offset(size.width / 2f, size.height * 0.28f)
                            )
                        }
                        .padding(horizontal = 24.dp, vertical = 28.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // 1. Icon (animated category sticker OR larger transparent app icon)
                        val compactIconSize = if (hasKnownCat) 104.dp else 132.dp
                        OverlayStaggerItem(index = 0, resetKey = stateKey) {
                            Box(
                                modifier = Modifier
                                    .size(if (hasKnownCat) 124.dp else 148.dp)
                                    .graphicsLayer {
                                        scaleX = iconEntryScale.value
                                        scaleY = iconEntryScale.value
                                        translationY = if (animationsEnabled) floatOffsetDp.dp.toPx() * 0.7f else 0f
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                CategoryIcon(
                                    categoryName = reminder.category,
                                    size = compactIconSize,
                                    animated = true
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 2. Task title ONLY (no date, no time, no priority label)
                        OverlayStaggerItem(index = 1, resetKey = stateKey) {
                            Text(
                                text = reminder.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = TaskyInkDark,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("overlay_task_title")
                            )
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        // 3. Action buttons: Done & Snooze
                        OverlayStaggerItem(index = 2, resetKey = stateKey) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                DonePillButton(
                                    actionState = actionState,
                                    animationsEnabled = animationsEnabled,
                                    checkDrawProgress = checkDrawProgress.value,
                                    confettiProgress = confettiProgress.value,
                                    buttonExpand = completeButtonExpand.value,
                                    greenGlowAlpha = greenGlowAlpha,
                                    shimmerPhase = shimmerPhase,
                                    heightDp = 54,
                                    onClick = { triggerDone() }
                                )

                                if (snoozeAllowed) {
                                    SnoozePillButton(
                                        actionState = actionState,
                                        snoozeAllowed = true,
                                        snoozeTimerRotation = snoozeTimerRotation.value,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { triggerSnooze() }
                                    )
                                }

                                if (isLockedOrScreenOff) {
                                    TextButton(
                                        onClick = { dismissOverlayOnly() },
                                        enabled = actionState == OverlayActionState.IDLE,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .semantics { contentDescription = "Dismiss reminder overlay" }
                                            .testTag("overlay_dismiss_button")
                                    ) {
                                        Text(
                                            text = "Dismiss",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = TaskyMutedDark,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // STAGE 2+ (Attempt #2+ / After Snooze, unlocked): Full Screen MATCH_PARENT mode on pure black.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF000000))
                .pointerInput(stateKey) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            interactionCounter++
                        }
                    }
                }
                .graphicsLayer { alpha = scrimAlpha.value }
                .testTag("overlay_fullscreen_root"),
            contentAlignment = Alignment.Center
        ) {
            // Vivid radial glow behind center icon
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    categoryColor.copy(alpha = 0.28f),
                                    categoryColor.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width / 2f, size.height * 0.34f),
                                radius = size.minDimension * 0.72f
                            ),
                            radius = size.minDimension * 0.72f,
                            center = Offset(size.width / 2f, size.height * 0.34f)
                        )
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .widthIn(max = 520.dp)
                    .graphicsLayer {
                        alpha = contentAlpha.value
                        translationY = contentSlideY.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (queuedExtraCount > 0) {
                    Box(
                        modifier = Modifier
                            .background(TaskyPurple.copy(alpha = 0.24f), CircleShape)
                            .border(1.dp, TaskyPurpleLight.copy(alpha = 0.55f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (queuedExtraCount == 1) "+1 more reminder" else "+$queuedExtraCount more reminders",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TaskyInkDark,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // 1. Prominent Icon
                val fullIconSize = if (hasKnownCat) 176.dp else 216.dp
                OverlayStaggerItem(index = 0, resetKey = stateKey) {
                    Box(
                        modifier = Modifier.size(if (hasKnownCat) 212.dp else 248.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (animationsEnabled) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val baseR = size.minDimension * 0.38f
                                val expandedR = baseR + (size.minDimension * 0.14f * haloPhase)
                                val ringAlpha = (1f - haloPhase) * 0.44f
                                drawCircle(
                                    color = categoryColor.copy(alpha = ringAlpha),
                                    radius = expandedR,
                                    style = Stroke(width = 3.dp.toPx())
                                )
                            }
                        }

                        Box(
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconEntryScale.value
                                scaleY = iconEntryScale.value
                                translationY = if (animationsEnabled) floatOffsetDp.dp.toPx() else 0f
                            }
                        ) {
                            CategoryIcon(
                                categoryName = reminder.category,
                                size = fullIconSize,
                                animated = true
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 2. Prominent Task Title
                OverlayStaggerItem(index = 1, resetKey = stateKey) {
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = TaskyInkDark,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("overlay_task_title")
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                // 3. Action buttons: Ignore & Snooze row + Full-width 60dp Done button
                OverlayStaggerItem(index = 2, resetKey = stateKey) {
                    val ignoreInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { triggerIgnore() },
                            enabled = actionState == OverlayActionState.IDLE,
                            interactionSource = ignoreInteraction,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, TaskyOutlineDark),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = TaskyCardSubtleDark,
                                contentColor = TaskyInkDark
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(0.38f)
                                .heightIn(min = 52.dp)
                                .overlayPressScale(ignoreInteraction, enabled = actionState == OverlayActionState.IDLE)
                                .semantics { contentDescription = "Ignore task reminder" }
                                .testTag("overlay_ignore_button")
                        ) {
                            Text(
                                text = "Ignore",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }

                        SnoozePillButton(
                            actionState = actionState,
                            snoozeAllowed = snoozeAllowed,
                            snoozeTimerRotation = snoozeTimerRotation.value,
                            modifier = Modifier.weight(0.62f),
                            onClick = { triggerSnooze() }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OverlayStaggerItem(index = 3, resetKey = stateKey) {
                    DonePillButton(
                        actionState = actionState,
                        animationsEnabled = animationsEnabled,
                        checkDrawProgress = checkDrawProgress.value,
                        confettiProgress = confettiProgress.value,
                        buttonExpand = completeButtonExpand.value,
                        greenGlowAlpha = greenGlowAlpha,
                        shimmerPhase = shimmerPhase,
                        heightDp = 60,
                        onClick = { triggerDone() }
                    )
                }
            }
        }
    }
}

@Composable
private fun SnoozePillButton(
    actionState: OverlayActionState,
    snoozeAllowed: Boolean,
    snoozeTimerRotation: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val snoozeInteraction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = (actionState == OverlayActionState.IDLE || actionState == OverlayActionState.SNOOZING) && snoozeAllowed,
        interactionSource = snoozeInteraction,
        shape = CircleShape,
        border = BorderStroke(
            1.dp,
            if (snoozeAllowed) TaskyOutlineDark else TaskyOutlineDark.copy(alpha = 0.4f)
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = TaskyCardSubtleDark,
            contentColor = TaskyInkDark,
            disabledContainerColor = TaskyCardDark,
            disabledContentColor = TaskyMutedDark
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = modifier
            .heightIn(min = 52.dp)
            .overlayPressScale(
                snoozeInteraction,
                enabled = actionState == OverlayActionState.IDLE && snoozeAllowed
            )
            .semantics { contentDescription = "Snooze reminder for 10 minutes" }
            .testTag("overlay_snooze_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Timer,
            contentDescription = null,
            tint = if (snoozeAllowed) TaskyInkDark else TaskyMutedDark,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = snoozeTimerRotation }
        )
        Spacer(modifier = Modifier.width(6.dp))
        AnimatedContent(
            targetState = actionState == OverlayActionState.SNOOZING,
            transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
            label = "snooze_label"
        ) { snoozed ->
            Text(
                text = if (snoozed) "Snoozed 10 min" else "Snooze 10 min",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (snoozed) 13.sp else 14.sp
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DonePillButton(
    actionState: OverlayActionState,
    animationsEnabled: Boolean,
    checkDrawProgress: Float,
    confettiProgress: Float,
    buttonExpand: Float,
    greenGlowAlpha: Float,
    shimmerPhase: Float,
    heightDp: Int,
    onClick: () -> Unit
) {
    val completeInteraction = remember { MutableInteractionSource() }
    val isCompleting = actionState == OverlayActionState.COMPLETING

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        if (isCompleting && confettiProgress > 0f) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val confettiColors = listOf(
                    TaskyPurpleLight,
                    PastelGreen,
                    PastelBlue,
                    PastelPink,
                    PastelYellow
                )
                val count = 14
                for (i in 0 until count) {
                    val angle = (i.toFloat() / count) * (2f * PI.toFloat())
                    val dist = (size.minDimension * 0.3f + i * 7f) * confettiProgress
                    val px = cx + cos(angle) * dist * 1.4f
                    val py = cy + sin(angle) * dist * 0.7f
                    drawCircle(
                        color = confettiColors[i % confettiColors.size].copy(
                            alpha = (1f - confettiProgress).coerceIn(0f, 1f)
                        ),
                        radius = 5.dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }
        }

        Button(
            onClick = onClick,
            enabled = actionState == OverlayActionState.IDLE || isCompleting,
            interactionSource = completeInteraction,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = PastelGreen,
                contentColor = PastelInk,
                disabledContainerColor = PastelGreen,
                disabledContentColor = PastelInk
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
                .graphicsLayer {
                    scaleX = buttonExpand
                    scaleY = buttonExpand
                }
                .drawBehind {
                    val glow = if (animationsEnabled) greenGlowAlpha else 0.3f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(PastelGreen.copy(alpha = glow), Color.Transparent),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = size.maxDimension * 0.6f
                        ),
                        radius = size.maxDimension * 0.6f,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }
                .clip(CircleShape)
                .overlayPressScale(completeInteraction, enabled = actionState == OverlayActionState.IDLE)
                .semantics { contentDescription = "Done" }
                .testTag("overlay_complete_button")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (animationsEnabled && !isCompleting && shimmerPhase in 0f..1f) {
                            val sweepX = size.width * shimmerPhase
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.32f),
                                        Color.Transparent
                                    ),
                                    startX = sweepX - 120f,
                                    endX = sweepX + 120f
                                )
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val fullPath = Path().apply {
                            moveTo(size.width * 0.16f, size.height * 0.52f)
                            lineTo(size.width * 0.42f, size.height * 0.78f)
                            lineTo(size.width * 0.86f, size.height * 0.26f)
                        }
                        val partialPath = Path()
                        val pm = PathMeasure()
                        pm.setPath(fullPath, false)
                        pm.getSegment(0f, pm.length * checkDrawProgress, partialPath, true)
                        drawPath(
                            path = partialPath,
                            color = PastelInk,
                            style = Stroke(
                                width = 2.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    AnimatedContent(
                        targetState = isCompleting,
                        transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(120))) },
                        label = "complete_label"
                    ) { done ->
                        Text(
                            text = if (done) "Nice work! Done" else "Done",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = PastelInk,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
