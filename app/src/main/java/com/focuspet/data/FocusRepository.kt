package com.focuspet.data

import android.content.Context
import com.focuspet.domain.BackupCodec
import com.focuspet.domain.BackupPayload
import com.focuspet.domain.FocusEvent
import com.focuspet.domain.FocusSession
import com.focuspet.domain.FocusStats
import com.focuspet.domain.GrowthRules
import com.focuspet.domain.PetState
import com.focuspet.domain.SettingsSnapshot
import com.focuspet.domain.StatsCalculator
import com.focuspet.domain.TimerEngine
import com.focuspet.domain.TimerKind
import com.focuspet.domain.TimerPhase
import com.focuspet.domain.TimerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 业务仓库：计时状态机 + 记录落库 + 宠物成长 + 统计 + 备份 + 悬浮窗开关 / 聊天入口提示。
 * UI / Service 都只跟它打交道；计时状态存 `focuspet_prefs`，记录 / 宠物存 Room（仅主数据）。
 * 聊天记录 / 配置 / 密钥不在本仓库（ChatRepository / ChatConfigRepository）。
 *
 * 事件：完成 / 补记时通过 [event] 发给 UI（完成卡片或休息结束提示）；UI 消费后调 [consumeEvent]。
 */
class FocusRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val settingsRepo: SettingsRepository,
) {
    private val sessionDao = db.focusSessionDao()
    private val petDao = db.petStateDao()
    private val mutex = Mutex()

    private val _event = MutableStateFlow<FocusEvent?>(null)
    val event: StateFlow<FocusEvent?> = _event.asStateFlow()

    val settings: Flow<SettingsSnapshot> = settingsRepo.settings
    val timer: Flow<TimerState> = settingsRepo.timer
    val overlayEnabled: Flow<Boolean> = settingsRepo.overlayEnabled
    val chatEntrySeen: Flow<Boolean> = settingsRepo.chatEntrySeen
    val pet: Flow<PetState> = petDao.observe().map { it?.toDomain() ?: PetState() }
    val sessions: Flow<List<FocusSession>> = sessionDao.observeAll().map { list -> list.map { it.toDomain() } }
    val stats: Flow<FocusStats> = sessions.map { StatsCalculator.compute(it, LocalDate.now()) }

    fun consumeEvent() {
        _event.value = null
    }

    private suspend fun ensurePetLocked() {
        if (petDao.get() == null) petDao.upsert(PetState().toEntity())
    }

    /** 启动时：首次初始化宠物；对「进程被杀前还在跑的计时」做校准补记（补记会发 resumed 事件）。 */
    suspend fun ensureInitialized(now: Long = System.currentTimeMillis()): FocusEvent? = mutex.withLock {
        ensurePetLocked()
        reconcileLocked(now)
    }

    suspend fun reconcile(now: Long = System.currentTimeMillis()): FocusEvent? = mutex.withLock {
        reconcileLocked(now)
    }

    private suspend fun reconcileLocked(now: Long): FocusEvent? {
        val st = settingsRepo.readTimer()
        if (!st.isActive) return null
        if (TimerEngine.isFinished(st, now)) return finishLocked(st, now, resumed = true)
        return null
    }

    // ---------- 计时控制 ----------

    suspend fun startFocus(minutes: Int? = null, now: Long = System.currentTimeMillis()) {
        mutex.withLock {
            val st = settingsRepo.readTimer()
            if (st.isActive) return@withLock
            val s = settingsRepo.currentSettings()
            val min = (minutes ?: s.focusMin).coerceIn(1, 120)
            settingsRepo.writeTimer(TimerEngine.start(st, TimerKind.FOCUS, min * 60_000L, now))
        }
    }

    suspend fun startBreak(kind: TimerKind? = null, now: Long = System.currentTimeMillis()) {
        mutex.withLock {
            val st = settingsRepo.readTimer()
            if (st.isActive) return@withLock
            val s = settingsRepo.currentSettings()
            val pet = petDao.get()?.toDomain() ?: PetState()
            val chosen = kind ?: TimerEngine.nextBreakKind(pet.roundCount)
            val min = if (chosen == TimerKind.LONG_BREAK) s.longBreakMin else s.shortBreakMin
            settingsRepo.writeTimer(TimerEngine.start(st, chosen, min * 60_000L, now))
        }
    }

    suspend fun pause(now: Long = System.currentTimeMillis()) {
        mutex.withLock {
            val st = settingsRepo.readTimer()
            if (st.isRunning) settingsRepo.writeTimer(TimerEngine.pause(st, now))
        }
    }

    suspend fun resume(now: Long = System.currentTimeMillis()) {
        mutex.withLock {
            val st = settingsRepo.readTimer()
            if (st.phase == TimerPhase.PAUSED) settingsRepo.writeTimer(TimerEngine.resume(st, now))
        }
    }

    /** 放弃当前计时（休息时即「结束休息」）：记一条 ABANDONED；专注时心情 -5，休息不扣。 */
    suspend fun abandon(now: Long = System.currentTimeMillis()) {
        mutex.withLock {
            val st = settingsRepo.readTimer()
            if (!st.isActive) return@withLock
            sessionDao.insert(
                FocusSessionEntity(
                    kind = st.kind.name,
                    plannedMin = (st.plannedMs / 60_000L).toInt(),
                    startAt = st.originStartAt,
                    endAt = now,
                    result = "ABANDONED",
                    expGain = 0,
                    createdAt = now,
                )
            )
            if (st.kind == TimerKind.FOCUS) {
                val pet = petDao.get()?.toDomain() ?: PetState()
                petDao.upsert(GrowthRules.applyAbandoned(pet).toEntity())
            }
            settingsRepo.writeTimer(TimerEngine.abandon(st))
        }
    }

    /** 到点后调用：落库 + 成长 + 状态归位，并发出事件。不是到点状态就返回 null。 */
    suspend fun completeIfDue(now: Long = System.currentTimeMillis()): FocusEvent? = mutex.withLock {
        val st = settingsRepo.readTimer()
        if (!TimerEngine.isFinished(st, now)) return@withLock null
        finishLocked(st, now, resumed = false)
    }

    private suspend fun finishLocked(st: TimerState, now: Long, resumed: Boolean): FocusEvent {
        val plannedMin = (st.plannedMs / 60_000L).toInt()
        val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        val event: FocusEvent
        if (st.kind == TimerKind.FOCUS) {
            sessionDao.insert(
                FocusSessionEntity(
                    kind = "FOCUS",
                    plannedMin = plannedMin,
                    startAt = st.originStartAt,
                    endAt = now,
                    result = "COMPLETED",
                    expGain = GrowthRules.EXP_PER_FOCUS,
                    createdAt = now,
                )
            )
            val pet = petDao.get()?.toDomain() ?: PetState()
            val next = GrowthRules.applyFocusCompleted(pet, today)
            petDao.upsert(next.toEntity())
            settingsRepo.writeTimer(TimerEngine.finishFocus(st))
            event = FocusEvent(
                kind = "FOCUS",
                resumed = resumed,
                plannedMin = plannedMin,
                levelUp = next.level > pet.level,
            )
        } else {
            sessionDao.insert(
                FocusSessionEntity(
                    kind = st.kind.name,
                    plannedMin = plannedMin,
                    startAt = st.originStartAt,
                    endAt = now,
                    result = "COMPLETED",
                    expGain = 0,
                    createdAt = now,
                )
            )
            settingsRepo.writeTimer(TimerEngine.finishBreak(st))
            event = FocusEvent(kind = st.kind.name, resumed = resumed, plannedMin = plannedMin)
        }
        _event.value = event
        return event
    }

    // ---------- 设置 / 悬浮桌宠 / 聊天入口提示 ----------

    suspend fun updateSettings(transform: (SettingsSnapshot) -> SettingsSnapshot) = settingsRepo.updateSettings(transform)

    suspend fun setTheme(theme: String) = settingsRepo.updateSettings { it.copy(theme = theme) }

    suspend fun finishOnboarding() = settingsRepo.updateSettings { it.copy(onboardingDone = true) }

    suspend fun setOverlayEnabled(on: Boolean) = settingsRepo.setOverlayEnabled(on)

    suspend fun markChatEntrySeen() = settingsRepo.markChatEntrySeen()

    // ---------- 备份 / 清除 / 示例数据 ----------

    suspend fun exportBackup(now: Long = System.currentTimeMillis()): String {
        val payload = BackupPayload(
            exportedAt = now,
            pet = petDao.get()?.toDomain() ?: PetState(),
            sessions = sessionDao.getAll().map { it.toDomain() },
            settings = settingsRepo.currentSettings().copy(onboardingDone = true),
        )
        return BackupCodec.encode(payload)
    }

    /**
     * 导入备份：先完整解析 + 校验，再覆盖；校验失败抛 IllegalArgumentException 且旧数据原样不动。
     * 聊天记录 / 聊天配置 / 密钥 / 悬浮窗坐标不在备份里，导入不会动它们。
     */
    suspend fun importBackup(text: String) {
        val payload = BackupCodec.decode(text)
        mutex.withLock {
            sessionDao.clear()
            petDao.clear()
            payload.sessions.forEach { sessionDao.insert(it.toEntity().copy(id = 0L)) }
            petDao.upsert(payload.pet.toEntity())
            settingsRepo.updateSettings { payload.settings.copy(onboardingDone = true) }
            settingsRepo.writeTimer(TimerState())
        }
    }

    /** 清除数据：清空记录、宠物状态、进行中的计时；保留设置 / 主题 / 聊天记录 / 聊天配置 / 密钥 / 悬浮窗坐标。 */
    suspend fun clearAll() {
        mutex.withLock {
            sessionDao.clear()
            petDao.clear()
            petDao.upsert(PetState().toEntity())
            settingsRepo.writeTimer(TimerState())
        }
    }

    /** 载入一周示例数据（演示用，E4）：6 天里 8 个完成番茄、200 分钟，连续 4 天。 */
    suspend fun loadSampleData(now: Long = System.currentTimeMillis()) {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val plan = listOf(
            Triple(5, 19, 0), Triple(3, 9, 0), Triple(3, 10, 0),
            Triple(2, 14, 0), Triple(1, 9, 0), Triple(1, 10, 0),
            Triple(0, 9, 0), Triple(0, 10, 0),
        )
        mutex.withLock {
            sessionDao.clear()
            plan.forEach { (daysAgo, hour, minute) ->
                val start = today.minusDays(daysAgo.toLong()).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
                val end = start + 25 * 60_000L
                sessionDao.insert(
                    FocusSessionEntity(
                        kind = "FOCUS",
                        plannedMin = 25,
                        startAt = start,
                        endAt = end,
                        result = "COMPLETED",
                        expGain = GrowthRules.EXP_PER_FOCUS,
                        createdAt = end,
                    )
                )
            }
            petDao.upsert(
                PetState(
                    level = GrowthRules.levelOf(80),
                    exp = 80,
                    mood = 82,
                    streakDays = 4,
                    lastCheckinDate = today.toString(),
                    roundCount = 8,
                ).toEntity()
            )
            settingsRepo.writeTimer(TimerState())
        }
    }
}
