package com.savestate.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.savestate.app.R
import com.savestate.app.ui.theme.*

/** Corners of the boxes, the lists and the buttons. */
val BoxShape = RoundedCornerShape(6.dp)

/**
 * The box of the desktop: a thin border with the title on it. The accent color is in the mark
 * before the words, so the words stay readable.
 *
 * @param fill the content takes all the height that the box has
 */
@Composable
fun GroupBox(
    title: String,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    padding: PaddingValues = PaddingValues(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 10.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAppColors.current
    // The title grows with the text size chosen on the phone, and its middle stays on the border
    val titleHeight = with(LocalDensity.current) { 18.sp.toDp() }.coerceAtLeast(18.dp)
    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fill) Modifier.fillMaxHeight() else Modifier)
                .padding(top = titleHeight / 2)
                .border(1.dp, colors.line, BoxShape)
                .padding(top = titleHeight / 2 - 9.dp)
                .padding(padding),
            content = content
        )
        Row(
            modifier = Modifier
                .padding(start = 9.dp)
                .height(titleHeight)
                .background(colors.background)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(3.dp, 12.dp).background(colors.accent, RoundedCornerShape(1.dp)))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                color = if (colors.isDark) colors.textPrimary else colors.accent,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }
    }
}

/** A screen: the bar goes behind the status bar, the content stays away from the system bars. */
@Composable
fun AppScreen(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxSize().background(DarkBackground)) {
        topBar()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                ),
            content = content
        )
    }
}

/** The bar at the top of every screen, as the title bar of the desktop. */
@Composable
fun AppBar(
    height: Dp = 52.dp,
    content: @Composable RowScope.() -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.titleBar)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(colors.titleBarLine, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
            )
            .height(height)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** The bar of the screens that go back to the main one. */
@Composable
fun BackBar(
    title: String,
    onBack: () -> Unit,
    backModifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) = AppBar(height = if (isShortScreen()) 44.dp else 52.dp) {
    IconButton(onClick = onBack, modifier = Modifier.focusRing(CircleShape).then(backModifier)) {
        Icon(LineIcons.Back, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(22.dp))
    }
    Text(
        text = title,
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }
    )
    trailing()
}

/**
 * A window above the screen: title bar, content, buttons.
 *
 * @param fill the window is always as high as [height]; if not, only as high as its content
 */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    height: Dp,
    fill: Boolean = false,
    subtitle: String? = null,
    canClose: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) = GamepadDialog(
    onDismissRequest = { if (canClose) onDismiss() },
    properties = DialogProperties(
        usePlatformDefaultWidth = false,
        dismissOnBackPress = canClose,
        dismissOnClickOutside = canClose
    )
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .widthIn(max = 560.dp)
            .then(if (fill) Modifier.height(height) else Modifier.heightIn(max = height))
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.titleBar)
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                if (subtitle != null) Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDismiss, enabled = canClose, modifier = Modifier.focusRing(CircleShape)) {
                Icon(
                    LineIcons.Close, contentDescription = "Close", tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.titleBarLine))
        content()
    }
}

/** Nothing to show, and what to do about it. */
@Composable
fun EmptyState(title: String, text: String?, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    color = colors.line,
                    cornerRadius = CornerRadius(10.dp.toPx()),
                    style = Stroke(
                        1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                    )
                )
            }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (text != null) Text(
            text = text,
            color = colors.textSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/**
 * The look of a row of a list. The selected one has the accent bar under it, as on the desktop;
 * in OLED it lights up from below.
 */
@Composable
fun Modifier.listRow(isSelected: Boolean, isLast: Boolean = false): Modifier {
    val colors = LocalAppColors.current
    return background(if (isSelected) colors.rowSelected else Color.Transparent)
        .drawWithContent {
            if (isSelected && colors.hasGlow) drawRect(
                Brush.verticalGradient(
                    0.35f to Color.Transparent, 1f to colors.accent.copy(alpha = 0.32f)
                )
            )
            drawContent()
            val thickness = if (!isSelected) 1.dp.toPx() else if (colors.hasGlow) 1.5.dp.toPx() else 3.dp.toPx()
            val top = Offset(0f, size.height - thickness)
            val line = Size(size.width, thickness)
            when {
                isSelected && colors.hasGlow -> drawRect(
                    Brush.horizontalGradient(
                        0f to Color.Transparent, 0.18f to colors.accent,
                        0.82f to colors.accent, 1f to Color.Transparent
                    ),
                    top, line
                )
                isSelected -> drawRect(colors.accent, top, line)
                !isLast -> drawRect(colors.rowLine, top, line)
            }
        }
}

/** The box around the rows of a list. */
@Composable
fun Modifier.listBox(): Modifier {
    val colors = LocalAppColors.current
    return clip(BoxShape).background(colors.field).border(1.dp, colors.line, BoxShape)
}

/** The icon of the emulator of a profile, or its first letters on a color that is always the same. */
@Composable
fun EmulatorIcon(emulator: String, size: Dp, modifier: Modifier = Modifier) {
    val picture = when (emulator.lowercase()) {
        "ppsspp" -> R.drawable.ic_emulator_ppsspp
        "retroarch" -> R.drawable.ic_emulator_retroarch
        "yuzu" -> R.drawable.ic_emulator_yuzu
        "citron" -> R.drawable.ic_emulator_citron
        "eden" -> R.drawable.ic_emulator_eden
        else -> null
    }
    if (picture != null) {
        Image(
            painter = painterResource(id = picture),
            contentDescription = emulator,
            modifier = modifier.size(size),
            contentScale = ContentScale.Fit
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .background(TILES[Math.floorMod(emulator.hashCode(), TILES.size)], RoundedCornerShape(size / 6))
                .semantics { contentDescription = emulator },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emulator.filter(Char::isLetterOrDigit).take(2).uppercase(),
                color = Color.White,
                fontSize = (size.value * 0.42f).sp,
                lineHeight = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** All of them are readable under white letters. */
private val TILES = listOf(
    Color(0xFFB3541E), Color(0xFF2E7D32), Color(0xFF3563C9), Color(0xFF8A6100),
    Color(0xFFC0392B), Color(0xFF00798C), Color(0xFF6C56C4), Color(0xFFA83279)
)
