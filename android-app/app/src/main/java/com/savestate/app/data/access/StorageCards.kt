package com.savestate.app.data.access

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import com.savestate.app.data.BackupProblem

/** The SD cards and USB drives. They come and go, so they are looked up each time. */
class StorageCards(context: Context) {

    private val storage = context.getSystemService(StorageManager::class.java)

    /** The main folder of each one that is in the device now, as "/storage/1234-ABCD". */
    fun mounted(): List<String> = storage.storageVolumes
        .filter { !it.isPrimary && (it.state == Environment.MEDIA_MOUNTED || it.state == Environment.MEDIA_MOUNTED_READ_ONLY) }
        .mapNotNull(::folderOf)
        .filter { AccessRules.cardOf(it) == it }

    private fun folderOf(volume: StorageVolume): String? {
        val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) volume.directory?.path else null
        return folder ?: volume.uuid?.let { "/storage/$it" }
    }

    /**
     * Without this, a card that was taken out would look like a game without saves, and root
     * could make the missing folders in a place that is lost at the next start of the phone.
     *
     * @param savePath the save path of a profile
     * @throws BackupProblem when it is on a card that is not in the device
     */
    fun checkInDevice(savePath: String) {
        val card = AccessRules.cardOf(savePath) ?: return
        if (mounted().none { it.equals(card, ignoreCase = true) }) throw BackupProblem(AccessRules.CARD_MISSING)
    }
}
