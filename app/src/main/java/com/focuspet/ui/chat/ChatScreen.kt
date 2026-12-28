package com.focuspet.ui.chat

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuspet.domain.ChatConfig
import com.focuspet.domain.ChatFailure
import com.focuspet.domain.ChatMessage
import com.focuspet.domain.DateText
import com.focuspet.domain.PetVisual
import com.focuspet.domain.PetVisualRules
import com.focuspet.ui.AppViewModel
import com.focuspet.ui.components.AppButton
import com.focuspet.ui.components.AppDialog
import com.focuspet.ui.components.AppTextField
import com.focuspet.ui.components.AppTextButton
import com.focuspet.ui.components.BtnKind
import com.focuspet.ui.components.DialogBody
import com.focuspet.ui.components.DialogTitle
import com.focuspet.ui.components.PetHero
import com.focuspet.ui.components.TopHeader
import com.focuspet.ui.components.isPixelArt
import com.focuspet.ui.components.petArtRes
import com.focuspet.ui.theme.LocalPalette
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 空态三个快捷语（与架构 6.1 / 6.4 的演示回复关键词一一对应）。 */
private val QUICK_CHIPS = listOf("今天有点累", "陪我专注", "夸夸我")

/**
 * 聊天页（v3.2）：云端 / 预览双模式、失败重试、清空确认；无长期记忆。
 * 结构：TopHeader → 聊天头部（头像 + 栗子 + 状态 + 模式胶囊 + 清空）→ 消息区 / 空态 → 提示条 → 输入区。
 * 四主题共用同一套结构，颜色 / 圆角 / 字体全部走 [LocalPalette] token。
 */
@Composable
fun ChatScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val pet by vm.pet.collectAsStateWithLifecycle()
    val config by vm.chatConfig.collectAsStateWithLifecycle()
    val messages by vm.chatMessages.collectAsStateWithLifecycle()
    val pending by vm.chatPending.collectAsStateWithLifecycle()
    val failed by vm.chatFailed.collectAsStateWithLifecycle()
    val sending by vm.chatSending.collectAsStateWithLifecycle()
    val notice by vm.chatNotice.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    // 头部状态「形态 · 活动」（如「正常 · 待机」）与头像 / 空态桌宠素材
    val visual = PetVisualRules.visualFor(settings.theme, timer, pet, today)

    // 输入草稿：切页 / 旋转 / 进程重建后尽量保留；被拦截（未配置密钥）时也不清空
    var input by rememberSaveable { mutableStateOf("") }
    var showClear by remember { mutableStateOf(false) }
    var retrying by remember { mutableStateOf(false) }
    // 本地「正在提交」闸门：点发送到 chatSending 状态传到 UI 之间有一小段窗口，
    // 连点会并发进入 vm.sendChat → 被 repo 的 Mutex 排队后重复发送同一条；用它同步挡住第二次点击。
    var submitting by remember { mutableStateOf(false) }
    // pending 到达时已把输入清掉（见下方 LaunchedEffect）；sendChat 返回 true 时据此决定是否还要兜底清一次。
    var clearedOnPending by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val pendingText = pending
    val failure = failed
    val noticeText = notice
    // 消息区条目：已落盘消息 + 发送中（用户气泡 + 输入中）1 条 + 待重试 1 条
    val itemCount = messages.size + (if (pendingText != null) 1 else 0) + (if (failure != null) 1 else 0)
    val isEmpty = itemCount == 0

    // 进入聊天页即算「已看过入口」：隐藏底部导航小圆点（持久化）。
    // 从底部导航点进来时 FocusPetRoot 也会调一次；这里兜住「恢复到聊天页」等情况。
    LaunchedEffect(Unit) { vm.markChatEntrySeen() }

    // 已有密钥后，之前「还没配置密钥」的旧提示自动收掉，避免回来还挂着过期文案。
    LaunchedEffect(noticeText, config.useCloud, config.configured) {
        if (noticeText != null && config.useCloud && config.configured) vm.dismissChatNotice()
    }

    // 发送被接受后，repo 会把这条文本置为 pending（空 / 正忙 / 未配置密钥被拦都不会置位）：
    // 此时立刻清空输入框 —— 「发送后清空输入」，同时用户马上可以打下一句的草稿；
    // 被拦时 pending 不变，输入保留 + chatNotice 提示；重试（retrying）不误清草稿。
    LaunchedEffect(pendingText, retrying) {
        if (pendingText != null && !retrying && input.trim() == pendingText) {
            input = ""
            clearedOnPending = true
        }
    }

    // 自动滚到底：新消息 / 输入中 / 失败气泡 / 提示条出现时都重新贴底。
    // 首次加载或一次进来很多条时直接跳到底，避免长历史「飞滚」；其余用平滑滚动。
    var lastCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(itemCount, pendingText, failure, noticeText) {
        if (itemCount == 0) {
            lastCount = 0
            return@LaunchedEffect
        }
        val target = itemCount - 1
        val jump = lastCount == 0 || itemCount - lastCount > 1
        runCatching {
            if (jump) listState.scrollToItem(target) else listState.animateScrollToItem(target)
        }
        lastCount = itemCount
    }

    /**
     * 发送一条文本（输入框或快捷语共用）：
     * 只有 vm.sendChat 返回 true（已接受）才清输入；被拦 / 空 / 正忙都保留输入。
     * 清空有两条路径（都只在「已接受」时触发）：
     *  1) repo 置 pending 时由上面的 LaunchedEffect 立刻清（发送后输入框马上空出来）；
     *  2) 若回复极快、pending 还没被 UI 观察到，sendChat 返回 true 后在这里兜底清。
     * 发送期间用户若又改了草稿，两条路径都不会覆盖新草稿。
     */
    fun send(raw: String) {
        val t = raw.trim()
        if (t.isEmpty() || sending || submitting) return
        submitting = true
        clearedOnPending = false
        scope.launch {
            try {
                val accepted = vm.sendChat(t)
                if (accepted && !clearedOnPending && input.trim() == t) input = ""
            } finally {
                submitting = false
            }
        }
    }

    /** 点「重试」：重发失败的那条（不追加新消息）；重试中按钮禁用，防连点。 */
    fun retry() {
        if (retrying || sending) return
        retrying = true
        scope.launch {
            try {
                vm.retryChat()
            } finally {
                retrying = false
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopHeader(DateText.dateLabel(today), pet.level)

        ChatHeader(
            visual = visual,
            config = config,
            canClear = itemCount > 0,
            onOpenSettings = onOpenSettings,
            onClear = { showClear = true },
        )

        // 消息区：weight(1f) + LazyColumn；输入区固定在底部
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (isEmpty) {
                ChatEmpty(
                    visual = visual,
                    config = config,
                    showGuide = config.useCloud && !config.configured && noticeText == null,
                    onChip = { chip -> send(chip) },
                    onOpenSettings = onOpenSettings,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(messages, key = { it.id }) { m -> ChatMessageItem(m) }
                    if (pendingText != null) {
                        item(key = "pending") { PendingItem(pendingText) }
                    }
                    if (failure != null) {
                        item(key = "failed") { FailedItem(failure = failure, retrying = retrying, onRetry = { retry() }) }
                    }
                }
            }
        }

        // 未配置密钥被拦时的提示条：提示 + 去设置 + 关闭
        if (noticeText != null) {
            NoticeBar(
                notice = noticeText,
                onOpenSettings = onOpenSettings,
                onDismiss = { vm.dismissChatNotice() },
            )
        }

        // 输入区：圆角输入框 + 圆形纸飞机按钮
        ChatInputBar(
            input = input,
            onInputChange = { input = it },
            sending = sending,
            onSend = { send(input) },
        )
    }

    // 清空二次确认
    if (showClear) {
        AppDialog(onDismiss = { showClear = false }) {
            DialogTitle("清空对话记录？")
            Spacer(Modifier.height(6.dp))
            DialogBody("清空后聊天记录不可恢复；密钥与设置不受影响。")
            Spacer(Modifier.height(16.dp))
            AppButton(
                text = "确认清空",
                onClick = {
                    showClear = false
                    scope.launch { vm.clearChat() }
                },
                modifier = Modifier.fillMaxWidth(),
                kind = BtnKind.DANGER,
                height = 48.dp,
                onPaper = true,
            )
            Spacer(Modifier.height(8.dp))
            AppButton(
                text = "取消",
                onClick = { showClear = false },
                modifier = Modifier.fillMaxWidth(),
                kind = BtnKind.SECONDARY,
                height = 46.dp,
                onPaper = true,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 头部
// ---------------------------------------------------------------------------

@Composable
private fun ChatHeader(
    visual: PetVisual,
    config: ChatConfig,
    canClear: Boolean,
    onOpenSettings: () -> Unit,
    onClear: () -> Unit,
) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左：桌宠圆头像（圆形裁切到头部；主题 chip 底 + 细描边）
        ChatAvatar(visual)
        Spacer(Modifier.width(10.dp))

        // 中：「栗子」+ 小圆点 + 状态「形态 · 活动」
        Column(Modifier.weight(1f)) {
            Text(
                "栗子",
                color = p.text,
                fontFamily = p.headingFont,
                fontSize = 18.sp,
                fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold,
                letterSpacing = if (p.serifTitles) 2.sp else 1.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(p.accent, CircleShape))
                Spacer(Modifier.width(5.dp))
                Text(
                    visual.statusLabel,
                    color = p.muted,
                    fontSize = 11.sp,
                    letterSpacing = if (p.id == "cassette") 1.2.sp else 0.3.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        // 右：模式胶囊（点击去设置 AI 聊天）+ 清空
        Column(horizontalAlignment = Alignment.End) {
            ModePill(config = config, onClick = onOpenSettings, modifier = Modifier.widthIn(max = 154.dp))
            Spacer(Modifier.height(1.dp))
            ClearAction(enabled = canClear, onClick = onClear)
        }
    }
}

/** 圆头像：立绘 / 像素栗子裁到头部；像素素材用最近邻放大，避免糊成一团。 */
@Composable
private fun ChatAvatar(visual: PetVisual) {
    val p = LocalPalette.current
    val res = petArtRes(visual.art)
    val base = Modifier
        .size(42.dp)
        .clip(CircleShape)
        .background(p.chipBg)
        .border(1.dp, if (p.id == "glass") p.cardBorder else p.line, CircleShape)
    val pixelBitmap = if (isPixelArt(visual.art)) {
        val context = LocalContext.current
        remember(res) { BitmapFactory.decodeResource(context.resources, res)?.asImageBitmap() }
    } else {
        null
    }
    if (pixelBitmap != null) {
        Image(
            bitmap = pixelBitmap,
            contentDescription = "栗子头像",
            modifier = base,
            alignment = Alignment.TopCenter,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.None,
        )
    } else {
        Image(
            painter = painterResource(res),
            contentDescription = "栗子头像",
            modifier = base,
            alignment = Alignment.TopCenter,
            contentScale = ContentScale.Crop,
        )
    }
}

/** 模式胶囊：云端「云端 · {model}」/ 预览「预览 · 本地演示」；过长截断，点击进设置 AI 聊天。 */
@Composable
private fun ModePill(config: ChatConfig, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val cloud = config.useCloud
    val model = config.model.trim().ifBlank { "deepseek-chat" }
    val label = if (cloud) "云端 · $model" else "预览 · 本地演示"
    val shape = RoundedCornerShape(if (p.square) 2.dp else 999.dp)
    // quiet / cassette 走描边胶囊（极简 / 终端），moss / glass 走主题 chip 底
    val bg = if (p.id == "quiet" || p.id == "cassette") Color.Transparent else p.chipBg
    val border = if (p.id == "glass") p.cardBorder else p.line
    Row(
        modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(role = Role.Button, onClickLabel = "打开 AI 聊天设置", onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).background(if (cloud) p.accent else p.accent2, CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            color = p.text,
            fontSize = 11.sp,
            letterSpacing = if (p.id == "cassette") 0.6.sp else 0.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 「清空」文字按钮：>=1 条消息或有 pending/failed 时可用；无内容时置灰禁用。 */
@Composable
private fun ClearAction(enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        "清空",
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        color = if (enabled) p.text else p.muted.copy(alpha = 0.42f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
    )
}

// ---------------------------------------------------------------------------
// 空态
// ---------------------------------------------------------------------------

@Composable
private fun ChatEmpty(
    visual: PetVisual,
    config: ChatConfig,
    showGuide: Boolean,
    onChip: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val p = LocalPalette.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 小尺寸桌宠（带主题场景 / 柔光 / 像素放大），与专注页同一套素材
        PetHero(visual, petHeight = 128.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            "想聊点什么？",
            color = p.text,
            fontFamily = p.headingFont,
            fontSize = if (p.serifTitles) 24.sp else 20.sp,
            fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold,
            letterSpacing = if (p.serifTitles) 3.sp else 1.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "栗子陪你聊学习、聊心情，也可以随便说说",
            color = p.muted,
            fontSize = 12.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        QuickChips(enabled = true, onChip = onChip)

        when {
            // 云端模式 + 未配置密钥：引导去设置（发送被拦时下面已有提示条，此时不重复展示）
            showGuide -> {
                Spacer(Modifier.height(14.dp))
                Text(
                    "还没填密钥？去设置 → AI 聊天填一个；或关掉「使用云端接口」先用本地演示回复",
                    color = p.muted,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 286.dp),
                )
                Spacer(Modifier.height(10.dp))
                AppButton(
                    text = "去设置",
                    onClick = onOpenSettings,
                    modifier = Modifier.widthIn(min = 150.dp, max = 200.dp),
                    height = 44.dp,
                    fontSize = 13,
                )
            }
            // 预览模式：一行小提示，明确当前不是云端回复
            !config.useCloud -> {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(5.dp).background(p.accent2, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "预览模式 · 本地演示回复，不联网、不消耗额度",
                        color = p.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** 三个快捷语：点一下直接作为用户消息发送（未配置密钥被拦时不落消息、保留输入并出提示条）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickChips(enabled: Boolean, onChip: (String) -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.square) 2.dp else 999.dp)
    val bg = if (p.id == "quiet") Color.Transparent else p.cardBg
    val border = if (p.id == "quiet") p.line else p.cardBorder
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QUICK_CHIPS.forEach { chip ->
            Box(
                Modifier
                    .clip(shape)
                    .background(bg)
                    .border(1.dp, border, shape)
                    .clickable(enabled = enabled, role = Role.Button, onClick = { onChip(chip) })
                    .padding(horizontal = 15.dp, vertical = 11.dp),
            ) {
                Text(
                    chip,
                    color = if (enabled) p.text else p.muted.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                    letterSpacing = 0.3.sp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 消息气泡
// ---------------------------------------------------------------------------

@Composable
private fun ChatMessageItem(m: ChatMessage) {
    val user = m.role == "user"
    val ink = if (user) userBubbleFg() else petBubbleFg()
    BubbleRow(user = user) {
        BubbleSurface(user = user) {
            Text(m.text, color = ink, fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}

/** 发送中：用户气泡在右 + 栗子「输入中」气泡在左（合成一条，方便滚动定位）。 */
@Composable
private fun PendingItem(text: String) {
    Column(Modifier.fillMaxWidth()) {
        BubbleRow(user = true) {
            BubbleSurface(user = true) {
                Text(text, color = userBubbleFg(), fontSize = 14.sp, lineHeight = 22.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        BubbleRow(user = false) {
            BubbleSurface(user = false) { TypingContent() }
        }
    }
}

/** 发送失败：保留用户气泡 + 错误行「发送失败：<原因>」+「重试」（不追加新消息）。 */
@Composable
private fun FailedItem(failure: ChatFailure, retrying: Boolean, onRetry: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        BubbleRow(user = true) {
            BubbleSurface(user = true) {
                Text(failure.text, color = userBubbleFg(), fontSize = 14.sp, lineHeight = 22.sp)
            }
        }
        Spacer(Modifier.height(5.dp))
        Column(Modifier.fillMaxWidth(0.88f), horizontalAlignment = Alignment.End) {
            Text(
                "发送失败：${failure.reason}",
                color = p.dangerText,
                fontSize = 11.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.End,
            )
            Spacer(Modifier.height(5.dp))
            AppButton(
                text = if (retrying) "重试中…" else "重试",
                onClick = onRetry,
                modifier = Modifier.widthIn(min = 92.dp),
                kind = BtnKind.PRIMARY,
                enabled = !retrying,
                height = 40.dp,
                fontSize = 12,
            )
        }
    }
}

/**
 * 气泡行：左右对齐，气泡最大宽度约 78%（短消息按内容收缩，长消息换行）。
 * 外层占满宽度，内层固定 78% 宽度后再按左右对齐，这样不用写死屏幕宽度。
 */
@Composable
private fun BubbleRow(user: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth(0.78f),
            contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart,
        ) { content() }
    }
}

/** 气泡底 / 描边 / 形状：用户 = 主题强调色底 + 反色字；栗子 = 主题气泡底 + 描边 + 深色字。 */
@Composable
private fun BubbleSurface(user: Boolean, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val shape = if (p.square) {
        RoundedCornerShape(2.dp)
    } else {
        RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomStart = if (user) 18.dp else 5.dp,
            bottomEnd = if (user) 5.dp else 18.dp,
        )
    }
    val bg = if (user) userBubbleBg() else petBubbleBg()
    val border = if (user) null else petBubbleBorder()
    Box(
        Modifier
            .clip(shape)
            .background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) { content() }
}

// 主题特化：quiet 用户黑底白字、栗子透明 + 细边；cassette 用户荧光绿底深字、栗子深底绿字；
// moss 用户绿底白字、栗子米白；glass 用户松绿底白字、栗子半透明白。全部取自 palette token。
@Composable
private fun userBubbleBg(): Color {
    val p = LocalPalette.current
    return if (p.id == "quiet") p.text else p.accent
}

@Composable
private fun userBubbleFg(): Color {
    val p = LocalPalette.current
    return if (p.id == "quiet") Color.White else p.accentText
}

@Composable
private fun petBubbleBg(): Color {
    val p = LocalPalette.current
    return if (p.id == "quiet") Color.Transparent else p.cardBg
}

@Composable
private fun petBubbleFg(): Color {
    val p = LocalPalette.current
    return p.text
}

@Composable
private fun petBubbleBorder(): Color {
    val p = LocalPalette.current
    return if (p.id == "quiet" || p.id == "cassette") p.line else p.cardBorder
}

/** 「输入中」+ 三点动画；系统关闭动画（reduced-motion）时保持静态三点。 */
@Composable
private fun TypingContent() {
    val p = LocalPalette.current
    val animatorsOn = remember { runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true) }
    val inf = rememberInfiniteTransition(label = "typing")
    val d0 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(400, delayMillis = 0, easing = LinearEasing), RepeatMode.Reverse),
        label = "typing-0",
    )
    val d1 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(400, delayMillis = 150, easing = LinearEasing), RepeatMode.Reverse),
        label = "typing-1",
    )
    val d2 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(400, delayMillis = 300, easing = LinearEasing), RepeatMode.Reverse),
        label = "typing-2",
    )
    val alphas = if (animatorsOn) listOf(d0, d1, d2) else listOf(0.85f, 0.85f, 0.85f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("输入中", color = p.muted, fontSize = 12.sp, letterSpacing = 0.5.sp)
        Spacer(Modifier.width(7.dp))
        alphas.forEachIndexed { i, a ->
            if (i > 0) Spacer(Modifier.width(4.dp))
            Box(Modifier.size(5.dp).background(p.accent.copy(alpha = a), CircleShape))
        }
    }
}

// ---------------------------------------------------------------------------
// 提示条 / 输入区
// ---------------------------------------------------------------------------

/** 未配置密钥被拦时的提示条：文案 +「去设置」+ 关闭 ✕（调 dismissChatNotice）。 */
@Composable
private fun NoticeBar(notice: String, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.square) 2.dp else 12.dp)
    val bg = if (p.id == "quiet" || p.id == "cassette") Color.Transparent else p.cardBg
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 6.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, p.accent.copy(alpha = 0.45f), shape)
            .padding(start = 11.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(p.accent, CircleShape))
        Spacer(Modifier.width(7.dp))
        Text(
            notice,
            color = p.text,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f),
        )
        AppTextButton("去设置", onClick = onOpenSettings, color = p.accent, fontSize = 12)
        Box(
            Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "关闭提示", onClick = onDismiss)
                .padding(7.dp),
        ) {
            Text("✕", color = p.muted, fontSize = 11.sp)
        }
    }
}

/** 输入区：圆角输入框（≤500 字、1–4 行自动长高）+ 圆形纸飞机发送按钮。 */
@Composable
private fun ChatInputBar(
    input: String,
    onInputChange: (String) -> Unit,
    sending: Boolean,
    onSend: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        AppTextField(
            value = input,
            onValueChange = onInputChange,
            modifier = Modifier.weight(1f).heightIn(max = 112.dp),
            placeholder = "和栗子说点什么…",
            singleLine = false,
            maxLength = 500,
            imeAction = ImeAction.Send,
            onImeAction = onSend,
            textSize = 14,
            minHeight = 46.dp,
        )
        Spacer(Modifier.width(8.dp))
        SendButton(sending = sending, enabled = input.isNotBlank() && !sending, onClick = onSend)
    }
}

/** 圆形纸飞机发送按钮：主题强调色底 + 反色图标；发送中显示「…」且禁用；空输入禁用。 */
@Composable
private fun SendButton(sending: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val bg = when {
        sending -> p.accent.copy(alpha = 0.62f)
        enabled -> p.accent
        else -> p.muted.copy(alpha = 0.18f)
    }
    val fg = when {
        sending -> p.accentText
        enabled -> p.accentText
        else -> p.muted
    }
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled && !sending, role = Role.Button, onClickLabel = "发送", onClick = onClick)
            .semantics { contentDescription = if (sending) "正在发送" else "发送" },
        contentAlignment = Alignment.Center,
    ) {
        if (sending) {
            // 发送中：显示「…」（按钮已禁用）
            Text(
                "…",
                color = fg,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 5.dp),
            )
        } else {
            PaperPlaneIcon(color = fg, size = 21.dp)
        }
    }
}

/** 纸飞机图标：Canvas 自绘（不引第三方图标库）。24 视口 → size，描边圆头圆角。 */
@Composable
private fun PaperPlaneIcon(color: Color, modifier: Modifier = Modifier, size: Dp = 21.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val strokeWidth = 2.0.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // 机头（右上）→ 下翼 → 内折角 → 左翼 → 回到机头；再加一条机头到内折角的折痕
        val plane = Path().apply {
            moveTo(21.5f * s, 2.5f * s)
            lineTo(14.8f * s, 21.2f * s)
            lineTo(10.8f * s, 13.2f * s)
            lineTo(2.8f * s, 9.2f * s)
            close()
        }
        drawPath(plane, color = color, style = stroke)
        drawLine(
            color = color,
            start = Offset(21.5f * s, 2.5f * s),
            end = Offset(10.8f * s, 13.2f * s),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}
