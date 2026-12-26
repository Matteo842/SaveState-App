package com.savestate.app.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Names of the folders and files inside the backup folder, and the rule that says
 * whose backup is whose. No Android types here.
 *
 * Up to version 0.9.11 the folder was the profile name alone ("Zelda"), so two profiles
 * with the same name shared it and a renamed profile lost it. New backups go to
 * "Zelda (id 1a2b3c4d)": the id never changes. Old folders stay where they are and are
 * still read; there the manifest of each backup tells which profile made it.
 */
object BackupFolders {

    /** Whose backup it is, seen from one profile. */
    enum class Owner {
        /** Made by this profile: listed, and deleted by rotation when it is too old. */
        THIS_PROFILE,

        /** Its profile was deleted or is unknown, but the name is the same: listed, never deleted by rotation. */
        NOBODY,

        /** Made by another profile: not listed. */
        OTHER
    }

    private const val MAX_NAME_BYTES = 150
    private val FOLDER_WITH_ID = Regex("^(.*) \\(id ([0-9a-z]+)\\)( \\(\\d+\\))?$")
    private val TIME_IN_NAME = Regex("_(\\d{8}_\\d{6})( \\(\\d+\\))?\\.zip$")

    fun folderName(profileName: String, profileId: String): String =
        "${shortened(legacyFolderName(profileName))} (id ${shortId(profileId)})"

    /** True for the folder of new backups of this profile, also after a rename. */
    fun isFolderOf(folderName: String, profileId: String): Boolean =
        idIn(folderName) == shortId(profileId)

    fun archiveName(profileName: String, time: Date): String =
        "Backup_${shortened(legacyFolderName(profileName))}_${timeFormat().format(time)}.zip"

    fun isBackupFile(fileName: String): Boolean =
        fileName.startsWith("Backup_") && fileName.endsWith(".zip")

    /** Time written in the file name: the date of the file changes when it is copied. */
    fun backupTime(fileName: String, lastModified: Long): Date {
        val text = TIME_IN_NAME.find(fileName)?.groupValues?.get(1) ?: return Date(lastModified)
        return try {
            timeFormat().parse(text) ?: Date(lastModified)
        } catch (e: java.text.ParseException) {
            Date(lastModified)
        }
    }

    /**
     * @param otherProfileIds ids of the other profiles that exist now
     * @param idInManifest reads the manifest of the backup; called only when the folder
     *        name does not already give the answer
     */
    fun ownerOf(
        folderName: String,
        profileName: String,
        profileId: String,
        otherProfileIds: Collection<String>,
        idInManifest: () -> String?
    ): Owner {
        val folderId = idIn(folderName)
        if (folderId == shortId(profileId)) return Owner.THIS_PROFILE

        val nameInFolder: String
        val hasOtherOwner: Boolean
        if (folderId != null) {
            nameInFolder = FOLDER_WITH_ID.find(folderName)!!.groupValues[1]
            hasOtherOwner = otherProfileIds.any { shortId(it) == folderId }
        } else {
            nameInFolder = folderName
            val id = idInManifest()
            if (id == profileId) return Owner.THIS_PROFILE
            hasOtherOwner = id != null && id in otherProfileIds
        }
        val sameName = nameInFolder == legacyFolderName(profileName) ||
            nameInFolder == shortened(legacyFolderName(profileName))
        return if (sameName && !hasOtherOwner) Owner.NOBODY else Owner.OTHER
    }

    /** True when [ownerOf] needs the manifest of each backup in this folder. */
    fun needsManifest(folderName: String): Boolean = idIn(folderName) == null

    /**
     * The backups that rotation can delete: the oldest ones over [maxBackups].
     * [newest] was just made and always stays. A negative limit means no limit.
     */
    fun <T> toRotate(older: List<T>, maxBackups: Int, time: (T) -> Date): List<T> {
        if (maxBackups < 0) return emptyList()
        val olderToKeep = (maxBackups - 1).coerceAtLeast(0)
        return older.sortedByDescending(time).drop(olderToKeep)
    }

    /** The folder name used up to version 0.9.11. Do not change it: old backups are found with it. */
    fun legacyFolderName(profileName: String): String {
        // Replace invalid characters with underscore
        val invalidChars = Regex("[<>:\"/\\\\|?*]")
        var sanitized = profileName.replace(invalidChars, "_")

        // Remove leading/trailing dots and spaces
        sanitized = sanitized.trim('.', ' ')

        // Limit length
        if (sanitized.length > 100) {
            sanitized = sanitized.take(100)
        }

        // Fallback if empty
        if (sanitized.isEmpty()) {
            sanitized = "profile_backup"
        }

        return sanitized
    }

    private fun idIn(folderName: String): String? =
        FOLDER_WITH_ID.find(folderName)?.groupValues?.get(2)

    private fun shortId(profileId: String): String =
        profileId.lowercase(Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' }.take(8).ifEmpty { "0" }

    /** A file name holds 255 bytes at most, and one Japanese letter takes 3. */
    private fun shortened(name: String): String {
        // The limit of 100 letters can cut an emoji in half.
        var result = if (name.last().isHighSurrogate()) name.dropLast(1) else name
        while (result.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES) {
            // Two chars at once when they are one symbol (an emoji), never half of it.
            result = result.dropLast(if (result.last().isLowSurrogate()) 2 else 1)
        }
        return result.trim('.', ' ')
    }

    private fun timeFormat() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
}
