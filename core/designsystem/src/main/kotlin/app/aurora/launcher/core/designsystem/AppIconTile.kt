package app.aurora.launcher.core.designsystem

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.launcher.core.model.IconShapeOption
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ProfileBadge

enum class WallpaperLabelBackdropMode {
    DARK_WALLPAPER_SHADOW,
    LIGHT_WALLPAPER_SHADOW,
    SCRIM_PILL,
}

val LocalEditJiggleAngle = compositionLocalOf<State<Float>?> { null }

internal const val APP_ICON_PRESSED_SCALE = 0.93f

private val IconFocusRingShape = RoundedCornerShape(14.dp)
private val LabelScrimPillShape = RoundedCornerShape(6.dp)
private val DarkWallpaperLabelTextStyle = AuroraTypography.labelMedium.copy(
    shadow = Shadow(
        color = Color(0xCC060A12),
        offset = Offset(0f, 1.5f),
        blurRadius = 5f,
    ),
)
private val LightWallpaperLabelTextStyle = AuroraTypography.labelMedium.copy(
    shadow = Shadow(
        color = Color(0xD9FFFFFF),
        offset = Offset(0f, 1f),
        blurRadius = 4f,
    ),
)

private data class LiquidGlassIconBrushes(
    val fillBrush: Brush,
    val outerBorderBrush: Brush,
    val sheenOverlayBrush: Brush,
    val innerRimBrush: Brush,
)

internal fun resolveAppIconPressScale(
    isPressed: Boolean,
    enabled: Boolean,
    isEditMode: Boolean,
    reduceMotion: Boolean,
): Float = if (isPressed && enabled && !isEditMode && !reduceMotion) APP_ICON_PRESSED_SCALE else 1f

fun shouldShowSwipeUpIndicator(
    hasSwipeUpGesture: Boolean,
    isEditMode: Boolean,
): Boolean = hasSwipeUpGesture && !isEditMode

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconTile(
    label: String,
    iconBitmap: ImageBitmap?,
    iconSize: Dp,
    showLabel: Boolean,
    iconShape: IconShapeOption,
    monochromeEnabled: Boolean = false,
    isSuspendedOrPaused: Boolean = false,
    isLocked: Boolean = false,
    isEditMode: Boolean = false,
    badgeCount: Int = 0,
    profileBadge: ProfileBadge = ProfileBadge.PERSONAL,
    useWallpaperScrimForLabel: Boolean = true,
    accessibilityActions: List<CustomAccessibilityAction> = emptyList(),
    enabled: Boolean = true,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onRemoveClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    iconVisualStyle: IconVisualStyle? = null,
    wallpaperLabelBackdropMode: WallpaperLabelBackdropMode = WallpaperLabelBackdropMode.SCRIM_PILL,
    hasSwipeUpGesture: Boolean = false,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val resolvedShape = remember(iconShape) { resolveIconShape(iconShape) }
    val effectiveStyle = iconVisualStyle
        ?: if (monochromeEnabled) IconVisualStyle.MONOCHROME else IconVisualStyle.ORIGINAL
    val isLiquidGlass = effectiveStyle == IconVisualStyle.LIQUID_GLASS
    val isMonochrome = effectiveStyle == IconVisualStyle.MONOCHROME

    // Jiggle runs only in Edit Mode and stops when Reduce Motion is enabled.
    val sharedJiggle = if (isEditMode && !reduceMotion) LocalEditJiggleAngle.current else null
    val rotationAnim = when {
        !isEditMode || reduceMotion -> null
        sharedJiggle != null -> sharedJiggle
        else -> {
            val transition = rememberInfiniteTransition(label = "editJiggle")
            transition.animateFloat(
                initialValue = -1.6f,
                targetValue = 1.6f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 135, easing = EaseInOutSine),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "jiggleDegrees",
            )
        }
    }

    val colorFilter: ColorFilter? = remember(isSuspendedOrPaused, isMonochrome) {
        when {
            isSuspendedOrPaused -> {
                val matrix = ColorMatrix().apply { setToSaturation(0.12f) }
                ColorFilter.colorMatrix(matrix)
            }
            isMonochrome -> {
                val matrix = ColorMatrix().apply { setToSaturation(0f) }
                ColorFilter.colorMatrix(matrix)
            }
            else -> null
        }
    }

    val fallbackInitial = remember(label) {
        label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
    }

    val interactionSource = if (enabled) remember { MutableInteractionSource() } else null
    val isPressed = if (interactionSource != null && !isEditMode && !reduceMotion) {
        interactionSource.collectIsPressedAsState().value
    } else {
        false
    }
    var pressScaleActive by remember { mutableStateOf(false) }
    val latestIsPressed = rememberUpdatedState(isPressed)
    LaunchedEffect(isPressed) {
        if (isPressed) {
            pressScaleActive = true
        }
    }
    val pressScaleState = if ((isPressed || pressScaleActive) && interactionSource != null && !isEditMode && !reduceMotion) {
        animateFloatAsState(
            targetValue = resolveAppIconPressScale(
                isPressed = isPressed,
                enabled = enabled,
                isEditMode = isEditMode,
                reduceMotion = reduceMotion,
            ),
            animationSpec = AuroraMotion.snappySpring(),
            finishedListener = { finalScale ->
                if (!latestIsPressed.value && finalScale == 1f) {
                    pressScaleActive = false
                }
            },
            label = "iconPressScale",
        )
    } else {
        null
    }

    val tileClickModifier = when {
        !enabled || interactionSource == null -> Modifier
        isEditMode -> Modifier.focusable()
        onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = onClick,
            onLongClick = onLongClick,
        )
        else -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = onClick,
        )
    }

    val showSwipeUpIndicator = shouldShowSwipeUpIndicator(
        hasSwipeUpGesture = hasSwipeUpGesture,
        isEditMode = isEditMode,
    )
    val removeCd = if (isEditMode && onRemoveClick != null) {
        stringResource(R.string.a11y_remove_from_home)
    } else {
        ""
    }
    val semanticsModifier = if (enabled) {
        val profileSuffix = when (profileBadge) {
            ProfileBadge.WORK -> stringResource(R.string.a11y_badge_work)
            ProfileBadge.CLONE -> stringResource(R.string.a11y_badge_clone)
            ProfileBadge.PRIVATE -> stringResource(R.string.private_space_section_title)
            ProfileBadge.PERSONAL -> null
        }
        val lockedSuffix = if (isLocked) stringResource(R.string.a11y_badge_locked) else null
        val suspendedSuffix = if (isSuspendedOrPaused) stringResource(R.string.a11y_badge_suspended) else null
        val unreadSuffix = if (badgeCount > 0) stringResource(R.string.a11y_badge_unread, badgeCount) else null
        val swipeUpSuffix = if (showSwipeUpIndicator) stringResource(R.string.a11y_swipe_up_gesture_badge) else null
        val fullContentDescription = if (
            profileSuffix == null &&
            lockedSuffix == null &&
            suspendedSuffix == null &&
            unreadSuffix == null &&
            swipeUpSuffix == null
        ) {
            label
        } else {
            remember(label, profileSuffix, lockedSuffix, suspendedSuffix, unreadSuffix, swipeUpSuffix) {
                buildString {
                    append(label)
                    if (profileSuffix != null) append(", ").append(profileSuffix)
                    if (lockedSuffix != null) append(", ").append(lockedSuffix)
                    if (suspendedSuffix != null) append(", ").append(suspendedSuffix)
                    if (unreadSuffix != null) append(", ").append(unreadSuffix)
                    if (swipeUpSuffix != null) append(", ").append(swipeUpSuffix)
                }
            }
        }
        Modifier.semantics {
            contentDescription = fullContentDescription
            if (accessibilityActions.isNotEmpty()) {
                customActions = accessibilityActions
            }
        }
    } else {
        Modifier.clearAndSetSemantics { }
    }

    val interactionModifier = if (enabled) {
        Modifier
            .auroraFocusRing(IconFocusRingShape)
            .then(tileClickModifier)
    } else {
        Modifier
    }

    val liquidGlassBrushes = if (isLiquidGlass) {
        remember(palette.isDark, palette.glassFill, palette.surface, palette.accent) {
            val topFrost = lerp(palette.glassFill, palette.accent, 0.22f).copy(
                alpha = if (palette.isDark) 0.48f else 0.62f,
            )
            val midFrost = lerp(palette.glassFill, palette.surface, 0.18f).copy(
                alpha = if (palette.isDark) 0.36f else 0.48f,
            )
            val bottomFrost = lerp(palette.glassFill, palette.accent, 0.14f).copy(
                alpha = if (palette.isDark) 0.42f else 0.52f,
            )
            val topLeftRim = Color.White.copy(alpha = if (palette.isDark) 0.84f else 0.96f)
            val midRim = lerp(Color.White, palette.accent, 0.36f).copy(
                alpha = if (palette.isDark) 0.42f else 0.56f,
            )
            val bottomRightRim = palette.accent.copy(alpha = if (palette.isDark) 0.54f else 0.48f)
            LiquidGlassIconBrushes(
                fillBrush = Brush.linearGradient(
                    0f to topFrost,
                    0.52f to midFrost,
                    1f to bottomFrost,
                    start = Offset.Zero,
                    end = Offset.Infinite,
                ),
                outerBorderBrush = Brush.linearGradient(
                    0f to topLeftRim,
                    0.48f to midRim,
                    1f to bottomRightRim,
                    start = Offset.Zero,
                    end = Offset.Infinite,
                ),
                sheenOverlayBrush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.34f),
                    0.38f to Color.White.copy(alpha = 0.08f),
                    0.58f to Color.Transparent,
                    0.84f to palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.12f),
                    1f to palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.22f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                ),
                innerRimBrush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = if (palette.isDark) 0.34f else 0.46f),
                    0.42f to Color.Transparent,
                    0.72f to palette.accent.copy(alpha = if (palette.isDark) 0.20f else 0.18f),
                    1f to palette.accent.copy(alpha = if (palette.isDark) 0.48f else 0.40f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                ),
            )
        }
    } else {
        null
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .defaultMinSize(
                minWidth = AuroraSpacing.minTouchTarget,
                minHeight = AuroraSpacing.minTouchTarget,
            )
            .then(semanticsModifier)
            .then(interactionModifier)
            .padding(vertical = 2.dp, horizontal = 2.dp),
    ) {
        val motionLayerModifier = if (rotationAnim != null || pressScaleState != null) {
            Modifier.graphicsLayer {
                rotationZ = rotationAnim?.value ?: 0f
                val scale = pressScaleState?.value ?: 1f
                scaleX = scale
                scaleY = scale
            }
        } else {
            Modifier
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = motionLayerModifier,
        ) {
            val iconSurfaceModifier = if (liquidGlassBrushes != null) {
                Modifier
                    .background(brush = liquidGlassBrushes.fillBrush)
                    .border(
                        width = 1.25.dp,
                        brush = liquidGlassBrushes.outerBorderBrush,
                        shape = resolvedShape,
                    )
            } else {
                Modifier
                    .background(
                        if (isMonochrome) palette.surfaceVariant else palette.surface,
                    )
                    .border(
                        width = 0.75.dp,
                        color = if (palette.isDark) {
                            palette.glassHairline.copy(alpha = 0.28f)
                        } else {
                            palette.outline.copy(alpha = 0.36f)
                        },
                        shape = resolvedShape,
                    )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .sizeIn(maxWidth = iconSize, maxHeight = iconSize)
                    .aspectRatio(1f)
                    .clip(resolvedShape)
                    .then(iconSurfaceModifier)
                    .then(if (isSuspendedOrPaused) Modifier.alpha(0.58f) else Modifier),
            ) {
                if (iconBitmap != null) {
                    val imageModifier = if (isLiquidGlass) {
                        Modifier
                            .fillMaxSize(0.86f)
                            .clip(resolvedShape)
                    } else {
                        Modifier.fillMaxSize()
                    }
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                        alpha = if (isLiquidGlass) 0.94f else 1f,
                        colorFilter = colorFilter,
                        modifier = imageModifier,
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Text(
                            text = fallbackInitial,
                            style = AuroraTypography.titleLarge,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (liquidGlassBrushes != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(brush = liquidGlassBrushes.sheenOverlayBrush),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(1.25.dp)
                            .border(
                                width = 0.85.dp,
                                brush = liquidGlassBrushes.innerRimBrush,
                                shape = resolvedShape,
                            ),
                    )
                }
            }

            if (showSwipeUpIndicator) {
                val isLightWallpaperBackdrop =
                    wallpaperLabelBackdropMode == WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW
                val indicatorBackdrop = if (isLightWallpaperBackdrop) {
                    Color(0xB8F8FAFC)
                } else {
                    Color(0x8A080D16)
                }
                val indicatorBorder = if (isLightWallpaperBackdrop) {
                    Color(0x3811161F)
                } else {
                    Color.White.copy(alpha = 0.28f)
                }
                val indicatorTint = if (isLightWallpaperBackdrop) {
                    Color(0xFF11161F).copy(alpha = 0.72f)
                } else {
                    Color(0xFFF8FAFC).copy(alpha = 0.72f)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-3).dp)
                        .size(width = 16.dp, height = 10.dp)
                        .clip(CircleShape)
                        .background(indicatorBackdrop)
                        .border(0.5.dp, indicatorBorder, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowUp,
                        contentDescription = null,
                        tint = indicatorTint,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }

            if (isEditMode && onRemoveClick != null) {
                AuroraRemoveBadge(
                    contentDescription = removeCd,
                    onClick = onRemoveClick,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-14).dp, y = (-14).dp),
                )
            } else if (badgeCount > 0) {
                val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .clip(CircleShape)
                        .background(palette.badgeRed)
                        .border(1.dp, Color.White, CircleShape)
                        .padding(horizontal = 4.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = AuroraTypography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            val hasProfileBadge = profileBadge == ProfileBadge.WORK || profileBadge == ProfileBadge.CLONE
            if (isLocked) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.outline, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
            if (hasProfileBadge) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(if (isLocked) Alignment.BottomStart else Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.outline, CircleShape),
                ) {
                    if (profileBadge == ProfileBadge.WORK) {
                        Icon(
                            imageVector = Icons.Outlined.WorkOutline,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(11.dp),
                        )
                    } else {
                        Text(
                            text = "2",
                            style = AuroraTypography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(if (iconSize < 46.dp) 2.dp else 4.dp))
            if (useWallpaperScrimForLabel) {
                when (wallpaperLabelBackdropMode) {
                    WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW -> {
                        Text(
                            text = label,
                            style = DarkWallpaperLabelTextStyle,
                            color = Color(0xFFF8FAFC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                    WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW -> {
                        Text(
                            text = label,
                            style = LightWallpaperLabelTextStyle,
                            color = Color(0xFF11161F),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                    WallpaperLabelBackdropMode.SCRIM_PILL -> {
                        Box(
                            modifier = Modifier
                                .clip(LabelScrimPillShape)
                                .background(palette.iconLabelScrim)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = label,
                                style = AuroraTypography.labelMedium,
                                color = palette.iconLabelText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = label,
                    style = AuroraTypography.labelMedium,
                    color = palette.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
