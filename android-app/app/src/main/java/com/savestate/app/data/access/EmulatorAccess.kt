package com.savestate.app.data.access

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Owner, group and permissions of a file, as the system reports them. */
data class FileRights(val uid: Int, val gid: Int, val mode: Int)

/**
 * Tells whether an emulator can open a file that another user has created in its folder.
 *
 * "shell" cannot give its files to the emulator (chown needs root). It does not have to:
 * from Android 11 the folders in Android/data carry a default access list (POSIX ACL)
 * that gives every new file to the app of the folder, whoever creates it. Files that the
 * system downloads into an app's folder work in the same way. Where Android shows that list,
 * this class reads it; where it hides it, the group and the mode of the file must prove that
 * the file has taken its rights from the folder.
 */
object EmulatorAccess {

    const val READ_WRITE = 6
    const val READ_WRITE_ENTER = 7

    /** Groups that Android gives to the files in Android/data and Android/obb. */
    private val SHARED_STORAGE_GROUPS = setOf(1078, 1079)

    /** Group that Android gives to everything on an SD card. */
    private const val CARD_GROUP = 1023

    /** The access list of the file, as far as it can be read. */
    sealed interface AccessList {
        /** The file has none: only its owner, group and mode count. */
        data object None : AccessList

        /** The storage of this Android version does not show it, or shows only that it is there. */
        data object Hidden : AccessList
        class Known(val content: ByteArray) : AccessList
    }

    /** User ids of installed apps; the ones below are of the system, and 2000 is "shell". */
    fun isApp(uid: Int): Boolean = uid % 100_000 in 10_000..19_999

    /**
     * True when the folder of an app is on an SD card without owners. The file systems of the
     * cards cannot keep them, so from Android 11 everything there is of the system, and Android
     * lets each app into its folder by the name of the folder (FuseDaemon.cpp of MediaProvider).
     *
     * @param folder rights of ".../Android/data/<app>"
     */
    fun isByName(folder: FileRights): Boolean = folder.gid == CARD_GROUP && !isApp(folder.uid)

    /** There, a new file is right when it is the same as the folder that the emulator already uses. */
    fun canUseByName(folder: FileRights, file: FileRights, needed: Int): Boolean =
        file.uid == folder.uid && file.gid == folder.gid && covers(file.mode shr 3 and 7, needed)

    /**
     * @param app user id of the emulator, which is also the id of its own group
     * @param needed [READ_WRITE] for files, [READ_WRITE_ENTER] for folders
     */
    fun canUse(app: Int, file: FileRights, list: AccessList, needed: Int): Boolean {
        val groupRights = file.mode shr 3 and 7
        if (file.uid == app) return covers(file.mode shr 6 and 7, needed)
        return when (list) {
            is AccessList.Known -> listAllows(app, file, list.content, needed)
            AccessList.None ->
                covers(if (file.gid == app) groupRights else file.mode and 7, needed)
            // The group of the shared storage proves that the file has taken its rights from
            // the folder made by Android. The group bits are then the limit of the list.
            AccessList.Hidden -> file.gid in SHARED_STORAGE_GROUPS && covers(groupRights, needed)
        }
    }

    /**
     * [content] is the value of "system.posix_acl_access": the number 2, then for each entry
     * its type (2 bytes), rights (2 bytes) and user or group id (4 bytes).
     */
    private fun listAllows(app: Int, file: FileRights, content: ByteArray, needed: Int): Boolean {
        val buffer = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.remaining() < 4 || buffer.int != 2) return false
        var user: Int? = null
        val groups = ArrayList<Int>()
        var others = 0
        var limit = 7
        while (buffer.remaining() >= 8) {
            val type = buffer.short.toInt()
            val rights = buffer.short.toInt()
            val id = buffer.int
            when (type) {
                USER -> if (id == app) user = rights
                OWNING_GROUP -> if (file.gid == app) groups += rights
                GROUP -> if (id == app) groups += rights
                MASK -> limit = rights
                OTHERS -> others = rights
            }
        }
        // Same order as the kernel: the first kind of entry that matches decides.
        user?.let { return covers(it and limit, needed) }
        if (groups.isNotEmpty()) return groups.any { covers(it and limit, needed) }
        return covers(others, needed)
    }

    private fun covers(rights: Int, needed: Int) = rights and needed == needed

    private const val USER = 2
    private const val OWNING_GROUP = 4
    private const val GROUP = 8
    private const val MASK = 16
    private const val OTHERS = 32
}
