package com.savestate.app.data

/** What the user reads about the storage of profiles and settings. */
object StorageTexts {

    /** @param isLoaded true when the profiles are in memory and only the last changes are at risk. */
    fun problem(isLoaded: Boolean, error: Exception): String {
        val advice = "If the folder is on an SD card, check the card. " +
            "You can also select the folder again in Settings."
        return when {
            error is FolderUnreachable && isLoaded ->
                "SaveState cannot reach your backup folder, so your last changes are not saved yet. " +
                    "They will be saved when the folder is back: do not close the app before that.\n\n$advice"
            error is FolderUnreachable ->
                "SaveState cannot reach your backup folder. Your profiles are not lost: " +
                    "the list will come back together with the folder.\n\n$advice"
            isLoaded ->
                "SaveState cannot write in your backup folder, so your last changes are not saved yet. " +
                    "Check that there is free space.\n\nDetails: ${error.message}"
            else ->
                "SaveState cannot read its files in your backup folder. Nothing was changed there.\n\n" +
                    "Details: ${error.message}"
        }
    }

    /** @param copy name of the copy of the damaged file, or null if it could not be made. */
    fun profilesDamaged(recovered: Int, isComplete: Boolean, copy: String?): String {
        val result = when {
            isComplete -> "It was repaired from its spare copy."
            recovered == 0 -> "No profile could be recovered. Your backups are still in the backup folder."
            else -> "Recovered profiles: $recovered. Others may be missing: you can add them again."
        }
        return "The file with your profiles was damaged. $result${keptAs(copy)}"
    }

    fun settingsDamaged(isComplete: Boolean, copy: String?): String {
        val result = if (isComplete) "It was repaired from its spare copy."
            else "The settings are back to their default values."
        return "The file with your settings was damaged. $result${keptAs(copy)}"
    }

    private fun keptAs(copy: String?) =
        if (copy == null) "" else " The damaged file was kept with the name \"$copy\"."

    fun leftoversAdded(count: Int): String =
        "Profiles added to the list: $count. They were saved in the phone memory while the " +
            "backup folder was not available."

    const val OLD_FOLDER_NOT_READ =
        "The old folder could not be read, so its profiles were not copied: they are still there."

    const val BACKUPS_STAY =
        "The backups made until now stay in the old folder: to use them, select that folder again."
}
