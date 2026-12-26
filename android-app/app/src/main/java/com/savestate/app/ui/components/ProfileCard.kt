package com.savestate.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.R
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.theme.*
import com.savestate.app.ui.tutorial.tutorialTarget

/**
 * Profile card component matching SaveState desktop app style
 * Features:
 * - Red left border when selected (4px accent line like desktop)
 * - Alternating row colors
 * - Star for favorites
 * - Delete button on hover/selection
 * - Emulator icon + game name layout
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileCard(
    profile: GameProfile,
    isSelected: Boolean,
    isAlternateRow: Boolean,
    onProfileClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFirst: Boolean = false,
    /** Tighter row for landscape list */
    compact: Boolean = false,
    isFocusedByController: Boolean = false,
    controllerMode: Boolean = false,
    /** For the gamepad: they reach the star and the edit button of the selected row */
    starFocus: FocusRequester? = null,
    editFocus: FocusRequester? = null
) {
    val backgroundColor = when {
        isSelected -> DarkTableRowSelected
        isAlternateRow -> DarkTableRowAlt
        else -> DarkSurfaceVariant
    }

    var menuExpanded by remember { mutableStateOf(false) }

    val rowHeight = if (compact) 48.dp else 56.dp
    val starBtn = if (compact) 36.dp else 40.dp
    val delCol = if (compact) 36.dp else 40.dp

    val borderModifier = if (isFocusedByController) {
        Modifier.border(BorderStroke(2.dp, SaveStateRed))
    } else {
        Modifier
    }

    // The gamepad selects a row with up and down, and reaches only the buttons of the selected one
    val buttonFocus = Modifier.focusProperties { if (controllerMode && !isSelected) canFocus = false }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(rowHeight)
            .background(backgroundColor)
            .then(borderModifier)
            .then(if (isFirst) Modifier.tutorialTarget("first_profile_row") else Modifier)
            .focusProperties { if (controllerMode) canFocus = false }
            .combinedClickable(
                onClick = { onProfileClick() },
                onLongClick = {
                    onProfileClick()
                    menuExpanded = true
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {

        // Red selection indicator (like desktop app)
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(if (isSelected) SaveStateRed else Color.Transparent)
        )

        // Favorite star
        IconButton(
            onClick = onFavoriteClick,
            modifier = Modifier
                .size(starBtn)
                .then(if (isSelected && starFocus != null) Modifier.focusRequester(starFocus) else Modifier)
                .then(buttonFocus)
                .focusRing(CircleShape)
                .then(if (isFirst) Modifier.tutorialTarget("favorite_btn") else Modifier)
        ) {
            Icon(
                imageVector = if (profile.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (profile.isFavorite) "Remove from favorites" else "Add to favorites",
                tint = if (profile.isFavorite) StarGold else StarEmpty,
                modifier = Modifier.size(if (compact) 18.dp else 20.dp)
            )
        }

        // Emulator icon + Profile name
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Emulator icon - use actual icon if available
            val emulatorIconRes = getEmulatorIconResource(profile.emulator)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(DarkSurface),
                contentAlignment = Alignment.Center
            ) {
                if (emulatorIconRes != null) {
                    Image(
                        painter = painterResource(id = emulatorIconRes),
                        contentDescription = profile.emulator,
                        modifier = Modifier.size(24.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    // Fallback to text initials if no icon
                    Text(
                        text = profile.emulator.take(2).uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Profile name: only game name (without emulator prefix). Two lines, because two saves of
            // the same game differ only at the end of the name
            Text(
                text = profile.name,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }


        // Delete button (visible on selection like desktop) + context menu anchor
        Box {
            if (isSelected) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    // By touch it is in the menu of a long press, that the gamepad does not have
                    if (controllerMode && editFocus != null) {
                        IconButton(
                            onClick = onEditClick,
                            modifier = Modifier
                                .size(starBtn)
                                .focusRequester(editFocus)
                                .focusRing(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit profile",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (controllerMode) {
                        GamepadBadge(label = "B")
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(starBtn).focusRing(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete profile",
                            tint = StatusError,
                            modifier = Modifier.size(if (compact) 18.dp else 20.dp)
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.width(delCol))
            }


            GamepadMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    modifier = Modifier.startFocus().focusRing(),
                    text = {
                        Text(
                            text = "Edit Profile",
                            color = TextPrimary,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = SaveStateRed,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onEditClick()
                    }
                )
            }
        }
    }
}

/**
 * Get the drawable resource ID for an emulator icon
 * Returns null if no icon is available for that emulator
 */
private fun getEmulatorIconResource(emulator: String): Int? {
    return when (emulator.lowercase()) {
        "ppsspp" -> R.drawable.ic_emulator_ppsspp
        "retroarch" -> R.drawable.ic_emulator_retroarch
        "yuzu" -> R.drawable.ic_emulator_yuzu
        "citron" -> R.drawable.ic_emulator_citron
        "eden" -> R.drawable.ic_emulator_eden
        // Add more emulators here as icons are added:
        // "dolphin" -> R.drawable.ic_emulator_dolphin
        // "duckstation" -> R.drawable.ic_emulator_duckstation
        // "citra" -> R.drawable.ic_emulator_citra
        else -> null
    }
}
