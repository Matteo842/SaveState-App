package com.savestate.app.data.access

/** What an app of the Shizuku family (Shizuku, Shevery, Shizuku+, Sui...) can do for us now. */
enum class ServiceState { NOT_INSTALLED, NOT_RUNNING, TOO_OLD, NOT_ALLOWED, READY }

/**
 * @property name name of the installed app, to use in messages
 * @property isRoot true when the service itself runs as root, and not as the "shell" user
 */
data class ServiceStatus(
    val state: ServiceState,
    val name: String = "Shizuku",
    val isRoot: Boolean = false
)

enum class AccessWay { SERVICE, ROOT }

/** Which way in to use, and what to tell the user when there is none. No Android types here. */
object AccessRules {

    const val ANDROID_DATA = "/storage/emulated/0/Android/data"

    private val PRIVATE_PLACES = listOf("/data/data/", "/data/user/", "/data/user_de/")

    /** The private storage of an app: "shell", and so Shizuku without root, cannot open it. */
    fun needsRoot(path: String): Boolean = PRIVATE_PLACES.any { path.startsWith(it) }

    /** Places where an emulator can have saves. SaveFileService refuses everything else. */
    fun isSavePlace(path: String): Boolean =
        (path.startsWith("/storage/") || needsRoot(path)) &&
            path.split('/').drop(1).none { it.isEmpty() || it == "." || it == ".." }

    /**
     * "/storage/emulated/0/Android/data/org.app/files/save" -> ".../Android/data/org.app",
     * the folder that Android made for that app. null for places that are of no app.
     */
    fun appFolder(path: String): String? = APP_FOLDER.find("$path/")?.groupValues?.get(1)

    private val APP_FOLDER = Regex(
        "^(/storage/(?:emulated/\\d+|[^/]+)/Android/(?:data|obb|media)/[^/]+|" +
            "/data/data/[^/]+|/data/user(?:_de)?/\\d+/[^/]+)/",
        RegexOption.IGNORE_CASE
    )

    /**
     * The main folder of the SD card or USB drive where a save path is, "/storage/1234-ABCD".
     * null for the storage of the phone, and for the folders of other apps.
     *
     * @param address a path, or the address of a folder that the user has picked
     */
    fun cardOf(address: String): String? =
        (CARD.find("$address/") ?: PICKED_CARD.find(address))?.let { "/storage/" + it.groupValues[1] }

    /** The same folder on a card. null for the places that Android has only in the phone. */
    fun onCard(path: String, card: String): String? =
        if (path.startsWith("$ANDROID_DATA/")) "$card/Android/data/" + path.removePrefix("$ANDROID_DATA/") else null

    private val CARD = Regex("^/storage/(?!emulated/|self/)([^/]+)/")
    private val PICKED_CARD =
        Regex("^content://com\\.android\\.externalstorage\\.documents/tree/(?!primary%3A|home%3A)([^%/]+)%3A", RegexOption.IGNORE_CASE)

    const val CARD_MISSING =
        "These saves are on an SD card or USB drive that is not in the device now.\n" +
            "Put it back and try again. Your profile was not changed."

    /**
     * The service comes first: the user has allowed it explicitly, and asking for root can
     * open a dialog. So [hasRoot] is called only when the service cannot do the work.
     */
    fun chooseWay(service: ServiceStatus, needsRoot: Boolean, hasRoot: () -> Boolean): AccessWay? = when {
        service.state == ServiceState.READY && (service.isRoot || !needsRoot) -> AccessWay.SERVICE
        hasRoot() -> AccessWay.ROOT
        else -> null
    }

    /** Why there is no way in, and what the user can do. */
    fun explain(service: ServiceStatus, needsRoot: Boolean): String = when {
        needsRoot ->
            "These saves are in the private folder of the emulator (/data/data).\n" +
                "Only real root access can open it. Shizuku, Shevery and similar apps cannot."
        service.state == ServiceState.NOT_INSTALLED ->
            "These saves are in a protected folder (Android/data).\n" +
                "To open it, install and start Shizuku or Shevery (no root needed), or use a rooted phone. " +
                "Then turn on Protected Folders in Settings."
        service.state == ServiceState.NOT_RUNNING -> notRunning(service.name)
        service.state == ServiceState.TOO_OLD ->
            "This version of ${service.name} is too old. Update it and try again."
        service.state == ServiceState.NOT_ALLOWED -> notAllowed(service.name)
        else -> "${service.name} is ready."
    }

    fun notRunning(name: String): String =
        "$name is installed but not running.\n" +
            "Open $name, start it, then try again. " +
            "It normally has to be started again after each restart of the phone."

    fun notAllowed(name: String): String =
        "$name is running, but SaveState is not allowed to use it.\n" +
            "Turn on Protected Folders in Settings and accept the request, " +
            "or allow SaveState in the app list of $name."

    fun connectionLost(name: String): String =
        "The connection to $name was lost.\n" +
            "Open $name and check that it is running, then try again."
}
