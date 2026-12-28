package com.focuspet.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.focuspet.FocusPetApp
import com.focuspet.MainActivity
import com.focuspet.R
import com.focuspet.data.FocusRepository
import com.focuspet.domain.DateText
import com.focuspet.domain.SettingsSnapshot
import com.focuspet.domain.TimerEngine
import com.focuspet.domain.TimerKind
import com.focuspet.domain.TimerPhase
import com.focuspet.domain.TimerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 计时前台服务：保活 + 常驻倒计时通知 + 到点落库/提醒（PRD F2 / F3）。
 *
 * 计时本身不靠 ticker 减秒：状态机只存时间戳，剩余时间用 [TimerEngine.remaining] 现算，
 * ticker 只负责刷新通知、到点时调 [FocusRepository.completeIfDue]。
 *
 * 两个通知渠道：
 *  - focus_timer：进行中 / 已暂停的常驻低优先级通知（静音、不显示角标、onlyAlertOnce）。
 *  - focus_done ：完成提醒（IMPORTANCE_HIGH 出横幅，但渠道本身静音不震动；
 *                 声音 / 震动由 settings.soundOn / settings.vibrateOn 在代码里单独触发，避免双响）。
 *     兼容旧版：同包名的 v1 曾用带默认声音的 focus_done；渠道创建后 App 改不了它的声音 / 震动，
 *     覆盖安装后仍会响。若检测到这种旧渠道，完成提醒自动改用新建的静音渠道 focus_done_quiet；
 *     干净安装 / 已是静音渠道则继续用 focus_done。
 *
 * 三个提醒开关互相独立：notifyOn=false 或没有通知权限时，只要 soundOn / vibrateOn 为真，
 * 到点照样响 / 震；完成记录由 completeIfDue 落库，与本服务是否被系统限制无关。
 */
class TimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repo: FocusRepository

    @Volatile
    private var tickJob: Job? = null

    /**
     * 指令代次：每条会改变 ticker 归属的指令（开始 / 放弃 / 停止 / sync / 系统重建）都会 +1。
     * ticker 在循环里比对代次，发现被新指令接管就安静退出，避免旧 ticker 把刚启动的新计时停掉；
     * PAUSE / RESUME 不改变代次（暂停时 ticker 继续跑着刷新「已暂停」，继续时也不重复起 ticker）。
     */
    @Volatile
    private var commandEpoch = 0

    /** 当前 ticker 对应的指令代次，-1 表示还没有 ticker。 */
    @Volatile
    private var tickerEpoch = -1

    /** 最近一次 onStartCommand 的 startId；stopSelf(startId) 用来避免误停刚到达的新指令。 */
    @Volatile
    private var latestStartId = -1

    /** 当前是否处于前台（startForeground 成功过）；仅用于收尾时判断与兜底，不用于跳过 startForeground。 */
    @Volatile
    private var isForeground = false

    /** 最近一次构建的常驻通知：再次收到指令时直接复用它 startForeground，避免闪一帧占位文案。 */
    @Volatile
    private var lastOngoingNotification: Notification? = null

    /** 完成提醒实际使用的渠道：正常是 focus_done；检测到旧版带声音的 focus_done 时退回 focus_done_quiet。 */
    @Volatile
    private var doneChannelId: String = CHANNEL_DONE

    override fun onCreate() {
        super.onCreate()
        repo = (application as FocusPetApp).focusRepository
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        latestStartId = startId
        // 只有会改变 ticker 归属的指令才推进代次；PAUSE / RESUME 沿用当前代次，让 ticker 继续/复用
        if (action != ACTION_PAUSE && action != ACTION_RESUME) commandEpoch += 1
        val epoch = commandEpoch

        // 不管哪条指令，先把前台通知顶上：startForegroundService 启动后必须在 5 秒内 startForeground，
        // 否则系统会抛「Context.startForegroundService() did not then call Service.startForeground()」。
        // 服务已经在前台时用上一次的常驻通知重新 startForeground 一次（内容不变，不会重复提醒）。
        promoteToForeground(currentOngoingNotification())

        when (action) {
            ACTION_START_FOCUS -> scope.launch {
                val minutes = intent?.getIntExtra(EXTRA_MINUTES, 0) ?: 0
                try {
                    // minutes <= 0 表示用设置里的 focusMin（仓库里 minutes = null 时取 settings.focusMin）
                    repo.startFocus(minutes = minutes.takeIf { it > 0 })
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w(TAG, "启动专注失败", t)
                }
                afterStateChange(epoch)
            }

            ACTION_START_BREAK -> scope.launch {
                val kind = when (intent?.getStringExtra(EXTRA_BREAK_KIND)) {
                    TimerKind.SHORT_BREAK.name -> TimerKind.SHORT_BREAK
                    TimerKind.LONG_BREAK.name -> TimerKind.LONG_BREAK
                    else -> null // 由仓库按 roundCount 自动选短休 / 长休
                }
                try {
                    repo.startBreak(kind)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w(TAG, "启动休息失败", t)
                }
                afterStateChange(epoch)
            }

            ACTION_PAUSE -> scope.launch {
                try {
                    repo.pause()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w(TAG, "暂停计时失败", t)
                }
                afterStateChange(epoch)
            }

            ACTION_RESUME -> scope.launch {
                try {
                    repo.resume()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w(TAG, "继续计时失败", t)
                }
                afterStateChange(epoch)
            }

            ACTION_ABANDON -> scope.launch {
                try {
                    repo.abandon()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w(TAG, "放弃计时失败", t)
                }
                stopForegroundAndSelf(epoch)
            }

            ACTION_STOP -> stopForegroundAndSelf(epoch)

            // sync（App 打开时调用）与系统重建（START_STICKY，action == null）：
            // 有进行中的计时就恢复前台 + 刷新通知 + 起 ticker，否则停掉服务。
            else -> scope.launch { afterStateChange(epoch) }
        }
        return START_STICKY
    }

    /**
     * 动作落库之后统一收口：有进行中的计时 → 刷新通知 + 确保 ticker 在跑；否则收尾停服务。
     * 若期间已有更新的指令接管（代次变了），直接让位给新指令，不做任何收尾。
     */
    private suspend fun afterStateChange(epoch: Int) {
        val state = readTimerOrNull()
        if (epoch != commandEpoch) return
        if (state == null || state.phase == TimerPhase.IDLE) {
            stopForegroundAndSelf(epoch)
            return
        }
        val now = System.currentTimeMillis()
        if (!isForeground) {
            // 兜底：极端时序下（例如旧 ticker 的收尾晚于新指令的 startForeground）重新进入前台
            promoteToForeground(buildOngoing(state, now))
        }
        refreshOngoingNow(state, now)
        startTicker(epoch)
    }

    // ---------- ticker ----------

    private fun startTicker(epoch: Int) {
        if (epoch != commandEpoch) return
        // 同一代次且 ticker 还活着：不重复启动（resume 走的就是这条路）
        if (tickJob?.isActive == true && tickerEpoch == epoch) return
        tickerEpoch = epoch
        tickJob = scope.launch { tickerLoop(epoch) }
    }

    /**
     * 约 500ms 一轮：读状态 → 到点就落库 + 提醒 → 否则刷新常驻通知。
     * 暂停时也继续跑（remaining 现算，暂停状态下数字不动），这样「已暂停 · mm:ss」不会过期。
     */
    private suspend fun tickerLoop(epoch: Int) {
        while (currentCoroutineContext().isActive) {
            if (epoch != commandEpoch) return

            val state = readTimerOrNull()
            if (state == null) {
                delay(500L)
                continue
            }
            val settings = readSettingsOrDefault()
            if (epoch != commandEpoch) return

            if (state.phase == TimerPhase.IDLE) {
                stopForegroundAndSelf(epoch)
                return
            }

            val now = System.currentTimeMillis()
            val event = try {
                // 到点：落库 + 成长 + 状态归位 + 发 UI 事件（仓库内部有互斥锁，重复调用是安全的）
                repo.completeIfDue(now)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "到点落库失败", t)
                null
            }

            if (event != null) {
                try {
                    notifyFinished(event.kind, settings)
                } catch (t: Throwable) {
                    // 提醒失败也不能影响收尾：完成记录已经由 completeIfDue 落库
                    Log.w(TAG, "到点提醒失败", t)
                }
                stopForegroundAndSelf(epoch)
                return
            }

            if (epoch != commandEpoch) return
            try {
                val notification = buildOngoing(state, now)
                lastOngoingNotification = notification
                notificationManager().notify(NOTIF_ONGOING, notification)
            } catch (t: Throwable) {
                Log.w(TAG, "刷新常驻通知失败", t)
            }
            delay(500L)
        }
    }

    private suspend fun readTimerOrNull(): TimerState? = try {
        repo.timer.first()
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        Log.w(TAG, "读取计时状态失败", t)
        null
    }

    private suspend fun readSettingsOrDefault(): SettingsSnapshot = try {
        repo.settings.first()
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        Log.w(TAG, "读取设置失败", t)
        SettingsSnapshot()
    }

    // ---------- 前台 / 收尾 ----------

    /**
     * 进入前台。specialUse 是 API 34 才有的前台服务类型：
     *  - API 34+：三参数版本并传 FOREGROUND_SERVICE_TYPE_SPECIAL_USE（与 manifest 的 foregroundServiceType 对应）；
     *  - API 29–33：三参数版本传 0（等价普通前台服务；旧系统不认 specialUse 位，AndroidX ServiceCompat 同样会把它清掉）；
     *  - API 26–28：两参数版本。
     * 任何异常（OEM 限制、权限被撤、后台启动受限）都吞掉并记日志，不让服务崩。
     */
    private fun promoteToForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ONGOING, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ONGOING, notification, 0)
            } else {
                startForeground(NOTIF_ONGOING, notification)
            }
            isForeground = true
            lastOngoingNotification = notification
        } catch (t: Throwable) {
            Log.w(TAG, "进入前台失败", t)
        }
    }

    /**
     * 撤掉常驻通知并停服务。
     * 用 startId 版 stopSelf：如果收尾期间又来了新指令（startId 变了），系统会忽略这次 stop，
     * 不会把刚启动的新计时误杀；只有期间只来了暂停之类不推进代次的指令时才补一刀 stopSelf()。
     */
    private fun stopForegroundAndSelf(epoch: Int) {
        val startId = latestStartId
        if (epoch != commandEpoch) return // 已被更新的指令接管，交给新指令处理
        isForeground = false
        lastOngoingNotification = null
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (t: Throwable) {
            Log.w(TAG, "停止前台失败", t)
        }
        try {
            notificationManager().cancel(NOTIF_ONGOING)
        } catch (t: Throwable) {
            Log.w(TAG, "清除常驻通知失败", t)
        }
        val stopped = try {
            stopSelfResult(startId)
        } catch (t: Throwable) {
            false
        }
        if (!stopped && epoch == commandEpoch) stopSelf()
    }

    // ---------- 通知 ----------

    private fun createChannels() {
        val nm = notificationManager()
        // 进行中：低优先级、静音、不显示角标（onlyAlertOnce 保证刷新不反复提醒）
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, "计时进行中", NotificationManager.IMPORTANCE_LOW).apply {
                description = "专注 / 休息计时进行中的常驻通知"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
        // 完成提醒：高优先级出横幅，但渠道静音不震动；声音 / 震动由代码按两个独立开关手动触发。
        // 渠道创建后 App 无法再改它的声音 / 震动：如果设备上留着旧版 v1 的 focus_done（带默认声音 / 震动），
        // 覆盖安装后它仍会响，会和手动提醒双响 —— 检测到这种旧渠道就改用新建的静音渠道 focus_done_quiet。
        // 干净安装、或现有 focus_done 已经是静音渠道时，继续用 focus_done。
        val legacyDone = nm.getNotificationChannel(CHANNEL_DONE)
        val legacyLoud = legacyDone != null && (legacyDone.sound != null || legacyDone.shouldVibrate())
        val targetChannel = if (legacyLoud) CHANNEL_DONE_QUIET else CHANNEL_DONE
        nm.createNotificationChannel(
            NotificationChannel(targetChannel, "完成提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "专注完成 / 休息结束提醒（声音与震动由应用内开关单独控制）"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
        doneChannelId = targetChannel
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun openAppPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 占位通知：首次拉起 / 系统重建时在状态读出来之前先顶上，避免 5 秒超时。 */
    private fun buildPlaceholderNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_focuspet)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("栗子陪你一起")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPendingIntent(REQ_OPEN_TIMER))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /**
     * 常驻通知（进行中 / 已暂停 / 休息）：
     *  - 专注中：「专注中 · 24:59」+「栗子陪你一起」；
     *  - 已暂停：「已暂停 · 24:59」+ 同样的副标题；
     *  - 休息中：「休息中 · 04:59」+「休息一下，伸个懒腰」。
     */
    private fun buildOngoing(state: TimerState, now: Long): Notification {
        val time = DateText.timerText(TimerEngine.remaining(state, now))
        val isFocus = state.kind == TimerKind.FOCUS
        val title: String
        val text: String
        when {
            state.phase == TimerPhase.PAUSED -> {
                title = "已暂停 · $time"
                text = if (!isFocus) "休息一下，伸个懒腰" else "栗子陪你一起"
            }

            isFocus -> {
                title = "专注中 · $time"
                text = "栗子陪你一起"
            }

            else -> {
                title = "休息中 · $time"
                text = "休息一下，伸个懒腰"
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_focuspet)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPendingIntent(REQ_OPEN_TIMER))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun currentOngoingNotification(): Notification =
        lastOngoingNotification ?: buildPlaceholderNotification()

    private fun refreshOngoingNow(state: TimerState, now: Long = System.currentTimeMillis()) {
        try {
            val notification = buildOngoing(state, now)
            lastOngoingNotification = notification
            notificationManager().notify(NOTIF_ONGOING, notification)
        } catch (t: Throwable) {
            Log.w(TAG, "刷新常驻通知失败", t)
        }
    }

    /** 通知权限 / 通知开关是否可用（API 33+ 还要运行时 POST_NOTIFICATIONS 授权）。 */
    private fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    /**
     * 到点提醒（三个开关互相独立）：
     *  1. notifyOn 且通知可用 → 发 focus_done 通知（渠道静音，不双响）；
     *  2. soundOn → 手动播放系统默认通知音；
     *  3. vibrateOn → 手动震两下（0 / 120 / 60 / 120ms）。
     * 即使 notifyOn=false 或没通知权限，2 / 3 也照常执行；每一步都包 try/catch，绝不因提醒失败影响已落库的完成记录。
     */
    private fun notifyFinished(kind: String, settings: SettingsSnapshot) {
        val isFocus = kind == TimerKind.FOCUS.name

        if (settings.notifyOn && canPostNotifications()) {
            try {
                val text = if (isFocus) "专注完成！小宠在等你回来" else "休息结束，回来继续吧"
                val builder = NotificationCompat.Builder(this, doneChannelId)
                    .setSmallIcon(R.drawable.ic_stat_focuspet)
                    .setContentTitle(getString(R.string.app_name))
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(openAppPendingIntent(REQ_OPEN_DONE))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    // 声音 / 震动全部由下面两个独立开关手动触发，这里把通知自身的声音与震动关掉，避免双响
                    .setDefaults(0)
                    .setSound(null)
                    .setVibrate(null)
                notificationManager().notify(NOTIF_DONE, builder.build())
            } catch (t: Throwable) {
                Log.w(TAG, "发送完成通知失败", t)
            }
        }

        if (settings.soundOn) playNotificationSound()
        if (settings.vibrateOn) vibrateTwice()
    }

    /** 手动播放系统默认通知音（与通知渠道无关，关掉通知也能响）。 */
    private fun playNotificationSound() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
            lastRingtone?.let { old -> runCatching { old.stop() } }
            val ringtone = RingtoneManager.getRingtone(applicationContext, uri)
            lastRingtone = ringtone
            ringtone?.play()
        } catch (t: Throwable) {
            Log.w(TAG, "播放提示音失败", t)
        }
    }

    /** 手动震两下：0ms 静默 → 120ms 震 → 60ms 停 → 120ms 震（-1 表示不循环）。 */
    @Suppress("DEPRECATION")
    private fun vibrateTwice() {
        try {
            val pattern = longArrayOf(0L, 120L, 60L, 120L)
            val effect = VibrationEffect.createWaveform(pattern, -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // API 31+：VibratorManager → defaultVibrator
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator?.vibrate(effect)
            } else {
                // API 26–30：VIBRATOR_SERVICE（VibrationEffect 自 API 26 起可用）
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(effect)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "震动失败", t)
        }
    }

    // ---------- 生命周期 ----------

    override fun onDestroy() {
        tickJob?.cancel()
        tickJob = null
        scope.cancel()
        isForeground = false
        lastOngoingNotification = null
        // 服务被销毁时确保常驻通知不残留（已完成通知 NOTIF_DONE 不在这里清，用户点开或划掉即可）
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { notificationManager().cancel(NOTIF_ONGOING) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "TimerService"

        const val CHANNEL_TIMER = "focus_timer"
        const val CHANNEL_DONE = "focus_done"

        /** 仅在设备上已有旧版「带声音的 focus_done」时启用的静音备用渠道。 */
        const val CHANNEL_DONE_QUIET = "focus_done_quiet"
        const val NOTIF_ONGOING = 1001
        const val NOTIF_DONE = 1002

        const val ACTION_START_FOCUS = "com.focuspet.action.START_FOCUS"
        const val ACTION_START_BREAK = "com.focuspet.action.START_BREAK"
        const val ACTION_PAUSE = "com.focuspet.action.PAUSE"
        const val ACTION_RESUME = "com.focuspet.action.RESUME"
        const val ACTION_ABANDON = "com.focuspet.action.ABANDON"
        const val ACTION_STOP = "com.focuspet.action.STOP"
        const val ACTION_SYNC = "com.focuspet.action.SYNC"

        private const val EXTRA_MINUTES = "minutes"
        private const val EXTRA_BREAK_KIND = "breakKind"
        private const val REQ_OPEN_TIMER = 0
        private const val REQ_OPEN_DONE = 1

        /**
         * 保留最近一次播放的提示音引用（放 companion 里，服务收尾销毁后也不会立刻被 GC 掉，
         * 免得「专注完成」刚响起、stopSelf 后铃声就被掐断）；播下一条前会先 stop 旧的。
         */
        @Volatile
        private var lastRingtone: Ringtone? = null

        /** 开始专注：minutes <= 0 表示用设置里的 focusMin。 */
        fun startFocus(context: Context, minutes: Int = 0) {
            val i = Intent(context, TimerService::class.java)
                .setAction(ACTION_START_FOCUS)
                .putExtra(EXTRA_MINUTES, minutes)
            ContextCompat.startForegroundService(context, i)
        }

        /** 开始休息：kind == null 时由仓库按 roundCount 自动选短休 / 长休。 */
        fun startBreak(context: Context, kind: TimerKind? = null) {
            val i = Intent(context, TimerService::class.java).setAction(ACTION_START_BREAK)
            if (kind != null) i.putExtra(EXTRA_BREAK_KIND, kind.name)
            ContextCompat.startForegroundService(context, i)
        }

        fun pause(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TimerService::class.java).setAction(ACTION_PAUSE),
            )
        }

        fun resume(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TimerService::class.java).setAction(ACTION_RESUME),
            )
        }

        fun abandon(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TimerService::class.java).setAction(ACTION_ABANDON),
            )
        }

        /** 只停服务，不改计时状态（清空数据 / 收尾时用；正常放弃请用 [abandon]）。 */
        fun stop(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TimerService::class.java).setAction(ACTION_STOP),
            )
        }

        /**
         * App 打开时调用：当前有进行中的计时就恢复前台 + 刷新通知，否则停掉服务。
         * 仍走 startForegroundService + onStartCommand 里先 startForeground，避免「did not call startForeground」。
         */
        fun sync(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TimerService::class.java).setAction(ACTION_SYNC),
            )
        }
    }
}
