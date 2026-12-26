package com.savestate.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.components.AppButton
import com.savestate.app.ui.components.AppScreen
import com.savestate.app.ui.components.BackBar
import com.savestate.app.ui.components.BoxShape
import com.savestate.app.ui.components.ButtonKind
import com.savestate.app.ui.components.Detail
import com.savestate.app.ui.components.GroupBox
import com.savestate.app.ui.components.fieldKeys
import com.savestate.app.ui.components.isShortScreen
import com.savestate.app.ui.components.readablePath
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.dialogs.askBeforeLosingChanges
import com.savestate.app.ui.theme.*

/**
 * Full-screen profile editor.
 * Mirrors the desktop "Edit Profile" view. For now only the profile name is
 * editable — additional fields (icon, save path, per-profile overrides) will
 * be added here as features land.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
    profile: GameProfile,
    onSave: (name: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by rememberSaveable(profile.id) { mutableStateOf(profile.name) }
    val trimmedName = name.trim()
    val isDirty = trimmedName != profile.name
    val isValid = trimmedName.isNotEmpty()
    val colors = LocalAppColors.current

    val goBack = askBeforeLosingChanges(hasChanges = isDirty, onClose = onClose)
    // On a handheld the keyboard leaves room for little more than the text field
    val hasBar = !isShortScreen() || !WindowInsets.isImeVisible

    AppScreen(
        modifier = modifier,
        topBar = {
            if (hasBar) BackBar(title = "Edit Profile", onBack = goBack)
            else Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GroupBox(title = "Name") {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    // The end of a long name is what tells two saves of the same game apart
                    maxLines = 3,
                    isError = !isValid,
                    modifier = Modifier.fillMaxWidth().startFocus().fieldKeys(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        errorTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.line,
                        errorBorderColor = colors.statusError,
                        cursorColor = colors.accent,
                        focusedContainerColor = colors.field,
                        unfocusedContainerColor = colors.field,
                        errorContainerColor = colors.field
                    ),
                    shape = BoxShape
                )
                if (!isValid) Text(
                    text = "Name cannot be empty",
                    color = colors.statusError,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton(text = "Cancel", onClick = onClose, modifier = Modifier.weight(1f))
                AppButton(
                    text = "Save",
                    kind = ButtonKind.SAVE,
                    onClick = { onSave(trimmedName) },
                    enabled = isValid && isDirty,
                    modifier = Modifier.weight(1f)
                )
            }

            GroupBox(
                title = "Details",
                padding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp)
            ) {
                Detail(label = "Emulator", value = profile.emulator)
                Detail(label = "Save folder", value = readablePath(profile.savePath))
            }
        }
    }
}
