package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * BackupCodec 单元测试（v3.2）：FocusSession 不再有 intent；v2 往返、v1 兼容、旧备份里的 intent 字段被忽略、
 * 非法备份一律抛带中文说明的 IllegalArgumentException。
 */
class BackupCodecTest {

    private fun ts(iso: String): Long = Instant.parse(iso).toEpochMilli()

    private fun samplePayload() = BackupPayload(
        exportedAt = ts("2026-12-22T03:00:00Z"),
        pet = PetState(
            level = 3,
            exp = 210,
            mood = 96,
            streakDays = 5,
            lastCheckinDate = "2026-12-22",
            roundCount = 9,
        ),
        sessions = listOf(
            FocusSession(
                id = 101L,
                kind = "FOCUS",
                plannedMin = 25,
                startAt = ts("2026-12-22T01:35:00Z"),
                endAt = ts("2026-12-22T02:00:00Z"),
                result = "COMPLETED",
                expGain = 10,
                createdAt = ts("2026-12-22T02:00:00Z"),
            ),
            FocusSession(
                id = 102L,
                kind = "SHORT_BREAK",
                plannedMin = 5,
                startAt = ts("2026-12-22T02:00:00Z"),
                endAt = ts("2026-12-22T02:05:00Z"),
                result = "COMPLETED",
                expGain = 0,
                createdAt = ts("2026-12-22T02:05:00Z"),
            ),
            FocusSession(
                id = 103L,
                kind = "LONG_BREAK",
                plannedMin = 15,
                startAt = ts("2026-12-22T02:05:00Z"),
                endAt = ts("2026-12-22T02:20:00Z"),
                result = "ABANDONED",
                expGain = 0,
                createdAt = ts("2026-12-22T02:20:00Z"),
            ),
            FocusSession(
                id = 104L,
                kind = "FOCUS",
                plannedMin = 50,
                startAt = ts("2026-12-22T02:30:00Z"),
                endAt = null,
                result = null,
                expGain = 0,
                createdAt = ts("2026-12-22T02:30:00Z"),
            ),
        ),
        settings = SettingsSnapshot(
            focusMin = 30,
            shortBreakMin = 6,
            longBreakMin = 20,
            soundOn = false,
            vibrateOn = false,
            notifyOn = true,
            theme = "cassette",
            onboardingDone = true,
        ),
    )

    // ---------- v2 round-trip ----------

    @Test
    fun encode_isPrettyJson_withVersion2_andNoIntentField() {
        val text = BackupCodec.encode(samplePayload())

        assertTrue("encode 结果应是多行 pretty JSON，实际：${text.take(120)}", text.contains("\n") && text.lines().size > 10)
        assertTrue("应包含 \"app\": \"focuspet\"，实际：${text.take(120)}", text.contains("\"app\": \"focuspet\""))
        assertTrue("应包含 \"version\": 2，实际：${text.take(120)}", text.contains("\"version\": 2"))
        assertTrue("应保留 roundCount 字段", text.contains("\"roundCount\": 9"))
        assertTrue("应保留 theme 字段", text.contains("\"theme\": \"cassette\""))
        assertTrue("应保留 onboardingDone 字段", text.contains("\"onboardingDone\": true"))
        assertTrue("应保留 sessions 字段", text.contains("\"sessions\""))
        assertFalse("v3.2 备份不应再写 intent 字段", text.contains("intent"))
        assertTrue("应以 { 开头、} 结尾", text.trim().startsWith("{") && text.trim().endsWith("}"))
    }

    @Test
    fun decode_v2_roundTripsAllFieldsAndSessionOrder() {
        val payload = samplePayload()
        val text = BackupCodec.encode(payload)

        val decoded = BackupCodec.decode(text)

        assertEquals("round-trip 后整个 payload 应一致", payload, decoded)
        assertEquals("sessions 顺序应保持", listOf(101L, 102L, 103L, 104L), decoded.sessions.map { it.id })
        assertEquals("记录顺序与字段完整保留", payload.sessions, decoded.sessions)
        assertEquals("进行中的记录 endAt/result 仍为 null", null, decoded.sessions[3].endAt)
        assertEquals("进行中的记录 result 仍为 null", null, decoded.sessions[3].result)
        assertEquals("roundCount 应保留", 9, decoded.pet.roundCount)
        assertEquals("theme 应保留", "cassette", decoded.settings.theme)
        assertTrue("onboardingDone 应保留", decoded.settings.onboardingDone)
        assertFalse("soundOn 应保留为 false", decoded.settings.soundOn)
        assertEquals("主题之外的设置也应保留", 30, decoded.settings.focusMin)
        assertEquals("再次编码应与首次一致", text, BackupCodec.encode(decoded))
    }

    // ---------- 旧备份里的 intent 字段被忽略 ----------

    @Test
    fun decode_legacyV2WithIntentField_ignoresUnknownIntent() {
        // 旧版（12-22）导出的 v2 备份里，每条 session 还带 intent；v3.2 读取时必须忽略、不报错。
        val legacy = """
            {
              "app": "focuspet",
              "version": 2,
              "exportedAt": 1790000000000,
              "pet": {"level": 2, "exp": 110, "mood": 80, "streakDays": 4, "lastCheckinDate": "2026-12-21", "roundCount": 6},
              "sessions": [
                {
                  "id": 1, "kind": "FOCUS", "plannedMin": 25,
                  "startAt": 1000, "endAt": 1501000, "result": "COMPLETED", "expGain": 10,
                  "intent": "周三考高数", "createdAt": 1000
                },
                {
                  "id": 2, "kind": "SHORT_BREAK", "plannedMin": 5,
                  "startAt": 1501000, "endAt": 1801000, "result": "COMPLETED", "expGain": 0,
                  "intent": "", "createdAt": 1501000
                }
              ],
              "settings": {
                "focusMin": 25, "shortBreakMin": 5, "longBreakMin": 15,
                "soundOn": true, "vibrateOn": true, "notifyOn": true,
                "theme": "moss", "onboardingDone": true
              }
            }
        """.trimIndent()

        val p = BackupCodec.decode(legacy)

        assertEquals("旧 v2 仍可读取", 2, p.version)
        assertEquals("pet 字段保留", 110, p.pet.exp)
        assertEquals("roundCount 保留", 6, p.pet.roundCount)
        assertEquals("旧 intent 不影响记录顺序与数量", 2, p.sessions.size)
        assertEquals("第 1 条记录保留", 1L, p.sessions[0].id)
        assertEquals("第 1 条 kind 保留", "FOCUS", p.sessions[0].kind)
        assertEquals("第 1 条 plannedMin 保留", 25, p.sessions[0].plannedMin)
        assertEquals("第 1 条 endAt 保留", 1501000L, p.sessions[0].endAt)
        assertEquals("第 1 条 result 保留", "COMPLETED", p.sessions[0].result)
        assertEquals("第 1 条 expGain 保留", 10, p.sessions[0].expGain)
        assertEquals("第 1 条 createdAt 保留", 1000L, p.sessions[0].createdAt)
        assertEquals("第 2 条 kind 保留", "SHORT_BREAK", p.sessions[1].kind)
        assertEquals("第 2 条 result 保留", "COMPLETED", p.sessions[1].result)

        assertFalse("重新导出时不应再把旧 intent 写回去", BackupCodec.encode(p).contains("intent"))
        assertEquals("忽略 intent 后再往返仍一致", p, BackupCodec.decode(BackupCodec.encode(p)))
    }

    // ---------- v1 兼容 ----------

    @Test
    fun decode_v1_readsOldBackupWithDefaults() {
        // 手写 v1：没有 app / roundCount / theme / onboardingDone 字段；settings 也没有 theme / onboardingDone
        val v1 = """
            {
              "version": 1,
              "exportedAt": 1790000000000,
              "pet": {
                "level": 2,
                "exp": 120,
                "mood": 80,
                "streakDays": 3,
                "lastCheckinDate": "2026-12-21"
              },
              "sessions": [
                {
                  "id": 7,
                  "kind": "FOCUS",
                  "plannedMin": 25,
                  "startAt": 1000,
                  "endAt": 1501000,
                  "result": "COMPLETED",
                  "expGain": 10,
                  "createdAt": 1000
                }
              ],
              "settings": {
                "focusMin": 25,
                "shortBreakMin": 5,
                "longBreakMin": 15,
                "soundOn": true,
                "vibrateOn": true,
                "notifyOn": true
              }
            }
        """.trimIndent()

        val p = BackupCodec.decode(v1)

        assertEquals("v1 版本号保留", 1, p.version)
        assertEquals("缺失的 app 取默认值", "focuspet", p.app)
        assertEquals("exportedAt 保留", 1790000000000L, p.exportedAt)

        assertEquals("pet.level 保留", 2, p.pet.level)
        assertEquals("pet.exp 保留", 120, p.pet.exp)
        assertEquals("pet.mood 保留", 80, p.pet.mood)
        assertEquals("pet.streakDays 保留", 3, p.pet.streakDays)
        assertEquals("pet.lastCheckinDate 保留", "2026-12-21", p.pet.lastCheckinDate)
        assertEquals("v1 没有 roundCount → 默认 0", 0, p.pet.roundCount)

        val s = p.sessions.single()
        assertEquals("session.id 保留", 7L, s.id)
        assertEquals("session.kind 保留", "FOCUS", s.kind)
        assertEquals("session.plannedMin 保留", 25, s.plannedMin)
        assertEquals("session.startAt 保留", 1000L, s.startAt)
        assertEquals("session.endAt 保留", 1501000L, s.endAt)
        assertEquals("session.result 保留", "COMPLETED", s.result)
        assertEquals("session.expGain 保留", 10, s.expGain)
        assertEquals("session.createdAt 保留", 1000L, s.createdAt)

        assertEquals("v1 没有 theme → 默认 moss", "moss", p.settings.theme)
        // 架构 9.5：v1 缺 onboardingDone → 默认 true（导入后不重弹首次说明；importBackup 也会再强制置 true）
        assertTrue("v1 没有 onboardingDone → 默认 true", p.settings.onboardingDone)
        assertEquals("focusMin 保留", 25, p.settings.focusMin)
        assertEquals("shortBreakMin 保留", 5, p.settings.shortBreakMin)
        assertEquals("longBreakMin 保留", 15, p.settings.longBreakMin)
        assertTrue("soundOn 保留", p.settings.soundOn)
        assertTrue("vibrateOn 保留", p.settings.vibrateOn)
        assertTrue("notifyOn 保留", p.settings.notifyOn)
    }

    @Test
    fun decode_v1_missingPetFields_fallBackToDefaults() {
        // v1 还缺 lastCheckinDate / roundCount：取默认（null / 0），不报错
        val v1 = """
            {
              "version": 1,
              "exportedAt": 1,
              "pet": {"level": 1, "exp": 0, "mood": 70, "streakDays": 0},
              "sessions": [],
              "settings": {
                "focusMin": 25, "shortBreakMin": 5, "longBreakMin": 15,
                "soundOn": true, "vibrateOn": true, "notifyOn": true
              }
            }
        """.trimIndent()

        val p = BackupCodec.decode(v1)

        assertEquals("v1 没有 lastCheckinDate → 默认 null", null, p.pet.lastCheckinDate)
        assertEquals("v1 没有 roundCount → 默认 0", 0, p.pet.roundCount)
        assertEquals("v1 没有 theme → 默认 moss", "moss", p.settings.theme)
        assertTrue("v1 没有 onboardingDone → 默认 true", p.settings.onboardingDone)
        assertTrue("v1 没有 sessions → 空列表", p.sessions.isEmpty())

        // v1 即使显式写了 onboardingDone=false，也按架构 9.5 归一化为 true（导入后不重弹首次说明）
        val explicitFalse = v1.replace(
            "\"notifyOn\": true",
            "\"notifyOn\": true, \"onboardingDone\": false",
        )
        assertTrue("v1 显式 onboardingDone=false 也归一为 true", BackupCodec.decode(explicitFalse).settings.onboardingDone)
    }

    // ---------- 非法备份：统一抛 IllegalArgumentException（中文说明） ----------

    @Test
    fun decode_blankText_throwsChineseError() {
        listOf("", "   ", "\n\t  \n").forEach { blank ->
            assertRejects(blank, "备份文件是空的")
        }
    }

    @Test
    fun decode_badJson_throwsChineseError() {
        listOf(
            "这不是 JSON",
            """{ "version": 2, "pet": }""",
            "[]",
            "null",
        ).forEach { bad ->
            assertRejects(bad, "备份文件格式不对")
        }
    }

    @Test
    fun decode_unsupportedVersion_throwsChineseError() {
        val e0 = assertRejects(backupJson(version = 0), "不支持的备份版本：0", "当前支持")
        assertTrue("0 版本应提示支持范围，实际：${e0.message}", e0.message.orEmpty().contains("1"))
        val e3 = assertRejects(backupJson(version = 3), "不支持的备份版本：3", "当前支持")
        assertTrue("3 版本应提示支持范围，实际：${e3.message}", e3.message.orEmpty().contains("1"))
    }

    @Test
    fun decode_invalidPetValues_throwsChineseError() {
        assertRejects(backupJson(pet = """{"mood":101}"""), "备份里的心情值超出")
        assertRejects(backupJson(pet = """{"mood":-1}"""), "备份里的心情值超出")
        assertRejects(backupJson(pet = """{"exp":-10}"""), "备份里的经验值是负数")
        assertRejects(backupJson(pet = """{"roundCount":-1}"""), "备份里的完成轮次是负数")
    }

    @Test
    fun decode_invalidDurations_throwsChineseError() {
        // 设置里的时长边界：0 和 121 都非法（1–120）
        assertRejects(backupJson(settings = """{"focusMin":0}"""), "专注时长超出", "120")
        assertRejects(backupJson(settings = """{"focusMin":121}"""), "专注时长超出", "120")
        assertRejects(backupJson(settings = """{"shortBreakMin":0}"""), "短休时长超出")
        assertRejects(backupJson(settings = """{"shortBreakMin":121}"""), "短休时长超出")
        assertRejects(backupJson(settings = """{"longBreakMin":0}"""), "长休时长超出")
        assertRejects(backupJson(settings = """{"longBreakMin":121}"""), "长休时长超出")
        // 单条记录时长范围 0–120：121 非法
        assertRejects(
            backupJson(sessions = """[{"kind":"FOCUS","plannedMin":121}]"""),
            "第 1 条记录的时长超出范围",
        )
        // 记录里的负数时间戳也拒绝
        assertRejects(
            backupJson(sessions = """[{"kind":"FOCUS","endAt":-1}]"""),
            "第 1 条记录的时间戳不对",
        )
    }

    @Test
    fun decode_unknownTheme_throwsChineseError() {
        assertRejects(backupJson(settings = """{"theme":"neon"}"""), "备份里的主题不认识：neon")
        assertRejects(backupJson(settings = """{"theme":""}"""), "备份里的主题不认识")
    }

    @Test
    fun decode_unknownKindOrResult_throwsChineseError() {
        assertRejects(
            backupJson(sessions = """[{"kind":"NAP"}]"""),
            "第 1 条记录的计时类型不认识：NAP",
        )
        assertRejects(
            backupJson(sessions = """[{"kind":"FOCUS","result":"SKIPPED"}]"""),
            "第 1 条记录的结果不认识：SKIPPED",
        )
        // 第 2 条出错时应报第 2 条
        assertRejects(
            backupJson(
                sessions = """[{"kind":"FOCUS","result":"COMPLETED"},{"kind":"FOCUS","plannedMin":121}]""",
            ),
            "第 2 条记录的时长超出范围",
        )
    }

    // ---------- helpers ----------

    private fun assertRejects(json: String, vararg expectedFragments: String): IllegalArgumentException {
        val e = assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(json) }
        val msg = e.message.orEmpty()
        assertTrue("异常消息应非空，实际为空", msg.isNotBlank())
        assertTrue(
            "异常消息应是可读中文（含中文字符），实际：$msg",
            msg.any { it.code in 0x4E00..0x9FFF },
        )
        expectedFragments.forEach { fragment ->
            assertTrue("异常消息应包含「$fragment」，实际：$msg", msg.contains(fragment))
        }
        return e
    }

    private fun backupJson(
        version: Int = 2,
        pet: String = EMPTY_PET_JSON,
        sessions: String = "[]",
        settings: String = DEFAULT_SETTINGS_JSON,
    ): String =
        """{"app":"focuspet","version":$version,"exportedAt":0,"pet":$pet,"sessions":$sessions,"settings":$settings}"""

    private companion object {
        const val EMPTY_PET_JSON =
            """{"level":1,"exp":0,"mood":70,"streakDays":0,"lastCheckinDate":null,"roundCount":0}"""
        const val DEFAULT_SETTINGS_JSON =
            """{"focusMin":25,"shortBreakMin":5,"longBreakMin":15,"soundOn":true,"vibrateOn":true,"notifyOn":true,"theme":"moss","onboardingDone":false}"""
    }
}
