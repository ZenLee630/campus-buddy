package com.focuspet.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuspet.domain.PersonaRules
import com.focuspet.ui.AppViewModel
import com.focuspet.ui.components.AppButton
import com.focuspet.ui.components.AppCard
import com.focuspet.ui.components.AppDialog
import com.focuspet.ui.components.AppTextButton
import com.focuspet.ui.components.AppTextField
import com.focuspet.ui.components.BtnKind
import com.focuspet.ui.components.DialogBody
import com.focuspet.ui.components.DialogTitle
import com.focuspet.ui.components.PetSwitch
import com.focuspet.ui.components.TopHeader
import com.focuspet.ui.components.toast
import com.focuspet.ui.theme.LocalPalette
import com.focuspet.ui.theme.PetPalette
import com.focuspet.ui.theme.PetThemes
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 成功 / 已配置提示用的绿色（契约 5.3 指定）。 */
private val ChatOkGreen = Color(0xFF3F7D55)

/** 接口地址校验失败时的中文提示（与 PersonaRules 的校验规则一致）。 */
private const val ENDPOINT_ERROR = "接口地址需为 https:// 开头的完整地址（本机调试可用 http://127.0.0.1 或 http://10.0.2.2）"

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pet by vm.pet.collectAsStateWithLifecycle()
    val overlayEnabled by vm.overlayEnabled.collectAsStateWithLifecycle()
    val chatConfig by vm.chatConfig.collectAsStateWithLifecycle()
    val chatTesting by vm.chatTesting.collectAsStateWithLifecycle()
    val chatFeedback by vm.chatFeedback.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }

    // ---------- 时长 ----------
    var focusText by rememberSaveable { mutableStateOf(settings.focusMin.toString()) }
    var shortText by rememberSaveable { mutableStateOf(settings.shortBreakMin.toString()) }
    var longText by rememberSaveable { mutableStateOf(settings.longBreakMin.toString()) }
    var focusErr by remember { mutableStateOf<String?>(null) }
    var shortErr by remember { mutableStateOf<String?>(null) }
    var longErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(settings.focusMin) { if (focusErr == null && focusText.toIntOrNull() != settings.focusMin) focusText = settings.focusMin.toString() }
    LaunchedEffect(settings.shortBreakMin) { if (shortErr == null && shortText.toIntOrNull() != settings.shortBreakMin) shortText = settings.shortBreakMin.toString() }
    LaunchedEffect(settings.longBreakMin) { if (longErr == null && longText.toIntOrNull() != settings.longBreakMin) longText = settings.longBreakMin.toString() }

    fun applyDuration(raw: String, setErr: (String?) -> Unit, key: (com.focuspet.domain.SettingsSnapshot, Int) -> com.focuspet.domain.SettingsSnapshot): Boolean {
        val n = raw.toIntOrNull()
        if (n == null || n !in 1..120) {
            setErr("1–120 分钟")
            return false
        }
        setErr(null)
        vm.updateSettings { key(it, n) }
        return true
    }

    // ---------- 权限 / 结果 ----------
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.updateSettings { it.copy(notifyOn = true) }
            context.toast("通知已打开")
        } else {
            vm.updateSettings { it.copy(notifyOn = false) }
            context.toast("没拿到通知权限，完成后只在页面里提醒")
        }
    }
    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        canOverlay = Settings.canDrawOverlays(context)
        if (canOverlay) {
            vm.setOverlayEnabled(true)
            context.toast("桌面宠物已开启，去桌面看看")
        } else {
            context.toast("还没拿到悬浮窗权限，桌宠先留在 App 里")
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) canOverlay = Settings.canDrawOverlays(context)
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // ---------- AI 聊天 ----------
    var keyInput by rememberSaveable { mutableStateOf("") }
    var endpointInput by rememberSaveable { mutableStateOf(PersonaRules.DEFAULT_ENDPOINT) }
    var modelInput by rememberSaveable { mutableStateOf(PersonaRules.DEFAULT_MODEL) }
    var chatLoaded by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }
    var chatLocalError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(chatConfig) {
        if (!chatLoaded || (chatConfig.apiKey.isNotBlank() && keyInput.isEmpty())) {
            keyInput = chatConfig.apiKey
            endpointInput = chatConfig.endpoint
            modelInput = chatConfig.model
            chatLoaded = true
        }
    }
    fun saveChat() {
        if (chatTesting) return
        chatLocalError = null
        if (!chatConfig.useCloud) {
            chatLocalError = "预览模式下不保存密钥，先开启「使用云端接口」"
            return
        }
        val key = keyInput.trim()
        val keyErr = PersonaRules.validateKey(key)
        if (keyErr != null) {
            chatLocalError = keyErr
            return
        }
        val ep = PersonaRules.normalizeEndpoint(endpointInput)
        if (ep == null) {
            chatLocalError = ENDPOINT_ERROR
            return
        }
        val model = PersonaRules.normalizeModel(modelInput)
        if (vm.saveChatConfig(key, ep, model)) {
            endpointInput = ep
            modelInput = model
            context.toast("已保存密钥（仅本机）")
        } else {
            chatLocalError = "保存失败：检查密钥与接口地址"
        }
    }
    fun testChat() {
        chatLocalError = null
        // 预览模式下输入框被禁用，用既有配置；云端模式下用当前输入（未保存也可，空则回退到已存配置）。
        val key = keyInput.trim().ifEmpty { chatConfig.apiKey.trim() }
        val keyErr = PersonaRules.validateKey(key)
        if (keyErr != null) {
            chatLocalError = keyErr
            return
        }
        val ep = PersonaRules.normalizeEndpoint(endpointInput.trim().ifEmpty { chatConfig.endpoint })
        if (ep == null) {
            chatLocalError = ENDPOINT_ERROR
            return
        }
        val model = PersonaRules.normalizeModel(modelInput.trim().ifEmpty { chatConfig.model })
        vm.testChat(key, ep, model)
    }
    fun clearSavedKey() {
        keyInput = ""
        chatLoaded = true
        chatLocalError = null
        vm.clearChatKey()
        context.toast("已清除本机保存的密钥")
    }

    // ---------- 数据：SAF 导出 / 导入 ----------
    var dataFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = vm.exportBackupText()
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    ?: error("打不开目标文件")
            }.onSuccess {
                dataFeedback = true to "已导出备份（不含聊天记录、聊天配置与密钥）"
                context.toast("已导出备份")
            }.onFailure {
                dataFeedback = false to "导出失败：${it.message ?: "未知错误"}"
                context.toast("导出失败：${it.message ?: "未知错误"}")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            }.getOrElse { "" }
            if (text.isBlank()) {
                dataFeedback = false to "导入失败：读不到文件内容"
                context.toast("导入失败：读不到文件内容")
                return@launch
            }
            runCatching { vm.importBackupText(text) }
                .onSuccess {
                    dataFeedback = true to "已导入备份（聊天记录、聊天配置与密钥保持不变）"
                    context.toast("已导入备份")
                }
                .onFailure {
                    val msg = it.message ?: "格式不对"
                    dataFeedback = false to "导入失败：$msg（原数据未改动）"
                    context.toast("导入失败：$msg")
                }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        TopHeader(com.focuspet.domain.DateText.dateLabel(today), pet.level)
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(
                "设置",
                color = p.text,
                fontFamily = p.headingFont,
                fontSize = 28.sp,
                fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold,
                letterSpacing = if (p.serifTitles) 3.sp else 1.sp,
                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
            )

            // ===== 时长 =====
            SettingsSection("时长") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DurationField("专注（分钟）", focusText, { focusText = it.filter { c -> c.isDigit() }.take(3); applyDuration(focusText, { e -> focusErr = e }) { s, n -> s.copy(focusMin = n) } }, focusErr, Modifier.weight(1f))
                    DurationField("短休（分钟）", shortText, { shortText = it.filter { c -> c.isDigit() }.take(3); applyDuration(shortText, { e -> shortErr = e }) { s, n -> s.copy(shortBreakMin = n) } }, shortErr, Modifier.weight(1f))
                    DurationField("长休（分钟）", longText, { longText = it.filter { c -> c.isDigit() }.take(3); applyDuration(longText, { e -> longErr = e }) { s, n -> s.copy(longBreakMin = n) } }, longErr, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("1–120 分钟；改完后新开始的番茄按新时长走（进行中的不变）。", color = p.muted, fontSize = 11.sp, lineHeight = 17.sp)
            }

            // ===== 提醒 =====
            SettingsSection("提醒") {
                ToggleRow("声音", "完成 / 休息结束时播放系统通知音", settings.soundOn) { on ->
                    vm.updateSettings { it.copy(soundOn = on) }
                }
                ToggleRow("震动", "完成 / 休息结束时震两下", settings.vibrateOn) { on ->
                    vm.updateSettings { it.copy(vibrateOn = on) }
                }
                ToggleRow(
                    "通知",
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Android 13+ 需要授权通知权限" else "完成后弹系统通知",
                    settings.notifyOn,
                ) { on ->
                    if (!on) {
                        vm.updateSettings { it.copy(notifyOn = false) }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        vm.updateSettings { it.copy(notifyOn = true) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("专注完成 / 休息结束时触发。三个开关互相独立：关掉通知时，声音和震动仍按各自开关生效；没拿到通知权限时只在 App 内提示。", color = p.muted, fontSize = 11.sp, lineHeight = 17.sp)
            }

            // ===== 桌面宠物 =====
            SettingsSection("桌面宠物") {
                ToggleRow(
                    "显示在桌面",
                    if (canOverlay) "已授权悬浮窗 · 可拖动 / 点它回 App" else "需要「显示在其他应用上层」权限",
                    overlayEnabled,
                ) { on ->
                    if (!on) {
                        vm.setOverlayEnabled(false)
                    } else if (!canOverlay) {
                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        runCatching { overlayPermission.launch(intent) }.onFailure {
                            context.toast("这台设备没有悬浮窗授权页，去系统设置里找「显示在其他应用上层」")
                        }
                    } else {
                        vm.setOverlayEnabled(true)
                        context.toast("桌面宠物已开启，去桌面看看")
                    }
                }
                if (!canOverlay) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "还没拿到悬浮窗权限：点下面的「去授权悬浮窗」，在系统设置里允许「显示在其他应用上层」；回来后会默认开启。",
                        color = p.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    AppButton(
                        text = "去授权悬浮窗",
                        onClick = {
                            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            runCatching { overlayPermission.launch(intent) }.onFailure {
                                context.toast("这台设备没有悬浮窗授权页，去系统设置里找「显示在其他应用上层」")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        kind = BtnKind.SECONDARY,
                        height = 42.dp,
                        fontSize = 13,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("把栗子放到桌面上：可拖动、待机时轻轻晃动，点它回到 App；待机不显示气泡，专注 / 休息 / 状态变化时气泡会短显几秒。悬浮窗服务会挂一条低优先级通知。Android 14/15 与部分国产 ROM 对悬浮窗与后台服务有限制。", color = p.muted, fontSize = 11.sp, lineHeight = 17.sp)
            }

            // ===== 界面风格 =====
            SettingsSection("界面风格") {
                PetThemes.all.forEachIndexed { index, pal ->
                    ThemeRow(pal, selected = settings.theme == pal.id) { vm.setTheme(pal.id) }
                    if (index != PetThemes.all.lastIndex) Spacer(Modifier.height(6.dp))
                }
            }

            // ===== AI 聊天 =====
            SettingsSection("AI 聊天") {
                Text(
                    "给栗子接上云端模型（OpenAI 兼容接口）。密钥只保存本机，不进备份；只有聊天与「测试连接」会联网。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(4.dp))
                ToggleRow(
                    "使用云端接口",
                    "开启：云端模型回复；关闭：预览模式（本地演示回复，不联网）",
                    chatConfig.useCloud,
                ) { on ->
                    chatLocalError = null
                    vm.setUseCloud(on)
                    vm.clearChatFeedback()
                }
                Spacer(Modifier.height(8.dp))

                Text("API 密钥", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(5.dp))
                Row(
                    Modifier.alpha(if (chatConfig.useCloud) 1f else 0.55f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it.trim(); chatLocalError = null },
                        modifier = Modifier.weight(1f),
                        placeholder = "sk-…",
                        enabled = chatConfig.useCloud,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        imeAction = ImeAction.Done,
                        onImeAction = { saveChat() },
                    )
                    Spacer(Modifier.width(4.dp))
                    AppTextButton(if (showKey) "隐藏" else "显示", onClick = { showKey = !showKey }, color = p.muted, fontSize = 12)
                }
                Spacer(Modifier.height(8.dp))
                Text("接口地址", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(5.dp))
                AppTextField(
                    value = endpointInput,
                    onValueChange = { endpointInput = it.trim(); chatLocalError = null },
                    modifier = Modifier.fillMaxWidth().alpha(if (chatConfig.useCloud) 1f else 0.55f),
                    placeholder = PersonaRules.DEFAULT_ENDPOINT,
                    enabled = chatConfig.useCloud,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                    textSize = 12,
                )
                Spacer(Modifier.height(8.dp))
                Text("模型名", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(5.dp))
                AppTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it.trim(); chatLocalError = null },
                    modifier = Modifier.fillMaxWidth().alpha(if (chatConfig.useCloud) 1f else 0.55f),
                    placeholder = PersonaRules.DEFAULT_MODEL,
                    enabled = chatConfig.useCloud,
                    imeAction = ImeAction.Done,
                    onImeAction = { saveChat() },
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(
                        text = "保存密钥",
                        onClick = { saveChat() },
                        modifier = Modifier.weight(1f),
                        enabled = chatConfig.useCloud && !chatTesting,
                        height = 44.dp,
                        fontSize = 13,
                    )
                    AppButton(
                        text = if (chatTesting) "测试中…" else "测试连接",
                        onClick = { testChat() },
                        modifier = Modifier.weight(1f),
                        kind = BtnKind.SECONDARY,
                        enabled = !chatTesting,
                        height = 44.dp,
                        fontSize = 13,
                    )
                }
                Spacer(Modifier.height(8.dp))
                AppButton(
                    text = "清除密钥",
                    onClick = { clearSavedKey() },
                    modifier = Modifier.fillMaxWidth(),
                    kind = BtnKind.DANGER,
                    enabled = chatConfig.configured || keyInput.isNotEmpty(),
                    height = 42.dp,
                    fontSize = 13,
                )

                // 状态行：预览 / 云端已配置 / 云端未配置
                Spacer(Modifier.height(10.dp))
                val statusText = when {
                    !chatConfig.useCloud -> "预览模式 · 不保存密钥"
                    chatConfig.configured -> "已配置 · 云端模式（${PersonaRules.maskKey(chatConfig.apiKey)}）"
                    else -> "未配置密钥 · 云端模式"
                }
                val statusDot = when {
                    !chatConfig.useCloud -> p.muted
                    chatConfig.configured -> ChatOkGreen
                    else -> p.dangerText
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .width(7.dp)
                            .height(7.dp)
                            .background(statusDot, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        statusText,
                        color = if (chatConfig.useCloud && chatConfig.configured) p.text else p.muted,
                        fontSize = 12.sp,
                    )
                }

                val feedback = chatLocalError ?: chatFeedback?.text
                val feedbackErr = chatLocalError != null || chatFeedback?.ok == false
                if (feedback != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        feedback,
                        color = if (feedbackErr) p.dangerText else ChatOkGreen,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "密钥只存在本机，不随备份导出、不上传；只有聊天和「测试连接」会请求这个地址。预览模式不联网、不保存密钥。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "密钥明文存在本机 App 数据里（DataStore），仅适合本地工具；公共设备用完点「清除密钥」。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            }

            // ===== 数据 =====
            SettingsSection("数据") {
                AppButton(
                    text = "导出为 JSON 文件",
                    onClick = { exportLauncher.launch("focuspet-backup-${LocalDate.now()}.json") },
                    modifier = Modifier.fillMaxWidth(),
                    kind = BtnKind.SECONDARY,
                    height = 44.dp,
                    fontSize = 13,
                )
                Spacer(Modifier.height(8.dp))
                AppButton(
                    text = "导入 JSON 文件",
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth(),
                    kind = BtnKind.SECONDARY,
                    height = 44.dp,
                    fontSize = 13,
                )
                Spacer(Modifier.height(8.dp))
                AppButton(
                    text = "载入一周示例数据（演示用）",
                    onClick = {
                        vm.loadSampleData()
                        dataFeedback = true to "已载入一周示例数据（8 个完成番茄 / 200 分钟）"
                        context.toast("已载入一周示例数据")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    kind = BtnKind.SECONDARY,
                    height = 42.dp,
                    fontSize = 13,
                )
                Spacer(Modifier.height(8.dp))
                AppButton(
                    text = "清除数据",
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    kind = BtnKind.DANGER,
                    height = 42.dp,
                    fontSize = 13,
                )
                dataFeedback?.let { (ok, msg) ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, color = if (ok) ChatOkGreen else p.dangerText, fontSize = 12.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text("备份包含记录、宠物状态与设置；不含聊天记录、聊天配置与密钥。导入失败不会改动原有数据；清除数据只清记录与宠物状态。", color = p.muted, fontSize = 11.sp, lineHeight = 17.sp)
            }

            // ===== 关于 =====
            SettingsSection("关于") {
                Text("专注小宠 v3.2 · 把番茄钟的专注时长，变成一只校园桌宠的成长。", color = p.text, fontSize = 13.sp, lineHeight = 21.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "专注、记录与桌面宠物不依赖网络；聊天需配置云端接口，数据只存在本机。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Android 原生版：Kotlin + Jetpack Compose + Room + DataStore。聊天记录与密钥单独保存在本机，不写入数据库、不进备份；无账号、无埋点。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "隐私说明：聊天时只会把栗子的人设、你的形态 / 等级 / 今日完成、最近 12 条对话和这条新消息发给你配置的模型接口；不发送设备信息、联系人、文件或位置。介意的话别在聊天里发敏感信息。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }

    if (showClearConfirm) {
        AppDialog(onDismiss = { showClearConfirm = false }) {
            DialogTitle("清除所有数据？")
            Spacer(Modifier.height(6.dp))
            DialogBody("清空全部专注记录与栗子状态（回到 1 级、经验 0、心情 70、连续 0），不可恢复。设置、聊天记录、聊天配置与密钥单独保存，不受影响。")
            Spacer(Modifier.height(16.dp))
            AppButton(
                text = "确认清除",
                onClick = {
                    showClearConfirm = false
                    vm.clearAll()
                    dataFeedback = true to "已清除记录与宠物状态"
                    context.toast("已清除记录与宠物状态")
                },
                modifier = Modifier.fillMaxWidth(),
                kind = BtnKind.DANGER,
                height = 46.dp,
                onPaper = true,
            )
            Spacer(Modifier.height(8.dp))
            AppButton(
                text = "取消",
                onClick = { showClearConfirm = false },
                modifier = Modifier.fillMaxWidth(),
                kind = BtnKind.SECONDARY,
                height = 44.dp,
                onPaper = true,
            )
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            color = p.text,
            fontFamily = p.headingFont,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        AppCard { content() }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun DurationField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    Column(modifier) {
        Text(label, color = p.muted, fontSize = 11.sp, letterSpacing = 0.3.sp)
        Spacer(Modifier.height(5.dp))
        AppTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
            textSize = 15,
            minHeight = 44.dp,
        )
        if (error != null) {
            Spacer(Modifier.height(3.dp))
            Text(error, color = p.dangerText, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = p.muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        PetSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ThemeRow(pal: PetPalette, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.square) 2.dp else 14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) p.chipBg else Color.Transparent)
            .border(1.dp, if (selected) p.accent else p.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 主题配色小样：背景 + 强调色
        Box(
            Modifier
                .width(30.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(if (pal.square) 2.dp else 15.dp))
                .background(pal.bg)
                .border(1.dp, pal.line, RoundedCornerShape(if (pal.square) 2.dp else 15.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(11.dp).height(11.dp).background(pal.accent, CircleShape))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(pal.label, color = p.text, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Spacer(Modifier.height(1.dp))
            Text(pal.desc, color = p.muted, fontSize = 10.sp)
        }
        if (selected) {
            Box(Modifier.width(9.dp).height(9.dp).background(p.accent, CircleShape))
        } else {
            Box(Modifier.width(9.dp).height(9.dp).border(1.dp, p.muted.copy(alpha = 0.5f), CircleShape))
        }
    }
}
