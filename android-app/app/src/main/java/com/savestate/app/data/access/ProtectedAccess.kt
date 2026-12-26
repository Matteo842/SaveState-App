package com.savestate.app.data.access

import android.content.Context
import android.content.Intent
import com.savestate.app.data.BackupProblem
import com.savestate.app.data.RootAccessHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The only door to the files of protected folders. Everything that needs them asks here,
 * and gets the way in that works now: see [AccessRules.chooseWay].
 */
class ProtectedAccess private constructor(context: Context) {

    private val service = ShizukuService(context)
    private val root = RootAccessHelper()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _serviceStatus = MutableStateFlow<ServiceStatus?>(null)

    /** State of the installed Shizuku-type app, null until it is known. */
    val serviceStatus: StateFlow<ServiceStatus?> = _serviceStatus.asStateFlow()

    init {
        service.observe { refresh() }
    }

    /** Looks again at the installed app: the user may have installed or started it meanwhile. */
    fun refresh() {
        scope.launch { _serviceStatus.value = service.status() }
    }

    /**
     * Files that can be reached at [path]. Call it from a background thread.
     *
     * @throws BackupProblem with the reason and what to do, when there is no way in
     */
    fun filesFor(path: String): PrivilegedFiles {
        val needsRoot = AccessRules.needsRoot(path)
        val status = service.statusWhenSettled()
        return when (AccessRules.chooseWay(status, needsRoot, root::isRootAvailable)) {
            AccessWay.SERVICE -> ServiceFiles({ service.status().name }, service::connect)
            AccessWay.ROOT -> root
            null -> throw BackupProblem(AccessRules.explain(status, needsRoot))
        }
    }

    /** @property message what to tell the user */
    data class TurnOnResult(val success: Boolean, val message: String)

    /** Asks for the permission that is needed and tries it once. */
    suspend fun turnOn(): TurnOnResult = withContext(Dispatchers.IO) {
        if (service.statusWhenSettled().state == ServiceState.NOT_ALLOWED) service.requestPermission()
        val status = service.status().also { _serviceStatus.value = it }
        try {
            val files = filesFor(AccessRules.ANDROID_DATA)
            if (files === root) return@withContext TurnOnResult(true, "Protected folders are open with root access.")
            if (files.directoryExists(AccessRules.ANDROID_DATA)) {
                TurnOnResult(true, "Protected folders are open with ${status.name}.")
            } else {
                TurnOnResult(false, "${status.name} is running but cannot open Android/data on this device.")
            }
        } catch (e: Exception) {
            TurnOnResult(false, e.message ?: "Protected folders cannot be opened.")
        }
    }

    /** Opens the Shizuku-type app, so that the user can start it. */
    fun openAppIntent(): Intent? = service.openAppIntent()

    companion object {
        @Volatile
        private var instance: ProtectedAccess? = null

        /** One for the whole app: the connection must survive a rotation of the screen. */
        fun get(context: Context): ProtectedAccess = instance ?: synchronized(this) {
            instance ?: ProtectedAccess(context.applicationContext).also { instance = it }
        }
    }
}
