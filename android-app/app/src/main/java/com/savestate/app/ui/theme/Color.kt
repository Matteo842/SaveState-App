package com.savestate.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/** The themes of the user, with the names that the desktop 4.0 gives them. */
enum class AppTheme(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    /** Pure black: on these screens a black pixel is off. */
    OLED("OLED");

    val isDark: Boolean get() = this != LIGHT

    val colors: AppColors
        get() = when (this) {
            DARK -> DarkAppColors
            LIGHT -> LightAppColors
            OLED -> OledAppColors
        }
}

/**
 * All the colors of the app. The values come from the desktop 4.0: `common/themes.css` for Dark
 * and Light, `themes/oled.json` for OLED. Screens use only these names, never a color of their own.
 *
 * The older names below (DarkBackground, SaveStateRed...) read from here too.
 */
@Immutable
data class AppColors(
    val isDark: Boolean,

    // Surfaces
    val background: Color,
    val titleBar: Color,
    val titleBarLine: Color,
    /** Dialogs and cards */
    val surface: Color,
    /** Lists and text fields */
    val field: Color,
    /** The border of the boxes that group the controls */
    val line: Color,
    /** The line between two rows */
    val rowLine: Color,
    val rowSelected: Color,

    // Text
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,

    // Status
    val statusSuccess: Color,
    val statusWarning: Color,
    val statusError: Color,

    // Buttons
    val button: Color,
    val buttonBorder: Color,
    /** Backup, Restore and Manage */
    val action: Color,
    val actionBorder: Color,
    val disabledBorder: Color,
    val disabledText: Color,
    val backupText: Color,
    val restoreText: Color,
    val manageText: Color,
    /** What confirms: Save, Restore Selected */
    val save: Color,
    val saveBorder: Color,
    /** What deletes */
    val danger: Color,
    val dangerBorder: Color,

    // Star / favorite
    val starGold: Color,
    val starEmpty: Color,

    /** Red, indigo in Light as on the desktop */
    val accent: Color,
    /** The accent as a very light background */
    val accentSoft: Color,
    /** Text on the full colors: accent, save, danger */
    val onAccent: Color,

    val switchOn: Color,
    val switchOff: Color,

    /** What the gamepad is on */
    val padFocus: Color,
    /** The selected row lights up from below instead of having a bar */
    val hasGlow: Boolean = false,
)

val DarkAppColors = AppColors(
    isDark = true,
    background = Color(0xFF2D2D2D),
    titleBar = Color(0xFF0D0D0D),
    titleBarLine = Color(0xFF333333),
    surface = Color(0xFF2D2D2D),
    field = Color(0xFF3C3C3C),
    line = Color(0xFF555555),
    rowLine = Color(0xFF4A4A4A),
    rowSelected = Color(0xFF2A2A2A),

    textPrimary = Color(0xFFF0F0F0),
    textSecondary = Color(0xFFB8B8B8),
    textMuted = Color(0xFFA0A0A0),

    statusSuccess = Color(0xFF55D070),
    statusWarning = Color(0xFFFFA500),
    statusError = Color(0xFFFF7B7B),

    button = Color(0xFF4A4A4A),
    buttonBorder = Color(0xFF666666),
    action = Color(0xFF222222),
    actionBorder = Color(0xFF6B6B6B),
    disabledBorder = Color(0xFF444444),
    disabledText = Color(0xFF777777),
    // The desktop has #2980B9: the text is smaller here and needs more contrast.
    backupText = Color(0xFF45A0DE),
    restoreText = Color(0xFF2EBD6B),
    manageText = Color(0xFFE0E0E0),
    save = Color(0xFF1E8449),
    saveBorder = Color(0xFF229954),
    danger = Color(0xFFAA0000),
    dangerBorder = Color(0xFFCC0000),

    starGold = Color(0xFFF5BE1E),
    starEmpty = Color(0xFF8A8A8A),

    accent = Color(0xFFD32F2F),
    accentSoft = Color(0x26D32F2F),
    onAccent = Color(0xFFFFFFFF),

    switchOn = Color(0xFF229954),
    switchOff = Color(0xFF6A6A6A),

    padFocus = Color(0xFF4FC3F7),
)

val LightAppColors = AppColors(
    isDark = false,
    background = Color(0xFFF4F5F7),
    titleBar = Color(0xFFFFFFFF),
    titleBarLine = Color(0xFFD6D9DF),
    surface = Color(0xFFF4F5F7),
    field = Color(0xFFFFFFFF),
    line = Color(0xFFC9CCD3),
    rowLine = Color(0xFFE1E3E8),
    rowSelected = Color(0xFFE0E4FF),

    textPrimary = Color(0xFF1F2024),
    textSecondary = Color(0xFF5A5D66),
    textMuted = Color(0xFF6B6E77),

    statusSuccess = Color(0xFF2E7D32),
    statusWarning = Color(0xFFB45309),
    statusError = Color(0xFFC62828),

    button = Color(0xFFFFFFFF),
    buttonBorder = Color(0xFFC9CCD3),
    action = Color(0xFFFFFFFF),
    actionBorder = Color(0xFFC9CCD3),
    disabledBorder = Color(0xFFDDE0E5),
    disabledText = Color(0xFF9A9DA5),
    backupText = Color(0xFF1565C0),
    restoreText = Color(0xFF2E7D32),
    manageText = Color(0xFF37474F),
    save = Color(0xFF1B5E20),
    saveBorder = Color(0xFF145214),
    danger = Color(0xFFC73238),
    dangerBorder = Color(0xFFC73238),

    starGold = Color(0xFFB07800),
    starEmpty = Color(0xFF8A8D96),

    accent = Color(0xFF4F46E5),
    accentSoft = Color(0xFFEEF2FF),
    onAccent = Color(0xFFFFFFFF),

    switchOn = Color(0xFF4F46E5),
    switchOff = Color(0xFFA8ADB7),

    padFocus = Color(0xFF0277BD),
)

val OledAppColors = AppColors(
    isDark = true,
    background = Color(0xFF000000),
    titleBar = Color(0xFF000000),
    titleBarLine = Color(0xFF28282C),
    surface = Color(0xFF000000),
    field = Color(0xFF000000),
    line = Color(0xFF3A3A40),
    rowLine = Color(0xFF1C1C1F),
    rowSelected = Color(0xFF0B0203),

    textPrimary = Color(0xFFECECEF),
    textSecondary = Color(0xFFB0B0B8),
    textMuted = Color(0xFF9A9AA2),

    statusSuccess = Color(0xFF45C878),
    statusWarning = Color(0xFFEFB142),
    statusError = Color(0xFFFF6E65),

    button = Color(0xFF000000),
    buttonBorder = Color(0xFF5F5F67),
    action = Color(0xFF000000),
    actionBorder = Color(0xFF5F5F67),
    disabledBorder = Color(0xFF28282C),
    disabledText = Color(0xFF6A6A72),
    backupText = Color(0xFF6CB0F5),
    restoreText = Color(0xFF45C878),
    manageText = Color(0xFFECECEF),
    save = Color(0xFF0C3A20),
    saveBorder = Color(0xFF3FAE69),
    danger = Color(0xFF4A0F0F),
    dangerBorder = Color(0xFFFF5A50),

    starGold = Color(0xFFEFB142),
    starEmpty = Color(0xFF7D7D7D),

    accent = Color(0xFFE5242B),
    accentSoft = Color(0x26E5242B),
    onAccent = Color(0xFFFFFFFF),

    switchOn = Color(0xFF1F8A4C),
    switchOff = Color(0xFF4A4A50),

    padFocus = Color(0xFF6CB0F5),
    hasGlow = true,
)

// compositionLocalOf (NOT staticCompositionLocalOf) so theme switches trigger
// recomposition for every reader.
val LocalAppColors = compositionLocalOf { DarkAppColors }

// Older names of the most used colors, from when the app was only dark. They follow the theme.

val DarkBackground: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.background

val DarkSurface: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.surface

val DarkSurfaceVariant: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.field

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textSecondary

val TextMuted: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textMuted

val StatusSuccess: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.statusSuccess

val StatusError: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.statusError

val SaveStateRed: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.accent

// Controller badge colors (Xbox-style, constant across themes)
val BadgeA = Color(0xFF107C10)       // Xbox green
val BadgeB = Color(0xFFE81123)       // Xbox red
val BadgeX = Color(0xFF0078D7)       // Xbox blue
val BadgeY = Color(0xFFFFB900)       // Xbox yellow
val BadgeDefault = Color(0xFF5C5C5C)  // Generic gray for Start/Back

