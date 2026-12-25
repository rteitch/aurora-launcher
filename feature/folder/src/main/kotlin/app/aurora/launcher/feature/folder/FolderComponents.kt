package app.aurora.launcher.feature.folder

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import android.graphics.Rect as AndroidRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.AppIconTile
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraRemoveBadge
import app.aurora.launcher.core.designsystem.AuroraSearchPill
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.GlassSurface
import app.aurora.launcher.core.designsystem.IconOverridePickerDialog
import app.aurora.launcher.core.designsystem.LocalEditJiggleAngle
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.RenameAppDialog
import app.aurora.launcher.core.designsystem.WallpaperLabelBackdropMode
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.resolveIconShape
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconShapeOption
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.rememberAppIcon
import kotlinx.coroutines.launch

internal data class FolderModalLayoutMetrics(
    val isLandscape: Boolean,
    val isCompactHeight: Boolean,
    val columns: Int,
    val maxWidthDp: Int,
)

internal fun computeFolderModalLayoutMetrics(
    screenWidthDp: Int,
    screenHeightDp: Int,
): FolderModalLayoutMetrics {
    val isLandscape = screenWidthDp > screenHeightDp && screenWidthDp >= 600
    val isPortraitTablet = !isLandscape && screenWidthDp >= 720
    val isCompactHeight = screenHeightDp < 500
    return FolderModalLayoutMetrics(
        isLandscape = isLandscape,
        isCompactHeight = isCompactHeight,
        columns = when {
            isLandscape -> 5
            isPortraitTablet -> 4
            else -> 3
        },
        maxWidthDp = when {
            isLandscape -> 560
            isPortraitTablet -> 460
            else -> 360
        },
    )
}

internal const val MAX_FOLDER_TITLE_LENGTH: Int = 32

internal fun clampFolderTitleDraft(
    value: TextFieldValue,
    maxLength: Int = MAX_FOLDER_TITLE_LENGTH,
): TextFieldValue {
    val hasLineBreaks = value.text.indexOf('\n') >= 0 || value.text.indexOf('\r') >= 0
    if (!hasLineBreaks && value.text.length <= maxLength) return value
    val sanitized = if (hasLineBreaks) {
        value.text.replace('\r', ' ').replace('\n', ' ')
    } else {
        value.text
    }
    val clamped = sanitized.take(maxLength)
    return value.copy(
        text = clamped,
        selection = TextRange(
            value.selection.start.coerceIn(0, clamped.length),
            value.selection.end.coerceIn(0, clamped.length),
        ),
        composition = value.composition?.let { comp ->
            TextRange(
                comp.start.coerceIn(0, clamped.length),
                comp.end.coerceIn(0, clamped.length),
            )
        },
    )
}

internal fun resolveEffectiveIconVisualStyle(
    iconVisualStyle: IconVisualStyle?,
    monochromeIcons: Boolean,
): IconVisualStyle = iconVisualStyle ?: if (monochromeIcons) IconVisualStyle.MONOCHROME else IconVisualStyle.ORIGINAL

internal fun previewChildrenForCoverStyle(
    children: List<WorkspaceItem.App>,
    style: FolderCoverStyle,
): List<WorkspaceItem.App> = when (style) {
    FolderCoverStyle.GRID_3X3 -> children.take(9)
    FolderCoverStyle.LARGE_2X2 -> children.take(4)
    FolderCoverStyle.COVER_FIRST_APP -> children.take(1)
}

internal fun formatFolderCountBadge(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

internal fun resolveFolderChildLabel(
    component: ComponentKey,
    entry: AppEntry?,
    customAppLabels: Map<String, String>,
): String {
    return customAppLabels[component.asCompactKey()]
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: entry?.label
        ?: component.packageName
}

internal fun filterVisibleFolderChildren(
    children: List<WorkspaceItem.App>,
    catalogByKey: Map<ComponentKey, AppEntry>,
): List<WorkspaceItem.App> = children.filter { child ->
    catalogByKey[child.component]?.isHidden != true
}

internal fun shouldDismissFolderSwipeDown(
    dragOffsetPx: Float,
    thresholdPx: Float,
): Boolean = dragOffsetPx >= thresholdPx

internal fun resolveFolderCoverTopCardOffsetDp(iconSizeDp: Float): Float =
    (iconSizeDp * 0.08f).coerceIn(3f, 5f)

internal fun resolveFolderRemoveBadgeOffsetYDp(
    folderCoverStyle: FolderCoverStyle,
    iconSizeDp: Float,
): Float = if (folderCoverStyle == FolderCoverStyle.COVER_FIRST_APP) {
    -8f + resolveFolderCoverTopCardOffsetDp(iconSizeDp)
} else {
    -8f
}

internal fun runFolderLayoutMutation(
    desktopLocked: Boolean,
    lockedNotice: String,
    onShowMessage: ((String) -> Unit)?,
    action: () -> Unit,
): Boolean {
    if (desktopLocked) {
        onShowMessage?.invoke(lockedNotice)
        return false
    }
    action()
    return true
}

internal fun canLockFolderAppWithBiometric(
    currentlyLocked: Boolean,
    isBiometricAvailable: Boolean,
): Boolean = currentlyLocked || isBiometricAvailable

internal fun filterEligibleAppsForFolder(
    catalogByKey: Map<ComponentKey, AppEntry>,
    existingChildren: List<WorkspaceItem.App>,
    customAppLabels: Map<String, String> = emptyMap(),
    query: String = "",
): List<AppEntry> {
    val existingKeys = existingChildren.mapTo(HashSet()) { it.component }
    val trimmedQuery = query.trim()
    return catalogByKey.values
        .asSequence()
        .filter { app ->
            !app.isHidden &&
                app.profileBadge != ProfileBadge.PRIVATE &&
                app.key !in existingKeys
        }
        .filter { app ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                val effectiveLabel = resolveFolderChildLabel(app.key, app, customAppLabels)
                effectiveLabel.contains(trimmedQuery, ignoreCase = true) ||
                    app.label.contains(trimmedQuery, ignoreCase = true) ||
                    app.key.packageName.contains(trimmedQuery, ignoreCase = true)
            }
        }
        .sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { app ->
                resolveFolderChildLabel(app.key, app, customAppLabels)
            },
        )
        .toList()
}

private class FolderRef<T>(var value: T)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTilePreview(
    folder: WorkspaceItem.Folder,
    iconSize: Dp,
    showLabel: Boolean,
    iconShape: IconShapeOption,
    isEditMode: Boolean,
    useWallpaperScrimForLabel: Boolean,
    iconLoader: IconCacheAndLoader,
    iconPackPackage: String?,
    accessibilityActions: List<CustomAccessibilityAction> = emptyList(),
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onRemoveClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    monochromeIcons: Boolean = false,
    badgeCount: Int = 0,
    iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    folderCoverStyle: FolderCoverStyle = FolderCoverStyle.GRID_3X3,
    iconVisualStyle: IconVisualStyle? = null,
    wallpaperLabelBackdropMode: WallpaperLabelBackdropMode = WallpaperLabelBackdropMode.SCRIM_PILL,
    enabled: Boolean = true,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val shape = remember(iconShape) { resolveIconShape(iconShape) }
    val miniSquircleShape = remember { resolveIconShape(IconShapeOption.SQUIRCLE) }
    val effectiveVisualStyle = remember(iconVisualStyle, monochromeIcons) {
        resolveEffectiveIconVisualStyle(iconVisualStyle, monochromeIcons)
    }
    val isMonochrome = effectiveVisualStyle == IconVisualStyle.MONOCHROME
    val isLiquidGlass = effectiveVisualStyle == IconVisualStyle.LIQUID_GLASS
    val displayTitle = folder.title.ifBlank { stringResource(R.string.folder_default_name) }
    val folderSummary = stringResource(R.string.a11y_folder_summary, displayTitle, folder.children.size)
    val unreadSuffix = if (badgeCount > 0) stringResource(R.string.a11y_badge_unread, badgeCount) else null
    val fullContentDescription = remember(folderSummary, unreadSuffix) {
        if (unreadSuffix != null) "$folderSummary, $unreadSuffix" else folderSummary
    }
    val monochromeFilter: ColorFilter? = remember(isMonochrome) {
        if (isMonochrome) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else {
            null
        }
    }
    val glassContainerBrush = remember(palette.isDark, palette.glassFill, palette.glassHairline, palette.accent) {
        Brush.verticalGradient(
            colors = listOf(
                palette.glassHairline.copy(alpha = if (palette.isDark) 0.24f else 0.72f),
                palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.14f),
                palette.glassFill.copy(alpha = if (palette.isDark) 0.56f else 0.54f),
            ),
        )
    }
    val glassBorderBrush = remember(palette.isDark, palette.glassHairline, palette.accent, palette.outline) {
        Brush.verticalGradient(
            colors = listOf(
                palette.glassHairline.copy(alpha = if (palette.isDark) 0.78f else 0.90f),
                palette.accent.copy(alpha = if (palette.isDark) 0.34f else 0.32f),
                palette.outline.copy(alpha = if (palette.isDark) 0.32f else 0.45f),
            ),
        )
    }
    val glassSheenBrush = remember(palette.isDark, palette.accent) {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = if (palette.isDark) 0.30f else 0.36f),
            0.38f to Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.10f),
            0.58f to Color.Transparent,
            1f to palette.accent.copy(alpha = if (palette.isDark) 0.18f else 0.14f),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    }
    val standardBorderColor = if (palette.isDark) {
        palette.glassHairline.copy(alpha = 0.45f)
    } else {
        palette.outline.copy(alpha = 0.42f)
    }
    val containerSurfaceModifier = if (isLiquidGlass) {
        Modifier
            .background(glassContainerBrush)
            .border(1.dp, glassBorderBrush, shape)
    } else {
        Modifier
            .background(palette.surfaceVariant.copy(alpha = if (isMonochrome) 0.94f else 0.92f))
            .border(1.dp, standardBorderColor, shape)
    }

    val sharedJiggle = if (isEditMode && !reduceMotion) LocalEditJiggleAngle.current else null
    val rotationAnim = when {
        !isEditMode || reduceMotion -> null
        sharedJiggle != null -> sharedJiggle
        else -> {
            val transition = rememberInfiniteTransition(label = "folderJiggle")
            transition.animateFloat(
                initialValue = -1.5f,
                targetValue = 1.5f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 140, easing = EaseInOutSine),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "folderDeg",
            )
        }
    }

    val folderClickModifier = when {
        !enabled -> Modifier
        isEditMode -> Modifier.focusable()
        else -> Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }

    val focusRingShape = remember { RoundedCornerShape(14.dp) }
    val semanticsModifier = if (enabled) {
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
            .auroraFocusRing(focusRingShape)
            .then(folderClickModifier)
    } else {
        Modifier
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
            .padding(2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = if (rotationAnim != null) {
                Modifier.graphicsLayer { rotationZ = rotationAnim.value }
            } else {
                Modifier
            },
        ) {
            val previewChildren = remember(folder.children, folderCoverStyle) {
                previewChildrenForCoverStyle(folder.children, folderCoverStyle)
            }
            when (folderCoverStyle) {
                FolderCoverStyle.COVER_FIRST_APP -> {
                    val topCardOffset = resolveFolderCoverTopCardOffsetDp(iconSize.value).dp
                    Box(
                        modifier = Modifier
                            .sizeIn(maxWidth = iconSize, maxHeight = iconSize)
                            .aspectRatio(1f),
                    ) {
                        // Top stacked card edge marks a cover folder.
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.76f)
                                .height(14.dp)
                                .clip(shape)
                                .background(
                                    when {
                                        isLiquidGlass -> palette.glassHairline.copy(alpha = if (palette.isDark) 0.26f else 0.68f)
                                        palette.isDark -> palette.surfaceVariant.copy(alpha = 0.62f)
                                        else -> palette.surface.copy(alpha = 0.88f)
                                    },
                                )
                                .border(0.75.dp, standardBorderColor, shape),
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topCardOffset)
                                .clip(shape)
                                .then(containerSurfaceModifier),
                        ) {
                            val firstChild = previewChildren.firstOrNull()
                            if (firstChild != null) {
                                val bmp = rememberAppIcon(
                                    iconLoader = iconLoader,
                                    key = firstChild.component,
                                    iconPackPackage = iconPackPackage,
                                    overrideSpec = iconOverrides[firstChild.component],
                                )
                                val coverInset = if (isLiquidGlass) (iconSize * 0.07f).coerceIn(3.dp, 5.dp) else 0.dp
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(coverInset)
                                        .clip(shape),
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = monochromeFilter,
                                            filterQuality = FilterQuality.High,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        if (isLiquidGlass) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(glassSheenBrush),
                                            )
                                        }
                                    } else {
                                        val fallbackChar = remember(displayTitle) {
                                            displayTitle.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "F"
                                        }
                                        Text(
                                            text = fallbackChar,
                                            style = AuroraTypography.titleMedium,
                                            color = palette.accent,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = palette.onSurfaceSecondary,
                                    modifier = Modifier.size((iconSize * 0.42f).coerceIn(18.dp, 28.dp)),
                                )
                            }
                        }

                        val countBadge = formatFolderCountBadge(folder.children.size)
                        if (countBadge != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(1.dp)
                                    .defaultMinSize(minWidth = 18.dp, minHeight = 16.dp)
                                    .clip(CircleShape)
                                    .background(palette.surface.copy(alpha = 0.94f))
                                    .border(
                                        width = 1.dp,
                                        color = if (isLiquidGlass) palette.accent.copy(alpha = 0.72f) else palette.outline.copy(alpha = 0.65f),
                                        shape = CircleShape,
                                    )
                                    .padding(horizontal = 4.dp),
                            ) {
                                Text(
                                    text = countBadge,
                                    style = AuroraTypography.labelSmall,
                                    color = palette.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                FolderCoverStyle.LARGE_2X2 -> {
                    val bentoPadding = (iconSize * 0.09f).coerceIn(3.dp, 6.dp)
                    val bentoGap = if (iconSize < 44.dp) 3.dp else 4.dp
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .sizeIn(maxWidth = iconSize, maxHeight = iconSize)
                            .aspectRatio(1f)
                            .clip(shape)
                            .then(containerSurfaceModifier)
                            .padding(bentoPadding),
                    ) {
                        if (previewChildren.isEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = palette.onSurfaceSecondary,
                                modifier = Modifier.size((iconSize * 0.42f).coerceIn(18.dp, 28.dp)),
                            )
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(bentoGap),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                for (row in 0 until 2) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(bentoGap),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                    ) {
                                        for (col in 0 until 2) {
                                            val idx = row * 2 + col
                                            val child = previewChildren.getOrNull(idx)
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(miniSquircleShape)
                                                    .then(
                                                        if (child != null && isLiquidGlass) {
                                                            Modifier
                                                                .background(palette.surface.copy(alpha = 0.24f))
                                                                .border(0.5.dp, palette.glassHairline.copy(alpha = 0.5f), miniSquircleShape)
                                                        } else {
                                                            Modifier
                                                        },
                                                    ),
                                            ) {
                                                if (child != null) {
                                                    val bmp = rememberAppIcon(
                                                        iconLoader = iconLoader,
                                                        key = child.component,
                                                        iconPackPackage = iconPackPackage,
                                                        overrideSpec = iconOverrides[child.component],
                                                        sizePx = IconCacheAndLoader.MINI_ICON_SIZE_PX,
                                                    )
                                                    if (bmp != null) {
                                                        Image(
                                                            bitmap = bmp,
                                                            contentDescription = null,
                                                            contentScale = ContentScale.Crop,
                                                            colorFilter = monochromeFilter,
                                                            filterQuality = FilterQuality.High,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                        if (isLiquidGlass) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .background(glassSheenBrush),
                                                            )
                                                        }
                                                    } else {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .background(palette.accent.copy(alpha = 0.35f)),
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

                FolderCoverStyle.GRID_3X3 -> {
                    val innerPadding = (iconSize * 0.1f).coerceIn(3.dp, 6.dp)
                    val cellGap = if (iconSize < 42.dp) 1.5.dp else 2.dp
                    val miniRadius = if (iconSize < 42.dp) 3.dp else 4.dp
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .sizeIn(maxWidth = iconSize, maxHeight = iconSize)
                            .aspectRatio(1f)
                            .clip(shape)
                            .then(containerSurfaceModifier)
                            .padding(innerPadding),
                    ) {
                        if (previewChildren.isEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = palette.onSurfaceSecondary,
                                modifier = Modifier.size((iconSize * 0.42f).coerceIn(18.dp, 28.dp)),
                            )
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(cellGap),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                for (row in 0 until 3) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(cellGap),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                    ) {
                                        for (col in 0 until 3) {
                                            val idx = row * 3 + col
                                            val child = previewChildren.getOrNull(idx)
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(miniRadius))
                                                    .then(
                                                        if (child != null && isLiquidGlass) {
                                                            Modifier.border(
                                                                width = 0.5.dp,
                                                                color = palette.glassHairline.copy(alpha = 0.42f),
                                                                shape = RoundedCornerShape(miniRadius),
                                                            )
                                                        } else {
                                                            Modifier
                                                        },
                                                    ),
                                            ) {
                                                if (child != null) {
                                                    val bmp = rememberAppIcon(
                                                        iconLoader = iconLoader,
                                                        key = child.component,
                                                        iconPackPackage = iconPackPackage,
                                                        overrideSpec = iconOverrides[child.component],
                                                        sizePx = IconCacheAndLoader.MINI_ICON_SIZE_PX,
                                                    )
                                                    if (bmp != null) {
                                                        Image(
                                                            bitmap = bmp,
                                                            contentDescription = null,
                                                            contentScale = ContentScale.Crop,
                                                            colorFilter = monochromeFilter,
                                                            filterQuality = FilterQuality.High,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    } else {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .background(palette.accent.copy(alpha = 0.35f)),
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

            if (isEditMode && onRemoveClick != null) {
                val removeBadgeOffsetY = resolveFolderRemoveBadgeOffsetYDp(
                    folderCoverStyle = folderCoverStyle,
                    iconSizeDp = iconSize.value,
                ).dp
                AuroraRemoveBadge(
                    contentDescription = stringResource(R.string.a11y_remove_from_home),
                    onClick = onRemoveClick,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-8).dp, y = removeBadgeOffsetY),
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
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(if (iconSize < 46.dp) 2.dp else 4.dp))
            if (useWallpaperScrimForLabel) {
                when (wallpaperLabelBackdropMode) {
                    WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW -> {
                        Text(
                            text = displayTitle,
                            style = AuroraTypography.labelMedium.copy(
                                shadow = Shadow(
                                    color = Color(0xCC060A12),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 5f,
                                ),
                            ),
                            color = Color(0xFFF8FAFC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                    WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW -> {
                        Text(
                            text = displayTitle,
                            style = AuroraTypography.labelMedium.copy(
                                shadow = Shadow(
                                    color = Color(0xD9FFFFFF),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 4f,
                                ),
                            ),
                            color = Color(0xFF11161F),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                    WallpaperLabelBackdropMode.SCRIM_PILL -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.iconLabelScrim)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = displayTitle,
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
                    text = displayTitle,
                    style = AuroraTypography.labelMedium,
                    color = palette.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun FolderOverlayModal(
    folder: WorkspaceItem.Folder?,
    catalogByKey: Map<ComponentKey, AppEntry>,
    badgeCounts: Map<String, Int>,
    glassTier: GlassTier,
    iconSize: Dp,
    iconShape: IconShapeOption,
    monochromeIcons: Boolean,
    iconPackPackage: String?,
    iconLoader: IconCacheAndLoader,
    onDismiss: () -> Unit,
    onRenameFolder: (ItemId, String) -> Unit,
    onAppClick: (ComponentKey) -> Unit,
    onRemoveChildFromFolder: (ItemId) -> Unit,
    onSortAlphabetically: ((ItemId) -> Unit)? = null,
    iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    onOpenAppInfo: ((ComponentKey) -> Unit)? = null,
    onToggleAppHidden: ((ComponentKey, Boolean) -> Unit)? = null,
    onToggleAppLocked: ((ComponentKey, Boolean) -> Unit)? = null,
    onShareApp: ((ComponentKey, String) -> Unit)? = null,
    onUninstallApp: ((ComponentKey) -> Unit)? = null,
    onSetIconOverride: ((IconOverrideSpec) -> Unit)? = null,
    onClearIconOverride: ((ComponentKey) -> Unit)? = null,
    onQueryShortcuts: (suspend (ComponentKey) -> List<AppShortcutItem>)? = null,
    onLaunchShortcut: ((LaunchTarget) -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    iconPackGateway: IconPackGateway? = null,
    onAuthenticateBiometric: (suspend (String, String) -> Boolean)? = null,
    customAppLabels: Map<String, String> = emptyMap(),
    onRenameApp: ((ComponentKey, String?) -> Unit)? = null,
    iconVisualStyle: IconVisualStyle? = null,
    onAddAppsToFolder: ((ItemId, List<ComponentKey>) -> Unit)? = null,
    onOpenIconSettings: (() -> Unit)? = null,
    onAppClickWithBounds: ((ComponentKey, AndroidRect) -> Unit)? = null,
    desktopLocked: Boolean = false,
    isBiometricAvailable: Boolean = true,
) {
    val visible = folder != null
    val reduceMotion = AuroraTheme.reduceMotion
    val palette = AuroraTheme.palette
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val dismissWithFocusClear: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onDismiss()
    }

    if (visible) {
        BackHandler(onBack = dismissWithFocusClear)
    }

    var lastVisibleFolder by remember { mutableStateOf<WorkspaceItem.Folder?>(null) }
    if (folder != null) {
        lastVisibleFolder = folder
    }

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        DisposableEffect(Unit) {
            onDispose { lastVisibleFolder = null }
        }
        val activeFolder = folder ?: lastVisibleFolder ?: return@AnimatedVisibility
        val scrimAlphaState = transition.animateFloat(
            transitionSpec = {
                when {
                    reduceMotion -> tween(80)
                    targetState == EnterExitState.Visible -> AuroraMotion.folderSpring()
                    else -> AuroraMotion.exitTween(140)
                }
            },
            label = "folderScrimAlpha",
        ) { enterExitState ->
            if (enterExitState == EnterExitState.Visible) 0.56f else 0f
        }
        val fallbackTitle = stringResource(R.string.folder_default_name)
        val visibleChildren = remember(activeFolder.children, catalogByKey) {
            filterVisibleFolderChildren(activeFolder.children, catalogByKey)
        }
        var isEditingTitle by rememberSaveable(activeFolder.id.value) { mutableStateOf(false) }
        // Key by folder ID with synchronous TextFieldValue so IME cursor stays steady.
        var draftTitle by rememberSaveable(activeFolder.id.value, stateSaver = TextFieldValue.Saver) {
            val initialTitle = activeFolder.title.ifBlank { fallbackTitle }
            mutableStateOf(
                TextFieldValue(
                    text = initialTitle,
                    selection = TextRange(initialTitle.length),
                ),
            )
        }
        var selectedChildForAction by remember(activeFolder.id.value) { mutableStateOf<WorkspaceItem.App?>(null) }
        var childShortcuts by remember(activeFolder.id.value) { mutableStateOf<List<AppShortcutItem>>(emptyList()) }
        var renameTarget by remember(activeFolder.id.value) { mutableStateOf<Pair<ComponentKey, String>?>(null) }
        var iconOverrideTarget by remember(activeFolder.id.value) { mutableStateOf<Pair<ComponentKey, String>?>(null) }
        var uninstallConfirmTarget by remember(activeFolder.id.value) { mutableStateOf<Pair<ComponentKey, String>?>(null) }
        var pendingPhotoPickTarget by remember(activeFolder.id.value) { mutableStateOf<ComponentKey?>(null) }
        var showAddAppsDialog by remember(activeFolder.id.value) { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val dragOffsetY = remember(activeFolder.id.value) { Animatable(0f) }
        val gridDragAccumulatorRef = remember(activeFolder.id.value) { FolderRef(0f) }
        val dismissThresholdPx = with(density) { 72.dp.toPx() }
        val latestDismissWithFocusClear by rememberUpdatedState(dismissWithFocusClear)
        val latestIsEditingTitle by rememberUpdatedState(isEditingTitle)

        LaunchedEffect(visible, activeFolder.id.value) {
            if (visible) {
                gridDragAccumulatorRef.value = 0f
                if (dragOffsetY.value != 0f) {
                    dragOffsetY.snapTo(0f)
                }
            }
        }

        LaunchedEffect(desktopLocked) {
            if (desktopLocked) {
                if (isEditingTitle) {
                    isEditingTitle = false
                    keyboardController?.hide()
                    focusManager.clearFocus(force = true)
                }
                if (showAddAppsDialog) {
                    showAddAppsDialog = false
                }
            }
        }

        val iconUpdatedNotice = stringResource(R.string.icon_override_updated_notice)
        val iconResetNotice = stringResource(R.string.icon_override_reset_notice)
        val renameUpdatedNotice = stringResource(R.string.rename_app_updated_notice)
        val renameResetNotice = stringResource(R.string.rename_app_reset_notice)
        val gridLockedNotice = stringResource(R.string.home_grid_locked_notice)
        val biometricUnavailableLockNotice = stringResource(R.string.biometric_unavailable_lock_notice)
        val unlockSettingsTitle = stringResource(R.string.biometric_unlock_settings_title)
        val unlockSettingsSubtitle = stringResource(R.string.biometric_unlock_settings_subtitle)

        val photoPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            val targetKey = pendingPhotoPickTarget
            pendingPhotoPickTarget = null
            if (uri != null && targetKey != null && onSetIconOverride != null) {
                scope.launch {
                    val oldOverride = iconOverrides[targetKey]
                    val importedPath = iconLoader.importCustomIconFromUri(uri, targetKey)
                    if (importedPath != null) {
                        onSetIconOverride(
                            IconOverrideSpec(
                                component = targetKey,
                                customImagePath = importedPath,
                            ),
                        )
                        val oldPath = oldOverride?.customImagePath
                        if (!oldPath.isNullOrBlank() && oldPath != importedPath) {
                            iconLoader.deleteCustomIconOverrideFile(oldPath)
                        }
                        iconLoader.evict(targetKey, iconPackPackage, oldOverride)
                        onShowMessage?.invoke(iconUpdatedNotice)
                    }
                }
            }
        }

        LaunchedEffect(selectedChildForAction?.component, onQueryShortcuts) {
            val key = selectedChildForAction?.component
            childShortcuts = if (key != null && onQueryShortcuts != null) {
                runCatching { onQueryShortcuts(key) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
        }

        val modalFocusRequester = remember { FocusRequester() }
        val renameFocusRequester = remember { FocusRequester() }

        LaunchedEffect(activeFolder.id.value, isEditingTitle) {
            if (isEditingTitle) {
                val focused = runCatching {
                    renameFocusRequester.requestFocus()
                    true
                }.getOrDefault(false)
                if (focused) {
                    keyboardController?.show()
                }
            } else {
                runCatching { modalFocusRequester.requestFocus() }
            }
        }

        val cancelTitleEdit: () -> Unit = {
            val resetTitle = activeFolder.title.ifBlank { fallbackTitle }
            draftTitle = TextFieldValue(
                text = resetTitle,
                selection = TextRange(resetTitle.length),
            )
            isEditingTitle = false
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }

        val commitTitleEdit: () -> Unit = {
            runFolderLayoutMutation(
                desktopLocked = desktopLocked,
                lockedNotice = gridLockedNotice,
                onShowMessage = onShowMessage,
            ) {
                onRenameFolder(activeFolder.id, draftTitle.text.trim().ifBlank { fallbackTitle })
            }
            isEditingTitle = false
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }

        BackHandler(enabled = visible && showAddAppsDialog) {
            showAddAppsDialog = false
        }
        BackHandler(enabled = visible && uninstallConfirmTarget != null) {
            uninstallConfirmTarget = null
        }
        BackHandler(enabled = visible && renameTarget != null) {
            renameTarget = null
        }
        BackHandler(enabled = visible && iconOverrideTarget != null) {
            iconOverrideTarget = null
        }
        BackHandler(enabled = visible && selectedChildForAction != null) {
            selectedChildForAction = null
        }
        BackHandler(enabled = visible && isEditingTitle) {
            cancelTitleEdit()
        }

        val configuration = LocalConfiguration.current
        val folderLayout = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
            computeFolderModalLayoutMetrics(
                screenWidthDp = configuration.screenWidthDp,
                screenHeightDp = configuration.screenHeightDp,
            )
        }
        val maxGridHeight = (configuration.screenHeightDp * 0.54f).coerceIn(132f, 440f).dp
        val isCompactModal = folderLayout.isCompactHeight
        val modalPadding = if (isCompactModal) AuroraSpacing.md else AuroraSpacing.lg
        val effectiveIconSize = if (isCompactModal) {
            iconSize.coerceIn(44.dp, 48.dp)
        } else {
            iconSize.coerceIn(48.dp, 64.dp)
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val a = scrimAlphaState.value.coerceIn(0f, 1f)
                    if (a > 0.001f) {
                        drawRect(Color.Black.copy(alpha = a))
                    }
                }
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .imePadding()
                .focusRequester(modalFocusRequester)
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    if ((keyEvent.type == KeyEventType.KeyDown || keyEvent.type == KeyEventType.KeyUp) && keyEvent.key == Key.Escape) {
                        if (keyEvent.type == KeyEventType.KeyUp) {
                            when {
                                showAddAppsDialog -> showAddAppsDialog = false
                                uninstallConfirmTarget != null -> uninstallConfirmTarget = null
                                renameTarget != null -> renameTarget = null
                                iconOverrideTarget != null -> iconOverrideTarget = null
                                selectedChildForAction != null -> selectedChildForAction = null
                                isEditingTitle -> cancelTitleEdit()
                                else -> dismissWithFocusClear()
                            }
                        }
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    enabled = visible,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissWithFocusClear,
                )
                .padding(modalPadding),
        ) {
            val headerSwipeModifier = if (!isEditingTitle) {
                Modifier.pointerInput(activeFolder.id.value, dismissThresholdPx, reduceMotion) {
                    var dragAccumulator = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragAccumulator = dragOffsetY.value
                        },
                        onVerticalDrag = { _, dragAmount ->
                            dragAccumulator = (dragAccumulator + dragAmount).coerceAtLeast(0f)
                            scope.launch { dragOffsetY.snapTo(dragAccumulator) }
                        },
                        onDragEnd = {
                            if (shouldDismissFolderSwipeDown(dragAccumulator, dismissThresholdPx)) {
                                latestDismissWithFocusClear()
                            } else {
                                dragAccumulator = 0f
                                scope.launch {
                                    if (reduceMotion) {
                                        dragOffsetY.snapTo(0f)
                                    } else {
                                        dragOffsetY.animateTo(0f, AuroraMotion.folderSpring())
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            dragAccumulator = 0f
                            scope.launch {
                                if (reduceMotion) {
                                    dragOffsetY.snapTo(0f)
                                } else {
                                    dragOffsetY.animateTo(0f, AuroraMotion.folderSpring())
                                }
                            }
                        },
                    )
                }
            } else {
                Modifier
            }
            val gridSwipeDismissNestedScroll = remember(activeFolder.id.value, dismissThresholdPx, reduceMotion) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source == NestedScrollSource.UserInput && !latestIsEditingTitle && gridDragAccumulatorRef.value > 0f && available.y < 0f) {
                            val prev = gridDragAccumulatorRef.value
                            val next = (prev + available.y).coerceAtLeast(0f)
                            gridDragAccumulatorRef.value = next
                            scope.launch { dragOffsetY.snapTo(next) }
                            return Offset(0f, next - prev)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (source == NestedScrollSource.UserInput && !latestIsEditingTitle && available.y > 0f) {
                            val next = (gridDragAccumulatorRef.value + available.y).coerceAtLeast(0f)
                            gridDragAccumulatorRef.value = next
                            scope.launch { dragOffsetY.snapTo(next) }
                            return Offset(0f, available.y)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        val dragged = gridDragAccumulatorRef.value
                        if (dragged > 0f) {
                            gridDragAccumulatorRef.value = 0f
                            if (shouldDismissFolderSwipeDown(dragged, dismissThresholdPx)) {
                                latestDismissWithFocusClear()
                            } else {
                                scope.launch {
                                    if (reduceMotion) {
                                        dragOffsetY.snapTo(0f)
                                    } else {
                                        dragOffsetY.animateTo(0f, AuroraMotion.folderSpring())
                                    }
                                }
                            }
                            return available
                        }
                        return Velocity.Zero
                    }
                }
            }
            GlassSurface(
                tier = glassTier,
                cornerRadius = AuroraRadii.folder,
                bakeDebounceMs = 150L,
                modifier = Modifier
                    .animateEnterExit(
                        enter = if (reduceMotion) {
                            fadeIn(tween(80))
                        } else {
                            scaleIn(
                                initialScale = 0.88f,
                                animationSpec = AuroraMotion.folderSpring(),
                            ) + fadeIn(AuroraMotion.folderSpring())
                        },
                        exit = if (reduceMotion) {
                            fadeOut(tween(80))
                        } else {
                            scaleOut(
                                targetScale = 0.92f,
                                animationSpec = AuroraMotion.exitTween(140),
                            ) + fadeOut(AuroraMotion.exitTween(120))
                        },
                    )
                    .widthIn(max = folderLayout.maxWidthDp.dp)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = dragOffsetY.value }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            palette.surface.copy(
                                alpha = when {
                                    glassTier == GlassTier.TIER_C_SOLID -> 0.98f
                                    palette.isDark -> 0.95f
                                    else -> 0.98f
                                },
                            ),
                        )
                        .padding(modalPadding),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactModal) AuroraSpacing.sm else AuroraSpacing.md),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(headerSwipeModifier),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 2.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(palette.outline.copy(alpha = if (palette.isDark) 0.55f else 0.45f)),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (isEditingTitle) {
                                OutlinedTextField(
                                    value = draftTitle,
                                    onValueChange = { next ->
                                        draftTitle = clampFolderTitleDraft(next)
                                    },
                                    singleLine = true,
                                    label = { Text(stringResource(R.string.folder_rename_label)) },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = { commitTitleEdit() },
                                    ),
                                    shape = RoundedCornerShape(AuroraRadii.input),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(renameFocusRequester)
                                        .onPreviewKeyEvent { keyEvent ->
                                            val isEnter = keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter
                                            if (isEnter && (keyEvent.type == KeyEventType.KeyDown || keyEvent.type == KeyEventType.KeyUp)) {
                                                if (keyEvent.type == KeyEventType.KeyUp) {
                                                    commitTitleEdit()
                                                }
                                                true
                                            } else {
                                                false
                                            }
                                        },
                                )
                                IconButton(
                                    onClick = commitTitleEdit,
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = AuroraSpacing.minTouchTarget,
                                            minHeight = AuroraSpacing.minTouchTarget,
                                        )
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = stringResource(R.string.action_save),
                                        tint = palette.accent,
                                    )
                                }
                                IconButton(
                                    onClick = cancelTitleEdit,
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = AuroraSpacing.minTouchTarget,
                                            minHeight = AuroraSpacing.minTouchTarget,
                                        )
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.action_cancel),
                                        tint = palette.onSurface,
                                    )
                                }
                            } else {
                                val wrapHeaderActions = configuration.screenWidthDp < 380 || density.fontScale > 1.3f
                                val addButton: (@Composable () -> Unit)? = if (onAddAppsToFolder != null) {
                                    {
                                        IconButton(
                                            onClick = {
                                                runFolderLayoutMutation(
                                                    desktopLocked = desktopLocked,
                                                    lockedNotice = gridLockedNotice,
                                                    onShowMessage = onShowMessage,
                                                ) {
                                                    showAddAppsDialog = true
                                                }
                                            },
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                                .auroraFocusRing(CircleShape),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = stringResource(R.string.folder_add_apps_cd),
                                                tint = palette.accent,
                                            )
                                        }
                                    }
                                } else {
                                    null
                                }
                                val editButton: @Composable () -> Unit = {
                                    IconButton(
                                        onClick = {
                                            runFolderLayoutMutation(
                                                desktopLocked = desktopLocked,
                                                lockedNotice = gridLockedNotice,
                                                onShowMessage = onShowMessage,
                                            ) {
                                                val currentTitle = activeFolder.title.ifBlank { fallbackTitle }
                                                draftTitle = TextFieldValue(
                                                    text = currentTitle,
                                                    selection = TextRange(currentTitle.length),
                                                )
                                                isEditingTitle = true
                                            }
                                        },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                            .auroraFocusRing(CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.folder_rename_action),
                                            tint = palette.onSurface,
                                        )
                                    }
                                }
                                val sortButton: (@Composable () -> Unit)? = if (onSortAlphabetically != null && visibleChildren.size > 1) {
                                    {
                                        IconButton(
                                            onClick = {
                                                runFolderLayoutMutation(
                                                    desktopLocked = desktopLocked,
                                                    lockedNotice = gridLockedNotice,
                                                    onShowMessage = onShowMessage,
                                                ) {
                                                    onSortAlphabetically(activeFolder.id)
                                                }
                                            },
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                                .auroraFocusRing(CircleShape),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.SortByAlpha,
                                                contentDescription = stringResource(R.string.folder_sort_alphabetical),
                                                tint = palette.onSurface,
                                            )
                                        }
                                    }
                                } else {
                                    null
                                }
                                val closeButton: @Composable () -> Unit = {
                                    IconButton(
                                        onClick = dismissWithFocusClear,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                            .auroraFocusRing(CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.action_close),
                                            tint = palette.onSurface,
                                        )
                                    }
                                }
                                if (wrapHeaderActions) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = activeFolder.title.ifBlank { fallbackTitle },
                                                    style = AuroraTypography.titleLarge,
                                                    color = palette.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = stringResource(R.string.folder_item_count, visibleChildren.size),
                                                    style = AuroraTypography.bodyMedium,
                                                    color = palette.onSurfaceSecondary,
                                                )
                                            }
                                            closeButton()
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            addButton?.invoke()
                                            editButton()
                                            sortButton?.invoke()
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 4.dp),
                                    ) {
                                        Text(
                                            text = activeFolder.title.ifBlank { fallbackTitle },
                                            style = AuroraTypography.titleLarge,
                                            color = palette.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(R.string.folder_item_count, visibleChildren.size),
                                            style = AuroraTypography.bodyMedium,
                                            color = palette.onSurfaceSecondary,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        addButton?.invoke()
                                        editButton()
                                        sortButton?.invoke()
                                        closeButton()
                                    }
                                }
                            }
                        }
                    }

                    val removeLabel = stringResource(R.string.folder_remove_item)
                    if (visibleChildren.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(headerSwipeModifier)
                                .padding(vertical = AuroraSpacing.lg, horizontal = AuroraSpacing.sm),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = palette.onSurfaceSecondary,
                                modifier = Modifier.size(32.dp),
                            )
                            if (activeFolder.children.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.folder_hidden_only_body),
                                    style = AuroraTypography.bodyMedium,
                                    color = palette.onSurfaceSecondary,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.folder_empty_title),
                                    style = AuroraTypography.titleMedium,
                                    color = palette.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.folder_empty_body),
                                    style = AuroraTypography.bodyMedium,
                                    color = palette.onSurfaceSecondary,
                                )
                                if (onAddAppsToFolder != null) {
                                    Button(
                                        onClick = {
                                            runFolderLayoutMutation(
                                                desktopLocked = desktopLocked,
                                                lockedNotice = gridLockedNotice,
                                                onShowMessage = onShowMessage,
                                            ) {
                                                showAddAppsDialog = true
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accent,
                                            contentColor = palette.onAccent,
                                        ),
                                        shape = RoundedCornerShape(AuroraRadii.input),
                                        modifier = Modifier
                                            .padding(top = AuroraSpacing.xs)
                                            .defaultMinSize(minHeight = 44.dp)
                                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.folder_add_apps_cta),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(folderLayout.columns),
                            contentPadding = PaddingValues(vertical = AuroraSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(if (isCompactModal) AuroraSpacing.sm else AuroraSpacing.md),
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = maxGridHeight)
                                .nestedScroll(gridSwipeDismissNestedScroll),
                        ) {
                            items(visibleChildren, key = { it.id.value }) { child ->
                                val entry = catalogByKey[child.component]
                                val label = resolveFolderChildLabel(child.component, entry, customAppLabels)
                                val bmp = rememberAppIcon(
                                    iconLoader = iconLoader,
                                    key = child.component,
                                    iconPackPackage = iconPackPackage,
                                    overrideSpec = iconOverrides[child.component],
                                )
                                val badge = badgeCounts[child.component.packageName] ?: 0
                                val tileCoordsRef = remember(child.id) { FolderRef<LayoutCoordinates?>(null) }
                                AppIconTile(
                                    label = label,
                                    iconBitmap = bmp,
                                    iconSize = effectiveIconSize,
                                    showLabel = true,
                                    iconShape = iconShape,
                                    monochromeEnabled = monochromeIcons,
                                    iconVisualStyle = iconVisualStyle,
                                    isSuspendedOrPaused = entry?.isSuspended == true || entry?.isQuietModePaused == true,
                                    isLocked = entry?.isLocked == true,
                                    badgeCount = badge,
                                    profileBadge = entry?.profileBadge ?: app.aurora.launcher.core.model.ProfileBadge.PERSONAL,
                                    useWallpaperScrimForLabel = false,
                                    accessibilityActions = listOf(
                                        CustomAccessibilityAction(removeLabel) {
                                            runFolderLayoutMutation(
                                                desktopLocked = desktopLocked,
                                                lockedNotice = gridLockedNotice,
                                                onShowMessage = onShowMessage,
                                            ) {
                                                onRemoveChildFromFolder(child.id)
                                            }
                                            true
                                        },
                                    ),
                                    onClick = {
                                        val tileBounds = tileCoordsRef.value
                                            ?.takeIf { it.isAttached }
                                            ?.boundsInWindow()
                                        if (onAppClickWithBounds != null && tileBounds != null && tileBounds.width > 0f && tileBounds.height > 0f) {
                                            onAppClickWithBounds(
                                                child.component,
                                                AndroidRect(
                                                    tileBounds.left.toInt(),
                                                    tileBounds.top.toInt(),
                                                    tileBounds.right.toInt(),
                                                    tileBounds.bottom.toInt(),
                                                ),
                                            )
                                        } else {
                                            onAppClick(child.component)
                                        }
                                    },
                                    onLongClick = { selectedChildForAction = child },
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        tileCoordsRef.value = coords
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (showAddAppsDialog && onAddAppsToFolder != null) {
                AddAppsToFolderDialog(
                    catalogByKey = catalogByKey,
                    existingChildren = activeFolder.children,
                    customAppLabels = customAppLabels,
                    iconShape = iconShape,
                    monochromeIcons = monochromeIcons,
                    iconVisualStyle = iconVisualStyle,
                    iconPackPackage = iconPackPackage,
                    iconLoader = iconLoader,
                    iconOverrides = iconOverrides,
                    onDismiss = { showAddAppsDialog = false },
                    onConfirm = { selectedComponents ->
                        showAddAppsDialog = false
                        if (selectedComponents.isNotEmpty()) {
                            runFolderLayoutMutation(
                                desktopLocked = desktopLocked,
                                lockedNotice = gridLockedNotice,
                                onShowMessage = onShowMessage,
                            ) {
                                onAddAppsToFolder(activeFolder.id, selectedComponents)
                            }
                        }
                    },
                )
            }

            val actionTarget = selectedChildForAction
            if (actionTarget != null) {
                val entry = catalogByKey[actionTarget.component]
                val originalLabel = entry?.label ?: actionTarget.component.packageName
                val label = resolveFolderChildLabel(actionTarget.component, entry, customAppLabels)
                val isLocked = entry?.isLocked == true
                val isSystemApp = entry?.isSystemApp == true
                AlertDialog(
                    onDismissRequest = { selectedChildForAction = null },
                    title = {
                        Text(
                            text = stringResource(R.string.folder_child_options_title, label),
                            style = AuroraTypography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    text = {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            if (childShortcuts.isNotEmpty() && onLaunchShortcut != null) {
                                childShortcuts.forEach { shortcut ->
                                    val shortcutLabel = shortcut.shortLabel.ifBlank { shortcut.longLabel }
                                    FolderActionSheetRow(
                                        label = shortcutLabel,
                                        textColor = palette.accent,
                                        onClick = {
                                            selectedChildForAction = null
                                            onLaunchShortcut(LaunchTarget.Dynamic(shortcut))
                                            dismissWithFocusClear()
                                        },
                                    )
                                }
                                HorizontalDivider(
                                    color = palette.outline.copy(alpha = 0.25f),
                                    modifier = Modifier.padding(vertical = AuroraSpacing.xs),
                                )
                            }

                            FolderActionSheetRow(
                                label = stringResource(R.string.folder_remove_item),
                                onClick = {
                                    val targetId = actionTarget.id
                                    selectedChildForAction = null
                                    runFolderLayoutMutation(
                                        desktopLocked = desktopLocked,
                                        lockedNotice = gridLockedNotice,
                                        onShowMessage = onShowMessage,
                                    ) {
                                        onRemoveChildFromFolder(targetId)
                                    }
                                },
                            )

                            if (onOpenAppInfo != null) {
                                FolderActionSheetRow(
                                    label = stringResource(R.string.quick_action_app_info),
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        onOpenAppInfo(targetKey)
                                        dismissWithFocusClear()
                                    },
                                )
                            }

                            if (onToggleAppLocked != null) {
                                FolderActionSheetRow(
                                    label = if (isLocked) {
                                        stringResource(R.string.quick_action_unlock_app)
                                    } else {
                                        stringResource(R.string.quick_action_lock_app)
                                    },
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        if (isLocked) {
                                            if (onAuthenticateBiometric != null && isBiometricAvailable) {
                                                scope.launch {
                                                    val ok = onAuthenticateBiometric(unlockSettingsTitle, unlockSettingsSubtitle)
                                                    if (ok) {
                                                        onToggleAppLocked(targetKey, false)
                                                    }
                                                }
                                            } else {
                                                onToggleAppLocked(targetKey, false)
                                            }
                                        } else if (!canLockFolderAppWithBiometric(currentlyLocked = false, isBiometricAvailable = isBiometricAvailable)) {
                                            onShowMessage?.invoke(biometricUnavailableLockNotice)
                                        } else {
                                            onToggleAppLocked(targetKey, true)
                                        }
                                    },
                                )
                            }

                            if (onToggleAppHidden != null) {
                                FolderActionSheetRow(
                                    label = stringResource(R.string.quick_action_hide_app),
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        onToggleAppHidden(targetKey, true)
                                    },
                                )
                            }

                            if (onShareApp != null) {
                                FolderActionSheetRow(
                                    label = stringResource(R.string.quick_action_share_app),
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        onShareApp(targetKey, label)
                                    },
                                )
                            }

                            if (onRenameApp != null) {
                                FolderActionSheetRow(
                                    label = stringResource(R.string.quick_action_rename_app),
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        renameTarget = targetKey to originalLabel
                                    },
                                )
                            }

                            if (onSetIconOverride != null) {
                                FolderActionSheetRow(
                                    label = stringResource(R.string.quick_action_change_icon),
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        iconOverrideTarget = targetKey to label
                                    },
                                )
                            }

                            if (onUninstallApp != null && !isSystemApp) {
                                FolderActionSheetRow(
                                    label = stringResource(R.string.quick_action_uninstall),
                                    textColor = palette.error,
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        uninstallConfirmTarget = targetKey to label
                                    },
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { selectedChildForAction = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }

            val currentRenameTarget = renameTarget
            if (currentRenameTarget != null && onRenameApp != null) {
                val (targetKey, originalLabel) = currentRenameTarget
                RenameAppDialog(
                    originalLabel = originalLabel,
                    currentCustomLabel = customAppLabels[targetKey.asCompactKey()],
                    onDismiss = { renameTarget = null },
                    onSave = { newLabel ->
                        renameTarget = null
                        onRenameApp(targetKey, newLabel)
                        onShowMessage?.invoke(renameUpdatedNotice)
                    },
                    onReset = {
                        renameTarget = null
                        onRenameApp(targetKey, null)
                        onShowMessage?.invoke(renameResetNotice)
                    },
                )
            }

            val overrideTarget = iconOverrideTarget
            if (overrideTarget != null && onSetIconOverride != null) {
                val (targetKey, targetLabel) = overrideTarget
                IconOverridePickerDialog(
                    appLabel = targetLabel,
                    activeIconPackPackage = iconPackPackage,
                    hasOverride = iconOverrides.containsKey(targetKey),
                    onDismiss = { iconOverrideTarget = null },
                    onPickPhoto = {
                        pendingPhotoPickTarget = targetKey
                        iconOverrideTarget = null
                        runCatching {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        }
                    },
                    onLoadPackDrawables = { pack ->
                        iconPackGateway?.listDrawablesInPack(pack).orEmpty()
                    },
                    onLoadPackDrawablePreview = { pack, drawableName ->
                        iconLoader.loadPackDrawablePreview(pack, drawableName)
                    },
                    onSelectPackDrawable = { pack, drawableName ->
                        val oldOverride = iconOverrides[targetKey]
                        iconOverrideTarget = null
                        onSetIconOverride(
                            IconOverrideSpec(
                                component = targetKey,
                                iconPackPackage = pack,
                                drawableName = drawableName,
                            ),
                        )
                        val oldPath = oldOverride?.customImagePath
                        if (!oldPath.isNullOrBlank()) {
                            iconLoader.deleteCustomIconOverrideFile(oldPath)
                        }
                        iconLoader.evict(targetKey, iconPackPackage, oldOverride)
                        onShowMessage?.invoke(iconUpdatedNotice)
                    },
                    onResetDefault = {
                        val oldOverride = iconOverrides[targetKey]
                        iconOverrideTarget = null
                        onClearIconOverride?.invoke(targetKey)
                        iconLoader.deleteCustomIconOverrideFile(oldOverride?.customImagePath)
                        iconLoader.evict(targetKey, iconPackPackage, oldOverride)
                        onShowMessage?.invoke(iconResetNotice)
                    },
                    onOpenIconSettings = onOpenIconSettings?.let { openSettings ->
                        {
                            iconOverrideTarget = null
                            dismissWithFocusClear()
                            openSettings()
                        }
                    },
                )
            }

            // Filter obscured touches on destructive confirmation.
            val hostView = LocalView.current
            val confirmingUninstall = uninstallConfirmTarget
            DisposableEffect(confirmingUninstall != null) {
                val prev = hostView.filterTouchesWhenObscured
                if (confirmingUninstall != null) hostView.filterTouchesWhenObscured = true
                onDispose { hostView.filterTouchesWhenObscured = prev }
            }
            if (confirmingUninstall != null && onUninstallApp != null) {
                val (targetKey, targetLabel) = confirmingUninstall
                AlertDialog(
                    onDismissRequest = { uninstallConfirmTarget = null },
                    title = {
                        val dialogView = LocalView.current
                        DisposableEffect(dialogView) {
                            val prev = dialogView.filterTouchesWhenObscured
                            dialogView.filterTouchesWhenObscured = true
                            onDispose { dialogView.filterTouchesWhenObscured = prev }
                        }
                        Text(
                            text = stringResource(R.string.quick_action_uninstall_confirm_title, targetLabel),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    text = {
                        Text(stringResource(R.string.quick_action_uninstall_confirm_body))
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                uninstallConfirmTarget = null
                                onUninstallApp(targetKey)
                                dismissWithFocusClear()
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.quick_action_uninstall),
                                color = palette.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { uninstallConfirmTarget = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AddAppsToFolderDialog(
    catalogByKey: Map<ComponentKey, AppEntry>,
    existingChildren: List<WorkspaceItem.App>,
    customAppLabels: Map<String, String>,
    iconShape: IconShapeOption,
    monochromeIcons: Boolean,
    iconVisualStyle: IconVisualStyle?,
    iconPackPackage: String?,
    iconLoader: IconCacheAndLoader,
    iconOverrides: Map<ComponentKey, IconOverrideSpec>,
    onDismiss: () -> Unit,
    onConfirm: (List<ComponentKey>) -> Unit,
) {
    val palette = AuroraTheme.palette
    val configuration = LocalConfiguration.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    // Synchronous TextFieldValue prevents IME composition glitches during async filtering.
    var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var selectedKeys by remember { mutableStateOf(emptySet<ComponentKey>()) }

    val allEligibleApps = remember(catalogByKey, existingChildren, customAppLabels) {
        filterEligibleAppsForFolder(
            catalogByKey = catalogByKey,
            existingChildren = existingChildren,
            customAppLabels = customAppLabels,
        )
    }
    val filteredApps = remember(catalogByKey, existingChildren, customAppLabels, searchQuery.text) {
        filterEligibleAppsForFolder(
            catalogByKey = catalogByKey,
            existingChildren = existingChildren,
            customAppLabels = customAppLabels,
            query = searchQuery.text,
        )
    }
    val maxListHeight = (configuration.screenHeightDp * 0.42f).coerceIn(140f, 340f).dp

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = AuroraSpacing.md)
            .widthIn(max = 460.dp)
            .fillMaxWidth(),
        title = {
            Text(
                text = stringResource(R.string.folder_add_apps_title),
                style = AuroraTypography.titleLarge,
                color = palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            if (allEligibleApps.isEmpty()) {
                Text(
                    text = stringResource(R.string.folder_add_apps_empty),
                    style = AuroraTypography.bodyMedium,
                    color = palette.onSurfaceSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AuroraSpacing.md),
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AuroraSearchPill(
                        value = searchQuery,
                        onValueChange = { next -> searchQuery = next },
                        placeholder = stringResource(R.string.spotlight_placeholder),
                        compact = true,
                        focusRequester = searchFocusRequester,
                        onSearch = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        },
                        onClear = { searchQuery = TextFieldValue("") },
                        clearContentDescription = stringResource(R.string.action_clear),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (filteredApps.isEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AuroraSpacing.md),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.library_empty_search_title,
                                    searchQuery.text.trim(),
                                ),
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurfaceSecondary,
                            )
                            TextButton(
                                onClick = {
                                    searchQuery = TextFieldValue("")
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_clear_search),
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxListHeight),
                        ) {
                            items(filteredApps, key = { it.key.asCompactKey() }) { app ->
                                val isSelected = app.key in selectedKeys
                                val displayLabel = resolveFolderChildLabel(app.key, app, customAppLabels)
                                val bmp = rememberAppIcon(
                                    iconLoader = iconLoader,
                                    key = app.key,
                                    iconPackPackage = iconPackPackage,
                                    overrideSpec = iconOverrides[app.key],
                                )
                                val rowShape = RoundedCornerShape(AuroraRadii.input)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                        .clip(rowShape)
                                        .background(
                                            if (isSelected) {
                                                palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.10f)
                                            } else {
                                                Color.Transparent
                                            },
                                        )
                                        .auroraFocusRing(rowShape)
                                        .toggleable(
                                            value = isSelected,
                                            role = Role.Checkbox,
                                            onValueChange = { checked ->
                                                selectedKeys = if (checked) {
                                                    selectedKeys + app.key
                                                } else {
                                                    selectedKeys - app.key
                                                }
                                            },
                                        )
                                        .padding(horizontal = AuroraSpacing.xs, vertical = AuroraSpacing.xs),
                                ) {
                                    AppIconTile(
                                        label = displayLabel,
                                        iconBitmap = bmp,
                                        iconSize = 36.dp,
                                        showLabel = false,
                                        iconShape = iconShape,
                                        monochromeEnabled = monochromeIcons,
                                        iconVisualStyle = iconVisualStyle,
                                        isSuspendedOrPaused = app.isSuspended || app.isQuietModePaused,
                                        isLocked = app.isLocked,
                                        profileBadge = app.profileBadge,
                                        useWallpaperScrimForLabel = false,
                                        enabled = false,
                                        onClick = {},
                                    )
                                    Text(
                                        text = displayLabel,
                                        style = AuroraTypography.bodyLarge,
                                        color = palette.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = null,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = palette.accent,
                                            checkmarkColor = palette.onAccent,
                                            uncheckedColor = palette.outline,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ordered = allEligibleApps.map { it.key }.filter { it in selectedKeys }
                    onConfirm(ordered)
                },
                enabled = selectedKeys.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
                shape = RoundedCornerShape(AuroraRadii.input),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
            ) {
                Text(
                    text = stringResource(R.string.folder_add_apps_confirm, selectedKeys.size),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = palette.onSurface,
                )
            }
        },
    )
}

@Composable
private fun FolderActionSheetRow(
    label: String,
    onClick: () -> Unit,
    textColor: Color = AuroraTheme.palette.onSurface,
) {
    val rowShape = RoundedCornerShape(AuroraRadii.input)
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(rowShape)
            .auroraFocusRing(rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = AuroraSpacing.sm),
    ) {
        Text(
            text = label,
            style = AuroraTypography.bodyLarge,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
