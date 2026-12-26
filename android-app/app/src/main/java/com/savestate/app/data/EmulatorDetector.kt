package com.savestate.app.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.savestate.app.data.emulators.EmulatorEntry
import com.savestate.app.data.emulators.Emulators
import com.savestate.app.data.model.EmulatorInfo

/**
 * Detects installed emulators on the Android device
 * Uses PackageManager to query installed applications
 */
class EmulatorDetector(context: Context) {

    private val packageManager: PackageManager = context.packageManager

    /**
     * Detect all known emulators installed on the device. Each installed version is listed:
     * PPSSPP and PPSSPP Gold, for example, have different folders.
     */
    fun detectInstalledEmulators(): List<EmulatorInfo> =
        Emulators.all
            .flatMap { entry -> entry.packages.mapNotNull { detect(entry, it) } }
            .sortedBy { it.displayName.lowercase() }

    private fun detect(entry: EmulatorEntry, packageName: String): EmulatorInfo? {
        val appInfo = try {
            applicationInfo(packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val provider = entry.provider?.let { packageName + it.authority }?.takeIf(::isProviderOffered)
        if (provider == null && packageName in entry.onlyWithProvider) return null
        return EmulatorInfo(
            packageName = packageName,
            displayName = packageManager.getApplicationLabel(appInfo).toString(),
            icon = runCatching { packageManager.getApplicationIcon(appInfo) }.getOrNull(),
            entry = entry,
            providerAuthority = provider
        )
    }

    private fun applicationInfo(packageName: String): ApplicationInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(packageName, 0)
        }

    private fun isProviderOffered(authority: String): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveContentProvider(authority, PackageManager.ComponentInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveContentProvider(authority, 0)
        } != null
}
