@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package app.eikon.editor

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibility as PanelVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        val lang = newBase.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        ).getString("app_language", "system") ?: "system"
        val systemLocale = newBase.resources.configuration.locales[0]
            ?: java.util.Locale.getDefault()
        I18n.systemLanguage = systemLocale.language
        I18n.language = if (lang == "system") "" else lang
        if (lang == "system") {
            java.util.Locale.setDefault(systemLocale)
            val config = android.content.res.Configuration(
                newBase.resources.configuration
            )
            config.setLocale(systemLocale)
            config.setLayoutDirection(systemLocale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
            return
        }
        val locale = java.util.Locale.forLanguageTag(lang)
        java.util.Locale.setDefault(locale)
        val config = android.content.res.Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        loadImportedFonts(this)
        val settingsPrefs =
            getSharedPreferences("eikon_settings", MODE_PRIVATE)
        themeModeState.value = ThemeMode.fromKey(
            settingsPrefs.getString("theme_mode", ThemeMode.SYSTEM.key)
        )
        uiFontState.value =
            settingsPrefs.getString("ui_font", "inter") ?: "inter"
        hideStatusBarState.value =
            settingsPrefs.getBoolean("hide_status_bar", false)
        homeWallpaperDimState.floatValue =
            settingsPrefs.getFloat("home_wallpaper_dim", 0.35f)
                .coerceIn(0f, 0.85f)
        setContent { EikonTheme { EikonApp() } }
    }
}

enum class ThemeMode(val label: String, val key: String) {
    SYSTEM("Sistema", "system"),
    LIGHT("Claro", "light"),
    DARK("Escuro", "dark"),
    AMOLED("AMOLED", "amoled");

    companion object {
        fun fromKey(key: String?): ThemeMode = when (key) {
            "monet" -> SYSTEM
            else -> entries.firstOrNull { it.key == key } ?: SYSTEM
        }
    }
}

private val themeModeState = mutableStateOf(ThemeMode.SYSTEM)

// Interface font: "inter" (bundled, default), "system", "serif", "mono"
// or "imported:<name>" for a user-imported TTF/OTF (same internal fonts
// folder as the text tool, so imported fonts work in both places).
private val uiFontState = mutableStateOf("inter")

private fun interFontFamily(): FontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

private fun uiFontFamily(key: String): FontFamily = when {
    key == "system" -> FontFamily.Default
    key == "serif" -> FontFamily.Serif
    key == "mono" -> FontFamily.Monospace
    key.startsWith("imported:") ->
        FontRegistry.get(key.removePrefix("imported:"))
            ?.let { FontFamily(it) } ?: interFontFamily()
    else -> interFontFamily()
}

private fun uiFontLabel(key: String): String = when {
    key == "system" -> tr("Sistema")
    key == "serif" -> tr("Serifada")
    key == "mono" -> tr("Monoespaçada")
    key.startsWith("imported:") -> key.removePrefix("imported:")
    else -> "Inter"
}
private val autosaveState = mutableStateOf(true)
private val hapticsState = mutableStateOf(true)
private val dockLabelsState = mutableStateOf(true)
private val hideStatusBarState = mutableStateOf(false)
private val homeWallpaperTickState = mutableIntStateOf(0)
private val homeWallpaperDimState = mutableFloatStateOf(0.35f)
private val animationsEnabledState = mutableStateOf(true)


@Composable
private fun Modifier.elasticOverscroll(): Modifier {
    if (!animationsEnabledState.value) return this
    val stretch = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y != 0f && source == NestedScrollSource.UserInput) {
                    val target = (stretch.value + available.y * 0.00035f)
                        .coerceIn(-0.02f, 0.02f)
                    scope.launch { stretch.snapTo(target) }
                    return available
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (stretch.value != 0f) {
                    stretch.animateTo(
                        0f,
                        spring(dampingRatio = 0.55f, stiffness = 260f)
                    )
                }
                return Velocity.Zero
            }
        }
    }
    return this
        .nestedScroll(connection)
        .graphicsLayer {
            clip = true
            shape = RoundedCornerShape(16.dp)
            scaleY = 1f + kotlin.math.abs(stretch.value)
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                0.5f, if (stretch.value >= 0f) 0f else 1f
            )
        }
}

private fun animMs(base: Int): Int =
    if (animationsEnabledState.value) base else 0

@Composable
internal fun rememberHapticSlider(): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    var lastAt by remember { mutableStateOf(0L) }
    return {
        val now = System.currentTimeMillis()
        if (hapticsState.value && now - lastAt >= 90L) {
            lastAt = now
            vibrateTouch(context, false, light = true)
        }
    }
}

@Composable
internal fun rememberHapticClick(strong: Boolean = false): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    return {
        if (hapticsState.value) vibrateTouch(context, strong)
    }
}

private fun vibrateTouch(
    context: android.content.Context, strong: Boolean,
    light: Boolean = false
) {
    try {
        val vibrator = if (android.os.Build.VERSION.SDK_INT >= 31) {
            val manager = context.getSystemService(
                android.content.Context.VIBRATOR_MANAGER_SERVICE
            ) as? android.os.VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(
                android.content.Context.VIBRATOR_SERVICE
            ) as? android.os.Vibrator
        } ?: return
        if (!vibrator.hasVibrator()) return
        val duration = if (light) 8L else if (strong) 40L else 20L
        val amplitude = if (light) 40 else if (strong) 180 else 110
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(
                android.os.VibrationEffect.createOneShot(duration, amplitude)
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(duration)
        }
    } catch (_: Exception) {
    }
}

// ---------------------------------------------------------------------------
// Haptic feedback for the whole interface.
//
// Every actionable primitive in this file goes through one of the wrappers
// below (HapticButton, HapticIconButton, Modifier.hapticClickable, ...),
// so a light vibration fires on every button, icon, chip, toggle, slider
// step, menu item and tappable row in home, editor and popups. Long press
// vibrates a bit stronger. The "Vibração ao tocar" setting
// (hapticsState, on by default) turns all of it off. Canvas painting
// gestures are deliberately excluded: they are drawing, not UI taps.
// ---------------------------------------------------------------------------

@Composable
private fun Modifier.hapticClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: androidx.compose.ui.semantics.Role? = null,
    onClick: () -> Unit
): Modifier {
    val haptic = rememberHapticClick()
    return this.clickable(
        enabled = enabled, onClickLabel = onClickLabel, role = role
    ) {
        haptic()
        onClick()
    }
}

@Composable
private fun Modifier.hapticClickable(
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource,
    indication: androidx.compose.foundation.Indication?,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: androidx.compose.ui.semantics.Role? = null,
    onClick: () -> Unit
): Modifier {
    val haptic = rememberHapticClick()
    return this.clickable(
        interactionSource = interactionSource, indication = indication,
        enabled = enabled, onClickLabel = onClickLabel, role = role
    ) {
        haptic()
        onClick()
    }
}

@Composable
private fun Modifier.hapticCombinedClickable(
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
    indication: androidx.compose.foundation.Indication? = null,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: androidx.compose.ui.semantics.Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val haptic = rememberHapticClick()
    val hapticStrong = rememberHapticClick(strong = true)
    val click: () -> Unit = {
        haptic()
        onClick()
    }
    val longClick: (() -> Unit)? = onLongClick?.let { action ->
        {
            hapticStrong()
            action()
        }
    }
    val doubleClick: (() -> Unit)? = onDoubleClick?.let { action ->
        {
            haptic()
            action()
        }
    }
    return if (interactionSource != null) {
        this.combinedClickable(
            interactionSource = interactionSource, indication = indication,
            enabled = enabled, onClickLabel = onClickLabel, role = role,
            onLongClickLabel = onLongClickLabel, onClick = click,
            onLongClick = longClick, onDoubleClick = doubleClick
        )
    } else {
        this.combinedClickable(
            enabled = enabled, onClickLabel = onClickLabel, role = role,
            onLongClickLabel = onLongClickLabel, onClick = click,
            onLongClick = longClick, onDoubleClick = doubleClick
        )
    }
}

// Subtle press scale for every shared button: visual only, it never
// delays the tap, and animMs() collapses it when the system animation
// scale is off.
@Composable
private fun rememberPressScale(
    interactionSource: androidx.compose.foundation.interaction
        .MutableInteractionSource
): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.97f else 1f,
        tween(animMs(120), easing = FastOutSlowInEasing),
        label = "pressScale"
    )
    return scale
}

@Composable
private fun HapticButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape? = null,
    content: @Composable RowScope.() -> Unit
) {
    val haptic = rememberHapticClick()
    val click: () -> Unit = {
        haptic()
        onClick()
    }
    val interaction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressScale = rememberPressScale(interaction)
    val colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val wrapped: @Composable RowScope.() -> Unit = {
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(
                color = if (enabled) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        ) { content() }
    }
    if (shape != null) {
        androidx.compose.material3.Button(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, shape = shape, colors = colors,
            interactionSource = interaction, content = wrapped
        )
    } else {
        androidx.compose.material3.Button(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, colors = colors,
            interactionSource = interaction, content = wrapped
        )
    }
}

@Composable
private fun HapticTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape? = null,
    content: @Composable RowScope.() -> Unit
) {
    val haptic = rememberHapticClick()
    val click: () -> Unit = {
        haptic()
        onClick()
    }
    val interaction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressScale = rememberPressScale(interaction)
    if (shape != null) {
        androidx.compose.material3.TextButton(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, shape = shape,
            interactionSource = interaction, content = content
        )
    } else {
        androidx.compose.material3.TextButton(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, interactionSource = interaction,
            content = content
        )
    }
}

@Composable
private fun HapticOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape? = null,
    content: @Composable RowScope.() -> Unit
) {
    val haptic = rememberHapticClick()
    val click: () -> Unit = {
        haptic()
        onClick()
    }
    // Surface + visible edge (chanfro) instead of an outline-only button:
    // on AMOLED pure black an outline alone reads as an empty frame.
    val colors = ButtonDefaults.filledTonalButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = 1f
        ),
        disabledContainerColor =
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        disabledContentColor =
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
    )
    val interaction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressScale = rememberPressScale(interaction)
    if (shape != null) {
        FilledTonalButton(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, shape = shape, colors = colors,
            interactionSource = interaction,
            content = content
        )
    } else {
        FilledTonalButton(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, colors = colors,
            interactionSource = interaction, content = content
        )
    }
}

@Composable
private fun HapticFilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape? = null,
    content: @Composable RowScope.() -> Unit
) {
    val haptic = rememberHapticClick()
    val click: () -> Unit = {
        haptic()
        onClick()
    }
    val interaction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressScale = rememberPressScale(interaction)
    if (shape != null) {
        androidx.compose.material3.FilledTonalButton(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, shape = shape,
            interactionSource = interaction, content = content
        )
    } else {
        androidx.compose.material3.FilledTonalButton(
            onClick = click, modifier = modifier.scale(pressScale),
            enabled = enabled, interactionSource = interaction,
            content = content
        )
    }
}

@Composable
private fun HapticIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val haptic = rememberHapticClick()
    val interaction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressScale = rememberPressScale(interaction)
    CompositionLocalProvider(
        LocalMinimumInteractiveComponentSize provides Dp.Unspecified
    ) {
        androidx.compose.material3.IconButton(
            onClick = {
                haptic()
                onClick()
            },
            modifier = modifier.scale(pressScale), enabled = enabled,
            interactionSource = interaction, content = content
        )
    }
}

@Composable
private fun HapticFilledTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val haptic = rememberHapticClick()
    val interaction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressScale = rememberPressScale(interaction)
    CompositionLocalProvider(
        LocalMinimumInteractiveComponentSize provides Dp.Unspecified
    ) {
        androidx.compose.material3.FilledTonalIconButton(
            onClick = {
                haptic()
                onClick()
            },
            modifier = modifier.scale(pressScale), enabled = enabled,
            interactionSource = interaction, content = content
        )
    }
}

@Composable
private fun HapticFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val haptic = rememberHapticClick()
    FilterChip(
        selected = selected,
        onClick = {
            haptic()
            onClick()
        },
        label = label, modifier = modifier, enabled = enabled,
        leadingIcon = leadingIcon, trailingIcon = trailingIcon,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurface,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor =
                MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor =
                MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor =
                MaterialTheme.colorScheme.onPrimaryContainer,
            disabledContainerColor =
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            disabledLabelColor =
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
            disabledLeadingIconColor =
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
            disabledTrailingIconColor =
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled, selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
            disabledSelectedBorderColor =
                MaterialTheme.colorScheme.outlineVariant,
            borderWidth = 1.dp, selectedBorderWidth = 1.5.dp
        )
    )
}

// Every outlined text field in the app gets a real surface and a visible
// edge through this, instead of a bare outline on pure black (AMOLED).
@Composable
private fun touchFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    disabledContainerColor =
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f),
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor =
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
    focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    disabledTextColor =
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
    disabledLabelColor =
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary
)

@Composable
private fun HapticSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = rememberHapticClick()
    androidx.compose.material3.Switch(
        checked = checked,
        // A null handler means the switch is only an indicator inside a
        // tappable row; that row already vibrates, so keep it untouched.
        onCheckedChange = onCheckedChange?.let { action ->
            { value: Boolean ->
                haptic()
                action(value)
            }
        },
        modifier = modifier, enabled = enabled
    )
}

@Composable
private fun HapticCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = rememberHapticClick()
    androidx.compose.material3.Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange?.let { action ->
            { value: Boolean ->
                haptic()
                action(value)
            }
        },
        modifier = modifier, enabled = enabled
    )
}

@Composable
private fun HapticDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val haptic = rememberHapticClick()
    androidx.compose.material3.DropdownMenuItem(
        text = text,
        onClick = {
            haptic()
            onClick()
        },
        modifier = modifier, enabled = enabled,
        leadingIcon = leadingIcon, trailingIcon = trailingIcon
    )
}

@Composable
private fun HapticSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    thumb: @Composable (SliderState) -> Unit,
    track: @Composable (SliderState) -> Unit
) {
    val haptic = rememberHapticSlider()
    var lastStep by remember { mutableStateOf<Int?>(null) }
    androidx.compose.material3.Slider(
        value = value,
        onValueChange = { newValue ->
            val span = valueRange.endInclusive - valueRange.start
            val step = if (span > 0f) {
                ((newValue - valueRange.start) / span * 8f).toInt()
            } else 0
            if (step != lastStep) haptic()
            lastStep = step
            onValueChange(newValue)
        },
        modifier = modifier, valueRange = valueRange,
        thumb = thumb, track = track
    )
}


// ---------------------------------------------------------------------------
// Bottom sheet used by every former central popup (confirmations, rename,
// export, pickers, about, tips...). Same visual language as the editor
// panels: solid surface with a visible edge on home; workspace panels
// may be a little transparent when the option is on (no blur). Slides
// up from the bottom, drag handle dismisses,
// keyboard padding keeps fields visible, actions sit in equal-width
// slots on one aligned row.
// ---------------------------------------------------------------------------

// Every sheet, panel, menu and dock is solid. No blur, no transparency.
@Composable
private fun eikonSheetColor(): Color =
    MaterialTheme.colorScheme.surfaceContainer.copy(
        alpha = 1f
    )

@Composable
private fun eikonMenuColor(): Color =
    MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = 1f
    )

@Composable
private fun Modifier.eikonSheetEdge(
    shape: androidx.compose.ui.graphics.Shape
): Modifier = this
    
    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)

@Composable
private fun EikonDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: androidx.compose.ui.unit.DpOffset =
        androidx.compose.ui.unit.DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        containerColor = Color.Transparent,
        shadowElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier,
        offset = offset
    ) {
        Box(Modifier.padding(8.dp)) {
            TouchIndicatorOverlay(
                enabled = TouchIndicatorState.enabled,
                accent = TouchIndicatorState.accent,
                fillSize = false
            ) {
            Surface(
                color = eikonMenuColor(),
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
            ) {
                Column(
                    Modifier.padding(vertical = 6.dp),
                    content = content
                )
            }
            }
        }
    }
}

// Surface for bottom-sheet CONTENT only, sized by the sheet content
// and clipped to the rounded top corners, with chamfer edge.
@Composable
private fun Modifier.eikonSheetSurface(
    shape: androidx.compose.ui.graphics.Shape,
): Modifier = this
    .background(eikonSheetColor(), shape)
    .border(
        1.dp,
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        shape
    )
    .clip(shape)

@Composable
private fun TouchModalSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    ),
    showHandle: Boolean = true,
    content: @Composable () -> Unit
) {
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null,
        scrimColor = Color.Black.copy(alpha = 0.32f),
        tonalElevation = 0.dp,
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0) }
    ) {
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onSurface
        ) {
        Column(
            Modifier.fillMaxWidth().eikonSheetSurface(sheetShape)
                .navigationBarsPadding()
        ) {
            if (showHandle) {
                Box(
                    Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant
                                    .copy(alpha = 0.45f)
                            )
                    )
                }
            }
            TouchIndicatorOverlay(
                enabled = TouchIndicatorState.enabled,
                accent = TouchIndicatorState.accent,
                fillSize = false
            ) { content() }
        }
        }
    }
}

// Forces the action inside to fill its equal-width slot (buttons do not
// stretch on their own), so Cancel/Confirm always form an aligned pair.
@Composable
private fun SheetButtonSlot(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        if (measurables.isEmpty()) {
            layout(constraints.maxWidth, 0) {}
        } else {
            val minHeight = minOf(48.dp.roundToPx(), constraints.maxHeight)
            val placeables = measurables.map { measurable ->
                measurable.measure(
                    constraints.copy(
                        minWidth = constraints.maxWidth,
                        minHeight = minHeight
                    )
                )
            }
            val height = placeables.maxOf { it.height }
            layout(constraints.maxWidth, height) {
                placeables.forEach { placeable ->
                    placeable.placeRelative(0, (height - placeable.height) / 2)
                }
            }
        }
    }
}

@Composable
private fun TouchSheet(
    onDismissRequest: () -> Unit,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    shape: androidx.compose.ui.graphics.Shape? = null
) {
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    TouchModalSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .imePadding()
                .heightIn(
                    max = (LocalConfiguration.current.screenHeightDp *
                        0.90f).dp
                )
                .elasticOverscroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            if (title != null) {
                CompositionLocalProvider(
                    LocalTextStyle provides TextStyle(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                ) { title() }
                Spacer(Modifier.height(12.dp))
            }
            if (text != null) {
                CompositionLocalProvider(
                    LocalTextStyle provides TextStyle(
                        fontSize = 14.sp
                    )
                ) { text() }
                Spacer(Modifier.height(16.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (dismissButton != null) {
                    SheetButtonSlot(Modifier.weight(1f)) { dismissButton() }
                }
                SheetButtonSlot(Modifier.weight(1f)) { confirmButton() }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// "Carregando. Espere um pouco" popup for heavy work (PSD/photo import,
// opening or saving a project, export, backup/restore, heavy filters).
// Wrap the work in withLoading { ... }: the popup is shown first, a short
// delay lets it actually draw before any heavy work starts, and the
// counter guarantees it disappears on finish, error or cancellation.
// ---------------------------------------------------------------------------

private val loadingCountState = mutableIntStateOf(0)
private val loadingMessageState = mutableStateOf("Carregando. Espere um pouco")
private val loadingProgressState = mutableFloatStateOf(-1f)

private fun setLoadingProgress(message: String, fraction: Float) {
    loadingMessageState.value = message
    loadingProgressState.floatValue = fraction.coerceIn(0f, 1f)
}

private suspend fun <T> withLoading(
    message: String = "Carregando. Espere um pouco",
    block: suspend () -> T
): T {
    loadingMessageState.value = message
    loadingProgressState.floatValue = -1f
    loadingCountState.intValue++
    try {
        // Let the popup draw before the heavy work begins.
        delay(60)
        return block()
    } finally {
        if (loadingCountState.intValue > 0) loadingCountState.intValue--
        if (loadingCountState.intValue <= 0) {
            loadingProgressState.floatValue = -1f
        }
    }
}

@Composable
private fun LoadingOverlay() {
    if (loadingCountState.intValue <= 0) return
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    TouchModalSheet(
        onDismissRequest = {},
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it == SheetValue.Expanded }
        ),
        showHandle = false
    ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        tr(loadingMessageState.value),
                        fontSize = 14.5.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (loadingProgressState.floatValue >= 0f) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { loadingProgressState.floatValue },
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${(loadingProgressState.floatValue * 100).roundToInt()}%",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
    }
}

private data class TouchMark(
    val id: Long,
    val point: Offset,
    val releasedAt: Long = 0L,
    val pressedAt: Long = 0L,
    val trail: List<Offset> = emptyList()
)

// Global so sheets, menus, settings and profile (separate windows) can
// show the indicator inside their own window, not under the scrim.
private object TouchIndicatorState {
    var enabled by mutableStateOf(false)
    var accent by mutableStateOf(Color.Black)
}

private fun updateTouchMarks(
    marks: MutableList<TouchMark>,
    changes: List<androidx.compose.ui.input.pointer.PointerInputChange>,
    now: Long
) {
    for (change in changes) {
        val latest = change.position
        val existing = marks.indexOfFirst { it.id == change.id.value }
        if (change.pressed) {
            if (existing >= 0 && marks[existing].releasedAt == 0L) {
                val prev = marks[existing]
                val smoothed = Offset(
                    prev.point.x + (latest.x - prev.point.x) * 0.85f,
                    prev.point.y + (latest.y - prev.point.y) * 0.85f
                )
                val trail = if ((smoothed - prev.point).getDistance() > 7f) {
                    (prev.trail + prev.point).takeLast(8)
                } else prev.trail
                marks[existing] = prev.copy(point = smoothed, trail = trail)
            } else {
                val mark = TouchMark(change.id.value, latest, pressedAt = now)
                if (existing >= 0) marks[existing] = mark else marks.add(mark)
            }
        } else if (existing >= 0 && marks[existing].releasedAt == 0L) {
            marks[existing] = marks[existing].copy(
                point = latest, releasedAt = now
            )
        }
    }
    marks.removeAll { it.releasedAt != 0L && now - it.releasedAt > 320 }
}

// Eikon lens: focus ticks rotating slowly while pressed, accent ring,
// centre dot, short trail and a ripple on release. Black/white outline
// pair keeps it readable on any artwork or theme.
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTouchIndicator(
    point: Offset,
    accent: Color,
    alpha: Float = 1f,
    scale: Float = 1f,
    rotationDeg: Float = 0f,
    trail: List<Offset> = emptyList()
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0f) return
    trail.forEachIndexed { i, tp ->
        val f = (i + 1) / (trail.size + 1f)
        drawCircle(
            accent.copy(alpha = 0.35f * f * a),
            radius = (1f + 2.2f * f).dp.toPx() * scale,
            center = tp
        )
    }
    val radius = 16.dp.toPx() * scale
    drawCircle(
        Color.Black.copy(alpha = 0.32f * a), radius = radius + 1.6.dp.toPx(),
        center = point, style = Stroke(width = 3.4.dp.toPx())
    )
    drawCircle(
        Color.White.copy(alpha = 0.95f * a), radius = radius,
        center = point, style = Stroke(width = 1.8.dp.toPx())
    )
    drawCircle(
        accent.copy(alpha = 0.92f * a), radius = radius - 3.dp.toPx(),
        center = point, style = Stroke(width = 1.5.dp.toPx())
    )
    for (k in 0 until 4) {
        val ang = Math.toRadians((rotationDeg + k * 90f).toDouble())
        val dir = Offset(cos(ang).toFloat(), sin(ang).toFloat())
        val inner = point + dir * (radius + 2.5.dp.toPx())
        val outer = point + dir * (radius + 7.dp.toPx())
        drawLine(
            Color.Black.copy(alpha = 0.35f * a), inner, outer,
            strokeWidth = 3.4.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            Color.White.copy(alpha = 0.95f * a), inner, outer,
            strokeWidth = 1.8.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
    drawCircle(
        Color.White.copy(alpha = 0.95f * a), radius = 2.6.dp.toPx(),
        center = point
    )
    drawCircle(
        accent.copy(alpha = a), radius = 1.5.dp.toPx(), center = point
    )
}

@Composable
private fun TouchIndicatorOverlay(
    enabled: Boolean,
    accent: Color,
    fillSize: Boolean = true,
    content: @Composable () -> Unit
) {
    val marks = remember { mutableStateListOf<TouchMark>() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(marks.isNotEmpty()) {
        while (marks.isNotEmpty()) {
            delay(16)
            val now = System.currentTimeMillis()
            marks.removeAll { it.releasedAt != 0L && now - it.releasedAt > 320 }
            tick++
        }
    }
    Box(
        (if (fillSize) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .pointerInput(enabled) {
                if (!enabled) {
                    marks.clear()
                    return@pointerInput
                }
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        updateTouchMarks(
                            marks, event.changes, System.currentTimeMillis()
                        )
                    }
                }
            }
    ) {
        content()
        if (enabled && marks.isNotEmpty()) {
            val currentTick = tick
            Canvas(Modifier.matchParentSize()) {
                val now = System.currentTimeMillis()
                val pressed = marks.filter { it.releasedAt == 0L }
                if (pressed.size >= 2) {
                    drawLine(
                        Color.White.copy(alpha = 0.55f),
                        pressed[0].point, pressed[1].point,
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(6.dp.toPx(), 5.dp.toPx()), 0f
                        )
                    )
                    val mid = Offset(
                        (pressed[0].point.x + pressed[1].point.x) / 2f,
                        (pressed[0].point.y + pressed[1].point.y) / 2f
                    )
                    drawCircle(accent.copy(alpha = 0.9f), 3.dp.toPx(), mid)
                    drawCircle(
                        Color.White.copy(alpha = 0.9f), 3.dp.toPx(), mid,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                marks.forEach { mark ->
                    val fade = if (mark.releasedAt == 0L) 1f else {
                        1f - ((now - mark.releasedAt).toFloat() / 320f)
                            .coerceIn(0f, 1f)
                    }
                    val pressAge = (now - mark.pressedAt).coerceAtLeast(0L)
                    val pressScale = if (mark.releasedAt == 0L) {
                        1f + 0.28f * (1f - (pressAge / 180f).coerceIn(0f, 1f))
                    } else 1f + (1f - fade) * 0.55f
                    drawTouchIndicator(
                        mark.point, accent, alpha = fade,
                        scale = pressScale,
                        rotationDeg = (pressAge / 14f) % 360f,
                        trail = mark.trail
                    )
                }
            }
        }
    }
}

private fun touchDarkScheme() = darkColorScheme(
    primary = Color(0xFFF5F5F5),
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF3D3D3D),
    onPrimaryContainer = Color(0xFFF5F5F5),
    secondary = Color(0xFFC8C8C8),
    onSecondary = Color(0xFF1A1A1A),
    secondaryContainer = Color(0xFF333333),
    onSecondaryContainer = Color(0xFFE8E8E8),
    tertiary = Color(0xFFA8A8A8),
    onTertiary = Color(0xFF141414),
    tertiaryContainer = Color(0xFF2E2E2E),
    onTertiaryContainer = Color(0xFFDEDEDE),
    background = Color(0xFF1B1B1B),
    onBackground = Color(0xFFF0F0F0),
    surface = Color(0xFF262626),
    onSurface = Color(0xFFF0F0F0),
    surfaceVariant = Color(0xFF383838),
    onSurfaceVariant = Color(0xFFC9C9C9),
    surfaceDim = Color(0xFF161616),
    surfaceBright = Color(0xFF333333),
    surfaceContainerLowest = Color(0xFF121212),
    surfaceContainerLow = Color(0xFF202020),
    surfaceContainer = Color(0xFF262626),
    surfaceContainerHigh = Color(0xFF2F2F2F),
    surfaceContainerHighest = Color(0xFF383838),
    outline = Color(0xFF6E6E6E),
    outlineVariant = Color(0xFF4A4A4A),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF5F150C),
    errorContainer = Color(0xFF7A2A1E),
    onErrorContainer = Color(0xFFFFDAD2),
    inverseSurface = Color(0xFFF0F0F0),
    inverseOnSurface = Color(0xFF262626),
    inversePrimary = Color(0xFF3D3D3D)
)

private fun touchAmoledScheme() = darkColorScheme(
    primary = Color(0xFFF5F5F5),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF333333),
    onPrimaryContainer = Color(0xFFF5F5F5),
    secondary = Color(0xFFC8C8C8),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFE8E8E8),
    tertiary = Color(0xFFA8A8A8),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF202020),
    onTertiaryContainer = Color(0xFFDEDEDE),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF0F0F0),
    surface = Color(0xFF101010),
    onSurface = Color(0xFFF0F0F0),
    surfaceVariant = Color(0xFF242424),
    onSurfaceVariant = Color(0xFFC9C9C9),
    surfaceDim = Color(0xFF000000),
    surfaceBright = Color(0xFF2E2E2E),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1E1E1E),
    surfaceContainerHighest = Color(0xFF2A2A2A),
    outline = Color(0xFF5A5A5A),
    outlineVariant = Color(0xFF383838),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF5F150C),
    errorContainer = Color(0xFF7A2A1E),
    onErrorContainer = Color(0xFFFFDAD2),
    inverseSurface = Color(0xFFF0F0F0),
    inverseOnSurface = Color(0xFF0A0A0A),
    inversePrimary = Color(0xFF2A2A2A)
)

private fun touchLightScheme() = lightColorScheme(
    primary = Color(0xFF1A1A1A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6D6D6),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF404040),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCDCDC),
    onSecondaryContainer = Color(0xFF1A1A1A),
    tertiary = Color(0xFF595959),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEAEAEA),
    onTertiaryContainer = Color(0xFF262626),
    background = Color(0xFFF2F2F2),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFDCDCDC),
    onSurfaceVariant = Color(0xFF404040),
    surfaceDim = Color(0xFFD4D4D4),
    surfaceBright = Color(0xFFFAFAFA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F0F0),
    surfaceContainer = Color(0xFFEAEAEA),
    surfaceContainerHigh = Color(0xFFE2E2E2),
    surfaceContainerHighest = Color(0xFFD8D8D8),
    outline = Color(0xFF8A8A8A),
    outlineVariant = Color(0xFFB8B8BE),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF5F150C),
    inverseSurface = Color(0xFF262626),
    inverseOnSurface = Color(0xFFF2F2F2),
    inversePrimary = Color(0xFFF5F5F5)
)

@Composable
private fun EikonTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val mode = themeModeState.value
    val darkTheme = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val scheme = when (mode) {
        ThemeMode.SYSTEM -> if (systemDark) touchDarkScheme() else touchLightScheme()
        ThemeMode.LIGHT -> touchLightScheme()
        ThemeMode.DARK -> touchDarkScheme()
        ThemeMode.AMOLED -> touchAmoledScheme()
    }
    val hideStatusBar = hideStatusBarState.value
    val view = LocalView.current
    SideEffect {
        var ctx: android.content.Context? = view.context
        while (ctx is android.content.ContextWrapper &&
            ctx !is android.app.Activity
        ) {
            ctx = ctx.baseContext
        }
        val activity = ctx as? android.app.Activity
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(
                window, view
            )
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat
                    .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (hideStatusBar) {
                controller.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        typography = run {
            val inter = uiFontFamily(uiFontState.value)
            val base = Typography()
            Typography(
                displayLarge = base.displayLarge.copy(
                    fontFamily = inter, letterSpacing = (-0.5).sp, lineHeight = 40.sp
                ),
                displayMedium = base.displayMedium.copy(fontFamily = inter),
                displaySmall = base.displaySmall.copy(fontFamily = inter),
                headlineLarge = base.headlineLarge.copy(fontFamily = inter),
                headlineMedium = base.headlineMedium.copy(
                    fontFamily = inter, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp, lineHeight = 32.sp
                ),
                headlineSmall = base.headlineSmall.copy(fontFamily = inter),
                titleLarge = base.titleLarge.copy(
                    fontFamily = inter, fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp, lineHeight = 28.sp
                ),
                titleMedium = base.titleMedium.copy(
                    fontFamily = inter, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp, lineHeight = 22.sp
                ),
                titleSmall = base.titleSmall.copy(
                    fontFamily = inter, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp
                ),
                bodyLarge = base.bodyLarge.copy(
                    fontFamily = inter, lineHeight = 24.sp, letterSpacing = 0.sp
                ),
                bodyMedium = base.bodyMedium.copy(
                    fontFamily = inter, lineHeight = 20.sp, letterSpacing = 0.1.sp
                ),
                bodySmall = base.bodySmall.copy(
                    fontFamily = inter, lineHeight = 17.sp, letterSpacing = 0.1.sp
                ),
                labelLarge = base.labelLarge.copy(
                    fontFamily = inter, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp, lineHeight = 18.sp
                ),
                labelMedium = base.labelMedium.copy(
                    fontFamily = inter, fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp, lineHeight = 16.sp,
                    fontFeatureSettings = "tnum"
                ),
                labelSmall = base.labelSmall.copy(
                    fontFamily = inter, fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp, lineHeight = 15.sp,
                    fontFeatureSettings = "tnum"
                )
            )
},
        content = content
    )
}

private enum class PhotoMode { OPEN, LAYER, REPLACE_SMART }
private enum class Panel { NONE, LAYERS, ADJUST, FILTERS, HISTORY, EFFECTS, BRUSHES }
private enum class ResizeMode { IMAGE, CANVAS }

private class TransformState {
    var scaleX by mutableFloatStateOf(100f)
    var scaleY by mutableFloatStateOf(100f)
    var rotation by mutableFloatStateOf(0f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var perspX by mutableFloatStateOf(0f)
    var perspY by mutableFloatStateOf(0f)
    var warpX by mutableFloatStateOf(0f)
    var warpY by mutableFloatStateOf(0f)
    var curve by mutableFloatStateOf(0f)
    val isIdentity: Boolean
        get() = scaleX == 100f && scaleY == 100f && rotation == 0f &&
            offsetX == 0f && offsetY == 0f && perspX == 0f && perspY == 0f &&
            warpX == 0f && warpY == 0f && curve == 0f
    fun reset() {
        scaleX = 100f
        scaleY = 100f
        rotation = 0f
        offsetX = 0f
        offsetY = 0f
        perspX = 0f
        perspY = 0f
        warpX = 0f
        warpY = 0f
        curve = 0f
    }
}

private fun toolLabel(tool: Tool): String = when (tool) {
    Tool.MOVER -> tr("Mover")
    Tool.SELECAO -> tr("Seleção")
    Tool.LACO -> tr("Laço")
    Tool.VARINHA -> tr("Varinha mágica")
    Tool.CORTAR -> tr("Cortar")
    Tool.CONTA_GOTAS -> tr("Conta-gotas")
    Tool.PINCEL -> tr("Pincel")
    Tool.CLONE -> tr("Clone")
    Tool.BORRACHA -> tr("Borracha")
    Tool.PREENCHER -> tr("Preencher")
    Tool.GRADIENTE -> tr("Gradiente")
    Tool.BORRAO -> tr("Borrão")
    Tool.TEXTO -> tr("Texto")
    Tool.FORMA -> tr("Forma")
    Tool.TRANSFORMAR -> tr("Mover / Transformar")
    Tool.NAVEGAR -> tr("Navegar")
    Tool.POLIGONO -> tr("Seleção poligonal")
    Tool.CANETA -> tr("Caneta")
    Tool.CORRECAO -> tr("Correção")
    Tool.DEFORMAR -> tr("Deformar")
}

private fun toolShortLabel(tool: Tool): String = when (tool) {
    Tool.MOVER -> tr("Mover")
    Tool.SELECAO -> tr("Seleção")
    Tool.LACO -> tr("Laço")
    Tool.VARINHA -> tr("Varinha")
    Tool.CORTAR -> tr("Cortar")
    Tool.CONTA_GOTAS -> tr("Gotas")
    Tool.PINCEL -> tr("Pincel")
    Tool.CLONE -> tr("Clone")
    Tool.BORRACHA -> tr("Borracha")
    Tool.PREENCHER -> tr("Balde")
    Tool.GRADIENTE -> tr("Grad.")
    Tool.BORRAO -> tr("Borrão")
    Tool.TEXTO -> tr("Texto")
    Tool.FORMA -> tr("Forma")
    Tool.TRANSFORMAR -> tr("Transf.")
    Tool.NAVEGAR -> tr("Navegar")
    Tool.POLIGONO -> tr("Polígono")
    Tool.CANETA -> tr("Caneta")
    Tool.CORRECAO -> tr("Correção")
    Tool.DEFORMAR -> tr("Deformar")
}


private val EraserIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Eraser", defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f
    ).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathData {
                moveTo(16.24f, 3.76f)
                lineTo(20.24f, 7.76f)
                curveTo(21.02f, 8.54f, 21.02f, 9.8f, 20.24f, 10.59f)
                lineTo(12.59f, 18.24f)
                curveTo(12.22f, 18.62f, 11.7f, 18.83f, 11.17f, 18.83f)
                horizontalLineTo(6.0f)
                curveTo(5.47f, 18.83f, 4.95f, 18.62f, 4.59f, 18.24f)
                lineTo(3.76f, 17.41f)
                curveTo(2.98f, 16.63f, 2.98f, 15.37f, 3.76f, 14.59f)
                lineTo(13.41f, 4.94f)
                curveTo(14.2f, 4.16f, 15.46f, 4.16f, 16.24f, 3.76f)
                close()
                moveTo(6.0f, 20.83f)
                horizontalLineTo(21.0f)
                verticalLineTo(22.83f)
                horizontalLineTo(6.0f)
                close()
            },
            fill = SolidColor(Color.Black)
        )
    }.build()
}


// One icon family across the whole interface: Material Filled. The only
// local glyph is the eraser, whose filled Material path has no equivalent
// in material-icons-extended (ink_eraser is Material Symbols only); it
// shares the filled weight and 24dp viewport of the rest.
private fun toolIcon(tool: Tool): ImageVector = when (tool) {
    Tool.MOVER -> Icons.Filled.OpenWith
    Tool.SELECAO -> Icons.Filled.SelectAll
    Tool.LACO -> Icons.Filled.Gesture
    Tool.VARINHA -> Icons.Filled.AutoFixHigh
    Tool.CORTAR -> Icons.Filled.Crop
    Tool.CONTA_GOTAS -> Icons.Filled.Colorize
    Tool.PINCEL -> Icons.Filled.Brush
    Tool.CLONE -> Icons.Filled.ContentCopy
    Tool.BORRACHA -> EraserIcon
    Tool.PREENCHER -> Icons.Filled.FormatColorFill
    Tool.GRADIENTE -> Icons.Filled.Gradient
    Tool.BORRAO -> Icons.Filled.BlurOn
    Tool.TEXTO -> Icons.Filled.TextFields
    Tool.FORMA -> Icons.Filled.Category
    Tool.TRANSFORMAR -> Icons.Filled.OpenInFull
    Tool.NAVEGAR -> Icons.Filled.PanTool
    Tool.POLIGONO -> Icons.Filled.Hexagon
    Tool.CANETA -> Icons.Filled.Edit
    Tool.CORRECAO -> Icons.Filled.Healing
    Tool.DEFORMAR -> Icons.Filled.Waves
}

private fun matrixBitmap(src: Bitmap, matrix: ColorMatrix): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(matrix)
    }
    AndroidCanvas(out).drawBitmap(src, 0f, 0f, paint)
    return out
}

@Composable
private fun NormalSliderThumb() {
    Box(
        Modifier.size(18.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
    )
}

@Composable
private fun NormalSliderTrack(state: SliderState) {
    val fraction = ((state.value - state.valueRange.start) /
        (state.valueRange.endInclusive - state.valueRange.start))
        .coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
            .background(
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
    ) {
        Box(
            Modifier.fillMaxWidth(fraction).fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
private fun CompactSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    labelWidth: Dp = 64.dp,
    valueWidth: Dp = 44.dp
) {
    val sliderHaptics = rememberHapticSlider()
    var lastSliderStep by remember { mutableStateOf<Int?>(null) }
    val stepSize = (valueRange.endInclusive - valueRange.start) / 20f
    val slider: @Composable (Modifier) -> Unit = { sliderModifier ->
        Slider(
            value = if (value.isFinite()) {
                value.coerceIn(valueRange.start, valueRange.endInclusive)
            } else valueRange.start,
            onValueChange = { newValue ->
                val span = valueRange.endInclusive - valueRange.start
                val step = if (span > 0f) {
                    ((newValue - valueRange.start) / span * 8f).toInt()
                } else 0
                if (step != lastSliderStep) sliderHaptics()
                lastSliderStep = step
                onValueChange(newValue)
            },
            valueRange = valueRange,
            modifier = sliderModifier,
            thumb = { NormalSliderThumb() },
            track = { state -> NormalSliderTrack(state) }
        )
    }
    val stepper: @Composable () -> Unit = {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    1.dp, MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(10.dp)
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(width = 32.dp, height = 30.dp)
                    .hapticClickable(onClickLabel = tr("Diminuir")) {
                        onValueChange(
                            (value - stepSize).coerceIn(
                                valueRange.start, valueRange.endInclusive
                            )
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Remove, contentDescription = tr("Diminuir"),
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                valueText,
                modifier = Modifier.widthIn(min = valueWidth)
                    .padding(horizontal = 2.dp),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Box(
                Modifier.size(width = 32.dp, height = 30.dp)
                    .hapticClickable(onClickLabel = tr("Aumentar")) {
                        onValueChange(
                            (value + stepSize).coerceIn(
                                valueRange.start, valueRange.endInclusive
                            )
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Add, contentDescription = tr("Aumentar"),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
    var measuredWidthDp by remember { mutableFloatStateOf(200f) }
    val density = LocalDensity.current
    Box(
        modifier = modifier.onSizeChanged {
            measuredWidthDp = with(density) { it.width.toDp().value }
        }
    ) {
        val maxWidth = measuredWidthDp.dp
        val showNarrowLabel = maxWidth >= 130.dp
        if (maxWidth < 250.dp) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showNarrowLabel) Text(
                        tr(label),
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    stepper()
                }
                slider(Modifier.fillMaxWidth().height(28.dp))
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(38.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr(label),
                    modifier = Modifier.width(labelWidth).padding(end = 4.dp),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                slider(Modifier.weight(1f).padding(horizontal = 4.dp))
                Spacer(Modifier.width(4.dp))
                stepper()
            }
        }
    }
}

@Composable
private fun SmallChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    swatch: Color? = null,
    checkerSwatch: Boolean = false,
    chipHeight: Dp = 34.dp,
    contentPadding: Dp = 10.dp,
    iconSize: Dp = 16.dp,
    fontSize: TextUnit = 12.sp
) {
    val bgTarget = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val bg by animateColorAsState(
        bgTarget, tween(animMs(200), easing = FastOutSlowInEasing), label = "chipBg"
    )
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val chipInteraction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val chipPressed by chipInteraction.collectIsPressedAsState()
    val chipScale by androidx.compose.animation.core.animateFloatAsState(
        if (chipPressed) 0.94f else 1f,
        tween(animMs(140), easing = FastOutSlowInEasing), label = "chipScale"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        modifier = modifier.height(chipHeight).scale(chipScale)
            .clip(RoundedCornerShape(18.dp))
            .hapticClickable(
                interactionSource = chipInteraction, indication = null,
                enabled = enabled
            ) { onClick() }
    ) {
        Row(
            modifier = Modifier.fillMaxHeight().padding(horizontal = contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (swatch != null || checkerSwatch) {
                Box(
                    Modifier.size(14.dp).clip(RoundedCornerShape(16.dp))
                        .background(swatch ?: Color.White)
                        .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    if (checkerSwatch) {
                        Box(Modifier.size(7.dp).align(Alignment.TopStart).background(Color(0xFF9AA0A6)))
                        Box(Modifier.size(7.dp).align(Alignment.BottomEnd).background(Color(0xFF9AA0A6)))
                    }
                }
                Spacer(Modifier.width(5.dp))
            }
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = fg)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                tr(label), fontSize = fontSize, color = fg, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SmallChipFill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    SmallChip(label, selected, onClick, enabled, icon, Modifier.fillMaxWidth())
}

// Permanent layout rule: buttons are never loose at random widths.
// Chip groups render as an aligned grid with equal widths per group.
private data class ChipSpec(
    val label: String,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val icon: ImageVector? = null,
    val swatch: Color? = null,
    val onClick: () -> Unit
)

@Composable
private fun ChipGrid(
    chips: List<ChipSpec>,
    columns: Int = 2,
    chipHeight: Dp = 34.dp,
    contentPadding: Dp = 10.dp,
    iconSize: Dp = 16.dp,
    fontSize: TextUnit = 12.sp
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.chunked(columns).forEach { rowChips ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowChips.forEach { chip ->
                    Box(Modifier.weight(1f)) {
                        SmallChip(
                            chip.label, chip.selected, chip.onClick,
                            chip.enabled, chip.icon,
                            Modifier.fillMaxWidth(), swatch = chip.swatch,
                            chipHeight = chipHeight,
                            contentPadding = contentPadding,
                            iconSize = iconSize,
                            fontSize = fontSize
                        )
                    }
                }
            }
        }
    }
}


private var referenceThumbCounter = 0

private fun referenceThumb(size: Int, variant: Int = 0): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val s = size.toFloat()
    fun rgb(r: Int, g: Int, b: Int) = AndroidColor.rgb(r, g, b)
    fun argb(a: Int, r: Int, g: Int, b: Int) = AndroidColor.argb(a, r, g, b)
    // sky top, sky bottom, sun, far hill, near hill, hair, outfit, accent
    val palettes = listOf(
        intArrayOf(
            rgb(58, 122, 196), rgb(190, 224, 248), rgb(255, 214, 110),
            rgb(96, 130, 168), rgb(64, 150, 92), rgb(84, 52, 120),
            rgb(226, 84, 120), rgb(255, 170, 196)
        ),
        intArrayOf(
            rgb(92, 58, 148), rgb(248, 170, 138), rgb(255, 224, 150),
            rgb(84, 70, 122), rgb(54, 104, 84), rgb(38, 34, 64),
            rgb(70, 120, 200), rgb(255, 196, 120)
        ),
        intArrayOf(
            rgb(16, 26, 78), rgb(92, 118, 196), rgb(246, 242, 220),
            rgb(44, 58, 108), rgb(36, 82, 72), rgb(214, 220, 238),
            rgb(120, 70, 180), rgb(150, 220, 255)
        ),
        intArrayOf(
            rgb(110, 176, 226), rgb(252, 216, 230), rgb(255, 244, 196),
            rgb(128, 116, 162), rgb(92, 176, 112), rgb(240, 140, 170),
            rgb(84, 150, 220), rgb(255, 150, 180)
        ),
        intArrayOf(
            rgb(34, 120, 140), rgb(178, 236, 220), rgb(255, 236, 170),
            rgb(58, 112, 120), rgb(44, 140, 96), rgb(150, 60, 52),
            rgb(250, 180, 70), rgb(255, 220, 150)
        ),
        intArrayOf(
            rgb(150, 70, 120), rgb(252, 196, 170), rgb(255, 226, 160),
            rgb(110, 76, 120), rgb(70, 128, 88), rgb(52, 90, 160),
            rgb(240, 110, 90), rgb(255, 190, 200)
        )
    )
    val p = palettes[((variant % palettes.size) + palettes.size) %
        palettes.size]
    paint.shader = android.graphics.LinearGradient(
        0f, 0f, 0f, s * 0.78f, p[0], p[1],
        android.graphics.Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, s, s, paint)
    paint.shader = null
    // sun/moon with soft glow rings
    for ((r, a) in listOf(0.22f to 36, 0.17f to 56, 0.125f to 255)) {
        paint.color = argb(
            a, AndroidColor.red(p[2]), AndroidColor.green(p[2]),
            AndroidColor.blue(p[2])
        )
        canvas.drawCircle(s * 0.77f, s * 0.22f, s * r, paint)
    }
    // clouds: overlapping soft ellipses
    paint.color = argb(190, 255, 255, 255)
    fun cloud(cx: Float, cy: Float, w: Float) {
        canvas.drawOval(
            s * (cx - w), s * (cy - w * 0.22f),
            s * (cx + w), s * (cy + w * 0.22f), paint
        )
        canvas.drawOval(
            s * (cx - w * 0.55f), s * (cy - w * 0.42f),
            s * (cx + w * 0.35f), s * (cy + w * 0.16f), paint
        )
        canvas.drawOval(
            s * (cx + w * 0.05f), s * (cy - w * 0.36f),
            s * (cx + w * 0.8f), s * (cy + w * 0.14f), paint
        )
    }
    cloud(0.24f, 0.16f, 0.17f)
    cloud(0.58f, 0.09f, 0.12f)
    cloud(0.88f, 0.38f, 0.13f)
    // birds
    paint.color = argb(170, 30, 34, 54)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = s * 0.012f
    paint.strokeCap = Paint.Cap.ROUND
    for ((bx, by, bw) in listOf(
        Triple(0.34f, 0.28f, 0.035f), Triple(0.44f, 0.24f, 0.028f),
        Triple(0.16f, 0.34f, 0.026f)
    )) {
        val bird = android.graphics.Path().apply {
            moveTo(s * (bx - bw), s * by)
            quadTo(s * bx, s * (by - bw * 0.7f), s * bx, s * by)
            quadTo(
                s * bx, s * (by - bw * 0.7f), s * (bx + bw), s * by
            )
        }
        canvas.drawPath(bird, paint)
    }
    paint.style = Paint.Style.FILL
    // layered mountains with snow caps and shading
    fun mountain(points: List<Pair<Float, Float>>, color: Int) {
        paint.color = color
        val path = android.graphics.Path().apply {
            moveTo(0f, s * 0.78f)
            points.forEach { (x, y) -> lineTo(s * x, s * y) }
            lineTo(s, s * 0.78f)
            close()
        }
        canvas.drawPath(path, paint)
    }
    mountain(
        listOf(0.16f to 0.52f, 0.34f to 0.34f, 0.52f to 0.56f,
            0.7f to 0.4f, 0.88f to 0.6f), p[3]
    )
    paint.color = argb(220, 255, 255, 255)
    for ((px, py) in listOf(0.34f to 0.34f, 0.7f to 0.4f)) {
        val cap = android.graphics.Path().apply {
            moveTo(s * (px - 0.055f), s * (py + 0.07f))
            lineTo(s * px, s * py)
            lineTo(s * (px + 0.055f), s * (py + 0.07f))
            lineTo(s * (px + 0.02f), s * (py + 0.045f))
            lineTo(s * px, s * (py + 0.075f))
            lineTo(s * (px - 0.02f), s * (py + 0.045f))
            close()
        }
        canvas.drawPath(cap, paint)
    }
    // ground with gradient and a winding path
    paint.shader = android.graphics.LinearGradient(
        0f, s * 0.7f, 0f, s, p[4],
        AndroidColor.rgb(
            (AndroidColor.red(p[4]) * 0.55f).toInt(),
            (AndroidColor.green(p[4]) * 0.55f).toInt(),
            (AndroidColor.blue(p[4]) * 0.55f).toInt()
        ),
        android.graphics.Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, s * 0.72f, s, s, paint)
    paint.shader = null
    paint.color = argb(150, 246, 226, 180)
    val groundPath = android.graphics.Path().apply {
        moveTo(s * 0.44f, s)
        quadTo(s * 0.5f, s * 0.86f, s * 0.47f, s * 0.74f)
        lineTo(s * 0.56f, s * 0.74f)
        quadTo(s * 0.58f, s * 0.88f, s * 0.66f, s)
        close()
    }
    canvas.drawPath(groundPath, paint)
    // sakura tree on the left, torii accent on the right (alternating)
    if (variant % 2 == 0) {
        paint.color = rgb(92, 58, 44)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.035f
        val trunk = android.graphics.Path().apply {
            moveTo(s * 0.1f, s * 0.78f)
            quadTo(s * 0.12f, s * 0.58f, s * 0.18f, s * 0.44f)
            moveTo(s * 0.14f, s * 0.56f)
            quadTo(s * 0.05f, s * 0.48f, s * 0.02f, s * 0.4f)
            moveTo(s * 0.16f, s * 0.5f)
            quadTo(s * 0.26f, s * 0.42f, s * 0.32f, s * 0.36f)
        }
        canvas.drawPath(trunk, paint)
        paint.style = Paint.Style.FILL
        var seed = variant * 7919 + 13
        fun rnd(): Float {
            seed = seed * 1103515245 + 12345
            return ((seed ushr 8) % 1000) / 1000f
        }
        repeat(46) {
            val cx = 0.02f + rnd() * 0.34f
            val cy = 0.26f + rnd() * 0.24f
            paint.color = argb(
                150 + (rnd() * 100).toInt(),
                250, 170 + (rnd() * 50).toInt(), 200
            )
            canvas.drawCircle(
                s * cx, s * cy, s * (0.02f + rnd() * 0.03f), paint
            )
        }
        repeat(18) {
            paint.color = argb(200, 255, 190, 215)
            val px = rnd()
            val py = 0.4f + rnd() * 0.45f
            canvas.drawOval(
                s * px, s * py, s * (px + 0.018f), s * (py + 0.01f), paint
            )
        }
    } else {
        paint.color = rgb(196, 62, 52)
        canvas.drawRect(s * 0.8f, s * 0.5f, s * 0.845f, s * 0.78f, paint)
        canvas.drawRect(s * 0.925f, s * 0.5f, s * 0.97f, s * 0.78f, paint)
        canvas.drawRect(s * 0.76f, s * 0.44f, s * 1.01f, s * 0.485f, paint)
        canvas.drawRect(s * 0.79f, s * 0.55f, s * 0.98f, s * 0.58f, paint)
        paint.color = rgb(150, 42, 38)
        canvas.drawRect(s * 0.76f, s * 0.44f, s * 1.01f, s * 0.46f, paint)
    }
    // character: long hair, face, sailor outfit, skirt, legs
    val cx = 0.52f
    paint.color = argb(70, 0, 0, 0)
    canvas.drawOval(s * 0.4f, s * 0.93f, s * 0.65f, s * 0.985f, paint)
    paint.color = p[5]
    val hairBack = android.graphics.Path().apply {
        moveTo(s * (cx - 0.085f), s * 0.46f)
        quadTo(s * (cx - 0.14f), s * 0.66f, s * (cx - 0.115f), s * 0.84f)
        quadTo(s * (cx - 0.07f), s * 0.78f, s * (cx - 0.06f), s * 0.86f)
        quadTo(s * cx, s * 0.79f, s * (cx + 0.06f), s * 0.86f)
        quadTo(s * (cx + 0.07f), s * 0.78f, s * (cx + 0.115f), s * 0.84f)
        quadTo(s * (cx + 0.14f), s * 0.66f, s * (cx + 0.085f), s * 0.46f)
        quadTo(s * cx, s * 0.38f, s * (cx - 0.085f), s * 0.46f)
        close()
    }
    canvas.drawPath(hairBack, paint)
    // legs, socks, shoes
    paint.color = rgb(250, 216, 198)
    canvas.drawRoundRect(
        s * (cx - 0.045f), s * 0.8f, s * (cx - 0.012f), s * 0.94f,
        s * 0.014f, s * 0.014f, paint
    )
    canvas.drawRoundRect(
        s * (cx + 0.012f), s * 0.8f, s * (cx + 0.045f), s * 0.94f,
        s * 0.014f, s * 0.014f, paint
    )
    paint.color = rgb(255, 255, 255)
    canvas.drawRect(s * (cx - 0.045f), s * 0.895f, s * (cx - 0.012f), s * 0.925f, paint)
    canvas.drawRect(s * (cx + 0.012f), s * 0.895f, s * (cx + 0.045f), s * 0.925f, paint)
    paint.color = rgb(60, 44, 52)
    canvas.drawRoundRect(
        s * (cx - 0.055f), s * 0.925f, s * (cx - 0.005f), s * 0.955f,
        s * 0.012f, s * 0.012f, paint
    )
    canvas.drawRoundRect(
        s * (cx + 0.005f), s * 0.925f, s * (cx + 0.055f), s * 0.955f,
        s * 0.012f, s * 0.012f, paint
    )
    // skirt with pleats
    paint.color = p[6]
    val skirt = android.graphics.Path().apply {
        moveTo(s * (cx - 0.055f), s * 0.7f)
        lineTo(s * (cx + 0.055f), s * 0.7f)
        lineTo(s * (cx + 0.105f), s * 0.83f)
        quadTo(s * cx, s * 0.855f, s * (cx - 0.105f), s * 0.83f)
        close()
    }
    canvas.drawPath(skirt, paint)
    paint.color = argb(90, 0, 0, 0)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = s * 0.008f
    for (i in -2..2) {
        canvas.drawLine(
            s * (cx + i * 0.022f), s * 0.71f,
            s * (cx + i * 0.04f), s * 0.835f, paint
        )
    }
    paint.style = Paint.Style.FILL
    // torso, sailor collar, bow, arms
    paint.color = rgb(252, 252, 255)
    val torso = android.graphics.Path().apply {
        moveTo(s * (cx - 0.06f), s * 0.58f)
        quadTo(s * cx, s * 0.55f, s * (cx + 0.06f), s * 0.58f)
        lineTo(s * (cx + 0.052f), s * 0.71f)
        lineTo(s * (cx - 0.052f), s * 0.71f)
        close()
    }
    canvas.drawPath(torso, paint)
    paint.color = p[6]
    val collar = android.graphics.Path().apply {
        moveTo(s * (cx - 0.065f), s * 0.575f)
        lineTo(s * cx, s * 0.645f)
        lineTo(s * (cx + 0.065f), s * 0.575f)
        lineTo(s * (cx + 0.04f), s * 0.56f)
        lineTo(s * cx, s * 0.61f)
        lineTo(s * (cx - 0.04f), s * 0.56f)
        close()
    }
    canvas.drawPath(collar, paint)
    paint.color = p[7]
    canvas.drawCircle(s * cx, s * 0.635f, s * 0.016f, paint)
    val bowL = android.graphics.Path().apply {
        moveTo(s * cx, s * 0.635f)
        lineTo(s * (cx - 0.045f), s * 0.61f)
        lineTo(s * (cx - 0.04f), s * 0.665f)
        close()
    }
    val bowR = android.graphics.Path().apply {
        moveTo(s * cx, s * 0.635f)
        lineTo(s * (cx + 0.045f), s * 0.61f)
        lineTo(s * (cx + 0.04f), s * 0.665f)
        close()
    }
    canvas.drawPath(bowL, paint)
    canvas.drawPath(bowR, paint)
    paint.color = rgb(250, 216, 198)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = s * 0.026f
    paint.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(s * (cx - 0.058f), s * 0.6f, s * (cx - 0.095f), s * 0.72f, paint)
    canvas.drawLine(s * (cx + 0.058f), s * 0.6f, s * (cx + 0.1f), s * 0.68f, paint)
    paint.style = Paint.Style.FILL
    // face
    paint.color = rgb(252, 222, 204)
    canvas.drawOval(
        s * (cx - 0.062f), s * 0.435f, s * (cx + 0.062f), s * 0.575f, paint
    )
    // bangs with points and side locks
    paint.color = p[5]
    val bangs = android.graphics.Path().apply {
        moveTo(s * (cx - 0.068f), s * 0.52f)
        quadTo(s * (cx - 0.075f), s * 0.41f, s * cx, s * 0.405f)
        quadTo(s * (cx + 0.075f), s * 0.41f, s * (cx + 0.068f), s * 0.52f)
        lineTo(s * (cx + 0.045f), s * 0.475f)
        lineTo(s * (cx + 0.028f), s * 0.515f)
        lineTo(s * (cx + 0.008f), s * 0.47f)
        lineTo(s * (cx - 0.012f), s * 0.515f)
        lineTo(s * (cx - 0.032f), s * 0.47f)
        lineTo(s * (cx - 0.05f), s * 0.51f)
        close()
    }
    canvas.drawPath(bangs, paint)
    canvas.drawRoundRect(
        s * (cx - 0.082f), s * 0.47f, s * (cx - 0.058f), s * 0.66f,
        s * 0.012f, s * 0.012f, paint
    )
    canvas.drawRoundRect(
        s * (cx + 0.058f), s * 0.47f, s * (cx + 0.082f), s * 0.66f,
        s * 0.012f, s * 0.012f, paint
    )
    // hair shine and ribbon
    paint.color = argb(110, 255, 255, 255)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = s * 0.014f
    val shine = android.graphics.Path().apply {
        moveTo(s * (cx - 0.045f), s * 0.445f)
        quadTo(s * cx, s * 0.42f, s * (cx + 0.045f), s * 0.445f)
    }
    canvas.drawPath(shine, paint)
    paint.style = Paint.Style.FILL
    paint.color = p[7]
    canvas.drawCircle(s * (cx + 0.062f), s * 0.435f, s * 0.02f, paint)
    canvas.drawCircle(s * (cx + 0.09f), s * 0.42f, s * 0.016f, paint)
    // eyes, brows, blush, mouth
    for (side in listOf(-1f, 1f)) {
        val ex = cx + side * 0.03f
        paint.color = rgb(255, 255, 255)
        canvas.drawOval(
            s * (ex - 0.013f), s * 0.5f, s * (ex + 0.013f), s * 0.535f, paint
        )
        paint.color = p[6]
        canvas.drawOval(
            s * (ex - 0.01f), s * 0.502f, s * (ex + 0.01f), s * 0.533f, paint
        )
        paint.color = rgb(28, 24, 40)
        canvas.drawOval(
            s * (ex - 0.005f), s * 0.51f, s * (ex + 0.005f), s * 0.53f, paint
        )
        paint.color = rgb(255, 255, 255)
        canvas.drawCircle(s * (ex - 0.004f), s * 0.51f, s * 0.004f, paint)
        paint.color = rgb(40, 32, 48)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.007f
        val lash = android.graphics.Path().apply {
            moveTo(s * (ex - 0.014f), s * 0.505f)
            quadTo(s * ex, s * 0.492f, s * (ex + 0.014f), s * 0.505f)
        }
        canvas.drawPath(lash, paint)
        paint.style = Paint.Style.FILL
        paint.color = argb(120, 250, 140, 160)
        canvas.drawOval(
            s * (ex + side * 0.012f - 0.014f), s * 0.532f,
            s * (ex + side * 0.012f + 0.014f), s * 0.548f, paint
        )
    }
    paint.color = rgb(190, 90, 100)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = s * 0.007f
    val mouth = android.graphics.Path().apply {
        moveTo(s * (cx - 0.01f), s * 0.552f)
        quadTo(s * cx, s * 0.562f, s * (cx + 0.01f), s * 0.552f)
    }
    canvas.drawPath(mouth, paint)
    paint.style = Paint.Style.FILL
    // foreground grass blades and flowers
    var seed2 = variant * 104729 + 7
    fun rnd2(): Float {
        seed2 = seed2 * 1103515245 + 12345
        return ((seed2 ushr 8) % 1000) / 1000f
    }
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = s * 0.008f
    repeat(36) {
        val gx = rnd2()
        val gy = 0.86f + rnd2() * 0.13f
        paint.color = argb(190, 40, 130, 70)
        canvas.drawLine(
            s * gx, s * gy, s * (gx + (rnd2() - 0.5f) * 0.03f),
            s * (gy - 0.03f - rnd2() * 0.03f), paint
        )
    }
    paint.style = Paint.Style.FILL
    repeat(16) {
        paint.color = if (it % 3 == 0) p[7] else rgb(255, 255, 255)
        canvas.drawCircle(
            s * rnd2(), s * (0.84f + rnd2() * 0.14f),
            s * 0.008f, paint
        )
    }
    return bmp
}

private fun thumbSource(editor: EditorState, size: Int = 112): Bitmap? {
    val variant = referenceThumbCounter++
    return referenceThumb(size, variant)
}

@Composable
private fun CheckerBackground(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cell = size.width / 8f
        for (row in 0..7) for (col in 0..7) {
            drawRect(
                if ((row + col) % 2 == 0) Color(0xFFD8D8D8) else Color(0xFF9A9A9A),
                topLeft = Offset(col * cell, row * cell),
                size = Size(cell + 1f, cell + 1f)
            )
        }
    }
}

@Composable
private fun PresetThumbGrid(
    items: List<Triple<String, String, Boolean>>,
    thumbs: Map<String, Bitmap>,
    onClick: (String) -> Unit,
    badges: Map<String, Boolean> = emptyMap()
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth.value / 72f).toInt().coerceIn(3, 6)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.chunked(columns).forEach { rowItems ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowItems.forEach { (key, label, selected) ->
                        Column(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainer
                                )
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(14.dp)
                                )
                                .hapticClickable { onClick(key) }
                                .padding(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(1.25f)
                                    .clip(RoundedCornerShape(14.dp))
                            ) {
                                CheckerBackground(Modifier.fillMaxSize())
                                val bmp = thumbs[key]
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = tr(label),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        Modifier.fillMaxSize()
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.AutoFixHigh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (selected) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd).padding(2.dp)
                                            .size(16.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = tr("Selecionado"),
                                            modifier = Modifier.size(11.dp),
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                if (badges[key] == true) {
                                    Box(
                                        Modifier.align(Alignment.TopStart).padding(2.dp)
                                            .size(9.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .border(1.dp, Color.White, CircleShape)
                                    )
                                }
                            }
                            Text(
                                tr(label),
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = 24.dp)
                                    .padding(top = 2.dp)
                            )
                        }
                    }
                    repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun PresetThumbStrip(
    items: List<Triple<String, String, Boolean>>,
    thumbs: Map<String, Bitmap>,
    onClick: (String) -> Unit,
    favorites: Set<String> = emptySet(),
    onToggleFavorite: ((String) -> Unit)? = null
) {
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items, key = { it.first }) {
            (key, label, selected) ->
            Column(
                Modifier.width(76.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer
                    )
                    .border(
                        if (selected) 2.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(14.dp)
                    )
                    .hapticClickable { onClick(key) }
                    .padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.15f)
                        .clip(RoundedCornerShape(11.dp))
                ) {
                    CheckerBackground(Modifier.fillMaxSize())
                    val bmp = thumbs[key]
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = tr(label),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (onToggleFavorite != null) {
                        Box(
                            Modifier.align(Alignment.TopStart).padding(2.dp)
                                .size(20.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                                .hapticClickable { onToggleFavorite(key) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (key in favorites) Icons.Filled.Star
                                else Icons.Filled.StarBorder,
                                contentDescription = tr("Favoritar"),
                                modifier = Modifier.size(13.dp),
                                tint = if (key in favorites) {
                                    MaterialTheme.colorScheme.onSurface
                                } else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (selected) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(2.dp)
                                .size(16.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = tr("Selecionado"),
                                modifier = Modifier.size(11.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
                Text(
                    tr(label), fontSize = 10.sp, lineHeight = 11.sp,
                    textAlign = TextAlign.Center, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 22.dp)
                        .padding(top = 2.dp)
                )
            }
        }
    }
}

private object PresetThumbCache {
    private val cache = object : LinkedHashMap<Any, Map<String, Bitmap>>(
        8, 0.75f, true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Any, Map<String, Bitmap>>
        ): Boolean = size > 6
    }

    @Synchronized
    fun get(key: Any): Map<String, Bitmap>? = cache[key]

    @Synchronized
    fun put(key: Any, value: Map<String, Bitmap>) {
        cache[key] = value
    }
}

@Composable
private fun rememberPresetThumbs(
    cacheKey: Any,
    generate: () -> Map<String, Bitmap>
): Map<String, Bitmap> {
    var thumbs by remember(cacheKey) {
        mutableStateOf(PresetThumbCache.get(cacheKey) ?: emptyMap())
    }
    LaunchedEffect(cacheKey) {
        if (thumbs.isNotEmpty()) return@LaunchedEffect
        delay(160)
        val generated = withContext(Dispatchers.Default) {
            runCatching { generate() }.getOrDefault(emptyMap())
        }
        if (generated.isNotEmpty()) {
            PresetThumbCache.put(cacheKey, generated)
            thumbs = generated
        }
    }
    return thumbs
}

@Composable
private fun EikonApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editor = remember {
        EditorState().apply {
            val prefs = context.getSharedPreferences(
                "eikon_settings", android.content.Context.MODE_PRIVATE
            )
            showTouchIndicator = prefs.getBoolean("touch_indicator", false)
            mouseEnabled = prefs.getBoolean("fake_mouse", false)
            lowQualityPreview =
                prefs.getBoolean("low_quality_preview", false)
            rememberBrushSettings =
                prefs.getBoolean("remember_brush", false)
            if (rememberBrushSettings) {
                brushSize = prefs.getFloat("brush_size", brushSize)
                brushOpacity = prefs.getFloat("brush_opacity", brushOpacity)
                brushHardness =
                    prefs.getFloat("brush_hardness", brushHardness)
                brushFlow = prefs.getFloat("brush_flow", brushFlow)
                brushSpacing = prefs.getFloat("brush_spacing", brushSpacing)
                brushSmoothing =
                    prefs.getFloat("brush_smoothing", brushSmoothing)
                brushTexture = prefs.getFloat("brush_texture", brushTexture)
                brushFadeStart =
                    prefs.getFloat("brush_fade_start", brushFadeStart)
                brushFadeEnd = prefs.getFloat("brush_fade_end", brushFadeEnd)
                brushTaper = prefs.getFloat("brush_taper", brushTaper)
                brushPressureCurve =
                    prefs.getFloat("brush_curve", brushPressureCurve)
                brushPressureSim =
                    prefs.getBoolean("brush_pressure_sim", brushPressureSim)
            }
            autoSelectLayer = prefs.getBoolean("auto_select_layer", false)
            showTransformControls = prefs.getBoolean("transform_controls", true)
            showGrid = prefs.getBoolean("show_grid", false)
            showRulers = prefs.getBoolean("show_rulers", false)
            snapEnabled = prefs.getBoolean("snap_enabled", true)
            autosaveState.value = prefs.getBoolean("autosave_draft", true)
            hapticsState.value = prefs.getBoolean("haptics_enabled", true)
            dockLabelsState.value = prefs.getBoolean("dock_labels", true)
            prefs.edit().remove("glass_blur").remove("panel_translucency").apply()
            animationsEnabledState.value = android.provider.Settings.Global
                .getFloat(
                    context.contentResolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                ) > 0f
            PerfMode.undoHistorySteps = try {
                prefs.getInt("undo_history_steps", 100).let { raw ->
                    listOf(50, 100, 200).minByOrNull { kotlin.math.abs(it - raw) } ?: 100
                }
            } catch (_: ClassCastException) {
                100
            }.coerceIn(20, 200)
            val liteManual = prefs.getBoolean("lite_mode_manual", false)
            if (liteManual) {
                PerfMode.lite = prefs.getBoolean("lite_mode", false)
            } else {
                val am = context.getSystemService(
                    android.content.Context.ACTIVITY_SERVICE
                ) as? android.app.ActivityManager
                val memInfo = android.app.ActivityManager.MemoryInfo()
                am?.getMemoryInfo(memInfo)
                val weak = (am?.isLowRamDevice == true) ||
                    (memInfo.totalMem in 1..(4_500_000_000L))
                PerfMode.lite = weak
                if (weak) {
                    prefs.edit().putBoolean("lite_mode", true).apply()
                }
            }
            if (PerfMode.lite) {
                animationsEnabledState.value = false
                lowQualityPreview = true
            }
            loadPersistedPalettes(context, this)
        }
    }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
        if (PerfMode.lite && !prefs.getBoolean("lite_mode_manual", false) &&
            !prefs.getBoolean("lite_mode_notice_shown", false)
        ) {
            prefs.edit().putBoolean("lite_mode_notice_shown", true).apply()
            Toast.makeText(
                context,
                tr("Aparelho com pouca memória: modo leve ativado. Dá para desligar em Configurações > Canvas."),
                Toast.LENGTH_LONG
            ).show()
        }
    }
    DisposableEffect(editor) {
        val callbacks = object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                    editor.clearMemoryCaches()
                }
            }
            override fun onConfigurationChanged(
                newConfig: android.content.res.Configuration
            ) { }
            override fun onLowMemory() { editor.clearMemoryCaches() }
        }
        context.registerComponentCallbacks(callbacks)
        onDispose { context.unregisterComponentCallbacks(callbacks) }
    }
    var inEditor by remember { mutableStateOf(false) }
    var hasDocument by remember { mutableStateOf(false) }
    var photoMode by remember { mutableStateOf(PhotoMode.OPEN) }
    var projectsKey by remember { mutableIntStateOf(0) }
    var savingProject by remember { mutableStateOf(false) }
    var draftKey by remember { mutableIntStateOf(0) }
    val draftAvailable = remember(draftKey) { hasDraft(context) }
    val draftTime = remember(draftKey) { if (draftAvailable) draftModified(context) else 0L }

    LaunchedEffect(editor.tick, hasDocument, autosaveState.value) {
        if (!autosaveState.value) return@LaunchedEffect
        if (!hasDocument || !editor.isDirty) return@LaunchedEffect
        val tickAtStart = editor.tick
        delay(2500)
        if (editor.isDirty && editor.tick == tickAtStart) {
            val saved = withContext(Dispatchers.IO) {
                saveProject(context, editor, editor.projectName) ||
                    saveDraft(context, editor)
            }
            if (saved) {
                draftKey++
                projectsKey++
            }
        }
    }

    val toast: (String) -> Unit = remember(context) {
        { msg -> Toast.makeText(context, tr(msg), Toast.LENGTH_SHORT).show() }
    }

    fun resetView() {
        editor.zoom = 1f
        editor.panX = 0f
        editor.panY = 0f
        editor.canvasRotation = 0f
    }

    var photoSourceOpen by remember { mutableStateOf(false) }
    var inAppGalleryOpen by remember { mutableStateOf(false) }

    fun handlePhotoUri(uri: android.net.Uri?, mode: PhotoMode) {
        if (uri == null) return
        scope.launch { withLoading("Importando foto. Espere um pouco") {
            val decoded = withContext(Dispatchers.IO) { decodePhotoWithInfo(context, uri) }
            val bmp = decoded?.bitmap
            if (bmp == null || decoded == null) {
                toast("Não foi possível abrir a foto")
            } else if (mode == PhotoMode.OPEN) {
                if (decoded.downscaled) {
                    toast("Foto grande (${decoded.originalW}×${decoded.originalH}) reduzida para ${bmp.width}×${bmp.height}")
                }
                editor.openPhoto(bmp, "Foto")
                resetView()
                hasDocument = true
                inEditor = true
            } else if (mode == PhotoMode.REPLACE_SMART) {
                editor.replaceActiveSmart(bmp)
                editor.tool = Tool.TRANSFORMAR
                inEditor = true
                toast("Foto encaixada no objeto inteligente: ajuste com Transformar")
            } else {
                editor.addPhotoLayer(bmp, "Foto")
                editor.tool = Tool.TRANSFORMAR
                inEditor = true
                toast("Foto como objeto inteligente: mova, escale e gire; rasterize depois se quiser")
            }
        } }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePhotoUri(uri, photoMode) }

    val externalPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> handlePhotoUri(uri, photoMode) }

    val psdPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch { withLoading("Importando PSD. Espere um pouco") {
            val displayName = queryDisplayName(context, uri)?.lowercase() ?: ""
            if (displayName.endsWith(".svg") || displayName.endsWith(".ico")) {
                val imported = withContext(Dispatchers.IO) {
                    try {
                        val bytes = context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() } ?: return@withContext false
                        if (displayName.endsWith(".svg")) {
                            val svg = bytes.toString(Charsets.UTF_8)
                            val (svgW, svgH) = svgDimensions(svg)
                            val scale = minOf(
                                2048f / max(1, svgW), 2048f / max(1, svgH), 4f
                            ).coerceAtLeast(0.25f)
                            val targetW = max(1, (svgW * scale).roundToInt())
                            val targetH = max(1, (svgH * scale).roundToInt())
                            val bmp = renderSvg(svg, targetW, targetH)
                                ?: return@withContext false
                            withContext(Dispatchers.Main) {
                                editor.openPhoto(bmp, "SVG")
                                editor.active?.let { layer ->
                                    layer.smartSource =
                                        bmp.copy(Bitmap.Config.ARGB_8888, true)
                                    layer.smartMatrix =
                                        floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
                                    layer.svgSource = svg
                                }
                            }
                            true
                        } else {
                            val bmp = decodeIco(bytes) ?: return@withContext false
                            withContext(Dispatchers.Main) {
                                editor.openPhoto(bmp, "ICO")
                                editor.active?.let { layer ->
                                    layer.smartSource =
                                        bmp.copy(Bitmap.Config.ARGB_8888, true)
                                    layer.smartMatrix =
                                        floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
                                }
                            }
                            true
                        }
                    } catch (_: Exception) {
                        false
                    }
                }
                if (imported) {
                    resetView()
                    hasDocument = true
                    inEditor = true
                    toast("Arquivo importado como objeto inteligente")
                } else {
                    toast("Não foi possível importar o arquivo")
                }
                return@withLoading
            }
            setLoadingProgress("Lendo arquivo. Espere um pouco", 0.1f)
            val doc = withContext(Dispatchers.IO) {
                try {
                    val bytes = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() }
                    withContext(Dispatchers.Main) {
                        setLoadingProgress(
                            "Importando PSD. Espere um pouco", 0.35f
                        )
                    }
                    bytes?.let { decodePsdDetailed(it) }
                } catch (e: Throwable) {
                    PsdResult(null, e.message ?: "erro ao ler o arquivo")
                }
            }
            if (doc?.document == null) {
                toast(
                    tr("Não foi possível importar o PSD: ") +
                        tr(doc?.error ?: "arquivo inválido")
                )
            } else {
                if (hasDocument && editor.isDirty) {
                    withContext(Dispatchers.IO) {
                        saveProject(context, editor, editor.projectName)
                    }
                }
                setLoadingProgress(
                    "Montando camadas. Espere um pouco", 0.6f
                )
                // Building bitmaps + fidelity composite is heavy:
                // never on the main thread (ANR on large PSDs).
                val ok = try {
                    withContext(Dispatchers.Default) {
                        applyPsdToEditor(editor, doc.document!!)
                    }
                } catch (_: Throwable) {
                    false
                }
                if (ok) {
                    val baseName = queryDisplayName(context, uri)
                        ?.substringBeforeLast('.')?.trim()
                        ?.ifBlank { null } ?: "PSD importado"
                    val taken = withContext(Dispatchers.IO) {
                        listProjectInfos(context).map { it.name }.toSet()
                    }
                    var uniqueName = baseName
                    var suffix = 2
                    while (uniqueName in taken) {
                        uniqueName = "$baseName (${suffix++})"
                    }
                    editor.projectName = uniqueName
                    editor.projectFolder = ""
                    editor.projectAuthor = ""
                    editor.projectCreated = System.currentTimeMillis()
                    editor.isDirty = true
                    setLoadingProgress(
                        "Salvando projeto. Espere um pouco", 0.85f
                    )
                    withContext(Dispatchers.IO) {
                        saveProject(context, editor, uniqueName)
                    }
                    setLoadingProgress(
                        "Importando PSD. Espere um pouco", 1f
                    )
                    editor.isDirty = false
                    projectsKey++
                    resetView()
                    hasDocument = true
                    inEditor = false
                    toast(
                        "PSD importado com ${editor.layers.size} camadas" +
                            if (doc.document!!.compositeMissing) {
                                ". Atenção: este PSD não tem imagem final " +
                                    "embutida (maximize compatibility " +
                                    "desligado), então a aparência pode " +
                                    "divergir do Photoshop"
                            } else if (doc.document!!.usedCompositeFallback) {
                                ". A reconstrução divergiu do arquivo, então " +
                                    "a camada Aparência original (PSD) foi " +
                                    "adicionada por cima; oculte ou exclua " +
                                    "para editar as camadas" +
                                    " (divergência " +
                                    doc.document!!.fidelityDifference
                                        .toInt() + ")"
                            } else if (doc.document!!.skippedLayers > 0) {
                                " (${doc.document!!.skippedLayers} recursos ignorados)"
                            } else ""
                    )
                } else {
                    toast("Não foi possível importar o PSD")
                }
            }
        } }
    }

    fun launchPsdPicker() {
        psdPicker.launch(arrayOf("image/vnd.adobe.photoshop", "application/octet-stream", "*/*"))
    }

    fun launchPicker(mode: PhotoMode) {
        photoMode = mode
        photoSourceOpen = true
    }

    if (photoSourceOpen) {
        PhotoSourceDialog(
            onDismiss = { photoSourceOpen = false },
            onSystemPicker = {
                photoSourceOpen = false
                photoPicker.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            },
            onExternalApp = {
                photoSourceOpen = false
                externalPhotoPicker.launch("image/*")
            },
            onInAppGallery = {
                photoSourceOpen = false
                inAppGalleryOpen = true
            }
        )
    }
    if (inAppGalleryOpen) {
        InAppGalleryDialog(
            onDismiss = { inAppGalleryOpen = false },
            onPick = { uri ->
                inAppGalleryOpen = false
                handlePhotoUri(uri, photoMode)
            }
        )
    }

    SideEffect {
        TouchIndicatorState.enabled = editor.showTouchIndicator
        TouchIndicatorState.accent = Color(editor.colorFg)
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (!inEditor) {
            var projects by remember {
                mutableStateOf<List<ProjectInfo>>(emptyList())
            }
            LaunchedEffect(projectsKey) {
                projects = withContext(Dispatchers.IO) {
                    listProjectInfos(context)
                }
            }
            TouchIndicatorOverlay(
                enabled = editor.showTouchIndicator,
                accent = Color(editor.colorFg)
            ) {
            HomeScreen(
                editor = editor,
                projects = projects,
                hasDocument = hasDocument,
                documentLabel = if (hasDocument) {
                    tr(editor.projectName) +
                        " • ${editor.docW} × ${editor.docH}" +
                        if (editor.isDirty) tr(" • alterações não salvas") else ""
                } else "",
                draftAvailable = draftAvailable,
                draftTime = draftTime,
                onRestoreDraft = {
                    scope.launch {
                        withLoading("Abrindo projeto. Espere um pouco") {
                            val ok = withContext(Dispatchers.IO) {
                                loadDraft(context, editor)
                            }
                            if (ok) {
                                resetView()
                                hasDocument = true
                                inEditor = true
                                toast("Rascunho restaurado")
                            } else {
                                toast("Não foi possível restaurar o rascunho")
                            }
                        }
                    }
                },
                onDiscardDraft = {
                    clearDraft(context)
                    draftKey++
                    toast("Rascunho descartado")
                },
                onNew = { w, h, white, name, dpi ->
                    editor.newDocument(w, h, white, dpi)
                    editor.projectName = name.ifBlank { "Sem título" }
                    resetView()
                    hasDocument = true
                    inEditor = true
                },
                onOpenPhoto = { launchPicker(PhotoMode.OPEN) },
                onImportPsd = { launchPsdPicker() },
                onContinue = { inEditor = true },
                onOpenProject = { name ->
                    scope.launch {
                        withLoading("Abrindo projeto. Espere um pouco") {
                            val ok = withContext(Dispatchers.IO) {
                                loadProject(context, editor, name)
                            }
                            if (ok) {
                                resetView()
                                hasDocument = true
                                inEditor = true
                            } else {
                                toast("Não foi possível abrir o projeto")
                            }
                        }
                    }
                },
                onDeleteProject = { name ->
                    deleteProject(context, name)
                    projectsKey++
                    toast("Projeto excluído")
                }
            )
            }
        } else {
            EditorScreen(
                editor = editor,
                toast = toast,
                onHome = {
                    if (!savingProject) {
                        savingProject = true
                        scope.launch {
                            val ok = withLoading(
                                "Salvando projeto. Espere um pouco"
                            ) {
                                withContext(Dispatchers.IO) {
                                    val exists = listProjectInfos(context).any {
                                        it.name == editor.projectName
                                    }
                                    if (!editor.isDirty && exists) true
                                    else saveProject(
                                        context, editor, editor.projectName
                                    ) || saveDraft(context, editor)
                                }
                            }
                            projectsKey++
                            draftKey++
                            savingProject = false
                            inEditor = false
                            if (!ok) toast("Não foi possível salvar o projeto")
                        }
                    }
                },
                onOpenPhoto = { launchPicker(PhotoMode.OPEN) },
                onAddPhotoLayer = { launchPicker(PhotoMode.LAYER) },
                onReplaceSmartPhoto = { launchPicker(PhotoMode.REPLACE_SMART) },
                onImportPsd = { launchPsdPicker() }
            )
        }
    }
    LoadingOverlay()
}

@Composable
private fun PhotoSourceDialog(
    onDismiss: () -> Unit,
    onSystemPicker: () -> Unit,
    onExternalApp: () -> Unit,
    onInAppGallery: () -> Unit
) {
    TouchSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(tr("Abrir foto de onde?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                @Composable
                fun option(icon: ImageVector, title: String, desc: String, action: () -> Unit) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = 1f
                        ),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).hapticClickable { action() }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tr(title), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    tr(desc), fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Filled.ChevronRight, contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                option(
                    Icons.Filled.PhotoLibrary, "Seletor de fotos do sistema",
                    "O seletor padrão do Android"
                ) { onSystemPicker() }
                option(
                    Icons.Filled.Apps, "Outro app (galeria ou arquivos)",
                    "Escolha um app instalado: galeria, gerenciador de arquivos…"
                ) { onExternalApp() }
                option(
                    Icons.Filled.GridView, "Galeria do Eikon",
                    "Veja todas as fotos do aparelho aqui dentro (pede permissão)"
                ) { onInAppGallery() }
            }
        },
        confirmButton = {},
        dismissButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Cancelar")) }
        }
    )
}

private data class GalleryPhoto(val uri: android.net.Uri, val name: String, val album: String = "")

private fun loadGalleryPhotos(context: android.content.Context): List<GalleryPhoto> {
    val result = mutableListOf<GalleryPhoto>()
    val collection = if (Build.VERSION.SDK_INT >= 29) {
        android.provider.MediaStore.Images.Media.getContentUri(
            android.provider.MediaStore.VOLUME_EXTERNAL
        )
    } else android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(
        android.provider.MediaStore.Images.Media._ID,
        android.provider.MediaStore.Images.Media.DISPLAY_NAME,
        android.provider.MediaStore.Images.Media.BUCKET_DISPLAY_NAME
    )
    try {
        context.contentResolver.query(
            collection, projection, null, null,
            android.provider.MediaStore.Images.Media.DATE_ADDED + " DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(
                android.provider.MediaStore.Images.Media._ID
            )
            val nameCol = cursor.getColumnIndex(
                android.provider.MediaStore.Images.Media.DISPLAY_NAME
            )
            val bucketCol = cursor.getColumnIndex(
                android.provider.MediaStore.Images.Media.BUCKET_DISPLAY_NAME
            )
            while (cursor.moveToNext() && result.size < 3000) {
                val id = cursor.getLong(idCol)
                val uri = android.content.ContentUris.withAppendedId(collection, id)
                val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                val album = if (bucketCol >= 0) {
                    cursor.getString(bucketCol) ?: ""
                } else ""
                result.add(GalleryPhoto(uri, name, album))
            }
        }
    } catch (_: Exception) {
    }
    return result
}

@Composable
private fun InAppGalleryDialog(
    onDismiss: () -> Unit,
    onPick: (android.net.Uri) -> Unit
) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) {
        android.Manifest.permission.READ_MEDIA_IMAGES
    } else android.Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, permission
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var deniedOnce by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        granted = ok
        if (!ok) deniedOnce = true
    }
    LaunchedEffect(Unit) {
        if (!granted) permLauncher.launch(permission)
    }
    var photos by remember { mutableStateOf<List<GalleryPhoto>?>(null) }
    var galleryTab by remember { mutableIntStateOf(0) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(granted) {
        if (granted) {
            photos = withContext(Dispatchers.IO) { loadGalleryPhotos(context) }
        }
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    TouchModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        ),
    ) {
            Column(
                Modifier.fillMaxWidth()
                    .height(
                        (LocalConfiguration.current.screenHeightDp *
                            0.86f).dp
                    )
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr("Galeria do aparelho"), fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (photos != null) {
                        Text(
                            "${photos!!.size} ${tr("fotos")}", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HapticIconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Fechar"))
                    }
                }
                when {
                    !granted -> {
                        Column(
                            Modifier.fillMaxSize().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.PhotoLibrary, contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                tr("Para mostrar suas fotos aqui dentro, o Eikon precisa da permissão de fotos. Nada sai do aparelho."),
                                textAlign = TextAlign.Center, fontSize = 13.5.sp
                            )
                            Spacer(Modifier.height(16.dp))
                            HapticButton(onClick = { permLauncher.launch(permission) }) {
                                Text(tr("Permitir acesso às fotos"))
                            }
                            if (deniedOnce) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    tr("Se negou de vez, ative em Configurações › Apps › Eikon › Permissões."),
                                    textAlign = TextAlign.Center, fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    photos == null -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    photos!!.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(tr("Nenhuma foto encontrada no aparelho"))
                        }
                    }
                    else -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            SmallChip("Todas as fotos", galleryTab == 0, {
                                galleryTab = 0; selectedAlbum = null
                            })
                            SmallChip("Pastas", galleryTab == 1, { galleryTab = 1 })
                            if (selectedAlbum != null) {
                                SmallChip(selectedAlbum!!, true, {
                                    selectedAlbum = null
                                }, true, Icons.Filled.Close)
                            }
                        }
                        if (galleryTab == 1 && selectedAlbum == null) {
                            val albums = photos!!.groupBy {
                                it.album.ifBlank { "Outras" }
                            }.entries.sortedByDescending { it.value.size }
                            androidx.compose.foundation.lazy.LazyColumn(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(albums, key = { it.key }) { (album, albumPhotos) ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .hapticClickable {
                                                selectedAlbum = album
                                                galleryTab = 0
                                            }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Filled.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(30.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                tr(album), fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${albumPhotos.size} ${tr("fotos")}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme
                                                    .onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            Icons.Filled.ChevronRight,
                                            contentDescription = null
                                        )
                                    }
                                }
                            }
                        } else {
                        val shownPhotos = if (selectedAlbum == null) photos!!
                        else photos!!.filter {
                            it.album.ifBlank { "Outras" } == selectedAlbum
                        }
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns = androidx.compose.foundation.lazy.grid
                                .GridCells.Adaptive(minSize = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                shownPhotos, key = { it.uri.toString() }
                            ) { photo ->
                                var thumb by remember(photo.uri) {
                                    mutableStateOf<Bitmap?>(null)
                                }
                                LaunchedEffect(photo.uri) {
                                    thumb = withContext(Dispatchers.IO) {
                                        try {
                                            if (Build.VERSION.SDK_INT >= 29) {
                                                context.contentResolver.loadThumbnail(
                                                    photo.uri,
                                                    android.util.Size(256, 256), null
                                                )
                                            } else {
                                                context.contentResolver.openInputStream(photo.uri)
                                                    ?.use { input ->
                                                        val opts = android.graphics
                                                            .BitmapFactory.Options().apply {
                                                                inSampleSize = 8
                                                            }
                                                        android.graphics.BitmapFactory
                                                            .decodeStream(input, null, opts)
                                                    }
                                            }
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                }
                                Box(
                                    Modifier.aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .hapticClickable { onPick(photo.uri) }
                                ) {
                                    thumb?.let { bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = photo.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
    }
}


@Composable
private fun FontManagerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fonts by remember { mutableStateOf(loadImportedFonts(context)) }
    val selected = remember { mutableStateListOf<String>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                withLoading {
                    val (imported, skipped) = withContext(Dispatchers.IO) {
                        importFonts(context, uris)
                    }
                    fonts = loadImportedFonts(context)
                    status = "${imported.size} fonte(s) importada(s)" +
                        if (skipped > 0) ", $skipped ignorada(s)" else ""
                }
            }
        }
    }
    var exportNames by remember { mutableStateOf<List<String>?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                withLoading("Exportando. Espere um pouco") {
                    val bytes = withContext(Dispatchers.IO) {
                        exportFontsZip(context, exportNames)
                    }
                    val ok = bytes != null && withContext(Dispatchers.IO) {
                        writeBytesToUri(context, uri, bytes)
                    }
                    status = if (ok) "Fontes exportadas (.zip)"
                    else "Não foi possível exportar"
                }
            }
        }
    }
    TouchSheet(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tr("Fontes"), fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                Modifier.heightIn(max = 520.dp)
                    .elasticOverscroll().verticalScroll(rememberScrollState())
            ) {
                if (fonts.isEmpty()) {
                    Text(
                        tr("Nenhuma fonte importada ainda. Importe arquivos .ttf, .otf ou um .zip com fontes."),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                fonts.forEach { name ->
                    val typeface = FontRegistry.get(name)
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (name in selected) {
                                    MaterialTheme.colorScheme
                                        .primaryContainer
                                } else {
                                    MaterialTheme.colorScheme
                                        .surfaceContainer
                                }
                            )
                            .border(
                                if (name in selected) 1.5.dp else 1.dp,
                                if (name in selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                RoundedCornerShape(16.dp)
                            )
                            .hapticClickable {
                                if (name in selected) selected.remove(name)
                                else selected.add(name)
                            }
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HapticCheckbox(
                            checked = name in selected,
                            onCheckedChange = { checked ->
                                if (checked) selected.add(name)
                                else selected.remove(name)
                            }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                name, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "AaBbCc 123 — Eikon",
                                fontSize = 17.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = typeface?.let {
                                    androidx.compose.ui.text.font
                                        .FontFamily(it)
                                }
                            )
                        }
                        HapticIconButton(
                            onClick = {
                                deleteImportedFont(context, name)
                                selected.remove(name)
                                fonts = loadImportedFonts(context)
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = tr("Excluir fonte"),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (status != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr(status!!), fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                ChipGrid(
                    listOf(
                        ChipSpec(
                            "Importar", icon = Icons.Filled.Download
                        ) { importLauncher.launch(arrayOf("*/*")) },
                        ChipSpec(
                            "Exportar selecionadas",
                            enabled = selected.isNotEmpty(),
                            icon = Icons.Filled.Upload
                        ) {
                            exportNames = selected.toList()
                            exportLauncher.launch("touch-studio-fontes.zip")
                        },
                        ChipSpec(
                            "Exportar todas",
                            enabled = fonts.isNotEmpty(),
                            icon = Icons.Filled.Upload
                        ) {
                            exportNames = null
                            exportLauncher.launch("touch-studio-fontes.zip")
                        },
                        ChipSpec(
                            "Compartilhar selecionadas",
                            enabled = selected.isNotEmpty(),
                            icon = Icons.Filled.Share
                        ) {
                            if (!shareFontsZip(context, selected.toList())) {
                                status = "Não foi possível compartilhar"
                            }
                        },
                        ChipSpec(
                            "Compartilhar todas",
                            enabled = fonts.isNotEmpty(),
                            icon = Icons.Filled.Share
                        ) {
                            if (!shareFontsZip(context, null)) {
                                status = "Não foi possível compartilhar"
                            }
                        },
                        ChipSpec(
                            "Excluir selecionadas",
                            enabled = selected.isNotEmpty(),
                            icon = Icons.Filled.Delete
                        ) { confirmDelete = true },
                        ChipSpec(
                            "Excluir todas",
                            enabled = fonts.isNotEmpty(),
                            icon = Icons.Filled.Delete
                        ) {
                            selected.clear()
                            selected.addAll(fonts)
                            confirmDelete = true
                        }
                    ),
                    columns = 2
                )
            }
        },
        confirmButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Fechar")) }
        }
    )
    if (confirmDelete) {
        TouchSheet(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Excluir fontes?")) },
            text = {
                Text(
                    "${selected.size} ${tr("fonte(s) serão excluídas do aparelho.")}"
                )
            },
            confirmButton = {
                HapticButton(onClick = {
                    selected.toList().forEach {
                        deleteImportedFont(context, it)
                    }
                    selected.clear()
                    fonts = loadImportedFonts(context)
                    confirmDelete = false
                }) { Text(tr("Excluir")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { confirmDelete = false }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
}

@Composable
private fun HomeScreen(
    editor: EditorState,
    projects: List<ProjectInfo>,
    hasDocument: Boolean,
    documentLabel: String,
    draftAvailable: Boolean,
    draftTime: Long,
    onRestoreDraft: () -> Unit,
    onDiscardDraft: () -> Unit,
    onNew: (Int, Int, Boolean, String, Int) -> Unit,
    onOpenPhoto: () -> Unit,
    onImportPsd: () -> Unit,
    onContinue: () -> Unit,
    onOpenProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    var whiteBackground by remember { mutableStateOf(true) }
    val contextForPresets = LocalContext.current
    var customW by remember { mutableStateOf("1080") }
    var customH by remember { mutableStateOf("1080") }
    val presetPrefs = remember {
        contextForPresets.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
    }
    var customPresets by remember {
        mutableStateOf(
            (presetPrefs.getString("custom_size_presets", "") ?: "")
                .split(";").mapNotNull { entry ->
                    val parts = entry.split("|")
                    val w = parts.getOrNull(1)?.toIntOrNull()
                    val h = parts.getOrNull(2)?.toIntOrNull()
                    if (parts.size == 3 && w != null && h != null) {
                        Triple(parts[0], w, h)
                    } else null
                }
        )
    }
    var presetName by remember { mutableStateOf("") }
    var newProjectName by remember { mutableStateOf("") }
    var newProjectDpi by remember { mutableIntStateOf(72) }
    fun persistCustomPresets(list: List<Triple<String, Int, Int>>) {
        customPresets = list
        presetPrefs.edit().putString(
            "custom_size_presets",
            list.joinToString(";") { "${it.first}|${it.second}|${it.third}" }
        ).apply()
    }
    var deleteTarget by remember { mutableStateOf<ProjectInfo?>(null) }
    val selectedProjects = remember { mutableStateListOf<String>() }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var confirmNew by remember { mutableStateOf<Triple<Int, Int, Boolean>?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var showFonts by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    val homeContext = LocalContext.current
    var showHomeTips by remember {
        val prefs = homeContext.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
        val seen = prefs.getBoolean("onboarding_seen", false)
        val existingUser = projects.isNotEmpty() ||
            prefs.contains("theme_mode") ||
            prefs.contains("profile_name") ||
            java.io.File(homeContext.filesDir, "profile.jpg").isFile
        if (!seen && existingUser) {
            prefs.edit().putBoolean("onboarding_seen", true).apply()
        }
        mutableStateOf(!seen && !existingUser)
    }
    var homeAutoHide by remember {
        mutableStateOf(
            homeContext.getSharedPreferences(
                "eikon_settings",
                android.content.Context.MODE_PRIVATE
            ).getBoolean("auto_hide_panels", false)
        )
    }
    val homeScroll = rememberScrollState()
    val homeScope = rememberCoroutineScope()
    var localProjects by remember(projects) { mutableStateOf(projects) }
    val folderPrefs = remember {
        homeContext.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
    }
    var folders by remember {
        mutableStateOf(
            folderPrefs.getString("project_folders", "")
                ?.split("|")?.filter { it.isNotBlank() } ?: emptyList()
        )
    }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameFolderTarget by remember { mutableStateOf<String?>(null) }
    var deleteFolderTarget by remember { mutableStateOf<String?>(null) }
    var folderPasswords by remember {
        mutableStateOf<Map<String, String>>(
            folderPrefs.getString("folder_passwords", "")
                ?.split("\n")?.filter { it.contains("|") }
                ?.associate {
                    it.substringBefore("|") to it.substringAfter("|")
                } ?: emptyMap()
        )
    }
    var unlockedFolders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var unlockTarget by remember { mutableStateOf<String?>(null) }
    var passwordTarget by remember { mutableStateOf<String?>(null) }
    var removePasswordTarget by remember { mutableStateOf<String?>(null) }
    fun saveFolderPasswords(map: Map<String, String>) {
        folderPasswords = map
        folderPrefs.edit().putString(
            "folder_passwords",
            map.entries.joinToString("\n") { "${it.key}|${it.value}" }
        ).apply()
    }
    fun folderPasswordHash(salt: String, password: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$salt:$password".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
    fun setFolderPassword(folder: String, password: String) {
        val salt = java.util.UUID.randomUUID().toString().take(16)
        saveFolderPasswords(
            folderPasswords + (folder to
                "$salt:${folderPasswordHash(salt, password)}")
        )
        unlockedFolders = unlockedFolders + folder
    }
    fun checkFolderPassword(folder: String, password: String): Boolean {
        val stored = folderPasswords[folder] ?: return true
        val salt = stored.substringBefore(":")
        return stored.substringAfter(":") ==
            folderPasswordHash(salt, password)
    }
    fun isFolderLocked(folder: String): Boolean =
        folderPasswords.containsKey(folder) && folder !in unlockedFolders

    var propsTarget by remember { mutableStateOf<ProjectInfo?>(null) }
    var moveTarget by remember { mutableStateOf<ProjectInfo?>(null) }
    var exportTarget by remember { mutableStateOf<ProjectInfo?>(null) }
    fun saveFolders(list: List<String>) {
        folders = list
        folderPrefs.edit()
            .putString("project_folders", list.joinToString("|")).apply()
    }
    fun refreshLocalProjects() {
        localProjects = listProjectInfos(homeContext)
    }
    fun moveProjectToFolder(project: ProjectInfo, folder: String) {
        val ok = updateProjectMeta(homeContext, project.dirName, folder = folder)
        if (ok) {
            if (editor.projectName == project.name) {
                editor.projectFolder = folder
            }
            localProjects = localProjects.map {
                if (it.dirName == project.dirName) it.copy(folder = folder)
                else it
            }
            refreshLocalProjects()
        } else {
            Toast.makeText(
                homeContext, tr("Não foi possível mover o projeto"),
                Toast.LENGTH_SHORT
            ).show()
        }
        moveTarget = null
    }
    val allFolders = (folders + localProjects.map { it.folder }
        .filter { it.isNotBlank() }).distinct().sorted()
    var showCreate by remember { mutableStateOf(false) }
    var createStep by remember { mutableStateOf(0) }
    var presetCategory by remember { mutableStateOf("Ilustração") }
    val dateFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    fun requestNew(w: Int, h: Int, white: Boolean) {
        if (hasDocument) confirmNew = Triple(w, h, white)
        else onNew(w, h, white, newProjectName.trim(), newProjectDpi)
    }

    @Composable
    fun SectionTitle(text: String) {
        Text(
            tr(text), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 14.dp, bottom = 7.dp)
        )
    }

    // Preset card: real surface, visible edge (chanfro) and a miniature
    // tile shaped by the preset's own aspect ratio, with the platform
    // glyph drawn inside it for Social presets. Selected = the preset
    // matches the current custom size.
    @Composable
    fun SizeCard(
        label: String, w: Int, h: Int, modifier: Modifier = Modifier,
        selected: Boolean = false
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (selected) BorderStroke(
                1.5.dp, MaterialTheme.colorScheme.primary
            ) else null,
            shadowElevation = if (selected) 3.dp else 0.dp,
            modifier = modifier.height(54.dp).clip(RoundedCornerShape(16.dp))
                .hapticClickable {
                    customW = w.toString()
                    customH = h.toString()
                }
        ) {
            Row(
                modifier = Modifier.fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val ratio = (w.toFloat() / max(1, h)).coerceIn(0.55f, 1.8f)
                val tileW = if (ratio >= 1f) 42.dp else (42f * ratio).dp
                val tileH = if (ratio >= 1f) (42f / ratio).dp else 42.dp
                Box(
                    Modifier.size(width = 44.dp, height = 44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(width = tileW, height = tileH)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(
                                1.dp,
                                if (selected)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val glyphColor = if (selected)
                            MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                        Canvas(
                            Modifier.size(
                                min(tileW.value, tileH.value).dp * 0.8f
                            )
                        ) {
                            val u = size.width
                            val stroke = Stroke(
                                width = u * 0.075f, cap = StrokeCap.Round
                            )
                            when {
                                label.startsWith("Instagram") -> {
                                    drawRoundRect(
                                        glyphColor,
                                        topLeft = Offset(u * 0.14f, u * 0.14f),
                                        size = Size(u * 0.72f, u * 0.72f),
                                        cornerRadius =
                                            androidx.compose.ui.geometry
                                                .CornerRadius(u * 0.22f, u * 0.22f),
                                        style = stroke
                                    )
                                    drawCircle(
                                        glyphColor, radius = u * 0.17f,
                                        center = center, style = stroke
                                    )
                                    drawCircle(
                                        glyphColor, radius = u * 0.045f,
                                        center = Offset(u * 0.74f, u * 0.26f)
                                    )
                                }
                                label.startsWith("YouTube") -> {
                                    drawRoundRect(
                                        glyphColor,
                                        topLeft = Offset(u * 0.08f, u * 0.2f),
                                        size = Size(u * 0.84f, u * 0.6f),
                                        cornerRadius =
                                            androidx.compose.ui.geometry
                                                .CornerRadius(u * 0.16f, u * 0.16f),
                                        style = stroke
                                    )
                                    val path = Path().apply {
                                        moveTo(u * 0.42f, u * 0.38f)
                                        lineTo(u * 0.42f, u * 0.62f)
                                        lineTo(u * 0.64f, u * 0.5f)
                                        close()
                                    }
                                    drawPath(path, glyphColor)
                                }
                                label.startsWith("TikTok") -> {
                                    drawCircle(
                                        glyphColor, radius = u * 0.15f,
                                        center = Offset(u * 0.36f, u * 0.72f)
                                    )
                                    drawLine(
                                        glyphColor,
                                        Offset(u * 0.51f, u * 0.72f),
                                        Offset(u * 0.51f, u * 0.2f),
                                        strokeWidth = u * 0.09f,
                                        cap = StrokeCap.Round
                                    )
                                    val flag = Path().apply {
                                        moveTo(u * 0.51f, u * 0.2f)
                                        quadraticTo(
                                            u * 0.8f, u * 0.24f,
                                            u * 0.82f, u * 0.5f
                                        )
                                    }
                                    drawPath(flag, glyphColor, style = stroke)
                                }
                                label.startsWith("WhatsApp") -> {
                                    drawCircle(
                                        glyphColor, radius = u * 0.35f,
                                        center = Offset(u * 0.53f, u * 0.45f),
                                        style = stroke
                                    )
                                    val tail = Path().apply {
                                        moveTo(u * 0.3f, u * 0.7f)
                                        lineTo(u * 0.18f, u * 0.9f)
                                        lineTo(u * 0.44f, u * 0.79f)
                                    }
                                    drawPath(tail, glyphColor, style = stroke)
                                    drawArc(
                                        glyphColor, startAngle = 160f,
                                        sweepAngle = 140f, useCenter = false,
                                        topLeft = Offset(u * 0.34f, u * 0.26f),
                                        size = Size(u * 0.38f, u * 0.38f),
                                        style = Stroke(
                                            width = u * 0.11f,
                                            cap = StrokeCap.Round
                                        )
                                    )
                                    drawCircle(
                                        glyphColor, radius = u * 0.07f,
                                        center = Offset(u * 0.35f, u * 0.52f)
                                    )
                                    drawCircle(
                                        glyphColor, radius = u * 0.07f,
                                        center = Offset(u * 0.63f, u * 0.28f)
                                    )
                                }
                                label.startsWith("X ") -> {
                                    drawLine(
                                        glyphColor,
                                        Offset(u * 0.24f, u * 0.24f),
                                        Offset(u * 0.76f, u * 0.76f),
                                        strokeWidth = u * 0.09f,
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        glyphColor,
                                        Offset(u * 0.76f, u * 0.24f),
                                        Offset(u * 0.24f, u * 0.76f),
                                        strokeWidth = u * 0.09f,
                                        cap = StrokeCap.Round
                                    )
                                }
                                label.startsWith("Facebook") -> {
                                    drawCircle(
                                        glyphColor, radius = u * 0.42f,
                                        center = center, style = stroke
                                    )
                                    val f = Path().apply {
                                        moveTo(u * 0.56f, u * 0.84f)
                                        lineTo(u * 0.56f, u * 0.4f)
                                        quadraticTo(
                                            u * 0.56f, u * 0.24f,
                                            u * 0.72f, u * 0.24f
                                        )
                                    }
                                    drawPath(f, glyphColor, style = stroke)
                                    drawLine(
                                        glyphColor,
                                        Offset(u * 0.44f, u * 0.5f),
                                        Offset(u * 0.68f, u * 0.5f),
                                        strokeWidth = u * 0.075f,
                                        cap = StrokeCap.Round
                                    )
                                }
                                label.startsWith("Pinterest") -> {
                                    drawCircle(
                                        glyphColor, radius = u * 0.42f,
                                        center = center, style = stroke
                                    )
                                    val p = Path().apply {
                                        moveTo(u * 0.42f, u * 0.76f)
                                        lineTo(u * 0.42f, u * 0.28f)
                                        lineTo(u * 0.55f, u * 0.28f)
                                        quadraticTo(
                                            u * 0.7f, u * 0.28f,
                                            u * 0.7f, u * 0.41f
                                        )
                                        quadraticTo(
                                            u * 0.7f, u * 0.54f,
                                            u * 0.55f, u * 0.54f
                                        )
                                        lineTo(u * 0.42f, u * 0.54f)
                                    }
                                    drawPath(p, glyphColor, style = stroke)
                                }
                                label.startsWith("LinkedIn") -> {
                                    drawRoundRect(
                                        glyphColor,
                                        topLeft = Offset(u * 0.1f, u * 0.1f),
                                        size = Size(u * 0.8f, u * 0.8f),
                                        cornerRadius =
                                            androidx.compose.ui.geometry
                                                .CornerRadius(u * 0.18f, u * 0.18f),
                                        style = stroke
                                    )
                                    drawCircle(
                                        glyphColor, radius = u * 0.05f,
                                        center = Offset(u * 0.33f, u * 0.33f)
                                    )
                                    drawLine(
                                        glyphColor,
                                        Offset(u * 0.33f, u * 0.47f),
                                        Offset(u * 0.33f, u * 0.72f),
                                        strokeWidth = u * 0.09f,
                                        cap = StrokeCap.Round
                                    )
                                    val n = Path().apply {
                                        moveTo(u * 0.5f, u * 0.72f)
                                        lineTo(u * 0.5f, u * 0.47f)
                                        moveTo(u * 0.5f, u * 0.58f)
                                        quadraticTo(
                                            u * 0.5f, u * 0.44f,
                                            u * 0.61f, u * 0.44f
                                        )
                                        quadraticTo(
                                            u * 0.72f, u * 0.44f,
                                            u * 0.72f, u * 0.58f
                                        )
                                        lineTo(u * 0.72f, u * 0.72f)
                                    }
                                    drawPath(n, glyphColor, style = stroke)
                                }
                                else -> {
                                    val r = w.toFloat() / max(1, h)
                                    val rectW = if (r >= 1f) u * 0.86f
                                    else u * 0.86f * r
                                    val rectH = if (r >= 1f) u * 0.86f / r
                                    else u * 0.86f
                                    val tl = Offset(
                                        (u - rectW) / 2f, (u - rectH) / 2f
                                    )
                                    drawRoundRect(
                                        glyphColor.copy(alpha = 0.16f),
                                        topLeft = tl,
                                        size = Size(rectW, rectH),
                                        cornerRadius =
                                            androidx.compose.ui.geometry
                                                .CornerRadius(u * 0.08f, u * 0.08f)
                                    )
                                    drawRoundRect(
                                        glyphColor, topLeft = tl,
                                        size = Size(rectW, rectH),
                                        cornerRadius =
                                            androidx.compose.ui.geometry
                                                .CornerRadius(u * 0.08f, u * 0.08f),
                                        style = stroke
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr(label), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (selected)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "$w × $h", fontSize = 11.sp, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = tr("Selecionado"),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    @Composable
    fun CreateColumn(modifier: Modifier = Modifier) {
        Column(modifier) {
            if (hasDocument) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .hapticClickable { onContinue() }
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(21.dp),
                                tint = MaterialTheme.colorScheme
                                    .onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr("Continuar"), fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (documentLabel.isNotBlank()) {
                                Text(
                                    documentLabel, fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme
                                        .onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (draftAvailable && !hasDocument) {
                if (hasDocument) Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = 12.dp, vertical = 9.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.History, contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme
                                .onPrimaryContainer
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr("Rascunho automático"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme
                                    .onPrimaryContainer
                            )
                            Text(
                                dateFormat.format(Date(draftTime)),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme
                                    .onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        HapticTextButton(onClick = onDiscardDraft) {
                            Text(tr("Descartar"))
                        }
                        HapticButton(
                            onClick = onRestoreDraft,
                            modifier = Modifier.height(38.dp)
                        ) { Text(tr("Restaurar"), fontSize = 13.sp) }
                    }
                }
            }
        }
    }

    @Composable
    fun RecentsColumn(modifier: Modifier = Modifier) {
        @Composable
        fun ProjectCard(
            project: ProjectInfo, cardModifier: Modifier,
            thumbHeight: androidx.compose.ui.unit.Dp
        ) {
            val isSelectedProject = project.dirName in selectedProjects
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    if (isSelectedProject) 2.dp else 1.dp,
                    if (isSelectedProject) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = cardModifier
                    .clip(RoundedCornerShape(18.dp))
                    .hapticCombinedClickable(
                        onClick = {
                            if (selectedProjects.isNotEmpty()) {
                                if (isSelectedProject) {
                                    selectedProjects.remove(project.dirName)
                                } else {
                                    selectedProjects.add(project.dirName)
                                }
                            } else {
                                onOpenProject(project.dirName)
                            }
                        },
                        onLongClick = {
                            if (isSelectedProject) {
                                selectedProjects.remove(project.dirName)
                            } else {
                                selectedProjects.add(project.dirName)
                            }
                        }
                    )
            ) {
                Column {
                    val thumb = produceState<Bitmap?>(
                        initialValue = null, project.thumbFile
                    ) {
                        value = withContext(Dispatchers.IO) {
                            loadProjectThumbnail(project.thumbFile)
                        }
                    }.value
                    Box(
                        Modifier.fillMaxWidth().height(thumbHeight)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                Icons.Filled.Image,
                                contentDescription = null,
                                modifier = Modifier.size(30.dp),
                                tint = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                        }
                        if (isSelectedProject) {
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .padding(6.dp).size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        MaterialTheme.colorScheme.primary
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = tr("Selecionado"),
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.padding(
                            start = 10.dp, end = 0.dp,
                            top = 6.dp, bottom = 6.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr(project.name), fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                buildString {
                                    if (project.width > 0) {
                                        append(
                                            "${project.width}×" +
                                                "${project.height} • "
                                        )
                                    }
                                    append(
                                        dateFormat.format(
                                            Date(project.modified)
                                        )
                                    )
                                    if (project.folder.isNotBlank()) {
                                        append(" • ${project.folder}")
                                    }
                                },
                                fontSize = 10.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                        }
                        var cardMenuOpen by remember(project.dirName) {
                            mutableStateOf(false)
                        }
                        Box {
                            HapticIconButton(
                                onClick = { cardMenuOpen = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription =
                                        tr("Opções do projeto"),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme
                                        .onSurfaceVariant
                                )
                            }
                            EikonDropdownMenu(
                                expanded = cardMenuOpen,
                                onDismissRequest = { cardMenuOpen = false },
                            ) {
                                HapticDropdownMenuItem(
                                    text = { Text(tr("Propriedades")) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Info,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        cardMenuOpen = false
                                        propsTarget = project
                                    }
                                )
                                HapticDropdownMenuItem(
                                    text = { Text(tr("Exportar")) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Download,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        cardMenuOpen = false
                                        exportTarget = project
                                    }
                                )
                                HapticDropdownMenuItem(
                                    text = { Text(tr("Mover para pasta")) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Folder,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        cardMenuOpen = false
                                        moveTarget = project
                                    }
                                )
                                HapticDropdownMenuItem(
                                    text = { Text(tr("Excluir")) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        cardMenuOpen = false
                                        deleteTarget = project
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(modifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SectionTitle("Minha galeria (${localProjects.size})")
                }
                if (selectedProjects.isNotEmpty()) {
                    Text(
                        "${selectedProjects.size} ${tr("selecionados")}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    HapticIconButton(
                        onClick = { confirmDeleteSelected = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = tr("Excluir selecionados"),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    HapticIconButton(
                        onClick = { selectedProjects.clear() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = tr("Limpar seleção"),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.weight(1f)) {
                    SmallChip(
                        "Todas", selectedFolder == null,
                        { selectedFolder = null },
                        icon = Icons.Filled.PhotoLibrary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(Modifier.weight(1f)) {
                    SmallChip(
                        "Nova pasta", false, { showNewFolder = true },
                        icon = Icons.Filled.CreateNewFolder,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (allFolders.isNotEmpty()) {
                allFolders.chunked(2).forEach { rowFolders ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowFolders.forEach { folder ->
                            val folderProjects = localProjects.filter {
                                it.folder == folder
                            }
                            val folderSelected = selectedFolder == folder
                            var folderMenu by remember(folder) {
                                mutableStateOf(false)
                            }
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (folderSelected)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .hapticClickable {
                                        if (isFolderLocked(folder)) {
                                            unlockTarget = folder
                                        } else {
                                            selectedFolder =
                                                if (folderSelected) null
                                                else folder
                                        }
                                    }
                            ) {
                                Column {
                                    Box(
                                        Modifier.fillMaxWidth().height(96.dp)
                                            .background(
                                                MaterialTheme.colorScheme
                                                    .surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val coverThumbs = produceState<
                                            List<Bitmap>
                                        >(
                                            initialValue = emptyList(),
                                            folder,
                                            folderProjects.map {
                                                it.thumbFile?.path
                                            }
                                        ) {
                                            value = withContext(
                                                Dispatchers.IO
                                            ) {
                                                folderProjects.take(3)
                                                    .mapNotNull {
                                                        loadProjectThumbnail(
                                                            it.thumbFile
                                                        )
                                                    }
                                            }
                                        }.value
                                        if (isFolderLocked(folder)) {
                                            Icon(
                                                Icons.Filled.Lock,
                                                contentDescription = tr(
                                                    "Pasta protegida"
                                                ),
                                                modifier = Modifier.size(40.dp),
                                                tint = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant
                                            )
                                        } else if (coverThumbs.isEmpty()) {
                                            Icon(
                                                Icons.Filled.Folder,
                                                contentDescription = null,
                                                modifier = Modifier.size(44.dp),
                                                tint = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant
                                            )
                                        } else {
                                            coverThumbs.forEachIndexed {
                                                    index, thumb ->
                                                val rotation = when (index) {
                                                    0 -> -7f
                                                    1 -> 5f
                                                    else -> 0f
                                                }
                                                val offsetX = when (index) {
                                                    0 -> (-22).dp
                                                    1 -> 22.dp
                                                    else -> 0.dp
                                                }
                                                Image(
                                                    bitmap = thumb
                                                        .asImageBitmap(),
                                                    contentDescription = null,
                                                    contentScale =
                                                        ContentScale.Crop,
                                                    modifier = Modifier
                                                        .offset(x = offsetX)
                                                        .rotate(rotation)
                                                        .size(
                                                            width = 58.dp,
                                                            height = 76.dp
                                                        )
                                                        .clip(
                                                            RoundedCornerShape(
                                                                8.dp
                                                            )
                                                        )
                                                        .border(
                                                            1.dp,
                                                            MaterialTheme
                                                                .colorScheme
                                                                .outlineVariant,
                                                            RoundedCornerShape(
                                                                8.dp
                                                            )
                                                        )
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme
                                                .surface,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(8.dp).size(30.dp)
                                        ) {
                                            Box(
                                                Modifier.fillMaxSize(),
                                                contentAlignment =
                                                    Alignment.Center
                                            ) {
                                                Icon(
                                                    if (folderPasswords
                                                            .containsKey(folder)
                                                    ) Icons.Filled.Lock
                                                    else Icons.Filled.Folder,
                                                    contentDescription = null,
                                                    modifier =
                                                        Modifier.size(17.dp),
                                                    tint = MaterialTheme
                                                        .colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .padding(
                                                start = 12.dp, end = 4.dp,
                                                top = 8.dp, bottom = 8.dp
                                            ),
                                        verticalAlignment =
                                            Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                folder, fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${folderProjects.size} " +
                                                    tr(
                                                        if (folderProjects
                                                                .size == 1
                                                        ) "projeto"
                                                        else "projetos"
                                                    ),
                                                fontSize = 11.sp,
                                                color = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant
                                            )
                                        }
                                        Box {
                                            HapticIconButton(
                                                onClick = {
                                                    folderMenu = true
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.MoreVert,
                                                    contentDescription = tr(
                                                        "Opções da pasta"
                                                    ),
                                                    modifier =
                                                        Modifier.size(19.dp)
                                                )
                                            }
                                            EikonDropdownMenu(
                                                expanded = folderMenu,
                                                onDismissRequest = {
                                                    folderMenu = false
                                                }
                                            ) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            tr("Renomear pasta")
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Filled.Edit,
                                                            contentDescription =
                                                                null
                                                        )
                                                    },
                                                    onClick = {
                                                        folderMenu = false
                                                        renameFolderTarget =
                                                            folder
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            tr(
                                                                if (folderPasswords
                                                                        .containsKey(
                                                                            folder
                                                                        )
                                                                ) "Alterar senha da pasta"
                                                                else "Proteger pasta com senha"
                                                            )
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Filled.Lock,
                                                            contentDescription =
                                                                null
                                                        )
                                                    },
                                                    onClick = {
                                                        folderMenu = false
                                                        if (isFolderLocked(
                                                                folder
                                                            )
                                                        ) {
                                                            unlockTarget =
                                                                folder
                                                        } else {
                                                            passwordTarget =
                                                                folder
                                                        }
                                                    }
                                                )
                                                if (folderPasswords
                                                        .containsKey(folder)
                                                ) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                tr(
                                                                    "Remover senha da pasta"
                                                                )
                                                            )
                                                        },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Filled
                                                                    .LockOpen,
                                                                contentDescription =
                                                                    null
                                                            )
                                                        },
                                                        onClick = {
                                                            folderMenu = false
                                                            removePasswordTarget =
                                                                folder
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            tr("Excluir pasta")
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Filled.Delete,
                                                            contentDescription =
                                                                null
                                                        )
                                                    },
                                                    onClick = {
                                                        folderMenu = false
                                                        deleteFolderTarget =
                                                            folder
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (rowFolders.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (localProjects.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape)
                                .background(
                                    MaterialTheme.colorScheme
                                        .secondaryContainer
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme
                                    .onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            tr("Nenhum projeto salvo ainda"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val shownProjects = if (selectedFolder == null) {
                    localProjects.filter {
                        it.folder.isBlank() || !isFolderLocked(it.folder)
                    }
                } else if (isFolderLocked(selectedFolder!!)) {
                    emptyList()
                } else localProjects.filter { it.folder == selectedFolder }
                if (shownProjects.isEmpty()) {
                    HintText("Nenhum projeto nesta pasta")
                } else {
                    // One project gets a large featured card; with
                    // 2+ projects all cards are small in the grid.
                    if (shownProjects.size == 1) {
                        ProjectCard(
                            shownProjects.first(),
                            Modifier.fillMaxWidth(),
                            200.dp
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    (if (shownProjects.size == 1) {
                        shownProjects.drop(1)
                    } else shownProjects).chunked(2)
                        .forEach { rowProjects ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {
                                rowProjects.forEach { project ->
                                    ProjectCard(
                                        project, Modifier.weight(1f), 96.dp
                                    )
                                }
                                if (rowProjects.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                }
            }
        }
    }

    @Composable
    fun CreateMenuRow(
        icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                alpha = 1f
            ),
            modifier = Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(20.dp)).hapticClickable { onClick() }
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon, contentDescription = null, modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr(title), fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        tr(subtitle), fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.Filled.ChevronRight, contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showNewFolder || renameFolderTarget != null) {
        var folderName by remember(renameFolderTarget, showNewFolder) {
            mutableStateOf(renameFolderTarget ?: "")
        }
        TouchSheet(
            onDismissRequest = {
                showNewFolder = false; renameFolderTarget = null
            },
            title = {
                Text(
                    tr(
                        if (renameFolderTarget != null) "Renomear pasta"
                        else "Nova pasta"
                    )
                )
            },
            text = {
                OutlinedTextField(
                    shape = RoundedCornerShape(16.dp),
                    colors = touchFieldColors(),
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text(tr("Nome da pasta")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                HapticButton(
                    onClick = {
                        val name = folderName.trim().replace("|", " ")
                        if (name.isNotBlank()) {
                            val old = renameFolderTarget
                            if (old != null && old != name) {
                                renameProjectFolder(homeContext, old, name)
                                if (editor.projectFolder == old) {
                                    editor.projectFolder = name
                                }
                                saveFolders(
                                    (folders - old + name).distinct()
                                )
                                folderPasswords[old]?.let { stored ->
                                    saveFolderPasswords(
                                        folderPasswords - old +
                                            (name to stored)
                                    )
                                }
                                if (old in unlockedFolders) {
                                    unlockedFolders =
                                        unlockedFolders - old + name
                                }
                                selectedFolder = name
                                refreshLocalProjects()
                            } else if (old == null) {
                                saveFolders((folders + name).distinct())
                                selectedFolder = name
                            }
                        }
                        showNewFolder = false; renameFolderTarget = null
                    },
                    enabled = folderName.isNotBlank()
                ) { Text(tr("Salvar")) }
            },
            dismissButton = {
                HapticTextButton(onClick = {
                    showNewFolder = false; renameFolderTarget = null
                }) { Text(tr("Cancelar")) }
            }
        )
    }
    unlockTarget?.let { folder ->
        var password by remember(folder) { mutableStateOf("") }
        var wrong by remember(folder) { mutableStateOf(false) }
        TouchSheet(
            onDismissRequest = { unlockTarget = null },
            title = { Text(tr("Pasta protegida")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("Digite a senha para abrir esta pasta."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = password,
                        onValueChange = { password = it; wrong = false },
                        label = { Text(tr("Senha")) },
                        singleLine = true,
                        isError = wrong,
                        visualTransformation =
                            androidx.compose.ui.text.input
                                .PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (wrong) {
                        Text(
                            tr("Senha incorreta"),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                HapticButton(
                    onClick = {
                        if (checkFolderPassword(folder, password)) {
                            unlockedFolders = unlockedFolders + folder
                            selectedFolder = folder
                            unlockTarget = null
                        } else wrong = true
                    },
                    enabled = password.isNotEmpty()
                ) { Text(tr("Abrir")) }
            },
            dismissButton = {
                HapticTextButton(
                    onClick = { unlockTarget = null }
                ) { Text(tr("Cancelar")) }
            }
        )
    }
    passwordTarget?.let { folder ->
        var password by remember(folder) { mutableStateOf("") }
        var confirm by remember(folder) { mutableStateOf("") }
        val valid = password.length >= 4 && password == confirm
        TouchSheet(
            onDismissRequest = { passwordTarget = null },
            title = {
                Text(
                    tr(
                        if (folderPasswords.containsKey(folder))
                            "Alterar senha da pasta"
                        else "Proteger pasta com senha"
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "Sem a senha, ninguém abre os projetos desta pasta no app. Guarde bem: sem ela não dá para recuperar."
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(tr("Nova senha (mínimo 4)")) },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input
                                .PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = { Text(tr("Confirmar senha")) },
                        singleLine = true,
                        isError = confirm.isNotEmpty() && confirm != password,
                        visualTransformation =
                            androidx.compose.ui.text.input
                                .PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                HapticButton(
                    onClick = {
                        setFolderPassword(folder, password)
                        passwordTarget = null
                        Toast.makeText(
                            homeContext,
                            tr("Pasta protegida com senha"),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    enabled = valid
                ) { Text(tr("Salvar")) }
            },
            dismissButton = {
                HapticTextButton(
                    onClick = { passwordTarget = null }
                ) { Text(tr("Cancelar")) }
            }
        )
    }
    removePasswordTarget?.let { folder ->
        var password by remember(folder) { mutableStateOf("") }
        var wrong by remember(folder) { mutableStateOf(false) }
        TouchSheet(
            onDismissRequest = { removePasswordTarget = null },
            title = { Text(tr("Remover senha da pasta")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("Digite a senha atual para remover a proteção."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = password,
                        onValueChange = { password = it; wrong = false },
                        label = { Text(tr("Senha")) },
                        singleLine = true,
                        isError = wrong,
                        visualTransformation =
                            androidx.compose.ui.text.input
                                .PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (wrong) {
                        Text(
                            tr("Senha incorreta"),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                HapticButton(
                    onClick = {
                        if (checkFolderPassword(folder, password)) {
                            saveFolderPasswords(folderPasswords - folder)
                            unlockedFolders = unlockedFolders - folder
                            removePasswordTarget = null
                        } else wrong = true
                    },
                    enabled = password.isNotEmpty()
                ) { Text(tr("Remover")) }
            },
            dismissButton = {
                HapticTextButton(
                    onClick = { removePasswordTarget = null }
                ) { Text(tr("Cancelar")) }
            }
        )
    }
    deleteFolderTarget?.let { folder ->
        TouchSheet(
            onDismissRequest = { deleteFolderTarget = null },
            title = { Text(tr("Excluir pasta")) },
            text = {
                Text(
                    tr(
                        "A pasta será excluída e os projetos dela voltam para a galeria, sem apagar nenhum projeto."
                    )
                )
            },
            confirmButton = {
                HapticButton(onClick = {
                    if (isFolderLocked(folder)) {
                        deleteFolderTarget = null
                        unlockTarget = folder
                        return@HapticButton
                    }
                    renameProjectFolder(homeContext, folder, "")
                    saveFolderPasswords(folderPasswords - folder)
                    unlockedFolders = unlockedFolders - folder
                    if (editor.projectFolder == folder) {
                        editor.projectFolder = ""
                    }
                    saveFolders(folders - folder)
                    if (selectedFolder == folder) selectedFolder = null
                    deleteFolderTarget = null
                    refreshLocalProjects()
                }) { Text(tr("Excluir")) }
            },
            dismissButton = {
                HapticTextButton(
                    onClick = { deleteFolderTarget = null }
                ) { Text(tr("Cancelar")) }
            }
        )
    }
    exportTarget?.let { project ->
        var homeExportEditor by remember(project.dirName) {
            mutableStateOf<EditorState?>(null)
        }
        LaunchedEffect(project.dirName) {
            val loaded = withContext(Dispatchers.IO) {
                val temp = EditorState()
                if (loadProject(homeContext, temp, project.dirName)) {
                    temp.projectName = project.name
                    temp
                } else null
            }
            if (loaded != null) {
                homeExportEditor = loaded
            } else {
                Toast.makeText(
                    homeContext,
                    tr("Não foi possível abrir o projeto"),
                    Toast.LENGTH_SHORT
                ).show()
                exportTarget = null
            }
        }
        homeExportEditor?.let { exportEditor ->
            ExportDialog(
                editor = exportEditor,
                toast = { msg ->
                    Toast.makeText(
                        homeContext, tr(msg), Toast.LENGTH_SHORT
                    ).show()
                },
                onDismiss = { exportTarget = null }
            )
        }
    }
    moveTarget?.let { project ->
        TouchSheet(
            onDismissRequest = { moveTarget = null },
            title = { Text(tr("Mover para pasta")) },
            text = {
                Column {
                    HapticTextButton(
                        onClick = { moveProjectToFolder(project, "") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("Sem pasta"), modifier = Modifier.weight(1f))
                    }
                    allFolders.forEach { folder ->
                        HapticTextButton(
                            onClick = {
                                moveProjectToFolder(project, folder)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Filled.Folder, contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(folder, modifier = Modifier.weight(1f))
                            if (project.folder == folder) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    if (allFolders.isEmpty()) {
                        Text(
                            tr("Crie uma pasta primeiro com Nova pasta."),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                HapticTextButton(onClick = { moveTarget = null }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
    propsTarget?.let { project ->
        var propName by remember(project.dirName) {
            mutableStateOf(project.name)
        }
        var propAuthor by remember(project.dirName) {
            mutableStateOf(project.author)
        }
        val fullDate = remember {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        }
        TouchSheet(
            onDismissRequest = { propsTarget = null },
            title = { Text(tr("Propriedades do projeto")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = propName,
                        onValueChange = { propName = it },
                        label = { Text(tr("Nome")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = propAuthor,
                        onValueChange = { propAuthor = it },
                        label = { Text(tr("Autor")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        tr("Criado em") + ": " + if (project.created > 0) {
                            fullDate.format(Date(project.created))
                        } else tr("antes desta versão"),
                        fontSize = 12.5.sp
                    )
                    Text(
                        tr("Modificado em") + ": " +
                            fullDate.format(Date(project.modified)),
                        fontSize = 12.5.sp
                    )
                    if (project.width > 0) {
                        Text(
                            "${project.width} × ${project.height} px",
                            fontSize = 12.5.sp
                        )
                    }
                    Text(
                        tr("Pasta") + ": " + project.folder.ifBlank {
                            tr("Sem pasta")
                        },
                        fontSize = 12.5.sp
                    )
                }
            },
            confirmButton = {
                HapticButton(onClick = {
                    val newName =
                        propName.trim().ifBlank { project.name }
                    if (updateProjectMeta(
                            homeContext, project.dirName,
                            name = newName,
                            author = propAuthor.trim()
                        ) && editor.projectName == project.name
                    ) {
                        editor.projectName = newName
                        editor.projectAuthor = propAuthor.trim()
                    }
                    refreshLocalProjects()
                    propsTarget = null
                }) { Text(tr("Salvar")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { propsTarget = null }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
    if (showFonts) {
        FontManagerDialog(onDismiss = { showFonts = false })
    }
    if (confirmDeleteSelected) {
        TouchSheet(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text(tr("Excluir projetos selecionados?")) },
            text = {
                Text(
                    "${selectedProjects.size} ${tr("projetos serão excluídos. Isso não pode ser desfeito.")}"
                )
            },
            confirmButton = {
                HapticButton(onClick = {
                    selectedProjects.toList().forEach { onDeleteProject(it) }
                    selectedProjects.clear()
                    confirmDeleteSelected = false
                }) { Text(tr("Excluir")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { confirmDeleteSelected = false }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
    if (showCreate) {
        TouchModalSheet(
            onDismissRequest = { showCreate = false },
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true
            ),
        ) {
            val keyboardOpen = WindowInsets.ime
                .getBottom(LocalDensity.current) > 0
            Column(
                modifier = Modifier.fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp)
            ) {
                if (createStep == 0) {
                    Text(
                        tr("Criar ou abrir"), fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    SectionTitle("Abrir")
                    CreateMenuRow(
                        Icons.Filled.PhotoLibrary, "Abrir foto",
                        "Da galeria, como novo documento"
                    ) { showCreate = false; onOpenPhoto() }
                    Spacer(Modifier.height(8.dp))
                    CreateMenuRow(
                        Icons.Filled.Layers, "Importar arquivo",
                        "PSD com camadas, SVG ou ICO"
                    ) { showCreate = false; onImportPsd() }
                    SectionTitle("Criar")
                    CreateMenuRow(
                        Icons.Filled.Description, "Novo documento",
                        "Tamanhos prontos ou personalizado"
                    ) { createStep = 1 }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HapticIconButton(
                            onClick = { createStep = 0 },
                            modifier = Modifier.size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme
                                        .surfaceContainerHigh,
                                    CircleShape
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape
                                )
                        ) {
                            Icon(
                                Icons.Filled.ArrowBack,
                                contentDescription = tr("Voltar"),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tr("Novo documento"), fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            tr("Fundo"), fontSize = 12.sp,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            modifier = Modifier.width(52.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        SmallChip(
                            "Branco", whiteBackground,
                            { whiteBackground = true },
                            swatch = Color.White
                        )
                        Spacer(Modifier.width(6.dp))
                        SmallChip(
                            "Transparente", !whiteBackground,
                            { whiteBackground = false },
                            checkerSwatch = true
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Ilustração", "Social", "Impressão")
                            .forEach { cat ->
                                Box(Modifier.weight(1f)) {
                                    SmallChip(
                                        cat, presetCategory == cat, {
                                            presetCategory = cat
                                        }, modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                    }
                    Spacer(Modifier.height(10.dp))
                    // Presets scroll inside their own contained area, so
                    // the sheet never covers the whole screen and Fundo,
                    // custom size and Criar stay visible.
                    val presets = when (presetCategory) {
                        "Social" -> listOf(
                            Triple("Instagram post", 1080, 1080),
                            Triple("Instagram retrato", 1080, 1350),
                            Triple("Instagram stories", 1080, 1920),
                            Triple("TikTok vídeo", 1080, 1920),
                            Triple("WhatsApp status", 1080, 1920),
                            Triple("YouTube miniatura", 1280, 720),
                            Triple("YouTube banner", 2560, 1440),
                            Triple("X post", 1600, 900),
                            Triple("X capa", 1500, 500),
                            Triple("Facebook post", 1200, 630),
                            Triple("Facebook capa", 1640, 924),
                            Triple("Pinterest pin", 1000, 1500),
                            Triple("LinkedIn post", 1200, 627)
                        )
                        "Impressão" -> listOf(
                            Triple("A4 300dpi", 2480, 3508),
                            Triple("A5 300dpi", 1748, 2480),
                            Triple("B5 300dpi", 2079, 2953),
                            Triple("Cartão postal", 1748, 1181),
                            Triple("Mangá B4", 2579, 3646),
                            Triple("A4 150dpi", 1240, 1754)
                        )
                        else -> listOf(
                            Triple("Quadrado", 1080, 1080),
                            Triple("Retrato", 1080, 1920),
                            Triple("Paisagem", 1920, 1080),
                            Triple("3:4", 1536, 2048),
                            Triple("4:3", 2048, 1536),
                            Triple("4:5", 1080, 1350)
                        )
                    }
                    val customWInt = customW.toIntOrNull() ?: 0
                    val customHInt = customH.toIntOrNull() ?: 0
                    Column(
                        Modifier.fillMaxWidth()
                            .heightIn(
                                max = (LocalConfiguration.current
                                    .screenHeightDp *
                                    if (keyboardOpen) 0.14f else 0.34f).dp
                            )
                            .elasticOverscroll().verticalScroll(rememberScrollState())
                    ) {
                        presets.chunked(2).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp)
                            ) {
                                rowPresets.forEach { (label, w, h) ->
                                    SizeCard(
                                        label, w, h, Modifier.weight(1f),
                                        selected = w == customWInt &&
                                            h == customHInt
                                    )
                                }
                                if (rowPresets.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (customPresets.isNotEmpty()) {
                            SectionTitle("Meus presets")
                            customPresets.chunked(2)
                                .forEach { rowPresets ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowPresets.forEach { (label, w, h) ->
                                            Box(Modifier.weight(1f)) {
                                                SizeCard(
                                                    label, w, h,
                                                    Modifier.fillMaxWidth(),
                                                    selected =
                                                        w == customWInt &&
                                                            h == customHInt
                                                )
                                                HapticIconButton(
                                                    onClick = {
                                                        persistCustomPresets(
                                                            customPresets
                                                                .filter {
                                                                    it != Triple(
                                                                        label,
                                                                        w, h
                                                                    )
                                                                }
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .align(
                                                            Alignment.TopEnd
                                                        )
                                                        .padding(4.dp)
                                                        .size(28.dp)
                                                        .background(
                                                            MaterialTheme
                                                                .colorScheme
                                                                .surfaceContainerHigh,
                                                            CircleShape
                                                        )
                                                        .border(
                                                            1.dp,
                                                            MaterialTheme
                                                                .colorScheme
                                                                .outlineVariant,
                                                            CircleShape
                                                        )
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription =
                                                            tr(
                                                                "Excluir preset"
                                                            ),
                                                        modifier =
                                                            Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (rowPresets.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                        }
                    }
                    SectionTitle("Tamanho personalizado")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        OutlinedTextField(
                            shape = RoundedCornerShape(16.dp),
                            colors = touchFieldColors(),
                            value = customW,
                            onValueChange = {
                                customW = it.filter { c -> c.isDigit() }
                                    .take(5)
                            },
                            label = { Text(tr("Largura"), fontSize = 12.sp) },
                            textStyle = LocalTextStyle.current
                                .copy(fontSize = 15.sp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            ),
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 56.dp)
                        )
                        HapticIconButton(
                            onClick = {
                                val tmp = customW
                                customW = customH
                                customH = tmp
                            },
                            modifier = Modifier.size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme
                                        .surfaceContainerHigh,
                                    CircleShape
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape
                                )
                        ) {
                            Icon(
                                Icons.Filled.SwapHoriz,
                                contentDescription =
                                    tr("Trocar largura e altura"),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        OutlinedTextField(
                            shape = RoundedCornerShape(16.dp),
                            colors = touchFieldColors(),
                            value = customH,
                            onValueChange = {
                                customH = it.filter { c -> c.isDigit() }
                                    .take(5)
                            },
                            label = { Text(tr("Altura"), fontSize = 12.sp) },
                            textStyle = LocalTextStyle.current
                                .copy(fontSize = 15.sp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            ),
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 56.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        OutlinedTextField(
                            shape = RoundedCornerShape(16.dp),
                            colors = touchFieldColors(),
                            value = presetName,
                            onValueChange = { presetName = it.take(32) },
                            label = {
                                Text(tr("Nome do preset"), fontSize = 12.sp)
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 52.dp)
                        )
                        HapticFilledTonalButton(
                            onClick = {
                                val w = customWInt.coerceIn(1, 8192)
                                val h = customHInt.coerceIn(1, 8192)
                                val name = presetName.trim()
                                    .replace("|", " ").replace(";", " ")
                                    .ifBlank { "$w × $h" }
                                persistCustomPresets(
                                    customPresets.filter { it.first != name } +
                                        Triple(name, w, h)
                                )
                                presetName = ""
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Icon(
                                Icons.Filled.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                tr("Salvar preset"), fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        OutlinedTextField(
                            shape = RoundedCornerShape(16.dp),
                            colors = touchFieldColors(),
                            value = newProjectName,
                            onValueChange = { newProjectName = it.take(48) },
                            label = {
                                Text(tr("Nome do projeto"), fontSize = 12.sp)
                            },
                            placeholder = { Text(tr("Sem título")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 52.dp)
                        )
                        listOf(72, 150, 300).forEach { dpi ->
                            SmallChip(
                                "$dpi DPI", newProjectDpi == dpi,
                                { newProjectDpi = dpi }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HapticButton(
                        onClick = {
                            val w = customWInt.coerceIn(1, 8192)
                            val h = customHInt.coerceIn(1, 8192)
                            showCreate = false
                            requestNew(w, h, whiteBackground)
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Icon(
                            Icons.Filled.Add, contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            tr("Criar") + " • " +
                                "${customWInt.coerceIn(1, 8192)} × " +
                                "${customHInt.coerceIn(1, 8192)}",
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val twoColumns = maxWidth > 680.dp
        Box(Modifier.fillMaxSize()) {
            val wallpaperTick = homeWallpaperTickState.intValue
            val wallpaper by produceState<android.graphics.Bitmap?>(
                null, wallpaperTick
            ) {
                value = withContext(Dispatchers.IO) {
                val file = java.io.File(
                    homeContext.filesDir, "home_wallpaper.jpg"
                )
                if (!file.isFile) {
                    null
                } else {
                    val bounds = android.graphics.BitmapFactory.Options()
                        .apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(
                        file.absolutePath, bounds
                    )
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= 1080 &&
                        bounds.outHeight / (sample * 2) >= 1080
                    ) sample *= 2
                    android.graphics.BitmapFactory.decodeFile(
                        file.absolutePath,
                        android.graphics.BitmapFactory.Options()
                            .apply { inSampleSize = sample }
                    )
                }
                }
            }
            wallpaper?.let { wallpaperBitmap ->
                Image(
                    bitmap = wallpaperBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier.fillMaxSize().background(
                        MaterialTheme.colorScheme.background.copy(
                            alpha = homeWallpaperDimState.floatValue
                        )
                    )
                )
            }
            Box(
                Modifier.fillMaxSize().statusBarsPadding()
                    .navigationBarsPadding().displayCutoutPadding()
            ) {
            Column(
                modifier = Modifier.align(Alignment.TopCenter)
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .elasticOverscroll().verticalScroll(homeScroll)
                    .padding(horizontal = 16.dp)
                    .padding(top = 14.dp, bottom = 104.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(
                                R.drawable.ic_launcher_foreground
                            ),
                            contentDescription = tr("Eikon"),
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        tr("Eikon"), fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    HapticFilledTonalIconButton(
                        onClick = { showProfile = true },
                        modifier = Modifier.size(40.dp)
                    ) {
                        val profilePhoto = remember(showProfile) {
                            val file = java.io.File(
                                homeContext.filesDir, "profile.jpg"
                            )
                            if (file.isFile) {
                                val bounds = android.graphics.BitmapFactory
                                    .Options().apply {
                                        inJustDecodeBounds = true
                                    }
                                android.graphics.BitmapFactory.decodeFile(
                                    file.absolutePath, bounds
                                )
                                var sample = 1
                                while (bounds.outWidth / (sample * 2) >= 96 &&
                                    bounds.outHeight / (sample * 2) >= 96
                                ) sample *= 2
                                android.graphics.BitmapFactory.decodeFile(
                                    file.absolutePath,
                                    android.graphics.BitmapFactory.Options()
                                        .apply { inSampleSize = sample }
                                )
                            } else null
                        }
                        if (profilePhoto != null) {
                            Image(
                                bitmap = profilePhoto.asImageBitmap(),
                                contentDescription = tr("Perfil e backup"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(40.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Icon(
                                Icons.Filled.AccountCircle,
                                contentDescription = tr("Perfil e backup"),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (twoColumns) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        CreateColumn(Modifier.weight(0.9f))
                        RecentsColumn(Modifier.weight(1.1f))
                    }
                } else {
                    CreateColumn(Modifier.fillMaxWidth())
                    RecentsColumn(Modifier.fillMaxWidth())
                }
            }

            // Home dock. Dragging a finger across it moves
            // the white selection pill with the finger (spring physics,
            // slight stretch while travelling); a direct tap also works.
            // Vibration fires whenever the highlighted item changes.
            // Action items (Criar/Fontes/Configurações/Sobre) open their
            // sheet/dialog and the pill springs back to Projetos, which
            // is what the home is showing. Labels are optional
            // (Configurações > Aparência > Rótulos da dock): without
            // them the dock gets shorter and narrower, icons centred.
            val dockHaptic = rememberHapticClick()
            var dockIndex by remember { mutableIntStateOf(0) }
            var dockDragging by remember { mutableStateOf(false) }
            var dockDragFraction by remember { mutableFloatStateOf(0f) }
            var dockLastDragIndex by remember { mutableIntStateOf(0) }
            fun activateDock(index: Int) {
                dockHaptic()
                dockIndex = index
                when (index) {
                    0 -> {
                        selectedFolder = null
                        homeScope.launch { homeScroll.animateScrollTo(0) }
                    }
                    1 -> {
                        createStep = 0
                        showCreate = true
                    }
                    2 -> showFonts = true
                    3 -> showSettings = true
                    else -> showAbout = true
                }
                if (index != 0) {
                    homeScope.launch {
                        delay(380)
                        if (!dockDragging) dockIndex = 0
                    }
                }
            }
            // Selected icon filled, unselected outline only.
            val dockItems = listOf(
                Triple(
                    Icons.Filled.PhotoLibrary,
                    androidx.compose.material.icons.Icons.Outlined.PhotoLibrary,
                    "Projetos"
                ),
                Triple(
                    Icons.Filled.Add,
                    androidx.compose.material.icons.Icons.Outlined.Add,
                    "Criar"
                ),
                Triple(
                    Icons.Filled.TextFields,
                    androidx.compose.material.icons.Icons.Outlined.TextFields,
                    "Fontes"
                ),
                Triple(
                    Icons.Filled.Settings,
                    androidx.compose.material.icons.Icons.Outlined.Settings,
                    "Configurações"
                ),
                Triple(
                    Icons.Filled.Info,
                    androidx.compose.material.icons.Icons.Outlined.Info,
                    "Sobre"
                )
            )
            val showDockLabels = dockLabelsState.value
            val dockHeight by androidx.compose.animation.core
                .animateDpAsState(
                    if (showDockLabels) 66.dp else 56.dp,
                    tween(animMs(240), easing = FastOutSlowInEasing),
                    label = "dockHeight"
                )
            val dockWidthFraction by androidx.compose.animation.core
                .animateFloatAsState(
                    if (showDockLabels) 1f else 0.86f,
                    tween(animMs(240), easing = FastOutSlowInEasing),
                    label = "dockWidth"
                )
            val pillFraction by androidx.compose.animation.core
                .animateFloatAsState(
                    if (dockDragging) dockDragFraction
                    else dockIndex.toFloat(),
                    if (animationsEnabledState.value) {
                        androidx.compose.animation.core.spring(
                            dampingRatio = 0.72f, stiffness = 340f
                        )
                    } else {
                        androidx.compose.animation.core.snap()
                    },
                    label = "dockPill"
                )
            val lightTheme =
                MaterialTheme.colorScheme.background.luminance() > 0.5f
            val dockColor = if (lightTheme) {
                Color.White
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
                    
            }
            val pillColor = if (lightTheme) {
                MaterialTheme.colorScheme.primary
            } else Color.White
            val dockIconColor = if (lightTheme) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            } else Color.White
            val dockSelectedColor = if (lightTheme) {
                MaterialTheme.colorScheme.onPrimary
            } else Color.Black
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 4.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = dockColor,
                    border = BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    ),
                    shadowElevation = 10.dp,
                    modifier = Modifier.widthIn(max = 560.dp)
                        .fillMaxWidth(dockWidthFraction)
                        .height(dockHeight)
                        
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val index = (offset.x / size.width *
                                    dockItems.size).toInt()
                                    .coerceIn(0, dockItems.lastIndex)
                                activateDock(index)
                            }
                        }
                        .pointerInput(Unit) {
                            fun updateDrag(x: Float) {
                                dockDragFraction =
                                    (x / size.width * dockItems.size - 0.5f)
                                        .coerceIn(
                                            0f, dockItems.lastIndex.toFloat()
                                        )
                                val index = dockDragFraction.roundToInt()
                                if (index != dockLastDragIndex) {
                                    dockLastDragIndex = index
                                    dockHaptic()
                                }
                            }
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dockDragging = true
                                    dockLastDragIndex = dockIndex
                                    updateDrag(offset.x)
                                },
                                onDragEnd = {
                                    dockDragging = false
                                    activateDock(
                                        dockDragFraction.roundToInt()
                                    )
                                },
                                onDragCancel = { dockDragging = false },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    updateDrag(change.position.x)
                                }
                            )
                        }
                ) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val itemWidth = maxWidth / dockItems.size
                        val pillTarget = if (dockDragging) {
                            dockDragFraction
                        } else dockIndex.toFloat()
                        val stretch = 1f + min(
                            0.32f, abs(pillTarget - pillFraction) * 0.16f
                        )
                        val pillWidth = minOf(
                            (itemWidth - 12.dp) * stretch,
                            maxWidth - 12.dp
                        )
                        val pillX = ((pillFraction + 0.5f) *
                            itemWidth.value - pillWidth.value / 2f)
                            .coerceIn(
                                6f,
                                maxWidth.value - pillWidth.value - 6f
                            ).dp
                        Box(
                            Modifier.offset(x = pillX)
                                .align(Alignment.CenterStart)
                                .size(
                                    width = pillWidth,
                                    height = dockHeight - 12.dp
                                )
                                .clip(RoundedCornerShape(99.dp))
                                .background(pillColor)
                        )
                        val highlighted = pillFraction.roundToInt()
                            .coerceIn(0, dockItems.lastIndex)
                        Row(Modifier.fillMaxSize()) {
                            dockItems.forEachIndexed { index, (filledIcon, outlineIcon, label) ->
                                val selected = index == highlighted
                                val tint by animateColorAsState(
                                    if (selected) dockSelectedColor
                                    else dockIconColor,
                                    tween(
                                        animMs(180),
                                        easing = FastOutSlowInEasing
                                    ),
                                    label = "dockTint"
                                )
                                Box(
                                    Modifier.weight(1f).fillMaxHeight(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment =
                                            Alignment.CenterHorizontally,
                                        verticalArrangement =
                                            Arrangement.Center
                                    ) {
                                        Box {
                                            Icon(
                                                if (selected) filledIcon
                                                else outlineIcon,
                                                contentDescription =
                                                    tr(label),
                                                modifier = Modifier.size(
                                                    if (showDockLabels) {
                                                        22.dp
                                                    } else 24.dp
                                                ),
                                                tint = tint
                                            )
                                            if (index == 0 &&
                                                localProjects.isNotEmpty()
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (lightTheme) {
                                                        MaterialTheme
                                                            .colorScheme
                                                            .primary
                                                    } else Color.White,
                                                    border = BorderStroke(
                                                        1.5.dp,
                                                        if (lightTheme) {
                                                            Color.White
                                                        } else Color.Black
                                                    ),
                                                    modifier = Modifier
                                                        .align(
                                                            Alignment.TopEnd
                                                        )
                                                        .offset(
                                                            x = 7.dp,
                                                            y = (-4).dp
                                                        )
                                                ) {
                                                    Text(
                                                        "${localProjects.size}",
                                                        fontSize = 8.5.sp,
                                                        fontWeight =
                                                            FontWeight.Bold,
                                                        color =
                                                            if (lightTheme) {
                                                                MaterialTheme
                                                                    .colorScheme
                                                                    .onPrimary
                                                            } else Color.Black,
                                                        modifier = Modifier
                                                            .padding(
                                                                horizontal =
                                                                    4.dp
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                        if (showDockLabels) {
                                            val labelText = tr(label)
                                            Text(
                                                labelText,
                                                fontSize = when {
                                                    labelText.length > 12 ->
                                                        8.5.sp
                                                    labelText.length > 10 ->
                                                        9.5.sp
                                                    else -> 10.5.sp
                                                },
                                                lineHeight = 12.sp,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                                color = tint,
                                                modifier = Modifier
                                                    .padding(
                                                        top = 2.dp,
                                                        start = 2.dp,
                                                        end = 2.dp
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showSettings) {
        SettingsScreen(
            editor = editor,
            autoHidePanels = homeAutoHide,
            onToggleAutoHide = {
                homeAutoHide = !homeAutoHide
                homeContext.getSharedPreferences(
                    "eikon_settings",
                    android.content.Context.MODE_PRIVATE
                ).edit().putBoolean("auto_hide_panels", homeAutoHide)
                    .apply()
            },
            onTips = { showSettings = false; showHomeTips = true },
            onDismiss = { showSettings = false }
        )
    }
    if (showProfile) {
        ProfileDialog(
            editor = editor,
            onDismiss = { showProfile = false },
            toast = { }
        )
    }
    if (showHomeTips) {
        TipsDialog(onDismiss = { showHomeTips = false })
    }
    if (showAbout) {
        AboutDialog(
            onDismiss = { showAbout = false },
            onTips = { showAbout = false; showHomeTips = true }
        )
    }
    deleteTarget?.let { project ->
        TouchSheet(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr("Excluir projeto?")) },
            text = {
                Text(
                    tr("\"${project.name}\" será excluído permanentemente.")
                )
            },
            confirmButton = {
                HapticButton(onClick = {
                    onDeleteProject(project.dirName)
                    deleteTarget = null
                }) { Text(tr("Excluir")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { deleteTarget = null }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
    confirmNew?.let { (w, h, white) ->
        TouchSheet(
            onDismissRequest = { confirmNew = null },
            title = { Text(tr("Novo documento?")) },
            text = {
                Text(
                    tr(
                        "O documento atual sai da tela. O rascunho " +
                            "automático continua salvo."
                    )
                )
            },
            confirmButton = {
                HapticButton(onClick = {
                    confirmNew = null
                    onNew(w, h, white, newProjectName.trim(), newProjectDpi)
                }) { Text(tr("Criar novo")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { confirmNew = null }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
}

@Composable
private fun TipsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    var dontShow by remember { mutableStateOf(true) }
    val tips = listOf(
        Triple(
            Icons.Filled.GridView, "Mapa da tela",
            "Em cima: projeto, desfazer e menu. À esquerda: ferramentas e cor. " +
                "Embaixo: Ajustes, Filtros, Histórico e zoom. O botão redondo " +
                "no canto inferior direito abre as Camadas. O projeto salva sozinho."
        ),
        Triple(
            Icons.Filled.TouchApp, "Toque longo nas ferramentas",
            "Ícones com pontinho no canto guardam ferramentas parecidas. " +
                "Toque longo abre a lista com nomes: seleção, pincel, preencher e mover."
        ),
        Triple(
            Icons.Filled.CropSquare, "Formas e texto têm ícone próprio",
            "O quadrado cria formas: retângulo, elipse, triângulo, estrela e mais. " +
                "Tt é texto e a caneta desenha curvas. A borracha é o ícone de apagar."
        ),
        Triple(
            Icons.Filled.Pinch, "Dois dedos navegam",
            "Pinça dá zoom, arrastar com dois dedos move a vista e girar os dedos " +
                "gira a tela. Um dedo usa a ferramenta escolhida."
        ),
        Triple(
            Icons.Filled.OpenWith, "Toque na camada para transformar",
            "Com Mover ou Transformar, tocar no conteúdo seleciona a camada e mostra " +
                "as alças. Toque longo com outras ferramentas também seleciona."
        ),
        Triple(
            Icons.Filled.Layers, "Painéis são docks",
            "Camadas, ajustes, filtros e histórico abrem como caixinhas flutuantes " +
                "na barra de baixo. Arraste para reordenar camadas e feche no X."
        ),
        Triple(
            Icons.Filled.Keyboard, "Atalhos de teclado",
            "Com teclado: Ctrl+Z desfaz, Ctrl+Shift+Z refaz, Ctrl+S salva, Ctrl+J duplica a camada, Ctrl+A seleciona tudo, Ctrl+D limpa a seleção e [ ] mudam o pincel."
        )
    )
    fun finish() {
        if (dontShow) {
            context.getSharedPreferences(
                "eikon_settings", android.content.Context.MODE_PRIVATE
            ).edit().putBoolean("onboarding_seen", true).apply()
        }
        onDismiss()
    }
    TouchSheet(
        onDismissRequest = { finish() },
        title = { Text(tr("Dicas rápidas"), fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                val (icon, title, body) = tips[page]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon, contentDescription = null, modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Text(tr(title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    tr(body), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    tips.indices.forEach { i ->
                        Box(
                            Modifier.padding(horizontal = 3.dp).size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == page) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.hapticClickable { dontShow = !dontShow }
                ) {
                    HapticCheckbox(checked = dontShow, onCheckedChange = { dontShow = it })
                    Text(tr("Não mostrar de novo"), fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            if (page < tips.lastIndex) {
                HapticButton(onClick = { page++ }) { Text(tr("Próxima")) }
            } else {
                HapticButton(onClick = { finish() }) { Text(tr("Começar")) }
            }
        },
        dismissButton = {
            Row {
                if (page > 0) {
                    HapticTextButton(onClick = { page-- }) { Text(tr("Voltar")) }
                }
                HapticTextButton(onClick = { finish() }) { Text(tr("Pular")) }
            }
        }
    )
}


@Composable
private fun DockAnimated(visible: Boolean, wide: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(animMs(200))) +
            scaleIn(tween(animMs(240), easing = FastOutSlowInEasing), initialScale = 0.96f) +
            if (wide) {
                slideInHorizontally(tween(animMs(240), easing = FastOutSlowInEasing)) { it / 3 }
            } else {
                slideInVertically(tween(animMs(240), easing = FastOutSlowInEasing)) { it / 3 }
            },
        exit = fadeOut(tween(animMs(160))) +
            scaleOut(tween(animMs(200), easing = FastOutSlowInEasing), targetScale = 0.97f) +
            if (wide) {
                slideOutHorizontally(tween(animMs(200), easing = FastOutSlowInEasing)) { it / 3 }
            } else {
                slideOutVertically(tween(animMs(200), easing = FastOutSlowInEasing)) { it / 3 }
            }
    ) { content() }
}

@Composable
private fun AnimatedPanelBox(
    visible: Boolean,
    fromTop: Boolean,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(animMs(200))) +
            slideInVertically(tween(animMs(240), easing = FastOutSlowInEasing)) {
                if (fromTop) -it else it
            },
        exit = fadeOut(tween(animMs(140))) +
            slideOutVertically(tween(animMs(200), easing = FastOutSlowInEasing)) {
                if (fromTop) -it else it
            }
    ) { content() }
}

@Composable
private fun EditorScreen(
    editor: EditorState,
    toast: (String) -> Unit,
    onHome: () -> Unit,
    onOpenPhoto: () -> Unit,
    onAddPhotoLayer: () -> Unit,
    onReplaceSmartPhoto: () -> Unit,
    onImportPsd: () -> Unit
) {
    var panel by rememberSaveable { mutableStateOf(Panel.NONE) }
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    var referenceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var referenceVisible by remember { mutableStateOf(false) }
    val referenceContext = LocalContext.current
    val referenceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val bounds = android.graphics.BitmapFactory.Options()
                    .apply { inJustDecodeBounds = true }
                referenceContext.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) {
                    sample *= 2
                }
                val opts = android.graphics.BitmapFactory.Options()
                    .apply { inSampleSize = sample }
                referenceContext.contentResolver.openInputStream(uri)?.use { input ->
                    referenceBitmap =
                        android.graphics.BitmapFactory.decodeStream(input, null, opts)
                    referenceVisible = referenceBitmap != null
                }
            } catch (_: Exception) { toast("Não foi possível abrir a referência") }
        }
    }
    var lastPanel by remember { mutableStateOf(Panel.LAYERS) }
    LaunchedEffect(panel) { if (panel != Panel.NONE) lastPanel = panel }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showColorDialog by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showRenameProject by remember { mutableStateOf(false) }
    var barsHidden by rememberSaveable { mutableStateOf(false) }
    var showOpenProject by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    val tipsContext = LocalContext.current
    var showTips by remember {
        mutableStateOf(
            !tipsContext.getSharedPreferences(
                "eikon_settings", android.content.Context.MODE_PRIVATE
            ).getBoolean("onboarding_seen", false)
        )
    }
    var editingTextIndex by remember { mutableStateOf<Int?>(null) }
    var editingTextLayerId by remember { mutableStateOf<Int?>(null) }
    var resizeMode by remember { mutableStateOf<ResizeMode?>(null) }
    var showGridGuides by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val settingsContext = LocalContext.current
    LaunchedEffect(
        editor.rememberBrushSettings, editor.brushSize, editor.brushOpacity,
        editor.brushHardness, editor.brushFlow, editor.brushSpacing,
        editor.brushSmoothing, editor.brushTexture, editor.brushFadeStart,
        editor.brushFadeEnd, editor.brushTaper, editor.brushPressureCurve,
        editor.brushPressureSim
    ) {
        val prefs = settingsContext.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
        prefs.edit()
            .putBoolean("remember_brush", editor.rememberBrushSettings)
            .apply()
        if (editor.rememberBrushSettings) {
            delay(400)
            prefs.edit()
                .putFloat("brush_size", editor.brushSize)
                .putFloat("brush_opacity", editor.brushOpacity)
                .putFloat("brush_hardness", editor.brushHardness)
                .putFloat("brush_flow", editor.brushFlow)
                .putFloat("brush_spacing", editor.brushSpacing)
                .putFloat("brush_smoothing", editor.brushSmoothing)
                .putFloat("brush_texture", editor.brushTexture)
                .putFloat("brush_fade_start", editor.brushFadeStart)
                .putFloat("brush_fade_end", editor.brushFadeEnd)
                .putFloat("brush_taper", editor.brushTaper)
                .putFloat("brush_curve", editor.brushPressureCurve)
                .putBoolean("brush_pressure_sim", editor.brushPressureSim)
                .apply()
        }
    }
    LaunchedEffect(editor.showTouchIndicator) {
        settingsContext.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        ).edit().putBoolean("touch_indicator", editor.showTouchIndicator).apply()
    }
    var renameIndex by remember { mutableStateOf<Int?>(null) }
    var selectionEllipse by remember { mutableStateOf(false) }
    var cropAspect by remember { mutableStateOf<Float?>(null) }
    var cropAspectLabel by remember { mutableStateOf("Livre") }
    var cropStart by remember { mutableStateOf<Offset?>(null) }
    var cropEnd by remember { mutableStateOf<Offset?>(null) }
    var straighten by remember { mutableFloatStateOf(0f) }
    val transform = remember { TransformState() }
    var fullscreen by remember { mutableStateOf(false) }
    var confirmClearLayer by remember { mutableStateOf(false) }
    var dockOffsetY by remember { mutableFloatStateOf(0f) }
    val uiTouchPoints = remember { mutableStateListOf<TouchMark>() }
    var uiTouchTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(uiTouchPoints.isNotEmpty()) {
        while (uiTouchPoints.isNotEmpty()) {
            delay(16)
            val now = System.currentTimeMillis()
            uiTouchPoints.removeAll {
                it.releasedAt != 0L && now - it.releasedAt > 320
            }
            uiTouchTick++
        }
    }
    var dockCollapsed by rememberSaveable { mutableStateOf(false) }
    var panelInteraction by remember { mutableLongStateOf(0L) }
    var autoHidePanels by remember {
        mutableStateOf(
            tipsContext.getSharedPreferences(
                "eikon_settings", android.content.Context.MODE_PRIVATE
            ).getBoolean("auto_hide_panels", false)
        )
    }
    LaunchedEffect(autoHidePanels, panel, editor.tool, editor.tick, dockCollapsed, panelInteraction) {
        if (autoHidePanels && panel != Panel.NONE && !dockCollapsed) {
            delay(8000)
            dockCollapsed = true
        }
    }
    BackHandler(
        enabled = editor.polygonPoints.isNotEmpty() || editor.hasSelection ||
            panel != Panel.NONE || fullscreen
    ) {
        when {
            editor.polygonPoints.isNotEmpty() -> editor.polygonPoints.clear()
            panel != Panel.NONE -> panel = Panel.NONE
            fullscreen -> fullscreen = false
            editor.hasSelection -> editor.clearSelection()
        }
    }

    fun startTextEditing(pos: Offset?) {
        val picked = pos?.let {
            editor.pickLayerAt(it.x.roundToInt(), it.y.roundToInt())
        }
        if (picked != null && editor.layers.getOrNull(picked)?.textInfo != null) {
            editor.activeIndex = picked
            editor.paintOnMask = false
            editingTextIndex = picked
            editingTextLayerId = editor.layers.getOrNull(picked)?.id
            return
        }
        if (pos == null && editor.active?.textInfo != null) {
            editingTextIndex = editor.activeIndex
            editingTextLayerId = editor.active?.id
            return
        }
        val info = TextInfo(
            text = tr("Texto"), sizePx = 72f, bold = false, italic = false,
            color = editor.colorFg,
            x = pos?.x ?: (editor.docW / 2f), y = pos?.y ?: (editor.docH / 2f)
        )
        editor.addTextLayer(tr("Texto"), 72f, false, false, info)
        editingTextIndex = editor.activeIndex
        editingTextLayerId = editor.active?.id
    }


    val mouseDensity = androidx.compose.ui.platform.LocalDensity.current.density
    val mouseScreenWidthDp = LocalConfiguration.current.screenWidthDp
    fun mouseCursor(): Offset = Offset(editor.mouseX, editor.mouseY)
    fun mouseMove(screenDelta: Offset) {
        val screenWpx = max(1f, mouseScreenWidthDp * mouseDensity)
        val factor = editor.docW / screenWpx / max(0.2f, editor.zoom) * 1.35f
        val dx = screenDelta.x * factor
        val dy = screenDelta.y * factor
        editor.mouseX = (editor.mouseX + dx).coerceIn(0f, editor.docW.toFloat())
        editor.mouseY = (editor.mouseY + dy).coerceIn(0f, editor.docH.toFloat())
        if (editor.mouseLeftDown || editor.mouseRightDown) {
            val cursor = mouseCursor()
            val last = editor.mousePoints.lastOrNull()
            if (last == null ||
                hypot(cursor.x - last.first, cursor.y - last.second) >=
                max(1f, editor.brushSize * 0.08f)
            ) {
                editor.mousePoints.add(cursor.x to cursor.y)
            }
            editor.mouseDragCurrent = cursor.x to cursor.y
            when (editor.tool) {
                Tool.MOVER, Tool.TRANSFORMAR -> if (editor.mouseLeftDown) {
                    transform.offsetX += dx
                    transform.offsetY += dy
                }
                Tool.NAVEGAR -> if (editor.mouseLeftDown) {
                    editor.panX += screenDelta.x
                    editor.panY += screenDelta.y
                }
                Tool.CORTAR -> if (editor.mouseLeftDown) {
                    cropEnd = cursor
                }
                else -> Unit
            }
        }
    }
    fun mouseLeftDown() {
        if (editor.mouseX == 0f && editor.mouseY == 0f) {
            editor.mouseX = editor.docW / 2f
            editor.mouseY = editor.docH / 2f
        }
        editor.mouseLeftDown = true
        val cursor = mouseCursor()
        editor.mousePoints.clear()
        editor.mousePoints.add(cursor.x to cursor.y)
        editor.mouseDragStart = cursor.x to cursor.y
        editor.mouseDragCurrent = cursor.x to cursor.y
        when (editor.tool) {
            Tool.PREENCHER -> editor.floodFill(
                cursor.x.roundToInt().coerceIn(0, max(0, editor.docW - 1)),
                cursor.y.roundToInt().coerceIn(0, max(0, editor.docH - 1))
            )
            Tool.VARINHA -> editor.magicWand(
                cursor.x.roundToInt().coerceIn(0, max(0, editor.docW - 1)),
                cursor.y.roundToInt().coerceIn(0, max(0, editor.docH - 1))
            )
            Tool.CONTA_GOTAS -> {
                editor.pickColor(
                    cursor.x.roundToInt().coerceIn(0, max(0, editor.docW - 1)),
                    cursor.y.roundToInt().coerceIn(0, max(0, editor.docH - 1))
                )
                toast("Cor capturada")
            }
            Tool.TEXTO -> startTextEditing(cursor)
            Tool.CLONE -> if (editor.settingCloneSource ||
                editor.cloneSource == null
            ) {
                editor.cloneSource = cursor.x to cursor.y
                editor.settingCloneSource = false
                toast("Origem do clone definida")
            }
            Tool.POLIGONO -> {
                val first = editor.polygonPoints.firstOrNull()
                if (first != null && editor.polygonPoints.size >= 3 &&
                    hypot(cursor.x - first.first, cursor.y - first.second) <
                    max(18f, editor.docW * 0.03f)
                ) {
                    editor.setSelectionPolygon(editor.polygonPoints.toList())
                    editor.polygonPoints.clear()
                } else {
                    editor.polygonPoints.add(cursor.x to cursor.y)
                }
            }
            Tool.CANETA -> {
                val nearFirst = editor.penAnchors.firstOrNull()?.let {
                    hypot(cursor.x - it.x, cursor.y - it.y) <
                        max(18f, editor.docW * 0.03f)
                } == true
                if (nearFirst && editor.penAnchors.size >= 3) {
                    editor.penClosed = true
                } else {
                    editor.penAnchors.add(PenAnchor(cursor.x, cursor.y))
                }
                editor.refresh()
            }
            Tool.CORTAR -> {
                cropStart = cursor
                cropEnd = cursor
            }
            else -> Unit
        }
    }
    fun mouseLeftUp() {
        if (!editor.mouseLeftDown) return
        editor.mouseLeftDown = false
        val start = editor.mouseDragStart
        val current = editor.mouseDragCurrent
        val pts = editor.mousePoints.toList()
        when (editor.tool) {
            Tool.PINCEL -> if (pts.isNotEmpty()) editor.commitStroke(pts, false)
            Tool.BORRACHA -> if (pts.isNotEmpty()) editor.commitStroke(pts, true)
            Tool.BORRAO -> if (pts.isNotEmpty()) editor.commitSmudge(pts)
            Tool.CORRECAO -> if (pts.isNotEmpty()) editor.commitHealing(pts)
            Tool.DEFORMAR -> if (pts.size >= 2) editor.commitLiquify(pts)
            Tool.CLONE -> if (editor.cloneSource != null &&
                pts.size > 1
            ) editor.commitClone(pts)
            Tool.FORMA -> if (start != null && current != null &&
                hypot(current.first - start.first, current.second - start.second) > 2f
            ) editor.commitShape(start, current)
            Tool.GRADIENTE -> if (start != null && current != null &&
                hypot(current.first - start.first, current.second - start.second) > 2f
            ) editor.commitGradient(start, current)
            Tool.SELECAO -> if (start != null && current != null &&
                abs(current.first - start.first) > 2f &&
                abs(current.second - start.second) > 2f
            ) editor.setSelectionRect(
                min(start.first, current.first),
                min(start.second, current.second),
                max(start.first, current.first),
                max(start.second, current.second),
                selectionEllipse
            )
            Tool.LACO -> if (pts.size >= 3) editor.setSelectionPolygon(pts)
            Tool.MOVER -> {
                val dx = transform.offsetX
                val dy = transform.offsetY
                if (dx != 0f || dy != 0f) {
                    transform.reset()
                    editor.moveActiveLayer(dx, dy)
                }
            }
            else -> Unit
        }
        editor.mousePoints.clear()
        editor.mouseDragStart = null
        editor.mouseDragCurrent = null
    }
    fun mouseRightDown() {
        editor.mouseRightDown = true
        val cursor = mouseCursor()
        editor.mousePoints.clear()
        editor.mousePoints.add(cursor.x to cursor.y)
        when (editor.tool) {
            Tool.POLIGONO -> if (editor.polygonPoints.size >= 3) {
                editor.setSelectionPolygon(editor.polygonPoints.toList())
                editor.polygonPoints.clear()
            }
            Tool.CANETA -> if (editor.penAnchors.isNotEmpty()) {
                editor.penAnchors.removeAt(editor.penAnchors.lastIndex)
                editor.refresh()
            }
            Tool.PINCEL, Tool.BORRACHA, Tool.CLONE, Tool.BORRAO,
            Tool.CORRECAO, Tool.DEFORMAR -> Unit
            else -> {
                val picked = editor.pickLayerAt(
                    cursor.x.roundToInt(), cursor.y.roundToInt()
                )
                if (picked != null) {
                    transform.reset()
                    editor.activeIndex = picked
                    editor.paintOnMask = false
                    editor.refresh()
                    toast("Camada: " + editor.layers[picked].name)
                }
            }
        }
    }
    fun mouseRightUp() {
        if (!editor.mouseRightDown) return
        editor.mouseRightDown = false
        val pts = editor.mousePoints.toList()
        if (editor.tool in listOf(
                Tool.PINCEL, Tool.BORRACHA, Tool.CLONE, Tool.BORRAO,
                Tool.CORRECAO, Tool.DEFORMAR
            ) && pts.isNotEmpty()
        ) {
            editor.commitStroke(pts, true)
        }
        editor.mousePoints.clear()
    }

    LaunchedEffect(editor.tool) { previewBitmap = null }
    LaunchedEffect(panel) {
        if (panel != Panel.NONE) toolsOpen = false
    }
    LaunchedEffect(toolsOpen) {
        if (toolsOpen) panel = Panel.NONE
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .displayCutoutPadding()
            .pointerInput(editor.showTouchIndicator) {
                if (!editor.showTouchIndicator) {
                    uiTouchPoints.clear()
                    return@pointerInput
                }
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        updateTouchMarks(
                            uiTouchPoints, event.changes,
                            System.currentTimeMillis()
                        )
                    }
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    event.isCtrlPressed && event.key == Key.Z && event.isShiftPressed -> {
                        transform.reset(); editor.redo(); true
                    }
                    event.isCtrlPressed && event.key == Key.Z -> {
                        transform.reset(); editor.undo(); true
                    }
                    event.isCtrlPressed && event.key == Key.Y -> {
                        transform.reset(); editor.redo(); true
                    }
                    event.isCtrlPressed && event.key == Key.S -> {
                        editor.isDirty = true; editor.refresh()
                        toast("Salvando automaticamente"); true
                    }
                    event.isCtrlPressed && event.key == Key.D -> {
                        editor.clearSelection(); true
                    }
                    event.isCtrlPressed && event.key == Key.A &&
                        editingTextIndex == null -> {
                        editor.selectAll(); true
                    }
                    event.isCtrlPressed && event.key == Key.J -> {
                        if (editor.activeIndex in editor.layers.indices) {
                            editor.duplicateLayer(editor.activeIndex)
                        }
                        true
                    }
                    event.key == Key.LeftBracket && editingTextIndex == null -> {
                        editor.brushSize = (editor.brushSize * 0.85f).coerceAtLeast(1f)
                        true
                    }
                    event.key == Key.RightBracket && editingTextIndex == null -> {
                        editor.brushSize = (editor.brushSize * 1.18f).coerceAtMost(800f)
                        true
                    }
                    else -> false
                }
            }
            .focusable()
    ) {
    val compact = true
    val boxMaxWidth = maxWidth
    val boxMaxHeight = maxHeight
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CanvasArea(
                transform = transform,
                editor = editor,
                previewBitmap = previewBitmap,
                selectionEllipse = selectionEllipse,
                cropAspect = cropAspect,
                cropStart = cropStart,
                cropEnd = cropEnd,
                onCropSelected = { s, e ->
                    cropStart = s
                    cropEnd = e
                },
                onTextTap = { pos -> startTextEditing(pos) },
                onReplaceSmartPhoto = onReplaceSmartPhoto,
                toast = toast,
                editingTextIndex = editingTextIndex,
                modifier = Modifier.fillMaxSize()
                    
            )
            if (!fullscreen && !barsHidden) {
                FloatingChrome(
                    editor = editor, toast = toast,
                    onHistory = { panel = Panel.HISTORY; dockCollapsed = false },
                    onFullscreen = { fullscreen = true },
                    onHome = onHome,
                    onHideBars = { barsHidden = true },
                    onRenameProject = { showRenameProject = true },
                    onOpenProject = { showOpenProject = true },
                    onOpenPhoto = onOpenPhoto,
                    onImportPsd = onImportPsd,
                    onExport = { showExport = true },
                    onResize = { resizeMode = it },
                    onAbout = { showAbout = true },
                    onClearLayer = { confirmClearLayer = true },
                    onGridGuides = { showGridGuides = true },
                    onTips = { showTips = true },
                    onSettings = { showSettings = true },
                    autoHidePanels = autoHidePanels,
                    onToggleAutoHide = {
                        autoHidePanels = !autoHidePanels
                        tipsContext.getSharedPreferences(
                            "eikon_settings", android.content.Context.MODE_PRIVATE
                        ).edit().putBoolean("auto_hide_panels", autoHidePanels).apply()
                    },
                    referenceVisible = referenceVisible,
                    onReference = {
                        if (referenceBitmap == null) referenceLauncher.launch("image/*")
                        else referenceVisible = !referenceVisible
                    },
                    onPickReference = { referenceLauncher.launch("image/*") },
                    onUndo = { transform.reset(); editor.undo() },
                    onRedo = { transform.reset(); editor.redo() }
                )
                if (referenceVisible && referenceBitmap != null) {
                    ReferenceWindow(
                        bitmap = referenceBitmap!!,
                        onClose = { referenceVisible = false },
                        modifier = Modifier.align(Alignment.TopEnd)
                            .padding(top = 58.dp, end = 10.dp)
                    )
                }
                ToolStrip(
                    editor = editor, compact = compact,
                    expanded = toolsOpen,
                    onExpandedChange = { toolsOpen = it },
                    onOpenColors = { showColorDialog = true },
                    modifier = Modifier.align(Alignment.BottomStart)
                        .padding(bottom = 54.dp)
                )
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = 54.dp, start = 8.dp, end = 8.dp)
                ) {
                    AnimatedVisibility(
                        visible = panel == Panel.NONE && editingTextIndex == null &&
                            !toolsOpen &&
                            (editor.tool == Tool.TRANSFORMAR ||
                            !(editor.tool in listOf(Tool.MOVER, Tool.NAVEGAR))),
                        enter = fadeIn(tween(animMs(200))) + slideInVertically(tween(animMs(260), easing = FastOutSlowInEasing)) { it / 3 },
                        exit = fadeOut(tween(animMs(140))) + slideOutVertically(tween(animMs(200), easing = FastOutSlowInEasing)) { it / 3 }
                    ) {
        ToolOptionsBar(
            compact = compact,
            editor = editor,
            toast = toast,
            selectionEllipse = selectionEllipse,
            onSelectionEllipse = { selectionEllipse = it },
            cropAspectLabel = cropAspectLabel,
            onCropAspect = { label, ratio ->
                cropAspectLabel = label
                cropAspect = ratio
            },
            straighten = straighten,
            onStraighten = { straighten = it },
            hasCropRect = cropStart != null && cropEnd != null,
            onApplyCrop = {
                val s = cropStart
                val e = cropEnd
                if (s != null && e != null) {
                    val rect = Rect(
                        min(s.x, e.x).roundToInt().coerceIn(0, editor.docW - 1),
                        min(s.y, e.y).roundToInt().coerceIn(0, editor.docH - 1),
                        max(s.x, e.x).roundToInt().coerceIn(1, editor.docW),
                        max(s.y, e.y).roundToInt().coerceIn(1, editor.docH)
                    )
                    if (rect.width() > 0 && rect.height() > 0) editor.crop(rect)
                }
                if (straighten != 0f) editor.straighten(straighten)
                cropStart = null
                cropEnd = null
                straighten = 0f
                editor.zoom = 1f
                editor.panX = 0f
                editor.panY = 0f
            },
            onCancelCrop = {
                cropStart = null
                cropEnd = null
                straighten = 0f
            },
            transform = transform,
            onApplyTransform = {
                if (editor.active?.locked == true) {
                    toast("Camada bloqueada")
                } else {
                    editor.applyGeneralTransform(
                        transform.scaleX / 100f, transform.scaleY / 100f,
                        transform.rotation, transform.offsetX, transform.offsetY,
                        transform.perspX, transform.perspY,
                        transform.warpX, transform.warpY, transform.curve
                    )
                    transform.reset()
                    editor.tool = Tool.NAVEGAR
                    toast("Transformação aplicada")
                }
            },
            onCancelTransform = {
                transform.reset()
                editor.tool = Tool.NAVEGAR
            },
            onTextAction = { startTextEditing(null) }
        )
                    }
                }
            }

        if (editor.mouseEnabled && !fullscreen && editingTextIndex == null) {
            MousePad(
                editor = editor,
                onMove = { mouseMove(it) },
                onLeftDown = { mouseLeftDown() },
                onLeftUp = { mouseLeftUp() },
                onRightDown = { mouseRightDown() },
                onRightUp = { mouseRightUp() },
                onClose = {
                    editor.mouseEnabled = false
                    referenceContext.getSharedPreferences(
                        "eikon_settings", android.content.Context.MODE_PRIVATE
                    ).edit().putBoolean("fake_mouse", false).apply()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
                    .padding(end = 8.dp)
            )
        }

        Box(Modifier.align(Alignment.TopCenter)) {
        AnimatedPanelBox(visible = barsHidden && !fullscreen, fromTop = true) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(
                    alpha = 1f
                ),
                shadowElevation = 3.dp,
                border = BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.padding(top = 4.dp)
                    
                    .hapticClickable { barsHidden = false }
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.ExpandMore,
                        contentDescription = tr("Mostrar barras"),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Barras"), fontSize = 11.sp)
                }
            }
        }
        }
        if (fullscreen) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(
                    alpha = 1f
                ),
                border = BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                    
            ) {
                HapticIconButton(onClick = { fullscreen = false }) {
                    Icon(
                        Icons.Filled.FullscreenExit,
                        contentDescription = tr("Sair da tela cheia")
                    )
                }
            }
        }

        editingTextLayerId?.let { layerId ->
            val idx = editor.layers.indexOfFirst { it.id == layerId }
            val editingLayer = editor.layers.getOrNull(idx)
            if (editingLayer?.textInfo == null) {
                LaunchedEffect(layerId, editor.tick) {
                    editingTextIndex = null
                    editingTextLayerId = null
                }
            } else {
                key(editingLayer.id) {
                TextEditBar(
                    editor = editor, index = idx, toast = toast,
                    onDone = {
                        editingTextIndex = null
                        editingTextLayerId = null
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .padding(bottom = 64.dp)
                        .widthIn(max = 640.dp)
                        .heightIn(
                            max = if (boxMaxWidth > boxMaxHeight) {
                                (boxMaxHeight - 130.dp).coerceAtLeast(140.dp)
                            } else {
                                (LocalConfiguration.current.screenHeightDp *
                                    0.62f).dp
                            }
                        )
                        .imePadding()
                )
                }
            }
        }

        Box(Modifier.align(Alignment.BottomCenter).zIndex(20f)) {
        AnimatedPanelBox(visible = !fullscreen && !barsHidden, fromTop = false) {
            Box {
                BottomBar(
                    editor = editor,
                    panel = panel,
                    compact = compact,
                    toolsOpen = toolsOpen,
                    onTools = { toolsOpen = !toolsOpen },
                    onBrushes = { if (editor.tool != Tool.BORRACHA) editor.tool = Tool.PINCEL; panel = if (panel == Panel.BRUSHES) Panel.NONE else Panel.BRUSHES; dockCollapsed = false },
                    onColors = { showColorDialog = true },
                    onHome = onHome,
                    onPanel = { if (panel == it && !dockCollapsed) panel = Panel.NONE else { panel = it; dockCollapsed = false } }
                )
            }
        }
        }
        Box(Modifier.fillMaxSize()) {
        val wideDock = LocalConfiguration.current.screenWidthDp > 680
        val dockPanel = if (panel != Panel.NONE) panel else lastPanel
        val filtersStrip = dockPanel == Panel.FILTERS && !wideDock
        val panelTopReserve = if (wideDock) 54.dp else 8.dp
        val panelBottomReserve = 62.dp
        val panelBudget = (boxMaxHeight - panelTopReserve - panelBottomReserve)
            .coerceAtLeast(180.dp)
        val panelMaxHeight = when {
            wideDock -> panelBudget
            filtersStrip -> minOf(panelBudget, boxMaxHeight * 0.62f)
            else -> minOf(panelBudget, boxMaxHeight * 0.80f)
        }
        Box(
            modifier = Modifier.align(
                when {
                    wideDock -> Alignment.TopEnd
                    filtersStrip -> Alignment.BottomCenter
                    else -> Alignment.BottomEnd
                }
            ).padding(
                top = panelTopReserve,
                bottom = panelBottomReserve,
                start = if (filtersStrip) 8.dp else 0.dp,
                end = if (filtersStrip) 8.dp else 0.dp
            )
        ) {
        DockAnimated(visible = panel != Panel.NONE && !fullscreen, wide = wideDock) {
            val displayPanel = if (panel != Panel.NONE) panel else lastPanel
            if (dockCollapsed) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(
                        alpha = 1f
                    ),
                    shadowElevation = 8.dp,
                    border = BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.padding(10.dp).size(52.dp)
                        
                        .hapticCombinedClickable(
                            onClick = { dockCollapsed = false },
                            onLongClick = { panel = Panel.NONE }
                        )
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            when (displayPanel) {
                                Panel.LAYERS -> Icons.Filled.Layers
                                Panel.ADJUST -> Icons.Filled.Tune
                                Panel.FILTERS -> Icons.Filled.AutoFixHigh
                                Panel.HISTORY -> Icons.Filled.History
                                Panel.EFFECTS -> Icons.Filled.Style
                                Panel.BRUSHES -> Icons.Filled.Brush
                                Panel.NONE -> Icons.Filled.Close
                            },
                            contentDescription = tr("Expandir painel (toque longo fecha)"),
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            Icons.Filled.ChevronLeft,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                                .align(Alignment.CenterStart)
                                .padding(start = 2.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else Column {
                val panelColor = (if (MaterialTheme.colorScheme.background
                        .luminance() > 0.5f
                ) MaterialTheme.colorScheme.surface
                else Color(0xFF141414)).copy(alpha = 1f)
                val panelWidthDp = when {
                    wideDock -> if (displayPanel == Panel.LAYERS) 308 else 300
                    filtersStrip -> LocalConfiguration.current.screenWidthDp - 16
                    displayPanel == Panel.LAYERS -> minOf(
                        324, LocalConfiguration.current.screenWidthDp - 36
                    )
                    else -> minOf(
                        300, LocalConfiguration.current.screenWidthDp - 84
                    )
                }
                val originIndex = when (displayPanel) {
                    Panel.BRUSHES -> 1
                    Panel.FILTERS, Panel.ADJUST -> 3
                    Panel.LAYERS, Panel.EFFECTS, Panel.HISTORY -> 4
                    Panel.NONE -> 4
                }
                val screenWidthDp = LocalConfiguration.current.screenWidthDp
                val itemCenterDp = screenWidthDp * (originIndex + 0.5f) / 6f
                val panelLeftDp = if (filtersStrip) 8f
                    else screenWidthDp - 8f - panelWidthDp
                val tipStartDp = (itemCenterDp - panelLeftDp - 9f)
                    .coerceIn(18f, max(18f, panelWidthDp - 36f))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = panelColor,
                shadowElevation = 14.dp,
                border = BorderStroke(
                    1.dp,
MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .zIndex(10f)
                    .pointerInput(panel) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.any { it.pressed }) {
                                    panelInteraction = System.nanoTime()
                                }
                            }
                        }
                    }
                    .padding(
                        start = 8.dp,
                        end = 8.dp, top = 6.dp, bottom = 6.dp
                    )
                    .imePadding()
                    
                    .then(
                        if (wideDock) Modifier.width(
                            if (displayPanel == Panel.LAYERS) 308.dp else 300.dp
                        )
                            .heightIn(max = panelMaxHeight)
                        else if (filtersStrip) Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .heightIn(max = panelMaxHeight)
                        else Modifier
                            .width(
                                if (displayPanel == Panel.LAYERS) {
                                    minOf(
                                        324,
                                        LocalConfiguration.current
                                            .screenWidthDp - 36
                                    ).dp
                                } else {
                                    minOf(
                                        300,
                                        LocalConfiguration.current
                                            .screenWidthDp - 84
                                    ).dp
                                }
                            )
                            .heightIn(max = panelMaxHeight)
                    )
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(36.dp)
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            when (displayPanel) {
                                Panel.LAYERS -> Icons.Filled.Layers
                                Panel.ADJUST -> Icons.Filled.Tune
                                Panel.FILTERS -> Icons.Filled.AutoFixHigh
                                Panel.HISTORY -> Icons.Filled.History
                                Panel.EFFECTS -> Icons.Filled.Style
                                Panel.BRUSHES -> Icons.Filled.Brush
                                Panel.NONE -> Icons.Filled.Close
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when (displayPanel) {
                                Panel.LAYERS -> tr("Camadas")
                                Panel.ADJUST -> tr("Ajustes")
                                Panel.FILTERS -> tr("Filtros")
                                Panel.HISTORY -> tr("Histórico")
                                Panel.EFFECTS -> tr("Efeitos")
                                Panel.BRUSHES -> tr("Pincéis")
                                Panel.NONE -> ""
                            },
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        HapticIconButton(
                            onClick = { dockCollapsed = !dockCollapsed },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = tr("Recolher painel para um ícone"),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        HapticIconButton(
                            onClick = {
                                panel = Panel.NONE
                                dockOffsetY = 0f
                                dockCollapsed = false
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Close, contentDescription = tr("Fechar painel"),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Column(
                        Modifier.heightIn(
                            max = (panelMaxHeight - 48.dp).coerceAtLeast(120.dp)
                        ).then(
                            if (wideDock && displayPanel != Panel.LAYERS) {
                                Modifier.elasticOverscroll().verticalScroll(rememberScrollState())
                            } else Modifier
                        )
                    ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    AnimatedContent(
                        targetState = displayPanel,
                        transitionSpec = {
                            (fadeIn(tween(animMs(200))) +
                                slideInHorizontally(tween(animMs(260), easing = FastOutSlowInEasing)) { it / 6 } +
                                scaleIn(tween(animMs(260), easing = FastOutSlowInEasing), initialScale = 0.98f))
                                .togetherWith(
                                    fadeOut(tween(animMs(140))) +
                                        slideOutHorizontally(tween(animMs(200), easing = FastOutSlowInEasing)) { -it / 8 }
                                )
                        },
                        label = "dockPanel"
                    ) { animatedPanel ->
                    when (animatedPanel) {
                        Panel.LAYERS -> LayersPanel(
                            editor = editor,
                            toast = toast,
                            availableHeight = (panelMaxHeight - 48.dp)
                                .coerceAtLeast(120.dp),
                            onAddPhotoLayer = onAddPhotoLayer,
                            onRename = { renameIndex = it },
                            onOpenEffects = { panel = Panel.EFFECTS; dockCollapsed = false }
                        )
                        Panel.ADJUST -> AdjustPanel(
                            editor = editor,
                            setPreview = { previewBitmap = it },
                            onClose = { panel = Panel.NONE }
                        )
                        Panel.FILTERS -> FiltersPanel(
                            editor = editor,
                            setPreview = { previewBitmap = it },
                            onClose = { panel = Panel.NONE }
                        )
                        Panel.HISTORY -> HistoryPanel(editor = editor)
                        Panel.EFFECTS -> EffectsPanel(editor = editor, onClose = { panel = Panel.NONE })
                        Panel.BRUSHES -> BrushLibraryPanel(editor = editor, onClose = { panel = Panel.NONE })
                        Panel.NONE -> Unit
                    }
                    }
                    }
                }
            }
            if (!wideDock) {
                Box(
                    Modifier.width(panelWidthDp.dp).height(10.dp)
                        .padding(start = 8.dp)
                ) {
                    BalloonTip(
                        panelColor,
                        Modifier.align(Alignment.TopStart)
                            .padding(start = tipStartDp.dp)
                    )
                }
            }
            }
        }
        }
        }

        if (!fullscreen && barsHidden && panel == Panel.NONE) {
          Box(Modifier.fillMaxSize()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(
                    alpha = 1f
                ),
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 64.dp).size(52.dp)
                    
                    .hapticClickable { panel = Panel.LAYERS; dockCollapsed = false }
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Layers, contentDescription = tr("Camadas"),
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    if (editor.layers.size > 1) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                        ) {
                            Text(
                                "${editor.layers.size}", fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
          }
        }
        }
        }
        if (editor.showTouchIndicator && uiTouchPoints.isNotEmpty()) {
            val tick = uiTouchTick
            Canvas(Modifier.fillMaxSize()) {
                val accent = Color(editor.colorFg)
                val now = System.currentTimeMillis()
                uiTouchPoints.forEach { mark ->
                    val fade = if (mark.releasedAt == 0L) 1f else {
                        1f - ((now - mark.releasedAt).toFloat() / 320f)
                            .coerceIn(0f, 1f)
                    }
                    val pressAge = (now - mark.pressedAt).coerceAtLeast(0L)
                    drawTouchIndicator(
                        mark.point, accent, alpha = fade,
                        scale = if (mark.releasedAt == 0L) {
                            1f + 0.28f *
                                (1f - (pressAge / 180f).coerceIn(0f, 1f))
                        } else 1f + (1f - fade) * 0.55f,
                        rotationDeg = (pressAge / 14f) % 360f,
                        trail = mark.trail
                    )
                }
            }
        }
    }

    if (confirmClearLayer) {
        TouchSheet(
            onDismissRequest = { confirmClearLayer = false },
            title = { Text(tr("Limpar camada?")) },
            text = { Text(tr("O conteúdo da camada ativa será apagado. Dá para desfazer.")) },
            confirmButton = {
                HapticButton(onClick = {
                    editor.clearActiveLayer()
                    confirmClearLayer = false
                }) { Text(tr("Limpar")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { confirmClearLayer = false }) { Text(tr("Cancelar")) }
            }
        )
    }

    if (showColorDialog) {
        ColorDialog(editor = editor, onDismiss = { showColorDialog = false })
    }
    if (showExport) {
        ExportDialog(editor = editor, toast = toast, onDismiss = { showExport = false })
    }
    if (showRenameProject) {
        var renameText by remember { mutableStateOf(editor.projectName) }
        TouchSheet(
            onDismissRequest = { showRenameProject = false },
            title = { Text(tr("Renomear projeto"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text(tr("Nome do projeto")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("O projeto salva automaticamente."),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                HapticButton(onClick = {
                    editor.projectName = renameText.trim().ifBlank { "Sem título" }
                    editor.isDirty = true
                    editor.refresh()
                    showRenameProject = false
                }) { Text(tr("Renomear")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { showRenameProject = false }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
    if (showOpenProject) {
        OpenProjectDialog(
            editor = editor, toast = toast,
            onDismiss = { showOpenProject = false }
        )
    }
    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
    if (showTips) {
        TipsDialog(onDismiss = { showTips = false })
    }
    if (showGridGuides) {
        GridGuidesDialog(editor = editor, onDismiss = { showGridGuides = false })
    }
    if (showSettings) {
        SettingsScreen(
            editor = editor,
            autoHidePanels = autoHidePanels,
            onToggleAutoHide = {
                autoHidePanels = !autoHidePanels
                tipsContext.getSharedPreferences(
                    "eikon_settings", android.content.Context.MODE_PRIVATE
                ).edit().putBoolean("auto_hide_panels", autoHidePanels).apply()
            },
            onTips = { showSettings = false; showTips = true },
            onDismiss = { showSettings = false }
        )
    }
    resizeMode?.let { mode ->
        ResizeDialog(editor = editor, mode = mode, onDismiss = { resizeMode = null })
    }
    renameIndex?.let { index ->
        RenameLayerDialog(
            editor = editor, index = index,
            onDismiss = { renameIndex = null }
        )
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        Modifier.fillMaxHeight().width(1.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}



private val appLanguages = listOf(
    "system" to "Padrão do sistema",
    "pt-BR" to "Português (Brasil)",
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "it" to "Italiano",
    "ja" to "日本語",
    "ko" to "한국어",
    "zh-CN" to "简体中文",
    "zh-TW" to "繁體中文",
    "ru" to "Русский",
    "ar" to "العربية",
    "hi" to "हिन्दी",
    "nl" to "Nederlands",
    "pl" to "Polski",
    "tr" to "Türkçe",
    "id" to "Bahasa Indonesia",
    "vi" to "Tiếng Việt",
    "th" to "ไทย",
    "uk" to "Українська",
    "sv" to "Svenska",
    "da" to "Dansk",
    "no" to "Norsk",
    "fi" to "Suomi",
    "cs" to "Čeština",
    "ro" to "Română",
    "hu" to "Magyar",
    "el" to "Ελληνικά",
    "he" to "עברית",
    "fa" to "فارسی",
    "ur" to "اردو",
    "bn" to "বাংলা",
    "ta" to "தமிழ்",
    "te" to "తెలుగు",
    "mr" to "मराठी",
    "fil" to "Filipino",
    "ms" to "Bahasa Melayu",
    "sw" to "Kiswahili"
)

private fun appLanguageLabel(context: android.content.Context): String {
    val lang = context.getSharedPreferences(
        "eikon_settings", android.content.Context.MODE_PRIVATE
    ).getString("app_language", "system") ?: "system"
    return appLanguages.firstOrNull { it.first == lang }?.second ?: lang
}

@Composable
private fun LanguagePickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = remember {
        context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        ).getString("app_language", "system") ?: "system"
    }
    TouchSheet(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.language), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).elasticOverscroll().verticalScroll(rememberScrollState())
            ) {
                appLanguages.forEach { (code, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (code == current) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                }
                            )
                            .hapticClickable {
                                context.getSharedPreferences(
                                    "eikon_settings",
                                    android.content.Context.MODE_PRIVATE
                                ).edit().putString("app_language", code).apply()
                                (context as? android.app.Activity)?.recreate()
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            label, fontSize = 14.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (code == current) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = tr("Selecionado"),
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            HapticTextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}


@Composable
private fun UiFontPickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var imported by remember { mutableStateOf(loadImportedFonts(context)) }
    val current = uiFontState.value

    fun select(key: String) {
        uiFontState.value = key
        context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        ).edit().putString("ui_font", key).apply()
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val (names, _) = withLoading {
                    withContext(Dispatchers.IO) {
                        importFonts(context, listOf(uri))
                    }
                }
                imported = loadImportedFonts(context)
                val alreadyImported = queryDisplayName(context, uri)
                    ?.substringBeforeLast('.')
                    ?.let { base ->
                        imported.firstOrNull { it.equals(base, true) }
                    }
                if (names.isNotEmpty()) {
                    select("imported:" + names.first())
                } else if (alreadyImported != null) {
                    select("imported:$alreadyImported")
                } else {
                    Toast.makeText(
                        context,
                        tr(
                            "Não foi possível importar essa fonte. " +
                                "Use um arquivo .ttf ou .otf válido."
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    @Composable
    fun fontRow(key: String, label: String, deletableName: String?) {
        val selected = key == current
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    }
                )
                .hapticClickable { select(key) }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Aa", fontSize = 22.sp, maxLines = 1,
                fontFamily = uiFontFamily(key),
                modifier = Modifier.width(44.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    label, fontSize = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "Eikon 123", fontSize = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = uiFontFamily(key),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = tr("Selecionado"),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            if (deletableName != null) {
                HapticIconButton(
                    onClick = {
                        deleteImportedFont(context, deletableName)
                        imported = loadImportedFonts(context)
                        if (current == "imported:$deletableName") {
                            select("inter")
                        }
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = tr("Excluir fonte"),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    TouchSheet(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tr("Fonte da interface"), fontSize = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp)
                    .elasticOverscroll().verticalScroll(rememberScrollState())
            ) {
                fontRow("inter", "Inter", null)
                fontRow("system", tr("Sistema"), null)
                fontRow("serif", tr("Serifada"), null)
                fontRow("mono", tr("Monoespaçada"), null)
                if (imported.isNotEmpty()) {
                    Text(
                        tr("Importadas"), fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            start = 12.dp, top = 10.dp, bottom = 2.dp
                        )
                    )
                    imported.forEach { name ->
                        fontRow("imported:$name", name, name)
                    }
                }
                Spacer(Modifier.height(10.dp))
                HapticOutlinedButton(
                    onClick = {
                        importLauncher.launch(
                            arrayOf(
                                "font/ttf", "font/otf",
                                "application/x-font-ttf",
                                "application/x-font-otf",
                                "application/octet-stream"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        Icons.Filled.Add, contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr("Importar fonte (.ttf ou .otf)"),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    tr(
                        "Fontes importadas também ficam disponíveis " +
                            "na ferramenta de texto."
                    ),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Fechar")) }
        }
    )
}

@Composable
private fun SettingsNavRow(
    label: String, description: String = "", onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 54.dp)
            .hapticClickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr(label), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2)
            if (description.isNotBlank()) {
                Text(
                    tr(description), fontSize = 11.5.sp, maxLines = 3,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 2.dp),
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            Icons.Filled.ChevronRight, contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    )
    }
}

@Composable
private fun SettingsToggle(
    label: String,
    description: String = "",
    checked: Boolean,
    showDivider: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 54.dp)
            .hapticClickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr(label), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2)
            if (description.isNotBlank()) {
                Text(
                    tr(description), fontSize = 11.5.sp, maxLines = 3,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 2.dp),
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        HapticSwitch(checked = checked, onCheckedChange = { onChange(it) })
    }
    if (showDivider) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
        )
    }
    }
}

@Composable
private fun SettingsScreen(
    editor: EditorState,
    autoHidePanels: Boolean,
    onToggleAutoHide: () -> Unit,
    onTips: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
    }
    var category by remember { mutableStateOf<String?>(null) }
    val settingsCategories = listOf(
        Triple("aparencia", "Aparência", Icons.Filled.Contrast),
        Triple("ferramentas", "Ferramentas e toque", Icons.Filled.Construction),
        Triple("canvas", "Canvas", Icons.Filled.CropSquare),
        Triple("arquivos", "Arquivos", Icons.Filled.Folder),
        Triple("atualizacoes", "Atualizações", Icons.Filled.SystemUpdate)
    )
    val settingsScope = rememberCoroutineScope()
    val wallpaperPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            settingsScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val target = java.io.File(
                            context.filesDir, "home_wallpaper.jpg"
                        )
                        val bytes = context.contentResolver
                            .openInputStream(uri)?.use { it.readBytes() }
                            ?: return@runCatching false
                        val bounds = android.graphics.BitmapFactory.Options()
                            .apply { inJustDecodeBounds = true }
                        android.graphics.BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.size, bounds
                        )
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                            false
                        } else {
                            var sample = 1
                            while (bounds.outWidth / (sample * 2) >= 1600 ||
                                bounds.outHeight / (sample * 2) >= 1600
                            ) sample *= 2
                            val decoded = android.graphics.BitmapFactory
                                .decodeByteArray(
                                    bytes, 0, bytes.size,
                                    android.graphics.BitmapFactory.Options()
                                        .apply { inSampleSize = sample }
                                ) ?: return@runCatching false
                            val rotation = runCatching {
                                val exif = android.media.ExifInterface(
                                    java.io.ByteArrayInputStream(bytes)
                                )
                                when (exif.getAttributeInt(
                                    android.media.ExifInterface
                                        .TAG_ORIENTATION,
                                    android.media.ExifInterface
                                        .ORIENTATION_NORMAL
                                )) {
                                    android.media.ExifInterface
                                        .ORIENTATION_ROTATE_90 -> 90f
                                    android.media.ExifInterface
                                        .ORIENTATION_ROTATE_180 -> 180f
                                    android.media.ExifInterface
                                        .ORIENTATION_ROTATE_270 -> 270f
                                    else -> 0f
                                }
                            }.getOrDefault(0f)
                            val bitmap = if (rotation == 0f) {
                                decoded
                            } else {
                                val matrix = android.graphics.Matrix()
                                    .apply { postRotate(rotation) }
                                android.graphics.Bitmap.createBitmap(
                                    decoded, 0, 0,
                                    decoded.width, decoded.height,
                                    matrix, true
                                )
                            }
                            target.outputStream().use { out ->
                                bitmap.compress(
                                    android.graphics.Bitmap
                                        .CompressFormat.JPEG,
                                    90, out
                                )
                            }
                            true
                        }
                    }.getOrDefault(false)
                }
                if (ok) homeWallpaperTickState.intValue++
            }
        }
    }
    BackHandler(enabled = category != null) { category = null }
    var showThemePicker by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }
    if (showThemePicker) {
        ThemePickerDialog(onDismiss = { showThemePicker = false })
    }
    if (showLanguagePicker) {
        LanguagePickerDialog(onDismiss = { showLanguagePicker = false })
    }
    if (showFontPicker) {
        UiFontPickerDialog(onDismiss = { showFontPicker = false })
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    TouchModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        ),
    ) {
            Column(
                Modifier.fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (category != null) {
                        HapticIconButton(
                            onClick = { category = null },
                            modifier = Modifier.size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme
                                        .surfaceContainerHigh,
                                    CircleShape
                                )
                        ) {
                            Icon(
                                Icons.Filled.ArrowBack,
                                contentDescription = tr("Voltar"),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    Box(
                        Modifier.size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                MaterialTheme.colorScheme.primaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            settingsCategories.firstOrNull {
                                it.first == category
                            }?.third ?: Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(21.dp),
                            tint = MaterialTheme.colorScheme
                                .onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        settingsCategories.firstOrNull {
                            it.first == category
                        }?.let { tr(it.second) }
                            ?: stringResource(R.string.settings),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    HapticIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(40.dp)
                            .background(
                                MaterialTheme.colorScheme
                                    .surfaceContainerHigh,
                                CircleShape
                            )
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = tr("Fechar configurações"),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(
                            max = (LocalConfiguration.current
                                .screenHeightDp * 0.66f).dp
                        )
                        .elasticOverscroll().verticalScroll(rememberScrollState())
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer
                            .copy(
                                alpha = 1f
                            ),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(
                            1.dp, MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = category,
                            transitionSpec = {
                                (fadeIn(
                                    tween(animMs(220))
                                ) + slideInVertically(
                                    tween(
                                        animMs(260),
                                        easing = FastOutSlowInEasing
                                    )
                                ) { it / 14 }) togetherWith
                                    fadeOut(tween(animMs(140)))
                            },
                            label = "settingsCategory"
                        ) { currentCategory ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            when (currentCategory) {
                                null -> {
                                    settingsCategories.forEachIndexed {
                                        index, (id, label, icon) ->
                                        Column(Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 58.dp)
                                                    .hapticClickable {
                                                        category = id
                                                    }
                                                    .padding(
                                                        horizontal = 16.dp,
                                                        vertical = 8.dp
                                                    ),
                                                verticalAlignment =
                                                    Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    Modifier.size(38.dp)
                                                        .clip(
                                                            RoundedCornerShape(
                                                                13.dp
                                                            )
                                                        )
                                                        .background(
                                                            MaterialTheme
                                                                .colorScheme
                                                                .surfaceContainerHigh
                                                        ),
                                                    contentAlignment =
                                                        Alignment.Center
                                                ) {
                                                    Icon(
                                                        icon,
                                                        contentDescription =
                                                            null,
                                                        modifier =
                                                            Modifier.size(
                                                                20.dp
                                                            ),
                                                        tint = MaterialTheme
                                                            .colorScheme
                                                            .onSurface
                                                    )
                                                }
                                                Spacer(Modifier.width(12.dp))
                                                Text(
                                                    tr(label),
                                                    fontSize = 15.sp,
                                                    fontWeight =
                                                        FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow.Ellipsis,
                                                    modifier =
                                                        Modifier.weight(1f)
                                                )
                                                Icon(
                                                    Icons.Filled.ChevronRight,
                                                    contentDescription = null,
                                                    modifier =
                                                        Modifier.size(20.dp),
                                                    tint = MaterialTheme
                                                        .colorScheme
                                                        .onSurfaceVariant
                                                )
                                            }
                                            if (index <
                                                settingsCategories.lastIndex
                                            ) {
                                                HorizontalDivider(
                                                    modifier = Modifier
                                                        .padding(
                                                            start = 66.dp,
                                                            end = 16.dp
                                                        ),
                                                    thickness = 0.5.dp,
                                                    color = MaterialTheme
                                                        .colorScheme
                                                        .outlineVariant
                                                        .copy(alpha = 0.6f)
                                                )
                                            }
                                        }
                                    }
                                }
                                "aparencia" -> {
                                    SettingsNavRow(
                                        tr("Tema") + ": " +
                                            tr(themeModeState.value.label)
                                    ) { showThemePicker = true }
                                    SettingsNavRow(
                                        tr("Idioma") + ": " +
                                            tr(appLanguageLabel(context))
                                    ) { showLanguagePicker = true }
                                    SettingsNavRow(
                                        tr("Fonte da interface") + ": " +
                                            uiFontLabel(uiFontState.value),
                                        "Troca a fonte de toda a interface"
                                    ) { showFontPicker = true }
                                    SettingsToggle(
                                        "Rótulos da dock",
                                        "Mostra os nomes embaixo dos ícones " +
                                            "da dock da tela inicial",
                                        dockLabelsState.value
                                    ) {
                                        dockLabelsState.value = it
                                        prefs.edit()
                                            .putBoolean("dock_labels", it)
                                            .apply()
                                    }
                                    SettingsToggle(
                                        "Ocultar barra de status",
                                        "Esconde a barra do sistema enquanto usa o app. Deslize da borda para mostrar por um momento.",
                                        hideStatusBarState.value
                                    ) {
                                        hideStatusBarState.value = it
                                        prefs.edit()
                                            .putBoolean("hide_status_bar", it)
                                            .apply()
                                    }
                                    SettingsNavRow(
                                        "Papel de parede da home",
                                        "Imagem de fundo da tela inicial"
                                    ) {
                                        wallpaperPicker.launch(
                                            androidx.activity.result
                                                .PickVisualMediaRequest(
                                                    ActivityResultContracts
                                                        .PickVisualMedia
                                                        .ImageOnly
                                                )
                                        )
                                    }
                                    val wallpaperTick =
                                        homeWallpaperTickState.intValue
                                    val wallpaperFile = java.io.File(
                                        context.filesDir,
                                        "home_wallpaper.jpg"
                                    )
                                    if (wallpaperTick >= 0 &&
                                        wallpaperFile.isFile
                                    ) {
                                        Column(
                                            Modifier.fillMaxWidth()
                                                .padding(
                                                    horizontal = 16.dp,
                                                    vertical = 10.dp
                                                )
                                        ) {
                                            CompactSlider(
                                                "Escurecimento",
                                                homeWallpaperDimState
                                                    .floatValue * 100f,
                                                0f..85f,
                                                "${(homeWallpaperDimState.floatValue * 100f).roundToInt()}%",
                                                { value ->
                                                    homeWallpaperDimState
                                                        .floatValue =
                                                        value / 100f
                                                    prefs.edit().putFloat(
                                                        "home_wallpaper_dim",
                                                        value / 100f
                                                    ).apply()
                                                },
                                                Modifier.fillMaxWidth(),
                                                labelWidth = 104.dp
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            HapticOutlinedButton(
                                                onClick = {
                                                    wallpaperFile.delete()
                                                    homeWallpaperTickState
                                                        .intValue++
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(42.dp),
                                                shape =
                                                    RoundedCornerShape(14.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = null,
                                                    modifier =
                                                        Modifier.size(17.dp)
                                                )
                                                Spacer(Modifier.width(7.dp))
                                                Text(
                                                    tr(
                                                        "Remover papel de parede"
                                                    ),
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                "ferramentas" -> {
                                    SettingsToggle(
                                        "Indicador de toque",
                                        "Lente onde o dedo toca: home, editor, painéis, configurações e perfil",
                                        editor.showTouchIndicator
                                    ) {
                                        editor.showTouchIndicator = it
                                        prefs.edit().putBoolean("touch_indicator", it)
                                            .apply()
                                    }
                                    SettingsToggle(
                                        "Mouse falso (touchpad)",
                                        "Cursor no canvas com touchpad e botões esquerdo/direito no editor",
                                        editor.mouseEnabled
                                    ) {
                                        editor.mouseEnabled = it
                                        if (it) {
                                            editor.mouseX = editor.docW / 2f
                                            editor.mouseY = editor.docH / 2f
                                        }
                                        prefs.edit().putBoolean("fake_mouse", it)
                                            .apply()
                                    }
                                    SettingsToggle(
                                        "Lembrar ajustes do pincel",
                                        "Tamanho, opacidade, dureza e pontas ao reabrir",
                                        editor.rememberBrushSettings
                                    ) {
                                        editor.rememberBrushSettings = it
                                        prefs.edit()
                                            .putBoolean("remember_brush", it)
                                            .apply()
                                    }
                                    SettingsToggle(
                                        "Selecionar camada ao tocar",
                                        checked = editor.autoSelectLayer
                                    ) {
                                        editor.autoSelectLayer = it
                                        prefs.edit().putBoolean("auto_select_layer", it)
                                            .apply()
                                    }
                                    SettingsToggle(
                                        "Controles de transformação",
                                        "Alças ao selecionar uma camada",
                                        editor.showTransformControls
                                    ) {
                                        editor.showTransformControls = it
                                        prefs.edit().putBoolean("transform_controls", it)
                                            .apply()
                                    }
                                    SettingsToggle(
                                        "Vibração ao tocar",
                                        checked = hapticsState.value
                                    ) {
                                        hapticsState.value = it
                                        prefs.edit().putBoolean("haptics_enabled", it)
                                            .apply()
                                        // Confirm turning it back on (the tap
                                        // itself happened while it was off).
                                        if (it) vibrateTouch(context, false)
                                    }
                                    SettingsToggle(
                                        "Recolher painéis sozinho",
                                        "Recolhe o painel após alguns segundos",
                                        autoHidePanels,
                                        showDivider = false
                                    ) { onToggleAutoHide() }
                                }
                                "canvas" -> {
                                    SettingsToggle(
                                        "Modo leve (desempenho)",
                                        "Prévia menor, caches reduzidos e sem animações. Para celulares com pouca memória.",
                                        PerfMode.lite
                                    ) { enabled ->
                                        PerfMode.lite = enabled
                                        val edit = prefs.edit()
                                            .putBoolean("lite_mode", enabled)
                                            .putBoolean("lite_mode_manual", true)
                                        if (enabled) {
                                            animationsEnabledState.value = false
                                            editor.lowQualityPreview = true
                                            edit.putBoolean("low_quality_preview", true)
                                        } else {
                                            animationsEnabledState.value =
                                                android.provider.Settings.Global.getFloat(
                                                    context.contentResolver,
                                                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                                                    1f
                                                ) > 0f
                                        }
                                        edit.apply()
                                        editor.clearMemoryCaches()
                                        editor.trimHistoryToPerfBudget()
                                        editor.refresh()
                                    }
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .padding(
                                                horizontal = 16.dp,
                                                vertical = 12.dp
                                            )
                                    ) {
                                        Text(
                                            tr("Histórico de desfazer"),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            tr("Passos guardados para desfazer e refazer. Documentos grandes podem guardar menos para não estourar a memória."),
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        ChipGrid(
                                            listOf(50, 100, 200).map { steps ->
                                                ChipSpec(
                                                    "$steps",
                                                    selected = PerfMode.undoHistorySteps == steps
                                                ) {
                                                    PerfMode.undoHistorySteps = steps
                                                    prefs.edit()
                                                        .putInt("undo_history_steps", steps)
                                                        .apply()
                                                    editor.trimHistoryToPerfBudget()
                                                }
                                            },
                                            columns = 3,
                                            chipHeight = 38.dp
                                        )
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                            .copy(alpha = 0.6f)
                                    )
                                    SettingsToggle(
                                        "Prévia leve do canvas",
                                        "Qualidade menor só na tela; exportar continua em qualidade máxima",
                                        editor.lowQualityPreview
                                    ) {
                                        editor.lowQualityPreview = it
                                        prefs.edit()
                                            .putBoolean("low_quality_preview", it)
                                            .apply()
                                        editor.refresh()
                                    }
                                    SettingsToggle(
                                        "Grade", checked = editor.showGrid
                                    ) {
                                        editor.showGrid = it
                                        prefs.edit().putBoolean("show_grid", it).apply()
                                    }
                                    SettingsToggle(
                                        "Réguas", checked = editor.showRulers
                                    ) {
                                        editor.showRulers = it
                                        prefs.edit().putBoolean("show_rulers", it).apply()
                                    }
                                    SettingsToggle(
                                        "Ajustar às guias",
                                        "Encaixa elementos nas guias e bordas",
                                        editor.snapEnabled,
                                        showDivider = false
                                    ) {
                                        editor.snapEnabled = it
                                        prefs.edit().putBoolean("snap_enabled", it)
                                            .apply()
                                    }
                                }
                                "arquivos" -> {
                                    SettingsToggle(
                                        "Rascunho automático",
                                        checked = autosaveState.value
                                    ) {
                                        autosaveState.value = it
                                        prefs.edit().putBoolean("autosave_draft", it)
                                            .apply()
                                    }
                                    var exportFormat by remember {
                                        mutableStateOf(
                                            prefs.getString("export_format", "png")
                                                ?: "png"
                                        )
                                    }
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .padding(
                                                horizontal = 16.dp,
                                                vertical = 12.dp
                                            )
                                    ) {
                                        Text(
                                            tr("Formato padrão de exportação"),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        ChipGrid(
                                            listOf("png", "jpg", "webp", "psd")
                                                .map { fmt ->
                                                    ChipSpec(
                                                        fmt.uppercase(),
                                                        selected = exportFormat == fmt
                                                    ) {
                                                        exportFormat = fmt
                                                        prefs.edit()
                                                            .putString("export_format", fmt)
                                                            .apply()
                                                    }
                                                },
                                            columns = 4,
                                            chipHeight = 38.dp,
                                            contentPadding = 4.dp
                                        )
                                    }
                                }
                                "atualizacoes" -> UpdatesContent()
                                else -> Unit
                            }
                        }
                        }
                    }
                }
            }
    }
}

@Composable
private fun ThemePickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val current = themeModeState.value
    fun previewScheme(mode: ThemeMode): ColorScheme = when (mode) {
        ThemeMode.SYSTEM -> if (systemDark) touchDarkScheme() else touchLightScheme()
        ThemeMode.LIGHT -> touchLightScheme()
        ThemeMode.DARK -> touchDarkScheme()
        ThemeMode.AMOLED -> touchAmoledScheme()
    }
    TouchSheet(
        onDismissRequest = onDismiss,
        title = { Text(tr("Tema"), fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val preview = previewScheme(mode)
                    val selected = mode == current
                    Surface(
                        color = preview.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) preview.primary else preview.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                            .hapticClickable {
                                themeModeState.value = mode
                                context.getSharedPreferences(
                                    "eikon_settings",
                                    android.content.Context.MODE_PRIVATE
                                ).edit().putString("theme_mode", mode.key).apply()
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .background(preview.background)
                                    .border(1.dp, preview.outlineVariant, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier.size(16.dp).clip(CircleShape)
                                        .background(preview.primary)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tr(mode.label), fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = preview.onSurface, maxLines = 2
                                )
                                val modeDescription = when (mode) {
                                    ThemeMode.SYSTEM ->
                                        "Segue o tema do aparelho"
                                    ThemeMode.AMOLED ->
                                        "Preto puro, economiza bateria em telas OLED"
                                    else -> ""
                                }
                                if (modeDescription.isNotBlank()) {
                                    Text(
                                        tr(modeDescription),
                                        fontSize = 12.sp,
                                        color = preview.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    preview.primary, preview.secondary,
                                    preview.tertiary
                                ).forEach { swatch ->
                                    Box(
                                        Modifier.size(13.dp).clip(CircleShape)
                                            .background(swatch)
                                            .border(1.dp, preview.outlineVariant, CircleShape)
                                    )
                                }
                            }
                            if (selected) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = tr("Tema atual"),
                                    modifier = Modifier.size(20.dp),
                                    tint = preview.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Fechar")) }
        }
    )
}

@Composable
private fun OverflowMenuContent(
    editor: EditorState,
    autoHidePanels: Boolean,
    onClose: () -> Unit,
    onOpenProject: () -> Unit,
    onOpenPhoto: () -> Unit,
    onImportPsd: () -> Unit,
    onExport: () -> Unit,
    onResize: (ResizeMode) -> Unit,
    onAbout: () -> Unit,
    onClearLayer: () -> Unit,
    onGridGuides: () -> Unit,
    onTips: () -> Unit,
    onSettings: () -> Unit,
    onToggleAutoHide: () -> Unit
) {
    val config = LocalConfiguration.current
    val landscape = false
    val maxMenuHeight = (config.screenHeightDp * if (landscape) 0.82f else 0.70f).dp
    val menuWidth = minOf(300, config.screenWidthDp - 24).dp
    var expanded by remember { mutableStateOf<String?>(null) }

    @Composable
    fun category(id: String, label: String, icon: ImageVector, content: @Composable () -> Unit) {
        val open = expanded == id
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (open) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer
                )
                .border(
                    1.dp,
                    if (open) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(14.dp)
                )
                .hapticClickable { expanded = if (open) null else id }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon, contentDescription = null, modifier = Modifier.size(20.dp),
                tint = if (open) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            Text(
                tr(label), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Filled.ExpandMore, contentDescription = if (open) tr("Recolher") else tr("Expandir"),
                modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(animMs(200))) + fadeIn(tween(animMs(200))),
            exit = shrinkVertically(tween(animMs(180))) + fadeOut(tween(animMs(140)))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 8.dp, top = 4.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) { content() }
        }
    }

    @Composable
    fun item(label: String, icon: ImageVector, action: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth().height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    1.dp, MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(12.dp)
                )
                .hapticClickable {
                    onClose()
                    action()
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon, contentDescription = null, modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            Text(
                tr(label), fontSize = 13.5.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
        }
    }

    @Composable
    fun toggle(label: String, icon: ImageVector, checked: Boolean, onChange: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth().height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    1.dp, MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(12.dp)
                )
                .hapticClickable { onChange() }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon, contentDescription = null, modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            Text(
                tr(label), fontSize = 13.5.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            HapticSwitch(
                checked = checked,
                onCheckedChange = null,
                modifier = Modifier.scale(0.78f)
            )
        }
    }

    Column(
        modifier = Modifier.width(menuWidth)
            .heightIn(max = maxMenuHeight)
            .elasticOverscroll().verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        category("arquivo", "Arquivo", Icons.Filled.FolderOpen) {
            item("Abrir projeto", Icons.Filled.FolderOpen, onOpenProject)
            item("Abrir foto", Icons.Filled.PhotoLibrary, onOpenPhoto)
            item("Importar PSD / SVG / ICO", Icons.Filled.Layers, onImportPsd)
            item("Exportar / compartilhar", Icons.Filled.Share, onExport)
            val menuContext = LocalContext.current
            item("Copiar imagem", Icons.Filled.ContentCopy) {
                val ok = copyImageToClipboard(menuContext, editor.composite())
                Toast.makeText(
                    menuContext,
                    tr(if (ok) "Imagem copiada" else "Não foi possível copiar"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        category("imagem", "Imagem", Icons.Filled.Image) {
            item("Girar 90° horário", Icons.Filled.RotateRight) { editor.rotateCanvas(true) }
            item("Girar 90° anti-horário", Icons.Filled.RotateLeft) { editor.rotateCanvas(false) }
            item("Virar horizontal", Icons.Filled.Flip) { editor.flipCanvas(true) }
            item("Virar vertical", Icons.Filled.SwapVert) { editor.flipCanvas(false) }
            item("Redimensionar imagem", Icons.Filled.Image) { onResize(ResizeMode.IMAGE) }
            item("Redimensionar tela", Icons.Filled.CropSquare) { onResize(ResizeMode.CANVAS) }
            item("Aparar bordas transparentes", Icons.Filled.Crop) {
                editor.trimTransparentBorders()
            }
            Row(
                Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("Fundo"), fontSize = 13.5.sp,
                    modifier = Modifier.weight(1f)
                )
                listOf<Pair<String, Int?>>(
                    "Fundo branco" to android.graphics.Color.WHITE,
                    "Fundo transparente" to null,
                    "Fundo preto" to android.graphics.Color.BLACK,
                    "Fundo na cor atual" to editor.colorFg
                ).forEach { (label, color) ->
                    Box(
                        Modifier.size(26.dp).clip(RoundedCornerShape(14.dp))
                            .background(
                                if (color != null) Color(color)
                                else Color(0xFFBDBDBD)
                            )
                            .border(
                                1.dp, MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(14.dp)
                            )
                            .hapticClickable {
                                editor.setBackgroundFill(color)
                                onClose()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (color == null) {
                            Icon(
                                Icons.Filled.Block, contentDescription = tr(label),
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Spacer(Modifier.width(5.dp))
                }
            }
        }
        category("camada", "Camada", Icons.Filled.Layers) {
            item("Carimbar visíveis", Icons.Filled.ContentCopy) { editor.stampVisible(tr("Camada do visível")) }
            item("Achatar imagem", Icons.Filled.LayersClear) { editor.flattenImage() }
            item("Preencher camada", Icons.Filled.FormatPaint) { editor.fillActiveLayer() }
            item("Limpar camada", Icons.Filled.Delete, onClearLayer)
        }
        category("ajuda", "Ajuda", Icons.Filled.Lightbulb) {
            item("Dicas de uso", Icons.Filled.Lightbulb, onTips)
        }
    }
}

@Composable
private fun FloatCircle(
    icon: ImageVector, label: String, enabled: Boolean = true,
    selected: Boolean = false, onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(animMs(120), easing = FastOutSlowInEasing),
        label = "floatPress"
    )
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface.copy(
            alpha = 1f
        ),
        shadowElevation = 4.dp,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.size(40.dp)
            .scale(pressScale)
            .clip(CircleShape).hapticCombinedClickable(
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            enabled = enabled,
            onClick = onClick,
            onLongClick = { (onLongClick ?: onClick)() }
        )
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                icon, contentDescription = tr(label), modifier = Modifier.size(20.dp),
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun BalloonMenu(
    expanded: Boolean, onDismiss: () -> Unit, width: Dp = 264.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        shadowElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.width(width + 16.dp)
            .heightIn(max = (minOf(LocalConfiguration.current.screenHeightDp * 0.78f, (LocalConfiguration.current.screenHeightDp - 120).toFloat()) + 16f).dp)
    ) {
        Box(Modifier.padding(8.dp)) {
            TouchIndicatorOverlay(
                enabled = TouchIndicatorState.enabled,
                accent = TouchIndicatorState.accent,
                fillSize = false
            ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
            ) {
                Column(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    content = content
                )
            }
            }
        }
    }
}

@Composable
private fun BalloonTitle(text: String) {
    Text(
        tr(text), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun BalloonGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(
            alpha = 1f
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                tr(title), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
            )
            content()
        }
    }
}

@Composable
private fun BalloonAction(
    label: String, icon: ImageVector, selected: Boolean = false,
    enabled: Boolean = true, onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(12.dp)
            )
            .hapticClickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, contentDescription = null, modifier = Modifier.size(18.dp),
            tint = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            tr(label), fontSize = 13.5.sp, modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        if (selected) {
            Icon(
                Icons.Filled.Check, contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun BalloonToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                1.dp, MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(12.dp)
            )
            .hapticClickable { onChange(!checked) }
            .padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            tr(label), fontSize = 13.5.sp, modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        HapticSwitch(
            checked = checked,
            onCheckedChange = { onChange(it) }
        )
    }
}

@Composable
private fun FloatingChrome(
    editor: EditorState, toast: (String) -> Unit,
    onHistory: () -> Unit, onFullscreen: () -> Unit, onHome: () -> Unit,
    onHideBars: () -> Unit, onRenameProject: () -> Unit,
    onOpenProject: () -> Unit, onOpenPhoto: () -> Unit,
    onImportPsd: () -> Unit, onExport: () -> Unit,
    onResize: (ResizeMode) -> Unit, onAbout: () -> Unit,
    onClearLayer: () -> Unit, onGridGuides: () -> Unit,
    onTips: () -> Unit, onSettings: () -> Unit,
    autoHidePanels: Boolean, onToggleAutoHide: () -> Unit,
    referenceVisible: Boolean, onReference: () -> Unit,
    onPickReference: () -> Unit,
    onUndo: () -> Unit = { editor.undo() },
    onRedo: () -> Unit = { editor.redo() }
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    fun toggle(id: String) { open = if (open == id) null else id }
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.TopStart).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FloatCircle(
                Icons.Filled.Undo, "Desfazer (toque longo: histórico)",
                enabled = editor.canUndo, onClick = { onUndo() },
                onLongClick = onHistory
            )
            FloatCircle(
                Icons.Filled.Redo, "Refazer",
                enabled = editor.canRedo, onClick = { onRedo() }
            )
        }
        Row(
            Modifier.align(Alignment.TopEnd).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                FloatCircle(
                    Icons.Filled.Tune, "Vista", selected = open == "vista"
                ) { toggle("vista") }
                BalloonMenu(open == "vista", { open = null }, 288.dp) {
                    BalloonTitle("Vista")
                    BalloonGroup("Referência") {
                        BalloonToggle("Janela de referência", referenceVisible) {
                            onReference()
                        }
                        BalloonAction(
                            "Trocar imagem de referência", Icons.Filled.Image
                        ) {
                            open = null; onPickReference()
                        }
                    }
                    BalloonGroup("Zoom") {
                        BalloonAction(
                            "Suavizar zoom", Icons.Filled.BlurOn,
                            selected = editor.zoomSmooth
                        ) {
                            editor.zoomSmooth = true; editor.refresh()
                        }
                        BalloonAction(
                            "Pixelizado", Icons.Filled.GridView,
                            selected = !editor.zoomSmooth
                        ) {
                            editor.zoomSmooth = false; editor.refresh()
                        }
                    }
                    BalloonGroup("Tela") {
                        BalloonAction("Ajustar à tela", Icons.Filled.FitScreen) {
                            editor.zoom = 1f; editor.panX = 0f; editor.panY = 0f
                            editor.canvasRotation = 0f
                        }
                        BalloonAction("Tela cheia", Icons.Filled.Fullscreen) {
                            open = null; onFullscreen()
                        }
                        BalloonAction("Esconder barras", Icons.Filled.ExpandLess) {
                            open = null; onHideBars()
                        }
                        BalloonAction("Tema, toque e painéis", Icons.Filled.Tune) {
                            open = null; onSettings()
                        }
                    }
                }
            }
            Box {
                FloatCircle(
                    Icons.Filled.SelectAll, "Seleção", selected = open == "sel"
                ) { toggle("sel") }
                BalloonMenu(open == "sel", { open = null }, 300.dp) {
                    BalloonTitle("Seleção")
                    BalloonGroup("Ferramenta") {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(Modifier.weight(1f)) {
                                SmallChipFill("Retângulo", editor.tool == Tool.SELECAO, {
                                    editor.tool = Tool.SELECAO; open = null
                                })
                            }
                            Box(Modifier.weight(1f)) {
                                SmallChipFill("Laço", editor.tool == Tool.LACO, {
                                    editor.tool = Tool.LACO; open = null
                                })
                            }
                            Box(Modifier.weight(1f)) {
                                SmallChipFill("Varinha", editor.tool == Tool.VARINHA, {
                                    editor.tool = Tool.VARINHA; open = null
                                })
                            }
                        }
                    }
                    BalloonGroup("Ações") {
                        SelectionActions(editor, toast, wrap = true)
                    }
                }
            }
            Box {
                FloatCircle(
                    Icons.Filled.Category, "Formas", selected = open == "forma"
                ) { toggle("forma") }
                BalloonMenu(open == "forma", { open = null }, 288.dp) {
                    BalloonTitle("Ferramenta de formas")
                    BalloonGroup("Ferramenta") {
                        val shapeKinds = listOf(
                            Triple(ShapeKind.LINHA, "Linha", Icons.Filled.HorizontalRule),
                            Triple(ShapeKind.RETANGULO, "Retângulo", Icons.Filled.CropSquare),
                            Triple(ShapeKind.ELIPSE, "Elipse", Icons.Filled.Circle),
                            Triple(
                                ShapeKind.TRIANGULO, "Triângulo",
                                Icons.Filled.ChangeHistory
                            ),
                            Triple(ShapeKind.ESTRELA, "Estrela", Icons.Filled.Star),
                            Triple(ShapeKind.HEXAGONO, "Hexágono", Icons.Filled.Hexagon)
                        )
                        shapeKinds.chunked(2).forEach { rowKinds ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowKinds.forEach { (kind, label, icon) ->
                                    Box(Modifier.weight(1f)) {
                                        SmallChipFill(
                                            label, editor.shapeKind == kind,
                                            {
                                                editor.shapeKind = kind
                                                editor.tool = Tool.FORMA
                                            }, true, icon
                                        )
                                    }
                                }
                            }
                        }
                    }
                    BalloonGroup("Ações") {
                        BalloonToggle("Preenchida", editor.shapeFilled) {
                            editor.shapeFilled = it
                        }
                        BalloonToggle("Manter proporção", editor.shapeLockAspect) {
                            editor.shapeLockAspect = it
                        }
                        BalloonToggle("A partir do centro", editor.shapeFromCenter) {
                            editor.shapeFromCenter = it
                        }
                    }
                }
            }
            Box {
                FloatCircle(
                    Icons.Filled.Straighten, "Régua e simetria",
                    selected = open == "regua"
                ) { toggle("regua") }
                BalloonMenu(open == "regua", { open = null }, 280.dp) {
                    BalloonTitle("Régua")
                    BalloonGroup("Guias") {
                        BalloonToggle("Réguas", editor.showRulers) {
                            editor.showRulers = it; editor.refresh()
                            context.getSharedPreferences(
                                "eikon_settings",
                                android.content.Context.MODE_PRIVATE
                            ).edit().putBoolean("show_rulers", it).apply()
                        }
                        BalloonToggle("Grade", editor.showGrid) {
                            editor.showGrid = it; editor.refresh()
                            context.getSharedPreferences(
                                "eikon_settings",
                                android.content.Context.MODE_PRIVATE
                            ).edit().putBoolean("show_grid", it).apply()
                        }
                        BalloonToggle("Ajuste", editor.snapEnabled) {
                            editor.snapEnabled = it; editor.refresh()
                            context.getSharedPreferences(
                                "eikon_settings",
                                android.content.Context.MODE_PRIVATE
                            ).edit().putBoolean("snap_enabled", it).apply()
                        }
                    }
                        BalloonGroup("Simetria do pincel") {
                        ChipGrid(
                            listOf(
                                0 to "Desligada", 1 to "Vertical",
                                2 to "Horizontal", 3 to "Quadrantes",
                                4 to "Radial"
                            ).map { (mode, label) ->
                                ChipSpec(
                                    label,
                                    selected = editor.brushSymmetry == mode
                                ) { editor.brushSymmetry = mode }
                            },
                            columns = 2
                        )
                        if (editor.brushSymmetry != 0) {
                            CompactSlider(
                                "Eixo X", editor.symmetryAxisX * 100f, 0f..100f,
                                "${(editor.symmetryAxisX * 100).roundToInt()}%",
                                { editor.symmetryAxisX = it / 100f },
                                Modifier.fillMaxWidth(), labelWidth = 52.dp
                            )
                            CompactSlider(
                                "Eixo Y", editor.symmetryAxisY * 100f, 0f..100f,
                                "${(editor.symmetryAxisY * 100).roundToInt()}%",
                                { editor.symmetryAxisY = it / 100f },
                                Modifier.fillMaxWidth(), labelWidth = 52.dp
                            )
                            if (editor.brushSymmetry == 4) {
                                CompactSlider(
                                    "Repetições", editor.symmetryRadialCount.toFloat(),
                                    2f..24f, "${editor.symmetryRadialCount}x",
                                    { editor.symmetryRadialCount = it.roundToInt() },
                                    Modifier.fillMaxWidth(), labelWidth = 76.dp
                                )
                            }
                            SmallChip("Centralizar eixo", false, {
                                editor.symmetryAxisX = 0.5f
                                editor.symmetryAxisY = 0.5f
                            })
                        }
                    }
                    BalloonAction("Guias, unidades e cores", Icons.Filled.Tune) {
                        open = null; onGridGuides()
                    }
                }
            }
            Box {
                FloatCircle(
                    Icons.Filled.MoreVert, "Menu do projeto",
                    selected = open == "menu"
                ) { toggle("menu") }
                EikonDropdownMenu(
                    expanded = open == "menu",
                    onDismissRequest = { open = null },
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(
                            tr(editor.projectName.ifBlank { "Sem título" }),
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.hapticClickable {
                                open = null; onRenameProject()
                            }.padding(vertical = 4.dp)
                        )
                        Text(
                            "${editor.docW}×${editor.docH}" +
                                if (editor.isDirty) tr(" • salvando…") else tr(" • salvo"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OverflowMenuContent(
                        editor = editor, autoHidePanels = autoHidePanels,
                        onClose = { open = null },
                        onOpenProject = onOpenProject, onOpenPhoto = onOpenPhoto,
                        onImportPsd = onImportPsd, onExport = onExport,
                        onResize = onResize, onAbout = onAbout,
                        onClearLayer = onClearLayer, onGridGuides = onGridGuides,
                        onTips = onTips, onSettings = onSettings,
                        onToggleAutoHide = onToggleAutoHide
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceWindow(
    bitmap: Bitmap, onClose: () -> Unit, modifier: Modifier = Modifier
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var alpha by remember { mutableFloatStateOf(1f) }
    var big by remember { mutableStateOf(false) }
    val dragHaptic = rememberHapticClick()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(
            alpha = 1f
        ),
        shadowElevation = 12.dp,
        modifier = modifier
            
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(if (big) 260.dp else 168.dp)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().height(34.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { dragHaptic() },
                            onDrag = { change, drag ->
                                change.consume()
                                offsetX += drag.x; offsetY += drag.y
                            }
                        )
                    }.padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("Referência"), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                )
                HapticIconButton(onClick = { big = !big }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (big) Icons.Filled.CloseFullscreen
                        else Icons.Filled.OpenInFull,
                        contentDescription = tr("Tamanho da referência"),
                        modifier = Modifier.size(16.dp)
                    )
                }
                HapticIconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Close, contentDescription = tr("Fechar referência"),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (!bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = tr("Imagem de referência"),
                    contentScale = ContentScale.Fit,
                    alpha = alpha,
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(max = if (big) 300.dp else 190.dp)
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
            CompactSlider(
                "Opacidade", alpha, 0.15f..1f,
                "${(alpha * 100).roundToInt()}%", { alpha = it },
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                labelWidth = 52.dp, valueWidth = 36.dp
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}


@Composable
private fun TopBar(
    editor: EditorState,
    compact: Boolean,
    onHistory: () -> Unit,
    onFullscreen: () -> Unit,
    onHome: () -> Unit,
    onHideBars: () -> Unit,
    onRenameProject: () -> Unit,
    onOpenProject: () -> Unit,
    onOpenPhoto: () -> Unit,
    onImportPsd: () -> Unit,
    onExport: () -> Unit,
    onResize: (ResizeMode) -> Unit,
    onAbout: () -> Unit,
    onClearLayer: () -> Unit,
    onGridGuides: () -> Unit,
    onTips: () -> Unit,
    onSettings: () -> Unit,
    autoHidePanels: Boolean,
    onToggleAutoHide: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(
            alpha = 1f
        ),
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 3.dp,
        border = BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(36.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr(editor.projectName.ifBlank { "Sem título" }),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                        .clip(RoundedCornerShape(14.dp))
                        .hapticClickable { onRenameProject() }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                )
                if (editor.isDirty) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(7.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "${editor.docW}×${editor.docH}",
                    fontSize = 11.sp, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                Modifier.size(36.dp).hapticCombinedClickable(
                    enabled = editor.canUndo,
                    onClick = { editor.undo() },
                    onLongClick = onHistory
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Undo, contentDescription = tr("Desfazer (toque longo: histórico)"),
                    modifier = Modifier.size(21.dp),
                    tint = if (editor.canUndo) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
            HapticIconButton(
                onClick = { editor.redo() },
                enabled = editor.canRedo,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Filled.Redo, contentDescription = tr("Refazer"), modifier = Modifier.size(21.dp))
            }
            HapticIconButton(onClick = onHideBars, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.ExpandLess, contentDescription = tr("Recolher barras"), modifier = Modifier.size(20.dp))
            }
            HapticIconButton(onClick = onFullscreen, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.Fullscreen, contentDescription = tr("Tela cheia"),
                    modifier = Modifier.size(21.dp)
                )
            }
            Box {
                HapticIconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.MoreVert, contentDescription = tr("Mais opções"),
                        modifier = Modifier.size(21.dp)
                    )
                }
                EikonDropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    OverflowMenuContent(
                        editor = editor,
                        autoHidePanels = autoHidePanels,
                        onClose = { menuOpen = false },
                        onOpenProject = onOpenProject,
                        onOpenPhoto = onOpenPhoto,
                        onImportPsd = onImportPsd,
                        onExport = onExport,
                        onResize = onResize,
                        onAbout = onAbout,
                        onClearLayer = onClearLayer,
                        onGridGuides = onGridGuides,
                        onTips = onTips,
                        onSettings = onSettings,
                        onToggleAutoHide = onToggleAutoHide
                    )
                }
            }
        }
    }
}

@Composable
private fun BalloonTip(color: Color, modifier: Modifier = Modifier) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.size(width = 18.dp, height = 10.dp)) {
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width / 2f, size.height)
            close()
        }
        drawPath(path, color)
        drawLine(outline, Offset(0f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 1.dp.toPx())
        drawLine(outline, Offset(size.width, 0f), Offset(size.width / 2f, size.height), strokeWidth = 1.dp.toPx())
    }
}

@Composable
private fun ToolStrip(
    editor: EditorState, compact: Boolean, onOpenColors: () -> Unit,
    expanded: Boolean, onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(animMs(200))) +
            slideInVertically(tween(animMs(240), easing = FastOutSlowInEasing)) { it / 4 } +
            scaleIn(tween(animMs(240), easing = FastOutSlowInEasing), initialScale = 0.96f),
        exit = fadeOut(tween(animMs(140))) +
            slideOutVertically(tween(animMs(200), easing = FastOutSlowInEasing)) { it / 4 },
        modifier = modifier
    ) {
        val tools = listOf(
            Tool.TRANSFORMAR, Tool.VARINHA, Tool.LACO, Tool.SELECAO,
            Tool.POLIGONO, Tool.BORRACHA, Tool.BORRAO,
            Tool.CORRECAO, Tool.CLONE, Tool.DEFORMAR, Tool.PREENCHER,
            Tool.GRADIENTE, Tool.TEXTO, Tool.FORMA, Tool.CANETA,
            Tool.CONTA_GOTAS, Tool.CORTAR, Tool.NAVEGAR
        )
        Column {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(
                alpha = 1f
            ),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 14.dp,
            modifier = Modifier.padding(horizontal = 12.dp)
                
                .widthIn(max = if (LocalConfiguration.current.screenWidthDp >
                    LocalConfiguration.current.screenHeightDp) 460.dp else 328.dp)
                .heightIn(max = minOf(
                    LocalConfiguration.current.screenHeightDp * 0.62f,
                    (LocalConfiguration.current.screenHeightDp - 130).toFloat()
                ).dp)
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("Ferramentas"), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    HapticIconButton(
                        onClick = { onExpandedChange(false) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = tr("Fechar ferramentas"),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Column(
                    Modifier.elasticOverscroll().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tools.chunked(
                        if (LocalConfiguration.current.screenWidthDp >
                            LocalConfiguration.current.screenHeightDp) 6 else 4
                    ).forEach { rowTools ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowTools.forEach { tool ->
                                val selected = editor.tool == tool
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selected)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme
                                        .surfaceContainer,
                                    border = if (selected) BorderStroke(
                                        1.5.dp, MaterialTheme.colorScheme.primary
                                    ) else null,
                                    modifier = Modifier.weight(1f).height(56.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .hapticClickable {
                                            if (editor.tool == Tool.POLIGONO &&
                                                tool != Tool.POLIGONO
                                            ) editor.polygonPoints.clear()
                                            editor.tool = tool
                                            onExpandedChange(false)
                                        }
                                ) {
                                    Column(
                                        Modifier.fillMaxSize().padding(4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            toolIcon(tool),
                                            contentDescription = toolLabel(tool),
                                            modifier = Modifier.size(23.dp),
                                            tint = if (selected)
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            toolLabel(tool), fontSize = 10.sp,
                                            lineHeight = 11.sp, maxLines = 2,
                                            textAlign = TextAlign.Center,
                                            color = if (selected)
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            repeat(
                                (if (LocalConfiguration.current.screenWidthDp >
                                    LocalConfiguration.current.screenHeightDp) 6 else 4) -
                                    rowTools.size
                            ) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.width(352.dp).height(10.dp)) {
            BalloonTip(
                MaterialTheme.colorScheme.surface,
                Modifier.align(Alignment.TopStart).padding(start = 28.dp)
            )
        }
        }
    }
}

@Composable
private fun BottomBar(
    editor: EditorState,
    panel: Panel,
    compact: Boolean,
    toolsOpen: Boolean,
    onTools: () -> Unit,
    onBrushes: () -> Unit,
    onColors: () -> Unit,
    onHome: () -> Unit,
    onPanel: (Panel) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(
            alpha = 1f
        ),
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 10.dp,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            
            .widthIn(max = 560.dp).fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
                    @Composable
            fun item(
                icon: ImageVector, label: String, selected: Boolean = false,
                badge: Int = 0,
                outlineIcon: ImageVector = icon,
                onClick: () -> Unit
            ) {
                Box(
                    Modifier.size(width = 48.dp, height = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .hapticClickable { onClick() },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Box(
                            Modifier.size(width = 44.dp, height = 38.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer
                                )
                        )
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                if (selected) icon else outlineIcon,
                                contentDescription = tr(label),
                                modifier = Modifier.size(21.dp),
                                tint = if (selected)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                tr(label), fontSize = 8.5.sp, lineHeight = 9.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (selected)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (badge > 1) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.TopEnd)
                                    .padding(top = 3.dp, end = 6.dp)
                            ) {
                                Text(
                                    "$badge", fontSize = 8.sp,
                                    lineHeight = 9.sp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(
                                        horizontal = 3.dp, vertical = 0.dp
                                    )
                                )
                            }
                        }
                    }
                }
            }
            item(
                Icons.Filled.Construction, "Ferramentas", toolsOpen,
                outlineIcon =
                    androidx.compose.material.icons.Icons.Outlined.Construction
            ) { onTools() }
            item(
                Icons.Filled.Brush, "Pincéis", panel == Panel.BRUSHES,
                outlineIcon =
                    androidx.compose.material.icons.Icons.Outlined.Brush
            ) { onBrushes() }
            // Cor principal
            Box(
                Modifier.size(40.dp).hapticCombinedClickable(
                    onClick = onColors,
                    onLongClick = {
                        val tmp = editor.colorFg
                        editor.colorFg = editor.colorBg
                        editor.colorBg = tmp
                        editor.refresh()
                    }
                ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(9.dp))
                        .background(Color(editor.colorFg))
                        .border(
                            1.5.dp, MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(9.dp)
                        )
                )
                Box(
                    Modifier.size(12.dp).align(Alignment.BottomEnd)
                        .padding(end = 3.dp, bottom = 3.dp)
                        .clip(CircleShape)
                        .background(Color(editor.colorBg))
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                )
            }
            item(
                Icons.Filled.Tune, "Filtros", panel == Panel.FILTERS,
                outlineIcon =
                    androidx.compose.material.icons.Icons.Outlined.Tune
            ) { onPanel(Panel.FILTERS) }
            item(
                Icons.Filled.Layers, "Camadas", panel == Panel.LAYERS,
                badge = editor.layers.size,
                outlineIcon =
                    androidx.compose.material.icons.Icons.Outlined.Layers
            ) { onPanel(Panel.LAYERS) }
            item(
                Icons.Filled.PhotoLibrary, "Galeria",
                outlineIcon =
                    androidx.compose.material.icons.Icons.Outlined.PhotoLibrary
            ) { onHome() }
        }
    }
}

@Composable
private fun SelectionActions(editor: EditorState, toast: (String) -> Unit, wrap: Boolean = false) {
    val has = editor.hasSelection
    val scope = rememberCoroutineScope()
    fun smartSelect(invert: Boolean, label: String) {
        scope.launch {
            withLoading {
                val result = withContext(Dispatchers.Default) {
                    segmentSubject(editor.renderPreview(null))
                }
                if (result == null) {
                    toast("Modelo de assunto indisponível neste aparelho")
                } else {
                    editor.setSelectionFromAlpha(
                        result.confidence, result.width, result.height, invert
                    )
                    toast(label)
                }
            }
        }
    }
    val specs = listOf(
        ChipSpec("Selecionar tudo", icon = Icons.Filled.SelectAll) {
            editor.selectAll()
        },
        ChipSpec("Selecionar camada", icon = Icons.Filled.Layers) {
            toast(
                if (editor.selectFromLayerAlpha(editor.activeIndex)) {
                    "Conteúdo da camada selecionado"
                } else "Camada sem conteúdo visível"
            )
        },
        ChipSpec(
            "Inverter seleção", icon = Icons.Filled.InvertColors
        ) { editor.invertSelection() },
        ChipSpec(
            "Preencher", enabled = has, icon = Icons.Filled.FormatPaint
        ) { editor.fillSelection() },
        ChipSpec(
            "Excluir", enabled = has, icon = Icons.Filled.Delete
        ) { editor.deleteSelection() },
        ChipSpec(
            "Copiar", enabled = has, icon = Icons.Filled.ContentCopy
        ) {
            toast(
                if (editor.copySelection()) "Seleção copiada"
                else "Nada para copiar"
            )
        },
        ChipSpec("Colar", icon = Icons.Filled.ContentPaste) {
            toast(
                if (editor.pasteClipboard()) "Colado como nova camada"
                else "Área de transferência vazia"
            )
        },
        ChipSpec(
            "Suavizar", enabled = has, icon = Icons.Filled.BlurOn
        ) { editor.modifySelection(0) },
        ChipSpec(
            "Expandir", enabled = has, icon = Icons.Filled.OpenInFull
        ) { editor.modifySelection(1, 6) },
        ChipSpec(
            "Contrair", enabled = has,
            icon = Icons.Filled.CloseFullscreen
        ) { editor.modifySelection(2, 6) },
        ChipSpec("Assunto", icon = Icons.Filled.Person) {
            smartSelect(false, "Assunto selecionado")
        },
        ChipSpec("Céu/fundo", icon = Icons.Filled.Cloud) {
            smartSelect(true, "Fundo selecionado (inverso do assunto)")
        },
        ChipSpec(
            "Preencher inteligente", enabled = has,
            icon = Icons.Filled.AutoFixHigh
        ) {
            scope.launch {
                withLoading("Aplicando filtro. Espere um pouco") {
                    val ok = withContext(Dispatchers.Default) {
                        editor.contentAwareFill()
                    }
                    toast(
                        if (ok) {
                            "Objeto removido com preenchimento inteligente"
                        } else "Selecione a área do objeto primeiro"
                    )
                }
            }
        },
        ChipSpec(
            "Refinar borda", enabled = has, icon = Icons.Filled.Tune
        ) {
            editor.modifySelection(0, 4)
            toast("Borda da seleção refinada")
        },
        ChipSpec(
            "Limpar", enabled = has, icon = Icons.Filled.Close
        ) { editor.clearSelection() }
    )
    if (wrap) {
        ChipGrid(specs, columns = 2)
    } else {
        Row(
            modifier = Modifier.height(36.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            specs.forEach { chip ->
                SmallChip(
                    chip.label, chip.selected, chip.onClick,
                    chip.enabled, chip.icon
                )
            }
        }
    }
}

@Composable
private fun HintText(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().height(38.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            tr(text), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BrushSliders(
    editor: EditorState,
    showHardnessFlow: Boolean = true,
    compact: Boolean = false
) {
    val brushContext = LocalContext.current
    val brushScope = rememberCoroutineScope()
    var abrStatus by remember { mutableStateOf<String?>(null) }
    val abrLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            brushScope.launch { withLoading {
                val tip = withContext(Dispatchers.IO) {
                    try {
                        val bytes = brushContext.contentResolver
                            .openInputStream(uri)?.use { it.readBytes() }
                        if (bytes == null || bytes.size > 64 * 1024 * 1024) {
                            null
                        } else importAbrBrushTip(bytes)
                    } catch (_: Exception) {
                        null
                    }
                }
                if (tip != null) {
                    editor.customBrushTip = tip
                    abrStatus = "Ponta .abr importada (${tip.width}×${tip.height})"
                } else {
                    abrStatus = "Não achei ponta amostral legível neste .abr"
                }
            } }
        }
    }
    if (compact) {
        var extra by remember(editor.tool) { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactSlider(
                    "Tam.", editor.brushSize, 1f..800f,
                    "${editor.brushSize.roundToInt()}",
                    { editor.brushSize = it },
                    Modifier.weight(1f), labelWidth = 40.dp, valueWidth = 40.dp
                )
                if (showHardnessFlow) {
                    Spacer(Modifier.width(8.dp))
                    HapticIconButton(
                        onClick = { extra = !extra },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            if (extra) Icons.Filled.ExpandLess
                            else Icons.Filled.Tune,
                            contentDescription = tr("Mais opções do pincel"),
                            modifier = Modifier.size(19.dp),
                            tint = if (extra) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            CompactSlider(
                "Opac.", editor.brushOpacity, 0f..1f,
                "${(editor.brushOpacity * 100).roundToInt()}%",
                { editor.brushOpacity = it },
                Modifier.fillMaxWidth()
                    .padding(end = if (showHardnessFlow) 44.dp else 0.dp),
                labelWidth = 40.dp, valueWidth = 40.dp
            )
        }
        if (extra && showHardnessFlow) {
            Row(Modifier.fillMaxWidth()) {
                CompactSlider(
                    "Dureza", editor.brushHardness, 0f..1f,
                    "${(editor.brushHardness * 100).roundToInt()}%",
                    { editor.brushHardness = it },
                    Modifier.weight(1f), labelWidth = 44.dp, valueWidth = 34.dp
                )
                Spacer(Modifier.width(14.dp))
                CompactSlider(
                    "Fluxo", editor.brushFlow, 0f..1f,
                    "${(editor.brushFlow * 100).roundToInt()}%",
                    { editor.brushFlow = it },
                    Modifier.weight(1f), labelWidth = 36.dp, valueWidth = 34.dp
                )
                Spacer(Modifier.width(36.dp))
            }
            Row(Modifier.fillMaxWidth()) {
                CompactSlider(
                    "Espaço", editor.brushSpacing, 0.05f..1.5f,
                    "${(editor.brushSpacing * 100).roundToInt()}%",
                    { editor.brushSpacing = it },
                    Modifier.weight(1f), labelWidth = 44.dp, valueWidth = 38.dp
                )
                Spacer(Modifier.width(14.dp))
                CompactSlider(
                    "Estab.", editor.brushSmoothing, 0f..1f,
                    "${(editor.brushSmoothing * 100).roundToInt()}%",
                    { editor.brushSmoothing = it },
                    Modifier.weight(1f), labelWidth = 38.dp, valueWidth = 38.dp
                )
                Spacer(Modifier.width(36.dp))
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactSlider(
                    "Textura", editor.brushTexture, 0f..1f,
                    "${(editor.brushTexture * 100).roundToInt()}%",
                    { editor.brushTexture = it },
                    Modifier.width(220.dp), labelWidth = 44.dp, valueWidth = 38.dp
                )
                Spacer(Modifier.width(8.dp))
                SmallChip(
                    "Pressão simulada", editor.brushPressureSim,
                    { editor.brushPressureSim = !editor.brushPressureSim }
                )
                SmallChip(
                    "Caneta", editor.useStylusPressure,
                    { editor.useStylusPressure = !editor.useStylusPressure }
                )
                SmallChip("Importar .abr", false, {
                    abrLauncher.launch(arrayOf("*/*"))
                })
                if (editor.customBrushTip != null) {
                    SmallChip("Ponta padrão", false, {
                        editor.customBrushTip = null
                        abrStatus = null
                    })
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallChip("Travar alfa", editor.alphaLock, {
                    editor.alphaLock = !editor.alphaLock
                })
            }
            abrStatus?.let { msg ->
                Text(
                    tr(msg), fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth()) {
        CompactSlider(
            "Tamanho", editor.brushSize, 1f..800f,
            "${editor.brushSize.roundToInt()}",
            { editor.brushSize = it },
            Modifier.weight(1f), labelWidth = 52.dp, valueWidth = 34.dp
        )
        Spacer(Modifier.width(8.dp))
        CompactSlider(
            "Opacidade", editor.brushOpacity, 0f..1f,
            "${(editor.brushOpacity * 100).roundToInt()}%",
            { editor.brushOpacity = it },
            Modifier.weight(1f), labelWidth = 52.dp, valueWidth = 34.dp
        )
    }
    if (showHardnessFlow) {
        Row(Modifier.fillMaxWidth()) {
            CompactSlider(
                "Dureza", editor.brushHardness, 0f..1f,
                "${(editor.brushHardness * 100).roundToInt()}%",
                { editor.brushHardness = it },
                Modifier.weight(1f), labelWidth = 52.dp, valueWidth = 34.dp
            )
            Spacer(Modifier.width(8.dp))
            CompactSlider(
                "Fluxo", editor.brushFlow, 0f..1f,
                "${(editor.brushFlow * 100).roundToInt()}%",
                { editor.brushFlow = it },
                Modifier.weight(1f), labelWidth = 52.dp, valueWidth = 34.dp
            )
        }
    }
}


@Composable
private fun MousePad(
    editor: EditorState,
    onMove: (Offset) -> Unit,
    onLeftDown: () -> Unit,
    onLeftUp: () -> Unit,
    onRightDown: () -> Unit,
    onRightUp: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var leftPressed by remember { mutableStateOf(false) }
    var rightPressed by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
        shadowElevation = 10.dp,
        modifier = modifier.width(176.dp)
    ) {
        Column(
            Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Mouse, contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    tr("Mouse falso"), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f), maxLines = 1
                )
                HapticIconButton(
                    onClick = onClose, modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = tr("Fechar"),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Box(
                Modifier.fillMaxWidth().height(104.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            onLeftDown()
                            onLeftUp()
                        })
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onMove(dragAmount)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.OpenWith, contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tr("Arraste para mover o cursor"),
                        fontSize = 10.5.sp, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.weight(1f).height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (leftPressed)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                leftPressed = true
                                onLeftDown()
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    leftPressed = false
                                    onLeftUp()
                                }
                            })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tr("Esquerdo"), fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1
                    )
                }
                Box(
                    Modifier.weight(1f).height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (rightPressed)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                rightPressed = true
                                onRightDown()
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    rightPressed = false
                                    onRightUp()
                                }
                            })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tr("Direito"), fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1
                    )
                }
            }
            Text(
                tr(
                    when (editor.tool) {
                        Tool.POLIGONO, Tool.CANETA ->
                            "Esquerdo adiciona ponto, direito fecha"
                        Tool.SELECAO, Tool.LACO ->
                            "Segure o esquerdo e arraste no touchpad"
                        Tool.PINCEL, Tool.BORRACHA, Tool.CLONE,
                        Tool.BORRAO, Tool.CORRECAO, Tool.DEFORMAR ->
                            "Esquerdo pinta, direito apaga"
                        else -> "Direito seleciona a camada no cursor"
                    }
                ),
                fontSize = 10.5.sp, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun NudgeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    onPressStart: () -> Unit = {},
    onRelease: () -> Unit = {},
    onNudge: () -> Unit
) {
    val haptic = rememberHapticClick()
    val scope = rememberCoroutineScope()
    var repeatJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    Box(
        modifier.height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(description) {
                detectTapGestures(
                    onPress = {
                        haptic()
                        onPressStart()
                        onNudge()
                        repeatJob?.cancel()
                        repeatJob = scope.launch {
                            delay(300)
                            var repeats = 0
                            while (true) {
                                onNudge()
                                repeats++
                                delay(if (repeats > 12) 40 else 60)
                            }
                        }
                        try {
                            tryAwaitRelease()
                        } finally {
                            repeatJob?.cancel()
                            repeatJob = null
                            onRelease()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = tr(description),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun TransformNumberField(
    label: String, value: Int, modifier: Modifier = Modifier,
    onChange: (Int) -> Unit
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        shape = RoundedCornerShape(16.dp),
        colors = touchFieldColors(),
        value = text,
        onValueChange = { raw ->
            text = raw.filter { it.isDigit() || it == '-' }.take(6)
            text.toIntOrNull()?.let(onChange)
        },
        label = { Text(tr(label), fontSize = 11.sp) },
        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.heightIn(min = 44.dp)
    )
}

@Composable
private fun ToolOptionsBar(
    editor: EditorState,
    compact: Boolean,
    toast: (String) -> Unit,
    selectionEllipse: Boolean,
    onSelectionEllipse: (Boolean) -> Unit,
    cropAspectLabel: String,
    onCropAspect: (String, Float?) -> Unit,
    straighten: Float,
    onStraighten: (Float) -> Unit,
    hasCropRect: Boolean,
    onApplyCrop: () -> Unit,
    onCancelCrop: () -> Unit,
    transform: TransformState,
    onApplyTransform: () -> Unit,
    onCancelTransform: () -> Unit,
    onTextAction: () -> Unit
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(
            alpha = 1f
        ),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 3.dp,
        border = BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            
            .widthIn(max = 620.dp).fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 1.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (editor.tool) {
                Tool.PINCEL, Tool.BORRACHA, Tool.BORRAO, Tool.CORRECAO ->
                    BrushSliders(editor, compact = compact)
                Tool.DEFORMAR -> {
                    Row(Modifier.fillMaxWidth()) {
                        CompactSlider(
                            "Tamanho", editor.brushSize, 10f..800f,
                            "${editor.brushSize.roundToInt()}",
                            { editor.brushSize = it },
                            Modifier.weight(1f), labelWidth = 52.dp, valueWidth = 34.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        CompactSlider(
                            "Força", editor.liquifyStrength, 0.05f..1f,
                            "${(editor.liquifyStrength * 100).roundToInt()}%",
                            { editor.liquifyStrength = it },
                            Modifier.weight(1f), labelWidth = 40.dp, valueWidth = 38.dp
                        )
                    }
                    if (!compact) HintText(
                        "Arraste sobre a camada para empurrar os pixels, como o Liquify"
                    )
                }
                Tool.CLONE -> {
                    if (compact) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SmallChip(
                                "Origem",
                                editor.settingCloneSource || editor.cloneSource == null,
                                {
                                    editor.settingCloneSource = true
                                    toast("Toque na imagem para definir a origem")
                                },
                                true, Icons.Filled.Colorize
                            )
                            Box(Modifier.weight(1f)) {
                                BrushSliders(editor, showHardnessFlow = false, compact = true)
                            }
                        }
                    } else {
                        BrushSliders(editor, showHardnessFlow = false)
                    }
                }
                Tool.PREENCHER, Tool.VARINHA -> {
                    CompactSlider(
                        "Tolerância", editor.tolerance.toFloat(), 0f..255f,
                        "${editor.tolerance}",
                        { editor.tolerance = it.roundToInt() },
                        Modifier.fillMaxWidth()
                    )
                    if (!compact) HintText(
                        if (editor.tool == Tool.PREENCHER)
                            "Toque em uma área para preencher com a cor principal"
                        else "Toque em uma cor para selecionar áreas semelhantes"
                    )
                }
                Tool.SELECAO -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(38.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmallChip("Retângulo", !selectionEllipse, { onSelectionEllipse(false) })
                        SmallChip("Elipse", selectionEllipse, { onSelectionEllipse(true) })
                        SelectionActions(editor, toast)
                    }
                }
                Tool.LACO -> {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        SelectionActions(editor, toast)
                    }
                }
                Tool.POLIGONO -> {
                    Row(
                        Modifier.fillMaxWidth().height(38.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallChip("Cancelar", false, {
                            editor.polygonPoints.clear()
                        }, editor.polygonPoints.isNotEmpty(), Icons.Filled.Close)
                        SmallChip(
                            "Fechar (${editor.polygonPoints.size})", false, {
                                if (editor.polygonPoints.size >= 3) {
                                    editor.setSelectionPolygon(editor.polygonPoints.toList())
                                    editor.polygonPoints.clear()
                                }
                            }, editor.polygonPoints.size >= 3, Icons.Filled.Check
                        )
                        SmallChip("Ponto", false, {
                            if (editor.polygonPoints.isNotEmpty()) {
                                editor.polygonPoints.removeAt(
                                    editor.polygonPoints.lastIndex
                                )
                            }
                        }, editor.polygonPoints.isNotEmpty(), Icons.Filled.Undo)
                        listOf("Nova", "Adicionar", "Subtrair", "Intersec.")
                            .forEachIndexed { index, label ->
                                SmallChip(label, editor.selectionMode == index, {
                                    editor.selectionMode = index
                                })
                            }
                        SelectionActions(editor, toast)
                    }
                }
                Tool.CANETA -> {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallChip("Traçar", false, { editor.strokePenPath() },
                            true, Icons.Filled.Brush)
                        SmallChip("Preencher", false, { editor.fillPenPath() },
                            true, Icons.Filled.FormatPaint)
                        SmallChip("Seleção", false, { editor.penToSelection() },
                            true, Icons.Filled.SelectAll)
                        SmallChip(
                            if (editor.penClosed) "Fechado" else "Fechar",
                            editor.penClosed,
                            { editor.penClosed = !editor.penClosed }
                        )
                        SmallChip("Ponto", false, {
                            if (editor.penAnchors.isNotEmpty()) {
                                editor.penAnchors.removeAt(editor.penAnchors.lastIndex)
                            }
                        }, true, Icons.Filled.Undo)
                        SmallChip("Cancelar", false, {
                            editor.penAnchors.clear()
                            editor.penClosed = false
                        }, editor.penAnchors.isNotEmpty(), Icons.Filled.Close)
                    }
                }
                Tool.FORMA -> {
                    var shapeExtra by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(38.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val kinds = listOf(
                            Triple(ShapeKind.LINHA, "Linha", Icons.Filled.HorizontalRule),
                            Triple(ShapeKind.RETANGULO, "Retângulo", Icons.Filled.CropSquare),
                            Triple(ShapeKind.ELIPSE, "Elipse", Icons.Filled.Circle),
                            Triple(
                                ShapeKind.TRIANGULO, "Triângulo",
                                Icons.Filled.ChangeHistory
                            ),
                            Triple(ShapeKind.ESTRELA, "Estrela", Icons.Filled.Star),
                            Triple(ShapeKind.HEXAGONO, "Hexágono", Icons.Filled.Hexagon)
                        )
                        kinds.forEach { (kind, label, icon) ->
                            SmallChip(
                                label, editor.shapeKind == kind,
                                { editor.shapeKind = kind }, true, icon
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactSlider(
                                "Espessura", editor.brushSize, 1f..200f,
                                "${editor.brushSize.roundToInt()}",
                                { editor.brushSize = it },
                                Modifier.weight(1f),
                                labelWidth = 62.dp, valueWidth = 40.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            HapticIconButton(
                                onClick = { shapeExtra = !shapeExtra },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (shapeExtra) Icons.Filled.ExpandLess
                                    else Icons.Filled.Tune,
                                    contentDescription = tr("Mais opções da forma"),
                                    modifier = Modifier.size(19.dp),
                                    tint = if (shapeExtra)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        CompactSlider(
                            "Opac.", editor.brushOpacity, 0f..1f,
                            "${(editor.brushOpacity * 100).roundToInt()}%",
                            { editor.brushOpacity = it },
                            Modifier.fillMaxWidth().padding(end = 44.dp),
                            labelWidth = 62.dp, valueWidth = 40.dp
                        )
                    }
                    AnimatedVisibility(
                        visible = shapeExtra,
                        enter = expandVertically(tween(animMs(200))) + fadeIn(tween(animMs(200))),
                        exit = shrinkVertically(tween(animMs(180))) + fadeOut(tween(animMs(140)))
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(48.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SmallChip(
                                "Preenchido", editor.shapeFilled,
                                { editor.shapeFilled = !editor.shapeFilled }
                            )
                            SmallChip(
                                "Proporção", editor.shapeLockAspect,
                                { editor.shapeLockAspect = !editor.shapeLockAspect },
                                true,
                                if (editor.shapeLockAspect) Icons.Filled.Lock
                                else Icons.Filled.LockOpen
                            )
                            SmallChip(
                                "Do centro", editor.shapeFromCenter,
                                { editor.shapeFromCenter = !editor.shapeFromCenter }
                            )
                            Text(
                                tr("Tamanho px (0 = livre)"), fontSize = 11.sp, maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TransformNumberField("L", editor.shapeWidth) {
                                editor.shapeWidth = it.coerceIn(0, 8192)
                            }
                            TransformNumberField("A", editor.shapeHeight) {
                                editor.shapeHeight = it.coerceIn(0, 8192)
                            }
                        }
                    }
                }
                Tool.GRADIENTE -> {
                    var selectedStop by remember { mutableIntStateOf(0) }
                    var gradientExtra by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GradientKind.entries.forEach { kind ->
                            SmallChip(kind.label, editor.gradientKind == kind, {
                                editor.gradientKind = kind
                            })
                        }
                        SmallChip("Inverter", editor.gradientReverse, {
                            editor.gradientReverse = !editor.gradientReverse
                        }, true, Icons.Filled.SwapHoriz)
                        SmallChip("Dither", editor.gradientDither, {
                            editor.gradientDither = !editor.gradientDither
                        })
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactSlider(
                                "Atenuar", editor.gradientMidpoint, 0.05f..0.95f,
                                "${(editor.gradientMidpoint * 100).roundToInt()}%",
                                { editor.gradientMidpoint = it },
                                Modifier.weight(1f),
                                labelWidth = 62.dp, valueWidth = 40.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            HapticIconButton(
                                onClick = { gradientExtra = !gradientExtra },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (gradientExtra) Icons.Filled.ExpandLess
                                    else Icons.Filled.Tune,
                                    contentDescription = tr("Mais opções do degradê"),
                                    modifier = Modifier.size(19.dp),
                                    tint = if (gradientExtra)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        CompactSlider(
                            "Opac.", editor.brushOpacity, 0f..1f,
                            "${(editor.brushOpacity * 100).roundToInt()}%",
                            { editor.brushOpacity = it },
                            Modifier.fillMaxWidth().padding(end = 44.dp),
                            labelWidth = 62.dp, valueWidth = 40.dp
                        )
                    }
                    AnimatedVisibility(
                        visible = gradientExtra,
                        enter = expandVertically(tween(animMs(200))) + fadeIn(tween(animMs(200))),
                        exit = shrinkVertically(tween(animMs(180))) + fadeOut(tween(animMs(140)))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("Predefinições"), fontSize = 11.sp, maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SmallChip("Principal-fundo", false, {
                            editor.applyGradientPreset(
                                listOf(
                                    GradientStop(0f, editor.colorFg),
                                    GradientStop(1f, editor.colorBg)
                                )
                            )
                        })
                        SmallChip("Principal-transparente", false, {
                            editor.applyGradientPreset(
                                listOf(
                                    GradientStop(0f, editor.colorFg),
                                    GradientStop(1f, editor.colorFg, 0f)
                                )
                            )
                        })
                        SmallChip("Arco-íris", false, {
                            editor.applyGradientPreset(
                                listOf(
                                    GradientStop(0f, android.graphics.Color.rgb(255, 0, 0)),
                                    GradientStop(0.2f, android.graphics.Color.rgb(255, 165, 0)),
                                    GradientStop(0.4f, android.graphics.Color.rgb(255, 235, 0)),
                                    GradientStop(0.6f, android.graphics.Color.rgb(0, 200, 80)),
                                    GradientStop(0.8f, android.graphics.Color.rgb(0, 120, 255)),
                                    GradientStop(1f, android.graphics.Color.rgb(150, 0, 255))
                                )
                            )
                        })
                        SmallChip("Pôr do sol", false, {
                            editor.applyGradientPreset(
                                listOf(
                                    GradientStop(0f, android.graphics.Color.rgb(255, 94, 58)),
                                    GradientStop(0.55f, android.graphics.Color.rgb(255, 154, 86)),
                                    GradientStop(1f, android.graphics.Color.rgb(90, 40, 140))
                                )
                            )
                        })
                        SmallChip("Oceano", false, {
                            editor.applyGradientPreset(
                                listOf(
                                    GradientStop(0f, android.graphics.Color.rgb(0, 60, 120)),
                                    GradientStop(1f, android.graphics.Color.rgb(0, 220, 220))
                                )
                            )
                        })
                        SmallChip("Preto-branco", false, {
                            editor.applyGradientPreset(
                                listOf(
                                    GradientStop(0f, android.graphics.Color.BLACK),
                                    GradientStop(1f, android.graphics.Color.WHITE)
                                )
                            )
                        })
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("Pontos"), fontSize = 11.sp, maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        editor.gradientStops.forEachIndexed { i, stop ->
                            SmallChip(
                                "${i + 1} ${(stop.pos * 100).roundToInt()}%",
                                selectedStop == i, { selectedStop = i },
                                true, null, swatch = Color(stop.color)
                            )
                        }
                        SmallChip("Adicionar", false, {
                            editor.gradientStops.add(
                                GradientStop(0.5f, editor.colorFg)
                            )
                            selectedStop = editor.gradientStops.lastIndex
                            editor.refresh()
                        }, true, Icons.Filled.Add)
                        if (editor.gradientStops.size > 2) {
                            SmallChip("Remover", false, {
                                if (selectedStop in editor.gradientStops.indices) {
                                    editor.gradientStops.removeAt(selectedStop)
                                    selectedStop = 0
                                    editor.refresh()
                                }
                            }, true, Icons.Filled.Delete)
                        }
                    }
                    val stop = editor.gradientStops.getOrNull(selectedStop)
                    if (stop != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.weight(1f)) {
                                CompactSlider(
                                    "Posição", stop.pos, 0f..1f,
                                    "${(stop.pos * 100).roundToInt()}%",
                                    { stop.pos = it; editor.refresh() },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 48.dp, valueWidth = 36.dp
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                CompactSlider(
                                    "Opac. ponto", stop.alpha, 0f..1f,
                                    "${(stop.alpha * 100).roundToInt()}%",
                                    { stop.alpha = it; editor.refresh() },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 62.dp, valueWidth = 36.dp
                                )
                            }
                            ColorSwatch(stop.color, 32.dp) {
                                stop.color = editor.colorFg
                                editor.refresh()
                            }
                        }
                    }
                        }
                    }
                }
                Tool.CORTAR -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(38.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val aspects = listOf<Pair<String, Float?>>(
                            "Livre" to null, "1:1" to 1f, "4:3" to 4f / 3f,
                            "16:9" to 16f / 9f, "3:4" to 3f / 4f, "9:16" to 9f / 16f
                        )
                        aspects.forEach { (label, ratio) ->
                            SmallChip(label, cropAspectLabel == label, {
                                onCropAspect(label, ratio)
                            })
                        }
                        Box(Modifier.width(170.dp)) {
                            CompactSlider(
                                "Girar", straighten, -45f..45f,
                                "${straighten.roundToInt()}°",
                                onStraighten,
                                Modifier.fillMaxWidth(), labelWidth = 34.dp, valueWidth = 36.dp
                            )
                        }
                        HapticTextButton(onClick = onCancelCrop) { Text(tr("Cancelar"), fontSize = 12.sp) }
                        HapticButton(
                            onClick = onApplyCrop,
                            enabled = hasCropRect || straighten != 0f,
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(tr("Aplicar"), fontSize = 12.sp)
                        }
                    }
                }
                Tool.TRANSFORMAR -> {
                    val bounds = remember(editor.tick, editor.activeIndex) {
                        editor.activeContentBounds()
                    }
                    val baseW = max(1f, bounds.width())
                    val baseH = max(1f, bounds.height())
                    var showNumbers by remember { mutableStateOf(false) }
                    var lockAspect by remember { mutableStateOf(true) }
                    var warpMode by remember { mutableIntStateOf(0) }
                    var fineStep by remember { mutableStateOf(false) }
                    fun centerOnDoc(horizontal: Boolean) {
                        val rad = Math.toRadians(transform.rotation.toDouble())
                        val dx = ((bounds.left + bounds.right) / 2f -
                            editor.docW / 2f) * transform.scaleX / 100f
                        val dy = ((bounds.top + bounds.bottom) / 2f -
                            editor.docH / 2f) * transform.scaleY / 100f
                        if (horizontal) {
                            transform.offsetX =
                                -(dx * cos(rad) - dy * sin(rad)).toFloat()
                        } else {
                            transform.offsetY =
                                -(dx * sin(rad) + dy * cos(rad)).toFloat()
                        }
                    }
                    fun nudge(dx: Float, dy: Float) {
                        val centerX = (bounds.left + bounds.right) / 2f +
                            transform.offsetX
                        val centerY = (bounds.top + bounds.bottom) / 2f +
                            transform.offsetY
                        transform.offsetX += dx
                        transform.offsetY += dy
                        if (editor.snapEnabled && !fineStep) {
                            val docCx = editor.docW / 2f
                            val docCy = editor.docH / 2f
                            val newCx = centerX + dx
                            val newCy = centerY + dy
                            if (dx != 0f && centerX != docCx &&
                                (centerX - docCx) * (newCx - docCx) <= 0f &&
                                abs(newCx - docCx) < abs(dx)
                            ) {
                                transform.offsetX += docCx - newCx
                            }
                            if (dy != 0f && centerY != docCy &&
                                (centerY - docCy) * (newCy - docCy) <= 0f &&
                                abs(newCy - docCy) < abs(dy)
                            ) {
                                transform.offsetY += docCy - newCy
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.OpenWith, contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                tr("Transformar"), fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            HapticIconButton(
                                onClick = { showNumbers = !showNumbers },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Dialpad,
                                    contentDescription = tr("Mostrar campos numéricos"),
                                    modifier = Modifier.size(19.dp),
                                    tint = if (showNumbers)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HapticTextButton(onClick = onCancelTransform) {
                                Text(tr("Cancelar"), fontSize = 12.sp)
                            }
                            Spacer(Modifier.width(6.dp))
                            HapticButton(
                                onClick = onApplyTransform,
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Check, contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(tr("Pronto"), fontSize = 12.sp)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SmallChip(
                                "Selecionar ao tocar", editor.autoSelectLayer, {
                                    editor.autoSelectLayer = !editor.autoSelectLayer
                                }
                            )
                            val background = editor.layers.firstOrNull()
                            SmallChip(
                                "Travar fundo", background?.locked == true, {
                                    background?.let {
                                        editor.setLayerLocked(0, !it.locked)
                                    }
                                }, background != null, Icons.Filled.Lock
                            )
                            if (editor.active?.locked == true) {
                                Text(
                                    tr("Camada bloqueada"), fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Mover/Escala", "Perspectiva", "Malha"
                            ).forEachIndexed { tab, label ->
                                Surface(
                                    shape = RoundedCornerShape(
                                        if (warpMode == tab) 99.dp else 14.dp
                                    ),
                                    color = if (warpMode == tab)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.weight(1f).height(38.dp)
                                        .hapticClickable { warpMode = tab }
                                ) {
                                    Box(
                                        Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            tr(label), fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (warpMode == tab)
                                                FontWeight.SemiBold
                                            else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                        when (warpMode) {
                            1 -> {
                                CompactSlider(
                                    "Perspectiva X", transform.perspX, -60f..60f,
                                    "${transform.perspX.roundToInt()}",
                                    { transform.perspX = it },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 86.dp, valueWidth = 48.dp
                                )
                                CompactSlider(
                                    "Perspectiva Y", transform.perspY, -60f..60f,
                                    "${transform.perspY.roundToInt()}",
                                    { transform.perspY = it },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 86.dp, valueWidth = 48.dp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SmallChip("Zerar perspectiva", false, {
                                        transform.perspX = 0f
                                        transform.perspY = 0f
                                    })
                                }
                            }
                            2 -> {
                                CompactSlider(
                                    "Malha X", transform.warpX, -100f..100f,
                                    "${transform.warpX.roundToInt()}",
                                    { transform.warpX = it },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 62.dp, valueWidth = 48.dp
                                )
                                CompactSlider(
                                    "Malha Y", transform.warpY, -100f..100f,
                                    "${transform.warpY.roundToInt()}",
                                    { transform.warpY = it },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 62.dp, valueWidth = 48.dp
                                )
                                CompactSlider(
                                    "Curva", transform.curve, -100f..100f,
                                    "${transform.curve.roundToInt()}",
                                    { transform.curve = it },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 62.dp, valueWidth = 48.dp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SmallChip("Zerar malha", false, {
                                        transform.warpX = 0f
                                        transform.warpY = 0f
                                        transform.curve = 0f
                                    })
                                }
                            }
                            else -> {
                                CompactSlider(
                                    "Escala X", abs(transform.scaleX), 1f..1000f,
                                    "${abs(transform.scaleX).roundToInt()}%",
                                    { v ->
                                        val sign = if (transform.scaleX < 0f) -1f else 1f
                                        val ratio = if (transform.scaleX != 0f) {
                                            v / abs(transform.scaleX)
                                        } else 1f
                                        transform.scaleX = sign * v
                                        if (lockAspect) {
                                            val signY = if (transform.scaleY < 0f) {
                                                -1f
                                            } else 1f
                                            transform.scaleY = signY *
                                                (abs(transform.scaleY) * ratio)
                                                    .coerceIn(1f, 1000f)
                                        }
                                    },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 62.dp, valueWidth = 48.dp
                                )
                                CompactSlider(
                                    "Escala Y", abs(transform.scaleY), 1f..1000f,
                                    "${abs(transform.scaleY).roundToInt()}%",
                                    { v ->
                                        val sign = if (transform.scaleY < 0f) -1f else 1f
                                        val ratio = if (transform.scaleY != 0f) {
                                            v / abs(transform.scaleY)
                                        } else 1f
                                        transform.scaleY = sign * v
                                        if (lockAspect) {
                                            val signX = if (transform.scaleX < 0f) {
                                                -1f
                                            } else 1f
                                            transform.scaleX = signX *
                                                (abs(transform.scaleX) * ratio)
                                                    .coerceIn(1f, 1000f)
                                        }
                                    },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 62.dp, valueWidth = 48.dp
                                )
                                CompactSlider(
                                    "Rotação", transform.rotation, -180f..180f,
                                    "${transform.rotation.roundToInt()}°",
                                    { v ->
                                        val snapped = if (editor.snapEnabled) {
                                            listOf(
                                                -180f, -135f, -90f, -45f, 0f,
                                                45f, 90f, 135f, 180f
                                            ).firstOrNull { abs(it - v) <= 3f } ?: v
                                        } else v
                                        transform.rotation = snapped
                                    },
                                    Modifier.fillMaxWidth(),
                                    labelWidth = 62.dp, valueWidth = 48.dp
                                )
                                val step = if (fineStep) 1f else
                                    maxOf(10f, editor.docW / 100f)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NudgeButton(
                                        Icons.Filled.KeyboardArrowLeft,
                                        "Mover para a esquerda",
                                        Modifier.weight(1f)
                                    ) { nudge(-step, 0f) }
                                    NudgeButton(
                                        Icons.Filled.KeyboardArrowUp,
                                        "Mover para cima",
                                        Modifier.weight(1f)
                                    ) { nudge(0f, -step) }
                                    NudgeButton(
                                        Icons.Filled.KeyboardArrowDown,
                                        "Mover para baixo",
                                        Modifier.weight(1f)
                                    ) { nudge(0f, step) }
                                    NudgeButton(
                                        Icons.Filled.KeyboardArrowRight,
                                        "Mover para a direita",
                                        Modifier.weight(1f)
                                    ) { nudge(step, 0f) }
                                }
                                Row(
                                    Modifier.fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SmallChip("Vincular", lockAspect, {
                                        lockAspect = !lockAspect
                                    })
                                    SmallChip("Snap", editor.snapEnabled, {
                                        editor.snapEnabled = !editor.snapEnabled
                                    })
                                    SmallChip("Passo fino", fineStep, {
                                        fineStep = !fineStep
                                    })
                                    SmallChip(
                                        "Inverter horizontal",
                                        transform.scaleX < 0f,
                                        { transform.scaleX = -transform.scaleX }
                                    )
                                    SmallChip(
                                        "Inverter vertical",
                                        transform.scaleY < 0f,
                                        { transform.scaleY = -transform.scaleY }
                                    )
                                    SmallChip("Centro horizontal", false, {
                                        centerOnDoc(true)
                                    })
                                    SmallChip("Centro vertical", false, {
                                        centerOnDoc(false)
                                    })
                                    SmallChip("Zerar", false, {
                                        transform.scaleX = 100f
                                        transform.scaleY = 100f
                                        transform.rotation = 0f
                                    })
                                }
                            }
                        }
                        if (showNumbers) Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TransformNumberField(
                                "L",
                                (baseW * abs(transform.scaleX) / 100f).roundToInt(),
                                Modifier.weight(1f)
                            ) { value ->
                                val sign = if (transform.scaleX < 0f) -1f else 1f
                                transform.scaleX = sign *
                                    (value.coerceAtLeast(1) / baseW * 100f)
                                        .coerceIn(1f, 1000f)
                            }
                            TransformNumberField(
                                "A",
                                (baseH * abs(transform.scaleY) / 100f).roundToInt(),
                                Modifier.weight(1f)
                            ) { value ->
                                val sign = if (transform.scaleY < 0f) -1f else 1f
                                transform.scaleY = sign *
                                    (value.coerceAtLeast(1) / baseH * 100f)
                                        .coerceIn(1f, 1000f)
                            }
                            TransformNumberField(
                                "Rot°", transform.rotation.roundToInt(),
                                Modifier.weight(1f)
                            ) {
                                transform.rotation =
                                    it.coerceIn(-180, 180).toFloat()
                            }
                            TransformNumberField(
                                "X", transform.offsetX.roundToInt(),
                                Modifier.weight(1f)
                            ) { transform.offsetX = it.toFloat() }
                            TransformNumberField(
                                "Y", transform.offsetY.roundToInt(),
                                Modifier.weight(1f)
                            ) { transform.offsetY = it.toFloat() }
                        }
                    }
                }
                Tool.TEXTO -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HapticButton(onClick = onTextAction, modifier = Modifier.height(32.dp)) {
                            Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (editor.active?.textInfo != null) tr("Editar texto")
                                else tr("Adicionar texto"),
                                fontSize = 13.sp
                            )
                        }
                        if (!compact) Text(
                            tr("Ou toque na imagem"),
                            fontSize = 11.sp, maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Tool.MOVER -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallChip(
                            "Selecionar ao tocar", editor.autoSelectLayer, {
                                editor.autoSelectLayer = !editor.autoSelectLayer
                            }
                        )
                        val background = editor.layers.firstOrNull()
                        SmallChip(
                            "Travar fundo", background?.locked == true, {
                                background?.let {
                                    it.locked = !it.locked
                                    editor.refresh()
                                }
                            }, background != null, Icons.Filled.Lock
                        )
                        if (!compact) HintText(
                            editor.active?.name ?: "Arraste para mover"
                        )
                    }
                }
                Tool.NAVEGAR -> if (!compact) HintText("Arraste para navegar • pinça para zoom")
                Tool.CONTA_GOTAS -> {
                    Row(
                        Modifier.fillMaxWidth().height(38.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallChip(
                            "Imagem toda", !editor.sampleActiveLayerOnly,
                            { editor.sampleActiveLayerOnly = false },
                            true, Icons.Filled.Image
                        )
                        SmallChip(
                            "Camada ativa", editor.sampleActiveLayerOnly,
                            { editor.sampleActiveLayerOnly = true },
                            true, Icons.Filled.Layers
                        )
                        Text(
                            tr("Deslize o dedo para capturar"),
                            fontSize = 11.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            if (editor.paintOnMask) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallChip("Pintando na máscara", true, { editor.paintOnMask = false }, true, Icons.Filled.Close)
                }
            }
        }
    }
}
    }


private object LayerThumbCache {
    private val cache = object : LinkedHashMap<Int, Pair<Int, Bitmap>>(
        64, 0.75f, true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Int, Pair<Int, Bitmap>>
        ): Boolean = size > if (PerfMode.lite) 24 else 64
    }

    @Synchronized
    fun get(source: Bitmap): Pair<Int, Bitmap>? =
        cache[System.identityHashCode(source)]

    @Synchronized
    fun put(source: Bitmap, tick: Int, thumb: Bitmap) {
        cache[System.identityHashCode(source)] = tick to thumb
    }
}

@Composable
private fun rememberLayerThumbnail(source: Bitmap, tick: Int): Bitmap? {
    var thumb by remember(source) {
        mutableStateOf(LayerThumbCache.get(source)?.second)
    }
    LaunchedEffect(source, source.generationId) {
        val cached = LayerThumbCache.get(source)
        if (cached != null && cached.first == source.generationId &&
            !cached.second.isRecycled
        ) {
            thumb = cached.second
            return@LaunchedEffect
        }
        if (cached != null) delay(220)
        val generated = withContext(Dispatchers.Default) {
            if (source.isRecycled) null else {
                val maxSide = PerfMode.layerThumbMaxSide
                val scale = minOf(
                    1f, maxSide.toFloat() / maxOf(source.width, source.height, 1)
                )
                if (scale >= 1f) source else runCatching {
                    Bitmap.createScaledBitmap(
                        source,
                        maxOf(1, (source.width * scale).toInt()),
                        maxOf(1, (source.height * scale).toInt()),
                        true
                    )
                }.getOrNull()
            }
        }
        if (generated != null) {
            LayerThumbCache.put(source, source.generationId, generated)
            thumb = generated
        }
    }
    return thumb?.takeIf { !it.isRecycled }
}

@Composable
private fun CanvasArea(
    editor: EditorState,
    transform: TransformState,
    previewBitmap: Bitmap?,
    selectionEllipse: Boolean,
    cropAspect: Float?,
    cropStart: Offset?,
    cropEnd: Offset?,
    onCropSelected: (Offset, Offset) -> Unit,
    onTextTap: (Offset) -> Unit,
    onReplaceSmartPhoto: () -> Unit,
    toast: (String) -> Unit,
    modifier: Modifier = Modifier,
    editingTextIndex: Int? = null
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var rendered by remember { mutableStateOf<Bitmap?>(null) }
    // LOD by zoom: sharper preview only after zooming in and settling,
    // so pinch gestures never compete with a re-render.
    var lodBucket by remember { mutableIntStateOf(0) }
    val zoomBucket = (editor.zoom * 2f).toInt().coerceIn(0, 8)
    LaunchedEffect(zoomBucket) {
        kotlinx.coroutines.delay(260)
        lodBucket = zoomBucket
    }
    val previewDispatcher = remember {
        Dispatchers.Default.limitedParallelism(1)
    }
    LaunchedEffect(
        editor.tick, previewBitmap, editor.docW, editor.docH,
        editor.lowQualityPreview, PerfMode.lite, lodBucket
    ) {
        delay(24)
        // Sem delay e sem descartar: se um tick novo chegar durante o
        // render, o efeito reinicia e renderiza o estado mais recente;
        // erro de render mantém o último bitmap válido em vez de
        // congelar o canvas no estado anterior.
        val bmp = try {
            withContext(previewDispatcher) {
                val heavyDoc = editor.layers.size > 25 ||
                    editor.docW.toLong() * editor.docH > 12_000_000L
                val previewLimit = when {
                    PerfMode.lite -> PerfMode.previewLimit
                    editor.lowQualityPreview -> 900
                    previewBitmap != null -> 1100
                    heavyDoc && lodBucket >= 5 -> 1800
                    heavyDoc && lodBucket >= 3 -> 1500
                    heavyDoc -> 1200
                    lodBucket >= 4 -> 2000
                    else -> 1600
                }
                editor.renderPreviewScaled(previewBitmap, previewLimit)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (bmp != null && !bmp.isRecycled) rendered = bmp
    }
    val renderedBmp = rendered
    val rulerDensity = LocalDensity.current
    val rulerSizePx = with(rulerDensity) { 20.dp.toPx() }
    val rulerTopPx = with(rulerDensity) { 52.dp.toPx() }
    val rulerGapPx = with(rulerDensity) { 8.dp.toPx() }
    val chromeTopPx = with(rulerDensity) { 54.dp.toPx() }
    val bottomBarReservePx = with(rulerDensity) { 62.dp.toPx() }
    val rulerLeftInset = if (editor.showRulers) rulerSizePx + rulerGapPx else 0f
    val rulerTopInset = if (editor.showRulers) {
        rulerTopPx + rulerSizePx + rulerGapPx
    } else chromeTopPx
    val availableWidth = max(1f, canvasSize.width - rulerLeftInset)
    val availableHeight = max(
        1f, canvasSize.height - rulerTopInset - bottomBarReservePx
    )
    val fitScale = if (canvasSize.width == 0 || editor.docW == 0) 1f else
        min(
            availableWidth / editor.docW,
            availableHeight / editor.docH
        ) * 0.96f
    val scale = fitScale * editor.zoom.coerceIn(0.3f, 12f)
    val maxPanX = editor.docW * scale / 2f + canvasSize.width * 0.35f
    val maxPanY = editor.docH * scale / 2f + canvasSize.height * 0.35f
    val origin = Offset(
        rulerLeftInset + (availableWidth - editor.docW * scale) / 2f +
            editor.panX.coerceIn(-maxPanX, maxPanX),
        rulerTopInset + (availableHeight - editor.docH * scale) / 2f +
            editor.panY.coerceIn(-maxPanY, maxPanY)
    )

    val points = remember { mutableStateListOf<Offset>() }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }
    var moveOffset by remember { mutableStateOf(Offset.Zero) }
    var pointerDoc by remember { mutableStateOf<Offset?>(null) }
    var loupeColor by remember { mutableStateOf<Int?>(null) }
    val touchPoints = remember { mutableStateListOf<TouchMark>() }
    val touchRipples = remember { mutableStateListOf<Pair<Offset, Long>>() }
    var rippleTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(touchRipples.size) {
        while (touchRipples.isNotEmpty()) {
            delay(16)
            val now = System.currentTimeMillis()
            touchRipples.removeAll { now - it.second > 450 }
            touchPoints.removeAll {
                it.releasedAt != 0L && now - it.releasedAt > 240
            }
            rippleTick++
        }
    }
    var brushPreviewVisible by remember { mutableStateOf(false) }
    var brushPreviewPrimed by remember { mutableStateOf(false) }
    LaunchedEffect(
        editor.brushSize, editor.brushOpacity, editor.brushHardness,
        editor.brushFlow
    ) {
        if (!brushPreviewPrimed) {
            brushPreviewPrimed = true
            return@LaunchedEffect
        }
        if (editor.tool in listOf(
                Tool.PINCEL, Tool.BORRACHA, Tool.CLONE, Tool.BORRAO,
                Tool.CORRECAO, Tool.DEFORMAR
            )
        ) {
            brushPreviewVisible = true
            delay(950)
            brushPreviewVisible = false
        }
    }
    val loupeTextMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    var antsPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(editor.selectionMask) {
        if (editor.selectionMask == null) {
            antsPhase = 0f
            return@LaunchedEffect
        }
        while (true) {
            delay(90)
            antsPhase = (antsPhase + 2.25f) % 18f
        }
    }
    val selectionPath = remember(editor.selectionMask, editor.docW, editor.docH) {
        val segments = editor.selectionOutlineSegments()
        if (segments.isEmpty()) null else Path().apply {
            var i = 0
            while (i + 3 < segments.size) {
                moveTo(segments[i], segments[i + 1])
                lineTo(segments[i + 2], segments[i + 3])
                i += 4
            }
        }
    }
    val transformBounds = remember(editor.tick, editor.activeIndex, editor.tool) {
        if (editor.tool == Tool.TRANSFORMAR || editor.tool == Tool.MOVER) {
            editor.activeContentBounds()
        } else null
    }
    val snapTargets = remember(editor.activeIndex, editor.tool, editor.layers.size) {
        if (editor.tool == Tool.TRANSFORMAR || editor.tool == Tool.MOVER) {
            val xs = mutableListOf(0f, editor.docW / 2f, editor.docW.toFloat())
            val ys = mutableListOf(0f, editor.docH / 2f, editor.docH.toFloat())
            editor.layersSnapshot().forEachIndexed { index, layer ->
                if (index != editor.activeIndex && layer.visible &&
                    !layer.isGroup && layer.adjustment == null
                ) {
                    val b = editor.contentBoundsOf(layer)
                    val fullCanvas = b.left <= 0f && b.top <= 0f &&
                        b.right >= editor.docW && b.bottom >= editor.docH
                    if (!fullCanvas) {
                        xs.addAll(listOf(b.left, (b.left + b.right) / 2f, b.right))
                        ys.addAll(listOf(b.top, (b.top + b.bottom) / 2f, b.bottom))
                    }
                }
            }
            xs to ys
        } else {
            emptyList<Float>() to emptyList<Float>()
        }
    }
    var baseWithoutActive by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(editor.tick, editor.activeIndex, editor.tool) {
        baseWithoutActive = if (
            editor.tool == Tool.TRANSFORMAR || editor.tool == Tool.MOVER
        ) {
            withContext(Dispatchers.Default) {
                runCatching {
                    val full = editor.renderWithoutActive()
                    val maxSide = max(full.width, full.height)
                    if (maxSide > 1400) {
                        val sc = 1400f / maxSide
                        Bitmap.createScaledBitmap(
                            full,
                            max(1, (full.width * sc).roundToInt()),
                            max(1, (full.height * sc).roundToInt()),
                            true
                        )
                    } else full
                }.getOrNull()
            }
        } else null
    }

    var baseWithoutText by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(editor.tick, editingTextIndex) {
        val idx = editingTextIndex
        baseWithoutText = if (idx != null) {
            withContext(Dispatchers.Default) {
                runCatching {
                    val full = editor.renderWithoutLayer(idx)
                    val maxSide = max(full.width, full.height)
                    if (maxSide > 1400) {
                        val sc = 1400f / maxSide
                        Bitmap.createScaledBitmap(
                            full,
                            max(1, (full.width * sc).roundToInt()),
                            max(1, (full.height * sc).roundToInt()),
                            true
                        )
                    } else full
                }.getOrNull()
            }
        } else null
    }

    val scaleState = rememberUpdatedState(scale)
    val originState = rememberUpdatedState(origin)
    val baseCenterState = rememberUpdatedState(
        Offset(
            rulerLeftInset + availableWidth / 2f,
            rulerTopInset + availableHeight / 2f
        )
    )
    val ellipseState = rememberUpdatedState(selectionEllipse)
    val aspectState = rememberUpdatedState(cropAspect)
    val cropCallbackState = rememberUpdatedState(onCropSelected)
    val textCallbackState = rememberUpdatedState(onTextTap)
    val replaceSmartCallbackState = rememberUpdatedState(onReplaceSmartPhoto)
    val toastState = rememberUpdatedState(toast)
    val transformState = rememberUpdatedState(transform)
    val boundsState = rememberUpdatedState(transformBounds)
    val editingTextState = rememberUpdatedState(editingTextIndex)
    val snapTargetsState = rememberUpdatedState(snapTargets)
    val canvasSurround = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) {
        Color(0xFFD9D9D9)
    } else {
        Color(0xFF1F1F1F)
    }
    val rulerBackground = MaterialTheme.colorScheme.surfaceContainerHigh
    val rulerTick = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(
        modifier = modifier
            .clipToBounds()
            .background(canvasSurround)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                fun clampDoc(p: Offset): Offset = Offset(
                    p.x.coerceIn(0f, editor.docW.toFloat()),
                    p.y.coerceIn(0f, editor.docH.toFloat())
                )
                fun screenToDoc(p: Offset): Offset {
                    val s = scaleState.value
                    val o = originState.value
                    var q = p
                    val rot = editor.canvasRotation
                    if (rot != 0f) {
                        val cx = o.x + editor.docW * s / 2f
                        val cy = o.y + editor.docH * s / 2f
                        val rad = Math.toRadians(-rot.toDouble())
                        val dx = p.x - cx
                        val dy = p.y - cy
                        q = Offset(
                            cx + (dx * cos(rad) - dy * sin(rad)).toFloat(),
                            cy + (dx * sin(rad) + dy * cos(rad)).toFloat()
                        )
                    }
                    return Offset((q.x - o.x) / s, (q.y - o.y) / s)
                }
                fun docToScreenPoint(p: Offset): Offset =
                    originState.value + p * scaleState.value
                fun transformedPoint(p: Offset): Offset {
                    val t = transformState.value
                    val cx = editor.docW / 2f
                    val cy = editor.docH / 2f
                    val rad = Math.toRadians(t.rotation.toDouble())
                    val dx = (p.x - cx) * t.scaleX / 100f
                    val dy = (p.y - cy) * t.scaleY / 100f
                    return Offset(
                        cx + t.offsetX + (dx * cos(rad) - dy * sin(rad)).toFloat(),
                        cy + t.offsetY + (dx * sin(rad) + dy * cos(rad)).toFloat()
                    )
                }
                fun snapAngle(value: Float): Float {
                    val snapped = listOf(-180f, -135f, -90f, -45f, 0f, 45f, 90f, 135f, 180f)
                        .minByOrNull { abs(it - value) } ?: value
                    return if (abs(snapped - value) <= 5f) snapped else value
                }
                fun snapAxis(
                    anchors: List<Float>,
                    targets: List<Float>,
                    threshold: Float
                ): Pair<Float, Float?> {
                    var bestDelta = 0f
                    var bestTarget: Float? = null
                    var bestDistance = threshold
                    for (anchor in anchors) {
                        for (target in targets) {
                            val distance = abs(target - anchor)
                            if (distance < bestDistance) {
                                bestDistance = distance
                                bestDelta = target - anchor
                                bestTarget = target
                            }
                        }
                    }
                    return bestDelta to bestTarget
                }
                fun constrainAspect(start: Offset, current: Offset): Offset {
                    val ratio = aspectState.value ?: return current
                    val dx = current.x - start.x
                    val dy = current.y - start.y
                    var w = abs(dx)
                    var h = w / ratio
                    if (h > abs(dy) && abs(dy) > 0f) {
                        h = abs(dy)
                        w = h * ratio
                    }
                    return Offset(
                        start.x + (if (dx < 0) -w else w),
                        start.y + (if (dy < 0) -h else h)
                    )
                }

                var lastTapTime = 0L
                var lastTapPos = Offset.Zero
                var smartTapTime = 0L
                var smartTapPos = Offset.Zero
                var smartTapIndex = -1
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tool = editor.tool
                        val downPos = down.position
                        val downDocRaw = screenToDoc(downPos)
                        val downDoc = clampDoc(downDocRaw)
                        var lastScreen = downPos
                        var moved = false
                        var pinch = false
                        var pinchTransforms = false
                        var transformDragBaseDoc = downDocRaw
                        var prevCentroid: Offset? = null
                        var prevDistance = 0f
                        var prevAngle = 0f
                        var pinchRotationAccum = 0f
                        var pinchRotating = false
                        var handleMode = 0
                        var handleStartScaleX = transformState.value.scaleX
                        var handleStartScaleY = transformState.value.scaleY
                        var handleStartRotation = transformState.value.rotation
                        var handleStartOffsetX = transformState.value.offsetX
                        var handleStartOffsetY = transformState.value.offsetY
                        var handleStartDist = 1f
                        var handleStartAngle = 0f
                        var guideAxis = -1
                        var guideIndex = -1
                        if (!editor.guidesLocked) {
                            if (editor.showRulers &&
                                downPos.y >= rulerTopPx &&
                                downPos.y < rulerTopPx + rulerSizePx &&
                                downPos.x >= rulerSizePx
                            ) {
                                editor.guidesY.add(downDocRaw.y.coerceIn(0f, editor.docH.toFloat()))
                                guideAxis = 1
                                guideIndex = editor.guidesY.lastIndex
                            } else if (editor.showRulers &&
                                downPos.x < rulerSizePx &&
                                downPos.y >= rulerTopPx + rulerSizePx
                            ) {
                                editor.guidesX.add(downDocRaw.x.coerceIn(0f, editor.docW.toFloat()))
                                guideAxis = 0
                                guideIndex = editor.guidesX.lastIndex
                            } else {
                                val thresholdDoc = if (tool == Tool.NAVEGAR) {
                                    18f / max(0.01f, scaleState.value)
                                } else -1f
                                val nearX = editor.guidesX.indexOfFirst {
                                    abs(it - downDocRaw.x) < thresholdDoc
                                }
                                val nearY = editor.guidesY.indexOfFirst {
                                    abs(it - downDocRaw.y) < thresholdDoc
                                }
                                if (nearX >= 0) {
                                    guideAxis = 0; guideIndex = nearX
                                } else if (nearY >= 0) {
                                    guideAxis = 1; guideIndex = nearY
                                }
                            }
                        }
                        val textIdx = editingTextState.value
                        val textInfo = textIdx?.let {
                            editor.layers.getOrNull(it)?.textInfo
                        }
                        if (textIdx != null && textInfo != null) {
                            val tb = editor.textBounds(textInfo)
                            val tc = Offset(textInfo.x, textInfo.y)
                            fun rotPt(p: Offset): Offset {
                                val rad = Math.toRadians(textInfo.rotation.toDouble())
                                val dx = p.x - tc.x
                                val dy = p.y - tc.y
                                return Offset(
                                    tc.x + (dx * cos(rad) - dy * sin(rad)).toFloat(),
                                    tc.y + (dx * sin(rad) + dy * cos(rad)).toFloat()
                                )
                            }
                            val tCorners = listOf(
                                Offset(tb.left, tb.top), Offset(tb.right, tb.top),
                                Offset(tb.right, tb.bottom), Offset(tb.left, tb.bottom)
                            ).map { rotPt(it) }
                            val tEdgesX = listOf(
                                rotPt(Offset(tb.left, tc.y)),
                                rotPt(Offset(tb.right, tc.y))
                            )
                            val tEdgesY = listOf(
                                rotPt(Offset(tc.x, tb.top)),
                                rotPt(Offset(tc.x, tb.bottom))
                            )
                            val topMidT = tEdgesY[0]
                            val outT = topMidT - tc
                            val outLenT = max(1f, outT.getDistance())
                            val rotHandleT = topMidT +
                                outT / outLenT * (52f / max(0.01f, scaleState.value))
                            val thT = 44f / max(0.01f, scaleState.value)
                            val tMode = when {
                                (downDocRaw - rotHandleT).getDistance() < thT -> 2
                                tCorners.any {
                                    (downDocRaw - it).getDistance() < thT
                                } -> 1
                                tEdgesX.any {
                                    (downDocRaw - it).getDistance() < thT
                                } -> 3
                                tEdgesY.any {
                                    (downDocRaw - it).getDistance() < thT
                                } -> 4
                                downDocRaw.x in tb.left..tb.right &&
                                    downDocRaw.y in tb.top..tb.bottom -> 5
                                else -> 0
                            }
                            if (tMode != 0) {
                                editor.beginTextTransform()
                                editor.textTransforming = true
                                val startInfo = textInfo.copy()
                                val startDist = max(
                                    1f, (downDocRaw - tc).getDistance()
                                )
                                val startAngle = Math.toDegrees(
                                    atan2(
                                        (downDocRaw.y - tc.y).toDouble(),
                                        (downDocRaw.x - tc.x).toDouble()
                                    )
                                ).toFloat()
                                var lastDoc = downDocRaw
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull()
                                        ?: break
                                    val curDoc = screenToDoc(change.position)
                                    when (tMode) {
                                        5 -> editor.applyTextTransform(textIdx) {
                                            it.x += curDoc.x - lastDoc.x
                                            it.y += curDoc.y - lastDoc.y
                                            if (editor.snapEnabled) {
                                                if (abs(it.x - editor.docW / 2f) <
                                                    editor.docW * 0.02f
                                                ) it.x = editor.docW / 2f
                                                if (abs(it.y - editor.docH / 2f) <
                                                    editor.docH * 0.02f
                                                ) it.y = editor.docH / 2f
                                            }
                                        }
                                        1 -> {
                                            val factor = max(
                                                1f, (curDoc - tc).getDistance()
                                            ) / startDist
                                            editor.applyTextTransform(textIdx) {
                                                it.scaleX = (startInfo.scaleX * factor)
                                                    .coerceIn(5f, 1000f)
                                                it.scaleY = (startInfo.scaleY * factor)
                                                    .coerceIn(5f, 1000f)
                                            }
                                        }
                                        3 -> {
                                            val factor = max(
                                                1f, abs(curDoc.x - tc.x)
                                            ) / max(1f, abs(downDocRaw.x - tc.x))
                                            editor.applyTextTransform(textIdx) {
                                                it.scaleX = (startInfo.scaleX * factor)
                                                    .coerceIn(5f, 1000f)
                                            }
                                        }
                                        4 -> {
                                            val factor = max(
                                                1f, abs(curDoc.y - tc.y)
                                            ) / max(1f, abs(downDocRaw.y - tc.y))
                                            editor.applyTextTransform(textIdx) {
                                                it.scaleY = (startInfo.scaleY * factor)
                                                    .coerceIn(5f, 1000f)
                                            }
                                        }
                                        2 -> {
                                            val angle = Math.toDegrees(
                                                atan2(
                                                    (curDoc.y - tc.y).toDouble(),
                                                    (curDoc.x - tc.x).toDouble()
                                                )
                                            ).toFloat()
                                            var rot = startInfo.rotation +
                                                (angle - startAngle)
                                            while (rot > 180f) rot -= 360f
                                            while (rot < -180f) rot += 360f
                                            if (editor.snapEnabled) {
                                                val snapped = listOf(
                                                    -180f, -135f, -90f, -45f, 0f,
                                                    45f, 90f, 135f, 180f
                                                ).minByOrNull { abs(it - rot) }
                                                if (snapped != null &&
                                                    abs(snapped - rot) <= 5f
                                                ) rot = snapped
                                            }
                                            editor.applyTextTransform(textIdx) {
                                                it.rotation = rot
                                            }
                                        }
                                    }
                                    lastDoc = curDoc
                                    change.consume()
                                    if (!change.pressed) break
                                }
                                editor.endTextTransform(textIdx)
                                editor.textTransforming = false
                                continue
                            }
                        }
                        pointerDoc = downDoc
                        if (tool == Tool.TRANSFORMAR) {
                            val b = boundsState.value
                            if (b != null) {
                                val t = transformState.value
                                val center = Offset(
                                    editor.docW / 2f + t.offsetX,
                                    editor.docH / 2f + t.offsetY
                                )
                                val corners = listOf(
                                    Offset(b.left, b.top), Offset(b.right, b.top),
                                    Offset(b.right, b.bottom), Offset(b.left, b.bottom)
                                ).map { transformedPoint(it) }
                                val edgesX = listOf(
                                    transformedPoint(Offset(b.left, (b.top + b.bottom) / 2f)),
                                    transformedPoint(Offset(b.right, (b.top + b.bottom) / 2f))
                                )
                                val edgesY = listOf(
                                    transformedPoint(Offset((b.left + b.right) / 2f, b.top)),
                                    transformedPoint(Offset((b.left + b.right) / 2f, b.bottom))
                                )
                                val topMid = edgesY[0]
                                val outDir = topMid - center
                                val outLen = max(1f, outDir.getDistance())
                                val rotateHandle = topMid +
                                    outDir / outLen * (52f / max(0.01f, scaleState.value))
                                val threshold = 44f / max(0.01f, scaleState.value)
                                val minX = corners.minOf { it.x }
                                val maxX = corners.maxOf { it.x }
                                val minY = corners.minOf { it.y }
                                val maxY = corners.maxOf { it.y }
                                when {
                                    (downDocRaw - rotateHandle).getDistance() < threshold -> {
                                        handleMode = 2
                                        handleStartAngle = Math.toDegrees(
                                            atan2(
                                                (downDocRaw.y - center.y).toDouble(),
                                                (downDocRaw.x - center.x).toDouble()
                                            )
                                        ).toFloat()
                                    }
                                    corners.any {
                                        (downDocRaw - it).getDistance() < threshold
                                    } -> {
                                        handleMode = 1
                                        handleStartDist = max(
                                            1f, (downDocRaw - center).getDistance()
                                        )
                                    }
                                    edgesX.any {
                                        (downDocRaw - it).getDistance() < threshold
                                    } -> {
                                        handleMode = 3
                                        handleStartDist = max(1f, abs(downDocRaw.x - center.x))
                                    }
                                    edgesY.any {
                                        (downDocRaw - it).getDistance() < threshold
                                    } -> {
                                        handleMode = 4
                                        handleStartDist = max(1f, abs(downDocRaw.y - center.y))
                                    }
                                    run {
                                        var inside = false
                                        var j = corners.lastIndex
                                        for (i in corners.indices) {
                                            val a = corners[i]
                                            val b = corners[j]
                                            if ((a.y > downDocRaw.y) != (b.y > downDocRaw.y) &&
                                                downDocRaw.x < (b.x - a.x) *
                                                (downDocRaw.y - a.y) / (b.y - a.y) + a.x
                                            ) inside = !inside
                                            j = i
                                        }
                                        inside
                                    } -> handleMode = 5
                                }
                                handleStartScaleX = t.scaleX
                                handleStartScaleY = t.scaleY
                                handleStartRotation = t.rotation
                                handleStartOffsetX = t.offsetX
                                handleStartOffsetY = t.offsetY
                                if (editor.active?.locked == true &&
                                    handleMode != 0
                                ) {
                                    handleMode = -1
                                    toastState.value("Camada bloqueada")
                                }
                            }
                        }
                        if (tool == Tool.CONTA_GOTAS) {
                            loupeColor = editor.sampleAverageColor(
                                downDoc.x.roundToInt().coerceIn(0, max(0, editor.docW - 1)),
                                downDoc.y.roundToInt().coerceIn(0, max(0, editor.docH - 1))
                            )
                        }
                        if (tool == Tool.MOVER &&
                            editor.autoSelectLayer && handleMode == 0 &&
                            transformState.value.isIdentity
                        ) {
                            editor.pickLayerAt(
                                downDoc.x.roundToInt(), downDoc.y.roundToInt()
                            )?.let { picked ->
                                if (picked != editor.activeIndex) {
                                    transformState.value.reset()
                                    editor.activeIndex = picked
                                    editor.paintOnMask = false
                                    editor.refresh()
                                    toastState.value(
                                        tr("Camada: ") +
                                            tr(editor.layers[picked].name)
                                    )
                                }
                            }
                        }
                        val cloneSetting = tool == Tool.CLONE &&
                            (editor.settingCloneSource || editor.cloneSource == null)

                        points.clear()
                        dragStart = downDoc
                        dragCurrent = downDoc
                        moveOffset = Offset.Zero
                        var penAnchorIndex = -1
                        if (tool == Tool.POLIGONO) {
                            val first = editor.polygonPoints.firstOrNull()
                            val last = editor.polygonPoints.lastOrNull()
                            val threshold = 32f / max(0.01f, scaleState.value)
                            val nowMs = System.currentTimeMillis()
                            val doubleTap = last != null &&
                                editor.polygonPoints.size >= 3 &&
                                nowMs - lastTapTime < 420L &&
                                abs(last.first - downDoc.x) < threshold &&
                                abs(last.second - downDoc.y) < threshold
                            if (doubleTap || (first != null &&
                                    editor.polygonPoints.size >= 3 &&
                                    abs(first.first - downDoc.x) < threshold &&
                                    abs(first.second - downDoc.y) < threshold)
                            ) {
                                editor.setSelectionPolygon(editor.polygonPoints.toList())
                                editor.polygonPoints.clear()
                                lastTapTime = 0L
                            } else {
                                editor.polygonPoints.add(downDoc.x to downDoc.y)
                                lastTapTime = nowMs
                            }
                        }
                        if (tool == Tool.CANETA) {
                            val threshold = 28f / max(0.01f, scaleState.value)
                            val nearIndex = editor.penAnchors.indexOfFirst {
                                abs(it.x - downDoc.x) < threshold &&
                                    abs(it.y - downDoc.y) < threshold
                            }
                            if (nearIndex == 0 && editor.penAnchors.size >= 3) {
                                editor.penClosed = true
                                penAnchorIndex = 0
                            } else if (nearIndex >= 0) {
                                penAnchorIndex = nearIndex
                            } else {
                                editor.penAnchors.add(PenAnchor(downDoc.x, downDoc.y))
                                penAnchorIndex = editor.penAnchors.lastIndex
                            }
                        }
                        when (tool) {
                            Tool.PINCEL, Tool.BORRACHA, Tool.BORRAO, Tool.CORRECAO, Tool.DEFORMAR -> points.add(downDoc)
                            Tool.CLONE -> if (!cloneSetting) points.add(downDoc)
                            Tool.LACO -> points.add(downDoc)
                            else -> Unit
                        }

                        var finished = false
                        while (!finished) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            pressed.firstOrNull()?.let { change ->
                                editor.stylusPressure =
                                    if (change.type ==
                                        androidx.compose.ui.input.pointer
                                            .PointerType.Stylus ||
                                        change.type ==
                                        androidx.compose.ui.input.pointer
                                            .PointerType.Eraser
                                    ) change.pressure else 0f
                            }
                            if (editor.showTouchIndicator) {
                                val nowMs = System.currentTimeMillis()
                                for (change in event.changes) {
                                    if (!change.pressed &&
                                        touchPoints.any {
                                            it.id == change.id.value &&
                                                it.releasedAt == 0L
                                        }
                                    ) {
                                        touchRipples.add(
                                            change.position to nowMs
                                        )
                                    }
                                }
                                updateTouchMarks(
                                    touchPoints, event.changes, nowMs
                                )
                            }
                            when {
                                pressed.size >= 2 -> {
                                    if (!pinch) {
                                        pinch = true
                                        pinchTransforms =
                                            tool == Tool.TRANSFORMAR &&
                                                handleMode in 1..5
                                        points.clear()
                                        dragStart = null
                                        dragCurrent = null
                                        moveOffset = Offset.Zero
                                    }
                                    val p0 = pressed[0].position
                                    val p1 = pressed[1].position
                                    val centroid = Offset(
                                        (p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f
                                    )
                                    val distance = (p1 - p0).getDistance()
                                    val angle = Math.toDegrees(
                                        atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())
                                    ).toFloat()
                                    val pc = prevCentroid
                                    if (pc != null && prevDistance > 0f && distance > 0f &&
                                        (centroid - pc).getDistance() < 160f
                                    ) {
                                        val factor = (distance / prevDistance)
                                            .coerceIn(0.82f, 1.22f)
                                        if (pinchTransforms) {
                                            val t = transformState.value
                                            t.scaleX = (t.scaleX * factor)
                                                .coerceIn(-1000f, 1000f)
                                            t.scaleY = (t.scaleY * factor)
                                                .coerceIn(-1000f, 1000f)
                                            var pinchDelta = angle - prevAngle
                                            if (pinchDelta > 180f) pinchDelta -= 360f
                                            if (pinchDelta < -180f) pinchDelta += 360f
                                            if (abs(pinchDelta) < 30f) {
                                                t.rotation = snapAngle(
                                                    (t.rotation + pinchDelta
                                                        .coerceIn(-12f, 12f))
                                                        .coerceIn(-180f, 180f)
                                                )
                                            }
                                            val viewRad = Math.toRadians(
                                                -editor.canvasRotation.toDouble()
                                            )
                                            val rawDx = centroid.x - pc.x
                                            val rawDy = centroid.y - pc.y
                                            val docDx = (rawDx * cos(viewRad) -
                                                rawDy * sin(viewRad)).toFloat()
                                            val docDy = (rawDx * sin(viewRad) +
                                                rawDy * cos(viewRad)).toFloat()
                                            t.offsetX += docDx /
                                                max(0.01f, scaleState.value)
                                            t.offsetY += docDy /
                                                max(0.01f, scaleState.value)
                                        } else if (handleMode != -1) {
                                            val oldZoom = editor.zoom
                                            val newZoom = (oldZoom * factor)
                                                .coerceIn(0.3f, 12f)
                                            val appliedFactor = newZoom / oldZoom
                                            val centerX = baseCenterState.value.x
                                            val centerY = baseCenterState.value.y
                                            val oldScale = max(0.01f, scaleState.value)
                                            val newScale = oldScale * appliedFactor
                                            val docPoint = screenToDoc(pc)
                                            editor.zoom = newZoom
                                            val rotRad = Math.toRadians(
                                                editor.canvasRotation.toDouble()
                                            )
                                            val relX = (docPoint.x -
                                                editor.docW / 2f) * newScale
                                            val relY = (docPoint.y -
                                                editor.docH / 2f) * newScale
                                            val rotX = (relX * cos(rotRad) -
                                                relY * sin(rotRad)).toFloat()
                                            val rotY = (relX * sin(rotRad) +
                                                relY * cos(rotRad)).toFloat()
                                            editor.panX = centroid.x - rotX - centerX
                                            editor.panY = centroid.y - rotY - centerY
                                            val docPxW = editor.docW * newScale
                                            val docPxH = editor.docH * newScale
                                            editor.panX = editor.panX.coerceIn(
                                                -(docPxW / 2f + size.width * 0.35f),
                                                docPxW / 2f + size.width * 0.35f
                                            )
                                            editor.panY = editor.panY.coerceIn(
                                                -(docPxH / 2f + size.height * 0.35f),
                                                docPxH / 2f + size.height * 0.35f
                                            )
                                            var delta = angle - prevAngle
                                            if (delta > 180f) delta -= 360f
                                            if (delta < -180f) delta += 360f
                                            if (abs(delta) < 30f) {
                                                pinchRotationAccum += delta
                                                if (!pinchRotating &&
                                                    abs(pinchRotationAccum) > 6f
                                                ) pinchRotating = true
                                                if (pinchRotating) {
                                                    val next = (editor.canvasRotation +
                                                        delta.coerceIn(-12f, 12f))
                                                        .coerceIn(-180f, 180f)
                                                    editor.canvasRotation =
                                                        if (abs(next) < 3f) 0f else next
                                                }
                                            }
                                        }
                                    }
                                    prevCentroid = centroid
                                    prevDistance = distance
                                    prevAngle = angle
                                }
                                pressed.size == 1 && pinch -> {
                                    val pos = pressed[0].position
                                    if (prevCentroid != null) {
                                        prevCentroid = null
                                        prevDistance = 0f
                                        lastScreen = pos
                                        if (pinchTransforms) {
                                            pinch = false
                                            pinchTransforms = false
                                            handleMode = 5
                                            transformDragBaseDoc =
                                                screenToDoc(pos)
                                            handleStartOffsetX =
                                                transformState.value.offsetX
                                            handleStartOffsetY =
                                                transformState.value.offsetY
                                        }
                                    } else if (!pinchTransforms && handleMode != -1) {
                                        val docPxW =
                                            editor.docW * scaleState.value
                                        val docPxH =
                                            editor.docH * scaleState.value
                                        editor.panX = (editor.panX +
                                            pos.x - lastScreen.x).coerceIn(
                                            -(docPxW / 2f + size.width * 0.35f),
                                            docPxW / 2f + size.width * 0.35f
                                        )
                                        editor.panY = (editor.panY +
                                            pos.y - lastScreen.y).coerceIn(
                                            -(docPxH / 2f + size.height * 0.35f),
                                            docPxH / 2f + size.height * 0.35f
                                        )
                                        lastScreen = pos
                                    }
                                    moved = true
                                }
                                pressed.size == 1 && !pinch -> {
                                    val pos = pressed[0].position
                                    if (guideAxis >= 0) {
                                        val docPos = screenToDoc(pos)
                                        if (guideAxis == 0 &&
                                            guideIndex in editor.guidesX.indices
                                        ) {
                                            editor.guidesX[guideIndex] = docPos.x
                                        } else if (guideAxis == 1 &&
                                            guideIndex in editor.guidesY.indices
                                        ) {
                                            editor.guidesY[guideIndex] = docPos.y
                                        }
                                    }
                                    if ((pos - downPos).getDistance() > 14f) moved = true
                                    val docRaw = screenToDoc(pos)
                                    val doc = clampDoc(docRaw)
                                    pointerDoc = doc
                                    if (tool == Tool.TRANSFORMAR && handleMode != 0) {
                                        val t = transformState.value
                                        val center = Offset(
                                            editor.docW / 2f + handleStartOffsetX,
                                            editor.docH / 2f + handleStartOffsetY
                                        )
                                        when (handleMode) {
                                            1 -> {
                                                val dist = max(
                                                    1f, (docRaw - center).getDistance()
                                                )
                                                val factor = dist / handleStartDist
                                                t.scaleX = (handleStartScaleX * factor)
                                                    .coerceIn(-1000f, 1000f)
                                                t.scaleY = (handleStartScaleY * factor)
                                                    .coerceIn(-1000f, 1000f)
                                            }
                                            2 -> {
                                                val angle = Math.toDegrees(
                                                    atan2(
                                                        (docRaw.y - center.y).toDouble(),
                                                        (docRaw.x - center.x).toDouble()
                                                    )
                                                ).toFloat()
                                                var delta = angle - handleStartAngle
                                                if (delta > 180f) delta -= 360f
                                                if (delta < -180f) delta += 360f
                                                t.rotation = snapAngle(
                                                    (handleStartRotation + delta)
                                                        .coerceIn(-180f, 180f)
                                                )
                                            }
                                            3 -> {
                                                val dist = max(1f, abs(docRaw.x - center.x))
                                                t.scaleX = (handleStartScaleX *
                                                    dist / handleStartDist)
                                                    .coerceIn(-1000f, 1000f)
                                            }
                                            4 -> {
                                                val dist = max(1f, abs(docRaw.y - center.y))
                                                t.scaleY = (handleStartScaleY *
                                                    dist / handleStartDist)
                                                    .coerceIn(-1000f, 1000f)
                                            }
                                            5 -> {
                                                var newX = handleStartOffsetX +
                                                    (docRaw.x - transformDragBaseDoc.x)
                                                var newY = handleStartOffsetY +
                                                    (docRaw.y - transformDragBaseDoc.y)
                                                if (editor.snapEnabled) {
                                                    val threshold =
                                                        editor.snapDistance.coerceIn(2f, 40f) /
                                                            max(0.01f, scaleState.value)
                                                    val b = boundsState.value
                                                    val centerX = editor.docW / 2f + newX
                                                    val centerY = editor.docH / 2f + newY
                                                    val rad = Math.toRadians(
                                                        t.rotation.toDouble()
                                                    )
                                                    val halfW = if (b == null) 0f else (
                                                        abs(b.width() * t.scaleX / 100f *
                                                            cos(rad).toFloat()) +
                                                            abs(b.height() * t.scaleY / 100f *
                                                                sin(rad).toFloat())
                                                        ) / 2f
                                                    val halfH = if (b == null) 0f else (
                                                        abs(b.width() * t.scaleX / 100f *
                                                            sin(rad).toFloat()) +
                                                            abs(b.height() * t.scaleY / 100f *
                                                                cos(rad).toFloat())
                                                        ) / 2f
                                                    val (deltaX, guideX) = snapAxis(
                                                        listOf(
                                                            centerX - halfW, centerX,
                                                            centerX + halfW
                                                        ),
                                                        snapTargetsState.value.first +
                                                            editor.guidesX,
                                                        threshold
                                                    )
                                                    val (deltaY, guideY) = snapAxis(
                                                        listOf(
                                                            centerY - halfH, centerY,
                                                            centerY + halfH
                                                        ),
                                                        snapTargetsState.value.second +
                                                            editor.guidesY,
                                                        threshold
                                                    )
                                                    newX += deltaX
                                                    newY += deltaY
                                                    editor.snapGuideX = guideX
                                                    editor.snapGuideY = guideY
                                                } else {
                                                    editor.snapGuideX = null
                                                    editor.snapGuideY = null
                                                }
                                                t.offsetX = newX
                                                t.offsetY = newY
                                            }
                                        }
                                    }
                                    if (tool == Tool.CONTA_GOTAS) {
                                        loupeColor = editor.sampleAverageColor(
                                            doc.x.roundToInt()
                                                .coerceIn(0, max(0, editor.docW - 1)),
                                            doc.y.roundToInt()
                                                .coerceIn(0, max(0, editor.docH - 1))
                                        )
                                    }
                                    when (tool) {
                                        Tool.PINCEL, Tool.BORRACHA, Tool.BORRAO,
                                        Tool.CORRECAO, Tool.DEFORMAR -> {
                                            val last = points.lastOrNull()
                                            if (last == null ||
                                                (doc - last).getDistance() >=
                                                max(1f, editor.brushSize * 0.08f)
                                            ) points.add(doc)
                                        }
                                        Tool.CLONE -> if (!cloneSetting) {
                                            val last = points.lastOrNull()
                                            if (last == null ||
                                                (doc - last).getDistance() >=
                                                max(1f, editor.brushSize * 0.08f)
                                            ) points.add(doc)
                                        }
                                        Tool.LACO -> {
                                            val last = points.lastOrNull()
                                            if (last == null ||
                                                (doc - last).getDistance() >= 2f
                                            ) points.add(doc)
                                        }
                                        Tool.GRADIENTE, Tool.SELECAO ->
                                            dragCurrent = doc
                                        Tool.FORMA -> {
                                            var dx = doc.x - downDoc.x
                                            var dy = doc.y - downDoc.y
                                            if (editor.shapeWidth > 0) {
                                                dx = editor.shapeWidth.toFloat() *
                                                    if (dx < 0) -1f else 1f
                                            }
                                            if (editor.shapeHeight > 0) {
                                                dy = editor.shapeHeight.toFloat() *
                                                    if (dy < 0) -1f else 1f
                                            }
                                            if (editor.shapeLockAspect &&
                                                editor.shapeKind != ShapeKind.LINHA &&
                                                editor.shapeWidth == 0 &&
                                                editor.shapeHeight == 0
                                            ) {
                                                val side = max(abs(dx), abs(dy))
                                                dx = side * if (dx < 0) -1f else 1f
                                                dy = side * if (dy < 0) -1f else 1f
                                            }
                                            if (editor.shapeFromCenter) {
                                                dragStart = Offset(
                                                    downDoc.x - dx, downDoc.y - dy
                                                )
                                                dragCurrent = Offset(
                                                    downDoc.x + dx, downDoc.y + dy
                                                )
                                            } else {
                                                dragStart = downDoc
                                                dragCurrent = Offset(
                                                    downDoc.x + dx, downDoc.y + dy
                                                )
                                            }
                                        }
                                        Tool.CORTAR ->
                                            dragCurrent = clampDoc(
                                                constrainAspect(downDoc, doc)
                                            )
                                        Tool.MOVER -> {
                                            var proposed = docRaw - downDocRaw
                                            val b = boundsState.value
                                            if (editor.snapEnabled && b != null) {
                                                val threshold =
                                                    editor.snapDistance.coerceIn(2f, 40f) /
                                                        max(0.01f, scaleState.value)
                                                val (deltaX, guideX) = snapAxis(
                                                    listOf(
                                                        b.left + proposed.x,
                                                        (b.left + b.right) / 2f + proposed.x,
                                                        b.right + proposed.x
                                                    ),
                                                    snapTargetsState.value.first +
                                                        editor.guidesX,
                                                    threshold
                                                )
                                                val (deltaY, guideY) = snapAxis(
                                                    listOf(
                                                        b.top + proposed.y,
                                                        (b.top + b.bottom) / 2f + proposed.y,
                                                        b.bottom + proposed.y
                                                    ),
                                                    snapTargetsState.value.second +
                                                        editor.guidesY,
                                                    threshold
                                                )
                                                proposed = Offset(
                                                    proposed.x + deltaX,
                                                    proposed.y + deltaY
                                                )
                                                editor.snapGuideX = guideX
                                                editor.snapGuideY = guideY
                                            } else {
                                                editor.snapGuideX = null
                                                editor.snapGuideY = null
                                            }
                                            moveOffset = proposed
                                        }
                                        Tool.TRANSFORMAR, Tool.NAVEGAR -> {
                                            if (tool == Tool.NAVEGAR ||
                                                (handleMode == 0 && guideAxis < 0)
                                            ) {
                                                val docPxW =
                                                    editor.docW * scaleState.value
                                                val docPxH =
                                                    editor.docH * scaleState.value
                                                editor.panX = (editor.panX +
                                                    pos.x - lastScreen.x).coerceIn(
                                                    -(docPxW / 2f +
                                                        size.width * 0.35f),
                                                    docPxW / 2f +
                                                        size.width * 0.35f
                                                )
                                                editor.panY = (editor.panY +
                                                    pos.y - lastScreen.y).coerceIn(
                                                    -(docPxH / 2f +
                                                        size.height * 0.35f),
                                                    docPxH / 2f +
                                                        size.height * 0.35f
                                                )
                                            }
                                        }
                                        Tool.CANETA -> {
                                            if (penAnchorIndex in editor.penAnchors.indices) {
                                                val anchor =
                                                    editor.penAnchors[penAnchorIndex]
                                                if (moved) {
                                                    anchor.outX = docRaw.x
                                                    anchor.outY = docRaw.y
                                                    anchor.inX =
                                                        anchor.x - (docRaw.x - anchor.x)
                                                    anchor.inY =
                                                        anchor.y - (docRaw.y - anchor.y)
                                                    editor.refresh()
                                                }
                                            }
                                        }
                                        else -> Unit
                                    }
                                    lastScreen = pos
                                }
                                pressed.isEmpty() -> {
                                    val up = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    val duration = (up?.uptimeMillis ?: down.uptimeMillis) -
                                        down.uptimeMillis
                                    val isTap = !moved
                                    val smartPicked = if (
                                        isTap && !pinch && tool in listOf(
                                            Tool.MOVER, Tool.TRANSFORMAR,
                                            Tool.NAVEGAR
                                        )
                                    ) editor.pickLayerAt(
                                        downDoc.x.roundToInt(),
                                        downDoc.y.roundToInt()
                                    )?.takeIf { idx ->
                                        editor.layers.getOrNull(idx)
                                            ?.smartSource != null
                                    } else null
                                    val smartDoubleTap = smartPicked != null &&
                                        smartPicked == smartTapIndex &&
                                        (up?.uptimeMillis ?: 0L) -
                                            smartTapTime < 450L &&
                                        (downPos - smartTapPos)
                                            .getDistance() < 90f
                                    if (smartPicked != null) {
                                        smartTapTime = up?.uptimeMillis ?: 0L
                                        smartTapPos = downPos
                                        smartTapIndex = smartPicked
                                    }
                                    if (smartDoubleTap && smartPicked != null) {
                                        editor.activeIndex = smartPicked
                                        editor.paintOnMask = false
                                        editor.tool = Tool.TRANSFORMAR
                                        editor.refresh()
                                        smartTapTime = 0L
                                        smartTapIndex = -1
                                        replaceSmartCallbackState.value()
                                    } else if (!pinch && isTap &&
                                        tool == Tool.TRANSFORMAR &&
                                        handleMode == 0 &&
                                        editor.autoSelectLayer &&
                                        transformState.value.isIdentity
                                    ) {
                                        editor.pickLayerAt(
                                            downDoc.x.roundToInt(),
                                            downDoc.y.roundToInt()
                                        )?.let { picked ->
                                            if (picked != editor.activeIndex) {
                                                transformState.value.reset()
                                                editor.activeIndex = picked
                                                editor.paintOnMask = false
                                                editor.refresh()
                                                toastState.value(
                                                    tr("Camada: ") +
                                                        tr(editor.layers[picked].name)
                                                )
                                            }
                                        }
                                    } else if (guideAxis >= 0) {
                                        if (guideAxis == 0 &&
                                            guideIndex in editor.guidesX.indices &&
                                            (editor.guidesX[guideIndex] < 0f ||
                                                editor.guidesX[guideIndex] > editor.docW)
                                        ) editor.guidesX.removeAt(guideIndex)
                                        if (guideAxis == 1 &&
                                            guideIndex in editor.guidesY.indices &&
                                            (editor.guidesY[guideIndex] < 0f ||
                                                editor.guidesY[guideIndex] > editor.docH)
                                        ) editor.guidesY.removeAt(guideIndex)
                                        editor.isDirty = true
                                    } else if (!pinch && editor.autoSelectLayer &&
                                        !moved && duration >= 550 &&
                                        tool !in listOf(
                                            Tool.MOVER, Tool.TRANSFORMAR, Tool.TEXTO,
                                            Tool.CONTA_GOTAS, Tool.CLONE, Tool.POLIGONO,
                                            Tool.CANETA, Tool.NAVEGAR, Tool.PINCEL,
                                            Tool.BORRACHA, Tool.BORRAO, Tool.CORRECAO,
                                            Tool.DEFORMAR, Tool.PREENCHER, Tool.VARINHA,
                                            Tool.GRADIENTE, Tool.FORMA
                                        ) &&
                                        editor.pickLayerAt(
                                            downDoc.x.roundToInt(),
                                            downDoc.y.roundToInt()
                                        ) != null
                                    ) {
                                        val picked = editor.pickLayerAt(
                                            downDoc.x.roundToInt(),
                                            downDoc.y.roundToInt()
                                        )!!
                                        editor.activeIndex = picked
                                        editor.paintOnMask = false
                                        if (editor.showTransformControls) {
                                            editor.tool = Tool.TRANSFORMAR
                                        } else editor.tool = Tool.TRANSFORMAR
                                        editor.refresh()
                                        toastState.value(
                                            tr("Camada selecionada: ") +
                                                tr(editor.layers[picked].name)
                                        )
                                    } else if (!pinch) {
                                        val start = dragStart ?: downDoc
                                        val current = dragCurrent ?: downDoc
                                        val pts = points.map { it.x to it.y }
                                        when (tool) {
                                            Tool.PINCEL ->
                                                if (pts.isNotEmpty())
                                                    editor.commitStroke(pts, false)
                                            Tool.BORRACHA ->
                                                if (pts.isNotEmpty())
                                                    editor.commitStroke(pts, true)
                                            Tool.BORRAO ->
                                                if (pts.isNotEmpty())
                                                    editor.commitSmudge(pts)
                                            Tool.CORRECAO ->
                                                if (pts.isNotEmpty())
                                                    editor.commitHealing(pts)
                                            Tool.DEFORMAR ->
                                                if (pts.size >= 2)
                                                    editor.commitLiquify(pts)
                                            Tool.CLONE -> when {
                                                cloneSetting -> if (isTap) {
                                                    editor.cloneSource = downDoc.x to downDoc.y
                                                    editor.settingCloneSource = false
                                                    toastState.value("Origem do clone definida")
                                                }
                                                isTap && duration >= 550 -> {
                                                    editor.cloneSource = null
                                                    editor.settingCloneSource = true
                                                    toastState.value(
                                                        "Toque para definir a nova origem do clone"
                                                    )
                                                }
                                                pts.isNotEmpty() -> editor.commitClone(pts)
                                            }
                                            Tool.FORMA -> if (
                                                (current - start).getDistance() > 2f
                                            ) editor.commitShape(
                                                start.x to start.y, current.x to current.y
                                            )
                                            Tool.GRADIENTE -> if (
                                                (current - start).getDistance() > 2f
                                            ) editor.commitGradient(
                                                start.x to start.y, current.x to current.y
                                            )
                                            Tool.SELECAO -> if (
                                                abs(current.x - start.x) > 2f &&
                                                abs(current.y - start.y) > 2f
                                            ) editor.setSelectionRect(
                                                min(start.x, current.x),
                                                min(start.y, current.y),
                                                max(start.x, current.x),
                                                max(start.y, current.y),
                                                ellipseState.value
                                            )
                                            Tool.LACO ->
                                                if (pts.size >= 3)
                                                    editor.setSelectionPolygon(pts)
                                            Tool.CORTAR -> if (
                                                abs(current.x - start.x) > 4f &&
                                                abs(current.y - start.y) > 4f
                                            ) cropCallbackState.value(start, current)
                                            Tool.TRANSFORMAR, Tool.POLIGONO,
                                            Tool.CANETA -> Unit
                                            Tool.MOVER ->
                                                if (moveOffset != Offset.Zero)
                                                    editor.moveActiveLayer(
                                                        moveOffset.x, moveOffset.y
                                                    )
                                            Tool.VARINHA -> if (isTap) editor.magicWand(
                                                downDoc.x.roundToInt()
                                                    .coerceIn(0, max(0, editor.docW - 1)),
                                                downDoc.y.roundToInt()
                                                    .coerceIn(0, max(0, editor.docH - 1))
                                            )
                                            Tool.PREENCHER -> if (isTap) editor.floodFill(
                                                downDoc.x.roundToInt()
                                                    .coerceIn(0, max(0, editor.docW - 1)),
                                                downDoc.y.roundToInt()
                                                    .coerceIn(0, max(0, editor.docH - 1))
                                            )
                                            Tool.CONTA_GOTAS -> {
                                                val sampled = loupeColor
                                                if (sampled != null) {
                                                    editor.setColor(sampled, editor.editingFg)
                                                    editor.refresh()
                                                    toastState.value("Cor capturada")
                                                }
                                            }
                                            Tool.TEXTO -> if (isTap) textCallbackState.value(downDoc)
                                            Tool.NAVEGAR -> if (isTap) {
                                                val now = up?.uptimeMillis ?: 0L
                                                if (now - lastTapTime < 380L &&
                                                    (downPos - lastTapPos).getDistance() < 80f
                                                ) {
                                                    if (editor.zoom > 1.05f) {
                                                        editor.zoom = 1f
                                                        editor.panX = 0f
                                                        editor.panY = 0f
                                                    } else {
                                                        editor.zoom = 2.5f
                                                        editor.panX =
                                                            (size.width / 2f - downPos.x) * 1.5f
                                                        editor.panY =
                                                            (size.height / 2f - downPos.y) * 1.5f
                                                    }
                                                    lastTapTime = 0L
                                                } else {
                                                    lastTapTime = now
                                                    lastTapPos = downPos
                                                }
                                            }
                                        }
                                    }
                                    points.clear()
                                    dragStart = null
                                    dragCurrent = null
                                    moveOffset = Offset.Zero
                                    pointerDoc = null
                                    loupeColor = null
                                    editor.snapGuideX = null
                                    editor.snapGuideY = null
                                    finished = true
                                }
                                else -> Unit
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
    ) {
        val docWpx = editor.docW * scale
        val docHpx = editor.docH * scale
        val imgOrigin = origin

        clipRect(
            left = rulerLeftInset,
            top = rulerTopInset,
            right = size.width,
            bottom = size.height
        ) {
        drawRect(canvasSurround, Offset.Zero, size)
        rotate(editor.canvasRotation, origin + Offset(docWpx / 2f, docHpx / 2f)) {
        clipRect(origin.x, origin.y, origin.x + docWpx, origin.y + docHpx) {
            drawRect(
                color = Color(0xFFCCCCCC),
                topLeft = origin,
                size = Size(docWpx, docHpx)
            )
            val cell = 16f
            val pivot = origin + Offset(docWpx / 2f, docHpx / 2f)
            val invRad = Math.toRadians(-editor.canvasRotation.toDouble())
            val corners = listOf(
                Offset.Zero, Offset(size.width, 0f),
                Offset(0f, size.height), Offset(size.width, size.height)
            ).map { corner ->
                val dx = corner.x - pivot.x
                val dy = corner.y - pivot.y
                Offset(
                    pivot.x + (dx * cos(invRad) - dy * sin(invRad)).toFloat(),
                    pivot.y + (dx * sin(invRad) + dy * cos(invRad)).toFloat()
                )
            }
            val left = max(origin.x, corners.minOf { it.x })
            val top = max(origin.y, corners.minOf { it.y })
            val right = min(origin.x + docWpx, corners.maxOf { it.x })
            val bottom = min(origin.y + docHpx, corners.maxOf { it.y })
            val startCol = ((left - origin.x) / cell).toInt()
            val startRow = ((top - origin.y) / cell).toInt()
            var row = startRow
            var y = origin.y + row * cell
            while (y < bottom) {
                var col = startCol + if ((row + startCol) % 2 == 0) 1 else 0
                var x = origin.x + col * cell
                while (x < right) {
                    drawRect(
                        color = Color(0xFF999999),
                        topLeft = Offset(x, y),
                        size = Size(cell, cell)
                    )
                    col += 2
                    x += cell * 2f
                }
                row++
                y += cell
            }
        }

        val activeLayer = editor.active
        val liveTransform = activeLayer != null && !activeLayer.isGroup &&
            activeLayer.adjustment == null && !activeLayer.clipped &&
            ((editor.tool == Tool.TRANSFORMAR && !transform.isIdentity) ||
                (editor.tool == Tool.MOVER && moveOffset != Offset.Zero))
        val liveBase = baseWithoutActive?.takeIf { !it.isRecycled }
        if (liveTransform && liveBase != null && activeLayer != null) {
            drawImage(
                image = liveBase.asImageBitmap(),
                dstOffset = IntOffset(
                    imgOrigin.x.roundToInt(), imgOrigin.y.roundToInt()
                ),
                dstSize = IntSize(
                    max(1, docWpx.roundToInt()), max(1, docHpx.roundToInt())
                ),
                filterQuality = if (editor.zoomSmooth) {
                    FilterQuality.Medium
                } else FilterQuality.None
            )
            val offX = if (editor.tool == Tool.MOVER) {
                moveOffset.x
            } else transform.offsetX
            val offY = if (editor.tool == Tool.MOVER) {
                moveOffset.y
            } else transform.offsetY
            val scX = if (editor.tool == Tool.MOVER) {
                1f
            } else transform.scaleX / 100f
            val scY = if (editor.tool == Tool.MOVER) {
                1f
            } else transform.scaleY / 100f
            val rot = if (editor.tool == Tool.MOVER) 0f else transform.rotation
            clipRect(origin.x, origin.y, origin.x + docWpx, origin.y + docHpx) {
            withTransform({
                translate(origin.x, origin.y)
                scale(scale, scale, Offset.Zero)
                translate(
                    editor.docW / 2f + offX, editor.docH / 2f + offY
                )
                rotate(rot, Offset.Zero)
                scale(scX, scY, Offset.Zero)
                translate(-editor.docW / 2f, -editor.docH / 2f)
            }) {
                val hasWarp = editor.tool == Tool.TRANSFORMAR &&
                    (transform.perspX != 0f || transform.perspY != 0f ||
                        transform.warpX != 0f || transform.warpY != 0f ||
                        transform.curve != 0f)
                if (hasWarp) {
                    val warpBounds = transformBounds ?: android.graphics.RectF(
                        0f, 0f, editor.docW.toFloat(), editor.docH.toFloat()
                    )
                    drawContext.canvas.nativeCanvas.let { nc ->
                        nc.save()
                        editor.drawLayerWarp(
                            nc, activeLayer.bitmap, warpBounds,
                            transform.perspX, transform.perspY,
                            transform.warpX, transform.warpY, transform.curve,
                            activeLayer.opacity
                        )
                        nc.restore()
                    }
                } else {
                    drawImage(
                        image = activeLayer.bitmap.asImageBitmap(),
                        dstSize = IntSize(editor.docW, editor.docH),
                        alpha = activeLayer.opacity.coerceIn(0f, 1f),
                        filterQuality = if (editor.zoomSmooth) {
                            FilterQuality.Medium
                        } else FilterQuality.None
                    )
                }
            }
            }
        } else {
            val textIdxDraw = editingTextIndex
            val textInfoDraw = textIdxDraw?.let {
                editor.layers.getOrNull(it)?.textInfo
            }
            val textBase = baseWithoutText?.takeIf { !it.isRecycled }
            // Leitura do tick ao vivo: invalida só o desenho a cada
            // movimento, sem recompor o documento inteiro.
            val liveTick = editor.textPreviewTick
            if (textInfoDraw != null && textBase != null) {
                drawImage(
                    image = textBase.asImageBitmap(),
                    dstOffset = IntOffset(
                        imgOrigin.x.roundToInt(), imgOrigin.y.roundToInt()
                    ),
                    dstSize = IntSize(
                        max(1, docWpx.roundToInt()),
                        max(1, docHpx.roundToInt())
                    ),
                    filterQuality = if (editor.zoomSmooth) {
                        FilterQuality.Medium
                    } else FilterQuality.None
                )
                clipRect(origin.x, origin.y, origin.x + docWpx, origin.y + docHpx) {
                    withTransform({
                        translate(origin.x, origin.y)
                        scale(scale, scale, Offset.Zero)
                    }) {
                        drawContext.canvas.nativeCanvas.let { nc ->
                            nc.save()
                            editor.drawTextPreview(nc, textInfoDraw)
                            nc.restore()
                        }
                    }
                }
            } else {
                renderedBmp?.takeIf { !it.isRecycled }?.let { bmp ->
                    drawImage(
                        image = bmp.asImageBitmap(),
                        dstOffset = IntOffset(
                            imgOrigin.x.roundToInt(), imgOrigin.y.roundToInt()
                        ),
                        dstSize = IntSize(
                            max(1, docWpx.roundToInt()),
                            max(1, docHpx.roundToInt())
                        ),
                        filterQuality = if (editor.zoomSmooth) {
                            FilterQuality.Medium
                        } else FilterQuality.None
                    )
                }
            }
        }

        editor.selectionMask?.let { mask ->
            drawImage(
                image = mask.asImageBitmap(),
                dstOffset = IntOffset(origin.x.roundToInt(), origin.y.roundToInt()),
                dstSize = IntSize(
                    max(1, docWpx.roundToInt()), max(1, docHpx.roundToInt())
                ),
                colorFilter = ColorFilter.tint(
                    Color(0x33FFFFFF), BlendMode.SrcIn
                ),
                filterQuality = FilterQuality.None
            )
        }
        selectionPath?.let { path ->
            withTransform({
                translate(origin.x, origin.y)
                scale(scale, scale, Offset.Zero)
            }) {
                val dashOn = 7f / scale
                val dashOff = 5f / scale
                drawPath(
                    path, Color.White,
                    style = Stroke(width = 2.4f / scale)
                )
                drawPath(
                    path, Color.Black,
                    style = Stroke(
                        width = 1.4f / scale,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(dashOn, dashOff),
                            antsPhase / scale
                        )
                    )
                )
            }
        }

        drawRect(
            color = Color(0xFF666666),
            topLeft = origin,
            size = Size(docWpx, docHpx),
            style = Stroke(width = 1f)
        )

        clipRect(origin.x, origin.y, origin.x + docWpx, origin.y + docHpx) {
        if (editor.showGrid) {
            val gridColor = Color(editor.gridColor).copy(alpha = 0.55f)
            fun vLine(docX: Float) {
                val sx = origin.x + docX * scale
                if (sx in 0f..size.width) drawLine(
                    gridColor, Offset(sx, max(origin.y, 0f)),
                    Offset(sx, min(origin.y + docHpx, size.height)), 1f
                )
            }
            fun hLine(docY: Float) {
                val sy = origin.y + docY * scale
                if (sy in 0f..size.height) drawLine(
                    gridColor, Offset(max(origin.x, 0f), sy),
                    Offset(min(origin.x + docWpx, size.width), sy), 1f
                )
            }
            when (editor.gridType) {
                1 -> {
                    vLine(editor.docW / 3f); vLine(editor.docW * 2f / 3f)
                    hLine(editor.docH / 3f); hLine(editor.docH * 2f / 3f)
                }
                2 -> {
                    val phi = 0.618f
                    vLine(editor.docW * (1f - phi)); vLine(editor.docW * phi)
                    hLine(editor.docH * (1f - phi)); hLine(editor.docH * phi)
                }
                3 -> {
                    val step = editor.gridSpacing.coerceAtLeast(8f)
                    var d = -editor.docH.toFloat()
                    while (d < editor.docW) {
                        drawLine(
                            gridColor,
                            Offset(origin.x + d * scale, origin.y),
                            Offset(
                                origin.x + (d + editor.docH) * scale,
                                origin.y + docHpx
                            ), 1f
                        )
                        drawLine(
                            gridColor,
                            Offset(origin.x + d * scale, origin.y + docHpx),
                            Offset(
                                origin.x + (d + editor.docH) * scale, origin.y
                            ), 1f
                        )
                        d += step
                    }
                }
                4 -> {
                    val step = editor.gridSpacing.coerceAtLeast(8f)
                    var d = -editor.docH.toFloat()
                    while (d < editor.docW + editor.docH) {
                        drawLine(
                            gridColor,
                            Offset(origin.x + d * scale, origin.y),
                            Offset(
                                origin.x + (d + editor.docH * 0.577f) * scale,
                                origin.y + docHpx
                            ), 1f
                        )
                        drawLine(
                            gridColor,
                            Offset(origin.x + d * scale, origin.y + docHpx),
                            Offset(
                                origin.x + (d + editor.docH * 0.577f) * scale,
                                origin.y
                            ), 1f
                        )
                        d += step
                    }
                    var gy = step
                    while (gy < editor.docH) {
                        hLine(gy)
                        gy += step * 0.866f
                    }
                }
                5 -> {
                    var gx = editor.gridSpacing
                    while (gx < editor.docW) { vLine(gx); gx += editor.gridSpacing }
                    var gy = editor.gridSpacing
                    while (gy < editor.docH) { hLine(gy); gy += editor.gridSpacing }
                }
                else -> {
                    val margin = editor.gridMargin
                    val gutter = editor.gridGutter
                    val cols = max(1, editor.gridCols)
                    val rows = max(1, editor.gridRows)
                    val colW = (editor.docW - margin * 2 - gutter * (cols - 1)) / cols
                    val rowH = (editor.docH - margin * 2 - gutter * (rows - 1)) / rows
                    for (i in 0 until cols) {
                        val x = margin + i * (colW + gutter)
                        vLine(x); vLine(x + colW)
                    }
                    for (i in 0 until rows) {
                        val y = margin + i * (rowH + gutter)
                        hLine(y); hLine(y + rowH)
                    }
                }
            }
        }

        }
        val guideComposeColor = Color(editor.guideColor)
        editor.guidesX.forEach { gx ->
            val sx = origin.x + gx * scale
            drawLine(
                guideComposeColor, Offset(sx, origin.y),
                Offset(sx, origin.y + docHpx), 1.6f
            )
        }
        editor.guidesY.forEach { gy ->
            val sy = origin.y + gy * scale
            drawLine(
                guideComposeColor, Offset(origin.x, sy),
                Offset(origin.x + docWpx, sy), 1.6f
            )
        }
        editor.snapGuideX?.let { gx ->
            val sx = origin.x + gx * scale
            drawLine(
                Color(0xFFFF2D95), Offset(sx, origin.y),
                Offset(sx, origin.y + docHpx), 2f
            )
        }
        editor.snapGuideY?.let { gy ->
            val sy = origin.y + gy * scale
            drawLine(
                Color(0xFFFF2D95), Offset(origin.x, sy),
                Offset(origin.x + docWpx, sy), 2f
            )
        }
        fun docToScreen(p: Offset): Offset = origin + p * scale
        val fg = Color(editor.colorFg)
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

        clipRect(origin.x, origin.y, origin.x + docWpx, origin.y + docHpx) {
        if (points.isNotEmpty() && editor.tool == Tool.LACO) {
            val path = Path()
            points.forEachIndexed { i, p ->
                val s = docToScreen(p)
                if (i == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y)
            }
            path.close()
            drawPath(
                path, Color.White, style = Stroke(width = 2f, pathEffect = dash)
            )
            drawPath(
                path, Color(0xFFFFFFFF).copy(alpha = 0.18f)
            )
        } else if (points.isNotEmpty()) {
            val strokeColor = when {
                editor.paintOnMask -> Color(0xFFFF2D55).copy(alpha = 0.55f)
                editor.tool == Tool.BORRACHA ->
                    Color.White.copy(alpha = 0.55f)
                editor.tool in listOf(
                    Tool.BORRAO, Tool.CORRECAO, Tool.DEFORMAR
                ) -> fg.copy(alpha = 0.45f)
                else -> fg.copy(
                    alpha = (editor.brushOpacity * editor.brushFlow)
                        .coerceIn(0.12f, 1f)
                )
            }
            val width = max(1f, editor.brushSize * scale)
            if (points.size == 1) {
                drawCircle(
                    strokeColor, radius = width / 2f,
                    center = docToScreen(points[0])
                )
            } else {
                val path = Path()
                points.forEachIndexed { i, p ->
                    val s = docToScreen(p)
                    if (i == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y)
                }
                if (editor.tool == Tool.BORRACHA) {
                    drawPath(
                        path, Color.Black.copy(alpha = 0.35f),
                        style = Stroke(
                            width = width + 2f, cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
                val dotted = editor.brushSpacing > 0.55f
                if (dotted) {
                    val step = max(2f, width * editor.brushSpacing)
                    var acc = 0f
                    for (i in 1 until points.size) {
                        val a = docToScreen(points[i - 1])
                        val b = docToScreen(points[i])
                        val seg = (b - a).getDistance()
                        var d = step - acc
                        while (d <= seg && seg > 0f) {
                            val t = d / seg
                            drawCircle(
                                strokeColor, radius = width / 2f,
                                center = Offset(
                                    a.x + (b.x - a.x) * t,
                                    a.y + (b.y - a.y) * t
                                )
                            )
                            d += step
                        }
                        acc = (acc + seg) % step
                    }
                } else {
                    val soft = 1f - editor.brushHardness.coerceIn(0f, 1f)
                    if (soft > 0.25f) {
                        drawPath(
                            path, strokeColor.copy(
                                alpha = strokeColor.alpha * 0.35f
                            ),
                            style = Stroke(
                                width = width * (1f + soft * 0.9f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                    drawPath(
                        path, strokeColor,
                        style = Stroke(
                            width = width, cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    if (editor.brushTaper > 0.05f && points.size > 2) {
                        val head = docToScreen(points.first())
                        val tail = docToScreen(points.last())
                        drawCircle(
                            strokeColor.copy(alpha = strokeColor.alpha * 0.9f),
                            radius = max(
                                1f, width / 2f *
                                    (1f - editor.brushTaper * 0.85f)
                            ),
                            center = head
                        )
                        drawCircle(
                            strokeColor.copy(alpha = strokeColor.alpha * 0.9f),
                            radius = max(
                                1f, width / 2f *
                                    (1f - editor.brushTaper * 0.85f)
                            ),
                            center = tail
                        )
                    }
                }
            }
        }

        }
        val start = dragStart
        val current = dragCurrent
        if (start != null && current != null && start != current) {
            val s = docToScreen(start)
            val e = docToScreen(current)
            val rectTopLeft = Offset(min(s.x, e.x), min(s.y, e.y))
            val rectSize = Size(abs(e.x - s.x), abs(e.y - s.y))
            clipRect(origin.x, origin.y, origin.x + docWpx, origin.y + docHpx) {
            when (editor.tool) {
                Tool.SELECAO -> {
                    if (selectionEllipse) {
                        drawOval(
                            Color.White, rectTopLeft, rectSize,
                            style = Stroke(width = 2f, pathEffect = dash)
                        )
                    } else {
                        drawRect(
                            Color.White, rectTopLeft, rectSize,
                            style = Stroke(width = 2f, pathEffect = dash)
                        )
                    }
                    drawRect(Color(0xFFFFFFFF).copy(alpha = 0.15f), rectTopLeft, rectSize)
                }
                Tool.FORMA -> {
                    val alpha = editor.brushOpacity.coerceIn(0.05f, 1f)
                    val color = fg.copy(alpha = alpha)
                    val strokeW = max(1f, editor.brushSize * scale)
                    when (editor.shapeKind) {
                        ShapeKind.LINHA -> drawLine(
                            color, s, e, strokeWidth = strokeW, cap = StrokeCap.Round
                        )
                        ShapeKind.RETANGULO -> if (editor.shapeFilled) {
                            drawRect(color, rectTopLeft, rectSize)
                        } else {
                            drawRect(color, rectTopLeft, rectSize, style = Stroke(strokeW))
                        }
                        ShapeKind.ELIPSE -> if (editor.shapeFilled) {
                            drawOval(color, rectTopLeft, rectSize)
                        } else {
                            drawOval(color, rectTopLeft, rectSize, style = Stroke(strokeW))
                        }
                        ShapeKind.TRIANGULO -> {
                            val path = Path().apply {
                                moveTo((s.x + e.x) / 2f, min(s.y, e.y))
                                lineTo(min(s.x, e.x), max(s.y, e.y))
                                lineTo(max(s.x, e.x), max(s.y, e.y))
                                close()
                            }
                            if (editor.shapeFilled) drawPath(path, color)
                            else drawPath(path, color, style = Stroke(strokeW))
                        }
                        ShapeKind.ESTRELA, ShapeKind.HEXAGONO -> {
                            val cx = (s.x + e.x) / 2f
                            val cy = (s.y + e.y) / 2f
                            val rx = abs(e.x - s.x) / 2f
                            val ry = abs(e.y - s.y) / 2f
                            val count = if (editor.shapeKind == ShapeKind.ESTRELA) 10 else 6
                            val path = Path()
                            for (i in 0 until count) {
                                val angle = -Math.PI / 2 + i * 2 * Math.PI / count
                                val r = if (editor.shapeKind == ShapeKind.ESTRELA &&
                                    i % 2 == 1
                                ) 0.45f else 1f
                                val x = cx + (rx * r * cos(angle)).toFloat()
                                val y = cy + (ry * r * sin(angle)).toFloat()
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            path.close()
                            if (editor.shapeFilled) drawPath(path, color)
                            else drawPath(path, color, style = Stroke(strokeW))
                        }
                    }
                }
                Tool.GRADIENTE -> {
                    clipRect(origin.x, origin.y, origin.x + docWpx, origin.y + docHpx) {
                        val stopColors = editor.gradientStops.sortedBy { it.pos }
                            .map {
                                it.pos to Color(it.color).copy(
                                    alpha = it.alpha * editor.brushOpacity
                                )
                            }
                            .ifEmpty {
                                listOf(
                                    0f to Color(editor.colorFg),
                                    1f to Color(editor.colorBg)
                                )
                            }
                        val brush = when (editor.gradientKind) {
                            GradientKind.RADIAL, GradientKind.DIAMANTE ->
                                Brush.radialGradient(
                                    colorStops = stopColors.toTypedArray(),
                                    center = s,
                                    radius = max(1f, (e - s).getDistance())
                                )
                            GradientKind.ANGULAR -> Brush.sweepGradient(
                                colorStops = stopColors.toTypedArray(), center = s
                            )
                            else -> Brush.linearGradient(
                                colorStops = stopColors.toTypedArray(),
                                start = s, end = e
                            )
                        }
                        drawRect(
                            brush = brush,
                            topLeft = origin,
                            size = Size(docWpx, docHpx)
                        )
                    }
                    drawLine(Color.White, s, e, strokeWidth = 2f)
                    drawCircle(fg, radius = 8f, center = s)
                    drawCircle(Color.White, radius = 8f, center = s, style = Stroke(2f))
                    drawCircle(Color(editor.colorBg), radius = 8f, center = e)
                    drawCircle(Color.White, radius = 8f, center = e, style = Stroke(2f))
                }
                Tool.CORTAR -> {
                    drawRect(
                        Color.Black.copy(alpha = 0.45f), origin, Size(docWpx, docHpx)
                    )
                    drawRect(
                        Color.White, rectTopLeft, rectSize, style = Stroke(width = 2f)
                    )
                    for (i in 1..2) {
                        val lx = rectTopLeft.x + rectSize.width * i / 3f
                        val ly = rectTopLeft.y + rectSize.height * i / 3f
                        drawLine(
                            Color.White.copy(alpha = 0.5f),
                            Offset(lx, rectTopLeft.y),
                            Offset(lx, rectTopLeft.y + rectSize.height), 1f
                        )
                        drawLine(
                            Color.White.copy(alpha = 0.5f),
                            Offset(rectTopLeft.x, ly),
                            Offset(rectTopLeft.x + rectSize.width, ly), 1f
                        )
                    }
                }
                else -> Unit
            }
            }
        } else if (editor.tool == Tool.CORTAR && cropStart != null && cropEnd != null) {
            val s = docToScreen(cropStart)
            val e = docToScreen(cropEnd)
            val rectTopLeft = Offset(min(s.x, e.x), min(s.y, e.y))
            val rectSize = Size(abs(e.x - s.x), abs(e.y - s.y))
            drawRect(Color.White, rectTopLeft, rectSize, style = Stroke(width = 2f))
            for (i in 1..2) {
                val lx = rectTopLeft.x + rectSize.width * i / 3f
                val ly = rectTopLeft.y + rectSize.height * i / 3f
                drawLine(
                    Color.White.copy(alpha = 0.5f),
                    Offset(lx, rectTopLeft.y),
                    Offset(lx, rectTopLeft.y + rectSize.height), 1f
                )
                drawLine(
                    Color.White.copy(alpha = 0.5f),
                    Offset(rectTopLeft.x, ly),
                    Offset(rectTopLeft.x + rectSize.width, ly), 1f
                )
            }
        }

        if (editor.polygonPoints.isNotEmpty()) {
            val pts = editor.polygonPoints.map { docToScreen(Offset(it.first, it.second)) }
            for (i in 1 until pts.size) {
                drawLine(Color.White, pts[i - 1], pts[i], 2f)
                drawLine(Color(0xFFFFFFFF), pts[i - 1], pts[i], 1.2f)
            }
            if (pts.size >= 3) {
                drawLine(
                    Color.White.copy(alpha = 0.6f), pts.last(), pts.first(), 1.4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
                drawCircle(
                    Color(0xFFFFFFFF).copy(alpha = 0.35f),
                    radius = 18f, center = pts.first()
                )
            }
            if (editor.tool == Tool.POLIGONO && pointerDoc != null) {
                val finger = docToScreen(pointerDoc!!)
                drawLine(
                    Color.White.copy(alpha = 0.85f), pts.last(), finger, 1.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }
            pts.forEachIndexed { index, point ->
                drawCircle(
                    if (index == 0) Color(0xFFFFFFFF) else Color.White,
                    radius = if (index == 0) 10f else 7f, center = point
                )
                drawCircle(
                    Color(0xFFFFFFFF), radius = if (index == 0) 10f else 7f,
                    center = point, style = Stroke(width = 2f)
                )
            }
        }
        if (editor.penAnchors.isNotEmpty()) {
            val anchors = editor.penAnchors
            val path = Path()
            val first = docToScreen(Offset(anchors[0].x, anchors[0].y))
            path.moveTo(first.x, first.y)
            for (i in 1 until anchors.size) {
                val prev = anchors[i - 1]
                val current = anchors[i]
                val outPoint = docToScreen(Offset(prev.outX, prev.outY))
                val inPoint = docToScreen(Offset(current.inX, current.inY))
                val endPoint = docToScreen(Offset(current.x, current.y))
                path.cubicTo(
                    outPoint.x, outPoint.y, inPoint.x, inPoint.y,
                    endPoint.x, endPoint.y
                )
            }
            if (editor.penClosed && anchors.size > 2) {
                val last = anchors.last()
                val outPoint = docToScreen(Offset(last.outX, last.outY))
                val inPoint = docToScreen(Offset(anchors[0].inX, anchors[0].inY))
                path.cubicTo(
                    outPoint.x, outPoint.y, inPoint.x, inPoint.y, first.x, first.y
                )
                path.close()
            }
            drawPath(path, Color.White, style = Stroke(width = 2.6f))
            drawPath(path, Color(0xFFFFFFFF), style = Stroke(width = 1.6f))
            anchors.forEach { anchor ->
                val center = docToScreen(Offset(anchor.x, anchor.y))
                val outPoint = docToScreen(Offset(anchor.outX, anchor.outY))
                val inPoint = docToScreen(Offset(anchor.inX, anchor.inY))
                if (outPoint != center) {
                    drawLine(Color.White.copy(alpha = 0.7f), center, outPoint, 1.2f)
                    drawCircle(Color.White, radius = 6f, center = outPoint)
                }
                if (inPoint != center) {
                    drawLine(Color.White.copy(alpha = 0.7f), center, inPoint, 1.2f)
                    drawCircle(Color.White, radius = 6f, center = inPoint)
                }
                drawCircle(Color.White, radius = 9f, center = center)
                drawCircle(
                    Color(0xFFFFFFFF), radius = 9f, center = center,
                    style = Stroke(width = 2.2f)
                )
            }
        }
        if (brushPreviewVisible) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = (editor.brushSize * scale / 2f)
                .coerceIn(3f, min(size.width, size.height) * 0.46f)
            val previewColor = if (editor.tool == Tool.BORRACHA) {
                Color.White
            } else Color(editor.colorFg)
            val coreRadius = radius *
                (editor.brushHardness * editor.brushHardness).coerceIn(0f, 1f)
            drawCircle(
                previewColor.copy(
                    alpha = 0.16f * editor.brushOpacity.coerceIn(0f, 1f)
                ),
                radius = radius, center = center
            )
            if (coreRadius > 2f) {
                drawCircle(
                    previewColor.copy(
                        alpha = 0.45f * editor.brushOpacity.coerceIn(0f, 1f)
                    ),
                    radius = coreRadius, center = center
                )
            }
            drawCircle(
                Color.White.copy(alpha = 0.9f), radius = radius,
                center = center, style = Stroke(width = 2f)
            )
            drawCircle(
                Color.Black.copy(alpha = 0.55f), radius = radius + 2f,
                center = center, style = Stroke(width = 1.4f)
            )
            val label = "${editor.brushSize.roundToInt()} px · " +
                "${(editor.brushOpacity * 100).roundToInt()}%"
            val textLayout = loupeTextMeasurer.measure(
                androidx.compose.ui.text.AnnotatedString(label),
                androidx.compose.ui.text.TextStyle(
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            )
            val chipW = textLayout.size.width + 24f
            val chipTop = (center.y + radius + 12f)
                .coerceAtMost(size.height - 44f)
            drawRoundRect(
                Color.Black.copy(alpha = 0.72f),
                topLeft = Offset(center.x - chipW / 2f, chipTop),
                size = Size(chipW, 32f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(16f, 16f)
            )
            drawText(
                textLayout,
                topLeft = Offset(
                    center.x - textLayout.size.width / 2f,
                    chipTop + (32f - textLayout.size.height) / 2f
                )
            )
        }
        pointerDoc?.let { pDoc ->
            if (editor.tool in listOf(
                    Tool.PINCEL, Tool.BORRACHA, Tool.CLONE, Tool.BORRAO, Tool.CORRECAO, Tool.DEFORMAR
                )
            ) {
                val center = docToScreen(pDoc)
                val radius = max(2f, editor.brushSize * scale / 2f)
                drawCircle(
                    Color.Black.copy(alpha = 0.65f), radius = radius,
                    center = center, style = Stroke(width = 2.6f)
                )
                drawCircle(
                    Color.White.copy(alpha = 0.9f), radius = radius,
                    center = center, style = Stroke(width = 1.3f)
                )
                drawCircle(Color.White, radius = 1.8f, center = center)
            }
        }

        if (editor.mouseEnabled) {
            val mousePos = docToScreen(Offset(editor.mouseX, editor.mouseY))
            val dragStart = editor.mouseDragStart
            val dragCurrent = editor.mouseDragCurrent
            if (dragStart != null && dragCurrent != null &&
                editor.tool in listOf(
                    Tool.SELECAO, Tool.FORMA, Tool.GRADIENTE, Tool.CORTAR
                )
            ) {
                val a = docToScreen(Offset(dragStart.first, dragStart.second))
                val b = docToScreen(
                    Offset(dragCurrent.first, dragCurrent.second)
                )
                val topLeft = Offset(min(a.x, b.x), min(a.y, b.y))
                val rectSize = Size(abs(b.x - a.x), abs(b.y - a.y))
                if (editor.tool == Tool.SELECAO && selectionEllipse) {
                    drawOval(
                        Color.White.copy(alpha = 0.9f), topLeft, rectSize,
                        style = Stroke(
                            width = 1.8f,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(8f, 6f), 0f
                            )
                        )
                    )
                } else {
                    drawRect(
                        Color.Black.copy(alpha = 0.55f), topLeft, rectSize,
                        style = Stroke(width = 3f)
                    )
                    drawRect(
                        Color.White.copy(alpha = 0.95f), topLeft, rectSize,
                        style = Stroke(
                            width = 1.8f,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(8f, 6f), 0f
                            )
                        )
                    )
                }
            }
            if (editor.mousePoints.size > 1) {
                val path = Path()
                editor.mousePoints.forEachIndexed { i, pt ->
                    val sp = docToScreen(Offset(pt.first, pt.second))
                    if (i == 0) path.moveTo(sp.x, sp.y)
                    else path.lineTo(sp.x, sp.y)
                }
                if (editor.tool == Tool.LACO) path.close()
                drawPath(
                    path, Color.Black.copy(alpha = 0.45f),
                    style = Stroke(width = 3.4f)
                )
                drawPath(
                    path,
                    if (editor.mouseRightDown) Color.White
                    else Color(editor.colorFg).copy(alpha = 0.9f),
                    style = Stroke(width = 2f)
                )
            }
            if (editor.tool in listOf(
                    Tool.PINCEL, Tool.BORRACHA, Tool.CLONE, Tool.BORRAO,
                    Tool.CORRECAO, Tool.DEFORMAR
                )
            ) {
                val radius = max(2f, editor.brushSize * scale / 2f)
                drawCircle(
                    Color.Black.copy(alpha = 0.6f), radius = radius,
                    center = mousePos, style = Stroke(width = 2.6f)
                )
                drawCircle(
                    Color.White.copy(alpha = 0.9f), radius = radius,
                    center = mousePos, style = Stroke(width = 1.3f)
                )
            }
            val arrow = Path().apply {
                moveTo(mousePos.x, mousePos.y)
                lineTo(mousePos.x, mousePos.y + 22f)
                lineTo(mousePos.x + 6f, mousePos.y + 16f)
                lineTo(mousePos.x + 10f, mousePos.y + 25f)
                lineTo(mousePos.x + 13.5f, mousePos.y + 23.5f)
                lineTo(mousePos.x + 9.5f, mousePos.y + 14.5f)
                lineTo(mousePos.x + 16f, mousePos.y + 14.5f)
                close()
            }
            drawPath(arrow, Color.Black.copy(alpha = 0.55f), style = Stroke(width = 3f))
            drawPath(
                arrow,
                if (editor.mouseLeftDown || editor.mouseRightDown)
                    Color(editor.colorFg) else Color.White
            )
            drawPath(arrow, Color.Black, style = Stroke(width = 1.2f))
        }

        if (editor.tool == Tool.MOVER && transformBounds != null) {
            val b = transformBounds
            val topLeft = docToScreen(
                Offset(b.left + moveOffset.x, b.top + moveOffset.y)
            )
            val bottomRight = docToScreen(
                Offset(b.right + moveOffset.x, b.bottom + moveOffset.y)
            )
            drawRect(
                Color.Black.copy(alpha = 0.6f),
                topLeft = topLeft,
                size = Size(
                    bottomRight.x - topLeft.x, bottomRight.y - topLeft.y
                ),
                style = Stroke(width = 3f)
            )
            drawRect(
                Color.White,
                topLeft = topLeft,
                size = Size(
                    bottomRight.x - topLeft.x, bottomRight.y - topLeft.y
                ),
                style = Stroke(
                    width = 1.8f,
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(9f, 6f), 0f
                    )
                )
            )
            listOf(
                topLeft,
                Offset(bottomRight.x, topLeft.y),
                bottomRight,
                Offset(topLeft.x, bottomRight.y)
            ).forEach { c ->
                drawCircle(Color.White, radius = 9f, center = c)
                drawCircle(
                    Color.Black.copy(alpha = 0.55f), radius = 9f,
                    center = c, style = Stroke(width = 2f)
                )
            }
        }

        if (editor.tool == Tool.TRANSFORMAR && transformBounds != null) {
            val b = transformBounds
            val centerDoc = Offset(
                editor.docW / 2f + transform.offsetX,
                editor.docH / 2f + transform.offsetY
            )
            fun tp(p: Offset): Offset {
                val scX = transform.scaleX / 100f
                val scY = transform.scaleY / 100f
                val rad = Math.toRadians(transform.rotation.toDouble())
                val dx = (p.x - editor.docW / 2f) * scX
                val dy = (p.y - editor.docH / 2f) * scY
                return Offset(
                    centerDoc.x + (dx * cos(rad) - dy * sin(rad)).toFloat(),
                    centerDoc.y + (dx * sin(rad) + dy * cos(rad)).toFloat()
                )
            }
            val cornersDoc = listOf(
                Offset(b.left, b.top), Offset(b.right, b.top),
                Offset(b.right, b.bottom), Offset(b.left, b.bottom)
            ).map { tp(it) }
            val corners = cornersDoc.map { docToScreen(it) }
            val boxPath = Path().apply {
                corners.forEachIndexed { i, c ->
                    if (i == 0) moveTo(c.x, c.y) else lineTo(c.x, c.y)
                }
                close()
            }
            drawPath(boxPath, Color.Black.copy(alpha = 0.6f), style = Stroke(width = 3f))
            drawPath(
                boxPath, Color(0xFFF5F5F5),
                style = Stroke(
                    width = 1.8f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
                )
            )
            val topMidDoc = tp(Offset((b.left + b.right) / 2f, b.top))
            val outDir = topMidDoc - centerDoc
            val outLen = max(1f, outDir.getDistance())
            val rotateHandle = docToScreen(
                topMidDoc + outDir / outLen * (52f / max(0.01f, scale))
            )
            drawLine(
                Color(0xFFF5F5F5), docToScreen(topMidDoc), rotateHandle, strokeWidth = 1.8f
            )
            val edgeMids = listOf(
                Offset(b.left, (b.top + b.bottom) / 2f),
                Offset(b.right, (b.top + b.bottom) / 2f),
                Offset((b.left + b.right) / 2f, b.top),
                Offset((b.left + b.right) / 2f, b.bottom)
            ).map { docToScreen(tp(it)) }
            edgeMids.forEach { c ->
                drawCircle(Color.White, radius = 10f, center = c)
                drawCircle(
                    Color(0xFFFFFFFF), radius = 10f, center = c, style = Stroke(width = 2.2f)
                )
            }
            corners.forEach { c ->
                drawCircle(Color.White, radius = 13f, center = c)
                drawCircle(
                    Color(0xFFFFFFFF), radius = 13f, center = c, style = Stroke(width = 2.6f)
                )
            }
            drawCircle(Color(0xFFFFFFFF), radius = 13f, center = rotateHandle)
            drawCircle(
                Color.White, radius = 13f, center = rotateHandle, style = Stroke(width = 2.2f)
            )
        }

        editingTextIndex?.let { tIdx ->
            editor.layers.getOrNull(tIdx)?.textInfo?.let { info ->
                val tb = editor.textBounds(info)
                val tc = Offset(info.x, info.y)
                fun rotPt(p: Offset): Offset {
                    val rad = Math.toRadians(info.rotation.toDouble())
                    val dx = p.x - tc.x
                    val dy = p.y - tc.y
                    return Offset(
                        tc.x + (dx * cos(rad) - dy * sin(rad)).toFloat(),
                        tc.y + (dx * sin(rad) + dy * cos(rad)).toFloat()
                    )
                }
                val corners = listOf(
                    Offset(tb.left, tb.top), Offset(tb.right, tb.top),
                    Offset(tb.right, tb.bottom), Offset(tb.left, tb.bottom)
                ).map { docToScreen(rotPt(it)) }
                val boxPath = Path().apply {
                    corners.forEachIndexed { i, c ->
                        if (i == 0) moveTo(c.x, c.y) else lineTo(c.x, c.y)
                    }
                    close()
                }
                drawPath(
                    boxPath, Color.Black.copy(alpha = 0.6f),
                    style = Stroke(width = 3f)
                )
                drawPath(
                    boxPath, Color.White,
                    style = Stroke(
                        width = 1.8f,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(9f, 6f), 0f
                        )
                    )
                )
                val topMid = docToScreen(rotPt(Offset(tc.x, tb.top)))
                val centerS = docToScreen(tc)
                val outDir = topMid - centerS
                val outLen = max(1f, outDir.getDistance())
                val rotateHandle = topMid + outDir / outLen * 52f
                drawLine(Color.White, topMid, rotateHandle, strokeWidth = 1.8f)
                listOf(
                    Offset(tb.left, tc.y), Offset(tb.right, tc.y),
                    Offset(tc.x, tb.top), Offset(tc.x, tb.bottom)
                ).map { docToScreen(rotPt(it)) }.forEach { c ->
                    drawCircle(Color.White, radius = 10f, center = c)
                    drawCircle(
                        Color.Black.copy(alpha = 0.55f), radius = 10f,
                        center = c, style = Stroke(width = 2f)
                    )
                }
                corners.forEach { c ->
                    drawCircle(Color.White, radius = 13f, center = c)
                    drawCircle(
                        Color.Black.copy(alpha = 0.55f), radius = 13f,
                        center = c, style = Stroke(width = 2.2f)
                    )
                }
                drawCircle(Color.White, radius = 13f, center = rotateHandle)
                drawCircle(
                    Color.Black.copy(alpha = 0.55f), radius = 13f,
                    center = rotateHandle, style = Stroke(width = 2.2f)
                )
            }
        }

        if (editor.tool == Tool.CLONE) {
            editor.cloneSource?.let { (sx, sy) ->
                val marker = docToScreen(Offset(sx, sy))
                drawCircle(
                    Color(0xFFC8C8C8), radius = 13f, center = marker,
                    style = Stroke(width = 2f)
                )
                drawLine(
                    Color(0xFFC8C8C8),
                    Offset(marker.x - 18f, marker.y), Offset(marker.x + 18f, marker.y), 2f
                )
                drawLine(
                    Color(0xFFC8C8C8),
                    Offset(marker.x, marker.y - 18f), Offset(marker.x, marker.y + 18f), 2f
                )
                if (points.size > 1) {
                    val delta = points.last() - points.first()
                    val shifted = docToScreen(Offset(sx, sy) + delta)
                    drawCircle(
                        Color.White.copy(alpha = 0.8f), radius = 10f, center = shifted,
                        style = Stroke(width = 1.5f, pathEffect = dash)
                    )
                }
            }
        }
        }
        }

        if (editor.showRulers) {
            val pivot = origin + Offset(docWpx / 2f, docHpx / 2f)
            val rad = Math.toRadians(editor.canvasRotation.toDouble())
            fun projectX(docX: Float): Float {
                val px = origin.x + docX * scale
                val py = origin.y
                return (pivot.x + (px - pivot.x) * cos(rad) -
                    (py - pivot.y) * sin(rad)).toFloat()
            }
            fun projectY(docY: Float): Float {
                val px = origin.x
                val py = origin.y + docY * scale
                return (pivot.y + (px - pivot.x) * sin(rad) +
                    (py - pivot.y) * cos(rad)).toFloat()
            }
            val rulerSize = 20.dp.toPx()
            val rulerTop = 52.dp.toPx()
            val rulerBottomLimit = size.height - 62.dp.toPx()
            drawRect(
                rulerBackground, Offset(0f, rulerTop), Size(size.width, rulerSize)
            )
            drawRect(
                rulerBackground, Offset(0f, rulerTop),
                Size(rulerSize, max(0f, rulerBottomLimit - rulerTop))
            )
            drawLine(
                rulerTick.copy(alpha = 0.45f),
                Offset(0f, rulerTop + rulerSize),
                Offset(size.width, rulerTop + rulerSize), 1f
            )
            drawLine(
                rulerTick.copy(alpha = 0.45f),
                Offset(rulerSize, rulerTop),
                Offset(rulerSize, rulerBottomLimit), 1f
            )
            val minLabelPx = 58.dp.toPx()
            val stepDoc = listOf(
                5f, 10f, 25f, 50f, 100f, 200f, 250f, 500f, 1000f, 2000f
            ).firstOrNull { it * scale >= minLabelPx } ?: 2000f
            fun rulerLabel(doc: Float, total: Int): String = when (editor.rulerUnit) {
                1 -> String.format("%.1f", doc / 37.8f)
                2 -> String.format("%.0f", doc / 3.78f)
                3 -> "${(doc / max(1, total) * 100f).roundToInt()}%"
                else -> doc.roundToInt().toString()
            }
            val textPaint = android.graphics.Paint().apply {
                color = rulerTick.toArgb()
                textSize = 9.sp.toPx()
                isAntiAlias = true
            }
            var docX = 0f
            while (docX <= editor.docW) {
                val sx = projectX(docX)
                if (sx in rulerSize..size.width) {
                    drawLine(
                        rulerTick, Offset(sx, rulerTop + rulerSize - 7.dp.toPx()),
                        Offset(sx, rulerTop + rulerSize), 1f
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        rulerLabel(docX, editor.docW), sx + 2.dp.toPx(),
                        rulerTop + 10.dp.toPx(), textPaint
                    )
                    for (m in 1..4) {
                        val mx = projectX(docX + stepDoc * m / 5f)
                        if (mx in rulerSize..size.width) drawLine(
                            rulerTick.copy(alpha = 0.55f),
                            Offset(mx, rulerTop + rulerSize - 4.dp.toPx()),
                            Offset(mx, rulerTop + rulerSize), 1f
                        )
                    }
                }
                docX += stepDoc
            }
            var docY = 0f
            while (docY <= editor.docH) {
                val sy = projectY(docY)
                if (sy in (rulerTop + rulerSize)..rulerBottomLimit) {
                    drawLine(
                        rulerTick, Offset(rulerSize - 7.dp.toPx(), sy),
                        Offset(rulerSize, sy), 1f
                    )
                    drawContext.canvas.nativeCanvas.save()
                    drawContext.canvas.nativeCanvas.rotate(-90f, 10.dp.toPx(), sy)
                    drawContext.canvas.nativeCanvas.drawText(
                        rulerLabel(docY, editor.docH), 10.dp.toPx(), sy + 3.dp.toPx(), textPaint
                    )
                    drawContext.canvas.nativeCanvas.restore()
                }
                docY += stepDoc
            }
        }


        if (editor.tool == Tool.CONTA_GOTAS && pointerDoc != null) {
            val pDoc = pointerDoc!!
            val touchScreen = origin + pDoc * scale
            val loupeRadius = 74f
            val loupeCenter = Offset(
                touchScreen.x.coerceIn(loupeRadius + 8f, max(loupeRadius + 8f, size.width - loupeRadius - 8f)),
                (touchScreen.y - loupeRadius - 56f).coerceAtLeast(loupeRadius + 8f)
            )
            val zoomFactor = 5f
            clipPath(Path().apply {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        loupeCenter.x - loupeRadius, loupeCenter.y - loupeRadius,
                        loupeCenter.x + loupeRadius, loupeCenter.y + loupeRadius
                    )
                )
            }) {
                drawRect(Color(0xFF888888), Offset.Zero, size)
                val srcW = (loupeRadius * 2f / zoomFactor).roundToInt().coerceAtLeast(1)
                val srcX = (pDoc.x - srcW / 2f).roundToInt()
                    .coerceIn(0, max(0, editor.docW - srcW))
                val srcY = (pDoc.y - srcW / 2f).roundToInt()
                    .coerceIn(0, max(0, editor.docH - srcW))
                renderedBmp?.takeIf { !it.isRecycled }?.let { bmp ->
                drawImage(
                    image = bmp.asImageBitmap(),
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = IntSize(
                        min(srcW, editor.docW - srcX), min(srcW, editor.docH - srcY)
                    ),
                    dstOffset = IntOffset(
                        (loupeCenter.x - loupeRadius).roundToInt(),
                        (loupeCenter.y - loupeRadius).roundToInt()
                    ),
                    dstSize = IntSize(
                        (loupeRadius * 2f).roundToInt(), (loupeRadius * 2f).roundToInt()
                    ),
                    filterQuality = FilterQuality.None
                )
                }
            }
            val pinPath = Path().apply {
                moveTo(loupeCenter.x - 14f, loupeCenter.y + loupeRadius - 6f)
                lineTo(loupeCenter.x + 14f, loupeCenter.y + loupeRadius - 6f)
                lineTo(touchScreen.x, touchScreen.y - 10f)
                close()
            }
            drawPath(pinPath, Color.White)
            drawPath(
                pinPath, Color.Black.copy(alpha = 0.55f),
                style = Stroke(width = 1.6f)
            )
            loupeColor?.let { sampled ->
                drawCircle(
                    Color(sampled), radius = loupeRadius + 5f,
                    center = loupeCenter, style = Stroke(width = 5f)
                )
            }
            drawCircle(
                Color.White, radius = loupeRadius, center = loupeCenter,
                style = Stroke(width = 3f)
            )
            drawCircle(
                Color.Black.copy(alpha = 0.55f), radius = loupeRadius + 2f,
                center = loupeCenter, style = Stroke(width = 1.6f)
            )
            drawLine(
                Color.White,
                Offset(loupeCenter.x - 12f, loupeCenter.y),
                Offset(loupeCenter.x + 12f, loupeCenter.y), 2f
            )
            drawLine(
                Color.White,
                Offset(loupeCenter.x, loupeCenter.y - 12f),
                Offset(loupeCenter.x, loupeCenter.y + 12f), 2f
            )
            loupeColor?.let { sampled ->
                val chipTop = loupeCenter.y + loupeRadius + 10f
                drawRoundRect(
                    Color(sampled),
                    topLeft = Offset(loupeCenter.x - 58f, chipTop),
                    size = Size(116f, 30f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(15f, 15f)
                )
                drawRoundRect(
                    Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(loupeCenter.x - 58f, chipTop),
                    size = Size(116f, 30f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(15f, 15f),
                    style = Stroke(width = 1.6f)
                )
                val hex = String.format("#%06X", sampled and 0xFFFFFF)
                val luminance = (0.299 * AndroidColor.red(sampled) +
                    0.587 * AndroidColor.green(sampled) +
                    0.114 * AndroidColor.blue(sampled)) / 255.0
                val textLayout = loupeTextMeasurer.measure(
                    androidx.compose.ui.text.AnnotatedString(hex),
                    androidx.compose.ui.text.TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (luminance > 0.6) Color.Black else Color.White
                    )
                )
                drawText(
                    textLayout,
                    topLeft = Offset(
                        loupeCenter.x - textLayout.size.width / 2f,
                        chipTop + (30f - textLayout.size.height) / 2f
                    )
                )
            }
        }
    }
}

@Composable
private fun LayerSideButton(
    icon: ImageVector, label: String, enabled: Boolean = true,
    selected: Boolean = false, onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
            .hapticClickable(enabled = enabled) { onClick() }
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                icon, contentDescription = tr(label), modifier = Modifier.size(20.dp),
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                        .copy(alpha = 0.55f)
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}


@Composable
private fun GalleryBackHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HapticIconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Filled.ArrowBack,
                contentDescription = tr("Voltar para a galeria"),
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            tr(title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun EffectsPanel(editor: EditorState, onClose: () -> Unit = {}) {
    val active = editor.active
    var selectedEffect by remember(editor.activeIndex) { mutableStateOf("Contorno") }
    var showGallery by remember(editor.activeIndex) { mutableStateOf(true) }
    var effectsSnapshot by remember(editor.activeIndex) {
        mutableStateOf<LayerEffects?>(null)
    }
    val effectThumbs = rememberPresetThumbs(
        listOf(editor.activeIndex, editor.colorFg, editor.colorBg)
    ) {
        listOf(
            "Contorno", "Sombra", "Sombra interna", "Brilho externo",
            "Brilho interno", "Chanfro", "Cor", "Gradiente", "Acetinado", "Padrão xadrez", "Grade", "3D"
        ).mapIndexedNotNull { index, name ->
            editor.renderEffectThumb(name, referenceThumb(112, index))
                ?.let { name to it }
        }.toMap()
    }
    fun changed() {
        editor.isDirty = true
        editor.refresh()
    }
    Column(
        Modifier.fillMaxWidth()
            .heightIn(max = (LocalConfiguration.current.screenHeightDp - if (LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp) 190 else 120).dp)
            .elasticOverscroll().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        if (active == null) {
            HintText("Nenhuma camada ativa")
        } else {
            val fx = active.effects
            val effectNames = listOf(
                "Contorno", "Sombra", "Sombra interna", "Brilho externo",
                "Brilho interno", "Chanfro", "Cor", "Gradiente", "3D"
            )
            fun effectOn(name: String): Boolean = when (name) {
                "Contorno" -> fx.strokeOn
                "Sombra" -> fx.shadowOn
                "Sombra interna" -> fx.innerShadowOn
                "Brilho externo" -> fx.outerGlowOn
                "Brilho interno" -> fx.innerGlowOn
                "Chanfro" -> fx.bevelOn
                "Cor" -> fx.colorOverlayOn
                "Gradiente" -> fx.gradientOn
                "Acetinado" -> fx.satinOn
                "Padrão xadrez" -> fx.patternOn
                "Grade" -> fx.gridOn
                else -> fx.extrusionOn
            }
            fun toggleEffect(name: String) {
                    effectsSnapshot = fx.copy()
                    selectedEffect = name
                    showGallery = false
                    editor.beginEffectsEdit()
                    if (!effectOn(name)) {
                        when (name) {
                            "Contorno" -> {
                                fx.strokeOn = !fx.strokeOn
                                if (fx.strokeOn) fx.strokeColor = editor.colorFg
                            }
                            "Sombra" -> fx.shadowOn = !fx.shadowOn
                            "Sombra interna" ->
                                fx.innerShadowOn = !fx.innerShadowOn
                            "Brilho externo" -> {
                                fx.outerGlowOn = !fx.outerGlowOn
                                if (fx.outerGlowOn) fx.glowColor = editor.colorFg
                            }
                            "Brilho interno" -> {
                                fx.innerGlowOn = !fx.innerGlowOn
                                if (fx.innerGlowOn) fx.glowColor = editor.colorFg
                            }
                            "Chanfro" -> fx.bevelOn = !fx.bevelOn
                            "Cor" -> {
                                fx.colorOverlayOn = !fx.colorOverlayOn
                                if (fx.colorOverlayOn) {
                                    fx.overlayColor = editor.colorFg
                                }
                            }
                            "Acetinado" -> fx.satinOn = !fx.satinOn
                            "Padrão xadrez" -> {
                                fx.patternOn = !fx.patternOn
                                if (fx.patternOn) fx.overlayColor = editor.colorFg
                            }
                            "Grade" -> {
                                fx.gridOn = !fx.gridOn
                                if (fx.gridOn) fx.gridColor = editor.colorFg
                            }
                            "Gradiente" -> {
                                fx.gradientOn = !fx.gradientOn
                                if (fx.gradientOn) {
                                    fx.overlayColor = editor.colorFg
                                    fx.gradientColor = editor.colorBg
                                }
                            }
                            else -> fx.extrusionOn = !fx.extrusionOn
                        }
                        changed()
                    }
            }
            if (showGallery) {
            listOf(
                "Contorno e sombra" to listOf("Contorno", "Sombra", "Sombra interna"),
                "Brilho e relevo" to listOf("Brilho externo", "Brilho interno", "Chanfro"),
                "Cor e 3D" to listOf("Cor", "Gradiente", "Acetinado", "Padrão xadrez", "Grade", "3D")
            ).forEach { (category, names) ->
                Text(
                    tr(category), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
                PresetThumbGrid(
                    items = names.map { Triple(it, it, selectedEffect == it) },
                    thumbs = effectThumbs,
                    badges = names.associateWith { effectOn(it) },
                    onClick = { toggleEffect(it) }
                )
            }
            if (fx.anyOn) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    SmallChip("Limpar", false, {
                        editor.beginEffectsEdit()
                        active.effects = LayerEffects()
                        changed()
                    })
                }
            }
            } else {
            GalleryBackHeader(selectedEffect) { showGallery = true }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallChip(
                    if (effectOn(selectedEffect)) "Ligado" else "Desligado",
                    effectOn(selectedEffect),
                    {
                        editor.beginEffectsEdit()
                        when (selectedEffect) {
                            "Contorno" -> fx.strokeOn = !fx.strokeOn
                            "Sombra" -> fx.shadowOn = !fx.shadowOn
                            "Sombra interna" -> fx.innerShadowOn = !fx.innerShadowOn
                            "Brilho externo" -> fx.outerGlowOn = !fx.outerGlowOn
                            "Brilho interno" -> fx.innerGlowOn = !fx.innerGlowOn
                            "Chanfro" -> fx.bevelOn = !fx.bevelOn
                            "Cor" -> fx.colorOverlayOn = !fx.colorOverlayOn
                            "Gradiente" -> fx.gradientOn = !fx.gradientOn
                            "Acetinado" -> fx.satinOn = !fx.satinOn
                            "Padrão xadrez" -> fx.patternOn = !fx.patternOn
                            "Grade" -> fx.gridOn = !fx.gridOn
                            else -> fx.extrusionOn = !fx.extrusionOn
                        }
                        changed()
                    }
                )
            }
            Spacer(Modifier.height(4.dp))
            when (selectedEffect) {
                "Contorno" -> Column {
                    CompactSlider(
                        "Tamanho", fx.strokeSize, 1f..40f,
                        "${fx.strokeSize.roundToInt()} px",
                        { fx.strokeSize = it; changed() }, Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallChip("Dentro", fx.strokePos == 0, {
                            fx.strokePos = 0; changed()
                        })
                        SmallChip("Centro", fx.strokePos == 1, {
                            fx.strokePos = 1; changed()
                        })
                        SmallChip("Fora", fx.strokePos == 2, {
                            fx.strokePos = 2; changed()
                        })
                    }
                }
                "Sombra" -> Column {
                    CompactSlider(
                        "Desfoque", fx.shadowBlur, 0f..50f,
                        "${fx.shadowBlur.roundToInt()} px",
                        { fx.shadowBlur = it; changed() }, Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Distância X", fx.shadowX, -60f..60f,
                        "${fx.shadowX.roundToInt()} px",
                        { fx.shadowX = it; changed() }, Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Distância Y", fx.shadowY, -60f..60f,
                        "${fx.shadowY.roundToInt()} px",
                        { fx.shadowY = it; changed() }, Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Opacidade", fx.shadowOpacity, 0f..1f,
                        "${(fx.shadowOpacity * 100).roundToInt()}%",
                        { fx.shadowOpacity = it; changed() }, Modifier.fillMaxWidth()
                    )
                }
                "Sombra interna" -> CompactSlider(
                    "Desfoque", fx.innerShadowBlur, 1f..50f,
                    "${fx.innerShadowBlur.roundToInt()} px",
                    { fx.innerShadowBlur = it; changed() }, Modifier.fillMaxWidth()
                )
                "Brilho externo", "Brilho interno" -> CompactSlider(
                    "Tamanho", fx.glowSize, 1f..60f,
                    "${fx.glowSize.roundToInt()} px",
                    { fx.glowSize = it; changed() }, Modifier.fillMaxWidth()
                )
                "Chanfro" -> CompactSlider(
                    "Tamanho", fx.bevelSize, 1f..20f,
                    "${fx.bevelSize.roundToInt()} px",
                    { fx.bevelSize = it; changed() }, Modifier.fillMaxWidth()
                )
                "Cor" -> CompactSlider(
                    "Opacidade", fx.overlayOpacity, 0f..1f,
                    "${(fx.overlayOpacity * 100).roundToInt()}%",
                    { fx.overlayOpacity = it; changed() }, Modifier.fillMaxWidth()
                )
                "Gradiente" -> CompactSlider(
                    "Opacidade", fx.gradientOpacity, 0f..1f,
                    "${(fx.gradientOpacity * 100).roundToInt()}%",
                    { fx.gradientOpacity = it; changed() },
                    Modifier.fillMaxWidth()
                )
                "Acetinado" -> Column {
                    CompactSlider(
                        "Tamanho", fx.satinSize, 2f..80f,
                        "${fx.satinSize.roundToInt()} px",
                        { fx.satinSize = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Opacidade", fx.satinOpacity, 0f..1f,
                        "${(fx.satinOpacity * 100).roundToInt()}%",
                        { fx.satinOpacity = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                }
                "Padrão xadrez" -> Column {
                    CompactSlider(
                        "Escala", fx.patternScale, 6f..96f,
                        "${fx.patternScale.roundToInt()} px",
                        { fx.patternScale = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Opacidade", fx.patternOpacity, 0f..1f,
                        "${(fx.patternOpacity * 100).roundToInt()}%",
                        { fx.patternOpacity = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                }
                "Grade" -> Column {
                    CompactSlider(
                        "Célula", fx.gridCell, 6f..160f,
                        "${fx.gridCell.roundToInt()} px",
                        { fx.gridCell = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Linha", fx.gridLine, 0.5f..24f,
                        "${fx.gridLine.roundToInt()} px",
                        { fx.gridLine = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Opacidade", fx.gridOpacity, 0f..1f,
                        "${(fx.gridOpacity * 100).roundToInt()}%",
                        { fx.gridOpacity = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Ângulo", fx.gridAngle, -90f..90f,
                        "${fx.gridAngle.roundToInt()}°",
                        { fx.gridAngle = it; changed() },
                        Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("Cor"), fontSize = 11.sp,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                        listOf(
                            android.graphics.Color.WHITE,
                            android.graphics.Color.BLACK,
                            editor.colorFg, editor.colorBg
                        ).distinct().forEach { color ->
                            Box(
                                Modifier.size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(color))
                                    .border(
                                        if (fx.gridColor == color) 2.dp
                                        else 1.dp,
                                        if (fx.gridColor == color) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme
                                                .outlineVariant
                                        },
                                        CircleShape
                                    )
                                    .hapticClickable {
                                        fx.gridColor = color
                                        changed()
                                    }
                            )
                        }
                    }
                }
                else -> Column {
                    CompactSlider(
                        "Profundidade", fx.extrusionDepth, 1f..80f,
                        "${fx.extrusionDepth.roundToInt()} px",
                        { fx.extrusionDepth = it; changed() }, Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Direção", fx.extrusionAngle, -180f..180f,
                        "${fx.extrusionAngle.roundToInt()}°",
                        { fx.extrusionAngle = it; changed() }, Modifier.fillMaxWidth()
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HapticTextButton(onClick = {
                    effectsSnapshot?.let { active.effects = it }
                    editor.isDirty = true
                    editor.refresh()
                    showGallery = true
                }) { Text(tr("Cancelar")) }
                Spacer(Modifier.width(6.dp))
                HapticButton(
                    onClick = { showGallery = true },
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(
                        Icons.Filled.Check, contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Aplicar"))
                }
            }
            }
            if (showGallery) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("Estilos e packs"), fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                SmallChip("Salvar estilo", false, {
                    editor.saveLayerStyle(editor.activeIndex, "")
                    changed()
                }, true, Icons.Filled.Bookmark)
            }
            if (editor.savedStyles.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                editor.savedStyles.forEachIndexed { si, style ->
                    SmallChip(style.first, false, {
                        editor.applySavedStyle(editor.activeIndex, si)
                        changed()
                    }, true, Icons.Filled.Style)
                }
            }
            }
            }
        }
    }
}

private data class BrushPreset(
    val name: String, val category: String, val size: Float,
    val opacity: Float, val hardness: Float, val flow: Float,
    val spacing: Float, val texture: Float, val smoothing: Float,
    val pressureSim: Boolean = false
)

@Composable
private fun BrushStrokePreview(preset: BrushPreset, color: Int) {
    val strokeColor = Color(color)
    Canvas(Modifier.fillMaxWidth().height(38.dp)) {
        val w = size.width
        val h = size.height
        val base = (2f + kotlin.math.sqrt(preset.size) * 2.6f)
            .coerceIn(2f, 34f)
        val softness = 1f - preset.hardness.coerceIn(0f, 1f)
        fun pointAt(t: Float): Offset {
            val x = w * (0.05f + 0.9f * t)
            val y = h * (0.62f - 0.55f * kotlin.math.sin(t * 3.14159f) +
                0.18f * t)
            return Offset(x, y.coerceIn(h * 0.12f, h * 0.9f))
        }
        val segments = 42
        for (pass in 0..2) {
            val widthScale = when (pass) {
                0 -> 1f + softness * 1.9f
                1 -> 1f + softness * 0.8f
                else -> 0.35f + 0.65f * preset.hardness
            }
            val alpha = when (pass) {
                0 -> 0.10f * preset.opacity * preset.flow
                1 -> 0.22f * preset.opacity * preset.flow
                else -> (0.35f + 0.65f * preset.opacity) * preset.flow
            }
            if (pass < 2 && softness < 0.08f) continue
            for (i in 0 until segments) {
                val t0 = i.toFloat() / segments
                val t1 = (i + 1).toFloat() / segments
                val taper = if (preset.pressureSim) {
                    0.18f + 0.82f * kotlin.math.sin(
                        3.14159f * (0.08f + 0.84f * t0)
                    ).coerceIn(0f, 1f)
                } else 1f
                if (preset.spacing > 0.3f && i % 3 == 2) continue
                drawLine(
                    strokeColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                    pointAt(t0), pointAt(t1),
                    strokeWidth = (base * widthScale * taper)
                        .coerceAtLeast(1f),
                    cap = StrokeCap.Round
                )
            }
        }
        if (preset.texture > 0.12f) {
            var seed = preset.name.hashCode()
            repeat((preset.texture * 90).toInt()) {
                seed = seed * 1103515245 + 12345
                val fx = ((seed ushr 8) % 1000) / 1000f
                seed = seed * 1103515245 + 12345
                val fy = ((seed ushr 8) % 1000) / 1000f
                drawCircle(
                    strokeColor.copy(alpha = 0.4f * preset.opacity),
                    radius = 1f + preset.texture * 1.8f,
                    center = Offset(
                        w * (0.06f + 0.88f * fx),
                        h * (0.15f + 0.7f * fy)
                    )
                )
            }
        }
    }
}

@Composable
private fun BrushLibraryPanel(editor: EditorState, onClose: () -> Unit) {
    val presets = remember {
        listOf(
            BrushPreset("Caneta de tinta (dura)", "Tinta", 6f, 1f, 1f, 1f, 0.12f, 0f, 0.55f),
            BrushPreset("Caneta de tinta (macia)", "Tinta", 8f, 0.95f, 0.55f, 0.9f, 0.14f, 0f, 0.6f),
            BrushPreset("Caneta de feltro", "Tinta", 16f, 0.9f, 0.8f, 0.85f, 0.16f, 0.08f, 0.4f),
            BrushPreset("Caneta digital", "Tinta", 10f, 1f, 0.9f, 1f, 0.1f, 0f, 0.7f, true),
            BrushPreset("Lápis de esboço", "Esboço", 5f, 0.75f, 0.65f, 0.7f, 0.18f, 0.45f, 0.3f, true),
            BrushPreset("Lápis macio", "Esboço", 14f, 0.6f, 0.35f, 0.6f, 0.2f, 0.55f, 0.35f, true),
            BrushPreset("Carvão", "Esboço", 26f, 0.8f, 0.3f, 0.75f, 0.22f, 0.85f, 0.2f),
            BrushPreset("Pincel redondo", "Pintura", 36f, 0.9f, 0.7f, 0.85f, 0.15f, 0.1f, 0.45f),
            BrushPreset("Pincel chato", "Pintura", 48f, 0.85f, 0.85f, 0.8f, 0.18f, 0.2f, 0.3f),
            BrushPreset("Impasto", "Pintura", 54f, 1f, 0.6f, 1f, 0.25f, 0.65f, 0.15f),
            BrushPreset("Aquarela", "Aquarela", 44f, 0.45f, 0.15f, 0.5f, 0.12f, 0.25f, 0.5f),
            BrushPreset("Aquarela textura", "Aquarela", 60f, 0.4f, 0.1f, 0.45f, 0.14f, 0.7f, 0.5f),
            BrushPreset("Aerógrafo", "Aerógrafo", 90f, 0.35f, 0.05f, 0.35f, 0.08f, 0f, 0.6f),
            BrushPreset("Aerógrafo forte", "Aerógrafo", 70f, 0.6f, 0.1f, 0.6f, 0.08f, 0f, 0.6f),
            BrushPreset("Aerógrafo suave", "Aerógrafo", 140f, 0.22f, 0f, 0.22f, 0.06f, 0f, 0.7f),
            BrushPreset("Brilho difuso", "Aerógrafo", 180f, 0.3f, 0f, 0.3f, 0.06f, 0f, 0.7f),
            BrushPreset("Borracha aerógrafo", "Borracha", 90f, 0.5f, 0f, 0.4f, 0.08f, 0f, 0.6f),
            BrushPreset("Marcador", "Marcadores", 28f, 0.55f, 0.9f, 0.7f, 0.12f, 0f, 0.4f),
            BrushPreset("Marcador neon", "Marcadores", 20f, 0.85f, 0.75f, 0.9f, 0.1f, 0f, 0.5f),
            BrushPreset("Borracha macia", "Borracha", 40f, 1f, 0.2f, 0.8f, 0.12f, 0f, 0.4f),
            BrushPreset("Borracha dura", "Borracha", 24f, 1f, 1f, 1f, 0.12f, 0f, 0.3f),
            BrushPreset("Contorno anime", "Tinta", 9f, 1f, 0.92f, 1f, 0.08f, 0f, 0.85f, true),
            BrushPreset("Caneta caligráfica", "Tinta", 22f, 0.95f, 0.85f, 0.9f, 0.2f, 0.05f, 0.65f, true),
            BrushPreset("Caneta gel", "Tinta", 7f, 0.9f, 0.75f, 0.95f, 0.1f, 0f, 0.5f),
            BrushPreset("Lápis 6B", "Esboço", 18f, 0.85f, 0.4f, 0.75f, 0.16f, 0.7f, 0.25f, true),
            BrushPreset("Grafite fino", "Esboço", 3f, 0.65f, 0.8f, 0.65f, 0.14f, 0.35f, 0.35f, true),
            BrushPreset("Giz pastel", "Esboço", 34f, 0.7f, 0.25f, 0.6f, 0.28f, 0.95f, 0.2f),
            BrushPreset("Pincel seco", "Pintura", 42f, 0.8f, 0.55f, 0.7f, 0.34f, 0.8f, 0.25f),
            BrushPreset("Esponja", "Pintura", 64f, 0.55f, 0.2f, 0.5f, 0.45f, 1f, 0.3f),
            BrushPreset("Pincel leque", "Pintura", 72f, 0.65f, 0.45f, 0.6f, 0.5f, 0.55f, 0.35f),
            BrushPreset("Óleo macio", "Pintura", 46f, 0.95f, 0.5f, 0.9f, 0.18f, 0.35f, 0.4f),
            BrushPreset("Aquarela molhada", "Aquarela", 80f, 0.32f, 0.05f, 0.38f, 0.1f, 0.4f, 0.55f),
            BrushPreset("Tinta aguada", "Aquarela", 30f, 0.5f, 0.35f, 0.55f, 0.12f, 0.15f, 0.6f, true),
            BrushPreset("Spray granulado", "Aerógrafo", 110f, 0.45f, 0.1f, 0.4f, 0.55f, 0.95f, 0.5f),
            BrushPreset("Marcador pincel", "Marcadores", 18f, 0.75f, 0.65f, 0.8f, 0.1f, 0f, 0.65f, true),
            BrushPreset("Giz de cera", "Marcadores", 24f, 0.85f, 0.6f, 0.8f, 0.24f, 0.75f, 0.3f),
            BrushPreset("Borracha de precisão", "Borracha", 10f, 1f, 0.9f, 1f, 0.08f, 0f, 0.45f),
            BrushPreset("Pontilhado bolinhas", "Efeitos", 18f, 1f, 0.95f, 1f, 1.35f, 0f, 0.4f),
            BrushPreset("Pontilhado fino", "Efeitos", 7f, 0.95f, 0.9f, 1f, 1.1f, 0f, 0.45f),
            BrushPreset("Traço taper", "Tinta", 16f, 1f, 0.9f, 1f, 0.07f, 0f, 0.8f, true),
            BrushPreset("Pincel de cerdas", "Pintura", 52f, 0.75f, 0.5f, 0.65f, 0.42f, 0.9f, 0.25f),
            BrushPreset("Pincel aquarela borda", "Aquarela", 56f, 0.38f, 0.2f, 0.42f, 0.16f, 0.55f, 0.55f),
            BrushPreset("Giz seco", "Esboço", 30f, 0.65f, 0.35f, 0.55f, 0.3f, 1f, 0.2f),
            BrushPreset("Spray fino", "Aerógrafo", 60f, 0.4f, 0.05f, 0.35f, 0.7f, 0.85f, 0.55f),
            BrushPreset("Marcador neon largo", "Marcadores", 44f, 0.7f, 0.8f, 0.85f, 0.1f, 0f, 0.45f),
            BrushPreset("Borracha pontilhada", "Borracha", 22f, 1f, 0.95f, 1f, 1.2f, 0f, 0.4f),
            BrushPreset("Caneta pincel fina", "Tinta", 12f, 1f, 0.85f, 1f, 0.08f, 0f, 0.75f, true),
            BrushPreset("Esponja grossa", "Efeitos", 90f, 0.5f, 0.15f, 0.45f, 0.55f, 1f, 0.3f),
            BrushPreset("Brilho pontilhado", "Efeitos", 26f, 0.85f, 0.4f, 0.8f, 0.9f, 0.7f, 0.5f)
        )
    }
    var brushTab by remember { mutableIntStateOf(0) }
    var category by remember { mutableStateOf("Tudo") }
    var query by remember { mutableStateOf("") }
    var selectedName by remember { mutableStateOf<String?>(null) }
    val categories = listOf("Tudo") + presets.map { it.category }.distinct()
    val shown = presets.filter {
        (category == "Tudo" || it.category == category) &&
            (query.isBlank() || it.name.contains(query, ignoreCase = true))
    }
    Column(
        Modifier.heightIn(
            max = if (
                LocalConfiguration.current.screenWidthDp >
                LocalConfiguration.current.screenHeightDp
            ) {
                (LocalConfiguration.current.screenHeightDp - 190).dp
            } else {
                (LocalConfiguration.current.screenHeightDp * 0.62f).dp
            }
        )
    ) {
        OutlinedTextField(
            shape = RoundedCornerShape(16.dp),
            colors = touchFieldColors(),
            value = query, onValueChange = { query = it },
            placeholder = { Text(tr("Buscar pincel"), fontSize = 13.sp) },
            leadingIcon = {
                Icon(
                    Icons.Filled.Search, contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Biblioteca", "Ajustes").forEachIndexed { index, label ->
                val selected = brushTab == index
                Box(
                    Modifier.weight(1f).height(38.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            if (selected)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer
                        )
                        .hapticClickable { brushTab = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tr(label), fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        color = if (selected)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (brushTab == 0) {
        Column(
            Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.chunked(3).forEach { rowCats ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowCats.forEach { cat ->
                        Box(Modifier.weight(1f)) {
                            SmallChip(
                                cat, category == cat, { category = cat },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    repeat(3 - rowCats.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            Modifier.weight(1f, fill = false).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(shown, key = { it.name }) { preset ->
                val selected = selectedName == preset.name
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().hapticClickable {
                        selectedName = preset.name
                        editor.brushSize = preset.size
                        editor.brushOpacity = preset.opacity
                        editor.brushHardness = preset.hardness
                        editor.brushFlow = preset.flow
                        editor.brushSpacing = preset.spacing
                        editor.brushTexture = preset.texture
                        editor.brushSmoothing = preset.smoothing
                        editor.brushPressureSim = preset.pressureSim
                        editor.tool = if (preset.category == "Borracha") {
                            Tool.BORRACHA
                        } else Tool.PINCEL
                    }
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        BrushStrokePreview(preset, editor.colorFg)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                tr(preset.name), fontSize = 12.5.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${preset.size.roundToInt()}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    HintText("Nenhum pincel com esse nome")
                }
            }
        }
        } else {
        var openSection by remember { mutableStateOf("basico") }
        @Composable
        fun brushSection(id: String, label: String, content: @Composable () -> Unit) {
            val open = openSection == id
            Row(
                Modifier.fillMaxWidth().height(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (open) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer
                    )
                    .hapticClickable { openSection = if (open) "" else id }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr(label), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = if (open) tr("Recolher") else tr("Expandir"),
                    modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(
                visible = open,
                enter = expandVertically(tween(animMs(200))) + fadeIn(tween(animMs(200))),
                exit = shrinkVertically(tween(animMs(180))) + fadeOut(tween(animMs(140)))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) { content() }
            }
        }
        Column(
            Modifier.weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BrushStrokePreview(
                BrushPreset(
                    "atual", "", editor.brushSize, editor.brushOpacity,
                    editor.brushHardness, editor.brushFlow,
                    editor.brushSpacing, editor.brushTexture,
                    editor.brushSmoothing, editor.brushPressureSim
                ),
                editor.colorFg
            )
            brushSection("basico", "Básico") {
                CompactSlider(
                    "Espessura", editor.brushSize, 1f..800f,
                    "${editor.brushSize.roundToInt()}px",
                    { editor.brushSize = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Opacidade", editor.brushOpacity, 0f..1f,
                    "${(editor.brushOpacity * 100).roundToInt()}%",
                    { editor.brushOpacity = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Dureza", editor.brushHardness, 0f..1f,
                    "${(editor.brushHardness * 100).roundToInt()}%",
                    { editor.brushHardness = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Fluxo", editor.brushFlow, 0f..1f,
                    "${(editor.brushFlow * 100).roundToInt()}%",
                    { editor.brushFlow = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
            }
            brushSection("traco", "Traço") {
                CompactSlider(
                    "Estabilizador", editor.brushSmoothing, 0f..1f,
                    if (editor.brushSmoothing < 0.02f) "OFF"
                    else "${(editor.brushSmoothing * 100).roundToInt()}%",
                    { editor.brushSmoothing = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Ponta fina", editor.brushTaper, 0f..1f,
                    "${(editor.brushTaper * 100).roundToInt()}%",
                    { editor.brushTaper = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Espaçamento", editor.brushSpacing, 0.05f..1.5f,
                    "${(editor.brushSpacing * 100).roundToInt()}%",
                    { editor.brushSpacing = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Textura", editor.brushTexture, 0f..1f,
                    "${(editor.brushTexture * 100).roundToInt()}%",
                    { editor.brushTexture = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Desvanecer início", editor.brushFadeStart, 0f..0.8f,
                    "${(editor.brushFadeStart * 100).roundToInt()}%",
                    { editor.brushFadeStart = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                CompactSlider(
                    "Desvanecer fim", editor.brushFadeEnd, 0f..0.8f,
                    "${(editor.brushFadeEnd * 100).roundToInt()}%",
                    { editor.brushFadeEnd = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
            }
            brushSection("pressao", "Pressão") {
                CompactSlider(
                    "Curva pressão", editor.brushPressureCurve, 0.3f..3f,
                    String.format("%.1f", editor.brushPressureCurve),
                    { editor.brushPressureCurve = it }, Modifier.fillMaxWidth(),
                    labelWidth = 104.dp, valueWidth = 44.dp
                )
                Row(
                    Modifier.fillMaxWidth().height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .hapticClickable {
                            editor.brushPressureSim = !editor.brushPressureSim
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("Pressão simulada"), fontSize = 13.sp, maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = editor.brushPressureSim,
                        onCheckedChange = { editor.brushPressureSim = it }
                    )
                }
            }
        }
        }
    }
}


@Composable
private fun LayersPanel(
    editor: EditorState,
    toast: (String) -> Unit,
    availableHeight: androidx.compose.ui.unit.Dp =
        androidx.compose.ui.unit.Dp.Unspecified,
    onAddPhotoLayer: () -> Unit,
    onRename: (Int) -> Unit,
    onOpenEffects: () -> Unit
) {
    val active = editor.active
    val activeIndex = editor.activeIndex
    val tick = editor.tick
    var confirmRasterizeIndex by remember { mutableStateOf<Int?>(null) }
    var dragIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var menuIndex by remember { mutableStateOf<Int?>(null) }
    var editShapeIndex by remember { mutableStateOf<Int?>(null) }
    var maskPropsIndex by remember { mutableStateOf<Int?>(null) }
    var smartSelectIndex by remember { mutableStateOf<Int?>(null) }
    var editVectorIndex by remember { mutableStateOf<Int?>(null) }
    val rowHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        66.dp.toPx()
    }
    val layersContext = LocalContext.current
    val layersScope = rememberCoroutineScope()
    val dragHaptic = rememberHapticClick()
    val replaceSmartLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            layersScope.launch {
                withLoading("Importando foto. Espere um pouco") {
                    val bmp = withContext(Dispatchers.IO) {
                        decodePhoto(layersContext, uri)
                    }
                    if (bmp != null) {
                        editor.replaceActiveSmart(bmp)
                        editor.tool = Tool.TRANSFORMAR
                        toast("Foto encaixada no objeto inteligente")
                    } else toast("Não foi possível abrir a imagem")
                }
            }
        }
    }
    fun changed() {
        editor.isDirty = true
        editor.refresh()
    }
    LaunchedEffect(editor.layers.size) {
        if (menuIndex != null && menuIndex !in editor.layers.indices) menuIndex = null
        if (confirmRasterizeIndex != null &&
            confirmRasterizeIndex !in editor.layers.indices
        ) confirmRasterizeIndex = null
        if (dragIndex != null && dragIndex !in editor.layers.indices) {
            dragIndex = null
            dragOffsetY = 0f
        }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        if (editor.paintOnMask) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallChip(
                    "Pintando na máscara", true,
                    { editor.paintOnMask = false }, true, Icons.Filled.Close
                )
            }
        }
        // Lista estreita e alta + coluna lateral de ações (estilo ibisPaint).
        val screenH = LocalConfiguration.current.screenHeightDp
        val widePanel = LocalConfiguration.current.screenWidthDp > 680
        val landscapePanel = false
        val footerReserve = (if (landscapePanel) 96.dp else 128.dp) +
            if (editor.paintOnMask) 34.dp else 0.dp
        val baseListHeight = when {
            availableHeight != androidx.compose.ui.unit.Dp.Unspecified ->
                (availableHeight - footerReserve).coerceIn(58.dp, 520.dp)
            widePanel -> max(72, screenH - 310).dp
            screenH >= 700 -> (screenH * 0.50f).dp
            screenH >= 540 -> (screenH * 0.44f).dp
            else -> 190.dp
        }
        val visibleLayerCount = editor.layers.count { candidate ->
            candidate.isGroup || candidate.groupId == 0 ||
                editor.layers.firstOrNull {
                    it.isGroup && it.groupId == candidate.groupId
                }?.groupExpanded != false
        }
        val listHeight = minOf(
            baseListHeight.coerceAtLeast(300.dp),
            maxOf(visibleLayerCount.coerceAtLeast(1) * 66, 300).dp
        )
        Row(modifier = Modifier.fillMaxWidth().height(listHeight)) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxHeight()
        ) {
            items(
                editor.layers.indices.reversed().filter { idx ->
                    val candidate = editor.layers.getOrNull(idx)
                    candidate == null || candidate.isGroup ||
                        candidate.groupId == 0 ||
                        editor.layers.firstOrNull {
                            it.isGroup && it.groupId == candidate.groupId
                        }?.groupExpanded != false
                },
                key = { idx ->
                    editor.layers.getOrNull(idx)?.let {
                        System.identityHashCode(it)
                    } ?: idx
                }
            ) { index ->
                val layer = editor.layers.getOrNull(index) ?: return@items
                val selected = index == activeIndex
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = when {
                        selected -> MaterialTheme.colorScheme.primaryContainer
                        layer.isGroup -> MaterialTheme.colorScheme
                            .surfaceVariant.copy(alpha = 0.9f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                            .copy(alpha = 0.55f)
                    },
                    border = when {
                        dragIndex == index -> BorderStroke(
                            1.5.dp, MaterialTheme.colorScheme.primary
                        )
                        selected -> BorderStroke(
                            1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        )
                        else -> BorderStroke(
                            1.dp, MaterialTheme.colorScheme.outlineVariant
                                .copy(alpha = 0.7f)
                        )
                    },
                    shadowElevation = if (dragIndex == index) 6.dp else 0.dp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
                        .offset(
                            y = if (dragIndex == index) {
                                with(androidx.compose.ui.platform.LocalDensity.current) {
                                    dragOffsetY.toDp()
                                }
                            } else 0.dp
                        )
                        .hapticCombinedClickable(
                            onClick = {
                                editor.activeIndex = index
                                editor.paintOnMask = false
                            },
                            onLongClick = {
                                editor.activeIndex = index
                                editor.paintOnMask = false
                                menuIndex = index
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = when {
                            layer.groupId != 0 && !layer.isGroup -> 24.dp
                            layer.clipped && index > 0 -> 30.dp
                            else -> 5.dp
                        },
                            end = 2.dp, top = 4.dp, bottom = 4.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (layer.clipped && index > 0) {
                            Icon(
                                Icons.Filled.ArrowDownward,
                                contentDescription = tr("Recortada para a camada abaixo"),
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (layer.isGroup || layer.groupId != 0) {
                            val tagColors = listOf(
                                Color(0xFFE8B93C), Color(0xFF4C9BE8),
                                Color(0xFF58B368), Color(0xFFE86A92),
                                Color(0xFF9B7EDE), Color(0xFFE8833A)
                            )
                            Box(
                                Modifier.width(4.dp).height(48.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        tagColors[
                                            kotlin.math.abs(layer.groupId) %
                                                tagColors.size
                                        ]
                                    )
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        if (layer.isGroup) {
                            HapticIconButton(
                                onClick = {
                                    layer.groupExpanded = !layer.groupExpanded
                                    changed()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    if (layer.groupExpanded) {
                                        Icons.Filled.ExpandMore
                                    } else Icons.Filled.ChevronRight,
                                    contentDescription = if (layer.groupExpanded) {
                                        tr("Recolher pasta")
                                    } else tr("Expandir pasta"),
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Box(
                            Modifier.size(width = 64.dp, height = 56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(
                                    if (index in editor.selectedLayerIndices) 2.dp
                                    else 1.dp,
                                    if (index in editor.selectedLayerIndices)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(14.dp)
                                )
                                .hapticCombinedClickable(
                                    onClick = {
                                        editor.activeIndex = index
                                        editor.paintOnMask = false
                                        if (layer.isGroup) {
                                            layer.groupExpanded =
                                                !layer.groupExpanded
                                            changed()
                                        } else smartSelectIndex = index
                                    },
                                    onLongClick = { editor.activeIndex = index; editor.paintOnMask = false; menuIndex = index }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val cell = 8.dp.toPx()
                                var yy = 0f
                                var row = 0
                                while (yy < size.height) {
                                    var xx = 0f
                                    var col = 0
                                    while (xx < size.width) {
                                        if ((row + col) % 2 == 1) {
                                            drawRect(
                                                Color(0xFFC9CDD3),
                                                Offset(xx, yy), Size(cell, cell)
                                            )
                                        }
                                        xx += cell; col++
                                    }
                                    yy += cell; row++
                                }
                            }
                            if (layer.isGroup || layer.adjustment != null) {
                                Icon(
                                    if (layer.isGroup) {
                                        if (layer.groupExpanded) {
                                            Icons.Filled.FolderOpen
                                        } else Icons.Filled.Folder
                                    } else Icons.Filled.Tune,
                                    contentDescription = if (layer.isGroup) tr("Pasta")
                                    else tr("Camada de ajuste"),
                                    modifier = Modifier.size(
                                        if (layer.isGroup) 32.dp else 22.dp
                                    ),
                                    tint = if (layer.isGroup) {
                                        Color(0xFF8A6D1F)
                                    } else {
                                        MaterialTheme.colorScheme
                                            .onSurfaceVariant
                                    }
                                )
                            } else {
                                rememberLayerThumbnail(layer.bitmap, if (selected) tick else 0)?.let { thumb ->
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            if (index in editor.selectedLayerIndices) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                        .padding(2.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = tr("Selecionada"),
                                        modifier = Modifier.size(13.dp).padding(2.dp),
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                        layer.mask?.let { mask ->
                            Spacer(Modifier.width(4.dp))
                            Box(
                                Modifier.size(width = 32.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black)
                                    .border(
                                        if (selected && editor.paintOnMask) 2.dp
                                        else 1.dp,
                                        if (selected && editor.paintOnMask)
                                            MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .hapticClickable {
                                        if (editor.activeIndex != index) {
                                            editor.activeIndex = index
                                            editor.paintOnMask = true
                                        } else {
                                            editor.paintOnMask = !editor.paintOnMask
                                        }
                                    }
                            ) {
                                rememberLayerThumbnail(mask, if (selected) tick else 0)?.let { thumb ->
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = tr("Máscara da camada"),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(7.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr(layer.name), fontSize = 13.sp, maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = 1200,
                                        repeatDelayMillis = 900,
                                        velocity = 28.dp
                                    ),
                                fontWeight = if (layer.isGroup) {
                                    FontWeight.Bold
                                } else FontWeight.Normal,
                                color = if (selected)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                buildString {
                                    append("${(layer.opacity * 100).roundToInt()}%")
                                    append("  ")
                                    append(tr(layer.blend.label))
                                    if (layer.isGroup) {
                                        val childCount = editor.layers.count {
                                            !it.isGroup &&
                                                it.groupId == layer.groupId &&
                                                layer.groupId != 0
                                        }
                                        append(tr(" • Pasta ($childCount)"))
                                    }
                                    if (layer.adjustment != null) append(tr(" • Ajuste"))
                                    if (layer.textInfo != null) append(tr(" • Texto"))
                                    if (layer.shapeInfo != null) append(tr(" • Forma"))
                                    if (layer.vectorInfo != null) append(tr(" • Vetor"))
                                    if (layer.cloneOfId != 0) append(tr(" • Clone"))
                                    if (layer.mask != null) append(tr(" • Máscara"))
                                    if (layer.clipped && index > 0) append(tr(" • Recortada"))
                                    if (layer.locked) append(tr(" • Bloqueada"))
                                },
                                fontSize = 10.sp, maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = 1200,
                                        repeatDelayMillis = 900,
                                        velocity = 24.dp
                                    ),
                                color = if (selected)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                        .copy(alpha = 0.75f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (layer.locked) {
                            HapticIconButton(
                                onClick = {
                                    layer.locked = false
                                    editor.refresh()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = tr("Desbloquear camada"),
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        HapticIconButton(
                            onClick = {
                                editor.setLayerVisible(index, !layer.visible)
                                editor.refresh()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                if (layer.visible) Icons.Filled.Visibility
                                else Icons.Filled.VisibilityOff,
                                contentDescription = if (layer.visible)
                                    tr("Ocultar camada") else tr("Mostrar camada"),
                                modifier = Modifier.size(18.dp),
                                tint = if (selected)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            Modifier.size(width = 28.dp, height = 44.dp)
                                .pointerInput(layer) {
                                    detectDragGestures(
                                        onDragStart = {
                                            dragHaptic()
                                            editor.pushUndo("Reordenar camada")
                                            dragIndex = editor.layers.indexOf(layer)
                                                .takeIf { it >= 0 }
                                            dragOffsetY = 0f
                                            dragIndex?.let { editor.activeIndex = it }
                                            editor.paintOnMask = false
                                        },
                                        onDragEnd = {
                                            val dropped = dragIndex
                                            if (dropped != null && !layer.isGroup) {
                                                val above = editor.layers
                                                    .getOrNull(dropped + 1)
                                                if (above != null && above.isGroup) {
                                                    // Dropped right below a
                                                    // folder: join it.
                                                    if (layer.groupId !=
                                                        above.groupId
                                                    ) {
                                                        layer.groupId =
                                                            above.groupId
                                                        above.groupExpanded =
                                                            true
                                                        toast("Camada movida para a pasta")
                                                    }
                                                } else if (layer.groupId != 0) {
                                                    // Still inside only if
                                                    // contiguous below its
                                                    // folder; otherwise the
                                                    // drag took it out.
                                                    val groupIdx = editor.layers
                                                        .indexOfFirst {
                                                            it.isGroup &&
                                                                it.groupId ==
                                                                layer.groupId
                                                        }
                                                    val contiguous =
                                                        groupIdx > dropped &&
                                                            (dropped + 1 until
                                                                groupIdx).all {
                                                                editor.layers[it]
                                                                    .groupId ==
                                                                    layer.groupId
                                                            }
                                                    if (!contiguous) {
                                                        layer.groupId = 0
                                                        toast("Camada tirada da pasta")
                                                    }
                                                }
                                                editor.isDirty = true
                                                editor.refresh()
                                            }
                                            dragIndex = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            dragIndex = null
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            dragOffsetY += dragAmount.y
                                            val current = dragIndex
                                            if (current != null) {
                                                if (dragOffsetY < -rowHeightPx / 2 &&
                                                    current < editor.layers.lastIndex
                                                ) {
                                                    editor.moveLayerTo(
                                                        current, current + 1, false
                                                    )
                                                    dragIndex = current + 1
                                                    dragOffsetY += rowHeightPx
                                                }
                                                val now = dragIndex
                                                if (now != null &&
                                                    dragOffsetY > rowHeightPx / 2 &&
                                                    now > 0
                                                ) {
                                                    editor.moveLayerTo(now, now - 1, false)
                                                    dragIndex = now - 1
                                                    dragOffsetY -= rowHeightPx
                                                }
                                            }
                                            change.consume()
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.DragHandle,
                                contentDescription = tr("Arrastar para reordenar"),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (menuIndex == index) {
                        EikonDropdownMenu(
                            expanded = true,
                            onDismissRequest = { menuIndex = null },
                            modifier = Modifier.width(280.dp)
                                .heightIn(max = 464.dp)
                                
                        ) {
                            Text(
                                tr(layer.name), fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(
                                    horizontal = 14.dp, vertical = 8.dp
                                )
                            )
                            HorizontalDivider()
                            var openCat by remember(menuIndex) {
                                mutableStateOf("basico")
                            }
                            @Composable
                            fun cat(id: String, label: String, content: @Composable () -> Unit) {
                                HapticDropdownMenuItem(
                                    text = {
                                        Text(
                                            tr(label), fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            if (openCat == id) Icons.Filled.ExpandLess
                                            else Icons.Filled.ExpandMore,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    },
                                    onClick = {
                                        openCat = if (openCat == id) "" else id
                                    },
                                    modifier = Modifier.height(36.dp)
                                )
                                AnimatedVisibility(
                                    visible = openCat == id,
                                    enter = expandVertically(tween(animMs(260), easing = FastOutSlowInEasing)) + fadeIn(tween(animMs(200))),
                                    exit = shrinkVertically(tween(animMs(220), easing = FastOutSlowInEasing)) + fadeOut(tween(animMs(140)))
                                ) {
                                    Column { content() }
                                }
                            }
                            @Composable
                            fun mi(label: String, icon: ImageVector, act: () -> Unit) {
                                HapticDropdownMenuItem(
                                    text = { Text(tr(label), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = {
                                        Icon(
                                            icon, contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    },
                                    onClick = { menuIndex = null; act() },
                                    modifier = Modifier.height(38.dp)
                                )
                            }
                            cat("basico", "Básico") {
                            mi("Renomear", Icons.Filled.TextFields) { onRename(index) }
                            mi("Duplicar", Icons.Filled.ContentCopy) {
                                editor.duplicateLayer(index)
                            }
                            mi("Clonar vinculado", Icons.Filled.Link) {
                                editor.cloneLayerLinked(index)
                            }
                            if (layer.cloneOfId != 0) {
                                mi("Desvincular clone", Icons.Filled.LinkOff) {
                                    editor.unlinkClone(index)
                                }
                            }
                            if (layer.shapeInfo != null) {
                                mi("Editar forma", Icons.Filled.Category) {
                                    editShapeIndex = index
                                }
                            }
                            if (layer.vectorInfo != null) {
                                mi("Editar vetor", Icons.Filled.Gesture) {
                                    editVectorIndex = index
                                }
                                mi("Editar âncoras", Icons.Filled.Gesture) {
                                    if (editor.loadVectorIntoPen(index)) {
                                        toast("Ajuste as âncoras e toque em Traçar ou Preencher")
                                    }
                                }
                            }
                            if (index > 0) {
                                mi("Mesclar para baixo", Icons.Filled.CallMerge) {
                                    editor.mergeDown(index)
                                }
                                mi(
                                    if (layer.clipped) "Soltar recorte"
                                    else "Recortar para a de baixo",
                                    Icons.Filled.SubdirectoryArrowRight
                                ) { editor.toggleClipping(index) }
                            }
                            mi("Mesclar visíveis", Icons.Filled.Layers) {
                                editor.mergeVisible()
                            }
                            mi("Modo solo (só esta)", Icons.Filled.Visibility) {
                                editor.soloLayer(index)
                            }
                            mi("Mostrar todas", Icons.Filled.Visibility) {
                                editor.showAllLayers()
                            }
                            mi("Branco → transparente", Icons.Filled.AutoFixHigh) {
                                if (!editor.colorToTransparent(index, true)) {
                                    toast("Camada bloqueada")
                                }
                            }
                            mi("Preto → transparente", Icons.Filled.AutoFixHigh) {
                                if (!editor.colorToTransparent(index, false)) {
                                    toast("Camada bloqueada")
                                }
                            }
                            }
                            cat("mascara", "Máscara e transformação") {
                            mi(
                                if (layer.mask == null) "Adicionar máscara"
                                else "Aplicar máscara",
                                Icons.Filled.Circle
                            ) {
                                if (layer.mask == null) editor.addMask(index)
                                else {
                                    editor.applyMask(index)
                                    editor.paintOnMask = false
                                }
                            }
                            if (layer.mask != null) {
                                mi("Propriedades da máscara", Icons.Filled.Tune) {
                                    maskPropsIndex = index
                                }
                                mi("Selecionar da máscara", Icons.Filled.SelectAll) {
                                    if (editor.selectFromMask(index)) {
                                        toast("Seleção criada da máscara")
                                    }
                                }
                                mi("Inverter máscara", Icons.Filled.InvertColors) {
                                    editor.invertMask(index)
                                }
                                mi("Excluir máscara", Icons.Filled.Delete) {
                                    editor.deleteMask(index)
                                }
                            }
                            mi("Espelhar camada", Icons.Filled.Flip) {
                                if (!editor.flipLayer(index, true)) {
                                    toast("Camada bloqueada")
                                }
                            }
                            mi("Espelhar camada vertical", Icons.Filled.SwapVert) {
                                if (!editor.flipLayer(index, false)) {
                                    toast("Camada bloqueada")
                                }
                            }
                            mi("Girar camada 90°", Icons.Filled.RotateRight) {
                                if (!editor.rotateLayer90(index, true)) {
                                    toast("Camada bloqueada")
                                }
                            }
                            mi(
                                if (layer.locked) "Desbloquear" else "Bloquear",
                                if (layer.locked) Icons.Filled.LockOpen
                                else Icons.Filled.Lock
                            ) {
                                editor.setLayerLocked(index, !layer.locked)
                            }
                            mi(
                                if (editor.alphaLock) "Travar alfa: ligado"
                                else "Travar alfa: desligado",
                                Icons.Filled.Lock
                            ) { editor.alphaLock = !editor.alphaLock }
                            }
                            cat("objeto", "Objeto e estilo") {
                            if (layer.smartSource != null || layer.svgSource != null) {
                                mi("Substituir objeto", Icons.Filled.Image) {
                                    replaceSmartLauncher.launch(arrayOf("image/*"))
                                }
                                mi("Rasterizar objeto", Icons.Filled.Image) {
                                    editor.rasterizeActiveSmart()
                                }
                            } else {
                                mi("Objeto inteligente", Icons.Filled.Style) {
                                    editor.convertActiveToSmart()
                                    toast("Camada convertida em objeto inteligente")
                                }
                            }
                            if (layer.textInfo != null ||
                                layer.smartSource != null ||
                                layer.svgSource != null ||
                                layer.shapeInfo != null ||
                                layer.vectorInfo != null ||
                                layer.cloneOfId != 0 ||
                                layer.effects.anyOn
                            ) {
                                mi("Rasterizar camada", Icons.Filled.Image) {
                                    confirmRasterizeIndex = index
                                }
                            }
                            mi("Copiar estilo", Icons.Filled.ContentCopy) {
                                if (editor.copyLayerStyle(index)) {
                                    toast("Estilo copiado")
                                }
                            }
                            mi("Colar estilo", Icons.Filled.ContentPaste) {
                                if (!editor.pasteLayerStyle(index)) {
                                    toast("Nenhum estilo copiado")
                                }
                            }
                            mi(
                                if (layer.effects.anyOn) "Ocultar efeitos"
                                else "Mostrar efeitos",
                                Icons.Filled.Style
                            ) { editor.toggleAllEffects(index) }
                            mi(
                                if (index in editor.selectedLayerIndices)
                                    "Desselecionar" else "Selecionar (multi)",
                                Icons.Filled.CheckCircle
                            ) { editor.toggleLayerSelected(index) }
                            }
                            if (!layer.isGroup) {
                            cat("pasta", "Pasta") {
                            mi("Nova pasta com esta camada", Icons.Filled.CreateNewFolder) {
                                editor.newFolderWithLayer(index)
                            }
                            editor.layers.filter { it.isGroup }.forEach { folder ->
                                if (layer.groupId != folder.groupId) {
                                    mi(
                                        tr("Mover para: ") + tr(folder.name),
                                        Icons.Filled.Folder
                                    ) {
                                        editor.moveLayerToFolder(
                                            index, folder.groupId
                                        )
                                    }
                                }
                            }
                            if (layer.groupId != 0) {
                                mi("Tirar da pasta", Icons.Filled.FolderOff) {
                                    editor.moveLayerToFolder(index, 0)
                                }
                            }
                            }
                            }
                            cat("alinhar", "Alinhar e selecionar") {
                            mi("Alinhar à esquerda", Icons.Filled.AlignHorizontalLeft) {
                                editor.alignLayers("esquerda")
                            }
                            mi("Alinhar ao centro horizontal", Icons.Filled.AlignHorizontalCenter) {
                                editor.alignLayers("centroH")
                            }
                            mi("Alinhar à direita", Icons.Filled.AlignHorizontalRight) {
                                editor.alignLayers("direita")
                            }
                            mi("Alinhar ao topo", Icons.Filled.AlignVerticalTop) {
                                editor.alignLayers("topo")
                            }
                            mi("Alinhar ao centro vertical", Icons.Filled.AlignVerticalCenter) {
                                editor.alignLayers("centroV")
                            }
                            mi("Alinhar à base", Icons.Filled.AlignVerticalBottom) {
                                editor.alignLayers("base")
                            }
                            if (editor.selectedLayerIndices.size >= 3) {
                                mi("Distribuir horizontalmente", Icons.Filled.HorizontalDistribute) {
                                    editor.distributeLayers(true)
                                }
                                mi("Distribuir verticalmente", Icons.Filled.VerticalDistribute) {
                                    editor.distributeLayers(false)
                                }
                            }
                            if (editor.selectedLayerIndices.size >= 2) {
                                mi("Agrupar selecionadas", Icons.Filled.CreateNewFolder) {
                                    editor.groupSelectedLayers()
                                }
                                mi("Mesclar selecionadas", Icons.Filled.CallMerge) {
                                    editor.mergeSelectedLayers()
                                }
                                mi("Excluir selecionadas", Icons.Filled.DeleteSweep) {
                                    editor.deleteSelectedLayers()
                                }
                            }
                            mi("Máscara vetorial da caneta", Icons.Filled.Gesture) {
                                if (!editor.vectorMaskFromPen(index)) {
                                    toast("Desenhe um caminho fechado com a caneta")
                                }
                            }
                            mi("Excluir camada", Icons.Filled.Delete) {
                                when {
                                    editor.layers.size <= 1 -> toast(
                                        "O documento precisa de ao menos uma camada"
                                    )
                                    layer.locked -> toast("Camada bloqueada")
                                    else -> {
                                        editor.deleteLayer(index)
                                        editor.paintOnMask = false
                                        toast("Camada excluída. Toque em desfazer para voltar.")
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
        // Coluna lateral de ações
        Column(
            modifier = Modifier.width(54.dp).padding(start = 8.dp, end = 2.dp)
                .height(listHeight)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            var addLayerOpen by remember { mutableStateOf(false) }
            Box {
                LayerSideButton(Icons.Filled.Add, "Adicionar camada ou pasta") {
                    addLayerOpen = true
                }
                EikonDropdownMenu(
                    expanded = addLayerOpen,
                    onDismissRequest = { addLayerOpen = false },
                ) {
                    HapticDropdownMenuItem(
                        text = { Text(tr("Camada vazia"), fontSize = 14.sp) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Add, contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            editor.addLayer()
                            addLayerOpen = false
                        }
                    )
                    HapticDropdownMenuItem(
                        text = { Text(tr("Nova pasta"), fontSize = 14.sp) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.CreateNewFolder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            editor.addGroupLayer()
                            addLayerOpen = false
                        }
                    )
                    HorizontalDivider()
                    HapticDropdownMenuItem(
                        text = { Text(tr("Foto como camada"), fontSize = 14.sp) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            addLayerOpen = false
                            onAddPhotoLayer()
                        }
                    )
                    HapticDropdownMenuItem(
                        text = {
                            Text(tr("Nova camada de cor"), fontSize = 14.sp)
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.FormatPaint,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            editor.addSolidColorLayer()
                            addLayerOpen = false
                        }
                    )
                    HapticDropdownMenuItem(
                        text = {
                            Text(
                                tr("Camada vetorial (caneta)"),
                                fontSize = 14.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Gesture,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            editor.addLayer()
                            editor.tool = Tool.CANETA
                            addLayerOpen = false
                            toast("Desenhe o caminho vetorial com a caneta")
                        }
                    )
                    HapticDropdownMenuItem(
                        text = {
                            Text(
                                tr("Camada a partir da tela"),
                                fontSize = 14.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            editor.stampVisible(tr("Camada do visível"))
                            addLayerOpen = false
                        }
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.width(26.dp).padding(vertical = 3.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            )
            LayerSideButton(
                Icons.Filled.ContentCopy, "Duplicar camada", active != null
            ) {
                if (activeIndex in editor.layers.indices) {
                    editor.duplicateLayer(activeIndex)
                }
            }
            LayerSideButton(
                Icons.Filled.CallMerge, "Mesclar para baixo",
                active != null
            ) {
                val below = editor.layers.getOrNull(activeIndex - 1)
                when {
                    active == null -> Unit
                    activeIndex <= 0 || below == null ->
                        toast("Não há camada abaixo para mesclar")
                    active.isGroup || below.isGroup ->
                        toast("Pastas não mesclam para baixo")
                    active.adjustment != null || below.adjustment != null ->
                        toast("Camada de ajuste não mescla para baixo")
                    active.locked || below.locked ->
                        toast("Camada bloqueada")
                    else -> {
                        editor.mergeDown(activeIndex)
                        toast("Camadas mescladas")
                    }
                }
            }
            LayerSideButton(
                Icons.Filled.Delete, "Excluir camada", active != null
            ) {
                when {
                    editor.layers.size <= 1 ->
                        toast("O documento precisa de ao menos uma camada")
                    active?.locked == true -> toast("Camada bloqueada")
                    activeIndex in editor.layers.indices -> {
                        editor.deleteLayer(activeIndex)
                        editor.paintOnMask = false
                        toast("Camada excluída. Toque em desfazer para voltar.")
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.width(26.dp).padding(vertical = 3.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            )
            LayerSideButton(
                Icons.Filled.Style,
                if (active?.effects?.anyOn == true) "Efeitos (ligados)"
                else "Efeitos",
                active != null
            ) { onOpenEffects() }
            var adjustmentOpen by remember { mutableStateOf(false) }
            val adjustmentLayerThumbs = rememberPresetThumbs(
                listOf(adjustmentOpen, tick, activeIndex, editor.colorFg)
            ) {
                if (!adjustmentOpen) return@rememberPresetThumbs emptyMap()
                val thumb = thumbSource(editor) ?: return@rememberPresetThumbs emptyMap()
                fun preset(k: AdjustmentKind): Bitmap = when (k) {
                    AdjustmentKind.BRIGHTNESS_CONTRAST ->
                        matrixBitmap(thumb, adjustmentMatrix(0.08f, 1.3f, 1f, 0f))
                    AdjustmentKind.HUE_SATURATION ->
                        matrixBitmap(thumb, adjustmentMatrix(0f, 1f, 1.6f, 35f))
                    AdjustmentKind.LEVELS -> levelsBitmap(thumb, 0.12f, 0.88f, 1.15f)
                    AdjustmentKind.CURVES -> curvesChannelsBitmap(
                        thumb,
                        listOf(0f to 0f, 0.25f to 0.14f, 0.5f to 0.5f, 0.75f to 0.86f, 1f to 1f),
                        listOf(0f to 0f, 0.5f to 0.5f, 1f to 1f),
                        listOf(0f to 0f, 0.5f to 0.5f, 1f to 1f),
                        listOf(0f to 0f, 0.5f to 0.5f, 1f to 1f)
                    )
                    AdjustmentKind.COLOR_BALANCE ->
                        matrixBitmap(thumb, adjustmentMatrix(0f, 1f, 1.2f, -25f))
                    AdjustmentKind.GRADIENT_MAP ->
                        gradientMapBitmap(thumb, AndroidColor.BLACK, editor.colorFg, AndroidColor.WHITE)
                    AdjustmentKind.INVERT -> matrixBitmap(thumb, filterMatrix("Inverter"))
                    AdjustmentKind.POSTERIZE -> posterizeBitmap(thumb, 5)
                    AdjustmentKind.THRESHOLD -> thresholdBitmap(thumb, 0.5f)
                    AdjustmentKind.BLACK_WHITE -> matrixBitmap(thumb, filterMatrix("Preto e branco"))
                    AdjustmentKind.SELECTIVE_COLOR -> selectiveColorBitmap(thumb, 210f, 70f, 1.3f)
                    AdjustmentKind.CHANNEL_MIXER ->
                        matrixBitmap(thumb, adjustmentMatrix(0f, 1f, 1.2f, 60f))
                    AdjustmentKind.PHOTO_FILTER ->
                        matrixBitmap(thumb, adjustmentMatrix(0.04f, 1f, 1.25f, -18f))
                    AdjustmentKind.EXPOSURE ->
                        matrixBitmap(thumb, adjustmentMatrix(0.12f, 1.05f, 1f, 0f))
                    AdjustmentKind.VIBRANCE ->
                        matrixBitmap(thumb, adjustmentMatrix(0f, 1f, 1.45f, 0f))
                    AdjustmentKind.COLOR_LOOKUP ->
                        matrixBitmap(thumb, adjustmentMatrix(0f, 1f, 1.2f, -40f))
                }
                AdjustmentKind.entries.associate {
                    it.name to runCatching { preset(it) }.getOrDefault(thumb)
                }
            }
            Box {
                LayerSideButton(
                    Icons.Filled.Tune, "Camada de ajuste ou pasta",
                    active != null
                ) { adjustmentOpen = true }
                EikonDropdownMenu(
                    expanded = adjustmentOpen,
                    onDismissRequest = { adjustmentOpen = false },
                    modifier = Modifier.width(280.dp).heightIn(max = 328.dp)
                        ,
                    offset = androidx.compose.ui.unit.DpOffset((-236).dp, 8.dp)
                ) {
                    AdjustmentKind.entries.forEach { adjKind ->
                        HapticDropdownMenuItem(
                            text = { Text(tr(adjKind.label), fontSize = 14.sp) },
                            leadingIcon = {
                                val bmp = adjustmentLayerThumbs[adjKind.name]
                                Box(
                                    Modifier.size(40.dp).clip(RoundedCornerShape(14.dp))
                                ) {
                                    CheckerBackground(Modifier.fillMaxSize())
                                    if (bmp != null && !bmp.isRecycled) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = tr(adjKind.label),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            },
                            onClick = {
                                editor.addAdjustmentLayer(adjKind)
                                adjustmentOpen = false
                                toast("Camada de ajuste criada")
                            }
                        )
                    }
                }
            }
            Box {
                var sideMenuOpen by remember { mutableStateOf(false) }
                LayerSideButton(
                    Icons.Filled.MoreVert, "Mais ações da camada",
                    active != null
                ) { sideMenuOpen = true }
                EikonDropdownMenu(
                    expanded = sideMenuOpen,
                    onDismissRequest = { sideMenuOpen = false },
                    modifier = Modifier.width(276.dp).heightIn(max = 354.dp)
                        ,
                    offset = androidx.compose.ui.unit.DpOffset((-224).dp, 8.dp)
                ) {
                    if (active != null) {
                        Text(
                            tr(active.name), fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(
                                horizontal = 14.dp, vertical = 8.dp
                            )
                        )
                        HorizontalDivider()
                        @Composable
                        fun sideItem(
                            label: String, icon: ImageVector,
                            act: () -> Unit
                        ) {
                            HapticDropdownMenuItem(
                                text = {
                                    Text(
                                        tr(label), fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        icon, contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                },
                                onClick = { sideMenuOpen = false; act() },
                                modifier = Modifier.height(38.dp)
                            )
                        }
                        sideItem("Renomear", Icons.Filled.TextFields) {
                            onRename(activeIndex)
                        }
                        sideItem("Duplicar", Icons.Filled.ContentCopy) {
                            editor.duplicateLayer(activeIndex)
                        }
                        sideItem("Efeitos", Icons.Filled.Style) {
                            onOpenEffects()
                        }
                        if (activeIndex > 0) {
                            sideItem(
                                "Mesclar para baixo",
                                Icons.Filled.CallMerge
                            ) { editor.mergeDown(activeIndex) }
                            sideItem(
                                if (active.clipped) "Soltar recorte"
                                else "Recortar para a de baixo",
                                Icons.Filled.SubdirectoryArrowRight
                            ) { editor.toggleClipping(activeIndex) }
                        }
                        sideItem(
                            if (active.mask == null) "Adicionar máscara"
                            else "Aplicar máscara",
                            Icons.Filled.Circle
                        ) {
                            if (active.mask == null) {
                                editor.addMask(activeIndex)
                            } else {
                                editor.applyMask(activeIndex)
                                editor.paintOnMask = false
                            }
                        }
                        sideItem("Mesclar visíveis", Icons.Filled.Layers) {
                            editor.mergeVisible()
                        }
                        sideItem("Camada do visível", Icons.Filled.ContentCopy) {
                            editor.stampVisible()
                        }
                        sideItem(
                            if (active.locked) "Desbloquear camada"
                            else "Bloquear camada",
                            if (active.locked) Icons.Filled.LockOpen
                            else Icons.Filled.Lock
                        ) {
                            editor.setLayerLocked(
                                activeIndex, !active.locked
                            )
                        }
                        sideItem("Excluir camada", Icons.Filled.Delete) {
                            editor.deleteLayer(activeIndex)
                        }
                    }
                }
            }
        }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (active != null) {
            // Mesclagem + opacidade embaixo, como no ibisPaint
            Row(
                modifier = Modifier.fillMaxWidth()
                    .height(if (landscapePanel) 38.dp else 42.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                var blendOpen by remember { mutableStateOf(false) }
                var blendOriginal by remember { mutableStateOf(active.blend) }
                Box(Modifier.weight(1f)) {
                    SmallChip(active.blend.label, false, {
                        blendOriginal = active.blend
                        blendOpen = true
                    }, true, Icons.Filled.ExpandMore, Modifier.fillMaxWidth())
                    EikonDropdownMenu(
                        expanded = blendOpen,
                        onDismissRequest = { blendOpen = false },
                        modifier = Modifier.width(280.dp)
                            .heightIn(max = 344.dp)
                            
                    ) {
                        BlendKind.entries.groupBy { it.category }.forEach {
                            (category, modes) ->
                            Text(
                                tr(category), fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(
                                    start = 14.dp, top = 10.dp, bottom = 2.dp
                                )
                            )
                            modes.forEach { blend ->
                                HapticDropdownMenuItem(
                                    text = { Text(tr(blend.label), fontSize = 14.sp) },
                                    leadingIcon = {
                                        if (active.blend == blend) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = tr("Selecionado"),
                                                modifier = Modifier.size(17.dp)
                                            )
                                        } else {
                                            Spacer(Modifier.size(17.dp))
                                        }
                                    },
                                    onClick = {
                                        active.blend = blend
                                        editor.isDirty = true; editor.refresh()
                                    }
                                )
                            }
                        }
                        HorizontalDivider()
                        HapticDropdownMenuItem(
                            text = { Text(tr("Cancelar"), fontSize = 14.sp) },
                            onClick = {
                                active.blend = blendOriginal
                                editor.isDirty = true
                                editor.refresh()
                                blendOpen = false
                            }
                        )
                        HapticDropdownMenuItem(
                            text = { Text(tr("Confirmar"), fontSize = 14.sp) },
                            onClick = {
                                val chosen = active.blend
                                if (chosen != blendOriginal) {
                                    active.blend = blendOriginal
                                    editor.setLayerBlend(activeIndex, chosen)
                                }
                                blendOpen = false
                            }
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                HapticIconButton(
                    onClick = {
                        editor.setLayerLocked(activeIndex, !active.locked)
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        if (active.locked) Icons.Filled.Lock
                        else Icons.Filled.LockOpen,
                        contentDescription = if (active.locked)
                            tr("Desbloquear camada") else tr("Bloquear camada"),
                        modifier = Modifier.size(18.dp),
                        tint = if (active.locked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth()
                    .height(if (landscapePanel) 38.dp else 42.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${(active.opacity * 100).roundToInt()}%",
                    fontSize = 12.sp, textAlign = TextAlign.End,
                    modifier = Modifier.width(40.dp)
                )
                HapticIconButton(
                    onClick = {
                        editor.setLayerOpacity(activeIndex, active.opacity - 0.05f)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Filled.Remove, contentDescription = tr("Menos opacidade"),
                        modifier = Modifier.size(18.dp)
                    )
                }
                HapticSlider(
                    value = active.opacity.coerceIn(0f, 1f),
                    onValueChange = {
                        editor.setLayerOpacity(activeIndex, it)
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    thumb = { NormalSliderThumb() },
                    track = { state -> NormalSliderTrack(state) }
                )
                HapticIconButton(
                    onClick = {
                        editor.setLayerOpacity(activeIndex, active.opacity + 0.05f)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Filled.Add, contentDescription = tr("Mais opacidade"),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }


    smartSelectIndex?.let { index ->
        val layer = editor.layers.getOrNull(index)
        if (layer == null) {
            smartSelectIndex = null
        } else {
            val scope = rememberCoroutineScope()
            var busy by remember(index) { mutableStateOf(false) }
            fun smart(invert: Boolean) {
                if (busy) return
                busy = true
                scope.launch {
                    withLoading {
                        val src = layer.bitmap.copy(
                            Bitmap.Config.ARGB_8888, false
                        )
                        val result = withContext(Dispatchers.Default) {
                            segmentSubject(src)
                        }
                        busy = false
                        if (result == null) {
                            toast("Não foi possível detectar o assunto")
                        } else {
                            val alpha = withContext(Dispatchers.Default) {
                                refineSubjectAlpha(
                                    result, editor.docW, editor.docH, 0.5f, 2f
                                )
                            }
                            editor.selectFromAlphaBytes(alpha, invert)
                            toast(
                                if (invert) "Fundo selecionado"
                                else "Assunto selecionado"
                            )
                            smartSelectIndex = null
                        }
                    }
                }
            }
            TouchSheet(
                onDismissRequest = { smartSelectIndex = null },
                title = {
                    Text(
                        tr("Selecionar"), fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        HapticTextButton(
                            onClick = { smart(false) }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (busy) tr("Detectando...")
                                else tr("Assunto / elemento"),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HapticTextButton(
                            onClick = { smart(true) }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Fundo"), modifier = Modifier.weight(1f))
                        }
                        HapticTextButton(
                            onClick = {
                                if (editor.selectFromLayerAlpha(index)) {
                                    toast("Conteúdo da camada selecionado")
                                }
                                smartSelectIndex = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Conteúdo da camada"), modifier = Modifier.weight(1f))
                        }
                        if (layer.mask != null) {
                            HapticTextButton(
                                onClick = {
                                    editor.selectFromMask(index)
                                    smartSelectIndex = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Circle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(tr("Máscara"), modifier = Modifier.weight(1f))
                            }
                        }
                        HapticTextButton(
                            onClick = {
                                editor.invertSelection()
                                toast("Seleção invertida")
                                smartSelectIndex = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.InvertColors, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Inverter seleção"), modifier = Modifier.weight(1f))
                        }
                        HapticTextButton(
                            onClick = {
                                editor.toggleLayerSelected(index)
                                smartSelectIndex = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Marcar para mesclar"), modifier = Modifier.weight(1f))
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    HapticTextButton(onClick = { smartSelectIndex = null }) {
                        Text(tr("Cancelar"))
                    }
                }
            )
        }
    }
    maskPropsIndex?.let { index ->
        val layer = editor.layers.getOrNull(index)
        if (layer?.mask == null) {
            maskPropsIndex = null
        } else {
            var density by remember(index) {
                mutableFloatStateOf(layer.maskDensity)
            }
            var feather by remember(index) {
                mutableFloatStateOf(layer.maskFeather)
            }
            var edge by remember(index) {
                mutableFloatStateOf(layer.maskEdgeContrast)
            }
            TouchSheet(
                onDismissRequest = { maskPropsIndex = null },
                title = {
                    Text(
                        tr("Propriedades da máscara"), fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Column {
                        CompactSlider(
                            "Densidade", density, 0f..1f,
                            "${(density * 100).roundToInt()}%",
                            { density = it }, Modifier.fillMaxWidth(),
                            labelWidth = 64.dp, valueWidth = 40.dp
                        )
                        CompactSlider(
                            "Suavizar", feather, 0f..24f,
                            "${feather.roundToInt()} px",
                            { feather = it }, Modifier.fillMaxWidth(),
                            labelWidth = 64.dp, valueWidth = 40.dp
                        )
                        CompactSlider(
                            "Refinar borda", edge, -1f..1f,
                            "${(edge * 100).roundToInt()}%",
                            { edge = it }, Modifier.fillMaxWidth(),
                            labelWidth = 64.dp, valueWidth = 40.dp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            SmallChip("Inverter", false, {
                                editor.invertMask(index)
                            }, true, Icons.Filled.InvertColors)
                            SmallChip("Selecionar máscara", false, {
                                if (editor.selectFromMask(index)) {
                                    toast("Seleção criada da máscara")
                                }
                                maskPropsIndex = null
                            }, true, Icons.Filled.SelectAll)
                        }
                    }
                },
                confirmButton = {
                    HapticButton(onClick = {
                        editor.setMaskProperties(index, density, feather, edge)
                        maskPropsIndex = null
                    }) { Text(tr("Aplicar")) }
                },
                dismissButton = {
                    HapticTextButton(onClick = { maskPropsIndex = null }) {
                        Text(tr("Cancelar"))
                    }
                }
            )
        }
    }
    editShapeIndex?.let { index ->
        val info = editor.layers.getOrNull(index)?.shapeInfo
        if (info == null) {
            editShapeIndex = null
        } else {
            var kind by remember(index) { mutableStateOf(info.kind) }
            var filled by remember(index) { mutableStateOf(info.filled) }
            var stroke by remember(index) { mutableFloatStateOf(info.strokeWidth) }
            var scale by remember(index) { mutableFloatStateOf(1f) }
            var useFg by remember(index) { mutableStateOf(false) }
            TouchSheet(
                onDismissRequest = { editShapeIndex = null },
                title = { Text(tr("Editar forma")) },
                text = {
                    Column {
                        ChipGrid(
                            listOf(
                                ShapeKind.LINHA to "Linha",
                                ShapeKind.RETANGULO to "Retângulo",
                                ShapeKind.ELIPSE to "Elipse",
                                ShapeKind.TRIANGULO to "Triângulo",
                                ShapeKind.ESTRELA to "Estrela",
                                ShapeKind.HEXAGONO to "Hexágono"
                            ).map { (k, label) ->
                                ChipSpec(label, selected = kind == k) {
                                    kind = k
                                }
                            },
                            columns = 3
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.hapticClickable { filled = !filled }
                                .padding(top = 8.dp)
                        ) {
                            HapticCheckbox(checked = filled, onCheckedChange = { filled = it })
                            Text(tr("Preenchida"), fontSize = 14.sp)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.hapticClickable { useFg = !useFg }
                        ) {
                            HapticCheckbox(checked = useFg, onCheckedChange = { useFg = it })
                            Text(tr("Usar cor atual"), fontSize = 14.sp)
                        }
                        CompactSlider(
                            "Espessura", stroke, 1f..120f,
                            "${stroke.roundToInt()} px", { stroke = it },
                            Modifier.fillMaxWidth(), labelWidth = 72.dp
                        )
                        CompactSlider(
                            "Tamanho", scale * 100f, 10f..300f,
                            "${(scale * 100).roundToInt()}%",
                            { scale = it / 100f },
                            Modifier.fillMaxWidth(), labelWidth = 72.dp
                        )
                    }
                },
                confirmButton = {
                    HapticButton(onClick = {
                        editor.updateShapeLayer(
                            index, kind, filled, stroke,
                            if (useFg) editor.colorFg else info.color, scale
                        )
                        editShapeIndex = null
                    }) { Text(tr("Aplicar")) }
                },
                dismissButton = {
                    HapticTextButton(onClick = { editShapeIndex = null }) {
                        Text(tr("Cancelar"))
                    }
                }
            )
        }
    }
    editVectorIndex?.let { index ->
        val info = editor.layers.getOrNull(index)?.vectorInfo
        if (info == null) {
            editVectorIndex = null
        } else {
            var filled by remember(index) { mutableStateOf(info.filled) }
            var stroke by remember(index) { mutableFloatStateOf(info.strokeWidth) }
            var useFg by remember(index) { mutableStateOf(false) }
            TouchSheet(
                onDismissRequest = { editVectorIndex = null },
                title = { Text(tr("Editar vetor")) },
                text = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.hapticClickable { filled = !filled }
                        ) {
                            HapticCheckbox(checked = filled, onCheckedChange = { filled = it })
                            Text(tr("Preenchido"), fontSize = 14.sp)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.hapticClickable { useFg = !useFg }
                        ) {
                            HapticCheckbox(checked = useFg, onCheckedChange = { useFg = it })
                            Text(tr("Usar cor atual"), fontSize = 14.sp)
                        }
                        CompactSlider(
                            "Espessura", stroke, 1f..120f,
                            "${stroke.roundToInt()} px", { stroke = it },
                            Modifier.fillMaxWidth(), labelWidth = 72.dp
                        )
                        HintText("Para mover os pontos, use Editar âncoras no menu da camada.")
                    }
                },
                confirmButton = {
                    HapticButton(onClick = {
                        editor.updateVectorLayer(
                            index, filled, stroke,
                            if (useFg) editor.colorFg else info.color
                        )
                        editVectorIndex = null
                    }) { Text(tr("Aplicar")) }
                },
                dismissButton = {
                    HapticTextButton(onClick = { editVectorIndex = null }) {
                        Text(tr("Cancelar"))
                    }
                }
            )
        }
    }
    confirmRasterizeIndex?.let { index ->
        TouchSheet(
            onDismissRequest = { confirmRasterizeIndex = null },
            title = { Text(tr("Rasterizar camada?")) },
            text = {
                Text(
                    tr("Texto, objeto inteligente e efeitos serão gravados nos pixels e não poderão mais ser editados separadamente. Dá para desfazer.")
                )
            },
            confirmButton = {
                HapticButton(onClick = {
                    editor.rasterizeLayer(index)
                    confirmRasterizeIndex = null
                    toast("Camada rasterizada")
                }) { Text(tr("Rasterizar")) }
            },
            dismissButton = {
                HapticTextButton(onClick = { confirmRasterizeIndex = null }) {
                    Text(tr("Cancelar"))
                }
            }
        )
    }
}
private enum class AdjustKind(val label: String) {
    BASICO("Básico"), NIVEIS("Níveis"), CURVAS("Curvas"), EXPOSICAO("Exposição"),
    POSTERIZAR("Posterizar"), LIMIAR("Limiar"), INVERTER("Inverter"),
    CINZA("Cinza"), SEPIA("Sépia"), COLORIZAR("Colorizar"),
    MAPA("Mapa de degradê"), DUOTOM("Duotom"), SELETIVA("Cor seletiva"),
    SUBSTITUIR("Substituir cor"), AUTO_TOM("Tom automático"),
    AUTO_COR("Cor automática"), CLARIDADE("Claridade"),
    NEVOA("Remover névoa")
}

private fun previewSource(editor: EditorState): Pair<Bitmap, Float>? {
    val src = editor.activeCopy() ?: return null
    val maxDim = 720
    val largest = max(src.width, src.height)
    if (largest <= maxDim) return src to 1f
    val scale = maxDim.toFloat() / largest
    val scaled = Bitmap.createScaledBitmap(
        src,
        max(1, (src.width * scale).roundToInt()),
        max(1, (src.height * scale).roundToInt()),
        true
    )
    return scaled to scale
}

@Composable
private fun HistogramView(editor: EditorState) {
    var hist by remember { mutableStateOf<Array<IntArray>?>(null) }
    LaunchedEffect(editor.tick, editor.activeIndex) {
        delay(250)
        hist = withContext(Dispatchers.Default) {
            runCatching {
                histogramOf(editor.renderPreviewScaled(null, 720))
            }.getOrNull()
        }
    }
    val data = hist ?: return
    val surface = MaterialTheme.colorScheme.surfaceVariant
    Column {
        Text(
            tr("Histograma"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Canvas(
            modifier = Modifier.fillMaxWidth().height(64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(surface.copy(alpha = 0.45f))
        ) {
            val maxCount = data.maxOf { channel -> channel.max() }
                .coerceAtLeast(1).toFloat()
            val barW = size.width / 256f
            val colors = listOf(
                Color(0xFFE5484D), Color(0xFF46A758), Color(0xFF3E7BFA)
            )
            for (ch in 0..2) {
                for (v in 0..255) {
                    val frac = kotlin.math.sqrt(data[ch][v] / maxCount)
                    if (frac <= 0f) continue
                    val barH = frac * size.height
                    drawRect(
                        color = colors[ch].copy(alpha = 0.55f),
                        topLeft = Offset(v * barW, size.height - barH),
                        size = Size(barW + 0.5f, barH)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdjustPanel(
    editor: EditorState,
    setPreview: (Bitmap?) -> Unit,
    onClose: () -> Unit
) {
    val dragHaptic = rememberHapticClick()
    var kind by remember { mutableStateOf(AdjustKind.BASICO) }
    var showGallery by remember { mutableStateOf(true) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(0f) }
    var clarity by remember { mutableFloatStateOf(0f) }
    var dehaze by remember { mutableFloatStateOf(0f) }
    var hue by remember { mutableFloatStateOf(0f) }
    var black by remember { mutableFloatStateOf(0f) }
    var white by remember { mutableFloatStateOf(1f) }
    var gamma by remember { mutableFloatStateOf(1f) }
    var curveChannel by remember { mutableIntStateOf(0) }
    var curveValues by remember { mutableStateOf(List(12) { 0f }) }
    fun curvePts(channel: Int): List<Pair<Float, Float>> = listOf(
        0f to 0f,
        0.25f to (0.25f + curveValues[channel * 3] * 0.5f).coerceIn(0f, 1f),
        0.5f to (0.5f + curveValues[channel * 3 + 1] * 0.5f).coerceIn(0f, 1f),
        0.75f to (0.75f + curveValues[channel * 3 + 2] * 0.5f).coerceIn(0f, 1f),
        1f to 1f
    )
    var exposure by remember { mutableFloatStateOf(0f) }
    var posterize by remember { mutableFloatStateOf(8f) }
    var threshold by remember { mutableFloatStateOf(0.5f) }
    var colorizeHue by remember { mutableFloatStateOf(210f) }
    var colorizeSat by remember { mutableFloatStateOf(0.55f) }
    var colorizeLight by remember { mutableFloatStateOf(0f) }
    var selectiveShift by remember { mutableFloatStateOf(40f) }
    var replaceTolerance by remember { mutableFloatStateOf(0.25f) }
    val scope = rememberCoroutineScope()

    fun matrixFor(k: AdjustKind): ColorMatrix? = when (k) {
        AdjustKind.BASICO -> adjustmentMatrix(brightness / 200f, 1f + contrast / 100f, 1f + saturation / 100f, hue)
        AdjustKind.INVERTER -> ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        AdjustKind.CINZA -> ColorMatrix().apply { setSaturation(0f) }
        AdjustKind.SEPIA -> ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        else -> null
    }

    fun bitmapFor(k: AdjustKind, src: Bitmap): Bitmap {
        val matrix = matrixFor(k)
        if (matrix != null) return matrixBitmap(src, matrix)
        return when (k) {
            AdjustKind.NIVEIS -> levelsBitmap(
                src, black, max(white, black + 0.05f), gamma
            )
            AdjustKind.CURVAS -> curvesChannelsBitmap(
                src, curvePts(0), curvePts(1), curvePts(2), curvePts(3)
            )
            AdjustKind.EXPOSICAO -> exposureBitmap(src, exposure)
            AdjustKind.POSTERIZAR -> posterizeBitmap(src, posterize.roundToInt())
            AdjustKind.LIMIAR -> thresholdBitmap(src, threshold)
            AdjustKind.COLORIZAR -> colorizeBitmap(
                src, colorizeHue, colorizeSat, colorizeLight
            )
            AdjustKind.MAPA -> gradientMapBitmap(
                src, editor.colorBg, editor.colorFg,
                android.graphics.Color.WHITE
            )
            AdjustKind.DUOTOM -> gradientMapBitmap(
                src, android.graphics.Color.BLACK, editor.colorFg,
                android.graphics.Color.WHITE
            )
            AdjustKind.SELETIVA -> selectiveColorBitmap(
                src, colorizeHue, selectiveShift, 1f + saturation / 100f
            )
            AdjustKind.AUTO_TOM -> autoToneBitmap(src, perChannel = false)
            AdjustKind.AUTO_COR -> autoToneBitmap(src, perChannel = true)
            AdjustKind.CLARIDADE -> clarityBitmap(src, clarity / 100f)
            AdjustKind.NEVOA -> dehazeBitmap(src, dehaze / 100f)
            AdjustKind.SUBSTITUIR -> replaceColorBitmap(
                src, editor.colorBg, editor.colorFg, replaceTolerance
            )
            else -> src
        }
    }

    val adjustThumbs = rememberPresetThumbs(
        listOf(editor.tick, editor.activeIndex, editor.colorFg, editor.colorBg)
    ) {
        val thumb = thumbSource(editor) ?: return@rememberPresetThumbs emptyMap()
        fun preset(k: AdjustKind): Bitmap = when (k) {
            AdjustKind.BASICO -> matrixBitmap(thumb, adjustmentMatrix(0.08f, 1.25f, 1.45f, 0f))
            AdjustKind.NIVEIS -> levelsBitmap(thumb, 0.12f, 0.88f, 1.15f)
            AdjustKind.CURVAS -> curvesChannelsBitmap(
                thumb,
                listOf(0f to 0f, 0.25f to 0.14f, 0.5f to 0.5f, 0.75f to 0.86f, 1f to 1f),
                listOf(0f to 0f, 0.5f to 0.5f, 1f to 1f),
                listOf(0f to 0f, 0.5f to 0.5f, 1f to 1f),
                listOf(0f to 0f, 0.5f to 0.5f, 1f to 1f)
            )
            AdjustKind.EXPOSICAO -> exposureBitmap(thumb, 0.8f)
            AdjustKind.POSTERIZAR -> posterizeBitmap(thumb, 5)
            AdjustKind.LIMIAR -> thresholdBitmap(thumb, 0.5f)
            AdjustKind.INVERTER -> matrixBitmap(thumb, filterMatrix("Inverter"))
            AdjustKind.CINZA -> matrixBitmap(thumb, filterMatrix("Preto e branco"))
            AdjustKind.SEPIA -> matrixBitmap(thumb, filterMatrix("Sépia"))
            AdjustKind.COLORIZAR -> colorizeBitmap(thumb, 210f, 0.6f, 0f)
            AdjustKind.MAPA -> gradientMapBitmap(thumb, editor.colorBg, editor.colorFg, AndroidColor.WHITE)
            AdjustKind.DUOTOM -> gradientMapBitmap(thumb, AndroidColor.BLACK, editor.colorFg, AndroidColor.WHITE)
            AdjustKind.SELETIVA -> selectiveColorBitmap(thumb, 210f, 70f, 1.3f)
            AdjustKind.SUBSTITUIR -> replaceColorBitmap(thumb, editor.colorBg, editor.colorFg, 0.35f)
            AdjustKind.AUTO_TOM -> autoToneBitmap(thumb, perChannel = false)
            AdjustKind.AUTO_COR -> autoToneBitmap(thumb, perChannel = true)
            AdjustKind.CLARIDADE -> clarityBitmap(thumb, 0.7f)
            AdjustKind.NEVOA -> dehazeBitmap(thumb, 0.7f)
        }
        AdjustKind.entries.associate { it.name to runCatching { preset(it) }.getOrDefault(thumb) }
    }

    DisposableEffect(Unit) { onDispose { setPreview(null) } }
    LaunchedEffect(editor.activeIndex, editor.tick) {
        if (editor.active?.adjustment != null) {
            setPreview(null)
            return@LaunchedEffect
        }
        val source = withContext(Dispatchers.Default) { previewSource(editor) }
        if (source == null) {
            setPreview(null)
            return@LaunchedEffect
        }
        snapshotFlow {
            listOf(
                showGallery,
                kind, brightness, contrast, saturation, hue, black, white, gamma,
                curveValues, exposure, posterize, threshold,
                colorizeHue, colorizeSat, colorizeLight, selectiveShift,
                replaceTolerance, editor.colorFg, editor.colorBg, clarity, dehaze
            )
        }.collectLatest {
            if (showGallery) {
                setPreview(null)
                return@collectLatest
            }
            val bmp = withContext(Dispatchers.Default) { bitmapFor(kind, source.first) }
            setPreview(bmp)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth()
            .heightIn(max = (LocalConfiguration.current.screenHeightDp - if (LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp) 190 else 120).dp)
            .elasticOverscroll().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp)
    ) {
        val adjustment = editor.active?.adjustment
        if (adjustment != null) {
            Text(
                tr("Camada de ajuste: ") + tr(adjustment.kind.label),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold
            )
            Text(
                tr("Não destrutivo: ajuste os controles ou oculte a camada."),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            val labels = when (adjustment.kind) {
                AdjustmentKind.BRIGHTNESS_CONTRAST -> listOf("Brilho" to -1f..1f, "Contraste" to -1f..1f)
                AdjustmentKind.HUE_SATURATION -> listOf(
                    "Matiz" to -1f..1f, "Saturação" to -1f..1f, "Luz" to -1f..1f
                )
                AdjustmentKind.LEVELS -> listOf(
                    "Pretos" to 0f..0.9f, "Brancos" to 0.1f..1f, "Gama" to 0.2f..3f
                )
                AdjustmentKind.CURVES -> if (adjustment.params.size > 3) {
                    emptyList()
                } else listOf("Ponto médio" to 0.05f..0.95f)
                AdjustmentKind.COLOR_BALANCE -> if (adjustment.params.size >= 9) {
                    emptyList()
                } else listOf(
                    "Ciano-Vermelho" to -1f..1f, "Magenta-Verde" to -1f..1f,
                    "Amarelo-Azul" to -1f..1f
                )
                AdjustmentKind.POSTERIZE -> listOf("Níveis" to 2f..32f)
                AdjustmentKind.THRESHOLD -> listOf("Limiar" to 0f..1f)
                AdjustmentKind.SELECTIVE_COLOR -> if (adjustment.params.size > 3) {
                    emptyList()
                } else listOf("Intensidade" to -1f..1f)
                AdjustmentKind.EXPOSURE -> listOf(
                    "Exposição" to -5f..5f, "Deslocamento" to -0.5f..0.5f,
                    "Gama" to 0.01f..9.99f
                )
                AdjustmentKind.VIBRANCE -> listOf(
                    "Vibração" to -1f..1f, "Saturação" to -1f..1f
                )
                else -> emptyList()
            }
            labels.forEachIndexed { paramIndex, (label, range) ->
                CompactSlider(
                    label,
                    adjustment.params.getOrElse(paramIndex) { 0f },
                    range,
                    String.format("%.2f", adjustment.params.getOrElse(paramIndex) { 0f }),
                    { value ->
                        editor.pushUndo("Ajuste de camada")
                        while (adjustment.params.size <= paramIndex) {
                            adjustment.params.add(0f)
                        }
                        adjustment.params[paramIndex] = value
                        editor.isDirty = true
                        editor.refresh()
                    },
                    Modifier.fillMaxWidth(), labelWidth = 104.dp, valueWidth = 44.dp
                )
            }
            if (labels.isEmpty()) {
                HintText("Sem controles: use a opacidade da camada para dosar o efeito.")
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(8.dp))
        }
        var channelView by remember { mutableStateOf<String?>(null) }
        if (showGallery) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tr("Canais"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            listOf(null to "RGB", "r" to "Vermelho", "g" to "Verde",
                "b" to "Azul", "l" to "Luminosidade").forEach { (channel, label) ->
                SmallChip(label, channelView == channel, {
                    channelView = channel
                    if (channel == null) {
                        setPreview(null)
                    } else {
                        scope.launch {
                            val bmp = withContext(Dispatchers.Default) {
                                val src = editor.composite()
                                val w = src.width
                                val h = src.height
                                val pixels = IntArray(w * h)
                                src.getPixels(pixels, 0, w, 0, 0, w, h)
                                for (i in pixels.indices) {
                                    val c = pixels[i]
                                    val v = when (channel) {
                                        "r" -> AndroidColor.red(c)
                                        "g" -> AndroidColor.green(c)
                                        "b" -> AndroidColor.blue(c)
                                        else -> (0.299 * AndroidColor.red(c) +
                                            0.587 * AndroidColor.green(c) +
                                            0.114 * AndroidColor.blue(c)).roundToInt()
                                    }
                                    pixels[i] = AndroidColor.rgb(v, v, v)
                                }
                                Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
                            }
                            setPreview(bmp)
                        }
                    }
                })
            }
        }
        Spacer(Modifier.height(8.dp))
        HistogramView(editor)
        Spacer(Modifier.height(8.dp))
        if (editor.active == null) {
            HintText("Nenhuma camada ativa")
        }
        PresetThumbGrid(
            items = AdjustKind.entries.map { Triple(it.name, it.label, kind == it) },
            thumbs = adjustThumbs,
            onClick = { name ->
                kind = AdjustKind.valueOf(name)
                showGallery = false
            }
        )
        } else {
        GalleryBackHeader(kind.label) { showGallery = true }
        when (kind) {
            AdjustKind.BASICO -> {
                CompactSlider("Brilho", brightness, -100f..100f, "${brightness.roundToInt()}",
                    { brightness = it }, Modifier.fillMaxWidth())
                CompactSlider("Contraste", contrast, -100f..100f, "${contrast.roundToInt()}",
                    { contrast = it }, Modifier.fillMaxWidth())
                CompactSlider("Saturação", saturation, -100f..100f, "${saturation.roundToInt()}",
                    { saturation = it }, Modifier.fillMaxWidth())
                CompactSlider("Matiz", hue, -180f..180f, "${hue.roundToInt()}°",
                    { hue = it }, Modifier.fillMaxWidth())
            }
            AdjustKind.NIVEIS -> {
                CompactSlider("Ponto preto", black, 0f..0.9f, "${(black * 100).roundToInt()}%",
                    { black = it }, Modifier.fillMaxWidth())
                CompactSlider("Ponto branco", white, 0.1f..1f, "${(white * 100).roundToInt()}%",
                    { white = it }, Modifier.fillMaxWidth())
                CompactSlider("Gama", gamma, 0.2f..3f, String.format("%.2f", gamma),
                    { gamma = it }, Modifier.fillMaxWidth())
            }
            AdjustKind.CURVAS -> {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("RGB", "Vermelho", "Verde", "Azul")
                        .forEachIndexed { channel, label ->
                            SmallChip(label, curveChannel == channel, {
                                curveChannel = channel
                            })
                        }
                }
                Spacer(Modifier.height(4.dp))
                val curvePoints = curvePts(curveChannel)
                    .map { Offset(it.first, it.second) }
                fun setCurvePoint(index: Int, yNorm: Float) {
                    val clamped = yNorm.coerceIn(0f, 1f)
                    val base = listOf(0.25f, 0.5f, 0.75f)[index - 1]
                    val updated = curveValues.toMutableList()
                    updated[curveChannel * 3 + index - 1] =
                        ((clamped - base) * 2f).coerceIn(-1f, 1f)
                    curveValues = updated
                }
                Canvas(
                    modifier = Modifier.fillMaxWidth().height(168.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (MaterialTheme.colorScheme.background.luminance() > 0.5f) {
                                Color(0xFFD9D9D9)
                            } else {
                                Color(0xFF1F1F1F)
                            }
                        )
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragHaptic()
                                    val xs = listOf(0.25f, 0.5f, 0.75f)
                                    val nearest = xs.indices.minByOrNull {
                                        abs(offset.x / size.width - xs[it])
                                    } ?: 1
                                    setCurvePoint(
                                        nearest + 1,
                                        1f - offset.y / size.height
                                    )
                                },
                                onDrag = { change, _ ->
                                    val xs = listOf(0.25f, 0.5f, 0.75f)
                                    val nearest = xs.indices.minByOrNull {
                                        abs(change.position.x / size.width - xs[it])
                                    } ?: 1
                                    setCurvePoint(
                                        nearest + 1,
                                        1f - change.position.y / size.height
                                    )
                                    change.consume()
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    for (i in 1..3) {
                        drawLine(
                            Color.White.copy(alpha = 0.13f),
                            Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), 1f
                        )
                        drawLine(
                            Color.White.copy(alpha = 0.13f),
                            Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f
                        )
                    }
                    drawLine(
                        Color.White.copy(alpha = 0.28f),
                        Offset(0f, h), Offset(w, 0f), 1.4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)
                    )
                    val path = Path()
                    curvePoints.forEachIndexed { i, pt ->
                        val px = pt.x * w
                        val py = (1f - pt.y) * h
                        if (i == 0) path.moveTo(px, py) else {
                            val prev = curvePoints[i - 1]
                            val prevX = prev.x * w
                            val prevY = (1f - prev.y) * h
                            path.quadraticTo(
                                (prevX + px) / 2f, (prevY + py) / 2f, px, py
                            )
                        }
                    }
                    drawPath(
                        path,
                        when (curveChannel) {
                            1 -> Color(0xFFE5484D)
                            2 -> Color(0xFF46A758)
                            3 -> Color(0xFF3E7BFA)
                            else -> Color(0xFFF5F5F5)
                        },
                        style = Stroke(width = 3f)
                    )
                    curvePoints.forEachIndexed { i, pt ->
                        val center = Offset(pt.x * w, (1f - pt.y) * h)
                        val editable = i in 1..3
                        drawCircle(
                            if (editable) Color.White else Color.Gray,
                            radius = if (editable) 11f else 6f, center = center
                        )
                        if (editable) {
                            drawCircle(
                                Color(0xFFFFFFFF), radius = 11f, center = center,
                                style = Stroke(width = 2.6f)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("Arraste os pontos da curva"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    )
                    SmallChip("Redefinir", false, {
                        val updated = curveValues.toMutableList()
                        for (i in 0..2) updated[curveChannel * 3 + i] = 0f
                        curveValues = updated
                    }, true, Icons.Filled.RestartAlt)
                }
            }
            AdjustKind.EXPOSICAO -> CompactSlider(
                "Exposição", exposure, -3f..3f, String.format("%+.1f EV", exposure),
                { exposure = it }, Modifier.fillMaxWidth()
            )
            AdjustKind.POSTERIZAR -> CompactSlider(
                "Níveis", posterize, 2f..32f, "${posterize.roundToInt()}",
                { posterize = it }, Modifier.fillMaxWidth()
            )
            AdjustKind.LIMIAR -> CompactSlider(
                "Limiar", threshold, 0f..1f, "${(threshold * 100).roundToInt()}%",
                { threshold = it }, Modifier.fillMaxWidth()
            )
            AdjustKind.COLORIZAR -> Column {
                CompactSlider(
                    "Matiz", colorizeHue, 0f..360f, "${colorizeHue.roundToInt()}°",
                    { colorizeHue = it }, Modifier.fillMaxWidth()
                )
                CompactSlider(
                    "Saturação", colorizeSat, 0f..1f,
                    "${(colorizeSat * 100).roundToInt()}%",
                    { colorizeSat = it }, Modifier.fillMaxWidth()
                )
                CompactSlider(
                    "Luminosidade", colorizeLight, -0.4f..0.4f,
                    "${(colorizeLight * 100).roundToInt()}%",
                    { colorizeLight = it }, Modifier.fillMaxWidth()
                )
                HintText("Pinta só onde há conteúdo; o transparente fica intacto.")
            }
            AdjustKind.MAPA, AdjustKind.DUOTOM -> HintText(
                "Usa a cor principal nos meios-tons. Troque a cor para mudar o efeito."
            )
            AdjustKind.SELETIVA -> Column {
                CompactSlider(
                    "Cor alvo", colorizeHue, 0f..360f, "${colorizeHue.roundToInt()}°",
                    { colorizeHue = it }, Modifier.fillMaxWidth()
                )
                CompactSlider(
                    "Deslocar matiz", selectiveShift, -180f..180f,
                    "${selectiveShift.roundToInt()}°",
                    { selectiveShift = it }, Modifier.fillMaxWidth()
                )
                CompactSlider(
                    "Saturação", saturation, -100f..100f, "${saturation.roundToInt()}",
                    { saturation = it }, Modifier.fillMaxWidth()
                )
            }
            AdjustKind.SUBSTITUIR -> Column {
                CompactSlider(
                    "Tolerância", replaceTolerance, 0f..1f,
                    "${(replaceTolerance * 100).roundToInt()}%",
                    { replaceTolerance = it }, Modifier.fillMaxWidth()
                )
                HintText(
                    "Substitui a cor de fundo pela cor principal, " +
                        "respeitando a transparência."
                )
            }
            AdjustKind.CLARIDADE -> CompactSlider(
                "Claridade", clarity, -100f..100f,
                "${clarity.roundToInt()}",
                { clarity = it }, Modifier.fillMaxWidth()
            )
            AdjustKind.NEVOA -> CompactSlider(
                "Intensidade", dehaze, 0f..100f,
                "${dehaze.roundToInt()}%",
                { dehaze = it }, Modifier.fillMaxWidth()
            )
            AdjustKind.AUTO_TOM -> HintText(
                "Estica os tons pelos percentis da imagem, sem estourar " +
                    "brancos nem fechar pretos."
            )
            AdjustKind.AUTO_COR -> HintText(
                "Equilibra cada canal de cor separadamente e remove " +
                    "dominantes de cor."
            )
            AdjustKind.INVERTER, AdjustKind.CINZA, AdjustKind.SEPIA ->
                HintText("Pré-visualização ativa — toque em Aplicar para confirmar")
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HapticTextButton(onClick = { showGallery = true }) { Text(tr("Cancelar")) }
            Spacer(Modifier.width(6.dp))
            HapticButton(
                onClick = {
                    scope.launch {
                        withLoading("Aplicando filtro. Espere um pouco") {
                            val matrix = matrixFor(kind)
                            if (matrix != null) {
                                editor.applyColorMatrixToActive(
                                    matrix, kind.label
                                )
                                onClose()
                            } else {
                                val src = editor.activeCopy()
                                    ?: return@withLoading
                                val bmp = withContext(Dispatchers.Default) {
                                    bitmapFor(kind, src)
                                }
                                editor.applyBitmapToActive(bmp, kind.label)
                                onClose()
                            }
                        }
                    }
                },
                enabled = editor.active != null,
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("Aplicar"))
            }
        }
        }
    }
}

@Composable
private fun FiltersPanel(
    editor: EditorState,
    setPreview: (Bitmap?) -> Unit,
    onClose: () -> Unit
) {
    var selected by remember { mutableStateOf("Desfoque") }
    var showGallery by remember { mutableStateOf(true) }
    var blurRadius by remember { mutableFloatStateOf(18f) }
    var sharpenAmount by remember { mutableFloatStateOf(1f) }
    var noiseAmount by remember { mutableFloatStateOf(0.3f) }
    var pixelBlock by remember { mutableFloatStateOf(12f) }
    var vignetteAmount by remember { mutableFloatStateOf(0.55f) }
    var aberrationAmount by remember { mutableFloatStateOf(8f) }
    var blurAngle by remember { mutableFloatStateOf(30f) }
    val scope = rememberCoroutineScope()
    val builtIns = listOf(
        "Desfoque", "Desfoque caixa", "Desfoque radial", "Desfoque zoom",
        "Desfoque movimento", "Desfoque superfície", "Desfoque lente",
        "Nitidez", "Ruído", "Pixelizar", "Relevo", "Bordas",
        "Vinheta", "Grão de filme", "Aberração cromática", "Miniatura"
    )
    val isColorFilter = selected !in builtIns &&
        selected != "Remover fundo" && selected != "Frequências" &&
        selected != "Ampliar 2x"
    fun currentParams(): FloatArray = floatArrayOf(
        blurRadius, sharpenAmount, noiseAmount, pixelBlock,
        vignetteAmount, aberrationAmount, blurAngle
    )
    fun loadParams(values: FloatArray?) {
        if (values == null || values.size < 7) return
        fun safe(i: Int, fallback: Float) =
            values[i].takeIf { it.isFinite() } ?: fallback
        blurRadius = safe(0, 18f).coerceIn(1f, 150f)
        sharpenAmount = safe(1, 1f).coerceIn(0f, 2f)
        noiseAmount = safe(2, 0.3f).coerceIn(0f, 1f)
        pixelBlock = safe(3, 12f).coerceIn(2f, 64f)
        vignetteAmount = safe(4, 0.55f).coerceIn(0f, 1f)
        aberrationAmount = safe(5, 8f).coerceIn(0f, 24f)
        blurAngle = safe(6, 30f).coerceIn(-180f, 180f)
    }
    val reeditableName = editor.active?.smartFilterName?.takeIf {
        it in builtIns || it in FILTER_NAMES
    }
    var bgSensitivity by remember { mutableFloatStateOf(0.5f) }
    var bgFeather by remember { mutableFloatStateOf(2f) }
    var bgStatus by remember { mutableStateOf<String?>(null) }
    var bgBusy by remember { mutableStateOf(false) }
    var bgResult by remember { mutableStateOf<SubjectMaskResult?>(null) }
    val filterContext = LocalContext.current
    val filterPrefs = remember {
        filterContext.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
    }
    var favoriteFilters by remember {
        mutableStateOf(
            filterPrefs.getStringSet("favorite_filters", emptySet())?.toSet()
                ?: emptySet()
        )
    }
    var recentFilters by remember {
        mutableStateOf(
            filterPrefs.getString("recent_filters", "")
                ?.split("|")?.filter { it.isNotBlank() } ?: emptyList()
        )
    }
    fun recordFilterUsed(name: String) {
        recentFilters = (listOf(name) + recentFilters.filter { it != name }).take(12)
        filterPrefs.edit()
            .putString("recent_filters", recentFilters.joinToString("|"))
            .apply()
    }
    fun toggleFavoriteFilter(name: String) {
        favoriteFilters = if (name in favoriteFilters) {
            favoriteFilters - name
        } else favoriteFilters + name
        filterPrefs.edit().putStringSet("favorite_filters", favoriteFilters).apply()
    }

    fun bitmapFor(name: String, src: Bitmap, scale: Float = 1f): Bitmap = when (name) {
        "Desfoque" -> blurBitmap(src, max(1, (blurRadius * scale).roundToInt()))
        "Desfoque caixa" -> boxBlurBitmap(src, max(1, (blurRadius * scale).roundToInt()))
        "Desfoque radial" -> radialBlurBitmap(src, blurRadius)
        "Desfoque zoom" -> zoomBlurBitmap(src, blurRadius)
        "Desfoque movimento" -> motionBlurBitmap(src, blurRadius * scale, blurAngle)
        "Desfoque superfície" -> surfaceBlurBitmap(
            src, max(1, (min(18f, blurRadius) * scale).roundToInt())
        )
        "Desfoque lente" -> lensBlurBitmap(src, max(1, (blurRadius * scale).roundToInt()))
        "Nitidez" -> sharpenBitmap(src, sharpenAmount)
        "Ruído" -> noiseBitmap(src, noiseAmount)
        "Pixelizar" -> pixelateBitmap(src, max(1, (pixelBlock * scale).roundToInt()))
        "Relevo" -> embossBitmap(src)
        "Bordas" -> edgeBitmap(src)
        "Vinheta" -> vignetteBitmap(src, vignetteAmount)
        "Grão de filme" -> filmGrainBitmap(src, noiseAmount)
        "Aberração cromática" -> chromaticAberrationBitmap(
            src, aberrationAmount * scale
        )
        "Miniatura" -> tiltShiftBitmap(
            src, max(1, (blurRadius * scale).roundToInt())
        )
        else -> matrixBitmap(src, filterMatrix(name))
    }

    val filterThumbs = rememberPresetThumbs(
        listOf(
            editor.tick, editor.activeIndex, blurRadius.roundToInt(),
            (sharpenAmount * 10).roundToInt(), (noiseAmount * 20).roundToInt(),
            pixelBlock.roundToInt(), (vignetteAmount * 20).roundToInt(),
            aberrationAmount.roundToInt(), blurAngle.roundToInt()
        )
    ) {
        val thumb = thumbSource(editor) ?: return@rememberPresetThumbs emptyMap()
        val scale = 112f / max(1, min(editor.docW, editor.docH)).toFloat()
        val out = mutableMapOf<String, Bitmap>()
        builtIns.forEach { name ->
            out[name] = runCatching {
                bitmapFor(name, thumb, max(scale, 0.08f))
            }.getOrDefault(thumb)
        }
        FILTER_NAMES.forEach { name ->
            out[name] = runCatching { matrixBitmap(thumb, filterMatrix(name)) }
                .getOrDefault(thumb)
        }
        out["Ampliar 2x"] = runCatching {
            sharpenBitmap(thumb, 0.6f)
        }.getOrDefault(thumb)
        out["Remover fundo"] = runCatching {
            val w = thumb.width; val h = thumb.height
            val pixels = IntArray(w * h)
            thumb.getPixels(pixels, 0, w, 0, 0, w, h)
            val corners = listOf(pixels[0], pixels[w - 1], pixels[(h - 1) * w], pixels[w * h - 1])
            val kr = corners.sumOf { AndroidColor.red(it) } / 4
            val kg = corners.sumOf { AndroidColor.green(it) } / 4
            val kb = corners.sumOf { AndroidColor.blue(it) } / 4
            for (i in pixels.indices) {
                val c = pixels[i]
                val d = kotlin.math.sqrt(
                    ((AndroidColor.red(c) - kr) * (AndroidColor.red(c) - kr) +
                        (AndroidColor.green(c) - kg) * (AndroidColor.green(c) - kg) +
                        (AndroidColor.blue(c) - kb) * (AndroidColor.blue(c) - kb)).toDouble()
                )
                val a = ((d - 28.0) / 90.0).coerceIn(0.0, 1.0)
                pixels[i] = AndroidColor.argb(
                    (a * AndroidColor.alpha(c)).roundToInt(),
                    AndroidColor.red(c), AndroidColor.green(c), AndroidColor.blue(c)
                )
            }
            Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        }.getOrDefault(thumb)
        out["Frequências"] = runCatching {
            val low = blurBitmap(thumb, 4)
            val high = sharpenBitmap(thumb, 1.4f)
            val combined = Bitmap.createBitmap(thumb.width, thumb.height, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(combined)
            canvas.drawBitmap(low, 0f, 0f, null)
            canvas.save()
            canvas.clipRect(0, thumb.height / 2, thumb.width, thumb.height)
            canvas.drawBitmap(high, 0f, 0f, null)
            canvas.restore()
            combined
        }.getOrDefault(thumb)
        out
    }

    DisposableEffect(Unit) { onDispose { setPreview(null) } }
    LaunchedEffect(editor.activeIndex, editor.tick, selected) {
        val source = withContext(Dispatchers.Default) {
            if (selected == editor.active?.smartFilterName &&
                editor.active?.smartFilterSource != null
            ) {
                val origin = editor.smartFilterSourceCopy()
                if (origin == null) null else {
                    val maxDim = 720
                    val largest = max(origin.width, origin.height)
                    if (largest <= maxDim) origin to 1f else {
                        val scale = maxDim.toFloat() / largest
                        Bitmap.createScaledBitmap(
                            origin,
                            max(1, (origin.width * scale).roundToInt()),
                            max(1, (origin.height * scale).roundToInt()),
                            true
                        ) to scale
                    }
                }
            } else previewSource(editor)
        }
        if (source == null) {
            setPreview(null)
            return@LaunchedEffect
        }
        snapshotFlow {
            listOf(showGallery, selected, blurRadius, sharpenAmount, noiseAmount, pixelBlock, blurAngle, vignetteAmount, aberrationAmount)
        }.collectLatest {
            if (showGallery || selected == "Remover fundo" || selected == "Frequências") {
                setPreview(null)
                return@collectLatest
            }
            val bmp = withContext(Dispatchers.Default) {
                bitmapFor(selected, source.first, source.second)
            }
            setPreview(bmp)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth()
            .heightIn(max = (LocalConfiguration.current.screenHeightDp - if (LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp) 190 else 120).dp)
            .elasticOverscroll().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp)
    ) {
        if (editor.active == null) {
            HintText("Nenhuma camada ativa")
        }
        if (showGallery) {
        var filterCategory by remember { mutableStateOf("Tudo") }
        val filterCategories = listOf(
            "Tudo", "Favoritos", "Recentes", "Inteligente", "Desfoque",
            "Estilo", "Cor", "Pixelar", "Filme"
        )
        val blurNames = builtIns.filter { it.startsWith("Desfoque") || it == "Miniatura" }
        val styleNames = listOf("Nitidez", "Relevo", "Bordas")
        val filmNames = listOf("Ruído", "Vinheta", "Grão de filme", "Aberração cromática")
        val allFilterPairs = listOf(
            "Remover fundo" to "Remover fundo",
            "Ampliar 2x" to "Ampliar 2x",
            "Frequências" to "Separação de frequências"
        ) + builtIns.map { it to it } + FILTER_NAMES.map { it to it }
        val shownFilters: List<Pair<String, String>> = when (filterCategory) {
            "Favoritos" -> allFilterPairs.filter { it.first in favoriteFilters }
            "Recentes" -> recentFilters.mapNotNull { name ->
                allFilterPairs.firstOrNull { it.first == name }
            }
            "Inteligente" -> listOf(
                "Remover fundo" to "Remover fundo",
                "Ampliar 2x" to "Ampliar 2x",
                "Frequências" to "Separação de frequências"
            )
            "Desfoque" -> blurNames.map { it to it }
            "Estilo" -> styleNames.map { it to it }
            "Cor" -> FILTER_NAMES.map { it to it }
            "Pixelar" -> listOf("Pixelizar" to "Pixelizar")
            "Filme" -> filmNames.map { it to it }
            else -> listOf(
                "Remover fundo" to "Remover fundo",
                "Ampliar 2x" to "Ampliar 2x",
                "Frequências" to "Separação de frequências"
            ) + builtIns.map { it to it } + FILTER_NAMES.map { it to it }
        }
        if (reeditableName != null) {
            HapticFilledTonalButton(
                onClick = {
                    selected = reeditableName
                    loadParams(editor.active?.smartFilterParams)
                    showGallery = false
                },
                modifier = Modifier.fillMaxWidth().height(40.dp)
            ) {
                Icon(
                    Icons.Filled.Tune, contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    tr("Reeditar filtro") + ": " + tr(reeditableName),
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filterCategories.forEach { cat ->
                SmallChip(cat, filterCategory == cat, { filterCategory = cat })
            }
        }
        Spacer(Modifier.height(6.dp))
        PresetThumbStrip(
            items = shownFilters.map {
                Triple(it.first, it.second, selected == it.first)
            },
            thumbs = filterThumbs,
            onClick = {
                selected = it
                if (it == editor.active?.smartFilterName) {
                    loadParams(editor.active?.smartFilterParams)
                }
                showGallery = false
            },
            favorites = favoriteFilters,
            onToggleFavorite = { toggleFavoriteFilter(it) }
        )
        if ((filterCategory == "Favoritos" && favoriteFilters.isEmpty()) ||
            (filterCategory == "Recentes" && recentFilters.isEmpty())
        ) {
            HintText(
                if (filterCategory == "Favoritos") {
                    "Toque na estrela de um filtro para favoritar"
                } else "Filtros aplicados aparecem aqui"
            )
        }
        } else {
        GalleryBackHeader(
            if (selected == "Frequências") "Separação de frequências" else selected
        ) { showGallery = true }
        }
        if (!showGallery) {
        when (selected) {
            "Frequências" -> Column {
                HintText(
                    "Cria pasta com Cor (baixa) e Textura (alta) para " +
                        "retocar pele sem perder textura. A camada original " +
                        "fica oculta como reserva."
                )
                CompactSlider(
                    "Raio da cor", blurRadius, 2f..40f,
                    "${blurRadius.roundToInt()} px",
                    { blurRadius = it }, Modifier.fillMaxWidth()
                )
                HapticButton(
                    onClick = {
                        scope.launch {
                            withLoading("Aplicando filtro. Espere um pouco") {
                                val ok = withContext(Dispatchers.Default) {
                                    editor.frequencySeparation(
                                        blurRadius.roundToInt()
                                    )
                                }
                                if (ok) onClose()
                            }
                        }
                    },
                    enabled = editor.active != null,
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text(tr("Criar separação de frequências"), fontSize = 13.sp)
                }
            }
            "Ampliar 2x" -> Column {
                HintText(
                    "Amplia o documento inteiro para " +
                        "${editor.docW * 2}×${editor.docH * 2} px com " +
                        "interpolação, redução de ruído que preserva " +
                        "bordas e nitidez. Não inventa detalhe que " +
                        "não existe: rostos, texto e linhas ficam " +
                        "mais limpos, não recriados."
                )
                CompactSlider(
                    "Reduzir ruído", noiseAmount, 0f..1f,
                    "${(noiseAmount * 100).roundToInt()}%",
                    { noiseAmount = it }, Modifier.fillMaxWidth(),
                    labelWidth = 92.dp
                )
                CompactSlider(
                    "Nitidez", sharpenAmount, 0f..2f,
                    "${(sharpenAmount * 100).roundToInt()}%",
                    { sharpenAmount = it }, Modifier.fillMaxWidth(),
                    labelWidth = 92.dp
                )
                HapticButton(
                    onClick = {
                        scope.launch {
                            withLoading("Aplicando filtro. Espere um pouco") {
                                val ok = withContext(Dispatchers.Default) {
                                    editor.upscaleDocument2x(
                                        noiseAmount, sharpenAmount
                                    )
                                }
                                if (ok) {
                                    recordFilterUsed("Ampliar 2x")
                                    onClose()
                                }
                            }
                        }
                    },
                    enabled = editor.docW * 2 <= 8000 &&
                        editor.docH * 2 <= 8000,
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text(tr("Ampliar documento 2x"), fontSize = 13.sp)
                }
            }
            "Remover fundo" -> Column {
                HintText(
                    "Mantém pessoas e elementos, recorta o fundo como " +
                        "máscara da camada (não destrutivo)."
                )
                CompactSlider(
                    "Sensibilidade", bgSensitivity, 0f..1f,
                    "${(bgSensitivity * 100).roundToInt()}%",
                    { bgSensitivity = it }, Modifier.fillMaxWidth(),
                    labelWidth = 92.dp
                )
                CompactSlider(
                    "Suavizar borda", bgFeather, 0f..12f,
                    "${bgFeather.roundToInt()} px",
                    { bgFeather = it }, Modifier.fillMaxWidth(),
                    labelWidth = 92.dp
                )
                if (bgStatus != null) {
                    Text(
                        tr(bgStatus!!), fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HapticFilledTonalButton(
                        onClick = {
                            if (bgBusy) return@HapticFilledTonalButton
                            bgBusy = true
                            bgStatus = "Detectando assunto no aparelho..."
                            scope.launch { withLoading(
                                "Aplicando filtro. Espere um pouco"
                            ) {
                                val src = editor.activeCopy()
                                val result = if (src == null) null else
                                    withContext(Dispatchers.Default) {
                                        segmentSubject(src)
                                    }
                                bgBusy = false
                                if (result == null) {
                                    bgStatus = "Não foi possível detectar. " +
                                        "O modelo de assunto baixa pelo Play " +
                                        "Services na primeira vez; sem ele, " +
                                        "só pessoas são detectadas offline."
                                } else {
                                    bgResult = result
                                    bgStatus = "Assunto detectado (${result.engine}). " +
                                        "Ajuste e toque em Aplicar máscara."
                                    val alpha = withContext(Dispatchers.Default) {
                                        refineSubjectAlpha(
                                            result, editor.docW, editor.docH,
                                            bgSensitivity, bgFeather
                                        )
                                    }
                                    val preview = editor.activeCopy()
                                    if (preview != null) {
                                        val pixels = IntArray(
                                            editor.docW * editor.docH
                                        )
                                        preview.getPixels(
                                            pixels, 0, editor.docW,
                                            0, 0, editor.docW, editor.docH
                                        )
                                        for (i in pixels.indices) {
                                            val a = alpha[i].toInt() and 0xFF
                                            pixels[i] = (a shl 24) or
                                                (pixels[i] and 0x00FFFFFF)
                                        }
                                        preview.setPixels(
                                            pixels, 0, editor.docW,
                                            0, 0, editor.docW, editor.docH
                                        )
                                        setPreview(preview)
                                    }
                                }
                            } }
                        },
                        enabled = editor.active != null && !bgBusy,
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Text(
                            if (bgBusy) tr("Detectando...") else tr("Detectar assunto"),
                            fontSize = 13.sp
                        )
                    }
                    HapticButton(
                        onClick = {
                            val result = bgResult ?: return@HapticButton
                            scope.launch {
                                withLoading(
                                    "Aplicando filtro. Espere um pouco"
                                ) {
                                    val alpha = withContext(
                                        Dispatchers.Default
                                    ) {
                                        refineSubjectAlpha(
                                            result, editor.docW, editor.docH,
                                            bgSensitivity, bgFeather
                                        )
                                    }
                                    editor.setActiveMaskFromAlpha(
                                        alpha, "Remover fundo",
                                        decontaminate = true
                                    )
                                    setPreview(null)
                                    onClose()
                                }
                            }
                        },
                        enabled = bgResult != null && !bgBusy,
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Text(tr("Aplicar máscara"), fontSize = 13.sp)
                    }
                }
            }
            "Desfoque", "Desfoque caixa", "Desfoque radial", "Desfoque zoom",
            "Desfoque movimento", "Desfoque superfície", "Desfoque lente" -> Column {
                CompactSlider(
                    if (selected == "Desfoque radial" || selected == "Desfoque zoom") {
                        "Intensidade"
                    } else "Raio",
                    blurRadius, 1f..150f, "${blurRadius.roundToInt()} px",
                    { blurRadius = it }, Modifier.fillMaxWidth()
                )
                if (selected == "Desfoque movimento") {
                    CompactSlider(
                        "Ângulo", blurAngle, -180f..180f,
                        "${blurAngle.roundToInt()}°",
                        { blurAngle = it }, Modifier.fillMaxWidth()
                    )
                }
            }
            "Nitidez" -> CompactSlider(
                "Intensidade", sharpenAmount, 0f..2f,
                "${(sharpenAmount * 100).roundToInt()}%",
                { sharpenAmount = it }, Modifier.fillMaxWidth()
            )
            "Ruído" -> CompactSlider(
                "Quantidade", noiseAmount, 0f..1f,
                "${(noiseAmount * 100).roundToInt()}%",
                { noiseAmount = it }, Modifier.fillMaxWidth()
            )
            "Vinheta" -> CompactSlider(
                "Intensidade", vignetteAmount, 0f..1f,
                "${(vignetteAmount * 100).roundToInt()}%",
                { vignetteAmount = it }, Modifier.fillMaxWidth()
            )
            "Grão de filme" -> CompactSlider(
                "Quantidade", noiseAmount, 0f..1f,
                "${(noiseAmount * 100).roundToInt()}%",
                { noiseAmount = it }, Modifier.fillMaxWidth()
            )
            "Aberração cromática" -> CompactSlider(
                "Deslocamento", aberrationAmount, 0f..24f,
                "${aberrationAmount.roundToInt()} px",
                { aberrationAmount = it }, Modifier.fillMaxWidth()
            )
            "Miniatura" -> Column {
                HintText("Desfoca topo e base, foco nítido no centro, efeito maquete.")
                CompactSlider(
                    "Desfoque", blurRadius, 1f..120f, "${blurRadius.roundToInt()} px",
                    { blurRadius = it }, Modifier.fillMaxWidth()
                )
            }
            "Pixelizar" -> CompactSlider(
                "Bloco", pixelBlock, 2f..64f, "${pixelBlock.roundToInt()} px",
                { pixelBlock = it }, Modifier.fillMaxWidth()
            )
            else -> HintText("Pré-visualização ativa — toque em Aplicar para confirmar")
        }
        if (selected != "Remover fundo" && selected != "Frequências" &&
            selected != "Ampliar 2x") Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HapticTextButton(onClick = { showGallery = true }) { Text(tr("Cancelar")) }
            Spacer(Modifier.width(6.dp))
            HapticButton(
                onClick = {
                    scope.launch {
                        withLoading("Aplicando filtro. Espere um pouco") {
                            val reediting =
                                selected == editor.active?.smartFilterName &&
                                    editor.active?.smartFilterSource != null
                            val src = if (reediting) {
                                editor.smartFilterSourceCopy()
                            } else editor.activeCopy()
                            if (src == null) return@withLoading
                            val bmp = withContext(Dispatchers.Default) {
                                if (isColorFilter) {
                                    matrixBitmap(src, filterMatrix(selected))
                                } else bitmapFor(selected, src)
                            }
                            editor.applySmartFilter(
                                bmp, selected, currentParams(), src
                            )
                            recordFilterUsed(selected)
                            onClose()
                        }
                    }
                },
                enabled = editor.active != null,
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("Aplicar"))
            }
        }
        }
    }
}

@Composable
private fun HistoryPanel(editor: EditorState) {
    val labels = editor.undoLabels
    Column(modifier = Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp - if (LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp) 190 else 120).dp).elasticOverscroll().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp)) {
        Row(
            Modifier.fillMaxWidth().height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                tr("Snapshots"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            SmallChip("Criar snapshot", false, {
                editor.createHistorySnapshot(
                    "Snapshot ${editor.historySnapshots.size + 1}"
                )
            }, true, Icons.Filled.PhotoCamera)
        }
        editor.historySnapshots.forEachIndexed { snapIndex, (snapName, snap) ->
            Row(
                Modifier.fillMaxWidth().height(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .hapticClickable { editor.restoreHistorySnapshot(snapIndex) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val thumb = snap.layers.lastOrNull { it.visible }?.bitmap
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = tr("Miniatura do snapshot"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(34.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                } else {
                    Icon(
                        Icons.Filled.PhotoCamera, contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(tr(snapName), fontSize = 13.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                HapticIconButton(
                    onClick = { editor.deleteHistorySnapshot(snapIndex) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = tr("Excluir snapshot"),
                        modifier = Modifier.size(17.dp))
                }
            }
        }
        if (editor.canRedo) {
            Text(
                tr("Refazer disponível na barra superior."),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        if (labels.isEmpty()) {
            HintText("Nenhuma ação registrada ainda")
        } else {
            Text(
                tr("Toque em um item para voltar até ele."),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
                items(labels.reversed().withIndex().toList()) { (distanceIndex, label) ->
                    val distance = distanceIndex + 1
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (distance == 1)
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (distance == 1)
                                MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
                            .hapticClickable { editor.undoSteps(distance) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.History, contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = if (distance == 1)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                tr(label), fontSize = 14.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                                color = if (distance == 1)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                if (distance == 1) tr("atual") else "-$distance",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun ColorSwatch(color: Int, size: Dp, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(16.dp))
            .background(Color(color))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else Color.White.copy(alpha = 0.35f),
                RoundedCornerShape(16.dp)
            )
            .hapticClickable { onClick() }
    )
}

private fun persistPalettes(context: android.content.Context, editor: EditorState) {
    try {
        val arr = org.json.JSONArray()
        editor.palettes.forEach { palette ->
            arr.put(org.json.JSONObject().apply {
                put("name", palette.name)
                put("predefined", palette.predefined)
                put("colors", org.json.JSONArray(palette.colors.toList()))
            })
        }
        context.getSharedPreferences("eikon_settings", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("palettes_json", arr.toString())
            .putString(
                "recent_colors_json",
                org.json.JSONArray(editor.recentColors.toList()).toString()
            )
            .apply()
    } catch (_: Exception) {
    }
}

private fun loadPersistedPalettes(context: android.content.Context, editor: EditorState) {
    try {
        val prefs = context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
        prefs.getString("palettes_json", null)?.let { json ->
            val arr = org.json.JSONArray(json)
            if (arr.length() > 0) {
                editor.palettes.clear()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val colorsArr = obj.optJSONArray("colors")
                    val colors = mutableListOf<Int>()
                    if (colorsArr != null) {
                        for (j in 0 until colorsArr.length()) colors.add(colorsArr.optInt(j))
                    }
                    editor.palettes.add(
                        ColorPalette(
                            obj.optString("name", "Paleta"), colors,
                            obj.optBoolean("predefined", false)
                        )
                    )
                }
            }
        }
        prefs.getString("recent_colors_json", null)?.let { json ->
            val arr = org.json.JSONArray(json)
            editor.recentColors.clear()
            for (i in 0 until arr.length()) editor.recentColors.add(arr.optInt(i))
        }
    } catch (_: Exception) {
    }
}

private fun exportPaletteText(palette: ColorPalette, format: String): String =
    when (format) {
        "hex" -> palette.colors.joinToString("\n") {
            String.format("#%06X", it and 0xFFFFFF)
        }
        else -> buildString {
            appendLine("GIMP Palette")
            appendLine("Name: ${palette.name}")
            appendLine("Columns: 8")
            appendLine("#")
            palette.colors.forEach { color ->
                appendLine(
                    "${AndroidColor.red(color)} ${AndroidColor.green(color)} " +
                        "${AndroidColor.blue(color)}\t" +
                        String.format("#%06X", color and 0xFFFFFF)
                )
            }
        }
    }

private fun exportPaletteAse(palette: ColorPalette): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val data = java.io.DataOutputStream(out)
    data.writeBytes("ASEF")
    data.writeShort(1)
    data.writeShort(0)
    data.writeInt(palette.colors.size)
    palette.colors.forEachIndexed { index, color ->
        val name = String.format("#%06X", color and 0xFFFFFF)
        val block = java.io.ByteArrayOutputStream()
        val blockData = java.io.DataOutputStream(block)
        blockData.writeShort(name.length + 1)
        name.forEach { blockData.writeChar(it.code) }
        blockData.writeChar(0)
        blockData.writeBytes("RGB ")
        blockData.writeFloat(AndroidColor.red(color) / 255f)
        blockData.writeFloat(AndroidColor.green(color) / 255f)
        blockData.writeFloat(AndroidColor.blue(color) / 255f)
        blockData.writeShort(2)
        blockData.flush()
        data.writeShort(0x0001)
        data.writeInt(block.size())
        data.write(block.toByteArray())
    }
    data.flush()
    return out.toByteArray()
}

private fun parsePaletteBytes(bytes: ByteArray, fallbackName: String): ColorPalette? {
    val colors = mutableListOf<Int>()
    var name = fallbackName
    if (bytes.size > 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "ASEF") {
        try {
            val input = java.io.DataInputStream(java.io.ByteArrayInputStream(bytes))
            input.skipBytes(4)
            input.readShort(); input.readShort()
            val blocks = input.readInt()
            repeat(blocks) {
                val type = input.readShort().toInt() and 0xFFFF
                val length = input.readInt()
                val blockBytes = ByteArray(length)
                input.readFully(blockBytes)
                if (type == 0x0001) {
                    val block = java.io.DataInputStream(
                        java.io.ByteArrayInputStream(blockBytes)
                    )
                    val nameLen = block.readShort().toInt() and 0xFFFF
                    repeat(nameLen) { block.readChar() }
                    val model = ByteArray(4)
                    block.readFully(model)
                    if (String(model, Charsets.US_ASCII).startsWith("RGB")) {
                        val r = (block.readFloat() * 255).roundToInt().coerceIn(0, 255)
                        val g = (block.readFloat() * 255).roundToInt().coerceIn(0, 255)
                        val b = (block.readFloat() * 255).roundToInt().coerceIn(0, 255)
                        colors.add(AndroidColor.rgb(r, g, b))
                    }
                }
            }
        } catch (_: Exception) {
        }
    } else {
        val text = String(bytes, Charsets.UTF_8)
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.startsWith("Name:", ignoreCase = true) ->
                    name = line.substringAfter(":").trim().ifBlank { name }
                line.startsWith("#") && line.length >= 7 -> {
                    line.substring(1, 7).toIntOrNull(16)?.let {
                        colors.add(it or 0xFF000000.toInt())
                    }
                }
                else -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toIntOrNull()
                        val g = parts[1].toIntOrNull()
                        val b = parts[2].toIntOrNull()
                        if (r != null && g != null && b != null &&
                            r in 0..255 && g in 0..255 && b in 0..255
                        ) colors.add(AndroidColor.rgb(r, g, b))
                    }
                }
            }
        }
    }
    return if (colors.isEmpty()) null else ColorPalette(name, colors.distinct())
}

@Composable
private fun ColorDialog(editor: EditorState, onDismiss: () -> Unit) {
    val dragHaptic = rememberHapticClick()
    var editingFg by remember { mutableStateOf(editor.editingFg) }
    val initialHsv = remember {
        FloatArray(3).also {
            AndroidColor.colorToHSV(
                if (editor.editingFg) editor.colorFg else editor.colorBg, it
            )
        }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexText by remember {
        mutableStateOf(
            String.format(
                "%06X",
                (if (editor.editingFg) editor.colorFg else editor.colorBg) and 0xFFFFFF
            )
        )
    }
    var colorTab by remember { mutableIntStateOf(0) }

    val currentColor = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))

    fun applyColor(color: Int, register: Boolean) {
        if (editingFg) editor.colorFg = color else editor.colorBg = color
        if (register) editor.setColor(color, editingFg)
    }
    fun loadFrom(color: Int) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(color, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        hexText = String.format("%06X", color and 0xFFFFFF)
    }
    fun pick(color: Int) {
        loadFrom(color)
        applyColor(color, register = true)
    }

    LaunchedEffect(Unit) {
        editingFg = editor.editingFg
        loadFrom(if (editor.editingFg) editor.colorFg else editor.colorBg)
    }
    LaunchedEffect(currentColor) {
        hexText = String.format("%06X", currentColor and 0xFFFFFF)
    }

    val closeContext = LocalContext.current
    TouchModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        ),
    ) {
            Column(
                modifier = Modifier.fillMaxWidth().imePadding()
                    .heightIn(
                        max = minOf(
                            620,
                            maxOf(240, LocalConfiguration.current.screenHeightDp - 90)
                        ).dp
                    ).elasticOverscroll()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("Cor"), fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    HapticTextButton(onClick = {
                        applyColor(currentColor, register = true)
                        persistPalettes(closeContext, editor)
                        onDismiss()
                    }) { Text(tr("Fechar")) }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmallChip("Principal", editingFg, {
                        editingFg = true
                        editor.editingFg = true
                        loadFrom(editor.colorFg)
                    })
                    SmallChip("Fundo", !editingFg, {
                        editingFg = false
                        editor.editingFg = false
                        loadFrom(editor.colorBg)
                    })
                    Spacer(Modifier.weight(1f))
                    HapticIconButton(
                        onClick = {
                            val tmp = editor.colorFg
                            editor.colorFg = editor.colorBg
                            editor.colorBg = tmp
                            loadFrom(if (editingFg) editor.colorFg else editor.colorBg)
                            editor.refresh()
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            Icons.Filled.SwapHoriz, contentDescription = tr("Trocar cores"),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    ColorSwatch(
                        if (editingFg) editor.colorBg else currentColor, 30.dp,
                        !editingFg
                    ) {
                        editingFg = false
                        editor.editingFg = false
                        loadFrom(editor.colorBg)
                    }
                    ColorSwatch(
                        if (editingFg) currentColor else editor.colorFg, 34.dp,
                        editingFg
                    ) {
                        editingFg = true
                        editor.editingFg = true
                        loadFrom(editor.colorFg)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(3 to "Paleta", 2 to "RGB", 1 to "HSB", 0 to "Roda")
                        .forEach { (i, label) ->
                        Box(Modifier.weight(1f)) {
                            SmallChip(label, colorTab == i, { colorTab = i }, true, null, Modifier.fillMaxWidth())
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (colorTab == 0) {
                Canvas(
                    modifier = Modifier.fillMaxWidth().height(
                        minOf(
                            224,
                            (LocalConfiguration.current.screenHeightDp *
                                0.44f).toInt()
                        ).dp
                    )
                        .pointerInput(Unit) {
                            fun handle(offset: Offset, register: Boolean) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val radius = minOf(size.width, size.height) / 2f - 6f
                                val dx = offset.x - cx
                                val dy = offset.y - cy
                                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                                val inner = radius * 0.68f
                                if (dist > inner) {
                                    var angle = Math.toDegrees(
                                        atan2(dy.toDouble(), dx.toDouble())
                                    ).toFloat() + 90f
                                    if (angle < 0f) angle += 360f
                                    hue = angle % 360f
                                } else {
                                    val half = inner * 0.72f
                                    saturation = ((dx + half) / (2f * half))
                                        .coerceIn(0f, 1f)
                                    value = (1f - (dy + half) / (2f * half))
                                        .coerceIn(0f, 1f)
                                }
                                applyColor(
                                    AndroidColor.HSVToColor(
                                        floatArrayOf(hue, saturation, value)
                                    ), register = register
                                )
                            }
                            detectTapGestures {
                                dragHaptic()
                                handle(it, true)
                            }
                        }
                        .pointerInput(Unit) {
                            var dragOnRing: Boolean? = null
                            detectDragGestures(
                                onDragStart = { start ->
                                    dragHaptic()
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val radius = minOf(size.width, size.height) / 2f - 6f
                                    val dx = start.x - cx
                                    val dy = start.y - cy
                                    dragOnRing =
                                        kotlin.math.sqrt(dx * dx + dy * dy) > radius * 0.68f
                                },
                                onDragEnd = {
                                    dragOnRing = null
                                    applyColor(currentColor, register = true)
                                },
                                onDragCancel = { dragOnRing = null },
                                onDrag = { change, _ ->
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val radius = minOf(size.width, size.height) / 2f - 6f
                                    val dx = change.position.x - cx
                                    val dy = change.position.y - cy
                                    val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                                    val inner = radius * 0.68f
                                    if (dragOnRing == true) {
                                        var angle = Math.toDegrees(
                                            atan2(dy.toDouble(), dx.toDouble())
                                        ).toFloat() + 90f
                                        if (angle < 0f) angle += 360f
                                        hue = angle % 360f
                                    } else {
                                        val half = inner * 0.72f
                                        saturation = ((dx.coerceIn(-half, half) + half) /
                                            (2f * half)).coerceIn(0f, 1f)
                                        value = (1f - (dy.coerceIn(-half, half) + half) /
                                            (2f * half)).coerceIn(0f, 1f)
                                    }
                                    applyColor(
                                        AndroidColor.HSVToColor(
                                            floatArrayOf(hue, saturation, value)
                                        ), register = false
                                    )
                                    change.consume()
                                }
                            )
                        }
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = minOf(size.width, size.height) / 2f - 6f
                    val ringWidth = radius * 0.26f
                    val hueColors = (0..36).map { i ->
                        Color(
                            AndroidColor.HSVToColor(
                                floatArrayOf(i * 10f % 360f, 1f, 1f)
                            )
                        )
                    }
                    rotate(-90f, center) {
                        drawCircle(
                            brush = Brush.sweepGradient(hueColors, center),
                            radius = radius - ringWidth / 2f,
                            center = center,
                            style = Stroke(width = ringWidth)
                        )
                    }
                    val inner = radius * 0.68f
                    val half = inner * 0.72f
                    val pureHue = Color(
                        AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f))
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.White, pureHue)),
                        topLeft = Offset(center.x - half, center.y - half),
                        size = Size(half * 2f, half * 2f)
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black)
                        ),
                        topLeft = Offset(center.x - half, center.y - half),
                        size = Size(half * 2f, half * 2f)
                    )
                    val indicator = Offset(
                        center.x - half + saturation * half * 2f,
                        center.y - half + (1f - value) * half * 2f
                    )
                    drawCircle(Color(currentColor), radius = 9f, center = indicator)
                    drawCircle(
                        Color.Black, radius = 11f, center = indicator,
                        style = Stroke(3f)
                    )
                    drawCircle(
                        Color.White, radius = 10f, center = indicator,
                        style = Stroke(2.5f)
                    )
                    val hueAngle = Math.toRadians((hue - 90f).toDouble())
                    val hueIndicator = Offset(
                        center.x + (cos(hueAngle) * (radius - ringWidth / 2f)).toFloat(),
                        center.y + (sin(hueAngle) * (radius - ringWidth / 2f)).toFloat()
                    )
                    drawCircle(pureHue, radius = 11f, center = hueIndicator)
                    drawCircle(
                        Color.White, radius = 12f, center = hueIndicator,
                        style = Stroke(3f)
                    )
                    drawCircle(
                        Color.Black.copy(alpha = 0.4f), radius = 13.5f,
                        center = hueIndicator, style = Stroke(1.5f)
                    )
                }
                CompactSlider(
                    "Alfa", editor.brushOpacity, 0f..1f,
                    "${(editor.brushOpacity * 100).roundToInt()}%",
                    { editor.brushOpacity = it },
                    Modifier.fillMaxWidth(), labelWidth = 44.dp, valueWidth = 40.dp
                )
                if (editor.recentColors.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        editor.recentColors.take(10).forEach { color ->
                            ColorSwatch(color, 30.dp, color == currentColor) {
                                pick(color)
                            }
                        }
                    }
                }
                }
                if (colorTab == 1) {
                    CompactSlider(
                        "Matiz", hue, 0f..360f, "${hue.roundToInt()}°",
                        { v ->
                            hue = v
                            applyColor(
                                AndroidColor.HSVToColor(
                                    floatArrayOf(v, saturation, value)
                                ), register = false
                            )
                        },
                        Modifier.fillMaxWidth(), labelWidth = 58.dp, valueWidth = 40.dp
                    )
                    CompactSlider(
                        "Saturação", saturation, 0f..1f,
                        "${(saturation * 100).roundToInt()}%",
                        { v ->
                            saturation = v
                            applyColor(
                                AndroidColor.HSVToColor(
                                    floatArrayOf(hue, v, value)
                                ), register = false
                            )
                        },
                        Modifier.fillMaxWidth(), labelWidth = 58.dp, valueWidth = 40.dp
                    )
                    CompactSlider(
                        "Brilho", value, 0f..1f,
                        "${(value * 100).roundToInt()}%",
                        { v ->
                            value = v
                            applyColor(
                                AndroidColor.HSVToColor(
                                    floatArrayOf(hue, saturation, v)
                                ), register = false
                            )
                        },
                        Modifier.fillMaxWidth(), labelWidth = 58.dp, valueWidth = 40.dp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorSwatch(currentColor, 42.dp) { }
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = hexText,
                        onValueChange = { raw ->
                            val clean = raw.filter {
                                it.isDigit() || it.lowercaseChar() in 'a'..'f'
                            }.take(6)
                            hexText = clean.uppercase()
                            if (clean.length == 6) {
                                val parsed = clean.toIntOrNull(16)
                                if (parsed != null) {
                                    val color = parsed or 0xFF000000.toInt()
                                    loadFrom(color)
                                    applyColor(color, register = true)
                                }
                            }
                        },
                        label = { Text(tr("Hex")) },
                        prefix = { Text(tr("#")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    )
                }
                if (colorTab == 2) {
                Spacer(Modifier.height(8.dp))
                CompactSlider(
                    "Vermelho", AndroidColor.red(currentColor).toFloat(), 0f..255f,
                    "${AndroidColor.red(currentColor)}",
                    { v ->
                        pick(
                            AndroidColor.rgb(
                                v.roundToInt(),
                                AndroidColor.green(currentColor),
                                AndroidColor.blue(currentColor)
                            )
                        )
                    },
                    Modifier.fillMaxWidth(), labelWidth = 58.dp, valueWidth = 36.dp
                )
                CompactSlider(
                    "Verde", AndroidColor.green(currentColor).toFloat(), 0f..255f,
                    "${AndroidColor.green(currentColor)}",
                    { v ->
                        pick(
                            AndroidColor.rgb(
                                AndroidColor.red(currentColor),
                                v.roundToInt(),
                                AndroidColor.blue(currentColor)
                            )
                        )
                    },
                    Modifier.fillMaxWidth(), labelWidth = 58.dp, valueWidth = 36.dp
                )
                CompactSlider(
                    "Azul", AndroidColor.blue(currentColor).toFloat(), 0f..255f,
                    "${AndroidColor.blue(currentColor)}",
                    { v ->
                        pick(
                            AndroidColor.rgb(
                                AndroidColor.red(currentColor),
                                AndroidColor.green(currentColor),
                                v.roundToInt()
                            )
                        )
                    },
                    Modifier.fillMaxWidth(), labelWidth = 58.dp, valueWidth = 36.dp
                )
                }
                if (colorTab == 3 && editor.recentColors.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        tr("Recentes"), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        editor.recentColors.forEach { color ->
                            ColorSwatch(color, 32.dp, color == currentColor) { pick(color) }
                        }
                    }
                }
                if (colorTab == 3) {
                Spacer(Modifier.height(12.dp))
                Text(
                    tr("Paletas"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                var paletteIndex by remember { mutableIntStateOf(0) }
                val safePaletteIndex = paletteIndex.coerceIn(0, maxOf(0, editor.palettes.lastIndex))
                val activePalette = editor.palettes.getOrNull(safePaletteIndex)
                var paletteNameDialog by remember { mutableStateOf<String?>(null) }
                var exportFormat by remember { mutableStateOf("gpl") }
                val paletteContext = LocalContext.current
                val paletteScope = rememberCoroutineScope()
                val importPalette = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) paletteScope.launch { withLoading {
                        val parsed = withContext(Dispatchers.IO) {
                            try {
                                val bytes = paletteContext.contentResolver
                                    .openInputStream(uri)?.readBytes()
                                val fallback = uri.lastPathSegment
                                    ?.substringAfterLast('/')?.substringBeforeLast('.')
                                    ?.ifBlank { null } ?: "Importada"
                                bytes?.let { parsePaletteBytes(it, fallback) }
                            } catch (_: Exception) {
                                null
                            }
                        }
                        if (parsed != null) {
                            editor.palettes.add(parsed)
                            paletteIndex = editor.palettes.lastIndex
                            persistPalettes(paletteContext, editor)
                        }
                    } }
                }
                val exportPalette = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("*/*")
                ) { uri ->
                    val palette = editor.palettes.getOrNull(paletteIndex)
                    if (uri != null && palette != null) paletteScope.launch {
                        withLoading("Exportando. Espere um pouco") {
                        withContext(Dispatchers.IO) {
                            try {
                                paletteContext.contentResolver.openOutputStream(uri)?.use { out ->
                                    if (exportFormat == "ase") {
                                        out.write(exportPaletteAse(palette))
                                    } else {
                                        out.write(
                                            exportPaletteText(palette, exportFormat)
                                                .toByteArray(Charsets.UTF_8)
                                        )
                                    }
                                }
                            } catch (_: Exception) {
                            }
                        }
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    editor.palettes.forEachIndexed { index, palette ->
                        SmallChip(palette.name, paletteIndex == index, {
                            paletteIndex = index
                        })
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (activePalette != null) {
                    activePalette.colors.chunked(8).forEach { rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowColors.forEach { color ->
                                Box(
                                    Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
                                        .background(Color(color))
                                        .border(
                                            if (color == currentColor) 2.dp else 1.dp,
                                            if (color == currentColor)
                                                MaterialTheme.colorScheme.primary
                                            else Color.White.copy(alpha = 0.35f),
                                            RoundedCornerShape(16.dp)
                                        )
                                        .hapticCombinedClickable(
                                            onClick = { pick(color) },
                                            onLongClick = {
                                                activePalette.colors.remove(color)
                                                persistPalettes(paletteContext, editor)
                                            }
                                        )
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        tr("Toque para usar • toque longo remove a cor"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmallChip("Salvar cor atual", false, {
                            if (currentColor !in activePalette.colors) {
                                activePalette.colors.add(currentColor)
                                persistPalettes(paletteContext, editor)
                            }
                        }, true, Icons.Filled.Add)
                        SmallChip("Nova paleta", false, {
                            paletteNameDialog = "new"
                        }, true, Icons.Filled.CreateNewFolder)
                        SmallChip("Renomear", false, {
                            paletteNameDialog = "rename"
                        }, !activePalette.predefined, Icons.Filled.Edit)
                        SmallChip("Excluir", false, {
                            editor.palettes.remove(activePalette)
                            paletteIndex = 0
                            persistPalettes(paletteContext, editor)
                        }, !activePalette.predefined && editor.palettes.size > 1,
                            Icons.Filled.Delete)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallChip("Importar", false, {
                            importPalette.launch(arrayOf("*/*"))
                        }, true, Icons.Filled.FileOpen)
                        listOf("gpl" to "GPL", "ase" to "ASE", "hex" to "Hex")
                            .forEach { (format, label) ->
                                SmallChip(label, exportFormat == format, {
                                    exportFormat = format
                                })
                            }
                        SmallChip("Exportar", false, {
                            exportPalette.launch(
                                "${activePalette.name}." +
                                    if (exportFormat == "hex") "txt" else exportFormat
                            )
                        }, true, Icons.Filled.Share)
                    }
                }
                paletteNameDialog?.let { mode ->
                    var nameText by remember(mode) {
                        mutableStateOf(
                            if (mode == "rename") activePalette?.name ?: "" else ""
                        )
                    }
                    TouchSheet(
                        onDismissRequest = { paletteNameDialog = null },
                        title = {
                            Text(
                                if (mode == "rename") tr("Renomear paleta")
                                else tr("Nova paleta")
                            )
                        },
                        text = {
                            OutlinedTextField(
                                shape = RoundedCornerShape(16.dp),
                                colors = touchFieldColors(),
                                value = nameText,
                                onValueChange = { nameText = it.take(40) },
                                label = { Text(tr("Nome")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        confirmButton = {
                            HapticButton(
                                onClick = {
                                    val clean = nameText.trim()
                                    if (clean.isNotEmpty()) {
                                        if (mode == "rename") {
                                            activePalette?.name = clean
                                        } else {
                                            editor.palettes.add(
                                                ColorPalette(clean, listOf(currentColor))
                                            )
                                            paletteIndex = editor.palettes.lastIndex
                                        }
                                        persistPalettes(paletteContext, editor)
                                    }
                                    paletteNameDialog = null
                                },
                                enabled = nameText.isNotBlank()
                            ) { Text(tr("Salvar")) }
                        },
                        dismissButton = {
                            HapticTextButton(onClick = { paletteNameDialog = null }) {
                                Text(tr("Cancelar"))
                            }
                        }
                    )
                }
                }
            }
    }
}

@Composable
private fun ExportDialog(editor: EditorState, toast: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by remember {
        mutableStateOf(
            context.getSharedPreferences(
                "eikon_settings", android.content.Context.MODE_PRIVATE
            ).getString("export_format", "png") ?: "png"
        )
    }
    var quality by remember { mutableFloatStateOf(100f) }
    var webpLossless by remember { mutableStateOf(true) }
    var fileName by remember {
        mutableStateOf(editor.projectName.ifBlank { "Eikon" })
    }
    var sourceLayerOnly by remember { mutableStateOf(false) }
    var background by remember { mutableStateOf("transparente") }
    var sizeMode by remember { mutableStateOf("original") }
    var customWidth by remember { mutableStateOf(editor.docW.toString()) }
    var album by remember { mutableStateOf("Eikon") }
    var keepExif by remember { mutableStateOf(false) }
    var estimatedBytes by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun socialSize(): Pair<Int, Int>? = when (sizeMode) {
        "social_feed" -> 1080 to 1080
        "social_portrait" -> 1080 to 1350
        "social_story" -> 1080 to 1920
        "social_wide" -> 1200 to 628
        else -> null
    }

    fun targetWidth(): Int = when (sizeMode) {
        "2048" -> min(2048, editor.docW)
        "1080" -> min(1080, editor.docW)
        "50" -> max(1, editor.docW / 2)
        "custom" -> (customWidth.toIntOrNull() ?: editor.docW).coerceIn(1, 16384)
        else -> editor.docW
    }

    fun backgroundColor(): Int? = when {
        format == "jpg" || format == "bmp" -> when (background) {
            "preto" -> android.graphics.Color.BLACK
            "cor" -> editor.colorFg
            else -> android.graphics.Color.WHITE
        }
        background == "branco" -> android.graphics.Color.WHITE
        background == "preto" -> android.graphics.Color.BLACK
        background == "cor" -> editor.colorFg
        else -> null
    }

    suspend fun buildBytes(): ByteArray? = withContext(Dispatchers.Default) {
        if (format == "psd") {
            editorToPsdBytes(editor)
        } else if (format == "svg") {
            buildSvgExport(editor).toByteArray(Charsets.UTF_8)
        } else if (format == "ico") {
            val source = if (sourceLayerOnly) {
                renderLayerAlone(editor) ?: return@withContext null
            } else editor.composite()
            encodeIco(prepareExportBitmap(source, 256, backgroundColor()))
        } else {
            val source = if (sourceLayerOnly) {
                renderLayerAlone(editor) ?: return@withContext null
            } else {
                editor.composite()
            }
            val social = socialSize()
            val prepared = if (social != null) {
                val (tw, th) = social
                val scale = maxOf(
                    tw.toFloat() / source.width, th.toFloat() / source.height
                )
                val scaled = Bitmap.createScaledBitmap(
                    source,
                    max(1, (source.width * scale).roundToInt()),
                    max(1, (source.height * scale).roundToInt()), true
                )
                val cropped = Bitmap.createBitmap(
                    scaled,
                    max(0, (scaled.width - tw) / 2),
                    max(0, (scaled.height - th) / 2),
                    min(tw, scaled.width), min(th, scaled.height)
                )
                prepareExportBitmap(cropped, tw, backgroundColor())
            } else {
                prepareExportBitmap(source, targetWidth(), backgroundColor())
            }
            var bytes = encodeExportBytes(
                prepared, format, quality.roundToInt(), webpLossless
            )
            if (format == "jpg" && keepExif) {
                bytes = addBasicExif(context, bytes)
            }
            injectDpi(bytes, format, editor.docDpi)
        }
    }

    LaunchedEffect(
        format, quality, webpLossless, sourceLayerOnly, background,
        sizeMode, customWidth, editor.tick, keepExif
    ) {
        estimatedBytes = null
        if (PerfMode.lite) return@LaunchedEffect
        delay(350)
        estimatedBytes = try {
            buildBytes()?.size?.toLong()
        } catch (_: OutOfMemoryError) {
            editor.clearMemoryCaches()
            null
        } catch (_: Exception) {
            null
        }
    }

    val saveToFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(exportMimeOf(format))
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            withLoading("Exportando. Espere um pouco") {
                val bytes = buildBytes()
                val ok = bytes != null && withContext(Dispatchers.IO) {
                    writeBytesToUri(context, uri, bytes)
                }
                busy = false
                toast(
                    if (ok) "Arquivo salvo"
                    else "Não foi possível salvar o arquivo"
                )
                if (ok) onDismiss()
            }
        }
    }

    val socialOut = socialSize()
    val outW = if (format == "psd") editor.docW
        else socialOut?.first ?: targetWidth()
    val outH = if (format == "psd") editor.docH
    else socialOut?.second
        ?: max(1, (editor.docH.toFloat() * outW / editor.docW).roundToInt())

    TouchSheet(
        onDismissRequest = onDismiss,
        title = { Text(tr("Exportar"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 560.dp)
                    .elasticOverscroll().verticalScroll(rememberScrollState())
            ) {
                val exportPreview = remember(editor.tick, PerfMode.lite) {
                    runCatching {
                        editor.renderPreviewScaled(
                            null, if (PerfMode.lite) 360 else 720
                        )
                    }.getOrNull()
                }
                if (exportPreview != null && !exportPreview.isRecycled) {
                    Box(
                        Modifier.fillMaxWidth().height(150.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(18.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = exportPreview.asImageBitmap(),
                            contentDescription = tr("Pré-visualização"),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(6.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    tr("Formato"), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(5.dp))
                ChipGrid(
                    listOf(
                        "png" to "PNG", "jpg" to "JPG", "webp" to "WebP",
                        "bmp" to "BMP", "psd" to "PSD", "ico" to "ICO",
                        "svg" to "SVG"
                    ).map { (value, label) ->
                        ChipSpec(label, selected = format == value) {
                            format = value
                        }
                    },
                    columns = 4
                )
                if (format == "svg") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("SVG exporta texto e caminho da caneta como vetor; camadas raster não são incluídas."),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (format == "ico") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("ICO com tamanhos 16, 32, 48, 64, 128 e 256 px."),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (format == "psd") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("PSD com camadas, opacidade, mesclagem, visibilidade e máscaras. Texto e objetos inteligentes são rasterizados."),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (format == "webp") {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SmallChip("Com perdas", !webpLossless, { webpLossless = false })
                        Spacer(Modifier.width(6.dp))
                        SmallChip("Sem perdas", webpLossless, { webpLossless = true })
                    }
                }
                if ((format == "jpg" || format == "webp") && !webpLossless) {
                    Spacer(Modifier.height(4.dp))
                    CompactSlider(
                        "Qualidade", quality, 10f..100f, "${quality.roundToInt()}%",
                        { quality = it }, Modifier.fillMaxWidth()
                    )
                }

                if (format != "psd") {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr("Conteúdo"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallChip("Mesclado", !sourceLayerOnly, { sourceLayerOnly = false })
                        SmallChip("Camada ativa", sourceLayerOnly, { sourceLayerOnly = true })
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr("Fundo"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    ChipGrid(
                        buildList {
                            if (format != "jpg" && format != "bmp") {
                                add(
                                    ChipSpec(
                                        "Transparente",
                                        selected = background == "transparente"
                                    ) { background = "transparente" }
                                )
                            }
                            add(
                                ChipSpec(
                                    "Branco",
                                    selected = background == "branco"
                                ) { background = "branco" }
                            )
                            add(
                                ChipSpec(
                                    "Preto",
                                    selected = background == "preto"
                                ) { background = "preto" }
                            )
                            add(
                                ChipSpec(
                                    "Cor principal",
                                    selected = background == "cor"
                                ) { background = "cor" }
                            )
                        },
                        columns = 2
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr("Tamanho"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    ChipGrid(
                        listOf(
                            "original" to "Original", "2048" to "2048 px",
                            "1080" to "1080 px", "50" to "50%",
                            "custom" to "Personalizado"
                        ).map { (value, label) ->
                            ChipSpec(label, selected = sizeMode == value) {
                                sizeMode = value
                            }
                        },
                        columns = 3
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("Redes sociais (recorte central automático)"),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    ChipGrid(
                        listOf(
                            "social_feed" to "Feed 1:1",
                            "social_portrait" to "Retrato 4:5",
                            "social_story" to "Story 9:16",
                            "social_wide" to "Capa 1200×628"
                        ).map { (value, label) ->
                            ChipSpec(label, selected = sizeMode == value) {
                                sizeMode = value
                            }
                        },
                        columns = 2
                    )
                    if (sizeMode == "custom") {
                        Spacer(Modifier.height(7.dp))
                        OutlinedTextField(
                            shape = RoundedCornerShape(16.dp),
                            colors = touchFieldColors(),
                            value = customWidth,
                            onValueChange = {
                                customWidth = it.filter { c -> c.isDigit() }.take(5)
                            },
                            label = { Text(tr("Largura (px)"), fontSize = 12.sp) },
                            textStyle = LocalTextStyle.current.copy(fontSize = 15.sp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    shape = RoundedCornerShape(16.dp),
                    colors = touchFieldColors(),
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text(tr("Nome do arquivo"), fontSize = 12.sp) },
                    suffix = { Text(".$format", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    buildString {
                        append("$outW × $outH px")
                        val bytes = estimatedBytes
                        if (bytes != null) {
                            append(tr(" • aprox. "))
                            append(
                                if (bytes < 1024 * 1024) {
                                    "${max(1, bytes / 1024)} KB"
                                } else {
                                    String.format("%.1f MB", bytes / 1048576.0)
                                }
                            )
                        } else {
                            append(tr(" • calculando tamanho…"))
                        }
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (format == "jpg") {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SmallChip("Sem metadados", !keepExif, { keepExif = false })
                        Spacer(Modifier.width(6.dp))
                        SmallChip("EXIF básico", keepExif, { keepExif = true })
                    }
                }
                if (format != "psd") {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr("Álbum na galeria"), fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallChip(
                            "Eikon", album == "Eikon", { album = "Eikon" }
                        )
                        SmallChip("Imagens", album.isBlank(), { album = "" })
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    tr("Destino"), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                if (format != "psd") {
                    HapticButton(
                        onClick = {
                            busy = true
                            scope.launch {
                                withLoading("Exportando. Espere um pouco") {
                                    val bytes = buildBytes()
                                    val ok = bytes != null &&
                                        withContext(Dispatchers.IO) {
                                            exportBytesToGallery(
                                                context, bytes, fileName,
                                                format, album
                                            )
                                        }
                                    busy = false
                                    toast(
                                        if (ok) "Imagem salva na galeria"
                                        else "Não foi possível salvar a imagem"
                                    )
                                    if (ok) onDismiss()
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(
                            Icons.Filled.Download, contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Salvar na galeria"))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                HapticOutlinedButton(
                    onClick = {
                        saveToFile.launch(
                            fileName.ifBlank { "Eikon" } + "." + format
                        )
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(
                        Icons.Filled.FolderOpen, contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Salvar em arquivo"))
                }
                Spacer(Modifier.height(8.dp))
                HapticOutlinedButton(
                    onClick = {
                        busy = true
                        scope.launch {
                            withLoading("Exportando. Espere um pouco") {
                                val bytes = buildBytes()
                                val ok = bytes != null &&
                                    withContext(Dispatchers.IO) {
                                        shareExportBytes(
                                            context, bytes, fileName, format
                                        )
                                    }
                                busy = false
                                if (!ok) toast("Não foi possível compartilhar")
                                else onDismiss()
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(
                        Icons.Filled.Share, contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Compartilhar"))
                }
            }
        },
        confirmButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Fechar")) }
        }
    )
}

@Composable
private fun OpenProjectDialog(editor: EditorState, toast: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }
    val projects = remember(refreshKey) { listProjectInfos(context) }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    TouchSheet(
        onDismissRequest = onDismiss,
        title = { Text(tr("Abrir projeto"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            if (projects.isEmpty()) {
                Text(
                    tr("Nenhum projeto salvo ainda."), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                    items(projects) { project ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .hapticClickable {
                                    scope.launch {
                                        withLoading(
                                            "Abrindo projeto. Espere um pouco"
                                        ) {
                                            val ok = withContext(
                                                Dispatchers.IO
                                            ) {
                                                loadProject(
                                                    context, editor,
                                                    project.dirName
                                                )
                                            }
                                            if (ok) {
                                                editor.zoom = 1f
                                                editor.panX = 0f
                                                editor.panY = 0f
                                                onDismiss()
                                            } else {
                                                toast(
                                                    "Não foi possível abrir o projeto"
                                                )
                                            }
                                        }
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val thumb = produceState<Bitmap?>(
                                initialValue = null, project.thumbFile
                            ) {
                                value = withContext(Dispatchers.IO) {
                                    loadProjectThumbnail(project.thumbFile)
                                }
                            }.value
                            Box(
                                Modifier.size(width = 54.dp, height = 42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.Image, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tr(project.name), fontSize = 14.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        if (project.width > 0) {
                                            append("${project.width} × ${project.height} • ")
                                        }
                                        append(dateFormat.format(Date(project.modified)))
                                    },
                                    fontSize = 11.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HapticIconButton(onClick = {
                                deleteProject(context, project.dirName)
                                refreshKey++
                                toast("Projeto excluído")
                            }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = tr("Excluir projeto"),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Fechar")) }
        }
    )
}

@Composable
private fun ResizeDialog(editor: EditorState, mode: ResizeMode, onDismiss: () -> Unit) {
    var widthText by remember { mutableStateOf(editor.docW.toString()) }
    var heightText by remember { mutableStateOf(editor.docH.toString()) }
    var keepRatio by remember { mutableStateOf(true) }
    var dpiText by remember { mutableStateOf(editor.docDpi.toString()) }
    val ratio = if (editor.docH > 0) editor.docW.toFloat() / editor.docH else 1f
    TouchSheet(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (mode == ResizeMode.IMAGE) tr("Redimensionar imagem")
                else tr("Redimensionar tela"),
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = widthText,
                        onValueChange = { raw ->
                            widthText = raw.filter { it.isDigit() }.take(5)
                            if (mode == ResizeMode.IMAGE && keepRatio) {
                                widthText.toIntOrNull()?.let { w ->
                                    heightText = max(1, (w / ratio).roundToInt()).toString()
                                }
                            }
                        },
                        label = { Text(tr("Largura")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    )
                    Text(tr("×"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = heightText,
                        onValueChange = { raw ->
                            heightText = raw.filter { it.isDigit() }.take(5)
                            if (mode == ResizeMode.IMAGE && keepRatio) {
                                heightText.toIntOrNull()?.let { h ->
                                    widthText = max(1, (h * ratio).roundToInt()).toString()
                                }
                            }
                        },
                        label = { Text(tr("Altura")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    )
                }
                if (mode == ResizeMode.IMAGE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.hapticClickable { keepRatio = !keepRatio }
                            .padding(top = 6.dp)
                    ) {
                        HapticCheckbox(checked = keepRatio, onCheckedChange = { keepRatio = it })
                        Text(tr("Manter proporção"), fontSize = 14.sp)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = dpiText,
                        onValueChange = { dpiText = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text(tr("DPI")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(110.dp).heightIn(min = 56.dp)
                    )
                    Text(
                        tr("Salvo no projeto e gravado no PNG/JPG exportado."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (mode != ResizeMode.IMAGE) {
                    Text(
                        tr("A tela muda de tamanho sem esticar as camadas."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            HapticButton(onClick = {
                val w = (widthText.toIntOrNull() ?: 0).coerceIn(1, 8192)
                val h = (heightText.toIntOrNull() ?: 0).coerceIn(1, 8192)
                editor.docDpi = (dpiText.toIntOrNull() ?: 72).coerceIn(36, 1200)
                if (mode == ResizeMode.IMAGE) editor.resizeImage(w, h)
                else editor.resizeCanvas(w, h)
                editor.zoom = 1f
                editor.panX = 0f
                editor.panY = 0f
                onDismiss()
            }) { Text(tr("Aplicar")) }
        },
        dismissButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Cancelar")) }
        }
    )
}

@Composable
private fun RenameLayerDialog(editor: EditorState, index: Int, onDismiss: () -> Unit) {
    val layer = editor.layers.getOrNull(index)
    var name by remember { mutableStateOf(layer?.name ?: "") }
    TouchSheet(
        onDismissRequest = onDismiss,
        title = { Text(tr("Renomear camada"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                shape = RoundedCornerShape(16.dp),
                colors = touchFieldColors(),
                value = name,
                onValueChange = { name = it },
                label = { Text(tr("Nome da camada")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            )
        },
        confirmButton = {
            HapticButton(onClick = {
                layer?.name = name.trim().ifBlank { layer.name }
                editor.refresh()
                onDismiss()
            }) { Text(tr("Salvar")) }
        },
        dismissButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Cancelar")) }
        }
    )
}

@Composable
private fun TextEditBar(
    editor: EditorState,
    index: Int,
    toast: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dragHaptic = rememberHapticClick()
    val textScope = rememberCoroutineScope()
    var importedFonts by remember { mutableStateOf(loadImportedFonts(context)) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showTextColor by remember { mutableStateOf(false) }
    var textPanelCollapsed by remember { mutableStateOf(false) }
    var textTransformTab by remember { mutableIntStateOf(0) }
    var transformMode by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val liveTick = editor.textPreviewTick
    LaunchedEffect(editor.textTransforming) {
        if (editor.textTransforming) transformMode = true
    }
    var textScaleLinked by remember { mutableStateOf(true) }
    var textFineStep by remember { mutableStateOf(false) }
    var textNudgeUndoRecorded by remember { mutableStateOf(false) }
    val fontPrefs = remember {
        context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
    }
    var favoriteFonts by remember {
        mutableStateOf(
            fontPrefs.getStringSet("favorite_fonts", emptySet())
                ?.toSet() ?: emptySet()
        )
    }
    val layer = editor.layers.getOrNull(index) ?: return
    val info = layer.textInfo ?: return
    var text by remember(index, layer.id) { mutableStateOf(info.text) }
    val focusRequester = remember {
        androidx.compose.ui.focus.FocusRequester()
    }
    LaunchedEffect(index) {
        try { focusRequester.requestFocus() } catch (_: Exception) { }
    }
    val fontLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            textScope.launch {
                withLoading {
                    val (imported, skipped) = withContext(Dispatchers.IO) {
                        importFonts(context, uris)
                    }
                    importedFonts = loadImportedFonts(context)
                    if (imported.isNotEmpty()) {
                        editor.liveUpdateText(index) {
                            it.fontName = imported.first()
                        }
                    }
                    toast(
                        "${imported.size} fonte(s) importada(s)" +
                            if (skipped > 0) ", $skipped ignorada(s)" else ""
                    )
                }
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(
            alpha = 1f
        ),
        shadowElevation = 12.dp,
        modifier = modifier.fillMaxWidth()
            
    ) {
        val textPanelMaxHeight by androidx.compose.animation.core.animateDpAsState(
            if (transformMode) 330.dp else if (textPanelCollapsed) 78.dp else 640.dp,
            animationSpec = tween(280),
            label = "textPanelCollapse"
        )
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                .heightIn(max = textPanelMaxHeight)
                .clip(RoundedCornerShape(12.dp))
                .elasticOverscroll().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.OpenWith, contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    tr(
                        if (transformMode) "Transformar"
                        else if (textPanelCollapsed) {
                            "Toque para expandir o painel de texto"
                        } else {
                            "Texto"
                        }
                    ),
                    fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (transformMode) {
                    HapticButton(
                        onClick = {
                            editor.endTextTransform(index)
                            transformMode = false
                        },
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(tr("Editar texto"), fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(6.dp))
                    HapticButton(
                        onClick = {
                            editor.endTextTransform(index)
                            onDone()
                        },
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(
                            Icons.Filled.Check, contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Pronto"), fontSize = 12.sp)
                    }
                }
                HapticIconButton(
                    onClick = {
                        if (transformMode) {
                            editor.endTextTransform(index)
                            transformMode = false
                        } else {
                            textPanelCollapsed = !textPanelCollapsed
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        if (transformMode || textPanelCollapsed) {
                            Icons.Filled.KeyboardArrowUp
                        } else Icons.Filled.KeyboardArrowDown,
                        contentDescription = tr(
                            if (textPanelCollapsed) "Expandir painel"
                            else "Recolher painel"
                        ),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (!transformMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    shape = RoundedCornerShape(16.dp),
                    colors = touchFieldColors(),
                    value = text,
                    onValueChange = {
                        val capped = it.take(4000)
                        text = capped
                        editor.liveUpdateText(index) { info -> info.text = capped }
                    },
                    label = { Text(tr("Texto na tela")) },
                    maxLines = 3,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp, max = 110.dp)
                        .focusRequester(focusRequester)
                )
                HapticButton(onClick = onDone, modifier = Modifier.height(44.dp)) {
                    Icon(
                        Icons.Filled.Check, contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Pronto"), fontSize = 13.sp)
                }
            }
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().height(42.dp)
                    .hapticClickable {
                        focusManager.clearFocus()
                        editor.beginTextTransform()
                        transformMode = true
                    }
            ) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.OpenWith, contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        tr("Transformar"), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            }
            if (transformMode) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Mover/Escala", "Perspectiva", "Malha").forEachIndexed { tab, label ->
                    Surface(
                        shape = RoundedCornerShape(if (textTransformTab == tab) 99.dp else 14.dp),
                        color = if (textTransformTab == tab)
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f).height(38.dp)
                            .hapticClickable { textTransformTab = tab }
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                tr(label), fontSize = 12.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (textTransformTab == tab)
                                    FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
            when (textTransformTab) {
                0 -> {
                    CompactSlider(
                        "Escala X", info.scaleX, 10f..400f,
                        "${info.scaleX.roundToInt()}%",
                        { v -> editor.applyTextTransform(index) {
                            val ratio = if (it.scaleX != 0f) v / it.scaleX else 1f
                            it.scaleX = v
                            if (textScaleLinked) it.scaleY =
                                (it.scaleY * ratio).coerceIn(10f, 400f)
                        } },
                        Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                    )
                    CompactSlider(
                        "Escala Y", info.scaleY, 10f..400f,
                        "${info.scaleY.roundToInt()}%",
                        { v -> editor.applyTextTransform(index) {
                            val ratio = if (it.scaleY != 0f) v / it.scaleY else 1f
                            it.scaleY = v
                            if (textScaleLinked) it.scaleX =
                                (it.scaleX * ratio).coerceIn(10f, 400f)
                        } },
                        Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                    )
                    CompactSlider(
                        "Rotação", info.rotation, -180f..180f,
                        "${info.rotation.roundToInt()}°",
                        { v ->
                            val snapped = if (editor.snapEnabled) {
                                listOf(-180f, -135f, -90f, -45f, 0f, 45f, 90f, 135f, 180f)
                                    .firstOrNull { kotlin.math.abs(it - v) <= 3f } ?: v
                            } else v
                            editor.applyTextTransform(index) { it.rotation = snapped }
                        },
                        Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val step = if (textFineStep) 1f else
                            maxOf(10f, editor.docW / 100f)
                        listOf(
                            Triple(
                                Icons.Filled.KeyboardArrowLeft,
                                "Mover para a esquerda", -step to 0f
                            ),
                            Triple(
                                Icons.Filled.KeyboardArrowUp,
                                "Mover para cima", 0f to -step
                            ),
                            Triple(
                                Icons.Filled.KeyboardArrowDown,
                                "Mover para baixo", 0f to step
                            ),
                            Triple(
                                Icons.Filled.KeyboardArrowRight,
                                "Mover para a direita", step to 0f
                            )
                        ).forEach { (icon, description, delta) ->
                            NudgeButton(
                                icon,
                                description,
                                Modifier.weight(1f),
                                onPressStart = {
                                    textNudgeUndoRecorded = false
                                },
                                onRelease = {
                                    textNudgeUndoRecorded = false
                                }
                            ) {
                                editor.moveTextLayer(
                                    index, delta.first, delta.second,
                                    !textNudgeUndoRecorded
                                )
                                textNudgeUndoRecorded = true
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SmallChip("Vincular", textScaleLinked, {
                            textScaleLinked = !textScaleLinked
                        })
                        SmallChip("Snap", editor.snapEnabled, {
                            editor.snapEnabled = !editor.snapEnabled
                        })
                        SmallChip("Passo fino", textFineStep, {
                            textFineStep = !textFineStep
                        })
                        SmallChip("Inverter horizontal", info.flipH, {
                            editor.applyTextTransform(index) { it.flipH = !it.flipH }
                        })
                        SmallChip("Inverter vertical", info.flipV, {
                            editor.applyTextTransform(index) { it.flipV = !it.flipV }
                        })
                        SmallChip("Centro horizontal", false, {
                            editor.applyTextTransform(index) { it.x = editor.docW / 2f }
                        })
                        SmallChip("Centro vertical", false, {
                            editor.applyTextTransform(index) { it.y = editor.docH / 2f }
                        })
                        SmallChip("Zerar", false, {
                            editor.applyTextTransform(index) {
                                it.scaleX = 100f; it.scaleY = 100f
                                it.rotation = 0f; it.flipH = false; it.flipV = false
                            }
                        })
                    }
                }
                1 -> {
                    CompactSlider(
                        "Perspectiva X", info.perspX, -60f..60f,
                        "${info.perspX.roundToInt()}",
                        { v -> editor.applyTextTransform(index) { it.perspX = v } },
                        Modifier.fillMaxWidth(), labelWidth = 86.dp, valueWidth = 48.dp
                    )
                    CompactSlider(
                        "Perspectiva Y", info.perspY, -60f..60f,
                        "${info.perspY.roundToInt()}",
                        { v -> editor.applyTextTransform(index) { it.perspY = v } },
                        Modifier.fillMaxWidth(), labelWidth = 86.dp, valueWidth = 48.dp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallChip("Zerar perspectiva", false, {
                            editor.applyTextTransform(index) {
                                it.perspX = 0f; it.perspY = 0f
                            }
                        })
                    }
                }
                else -> {
                    CompactSlider(
                        "Malha X", info.warpX, -100f..100f,
                        "${info.warpX.roundToInt()}",
                        { v -> editor.applyTextTransform(index) { it.warpX = v } },
                        Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                    )
                    CompactSlider(
                        "Malha Y", info.warpY, -100f..100f,
                        "${info.warpY.roundToInt()}",
                        { v -> editor.applyTextTransform(index) { it.warpY = v } },
                        Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                    )
                    CompactSlider(
                        "Curva", info.curve, -100f..100f,
                        "${info.curve.roundToInt()}",
                        { v -> editor.applyTextTransform(index) { it.curve = v } },
                        Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallChip("Zerar malha", false, {
                            editor.applyTextTransform(index) {
                                it.warpX = 0f; it.warpY = 0f; it.curve = 0f
                            }
                        })
                    }
                }
            }
            }
            if (!transformMode) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallChip("Todas", !favoritesOnly, { favoritesOnly = false })
                SmallChip("Favoritas", favoritesOnly, { favoritesOnly = true },
                    true, Icons.Filled.Star)
                if (!favoritesOnly) {
                    SmallChip("Padrão", info.fontName.isEmpty(), {
                        editor.liveUpdateText(index) { it.fontName = "" }
                    })
                }
                importedFonts
                    .filter { !favoritesOnly || it in favoriteFonts }
                    .forEach { name ->
                        val typeface = FontRegistry.get(name)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (info.fontName == name)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.hapticCombinedClickable(
                                onClick = {
                                    editor.liveUpdateText(index) {
                                        it.fontName = name
                                    }
                                },
                                onLongClick = {
                                    favoriteFonts = if (name in favoriteFonts) {
                                        favoriteFonts - name
                                    } else favoriteFonts + name
                                    fontPrefs.edit()
                                        .putStringSet("favorite_fonts", favoriteFonts)
                                        .apply()
                                    toast(
                                        if (name in favoriteFonts)
                                            "Fonte favoritada"
                                        else "Fonte removida dos favoritos"
                                    )
                                }
                            )
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (name in favoriteFonts) {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = tr("Favorita"),
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    name, fontSize = 13.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontFamily = typeface?.let {
                                        FontFamily(it)
                                    }
                                )
                            }
                        }
                    }
                if (favoritesOnly && favoriteFonts.isEmpty()) {
                    Text(
                        tr("Toque longo numa fonte para favoritar"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SmallChip("Importar fontes / ZIP", false, {
                    fontLauncher.launch(
                        arrayOf(
                            "font/ttf", "font/otf", "application/x-font-ttf",
                            "application/x-font-otf", "application/zip",
                            "application/x-zip-compressed",
                            "application/octet-stream"
                        )
                    )
                }, true, Icons.Filled.Add)
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallChip("Negrito", info.bold, {
                    editor.liveUpdateText(index) { it.bold = !it.bold }
                })
                SmallChip("Itálico", info.italic, {
                    editor.liveUpdateText(index) { it.italic = !it.italic }
                })
                SmallChip("Esquerda", info.align == 0, {
                    editor.liveUpdateText(index) { it.align = 0 }
                })
                SmallChip("Centro", info.align == 1, {
                    editor.liveUpdateText(index) { it.align = 1 }
                })
                SmallChip("Direita", info.align == 2, {
                    editor.liveUpdateText(index) { it.align = 2 }
                })
                ColorSwatch(info.color, 32.dp) {
                    editor.setColor(info.color, true)
                    showTextColor = true
                }
                if (showTextColor) {
                    LaunchedEffect(editor.colorFg) {
                        if (info.color != editor.colorFg) {
                            editor.liveUpdateText(index) {
                                it.color = editor.colorFg
                            }
                        }
                    }
                    ColorDialog(editor = editor, onDismiss = {
                        showTextColor = false
                        editor.liveUpdateText(index) {
                            it.color = editor.colorFg
                        }
                    })
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CompactSlider(
                    "Tamanho", info.sizePx, 12f..400f,
                    "${info.sizePx.roundToInt()} px",
                    { v -> editor.liveUpdateText(index) { it.sizePx = v } },
                    Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                )
                CompactSlider(
                    "Espaço", info.letterSpacing, -0.1f..0.6f,
                    "${(info.letterSpacing * 100).roundToInt()}%",
                    { v -> editor.liveUpdateText(index) { it.letterSpacing = v } },
                    Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                )
                CompactSlider(
                    "Linha", info.lineHeight, 0.7f..2.2f,
                    String.format("%.2f", info.lineHeight),
                    { v -> editor.liveUpdateText(index) { it.lineHeight = v } },
                    Modifier.fillMaxWidth(), labelWidth = 62.dp, valueWidth = 48.dp
                )
            }
            }
        }
    }
}

@Composable
private fun GridGuidesDialog(editor: EditorState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    fun persist(key: String, value: Boolean) {
        context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        ).edit().putBoolean(key, value).apply()
    }
    TouchSheet(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tr("Grade, réguas e guias"), fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChipGrid(
                    listOf(
                        ChipSpec("Réguas", selected = editor.showRulers) {
                            editor.showRulers = !editor.showRulers
                            persist("show_rulers", editor.showRulers)
                        },
                        ChipSpec("Grade", selected = editor.showGrid) {
                            editor.showGrid = !editor.showGrid
                            persist("show_grid", editor.showGrid)
                        },
                        ChipSpec("Ajustar", selected = editor.snapEnabled) {
                            editor.snapEnabled = !editor.snapEnabled
                            persist("snap_enabled", editor.snapEnabled)
                        }
                    ),
                    columns = 3
                )
                Text(
                    tr("Arraste a partir da régua para criar uma guia. Arraste a guia para mover e para fora da tela para excluir."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ChipGrid(
                    listOf(
                        ChipSpec(
                            if (editor.guidesLocked) {
                                "Guias travadas"
                            } else "Travar guias",
                            selected = editor.guidesLocked
                        ) { editor.guidesLocked = !editor.guidesLocked },
                        ChipSpec("Limpar guias") {
                            editor.guidesX.clear()
                            editor.guidesY.clear()
                        },
                        ChipSpec("Guia no centro") {
                            editor.guidesX.add(editor.docW / 2f)
                            editor.guidesY.add(editor.docH / 2f)
                        }
                    ),
                    columns = 3
                )
                ChipGrid(
                    listOf(
                        "Ciano" to android.graphics.Color.rgb(0, 200, 220),
                        "Rosa" to android.graphics.Color.rgb(255, 64, 160),
                        "Verde" to android.graphics.Color.rgb(64, 220, 120)
                    ).map { (label, color) ->
                        ChipSpec(
                            label,
                            selected = editor.guideColor == color
                        ) { editor.guideColor = color }
                    },
                    columns = 3
                )
                Spacer(Modifier.height(4.dp))
                Text(tr("Unidade da régua"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                ChipGrid(
                    listOf("px", "cm", "mm", "%")
                        .mapIndexed { index, label ->
                            ChipSpec(
                                label,
                                selected = editor.rulerUnit == index
                            ) {
                                editor.rulerUnit = index
                                editor.showRulers = true
                            }
                        },
                    columns = 4
                )
                CompactSlider(
                    "Espaçamento", editor.gridSpacing, 8f..256f,
                    "${editor.gridSpacing.roundToInt()} px",
                    { editor.gridSpacing = it }, Modifier.fillMaxWidth(),
                    labelWidth = 84.dp
                )
                CompactSlider(
                    "Distância do ajuste", editor.snapDistance, 2f..40f,
                    "${editor.snapDistance.roundToInt()} px",
                    { editor.snapDistance = it }, Modifier.fillMaxWidth(),
                    labelWidth = 84.dp
                )
                ChipGrid(
                    listOf(
                        "Grade ciano" to
                            android.graphics.Color.rgb(0, 168, 200),
                        "Grade rosa" to
                            android.graphics.Color.rgb(255, 64, 160),
                        "Grade verde" to
                            android.graphics.Color.rgb(64, 220, 120),
                        "Grade branca" to android.graphics.Color.WHITE
                    ).map { (label, color) ->
                        ChipSpec(
                            label,
                            selected = editor.gridColor == color,
                            swatch = Color(color)
                        ) {
                            editor.gridColor = color
                            editor.showGrid = true
                        }
                    },
                    columns = 2
                )
                Spacer(Modifier.height(4.dp))
                Text(tr("Tipo de grade"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                ChipGrid(
                    listOf(
                        "Colunas", "Terços", "Proporção áurea",
                        "Diagonal", "Isométrica", "Quadrada"
                    ).mapIndexed { index, label ->
                        ChipSpec(
                            label,
                            selected = editor.gridType == index
                        ) {
                            editor.gridType = index
                            editor.showGrid = true
                        }
                    },
                    columns = 3
                )
                if (editor.gridType == 0) {
                    CompactSlider(
                        "Colunas", editor.gridCols.toFloat(), 1f..12f,
                        "${editor.gridCols}",
                        { editor.gridCols = it.roundToInt() }, Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Linhas", editor.gridRows.toFloat(), 1f..12f,
                        "${editor.gridRows}",
                        { editor.gridRows = it.roundToInt() }, Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Calha", editor.gridGutter, 0f..80f,
                        "${editor.gridGutter.roundToInt()} px",
                        { editor.gridGutter = it }, Modifier.fillMaxWidth()
                    )
                    CompactSlider(
                        "Margem", editor.gridMargin, 0f..160f,
                        "${editor.gridMargin.roundToInt()} px",
                        { editor.gridMargin = it }, Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            HapticButton(onClick = onDismiss) { Text(tr("Pronto")) }
        }
    )
}

@Composable
private fun ProfilePhotoCropDialog(
    source: Bitmap,
    onDismiss: () -> Unit,
    onSave: (Bitmap) -> Unit
) {
    val dragHaptic = rememberHapticClick()
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val boxPx = with(density) { 240.dp.toPx() }
    fun clampPan() {
        val coverW = boxPx * maxOf(1f, source.width.toFloat() / source.height) * zoom
        val coverH = boxPx * maxOf(1f, source.height.toFloat() / source.width) * zoom
        val maxX = maxOf(0f, (coverW - boxPx) / 2f)
        val maxY = maxOf(0f, (coverH - boxPx) / 2f)
        panX = panX.coerceIn(-maxX, maxX)
        panY = panY.coerceIn(-maxY, maxY)
    }
    TouchSheet(
        onDismissRequest = onDismiss,
        title = { Text(tr("Foto do perfil"), fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(240.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { dragHaptic() }
                            ) { change, drag ->
                                panX += drag.x
                                panY += drag.y
                                clampPan()
                                change.consume()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = source.asImageBitmap(),
                        contentDescription = tr("Pré-visualização da foto"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .offset { IntOffset(panX.roundToInt(), panY.roundToInt()) }
                            .graphicsLayer(scaleX = zoom, scaleY = zoom)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    tr("Arraste para posicionar e ajuste o zoom."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CompactSlider(
                    "Zoom", zoom, 1f..3f,
                    "${(zoom * 100).roundToInt()}%",
                    { zoom = it; clampPan() }, Modifier.fillMaxWidth(), labelWidth = 48.dp
                )
            }
        },
        confirmButton = {
            HapticButton(onClick = {
                val size = 512
                val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(out)
                val scale = maxOf(
                    size.toFloat() / source.width,
                    size.toFloat() / source.height
                ) * zoom
                val dw = source.width * scale
                val dh = source.height * scale
                val densityScale = size / boxPx
                val left = (size - dw) / 2f + panX * densityScale
                val top = (size - dh) / 2f + panY * densityScale
                canvas.drawBitmap(
                    source, null,
                    android.graphics.RectF(left, top, left + dw, top + dh),
                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                )
                onSave(out)
            }) { Text(tr("Salvar foto")) }
        },
        dismissButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Cancelar")) }
        }
    )
}

@Composable
private fun ProfileDialog(
    editor: EditorState,
    onDismiss: () -> Unit,
    toast: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(
            "eikon_settings", android.content.Context.MODE_PRIVATE
        )
    }
    var name by remember { mutableStateOf(prefs.getString("profile_name", "") ?: "") }
    var email by remember { mutableStateOf(prefs.getString("profile_email", "") ?: "") }
    var category by remember { mutableStateOf("conta") }
    var status by remember { mutableStateOf<String?>(null) }
    var photoTick by remember { mutableIntStateOf(0) }
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                withLoading("Importando foto. Espere um pouco") {
                    cropSource = withContext(Dispatchers.IO) {
                        decodePhoto(context, uri)
                    }
                }
            }
        }
    }
    var packName by remember { mutableStateOf(tr("Meu pack")) }
    val packExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                withLoading("Exportando. Espere um pouco") {
                    val ok = withContext(Dispatchers.IO) {
                        exportEikonPack(context, editor, uri, packName)
                    }
                    status = if (ok) {
                        "Pack .eikonpack exportado. Compartilhe com quem quiser."
                    } else "Não foi possível exportar o pack."
                }
            }
        }
    }
    val packImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                withLoading {
                    val result = withContext(Dispatchers.IO) {
                        importEikonPack(context, editor, uri)
                    }
                    status = result
                        ?: "Pack inválido: precisa ser .eikonpack com manifest válido."
                }
            }
        }
    }
    cropSource?.let { source ->
        ProfilePhotoCropDialog(
            source = source,
            onDismiss = { cropSource = null },
            onSave = { cropped ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        java.io.File(context.filesDir, "profile.jpg")
                            .outputStream().use {
                                cropped.compress(
                                    Bitmap.CompressFormat.JPEG, 92, it
                                )
                            }
                    }
                    photoTick++
                    cropSource = null
                    status = "Foto do perfil salva e incluída no backup."
                }
            }
        )
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                withLoading("Processando backup. Espere um pouco") {
                    val ok = withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver.openOutputStream(uri)
                                ?.use { exportBackup(context, it) } ?: false
                        } catch (_: Throwable) {
                            false
                        }
                    }
                    status = if (ok) {
                        "Backup exportado com projetos e configurações."
                    } else {
                        "Não foi possível exportar o backup."
                    }
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                withLoading("Processando backup. Espere um pouco") {
                    val count = withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver.openInputStream(uri)
                                ?.use { importBackup(context, it) } ?: -1
                        } catch (_: Throwable) {
                            -1
                        }
                    }
                    if (count >= 0) {
                        val restoredPrefs = context.getSharedPreferences(
                            "eikon_settings", android.content.Context.MODE_PRIVATE
                        )
                        hideStatusBarState.value =
                            restoredPrefs.getBoolean("hide_status_bar", false)
                        homeWallpaperDimState.floatValue = restoredPrefs
                            .getFloat("home_wallpaper_dim", 0.35f).coerceIn(0f, 0.85f)
                        homeWallpaperTickState.intValue++
                    }
                    status = if (count >= 0) {
                        "Backup restaurado. Feche e reabra o app para " +
                            "aplicar tema e idioma."
                    } else {
                        "Arquivo de backup inválido."
                    }
                }
            }
        }
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    TouchModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        ),
    ) {
            Column(
                Modifier.fillMaxWidth()
                    .imePadding()
                    .heightIn(
                        max = (LocalConfiguration.current
                            .screenHeightDp * 0.88f).dp
                    )
                    .elasticOverscroll()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                CircleShape
                            )
                            .hapticClickable {
                                photoPicker.launch(
                                    androidx.activity.result
                                        .PickVisualMediaRequest(
                                            ActivityResultContracts
                                                .PickVisualMedia.ImageOnly
                                        )
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val photoFile = java.io.File(
                            context.filesDir, "profile.jpg"
                        )
                        val photo = remember(photoTick) {
                            if (photoFile.isFile) {
                                android.graphics.BitmapFactory
                                    .decodeFile(photoFile.absolutePath)
                            } else null
                        }
                        if (photo != null) {
                            Image(
                                bitmap = photo.asImageBitmap(),
                                contentDescription = tr("Foto do perfil"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (name.isNotBlank()) {
                            Text(
                                name.trim().first().uppercase(),
                                fontSize = 24.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            Icon(
                                Icons.Filled.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr(name.ifBlank { "Seu perfil" }),
                            fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (email.isNotBlank()) {
                            Text(
                                email,
                                fontSize = 12.5.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                        }
                    }
                    HapticIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(40.dp)
                            .background(
                                MaterialTheme.colorScheme
                                    .surfaceContainerHigh,
                                CircleShape
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                CircleShape
                            )
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = tr("Fechar perfil"),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HapticFilledTonalButton(
                        onClick = {
                            photoPicker.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(
                            Icons.Filled.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Trocar foto"), fontSize = 13.sp)
                    }
                    HapticOutlinedButton(
                        onClick = {
                            java.io.File(context.filesDir, "profile.jpg")
                                .delete()
                            photoTick++
                            status = "Foto removida."
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(
                            Icons.Filled.Delete, contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Remover foto"), fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                ChipGrid(
                    listOf(
                        Triple("conta", "Conta", Icons.Filled.Person),
                        Triple("backup", "Backup", Icons.Filled.Backup),
                        Triple("packs", "Packs", Icons.Filled.Inventory2)
                    ).map { (id, label, icon) ->
                        ChipSpec(
                            label,
                            selected = category == id,
                            icon = icon
                        ) { category = id }
                    },
                    columns = 3,
                    chipHeight = 38.dp,
                    contentPadding = 6.dp,
                    iconSize = 15.dp,
                    fontSize = 12.5.sp
                )
                Spacer(Modifier.height(12.dp))
                AnimatedContent(
                    targetState = category,
                    transitionSpec = {
                        (fadeIn(tween(animMs(220))) +
                            slideInVertically(
                                tween(
                                    animMs(260),
                                    easing = FastOutSlowInEasing
                                )
                            ) { it / 14 }) togetherWith
                            fadeOut(tween(animMs(140)))
                    },
                    label = "profileCategory"
                ) { currentCategory ->
                Column {
                if (currentCategory == "conta") {
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = name, onValueChange = { name = it },
                        label = { Text(tr("Nome")) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = email, onValueChange = { email = it },
                        label = { Text(tr("Email")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    HapticButton(
                        onClick = {
                            prefs.edit()
                                .putString("profile_name", name.trim())
                                .putString("profile_email", email.trim())
                                .apply()
                            status = "Perfil local salvo neste aparelho."
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.Check, contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Salvar perfil local"))
                    }
                    Spacer(Modifier.height(10.dp))
                    HapticFilledTonalButton(
                        onClick = { category = "backup" },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Exportar configurações do app"))
                    }
                } else if (currentCategory == "packs") {
                    Text(
                        tr("Packs da comunidade (.eikonpack): paletas, estilos de camada, pincel e tema num arquivo só. Sem código executável — só dados validados."),
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        shape = RoundedCornerShape(16.dp),
                        colors = touchFieldColors(),
                        value = packName, onValueChange = { packName = it },
                        label = { Text(tr("Nome do pack")) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    HapticButton(
                        onClick = {
                            packExportLauncher.launch(
                                packName.ifBlank { "meu-pack" }
                                    .replace(Regex("[^A-Za-z0-9_-]"), "-") +
                                    ".eikonpack"
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.Inventory2,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            tr("Criar pack das minhas configurações"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    HapticFilledTonalButton(
                        onClick = {
                            packImportLauncher.launch(arrayOf("*/*"))
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Importar pack .eikonpack"))
                    }
                } else {
                    Text(
                        tr("Exporta projetos, configurações, tema, idioma, perfil e foto num único .zip. Você escolhe onde guardar o arquivo; para restaurar, importe o mesmo .zip."),
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    HapticButton(
                        onClick = {
                            exportLauncher.launch("touch-studio-backup.zip")
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.Upload, contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(tr("Exportar para o Drive ou arquivo"))
                    }
                    Spacer(Modifier.height(10.dp))
                    HapticFilledTonalButton(
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/zip", "*/*")
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.Download, contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(tr("Restaurar do Drive ou arquivo"))
                    }
                }
                }
                }
                if (status != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp, MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            tr(status!!), fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
    }
}

@Composable
private fun AboutContent(onTips: (() -> Unit)? = null) {
    val context = LocalContext.current
    var showLicenses by remember { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = tr("Eikon"),
            modifier = Modifier.size(84.dp).clip(RoundedCornerShape(24.dp))
                .background(Color.Black)
                .padding(8.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(tr("Eikon"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            stringResource(
                R.string.version,
                remember {
                    runCatching {
                        context.packageManager
                            .getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull() ?: ""
                }
            ), fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (onTips != null) {
                HapticTextButton(onClick = onTips) { Text(tr("Dicas de uso")) }
            }
            HapticTextButton(onClick = { showLicenses = true }) { Text(tr("Licenças")) }
        }
    }
    if (showLicenses) {
        TouchSheet(
            onDismissRequest = { showLicenses = false },
            title = { Text(tr("Licenças"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    tr("Fonte Inter — SIL Open Font License 1.1.\nJetpack Compose e Material 3 — Apache License 2.0.\nÍcones Material — Apache License 2.0.") + "\nPhotoCraft (MIT / Apache-2.0) — workflow inspiration; original code and identity.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                HapticTextButton(onClick = { showLicenses = false }) { Text(tr("Fechar")) }
            }
        )
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit, onTips: (() -> Unit)? = null) {
    TouchSheet(
        onDismissRequest = onDismiss,
        title = null,
        text = { AboutContent(onTips = onTips) },
        confirmButton = {
            HapticTextButton(onClick = onDismiss) { Text(tr("Fechar")) }
        }
    )
}
