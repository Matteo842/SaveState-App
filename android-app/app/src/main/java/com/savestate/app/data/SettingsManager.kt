package com.savestate.app.data

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.savestate.app.controller.GamepadAction
import com.savestate.app.controller.GamepadRouter
import com.savestate.app.ui.theme.AppTheme
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Manages application settings. They are kept in memory by [AppStorage], which reads them
 * once and writes them in the background: here nothing waits for the disk.
 */
class SettingsManager(
    context: Context,
    private val configManager: ConfigManager
) {
    
    companion object {
        private const val KEY_MAX_BACKUPS = "maxBackups"
        private const val DEFAULT_MAX_BACKUPS = 5
        private const val KEY_MAX_SOURCE_SIZE_MB = "maxSourceSizeMB"
        private const val DEFAULT_MAX_SOURCE_SIZE_MB = 500
        private const val KEY_COMPRESSION_LEVEL = "compressionLevel"
        private const val DEFAULT_COMPRESSION_LEVEL = 6
        private const val KEY_ROOT_MODE = "rootModeEnabled"
        private const val KEY_DARK_THEME = "darkThemeEnabled"
        private const val DEFAULT_DARK_THEME = true
        /** Which of the two dark themes: it stays written while Light is on. */
        private const val KEY_OLED_THEME = "oledThemeEnabled"
        private const val KEY_CONTROLLER_MAPPINGS = "controllerMappings"
    }

    private val storage = configManager.storage

    /** Changes each time that a setting changes. Never change the object inside. */
    val values: StateFlow<JSONObject> = storage.settings

    // Only the last theme, to draw the first screen before the settings are read.
    private val startPrefs = context.getSharedPreferences("start_screen", Context.MODE_PRIVATE)

    private fun set(key: String, value: Any) = storage.updateSettings { it.put(key, value) }

    /**
     * Gets the display path for UI.
     */
    fun getBackupPath(): String {
        return configManager.getBasePath() ?: "Not configured"
    }
    
    /**
     * Gets the DocumentFile for the backup folder.
     */
    fun getBackupDocumentFile(): DocumentFile? {
        return configManager.getBaseDocumentFile()
    }
    
    /**
     * Gets max backup count setting.
     */
    fun getMaxBackups(): Int = values.value.optInt(KEY_MAX_BACKUPS, DEFAULT_MAX_BACKUPS)
    
    /**
     * Sets max backup count.
     */
    fun setMaxBackups(count: Int) = set(KEY_MAX_BACKUPS, count)
    
    /**
     * Gets maximum source size for backup in MB (0 = unlimited).
     */
    fun getMaxSourceSizeMB(): Int =
        values.value.optInt(KEY_MAX_SOURCE_SIZE_MB, DEFAULT_MAX_SOURCE_SIZE_MB)
    
    /**
     * Sets maximum source size for backup in MB (0 = unlimited).
     */
    fun setMaxSourceSizeMB(sizeMB: Int) = set(KEY_MAX_SOURCE_SIZE_MB, sizeMB)
    
    /**
     * Gets compression level: 0 = None, 6 = Standard, 9 = Maximum.
     */
    fun getCompressionLevel(): Int =
        values.value.optInt(KEY_COMPRESSION_LEVEL, DEFAULT_COMPRESSION_LEVEL)
    
    /**
     * Sets compression level: 0 = None, 6 = Standard, 9 = Maximum.
     */
    fun setCompressionLevel(level: Int) = set(KEY_COMPRESSION_LEVEL, level)
    
    /**
     * Tells whether protected folders are turned on (Shizuku, Shevery or root). The name
     * and the key in the settings file are the ones of the old "Root Mode".
     */
    fun isRootModeEnabled(): Boolean = values.value.optBoolean(KEY_ROOT_MODE, false)
    
    /**
     * Turns protected folders on or off. See [isRootModeEnabled].
     */
    fun setRootModeEnabled(enabled: Boolean) = set(KEY_ROOT_MODE, enabled)

    /**
     * The theme of the user, Dark when nothing is written.
     *
     * Returns null only while the settings are being read and the last theme is not known
     * (first start after an update): it is better to wait than to show the wrong one.
     */
    fun getTheme(state: AppStorage.State): AppTheme? {
        val settings = values.value
        return when {
            settings.has(KEY_DARK_THEME) || settings.has(KEY_OLED_THEME) || state.isLoaded -> themeOf(
                isDark = settings.optBoolean(KEY_DARK_THEME, DEFAULT_DARK_THEME),
                isOled = settings.optBoolean(KEY_OLED_THEME, false)
            )
            startPrefs.contains(KEY_DARK_THEME) -> themeOf(
                isDark = startPrefs.getBoolean(KEY_DARK_THEME, DEFAULT_DARK_THEME),
                isOled = startPrefs.getBoolean(KEY_OLED_THEME, false)
            )
            state.problem != null -> AppTheme.DARK
            else -> null
        }
    }

    private fun themeOf(isDark: Boolean, isOled: Boolean): AppTheme = when {
        !isDark -> AppTheme.LIGHT
        isOled -> AppTheme.OLED
        else -> AppTheme.DARK
    }

    /** Remembers the theme for the next start. */
    fun rememberTheme(theme: AppTheme) {
        startPrefs.edit()
            .putBoolean(KEY_DARK_THEME, theme.isDark)
            .putBoolean(KEY_OLED_THEME, theme == AppTheme.OLED)
            .apply()
    }

    fun setTheme(theme: AppTheme) = storage.updateSettings {
        it.put(KEY_DARK_THEME, theme.isDark).put(KEY_OLED_THEME, theme == AppTheme.OLED)
    }

    /** The sun and moon button: to Light and back to the dark theme that was there before. */
    fun setDarkThemeEnabled(enabled: Boolean) = set(KEY_DARK_THEME, enabled)

    /**
     * Gets customized controller button mappings.
     */
    fun getControllerMappings(): Map<Int, GamepadAction> {
        val defaultMappings = GamepadRouter.DEFAULT_MAPPINGS
        val mappingsObj = values.value.optJSONObject(KEY_CONTROLLER_MAPPINGS) ?: return defaultMappings

        // Start with defaults so missing keys are populated
        val result = defaultMappings.toMutableMap()
        for (keyStr in mappingsObj.keys()) {
            try {
                result[keyStr.toInt()] = GamepadAction.valueOf(mappingsObj.getString(keyStr))
            } catch (e: Exception) {
                // Skip invalid mapping
            }
        }
        return result
    }
    
    /**
     * Persists customized controller button mappings.
     */
    fun setControllerMappings(mappings: Map<Int, GamepadAction>) {
        val mappingsObj = JSONObject()
        for ((keyCode, action) in mappings) {
            mappingsObj.put(keyCode.toString(), action.name)
        }
        set(KEY_CONTROLLER_MAPPINGS, mappingsObj)
    }
    
    /**
     * Gets info about the backup directory.
     */
    fun getBackupDirectoryInfo(): BackupDirectoryInfo {
        val baseDoc = configManager.getBaseDocumentFile()
        val path = configManager.getBasePath() ?: "Not configured"
        
        if (baseDoc == null || !baseDoc.exists()) {
            return BackupDirectoryInfo(
                path = path,
                exists = false,
                fileCount = 0,
                totalSizeBytes = 0
            )
        }
        
        var fileCount = 0
        var totalSize = 0L
        
        fun countFiles(doc: DocumentFile) {
            for (file in doc.listFiles()) {
                if (file.isFile) {
                    fileCount++
                    totalSize += file.length()
                } else if (file.isDirectory) {
                    countFiles(file)
                }
            }
        }
        
        countFiles(baseDoc)
        
        return BackupDirectoryInfo(
            path = path,
            exists = true,
            fileCount = fileCount,
            totalSizeBytes = totalSize
        )
    }
}

/**
 * Information about the backup directory.
 */
data class BackupDirectoryInfo(
    val path: String,
    val exists: Boolean,
    val fileCount: Int,
    val totalSizeBytes: Long
) {
    val formattedSize: String
        get() {
            val kb = totalSizeBytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            
            return when {
                gb >= 1.0 -> String.format("%.2f GB", gb)
                mb >= 1.0 -> String.format("%.2f MB", mb)
                kb >= 1.0 -> String.format("%.2f KB", kb)
                else -> "$totalSizeBytes B"
            }
        }
}
