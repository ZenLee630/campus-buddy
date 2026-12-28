package com.focuspet.service

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.focuspet.FocusPetApp
import com.focuspet.MainActivity
import com.focuspet.R
import com.focuspet.data.FocusRepository
import com.focuspet.domain.PetActivity
import com.focuspet.domain.PetArt
import com.focuspet.domain.PetCondition
import com.focuspet.domain.PetVisual
import com.focuspet.domain.PetVisualRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 悬浮桌宠服务：把栗子放到桌面最上层（纯 Android View，不用 Compose）。
 *
 *  - 窗口：TYPE_APPLICATION_OVERLAY，可拖动，位置存 SharedPreferences("overlay_prefs") 的 x / y；
 *  - 内容：气泡（按主题配色）+ 桌宠立绘 / 像素图（按 PetVisualRules.visualFor 联动计时 / 宠物状态）；
 *  - 手势：拖动超过 touchSlop 才算拖动，否则算点击 → 打开 MainActivity；
 *  - 待机动作：上下轻浮动（ObjectAnimator 无限往返）+ 每约 6.5s 左右轻晃一下（拖动中跳过）；
 *  - 常驻低优先级通知，带「隐藏」按钮（ACTION_STOP，requestCode 3）。
 *
 * 容错：没有悬浮窗权限时先 startForeground 再 stopSelf；addView / 拖动 / 动画 / 通知全部包 try/catch，
 * 权限中途被撤、ROM 限制、OEM 异常都只记日志并停服务，不崩。
 */
class OverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repo: FocusRepository
    private val windowManager: WindowManager by lazy {
        getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    private var overlayView: FrameLayout? = null
    private var bubbleView: TextView? = null
    private var petImage: ImageView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    /** 气泡短显：待机不常驻；状态变化时显示约 3.5 秒后自动隐藏（新状态重置计时）。 */
    private var bubbleHideJob: Job? = null
    private var lastActivity: PetActivity? = null
    private var lastCondition: PetCondition? = null
    private var lastTheme: String? = null
    private var floatAnimator: ObjectAnimator? = null
    private var observeJob: Job? = null
    private var twitchJob: Job? = null

    private var isForeground = false
    private var attachFailed = false
    private var currentArtRes = 0

    // 手势状态（触摸回调与协程都在主线程）
    private var touchSlop = 0
    private var downRawX = 0f
    private var downRawY = 0f
    private var downX = 0
    private var downY = 0
    private var dragging = false

    override fun onCreate() {
        super.onCreate()
        repo = (application as FocusPetApp).focusRepository
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        createChannel()

        // 先进入前台（startForegroundService 后 5 秒内必须 startForeground），再检查悬浮窗权限
        promoteToForeground()
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "没有悬浮窗权限，停止悬浮桌宠服务")
            stopSelf()
            return
        }
        if (attachOverlay()) {
            startObserving()
            startFloatAnimation()
            startTwitchLoop()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // 通知栏「隐藏」= 关掉悬浮桌宠：同步把设置里的开关关掉（否则下次打开 App 又会被 bootstrap 拉起来），
            // 再停服务；onDestroy 里移除悬浮窗 + 撤通知。
            scope.launch {
                runCatching { repo.setOverlayEnabled(false) }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (!isForeground) promoteToForeground()
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "悬浮窗权限已被收回，停止悬浮桌宠服务")
            stopSelf()
            return START_STICKY
        }
        // 已经添加过悬浮窗就不要再加一个（重复 start 只补前台 / 观察 / 动画，且它们都是幂等的）
        if (overlayView == null) {
            if (attachFailed || !attachOverlay()) return START_STICKY
        }
        startObserving()
        startFloatAnimation()
        startTwitchLoop()
        return START_STICKY
    }

    // ---------- 前台通知 ----------

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_OVERLAY, "悬浮桌宠", NotificationManager.IMPORTANCE_LOW).apply {
            description = "悬浮桌宠运行中的常驻通知"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        notificationManager().createNotificationChannel(channel)
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /**
     * 进入前台。specialUse 是 API 34 才有的前台服务类型：
     *  - API 34+：三参数版本并传 FOREGROUND_SERVICE_TYPE_SPECIAL_USE（与 manifest 的 foregroundServiceType 对应）；
     *  - API 29–33：三参数版本传 0（等价普通前台服务；旧系统不认 specialUse 位，AndroidX ServiceCompat 同样会把它清掉）；
     *  - API 26–28：两参数版本。
     */
    private fun promoteToForeground() {
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, 0)
            } else {
                startForeground(NOTIF_ID, notification)
            }
            isForeground = true
        } catch (t: Throwable) {
            Log.w(TAG, "悬浮桌宠进入前台失败", t)
        }
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // 通知栏「隐藏」按钮：PendingIntent.getService → ACTION_STOP，requestCode 固定用 3
        val hide = PendingIntent.getService(
            this,
            3,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_OVERLAY)
            .setSmallIcon(R.drawable.ic_stat_focuspet)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("悬浮桌宠运行中 · 栗子在屏幕上等你")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(R.drawable.ic_stat_focuspet, "隐藏", hide)
            .build()
    }

    // ---------- 悬浮窗 ----------

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val bounds = windowManager.currentWindowMetrics.bounds
                if (bounds.width() > 0 && bounds.height() > 0) return bounds.width() to bounds.height()
            } catch (t: Throwable) {
                Log.w(TAG, "读取当前窗口尺寸失败，改用 displayMetrics", t)
            }
        }
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun attachOverlay(): Boolean {
        if (overlayView != null) return true
        if (!Settings.canDrawOverlays(this)) {
            attachFailed = true
            stopSelf()
            return false
        }

        val (screenW, screenH) = screenSize()
        val prefs = getSharedPreferences(PREFS_OVERLAY, Context.MODE_PRIVATE)
        // 默认位置：靠右（屏宽 - 96dp）、竖直方向屏幕中部附近；布局完成后还会再夹一次，保证整只都在屏内
        val defaultX = (screenW - dp(96)).coerceAtLeast(0)
        val defaultY = (screenH / 2).coerceAtLeast(0)
        val x = if (prefs.contains(KEY_X)) prefs.getInt(KEY_X, defaultX) else defaultX
        val y = if (prefs.contains(KEY_Y)) prefs.getInt(KEY_Y, defaultY) else defaultY

        val root = buildOverlayView()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }

        return try {
            windowManager.addView(root, params)
            overlayView = root
            overlayParams = params
            // 等首次布局完成拿到实际宽高后再夹回屏内（长气泡可能比桌宠宽，默认 x 会有一截出屏）
            root.post { clampOverlayToScreen() }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "添加悬浮窗失败（权限被撤或 ROM 限制）", t)
            attachFailed = true
            overlayView = null
            overlayParams = null
            stopSelf()
            false
        }
    }

    private fun buildOverlayView(): FrameLayout {
        val root = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // 气泡：待机不常驻（初始隐藏）；Flow 首次发射后由 render() 按状态决定是否短显、按主题上色
        val bubble = TextView(this).apply {
            text = ""
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            includeFontPadding = false
            maxLines = 2
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(3), dp(6), dp(3))
        }
        applyBubbleStyle(bubble, "moss")
        bubbleView = bubble

        // 桌宠：高度约 124dp，宽度随图片比例自适应；像素图关掉双线性过滤保持颗粒感
        val image = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "栗子"
            setImageResource(R.drawable.lizi_uniform)
            currentArtRes = R.drawable.lizi_uniform
            (drawable as? BitmapDrawable)?.setFilterBitmap(true)
        }
        petImage = image

        column.addView(
            bubble,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        column.addView(
            image,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(PET_HEIGHT_DP)).apply {
                topMargin = dp(2)
            },
        )
        root.addView(
            column,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
        // 整个 root（气泡 + 桌宠）都是点击 / 拖动区域
        root.setOnTouchListener { _, event -> onOverlayTouch(event) }
        return root
    }

    private fun applyBubbleStyle(view: TextView, theme: String) {
        val style = bubbleStyleFor(theme)
        val background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(style.cornerDp).toFloat()
            setColor(style.background)
            if (style.strokeDp > 0) setStroke(dp(style.strokeDp), style.strokeColor)
        }
        view.background = background
        view.setTextColor(style.textColor)
    }

    /**
     * 气泡按四主题配色（与 Compose 侧 PetThemes 对齐）：
     *  - quiet：白底黑字 + 细边 + 圆角；
     *  - cassette：深底 #0B1412 + 亮绿字 #6CFF9A + 直角；
     *  - moss：#FBFBF6 底 + #2C4438 字 + 圆角；
     *  - glass：半透明白底 + #1F3D33 字 + 圆角。
     */
    private fun bubbleStyleFor(theme: String): BubbleStyle = when (theme) {
        "quiet" -> BubbleStyle(
            background = 0xFFFFFFFF.toInt(),
            textColor = 0xFF111111.toInt(),
            cornerDp = 10,
            strokeDp = 1,
            strokeColor = 0x1F111111,
        )

        "cassette" -> BubbleStyle(
            background = 0xFF0B1412.toInt(),
            textColor = 0xFF6CFF9A.toInt(),
            cornerDp = 0,
            strokeDp = 1,
            strokeColor = 0x426CFF9A,
        )

        "glass" -> BubbleStyle(
            background = 0xBFFFFFFF.toInt(),
            textColor = 0xFF1F3D33.toInt(),
            cornerDp = 14,
            strokeDp = 1,
            strokeColor = 0x99FFFFFF.toInt(),
        )

        else -> BubbleStyle( // moss
            background = 0xFFFBFBF6.toInt(),
            textColor = 0xFF2C4438.toInt(),
            cornerDp = 12,
            strokeDp = 1,
            strokeColor = 0x1F2C4438,
        )
    }

    private fun clampOverlayToScreen() {
        val root = overlayView ?: return
        val params = overlayParams ?: return
        val width = if (root.width > 0) root.width else root.measuredWidth
        val height = if (root.height > 0) root.height else root.measuredHeight
        val (screenW, screenH) = screenSize()
        val maxX = (screenW - width).coerceAtLeast(0)
        val maxY = (screenH - height).coerceAtLeast(0)
        val nx = params.x.coerceIn(0, maxX)
        val ny = params.y.coerceIn(0, maxY)
        if (nx != params.x || ny != params.y) {
            params.x = nx
            params.y = ny
            try {
                windowManager.updateViewLayout(root, params)
            } catch (t: Throwable) {
                Log.w(TAG, "夹回悬浮窗位置失败", t)
            }
        }
    }

    // ---------- 拖动 + 点击 ----------

    /**
     * 触摸统一挂在 root 上：
     *  - DOWN：记下 rawX/rawY 与窗口 x/y；
     *  - MOVE：位移超过 touchSlop 才记为拖动，拖动时按「按下时窗口坐标 + 位移」更新 x/y（并夹在屏内）；
     *  - UP：没拖动 → 打开 App；拖动了 → 把 x/y 存回 overlay_prefs。
     */
    private fun onOverlayTouch(event: MotionEvent): Boolean {
        val root = overlayView ?: return false
        val params = overlayParams ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downX = params.x
                downY = params.y
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                val slop = touchSlop.toFloat()
                if (!dragging && (dx * dx + dy * dy) > slop * slop) dragging = true
                if (dragging) {
                    val (screenW, screenH) = screenSize()
                    val maxX = (screenW - root.width).coerceAtLeast(0)
                    val maxY = (screenH - root.height).coerceAtLeast(0)
                    params.x = (downX + dx).toInt().coerceIn(0, maxX)
                    params.y = (downY + dy).toInt().coerceIn(0, maxY)
                    try {
                        windowManager.updateViewLayout(root, params)
                    } catch (t: Throwable) {
                        Log.w(TAG, "拖动悬浮窗失败", t)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    saveOverlayPosition(params.x, params.y)
                } else {
                    openApp()
                }
                dragging = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return true
    }

    private fun openApp() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
            )
        } catch (t: Throwable) {
            Log.w(TAG, "打开主界面失败", t)
        }
    }

    private fun saveOverlayPosition(x: Int, y: Int) {
        try {
            getSharedPreferences(PREFS_OVERLAY, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_X, x)
                .putInt(KEY_Y, y)
                .apply()
        } catch (t: Throwable) {
            Log.w(TAG, "保存悬浮窗位置失败", t)
        }
    }

    // ---------- 状态联动 ----------

    private fun startObserving() {
        if (observeJob?.isActive == true) return
        // scope 是 Dispatchers.Main.immediate：combine 的 collect 与 render 都在主线程，直接更新 View
        observeJob = scope.launch {
            try {
                combine(repo.timer, repo.pet, repo.settings) { t, p, s -> Triple(t, p, s) }
                    .collect { (t, p, s) ->
                        val visual = PetVisualRules.visualFor(s.theme, t, p, LocalDate.now())
                        try {
                            render(visual, s.theme)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t2: Throwable) {
                            Log.w(TAG, "刷新桌宠失败", t2)
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "桌宠状态观察中断", t)
            }
        }
    }

    /**
     * 把 PetVisual 落到原生 View 上：气泡（短显逻辑）+ 主题配色 + 素材图（像素图关闭 filter）。
     * 气泡口径（架构 7.1）：待机不常驻；状态切换 / 专注开始 / 休息开始 / 完成 / 蔫时显示约 3.5 秒后淡出；
     * 新状态到来重置计时；主题切换时只重绘样式，不主动弹气泡。
     */
    private fun render(visual: PetVisual, theme: String) {
        val bubble = bubbleView ?: return
        val image = petImage ?: return

        val first = lastActivity == null
        val activityChanged = visual.activity != lastActivity
        val conditionChanged = visual.condition != lastCondition
        val changed = activityChanged || conditionChanged
        val important = visual.activity != PetActivity.IDLE ||
            visual.condition == PetCondition.TIRED || visual.condition == PetCondition.HUNGRY
        val show = if (first) important else changed && important

        applyBubbleStyle(bubble, theme)
        if (show) {
            bubble.text = visual.bubble
            bubble.visibility = View.VISIBLE
            bubbleHideJob?.cancel()
            bubbleHideJob = scope.launch {
                delay(BUBBLE_SHOW_MS)
                try {
                    bubbleView?.visibility = View.GONE
                } catch (_: Throwable) {
                }
            }
        } else if (changed || first) {
            bubbleHideJob?.cancel()
            bubble.visibility = View.GONE
        } else if (bubble.visibility == View.VISIBLE && bubble.text.toString() != visual.bubble) {
            bubble.text = visual.bubble
        }

        val res = drawableFor(visual.art)
        if (res != currentArtRes) {
            currentArtRes = res
            image.setImageResource(res)
            (image.drawable as? BitmapDrawable)?.setFilterBitmap(!isPixelArt(visual.art))
        }

        lastActivity = visual.activity
        lastCondition = visual.condition
        lastTheme = theme

        // 气泡文案变长可能把 root 撑出屏幕；等这次布局完成后夹一下（拖动中不动它）
        bubble.post { if (!dragging) clampOverlayToScreen() }
    }

    private fun drawableFor(art: PetArt): Int = when (art) {
        PetArt.UNIFORM -> R.drawable.lizi_uniform
        PetArt.OUTDOOR -> R.drawable.lizi_outdoor
        PetArt.EVENING -> R.drawable.lizi_evening
        PetArt.PIXEL_UNIFORM -> R.drawable.lizi_pixel_uniform
        PetArt.PIXEL_OUTDOOR -> R.drawable.lizi_pixel_outdoor
        PetArt.PIXEL_EVENING -> R.drawable.lizi_pixel_evening
    }

    private fun isPixelArt(art: PetArt): Boolean = when (art) {
        PetArt.PIXEL_UNIFORM, PetArt.PIXEL_OUTDOOR, PetArt.PIXEL_EVENING -> true
        else -> false
    }

    // ---------- 待机动画 ----------

    /** 上下轻浮动：translationY 0 ↔ -8dp，1.4s 一个来回，反向 + 无限循环。 */
    private fun startFloatAnimation() {
        if (floatAnimator?.isStarted == true) return
        val image = petImage ?: return
        try {
            val rise = -dp(8).toFloat()
            floatAnimator = ObjectAnimator.ofFloat(image, View.TRANSLATION_Y, 0f, rise).apply {
                duration = FLOAT_HALF_PERIOD_MS
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "启动悬浮窗浮动动画失败", t)
        }
    }

    /** 每约 6.5s 一次小动作：左右轻晃（rotation -6° → +6° → 0°）；拖动中跳过。 */
    private fun startTwitchLoop() {
        if (twitchJob?.isActive == true) return
        twitchJob = scope.launch {
            while (isActive) {
                delay(TWITCH_INTERVAL_MS)
                val image = petImage ?: continue
                if (overlayView == null || dragging) continue
                if (!Settings.canDrawOverlays(this@OverlayService)) {
                    Log.w(TAG, "悬浮窗权限已被收回，停止悬浮桌宠服务")
                    stopSelf()
                    return@launch
                }
                // 屏幕旋转 / 气泡变长后顺便把位置夹回屏内
                clampOverlayToScreen()
                try {
                    image.animate().cancel()
                    image.animate()
                        .rotation(-6f)
                        .setDuration(110L)
                        .setInterpolator(AccelerateDecelerateInterpolator())
                        .withEndAction {
                            image.animate()
                                .rotation(6f)
                                .setDuration(140L)
                                .setInterpolator(AccelerateDecelerateInterpolator())
                                .withEndAction {
                                    image.animate()
                                        .rotation(0f)
                                        .setDuration(120L)
                                        .setInterpolator(AccelerateDecelerateInterpolator())
                                        .start()
                                }
                                .start()
                        }
                        .start()
                } catch (t: Throwable) {
                    Log.w(TAG, "待机小动作失败", t)
                }
            }
        }
    }

    // ---------- 生命周期 ----------

    override fun onDestroy() {
        try {
            floatAnimator?.cancel()
        } catch (t: Throwable) {
            Log.w(TAG, "取消浮动动画失败", t)
        }
        floatAnimator = null
        try {
            petImage?.animate()?.cancel()
        } catch (_: Throwable) {
        }
        observeJob?.cancel()
        observeJob = null
        bubbleHideJob?.cancel()
        bubbleHideJob = null
        twitchJob?.cancel()
        twitchJob = null
        scope.cancel()

        val view = overlayView
        overlayView = null
        bubbleView = null
        petImage = null
        overlayParams = null
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (t: Throwable) {
                Log.w(TAG, "移除悬浮窗失败", t)
            }
        }
        isForeground = false
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (t: Throwable) {
            Log.w(TAG, "停止悬浮桌宠前台失败", t)
        }
        try {
            notificationManager().cancel(NOTIF_ID)
        } catch (t: Throwable) {
            Log.w(TAG, "清除悬浮桌宠通知失败", t)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private data class BubbleStyle(
        val background: Int,
        val textColor: Int,
        val cornerDp: Int,
        val strokeDp: Int,
        val strokeColor: Int,
    )

    companion object {
        private const val TAG = "OverlayService"

        const val ACTION_STOP = "com.focuspet.action.OVERLAY_STOP"
        const val CHANNEL_OVERLAY = "focus_overlay"
        const val NOTIF_ID = 1003

        private const val PREFS_OVERLAY = "overlay_prefs"
        private const val KEY_X = "x"
        private const val KEY_Y = "y"
        private const val PET_HEIGHT_DP = 124
        private const val REQ_OPEN_APP = 2
        private const val FLOAT_HALF_PERIOD_MS = 1400L
        private const val TWITCH_INTERVAL_MS = 6500L
        private const val BUBBLE_SHOW_MS = 3500L

        /** 启动悬浮桌宠服务；调用方（UI）负责先拿到「显示在其他应用上层」权限。 */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java))
        }

        /** 关闭悬浮桌宠：停止服务即可（onDestroy 移除窗口并撤掉通知）。 */
        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
