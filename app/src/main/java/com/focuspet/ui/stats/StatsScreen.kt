package com.focuspet.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuspet.domain.DateText
import com.focuspet.domain.FocusSession
import com.focuspet.domain.GrowthRules
import com.focuspet.domain.PetVisualRules
import com.focuspet.domain.StatsCalculator
import com.focuspet.ui.AppViewModel
import com.focuspet.ui.components.AppBadge
import com.focuspet.ui.components.AppButton
import com.focuspet.ui.components.AppCard
import com.focuspet.ui.components.AppProgressBar
import com.focuspet.ui.components.BtnKind
import com.focuspet.ui.components.TopHeader
import com.focuspet.ui.theme.LocalPalette
import java.time.LocalDate

@Composable
fun StatsScreen(vm: AppViewModel, onGoFocus: () -> Unit) {
    val p = LocalPalette.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    val stats = remember(sessions) { StatsCalculator.compute(sessions, today) }
    val recent = remember(sessions) { StatsCalculator.recent(sessions, 20) }
    val condition = GrowthRules.conditionOf(pet, today)
    val activity = PetVisualRules.activityOf(timer)
    val statusLabel = PetVisualRules.statusLabel(condition, activity)
    val inLevel = GrowthRules.expInLevel(pet.exp)
    var expandedId by remember { mutableStateOf<Long?>(null) }
    val maxMin = remember(stats) { maxOf(1, stats.week.maxOfOrNull { it.focusMinutes } ?: 1) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp)
    ) {
        TopHeader(DateText.dateLabel(today), pet.level)
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    "统计",
                    color = p.text,
                    fontFamily = p.headingFont,
                    fontSize = 28.sp,
                    fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold,
                    letterSpacing = if (p.serifTitles) 3.sp else 1.sp,
                )
                Box(Modifier.weight(1f))
                Text(
                    "Lv.${pet.level} · ${pet.exp} 经验",
                    color = p.muted,
                    fontSize = 12.sp,
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("今日完成", stats.todayCount.toString(), "个番茄", Modifier.weight(1f))
                StatTile("今日专注", stats.todayMinutes.toString(), "分钟", Modifier.weight(1f))
                StatTile("连续打卡", GrowthRules.effectiveStreak(pet, today).toString(), "天", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))

            AppCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("栗子状态", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Box(Modifier.weight(1f))
                    AppBadge(statusLabel, bg = p.chipBg, fg = p.text)
                }
                Spacer(Modifier.height(12.dp))
                BarRow("心情", pet.mood, 100, "${pet.mood}", p.accent2)
                Spacer(Modifier.height(10.dp))
                BarRow("经验", inLevel, 100, "$inLevel / 100", p.accent)
            }
            Spacer(Modifier.height(16.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("近 7 天", color = p.text, fontFamily = p.headingFont, fontSize = 18.sp, fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold, letterSpacing = if (p.serifTitles) 2.sp else 1.sp)
                Text("共 ${stats.weekMinutes} 分钟", color = p.muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            AppCard(padding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    stats.week.forEach { day ->
                        val isToday = day.date == today
                        val frac = if (day.focusMinutes > 0) maxOf(0.1f, day.focusMinutes.toFloat() / maxMin) else 0f
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                if (day.focusMinutes > 0) day.focusMinutes.toString() else "",
                                color = p.muted,
                                fontSize = 10.sp,
                                modifier = Modifier.height(15.dp),
                            )
                            Box(Modifier.height(78.dp), contentAlignment = Alignment.BottomCenter) {
                                if (day.focusMinutes > 0) {
                                    Box(
                                        Modifier
                                            .width(14.dp)
                                            .height((78f * frac).dp)
                                            .clip(RoundedCornerShape(if (p.square) 0.dp else 999.dp))
                                            .background(if (isToday) p.accent else p.accent.copy(alpha = 0.55f))
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (isToday) "今天" else DateText.weekShort(day.date),
                                color = if (isToday) p.text else p.muted,
                                fontSize = 10.sp,
                                fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("最近记录", color = p.text, fontFamily = p.headingFont, fontSize = 18.sp, fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold, letterSpacing = if (p.serifTitles) 2.sp else 1.sp)
                Text("共 ${sessions.size} 条", color = p.muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            if (recent.isEmpty()) {
                AppCard {
                    Text("还没有记录，去完成第一轮专注吧。", color = p.muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    AppButton("去专注", onGoFocus, Modifier.fillMaxWidth(), kind = BtnKind.SECONDARY, height = 44.dp)
                }
            } else {
                AppCard(padding = PaddingValues(0.dp)) {
                    recent.forEachIndexed { index, session ->
                        RecordRow(
                            session = session,
                            expanded = expandedId == session.id,
                            onToggle = { expandedId = if (expandedId == session.id) null else session.id },
                        )
                        if (index != recent.lastIndex) {
                            HorizontalDivider(color = p.line, thickness = 1.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (recent.isNotEmpty()) {
                Text(
                    "点一条记录看开始 / 结束 / 时长 / 结果 / 经验",
                    color = p.muted.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    AppCard(modifier = modifier, padding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)) {
        Text(label, color = p.muted, fontSize = 11.sp, letterSpacing = 0.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = p.text, fontSize = 26.sp, fontFamily = p.numFont, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(unit, color = p.muted, fontSize = 11.sp)
    }
}

@Composable
private fun BarRow(label: String, value: Int, max: Int, valueText: String, color: androidx.compose.ui.graphics.Color) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.muted, fontSize = 12.sp, modifier = Modifier.width(34.dp))
        AppProgressBar(
            fraction = value.toFloat() / max.coerceAtLeast(1),
            modifier = Modifier.weight(1f),
            height = 7.dp,
            color = color,
            track = p.line,
        )
        Spacer(Modifier.width(10.dp))
        Text(valueText, color = p.text, fontSize = 12.sp, fontFamily = p.numFont, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun RecordRow(session: FocusSession, expanded: Boolean, onToggle: () -> Unit) {
    val p = LocalPalette.current
    val kindLabel = when (session.kind) {
        "SHORT_BREAK" -> "短休"
        "LONG_BREAK" -> "长休"
        else -> "专注"
    }
    val completed = session.result == "COMPLETED"
    val resultLabel = if (completed) "完成" else "放弃"
    val expText = if (completed && session.kind == "FOCUS") "+${session.expGain}" else "—"
    val title = "${kindLabel}${resultLabel} · ${session.plannedMin} 分钟"
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    DateText.shortDateTime(session.endAt ?: session.startAt),
                    color = p.muted,
                    fontSize = 11.sp,
                )
            }
            AppBadge(
                resultLabel,
                bg = if (completed) p.chipBg else p.danger.copy(alpha = 0.12f),
                fg = if (completed) p.text else p.dangerText,
            )
            Spacer(Modifier.width(10.dp))
            Text(expText, color = if (completed && session.kind == "FOCUS") p.text else p.muted, fontSize = 12.sp, fontFamily = p.numFont, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(30.dp), textAlign = TextAlign.End)
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            val start = session.startAt
            val end = session.endAt ?: session.startAt
            Text(
                "开始 ${DateText.clock(start)} · 结束 ${DateText.clock(end)} · 时长 ${session.plannedMin} 分钟 · 结果 $resultLabel · 经验 ${if (completed && session.kind == "FOCUS") "+${session.expGain}" else "0"}",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 18.sp,
            )
        }
    }
}
