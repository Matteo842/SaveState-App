package com.savestate.app.data

import com.savestate.app.data.model.GameProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/**
 * The profiles and the settings of the app. They are read once, kept in memory, and written
 * to the backup folder after each change. No Android types here.
 *
 * There is one instance for the whole app, and all the work with files is done by [worker],
 * one thing at a time: a change made on the screen never waits for the disk.
 *
 * When the backup folder cannot be reached nothing is written anywhere else: the changes
 * stay in memory and [sync] writes them when the folder is back.
 *
 * @param internal internal storage, used only until the user chooses a backup folder.
 * @param chosenFolder the backup folder, or null when the user did not choose one.
 * @param worker must run one task at a time, in order.
 */
class AppStorage(
    private val internal: FileDataFolder,
    private val chosenFolder: () -> DataFolder?,
    private val worker: CoroutineDispatcher,
    private val log: (String) -> Unit = {}
) {
    /**
     * @param isLoaded false until the profiles were read: an empty list then does not mean
     *   that there are no profiles.
     * @param problem what is wrong with the folder now, for the user.
     */
    data class State(val isLoaded: Boolean = false, val problem: String? = null)

    private val scope = CoroutineScope(SupervisorJob() + worker)
    private val profilesFile = SafeFile("profiles.json") { ProfilesJson.parse(it).isHealthy }
    private val settingsFile = SafeFile("settings.json") { parseSettings(it) != null }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _profiles = MutableStateFlow<List<GameProfile>>(emptyList())
    val profiles: StateFlow<List<GameProfile>> = _profiles.asStateFlow()

    // The JSONObject inside is never changed: each change makes a new one.
    private val _settings = MutableStateFlow(JSONObject())
    val settings: StateFlow<JSONObject> = _settings.asStateFlow()

    /** Something that happened once and that the user should know, until [noticeSeen]. */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    // Used only by the worker.
    private var folder: DataFolder? = null // where the content in memory belongs; null = not read yet
    private var writtenProfiles: List<GameProfile>? = null
    private var writtenSettings: JSONObject? = null
    private var originals = emptyMap<String, JSONObject>()

    fun noticeSeen() {
        _notice.value = null
    }

    fun updateProfiles(change: (List<GameProfile>) -> List<GameProfile>) {
        _profiles.update(change)
        sync()
    }

    fun updateSettings(change: (JSONObject) -> Unit) {
        _settings.update { JSONObject(it.toString()).apply(change) }
        sync()
    }

    /** Reads the folder, if it was not possible until now, and writes what is not written yet. */
    fun sync() {
        scope.launch { syncNow() }
    }

    private fun syncNow() {
        try {
            if (folder == null) load(chosenFolder() ?: internal)
            writeChanges()
            _state.value = State(isLoaded = true)
        } catch (e: Exception) {
            log("Storage problem: $e, cause: ${e.cause}")
            val isLoaded = folder != null
            _state.value = State(isLoaded, StorageTexts.problem(isLoaded, e))
        }
    }

    /**
     * Moves to [newFolder], which receives the profiles and the settings in memory. The
     * profiles that are already there are kept. Nothing is deleted from the old folder.
     *
     * @param saveChoice remembers the new folder. It is called when everything is written:
     *   if something fails before, the app goes on with the old folder.
     * @return what to tell the user.
     */
    suspend fun changeFolder(newFolder: DataFolder, saveChoice: () -> Unit): FolderChange = withContext(worker) {
        val oldFolder = chosenFolder()
        if (newFolder == oldFolder) {
            // The same folder again, for example to give back the permission
            syncNow()
            return@withContext FolderChange(profilesFound = 0, warning = null)
        }
        val wasLoaded = folder != null
        val myProfiles = _profiles.value
        val mySettings = _settings.value
        val joined = join(newFolder, myProfiles, mySettings)
        profilesFile.write(newFolder, ProfilesJson.write(joined.profiles, joined.originals))
        settingsFile.write(newFolder, joined.settings.toString(2))
        saveChoice()

        publish(newFolder, joined, myProfiles, mySettings)
        writtenProfiles = joined.profiles
        writtenSettings = joined.settings
        syncNow()
        FolderChange(
            profilesFound = joined.foundInFolder,
            warning = when {
                oldFolder == null -> null
                !wasLoaded -> StorageTexts.OLD_FOLDER_NOT_READ
                myProfiles.isNotEmpty() -> StorageTexts.BACKUPS_STAY
                else -> null
            }
        )
    }

    /** @param profilesFound number of profiles that were already in the new folder. */
    class FolderChange(val profilesFound: Int, val warning: String?)

    /**
     * Goes back to the state before the choice of a folder. Profiles and settings are first
     * copied to the internal storage, and reach the next folder that the user chooses.
     *
     * @return false when the old folder could not be read, so its profiles are only there.
     */
    suspend fun leaveFolder(forgetChoice: () -> Unit): Boolean = withContext(worker) {
        val wasLoaded = folder != null
        if (wasLoaded && folder !== internal) {
            val myProfiles = _profiles.value
            val mySettings = _settings.value
            profilesFile.write(internal, ProfilesJson.write(myProfiles, originals))
            settingsFile.write(internal, mySettings.toString(2))
            forgetChoice()
            folder = internal
            writtenProfiles = myProfiles
            writtenSettings = mySettings
        } else {
            forgetChoice()
        }
        syncNow()
        wasLoaded
    }

    private fun load(source: DataFolder) {
        val myProfiles = _profiles.value
        val mySettings = _settings.value
        val joined = join(source, myProfiles, mySettings)
        publish(source, joined, myProfiles, mySettings)
        writtenProfiles = joined.profiles.takeIf { joined.profilesAreWritten }
        writtenSettings = joined.settings.takeIf { joined.settingsAreWritten }
        log("Loaded ${joined.profiles.size} profiles")
    }

    private fun writeChanges() {
        val target = folder ?: return
        val newProfiles = _profiles.value
        if (newProfiles != writtenProfiles) {
            profilesFile.write(target, ProfilesJson.write(newProfiles, originals))
            writtenProfiles = newProfiles
        }
        val newSettings = _settings.value
        if (newSettings !== writtenSettings) {
            settingsFile.write(target, newSettings.toString(2))
            writtenSettings = newSettings
        }
        // What was in the internal storage is now in the backup folder.
        if (target !== internal) {
            (profilesFile.fileNames + settingsFile.fileNames).forEach(internal::retire)
        }
    }

    private class Joined(
        val profiles: List<GameProfile>,
        val settings: JSONObject,
        val originals: Map<String, JSONObject>,
        val foundInFolder: Int,
        val profilesAreWritten: Boolean,
        val settingsAreWritten: Boolean,
        val notices: List<String>
    )

    /**
     * Puts together what is in [source] and what is in memory. Profiles: none is lost, and for
     * the same id the one in the folder wins, because its backups are there too. Settings: the
     * ones in memory win.
     */
    private fun join(source: DataFolder, myProfiles: List<GameProfile>, mySettings: JSONObject): Joined {
        val stored = readProfiles(source)
        val storedSettings = readSettings(source)
        val notices = listOfNotNull(stored.notice, storedSettings.notice).toMutableList()

        // Versions up to 0.9.11 wrote to the internal storage when the folder was unreachable.
        val hasLeftovers = folder == null && source !== internal
        val leftovers = if (hasLeftovers) readProfiles(internal) else null
        val leftoverSettings = if (hasLeftovers) readSettings(internal).json else null

        val storedProfiles = stored.entries.map { it.profile }
        for (mine in myProfiles) {
            val same = storedProfiles.find { it.id == mine.id }
            if (same != null && same != mine) log("Profile ${mine.id}: kept the one of the folder")
        }
        // The backups of the added profiles are not in this folder.
        val added = ProfilesJson.merge(myProfiles, leftovers?.entries.orEmpty().map { it.profile })
            .map { it.copy(backupCount = 0, lastBackup = null) }
        val profiles = ProfilesJson.merge(storedProfiles, added)
        if (leftovers != null && storedProfiles.isNotEmpty()) {
            val myIds = (storedProfiles + myProfiles).map { it.id }
            val count = leftovers.entries.count { it.profile.id !in myIds }
            if (count > 0) notices += StorageTexts.leftoversAdded(count)
        }

        val settings = overlay(storedSettings.json ?: leftoverSettings ?: JSONObject(), mySettings)
        return Joined(
            profiles = profiles,
            settings = settings,
            originals = originals + (leftovers?.entries.orEmpty() + stored.entries)
                .associate { it.profile.id to it.json },
            foundInFolder = storedProfiles.size,
            profilesAreWritten = stored.isHealthy && profiles == storedProfiles,
            settingsAreWritten = storedSettings.isHealthy && mySettings.length() == 0 &&
                (storedSettings.json != null || leftoverSettings == null),
            notices = notices
        )
    }

    private fun publish(
        source: DataFolder,
        joined: Joined,
        oldProfiles: List<GameProfile>,
        oldSettings: JSONObject
    ) {
        folder = source
        originals = joined.originals
        // If the user changed something in the meantime, the change is kept.
        if (!_profiles.compareAndSet(oldProfiles, joined.profiles)) {
            _profiles.update { ProfilesJson.merge(it, joined.profiles) }
        }
        if (!_settings.compareAndSet(oldSettings, joined.settings)) {
            _settings.update { overlay(joined.settings, it) }
        }
        if (joined.notices.isNotEmpty()) _notice.value = joined.notices.joinToString("\n\n")
    }

    private class StoredProfiles(
        val entries: List<ProfilesJson.Entry>,
        val isHealthy: Boolean,
        val notice: String?
    )

    private fun readProfiles(source: DataFolder): StoredProfiles {
        val content = profilesFile.read(source)
        val main = content.main?.let(ProfilesJson::parse)
        if (content.isHealthy && main != null) return StoredProfiles(main.entries, true, null)
        val spare = content.spare?.let(ProfilesJson::parse)
        // Never saved here: nothing to repair
        if (main == null && spare == null) return StoredProfiles(emptyList(), true, null)

        val entries = (main?.entries.orEmpty() + spare?.entries.orEmpty()).distinctBy { it.profile.id }
        val notice = if (main == null && spare?.isHealthy == true) null else StorageTexts.profilesDamaged(
            recovered = entries.size,
            isComplete = spare?.isHealthy == true,
            copy = keepDamaged(profilesFile, source)
        )
        return StoredProfiles(entries, false, notice)
    }

    private class StoredSettings(val json: JSONObject?, val isHealthy: Boolean, val notice: String?)

    private fun readSettings(source: DataFolder): StoredSettings {
        val content = settingsFile.read(source)
        if (content.isHealthy) return StoredSettings(content.main?.let(::parseSettings), true, null)
        if (content.main == null && content.spare == null) return StoredSettings(null, true, null)

        val spare = content.spare?.let(::parseSettings)
        val notice = if (content.main == null && spare != null) null else
            StorageTexts.settingsDamaged(isComplete = spare != null, copy = keepDamaged(settingsFile, source))
        return StoredSettings(spare, false, notice)
    }

    /** When the copy fails the profiles are shown all the same: SafeFile then refuses to overwrite. */
    private fun keepDamaged(file: SafeFile, source: DataFolder): String? = try {
        file.keepDamaged(source)
    } catch (e: Exception) {
        log("The damaged file cannot be copied: $e")
        null
    }

    private fun parseSettings(text: String): JSONObject? = try {
        JSONObject(text)
    } catch (e: JSONException) {
        null
    }

    private fun overlay(base: JSONObject, changes: JSONObject): JSONObject {
        val result = JSONObject(base.toString())
        for (key in changes.keys()) result.put(key, changes.get(key))
        return result
    }
}
