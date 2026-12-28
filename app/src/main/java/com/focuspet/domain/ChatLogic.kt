package com.focuspet.domain

/** 发给模型的一条消息（OpenAI 兼容格式）。 */
data class ApiMessage(val role: String, val content: String)

/** 一条对话（用户 / 栗子）。 */
data class ChatTurn(val role: String, val text: String)

/** system 里「主人当前状态」需要的实时信息（由仓库现算后传入；纯数据，可单测）。 */
data class ChatStateInfo(
    val condition: String,      // 正常 / 充满活力 / 疲惫 / 饥饿
    val activity: String,       // 待机 / 专注中 / 已暂停 / 休息中 / 开心
    val level: Int,
    val expInLevel: Int,
    val todayCount: Int,
    val todayMinutes: Int,
    val todayLabel: String,     // 如「12月22日 · 周二」
)

/**
 * 聊天纯规则（不依赖 Android / 网络，单测覆盖）。
 * v3.2：system = 人设 + 当前形态 / 等级 / 今日完成 + 最近 12 条上下文；不再有长期记忆。
 */
object ChatLogic {
    const val MAX_MESSAGES = 200
    const val CONTEXT_MESSAGES = 12
    const val CONTEXT_CHARS = 3000
    const val USER_TEXT_MAX_LEN = 500
    const val REPLY_MAX_LEN = 2000
    const val CHAT_MAX_TOKENS = 260
    const val CHAT_TEMPERATURE = 0.85
    const val CHAT_TIMEOUT_MS = 20_000L
    const val TEST_TIMEOUT_MS = 15_000L

    /** 云端模式 + 未配置密钥时给用户看的提示（发送被拦、不落消息）。 */
    const val MISSING_KEY_MESSAGE =
        "还没配置云端密钥，去「设置 → AI 聊天」填一个；或关掉「使用云端接口」用本地演示回复"

    /** 人设与对话约束（不含状态；状态由 [buildSystemPrompt] 拼在【主人当前状态】里）。 */
    internal const val PERSONA_PROMPT =
        "你是「栗子」，一只住在大学生手机里的校园桌宠，陪主人专注、学习、聊天。\n" +
            "说话自然、口语、简短（一般 1–3 句），像一个可靠又轻松的朋友；不要列清单、不要写小作文、\n" +
            "不要说教、不要用 Markdown 表格或代码块；不知道的事就说不知道，不编造。\n" +
            "可以轻轻引用主人的状态，但不要每句都提。"

    /** 整理用户输入：去首尾空白、截到 500 字。 */
    fun normalizeUserText(raw: String): String = raw.trim().take(USER_TEXT_MAX_LEN)

    /** 模型回复整理：去首尾空白、截到 2000 字（防止超长气泡）。 */
    fun truncateReply(raw: String): String = raw.trim().take(REPLY_MAX_LEN)

    /**
     * 只保留最近 12 条、总字数 ≤3000；至少留 1 条（刚发的那条）。
     * 超出时从最早的消息开始丢。
     */
    fun cleanHistory(history: List<ChatTurn>): List<ChatTurn> {
        val out = history.takeLast(CONTEXT_MESSAGES).toMutableList()
        var total = out.sumOf { it.text.length }
        while (out.size > 1 && total > CONTEXT_CHARS) {
            total -= out.first().text.length
            out.removeAt(0)
        }
        return out
    }

    /** system：人设 + 当前形态 / 等级 / 今日完成（对应架构附录 A.2 模板）。 */
    fun buildSystemPrompt(info: ChatStateInfo): String = buildString {
        append(PERSONA_PROMPT).append("\n\n")
        append("【主人当前状态】\n")
        append("- 栗子形态：").append(info.condition).append("（正常 / 充满活力 / 疲惫 / 饥饿）\n")
        append("- 当前活动：").append(info.activity).append("（待机 / 专注中 / 已暂停 / 休息中 / 开心）\n")
        append("- 等级：Lv.").append(info.level).append("（经验 ").append(info.expInLevel).append("/100）\n")
        append("- 今日完成：").append(info.todayCount).append(" 个专注番茄，共 ").append(info.todayMinutes).append(" 分钟\n")
        append("- 今天：").append(info.todayLabel).append("\n\n")
        append("【对话】\n下面是最近的对话，请只回复最后一条用户消息。")
    }

    /** 拼发给模型的 messages：system + 最近 12 条上下文（含本条用户消息）。 */
    fun buildApiMessages(info: ChatStateInfo, history: List<ChatTurn>): List<ApiMessage> {
        val out = mutableListOf(ApiMessage("system", buildSystemPrompt(info)))
        cleanHistory(history).forEach { turn ->
            out.add(ApiMessage(if (turn.role == "user") "user" else "assistant", turn.text))
        }
        return out
    }

    private val HTTP_CODE_RE = Regex("HTTP\\s*(\\d{3})")

    /**
     * 把 ChatApi 抛出的 raw code 翻译成用户能看到的中文短句（对应架构附录 A.4）。
     * raw：HTTP 401/403/402/404/429/其它 HTTP nnn、TIMEOUT_20/TIMEOUT_15/TIMEOUT、NETWORK、FORMAT、NO_KEY。
     */
    fun friendlyError(raw: String?): String {
        val r = raw?.trim().orEmpty()
        if (r.isEmpty()) return "连接失败，稍后再试"
        if (r == "NO_KEY") return MISSING_KEY_MESSAGE
        if (r == "NETWORK") return "网络不通，或接口不允许访问"
        if (r == "FORMAT") return "返回格式异常，稍后再试"
        when (r) {
            "TIMEOUT_20" -> return "连接超时（20 秒），检查网络后再试"
            "TIMEOUT_15" -> return "连接超时（15 秒），检查网络后再试"
            "TIMEOUT" -> return "连接超时，检查网络后再试"
        }
        val code = HTTP_CODE_RE.find(r)?.groupValues?.get(1)?.toIntOrNull()
        if (code != null) {
            return when (code) {
                401, 403 -> "密钥无效或没有权限，去「设置 → AI 聊天」检查一下"
                402 -> "账户余额不足，先换个密钥或稍后再试"
                404 -> "接口地址不对，或模型名不存在，检查一下设置"
                429 -> "请求太频繁或额度受限，缓一会儿再试"
                in 500..599 -> "服务返回异常（HTTP $code），稍后再试"
                else -> "服务返回异常（HTTP $code），稍后再试"
            }
        }
        if (r.contains("超时")) return "连接超时，检查网络后再试"
        if (r.contains("网络")) return "网络不通，或接口不允许访问"
        if (r.contains("格式")) return "返回格式异常，稍后再试"
        return "连接失败，稍后再试"
    }

    /** 「测试连接」用的最小请求（不写聊天记录、不改对话状态）。 */
    fun testMessages(): List<ApiMessage> = listOf(
        ApiMessage("system", "你是一个连接测试助手，只需回复 OK。"),
        ApiMessage("user", "ping"),
    )
}
