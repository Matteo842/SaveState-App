package com.savestate.app.data.access

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.savestate.app.BuildConfig
import com.savestate.app.data.BackupProblem
import kotlinx.coroutines.suspendCancellableCoroutine
import rikka.shizuku.Shizuku
import rikka.sui.Sui
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * The connection with an app of the Shizuku family.
 *
 * The standard Shizuku library is enough for all of them: Shizuku, Shizuku-Next, Shizuku+,
 * Sui and Shevery. Shevery has a permission of its own for new clients, but it also gives
 * its service to apps that ask for the standard one, without any extra app installed
 * (read in its source: 13.8, and from 14.x of November 2026 to 15.0).
 */
class ShizukuService(context: Context) {

    private val packageManager = context.packageManager

    private val serviceArgs = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, SaveFileService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("saves")
        .tag("saves")
        .version(BuildConfig.VERSION_CODE)

    private var service: ISaveFileService? = null

    /** [onChange] is called on the main thread when the service starts or stops. */
    fun observe(onChange: () -> Unit) {
        Shizuku.addBinderReceivedListenerSticky { onChange() }
        Shizuku.addBinderDeadListener { onChange() }
    }

    fun status(): ServiceStatus {
        val apps = installedApps()
        val name = when {
            apps.isNotEmpty() -> apps.map { it.label }.distinct().joinToString(" or ")
            Sui.isSui() -> "Sui"
            else -> "Shizuku"
        }
        val state = try {
            when {
                !Shizuku.pingBinder() ->
                    if (apps.isEmpty()) ServiceState.NOT_INSTALLED else ServiceState.NOT_RUNNING
                Shizuku.isPreV11() -> ServiceState.TOO_OLD
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ServiceState.NOT_ALLOWED
                else -> ServiceState.READY
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "The service does not answer: ${e.message}")
            ServiceState.NOT_RUNNING
        }
        val isRoot = state == ServiceState.READY && runCatching { Shizuku.getUid() == 0 }.getOrDefault(false)
        return ServiceStatus(state, name, isRoot)
    }

    /** Like [status], but gives the service the time to answer when this app has just started. */
    fun statusWhenSettled(): ServiceStatus {
        val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(START_WAIT_MS)
        var status = status()
        while (status.state == ServiceState.NOT_RUNNING && System.nanoTime() < end) {
            Thread.sleep(100)
            status = status()
        }
        return status
    }

    /** Shows the request of the service. false when the user, or an older answer, refuses. */
    suspend fun requestPermission(): Boolean = suspendCancellableCoroutine { waiting ->
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != REQUEST_CODE) return
                Shizuku.removeRequestPermissionResultListener(this)
                if (waiting.isActive) waiting.resume(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        waiting.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
        Shizuku.addRequestPermissionResultListener(listener)
        try {
            Shizuku.requestPermission(REQUEST_CODE)
        } catch (e: RuntimeException) {
            Log.w(TAG, "The permission cannot be requested: ${e.message}")
            Shizuku.removeRequestPermissionResultListener(listener)
            if (waiting.isActive) waiting.resume(false)
        }
    }

    /** Opens the app that runs the service, null when it has no screen to open. */
    fun openAppIntent(): Intent? =
        installedApps().firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it.packageName) }

    /**
     * The file service, started if needed. Never call it from the main thread: the answer
     * arrives there.
     */
    @Synchronized
    fun connect(): ISaveFileService {
        check(Looper.myLooper() != Looper.getMainLooper()) { "connect() would block the main thread" }
        service?.takeIf { it.asBinder().isBinderAlive }?.let { return it }
        service = null

        val status = status()
        if (status.state != ServiceState.READY) {
            throw BackupProblem(AccessRules.explain(status, needsRoot = false))
        }
        // The end of an old connection can still be on its way and close the new one: in
        // this case the second attempt works.
        repeat(2) {
            val connection = PendingConnection()
            val binder = try {
                Shizuku.bindUserService(serviceArgs, connection)
                connection.result.get(CONNECT_WAIT_S, TimeUnit.SECONDS)
            } catch (e: Exception) {
                Log.e(TAG, "The file service did not start", e)
                runCatching { Shizuku.unbindUserService(serviceArgs, connection, true) }
                throw BackupProblem(
                    "${status.name} could not start the file service of SaveState.\n" +
                        "Open ${status.name}, stop it and start it again, then try again.",
                    e
                )
            }
            if (binder != null && binder.isBinderAlive) {
                return ISaveFileService.Stub.asInterface(binder).also { service = it }
            }
        }
        throw BackupProblem(AccessRules.connectionLost(status.name))
    }

    /** null when the connection was closed before it was ready. */
    private class PendingConnection : ServiceConnection {
        val result = CompletableFuture<IBinder?>()

        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            result.complete(binder)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            result.complete(null)
        }
    }

    // ── Installed apps ──────────────────────────────────────────────────

    private class InstalledApp(val packageName: String, val label: String)

    /**
     * Apps of the family on this device. The forks are found also by the request that all of
     * them answer, so one with an unknown package name works too.
     */
    private fun installedApps(): List<InstalledApp> {
        val answering = packageManager.queryIntentActivities(Intent(REQUEST_ACTION), 0)
            .map { it.activityInfo.packageName }
        return (KNOWN_PACKAGES + answering).distinct().mapNotNull { packageName ->
            val info = try {
                packageManager.getPackageInfo(packageName, 0)
            } catch (e: PackageManager.NameNotFoundException) {
                return@mapNotNull null
            }
            // Forks can install an empty helper with the name of the original Shizuku.
            if (versionOf(info) >= HELPER_VERSION) return@mapNotNull null
            InstalledApp(packageName, info.applicationInfo?.loadLabel(packageManager)?.toString() ?: packageName)
        }
    }

    private fun versionOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    private companion object {
        const val TAG = "ShizukuService"
        const val REQUEST_CODE = 7001
        const val REQUEST_ACTION = "moe.shizuku.privileged.api.intent.action.REQUEST_PERMISSION"
        val KNOWN_PACKAGES = listOf(
            "com.hamondev.shevery", "af.shizuku.plus.api", "moe.shizuku.privileged.api"
        )
        const val HELPER_VERSION = 2_000_000_000L
        const val START_WAIT_MS = 2_000L

        /** The start of a new process can take several seconds on a busy phone. */
        const val CONNECT_WAIT_S = 30L
    }
}
