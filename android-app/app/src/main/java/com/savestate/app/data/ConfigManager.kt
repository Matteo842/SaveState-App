package com.savestate.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.asCoroutineDispatcher
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Manages the base configuration - specifically the external storage path.
 * This is the ONLY file stored in the app's internal directory.
 * Everything else (profiles, settings, backups) goes in the external folder.
 * Before the user chooses that folder, profiles and settings are in the internal directory too.
 */
class ConfigManager private constructor(private val context: Context) {
    
    companion object {
        private const val TAG = "ConfigManager"
        private const val CONFIG_FILE = "config.json"
        private const val KEY_BASE_URI = "baseUri"
        private const val KEY_BASE_PATH = "basePath" // Display path for UI

        @Volatile
        private var instance: ConfigManager? = null

        /** One for the whole app, so that two screens never write the same files at the same time. */
        fun get(context: Context): ConfigManager = instance ?: synchronized(this) {
            instance ?: ConfigManager(context.applicationContext).also { instance = it }
        }
    }

    private val internalFolder = FileDataFolder(context.filesDir)
    private val configFile = SafeFile(CONFIG_FILE) { parse(it) != null }

    // Read once, then kept here.
    private var isConfigRead = false
    private var config: JSONObject? = null

    /** The profiles and the settings of the app. */
    val storage = AppStorage(
        internal = internalFolder,
        chosenFolder = { readConfig()?.let { dataFolder(Uri.parse(it.getString(KEY_BASE_URI))) } },
        worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher(),
        log = { Log.w("AppStorage", it) }
    )

    fun dataFolder(uri: Uri): DataFolder = SafDataFolder(context.contentResolver, uri)

    private fun parse(text: String): JSONObject? = try {
        JSONObject(text).takeIf { it.optString(KEY_BASE_URI).isNotEmpty() }
    } catch (e: JSONException) {
        null
    }

    /** Returns null when no folder was chosen. Throws when the file is there and cannot be read. */
    @Synchronized
    private fun readConfig(): JSONObject? {
        if (!isConfigRead) {
            val content = configFile.read(internalFolder)
            config = content.main?.let(::parse) ?: content.spare?.let(::parse)
            isConfigRead = true
        }
        return config
    }
    
    /**
     * Gets the SAF URI for the external storage folder.
     * Returns null if not configured (first run).
     */
    fun getBaseUri(): Uri? {
        return try {
            readConfig()?.let { Uri.parse(it.getString(KEY_BASE_URI)) }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading config: ${e.message}", e)
            null
        }
    }
    
    /**
     * Gets the display path for UI (human readable).
     */
    fun getBasePath(): String? {
        return try {
            readConfig()?.optString(KEY_BASE_PATH)?.ifEmpty { null }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading base path: ${e.message}", e)
            null
        }
    }
    
    /**
     * Saves the base URI (after user selects folder via SAF). Throws if it cannot be saved.
     */
    @Synchronized
    fun saveBaseUri(uri: Uri, displayPath: String) {
        val obj = JSONObject().apply {
            put(KEY_BASE_URI, uri.toString())
            put(KEY_BASE_PATH, displayPath)
        }
        configFile.write(internalFolder, obj.toString(2))
        config = obj
        isConfigRead = true
        Log.d(TAG, "Saved base URI: $uri")
    }
    
    /**
     * Checks if a base folder has been configured.
     */
    fun isConfigured(): Boolean {
        return getBaseUri() != null
    }
    
    /**
     * Takes persistent permission for the URI.
     */
    fun takePersistentPermission(uri: Uri) {
        try {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or 
                           Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            Log.d(TAG, "Took persistent permission for: $uri")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to take persistent permission: ${e.message}", e)
        }
    }
    
    /**
     * Tells whether the app still has the permission that [takePersistentPermission] took. The
     * user can revoke it, and Android drops the oldest ones when there are too many.
     */
    fun hasPersistentPermission(uri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
    
    /**
     * Gets or creates a DocumentFile for writing files in the base folder.
     */
    fun getBaseDocumentFile(): DocumentFile? {
        val uri = getBaseUri() ?: return null
        return try {
            DocumentFile.fromTreeUri(context, uri)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting DocumentFile: ${e.message}", e)
            null
        }
    }
    
    /**
     * Clears the configuration (for reset). Throws if it cannot be cleared.
     */
    @Synchronized
    fun clearConfig() {
        configFile.fileNames.forEach(internalFolder::delete)
        config = null
        isConfigRead = true
        Log.d(TAG, "Config cleared")
    }
}
