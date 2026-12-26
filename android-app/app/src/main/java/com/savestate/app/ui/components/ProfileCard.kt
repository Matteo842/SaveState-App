package com.savestate.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.theme.*
import com.savestate.app.ui.tutorial.tutorialTarget

/**
 * A profile in the list: star, emulator, name, and under the name how many backups it has and
 * how old the last one is. By touch, Edit and Delete are in the menu at the right (also with a
 * long press); with the gamepad they are buttons of the selected row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileCard(
    profile: GameProfile,
    /** See [rememberNow] */
    now: Long,
    isSelected: Boolean,
    onProfileClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFirst: Boolean = false,
    isFocusedByController: Boolean = false,
    controllerMode: Boolean = false,
    /** For the gamepad: they reach the star and the edit button of the selected row */
    starFocus: FocusRequester? = null,
    editFocus: FocusRequester? = null
) {
    val colors = LocalAppColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    // The gamepad selects a row with up and down, and reaches only the buttons of the selected one
    val buttonFocus = Modifier.focusProperties { if (controllerMode && !isSelected) canFocus = false }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .listRow(isSelected)
            .then(if (isFocusedByController) Modifier.border(2.dp, colors.padFocus) else Modifier)
            .then(if (isFirst) Modifier.tutorialTarget("first_profile_row") else Modifier)
            .focusProperties { if (controllerMode) canFocus = false }
            .semantics { selected = isSelected }
            .combinedClickable(
                onClick = { onProfileClick() },
                onLongClickLabel = "Open the menu",
                onLongClick = {
                    onProfileClick()
                    menuExpanded = true
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onFavoriteClick,
            modifier = Modifier
                .size(width = 42.dp, height = 48.dp)
                .then(if (isSelected && starFocus != null) Modifier.focusRequester(starFocus) else Modifier)
                .then(buttonFocus)
                .focusRing(CircleShape)
                .then(if (isFirst) Modifier.tutorialTarget("favorite_btn") else Modifier)
        ) {
            Icon(
                imageVector = if (profile.isFavorite) LineIcons.StarFilled else LineIcons.Star,
                contentDescription = if (profile.isFavorite) "Remove from favorites" else "Add to favorites",
                tint = if (profile.isFavorite) colors.starGold else colors.starEmpty,
                modifier = Modifier.size(20.dp)
            )
        }

        EmulatorIcon(profile.emulator, 28.dp)

        Column(modifier = Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 9.dp)) {
            // More lines, because two saves of the same game differ only at the end of the name.
            // The gamepad buttons take room from the text of the selected row
            Text(
                text = profile.name,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                color = colors.textPrimary,
                maxLines = if (controllerMode && isSelected) 4 else 3,
                overflow = TextOverflow.Ellipsis
            )
            val age = profile.lastBackupAge(now)
            Text(
                // The age is what one looks for: the number stays behind it
                text = buildAnnotatedString {
                    append(countText(profile.backupCount))
                    if (age != null) {
                        append(" · ")
                        withStyle(SpanStyle(color = colors.textPrimary)) { append(age) }
                    }
                },
                color = colors.textMuted,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        Box {
            if (!controllerMode) {
                RowButton(LineIcons.More, "Edit or delete ${profile.name}", colors.textSecondary) {
                    onProfileClick()
                    menuExpanded = true
                }
            } else if (isSelected) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 2.dp)) {
                    if (editFocus != null) RowButton(
                        LineIcons.Edit, "Edit profile", colors.textSecondary,
                        Modifier.focusRequester(editFocus), onEditClick
                    )
                    GamepadBadge(label = "B")
                    RowButton(LineIcons.Trash, "Delete profile", colors.statusError, onClick = onDeleteClick)
                }
            }

            GamepadMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                MenuRow(LineIcons.Edit, "Edit Profile", colors.textPrimary, Modifier.startFocus()) {
                    menuExpanded = false
                    onEditClick()
                }
                MenuRow(LineIcons.Trash, "Delete Profile", colors.statusError) {
                    menuExpanded = false
                    onDeleteClick()
                }
            }
        }
    }
}

@Composable
private fun RowButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = IconButton(
    onClick = onClick,
    modifier = Modifier.size(width = 42.dp, height = 48.dp).then(modifier).focusRing(CircleShape)
) {
    Icon(imageVector = icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = DropdownMenuItem(
    modifier = modifier.focusRing(),
    text = { Text(text = text, color = color, fontSize = 15.sp) },
    leadingIcon = { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp)) },
    onClick = onClick
)
