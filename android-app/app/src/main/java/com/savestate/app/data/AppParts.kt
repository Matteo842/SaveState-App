package com.savestate.app.data

import android.content.Context
import android.net.Uri
import com.savestate.app.data.access.ProtectedAccess
import com.savestate.app.data.emulators.SaveFinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The parts of the app that do the work. There is one of each for the whole process: a backup
 * or a restore can be still running when the screen that started it is gone, and a second
 * [BackupManager] would not know it.
 */
class AppParts private constructor(context: Context) {

    val config = ConfigManager.get(context)
    val storage: AppStorage = config.storage
    val settings = SettingsManager(context, config)
    val protectedAccess = ProtectedAccess.get(context)
    val backups = BackupManager(context, settings, protectedAccess)
    val jobs = SaveJobs(CoroutineScope(SupervisorJob() + Dispatchers.IO))
    val emulators = EmulatorDetector(context)
    val saveFinder = SaveFinder(context, protectedAccess)
    val saveFolders = SaveFolderMemory(
        context.getSharedPreferences(SaveFolderMemory.PREFS_NAME, Context.MODE_PRIVATE)
    ) { config.hasPersistentPermission(Uri.parse(it)) }
    val tutorial = TutorialPreferences(context)

    companion object {
        @Volatile
        private var instance: AppParts? = null

        fun get(context: Context): AppParts = instance ?: synchronized(this) {
            instance ?: AppParts(context.applicationContext).also { instance = it }
        }
    }
}
