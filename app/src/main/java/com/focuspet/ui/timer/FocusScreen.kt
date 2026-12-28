package com.focuspet.ui.timer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuspet.domain.DateText
import com.focuspet.domain.PetVisualRules
import com.focuspet.domain.TimerEngine
import com.focuspet.domain.TimerKind
import com.focuspet.domain.TimerPhase
import com.focuspet.ui.AppViewModel
import com.focuspet.ui.components.AppButton
import com.focuspet.ui.components.AppDialog
import com.focuspet.ui.components.AppProgressBar
import com.focuspet.ui.components.BtnKind
import com.focuspet.ui.components.DialogBody
import com.focuspet.ui.components.DialogTitle
import com.focuspet.ui.components.PetHero
import com.focuspet.ui.components.TopHeader
import com.focuspet.ui.components.timerStyle
import com.focuspet.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun FocusScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val p = LocalPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val pet by vm.pet.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val today = remember { LocalDate.now() }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer.isActive) {
        if (timer.isActive) {
            while (true) {
                now = System.currentTimeMillis()
                delay(200)
            }
        } else {
            now = System.currentTimeMillis()
        }
    }

    var selectedMode by remember { mutableStateOf("focus") }
    var showAbandon by remember { mutableStateOf(false) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun ensureNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.notifyOn &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val visual = PetVisualRules.visualFor(settings.theme, timer, pet, today)
    val activeMode: TimerKind = if (timer.isActive) timer.kind else when (selectedMode) {
        "short" -> TimerKind.SHORT_BREAK
        "long" -> TimerKind.LONG_BREAK
        else -> TimerKind.FOCUS
    }
    val plannedMs = when (activeMode) {
        TimerKind.FOCUS -> settings.focusMin * 60_000L
        TimerKind.SHORT_BREAK -> settings.shortBreakMin * 60_000L
        TimerKind.LONG_BREAK -> settings.longBreakMin * 60_000L
    }
    val remaining = if (timer.isActive) TimerEngine.remaining(timer, now) else plannedMs
    val progress = if (timer.isActive) TimerEngine.progress(timer, now) else 0f
    val modeLabel = when (activeMode) {
        TimerKind.FOCUS -> "专注"
        TimerKind.SHORT_BREAK -> "短休"
        TimerKind.LONG_BREAK -> "长休"
    }
    val showRoundHint = !timer.isActive && pet.roundCount > 0 && pet.roundCount % 4 == 0

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        TopHeader(DateText.dateLabel(today), pet.level)
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            PetHero(visual, petHeight = 208.dp)
            Text(
                visual.bubble,
                modifier = Modifier.fillMaxWidth(),
                color = p.muted,
                fontSize = 13.sp,
                letterSpacing = if (p.id == "cassette") 2.sp else 0.5.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            // 状态行：形态 · 活动（如「正常 · 待机」）
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(6.dp).height(6.dp).background(p.accent, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(
                    visual.statusLabel,
                    color = p.muted,
                    fontSize = 12.sp,
                    letterSpacing = if (p.id == "cassette") 1.5.sp else 0.5.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                modeLabel,
                modifier = Modifier.fillMaxWidth(),
                color = p.text,
                fontSize = 13.sp,
                letterSpacing = 4.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                DateText.timerText(remaining),
                modifier = Modifier.fillMaxWidth(),
                style = timerStyle(
                    size = if (p.id == "cassette") 64 else if (p.id == "moss") 80 else 74,
                    bold = p.id == "cassette",
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            AppProgressBar(progress, height = if (p.square) 4.dp else 6.dp)
            Spacer(Modifier.height(16.dp))

            // 模式切换：专注 / 短休 / 长休（计时中禁用）
            ModeTabs(
                active = activeMode,
                enabled = !timer.isActive,
                onSelect = { selectedMode = it },
            )
            Spacer(Modifier.height(12.dp))

            if (showRoundHint) {
                Text(
                    "该长休息了",
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    color = p.accent2,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                )
            }

            // 主按钮 + 放弃
            when {
                !timer.isActive -> {
                    val label = when (selectedMode) {
                        "short" -> "开始短休"
                        "long" -> "开始长休"
                        else -> "开始专注"
                    }
                    AppButton(
                        text = label,
                        onClick = {
                            ensureNotifPermission()
                            when (selectedMode) {
                                "short" -> vm.startBreak(TimerKind.SHORT_BREAK)
                                "long" -> vm.startBreak(TimerKind.LONG_BREAK)
                                else -> vm.startFocus()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 54.dp,
                    )
                }
                timer.phase == TimerPhase.PAUSED -> {
                    AppButton(
                        text = "继续专注",
                        onClick = { vm.resumeTimer() },
                        modifier = Modifier.fillMaxWidth(),
                        height = 54.dp,
                    )
                    Spacer(Modifier.height(10.dp))
                    AppButton(
                        text = "放弃本轮",
                        onClick = { showAbandon = true },
                        modifier = Modifier.fillMaxWidth(),
                        kind = BtnKind.SECONDARY,
                        height = 46.dp,
                    )
                }
                timer.kind == TimerKind.FOCUS -> {
                    AppButton(
                        text = "暂停",
                        onClick = { vm.pauseTimer() },
                        modifier = Modifier.fillMaxWidth(),
                        height = 54.dp,
                    )
                    Spacer(Modifier.height(10.dp))
                    AppButton(
                        text = "放弃本轮",
                        onClick = { showAbandon = true },
                        modifier = Modifier.fillMaxWidth(),
                        kind = BtnKind.SECONDARY,
                        height = 46.dp,
                    )
                }
                else -> {
                    AppButton(
                        text = "结束休息",
                        onClick = { vm.abandonTimer() },
                        modifier = Modifier.fillMaxWidth(),
                        height = 54.dp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "退出 App / 锁屏也会继续计时；到点会提醒你回来。",
                modifier = Modifier.fillMaxWidth(),
                color = p.muted.copy(alpha = 0.85f),
                fontSize = 11.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
            )
        }
    }

    if (showAbandon) {
        AppDialog(onDismiss = { showAbandon = false }) {
            DialogTitle("放弃本轮？")
            Spacer(Modifier.height(6.dp))
            DialogBody("本次不计完成，经验 +0，心情 −5。")
            Spacer(Modifier.height(16.dp))
            AppButton(
                text = "确认放弃",
                onClick = {
                    showAbandon = false
                    vm.abandonTimer()
                },
                modifier = Modifier.fillMaxWidth(),
                kind = BtnKind.DANGER,
                height = 48.dp,
                onPaper = true,
            )
            Spacer(Modifier.height(8.dp))
            AppButton(
                text = "继续专注",
                onClick = { showAbandon = false },
                modifier = Modifier.fillMaxWidth(),
                kind = BtnKind.SECONDARY,
                height = 46.dp,
                onPaper = true,
            )
        }
    }
}

@Composable
private fun ModeTabs(active: TimerKind, enabled: Boolean, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    val tabs = listOf("focus" to "专注", "short" to "短休", "long" to "长休")
    val containerShape = RoundedCornerShape(if (p.square) 2.dp else 999.dp)
    val showContainer = p.id == "moss" || p.id == "glass"
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (showContainer) Modifier
                    .clip(containerShape)
                    .background(p.surface2)
                    .border(1.dp, p.line, containerShape)
                    .padding(4.dp)
                else Modifier
            ),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEach { (id, label) ->
            val selected = (id == "focus" && active == TimerKind.FOCUS) ||
                (id == "short" && active == TimerKind.SHORT_BREAK) ||
                (id == "long" && active == TimerKind.LONG_BREAK)
            val shape = RoundedCornerShape(if (p.square) 2.dp else 999.dp)
            val bg = when {
                !selected -> Color.Transparent
                p.id == "cassette" -> p.accent
                p.id == "moss" -> p.cardBg
                p.id == "glass" -> p.accent
                p.id == "quiet" -> Color.Transparent
                else -> p.cardBg
            }
            val fg = when {
                p.id == "cassette" && selected -> p.accentText
                p.id == "glass" && selected -> Color.White
                selected -> p.text
                else -> p.muted
            }
            Box(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(bg)
                    .clickable(enabled = enabled) { onSelect(id) }
                    .padding(vertical = if (p.id == "cassette") 10.dp else 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    letterSpacing = if (p.id == "cassette") 2.sp else 1.sp,
                )
            }
        }
    }
}
