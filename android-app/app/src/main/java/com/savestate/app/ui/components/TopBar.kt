package com.savestate.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.ui.theme.*
import com.savestate.app.ui.tutorial.tutorialTarget

/** The bar of the main screen: name of the app, controller, sun and moon, settings. */
@Composable
fun SaveStateTopBar(
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    onControllerClick: () -> Unit,
    /** Lower in landscape, to give the content more height */
    compact: Boolean = false
) = AppBar(height = if (compact) 44.dp else 52.dp) {
    Text(
        text = "SaveState",
        color = TextPrimary,
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f).padding(start = 12.dp)
    )
    BarButton(LineIcons.Controller, "Controller settings", TextSecondary, onControllerClick)
    BarButton(
        icon = if (isDarkTheme) LineIcons.Sun else LineIcons.Moon,
        description = if (isDarkTheme) "Switch to the light theme" else "Switch to the dark theme",
        tint = if (isDarkTheme) LocalAppColors.current.starGold else TextSecondary,
        onClick = onThemeToggle
    )
    BarButton(
        LineIcons.Settings, "Settings", TextSecondary, onSettingsClick, Modifier.tutorialTarget("settings_btn")
    )
}

@Composable
private fun BarButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) = IconButton(onClick = onClick, modifier = Modifier.focusRing(CircleShape).then(modifier)) {
    Icon(imageVector = icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
}
