package com.savestate.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.savestate.app.controller.GamepadWindowCallback
import com.savestate.app.data.emulators.GameNames
import com.savestate.app.security.LicenseGate
import com.savestate.app.security.LicenseGuardLoader
import com.savestate.app.ui.SaveStateApp
import com.savestate.app.ui.main.MainRequest
import com.savestate.app.ui.main.MainViewModel
import kotlinx.coroutines.launch

/**
 * The window of the app. It does only what needs an activity: the folder pickers, the storage
 * permission and the keys of the gamepad. The rest is in [MainViewModel] and [SaveStateApp].
 */
class MainActivity : ComponentActivity() {

    private val model: MainViewModel by viewModels {
        viewModelFactory {
            initializer { MainViewModel(checkNotNull(this[APPLICATION_KEY]), createSavedStateHandle()) }
        }
    }

    private val saveFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) model.onSaveFolderPicked(uri)
    }

    private val backupFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) model.onBackupFolderPicked(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Check the license once per process: a rotation uses the result in [LicenseGate].
        val licenseGuard = LicenseGuardLoader.load(applicationContext)
        LicenseGate.ensureStarted(licenseGuard)

        GameNames.init(applicationContext)

        // Ask at the start of the app, and not again at each rotation
        if (savedInstanceState == null && !hasStoragePermission()) requestStoragePermission()

        setContent {
            SaveStateApp(
                model = model,
                onOpenPlayStore = ::openPlayStore,
                onRetryLicense = { LicenseGate.retry(licenseGuard) }
            )
        }
        window.callback = GamepadWindowCallback(window.callback, model.gamepad, model::placeOfKeys, ::goBack)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { model.requests.collect(::onRequest) }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may come back from starting Shizuku or Shevery
        model.refreshAccess()
    }

    private fun onRequest(request: MainRequest) = when (request) {
        is MainRequest.PickSaveFolder -> pickFolder(saveFolderPicker, request.start)
        MainRequest.PickBackupFolder -> pickFolder(backupFolderPicker, null)
    }

    private fun pickFolder(picker: ActivityResultLauncher<Uri?>, start: Uri?) {
        // A second press while the picker is opening
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        try {
            picker.launch(start)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening folder picker: ${e.message}")
            if (start != null) pickFolder(picker, null) else model.onNoFolderPicker()
        }
    }

    /** The B button. It closes the keyboard first, as the back gesture does, and never the app. */
    private fun goBack() {
        val keyboard = WindowInsetsCompat.Type.ime()
        if (ViewCompat.getRootWindowInsets(window.decorView)?.isVisible(keyboard) == true) {
            WindowCompat.getInsetsController(window, window.decorView).hide(keyboard)
        } else if (onBackPressedDispatcher.hasEnabledCallbacks()) {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    /**
     * Open the official Play Store listing for this app, falling back to the
     * web URL if the Play Store app is not installed.
     */
    private fun openPlayStore() {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(market)
        } catch (e: Exception) {
            try {
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e2: Exception) {
                Log.e(TAG, "Cannot open Play Store: ${e2.message}")
            }
        }
    }

    /** Older versions than Android 11 can use regular storage permissions. */
    private fun hasStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** From Android 11 the user has to be sent to the system settings. */
    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        Toast.makeText(
            this,
            "SaveState needs storage access to manage your save files. Please enable 'All files access' permission.",
            Toast.LENGTH_LONG
        ).show()
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    private companion object {
        const val TAG = "SaveState"
    }
}
