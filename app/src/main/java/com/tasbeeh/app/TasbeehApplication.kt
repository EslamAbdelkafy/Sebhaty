package com.tasbeeh.app

import android.app.Application
import com.tasbeeh.app.data.backup.AutoBackupManager
import com.tasbeeh.app.data.local.AppDatabase
import com.tasbeeh.app.data.preferences.SettingsDataStore
import com.tasbeeh.app.data.repository.TasbeehRepository
import com.tasbeeh.app.reminders.NotificationChannels

class TasbeehApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val autoBackupManager: AutoBackupManager by lazy { AutoBackupManager(this) }
    val repository: TasbeehRepository by lazy {
        TasbeehRepository(database, settingsStore, autoBackupManager)
    }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.createChannels(this)
    }
}
