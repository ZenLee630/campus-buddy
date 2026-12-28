package com.focuspet.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuspet.domain.DateText
import com.focuspet.domain.FocusEvent
import com.focuspet.domain.PetState
import com.focuspet.domain.PetVisualRules
import com.focuspet.domain.SettingsSnapshot
import com.focuspet.domain.TimerKind
import com.focuspet.domain.TimerState
import com.focuspet.ui.chat.ChatScreen
import com.focuspet.ui.components.AppButton
import com.focuspet.ui.components.AppDialog
import com.focuspet.ui.components.AppTextButton
import com.focuspet.ui.components.BtnKind
import com.focuspet.ui.components.DialogBody
import com.focuspet.ui.components.DialogTitle
import com.focuspet.ui.components.NavIcon
import com.focuspet.ui.components.NavIconKind
import com.focuspet.ui.components.PetHero
import com.focuspet.ui.components.toast
import com.focuspet.ui.settings.SettingsScreen
import com.focuspet.ui.stats.StatsScreen
import com.focuspet.ui.theme.FocusPetTheme
import com.focuspet.ui.theme.LocalPalette
import com.focuspet.ui.theme.PetThemes
import com.focuspet.ui.timer.FocusScreen
import java.time.LocalDate

/** 应用根：主题 / 状态栏 / 背景装饰 / 首次说明 / 主界面 / 完成卡片。 */
@Composable
fun FocusPetRoot(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val palette = PetThemes.of(settings.theme)
    val view = LocalView.current
    val context = LocalContext.current

    SideEffect {
        (context as? Activity)?.window?.let { w ->
            w.statusBarColor = palette.bg.toArgb()
            w.navigationBarColor = palette.bg.toArgb()
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = !palette.dark
            c.isAppearanceLightNavigationBars = !palette.dark
        }
    }

    FocusPetTheme(settings.theme) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    if (palette.bgGradient != null) Brush.linearGradient(palette.bgGradient)
                    else SolidColor(palette.bg)
                )
        ) {
            // 液态玻璃：背景里两团柔光
            if (palette.bgGradient != null) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(Color(0x55F2D9A4), radius = size.width * 0.62f, center = Offset(size.width * 0.9f, size.height * 0.16f))
                    drawCircle(Color(0x445C9C7A), radius = size.width * 0.55f, center = Offset(size.width * 0.02f, size.height * 0.66f))
                }
            }
            if (!settings.onboardingDone) {
                OnboardingScreen(vm)
            } else {
                MainScaffold(vm)
            }
            // 磁带未来：扫描线
            if (palette.scanlines) {
                Canvas(Modifier.matchParentSize()) {
                    var y = 0f
                    val step = 3.dp.toPx()
                    while (y < size.height) {
                        drawLine(Color(0x0F6CFF9A), Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingScreen(vm: AppViewModel) {
    val p = LocalPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val visual = remember(settings.theme) {
        PetVisualRules.visualFor(settings.theme, TimerState(), PetState(), LocalDate.now())
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(top = 16.dp, bottom = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text(DateText.dateLabel(LocalDate.now()), color = p.muted, fontSize = 12.sp, letterSpacing = 0.5.sp)
        }
        Spacer(Modifier.weight(1f))
        PetHero(visual, petHeight = 236.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            "这是你的小宠",
            color = p.text,
            fontFamily = p.headingFont,
            fontSize = 30.sp,
            fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold,
            letterSpacing = if (p.serifTitles) 4.sp else 1.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "这是你的小宠，专注就能让它长大，所有数据只存在本机",
            color = p.muted,
            fontSize = 14.sp,
            lineHeight = 24.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "纯单机 · 无账号 · 除聊天外不联网",
            color = p.muted.copy(alpha = 0.85f),
            fontSize = 11.sp,
            letterSpacing = 0.5.sp,
        )
        Spacer(Modifier.weight(1f))
        AppButton(
            text = "开始",
            onClick = { vm.finishOnboarding() },
            modifier = Modifier.fillMaxWidth().widthIn(max = 260.dp),
            height = 54.dp,
        )
    }
}

@Composable
private fun MainScaffold(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pet by vm.pet.collectAsStateWithLifecycle()
    val event by vm.event.collectAsStateWithLifecycle()
    val chatEntrySeen by vm.chatEntrySeen.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf("focus") }
    var doneInfo by remember { mutableStateOf<FocusEvent?>(null) }

    LaunchedEffect(Unit) { vm.bootstrap() }
    LaunchedEffect(event) {
        val e = event
        if (e != null) {
            if (e.kind == "FOCUS") {
                doneInfo = e
            } else {
                context.toast(if (e.resumed) "上一次休息已结束" else "休息结束，回来继续吧")
            }
            vm.consumeEvent()
        }
    }

    // 键盘弹出时让底部导航让位。
    // 当前 Manifest 是非 edge-to-edge + adjustResize：键盘开 / 关时 WindowInsets.ime 都可能报 0
    // （isImeVisible 在该配置下关着键盘也会误报 true，已实测弃用），所以直接看窗口可见区域：
    // 屏幕高度 - 可见区域底边 > 屏幕高度的 15% 即认为输入法占了屏幕（手势导航条只有几十像素，不会误判）。
    val rootView = LocalView.current
    var imeOpen by remember { mutableStateOf(false) }
    DisposableEffect(rootView) {
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            val r = Rect()
            rootView.getWindowVisibleDisplayFrame(r)
            val screenH = rootView.resources.displayMetrics.heightPixels
            val covered = screenH - r.bottom
            imeOpen = covered > screenH * 0.15f
        }
        rootView.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { rootView.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                "focus" -> FocusScreen(vm, onOpenSettings = { tab = "settings" })
                "stats" -> StatsScreen(vm, onGoFocus = { tab = "focus" })
                "chat" -> ChatScreen(vm, onOpenSettings = { tab = "settings" })
                else -> SettingsScreen(vm)
            }
        }
        // 键盘弹出时把底部导航让给输入框（聊天页输入时更舒服）
        if (!imeOpen) {
            BottomNav(
                current = tab,
                // 还没进过聊天页时，聊天入口右上角显示小圆点；点进聊天即消失并持久化
                showChatDot = !chatEntrySeen,
                onSelect = { id ->
                    if (id == "chat") vm.markChatEntrySeen()
                    tab = id
                },
            )
        }
    }

    doneInfo?.let { info ->
        DoneDialog(
            info = info,
            pet = pet,
            settings = settings,
            onShortBreak = {
                doneInfo = null
                vm.startBreak(TimerKind.SHORT_BREAK)
                tab = "focus"
            },
            onLongBreak = {
                doneInfo = null
                vm.startBreak(TimerKind.LONG_BREAK)
                tab = "focus"
            },
            onNoBreak = {
                doneInfo = null
                tab = "focus"
            },
        )
    }
}

@Composable
private fun BottomNav(current: String, onSelect: (String) -> Unit, showChatDot: Boolean = false) {
    val p = LocalPalette.current
    val items = listOf(
        Triple("focus", "专注", NavIconKind.CLOCK),
        Triple("stats", "统计", NavIconKind.BARS),
        Triple("chat", "聊天", NavIconKind.CHAT),
        Triple("settings", "设置", NavIconKind.GEAR),
    )
    val glass = p.id == "glass"
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .then(if (glass) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier.background(p.navBg))
    ) {
        val shape = RoundedCornerShape(if (glass) 999.dp else 0.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    if (glass) Modifier
                        .shadow(8.dp, shape)
                        .clip(shape)
                        .background(p.navBg)
                        .border(1.dp, Color(0x99FFFFFF), shape)
                    else Modifier
                )
                .padding(horizontal = if (p.id == "cassette") 10.dp else 8.dp, vertical = if (p.id == "cassette") 6.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (id, label, icon) ->
                val selected = current == id
                // 聊天入口小圆点：只挂在「聊天」上；进过一次聊天页后 showChatDot=false 即消失
                val showDot = showChatDot && id == "chat"
                val itemShape = when (p.id) {
                    "moss" -> RoundedCornerShape(20.dp)
                    "glass" -> RoundedCornerShape(999.dp)
                    "cassette" -> RoundedCornerShape(0.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                val itemBg = when {
                    !selected -> Color.Transparent
                    p.id == "cassette" -> p.accent
                    p.id == "moss" -> p.navIndicator
                    p.id == "glass" -> p.accent
                    else -> Color.Transparent
                }
                val tint = when {
                    p.id == "cassette" && selected -> p.accentText
                    p.id == "glass" && selected -> Color.White
                    selected -> p.text
                    else -> p.muted
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(itemShape)
                        .background(itemBg)
                        .clickable { onSelect(id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier.padding(vertical = if (p.id == "cassette") 9.dp else 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (p.id == "quiet" && selected) {
                            Box(Modifier.width(18.dp).height(2.dp).background(p.text))
                            Spacer(Modifier.height(5.dp))
                        }
                        if (p.id != "cassette") {
                            // 图标右上角：小圆点（Box + offset，不占布局）
                            Box {
                                NavIcon(icon, tint = tint, size = 20.dp)
                                if (showDot) {
                                    ChatDot(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-3).dp))
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                        }
                        Box {
                            Text(
                                label,
                                color = tint,
                                fontSize = 11.sp,
                                fontWeight = if (selected && p.id != "quiet") FontWeight.SemiBold else FontWeight.Normal,
                                letterSpacing = 1.sp,
                            )
                            // 磁带主题没有图标（纯像素标签），小圆点挂在「聊天」文字右上角
                            if (p.id == "cassette" && showDot) {
                                ChatDot(Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-4).dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 聊天入口小圆点：约 7dp 主题强调色 + 1dp 导航底色描边（压在图标上也有清晰轮廓）；极轻呼吸，减少动效时静止。 */
@Composable
private fun ChatDot(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val animatorsOn = remember { runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true) }
    val inf = rememberInfiniteTransition(label = "chat-dot")
    val pulse by inf.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "chat-dot-pulse",
    )
    val alpha = if (animatorsOn) pulse else 1f
    Box(
        modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(p.navBg)
            .padding(1.dp)
            .clip(CircleShape)
            .background(p.accent.copy(alpha = alpha)),
    )
}

@Composable
private fun DoneDialog(
    info: FocusEvent,
    pet: PetState,
    settings: SettingsSnapshot,
    onShortBreak: () -> Unit,
    onLongBreak: () -> Unit,
    onNoBreak: () -> Unit,
) {
    val p = LocalPalette.current
    val center = p.id == "moss"
    val align = if (center) TextAlign.Center else TextAlign.Start
    // 副标题：补记优先（上一次专注已完成）→ 升级 → 普通完成；v3.2 起不再有「这轮做的」与「栗子说一句」
    val sub = when {
        info.resumed -> "上一次专注已完成"
        info.levelUp -> "栗子又长大了一点"
        else -> "栗子跳起来了"
    }
    val shouldHint = pet.roundCount > 0 && pet.roundCount % 4 == 0
    AppDialog(onDismiss = onNoBreak) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
            DialogTitle("完成啦", size = if (p.serifTitles) 30 else 26)
            Spacer(Modifier.height(4.dp))
            DialogBody(sub, align = align, size = 14)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBox("经验", "+10", Modifier.weight(1f), center)
                StatBox("心情", "+2", Modifier.weight(1f), center)
            }
            if (shouldHint) {
                Spacer(Modifier.height(10.dp))
                Text("该长休息了", color = p.onPaperAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(16.dp))
            AppButton("短休 ${settings.shortBreakMin} 分钟", onShortBreak, Modifier.fillMaxWidth(), height = 48.dp, onPaper = true)
            Spacer(Modifier.height(8.dp))
            AppButton("长休 ${settings.longBreakMin} 分钟", onLongBreak, Modifier.fillMaxWidth(), kind = BtnKind.SECONDARY, height = 46.dp, onPaper = true)
            Spacer(Modifier.height(6.dp))
            AppTextButton("先不休息", onNoBreak, Modifier.align(if (center) Alignment.CenterHorizontally else Alignment.Start), color = p.onPaperMuted, fontSize = 13)
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier, center: Boolean) {
    val p = LocalPalette.current
    Column(
        modifier
            .clip(RoundedCornerShape(if (p.square) 2.dp else 14.dp))
            .background(p.onPaper.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(label, color = p.onPaperMuted, fontSize = 11.sp, letterSpacing = 0.5.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = p.onPaper, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = p.numFont)
    }
}
