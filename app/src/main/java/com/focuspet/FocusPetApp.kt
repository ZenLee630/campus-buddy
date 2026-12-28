package com.focuspet

import android.app.Application
import com.focuspet.data.AppDatabase
import com.focuspet.data.ChatConfigRepository
import com.focuspet.data.ChatRepository
import com.focuspet.data.ChatStore
import com.focuspet.data.FileChatStore
import com.focuspet.data.FocusRepository
import com.focuspet.data.SettingsRepository

class FocusPetApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
    val chatConfigRepository: ChatConfigRepository by lazy { ChatConfigRepository(this, settingsRepository) }
    val chatStore: ChatStore by lazy { FileChatStore(this) }
    val focusRepository: FocusRepository by lazy { FocusRepository(this, database, settingsRepository) }
    val chatRepository: ChatRepository by lazy {
        ChatRepository(chatStore, chatConfigRepository, focusRepository, settingsRepository)
    }
}
