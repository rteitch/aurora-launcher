package app.aurora.launcher.feature.folder

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.AppIconTile
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraRemoveBadge
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.GlassSurface
import app.aurora.launcher.core.designsystem.IconOverridePickerDialog
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.RenameAppDialog
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.resolveIconShape
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconShapeOption
import app.aurora.launcher.core.model.ItemId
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
    val isCompactHeight = screenHeightDp < 500
    return FolderModalLayoutMetrics(
        isLandscape = isLandscape,
        isCompactHeight = isCompactHeight,
        columns = if (isLandscape) 5 else 3,
        maxWidthDp = if (isLandscape) 560 else 360,
    )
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
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val shape = remember(iconShape) { resolveIconShape(iconShape) }
    val displayTitle = folder.title.ifBlank { stringResource(R.string.folder_default_name) }
    val folderSummary = stringResource(R.string.a11y_folder_summary, displayTitle, folder.children.size)
    val unreadSuffix = if (badgeCount > 0) stringResource(R.string.a11y_badge_unread, badgeCount) else null
    val fullContentDescription = remember(folderSummary, unreadSuffix) {
        if (unreadSuffix != null) "$folderSummary, $unreadSuffix" else folderSummary
    }
    val monochromeFilter: ColorFilter? = remember(monochromeIcons) {
        if (monochromeIcons) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else {
            null
        }
    }

    val rotationAnim = if (isEditMode && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "folderJiggle")
        transition.animateFloat(
            initialValue = -1.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 140),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "folderDeg",
        )
    } else {
        null
    }

    val folderClickModifier = if (isEditMode) {
        Modifier.focusable()
    } else {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .defaultMinSize(
                minWidth = AuroraSpacing.minTouchTarget,
                minHeight = AuroraSpacing.minTouchTarget,
            )
            .auroraFocusRing(RoundedCornerShape(14.dp))
            .semantics {
                contentDescription = fullContentDescription
                if (accessibilityActions.isNotEmpty()) {
                    customActions = accessibilityActions
                }
            }
            .then(folderClickModifier)
            .padding(2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.graphicsLayer { rotationZ = rotationAnim?.value ?: 0f },
        ) {
            val innerPadding = (iconSize * 0.1f).coerceIn(3.dp, 6.dp)
            val cellGap = if (iconSize < 42.dp) 1.5.dp else 2.dp
            val miniRadius = if (iconSize < 42.dp) 3.dp else 4.dp
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .sizeIn(maxWidth = iconSize, maxHeight = iconSize)
                    .aspectRatio(1f)
                    .clip(shape)
                    .background(palette.surfaceVariant.copy(alpha = 0.92f))
                    .border(1.dp, palette.glassHairline.copy(alpha = 0.45f), shape)
                    .padding(innerPadding),
            ) {
                val previewChildren = remember(folder.children) { folder.children.take(9) }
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
                                        .clip(RoundedCornerShape(miniRadius)),
                                ) {
                                    if (child != null) {
                                        val bmp = rememberAppIcon(
                                            iconLoader = iconLoader,
                                            key = child.component,
                                            iconPackPackage = iconPackPackage,
                                            overrideSpec = iconOverrides[child.component],
                                        )
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                colorFilter = monochromeFilter,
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

            if (isEditMode && onRemoveClick != null) {
                AuroraRemoveBadge(
                    contentDescription = stringResource(R.string.a11y_remove_from_home),
                    onClick = onRemoveClick,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-10).dp, y = (-10).dp),
                )
            } else if (badgeCount > 0) {
                val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFC62828))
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
) {
    val visible = folder != null
    val reduceMotion = AuroraTheme.reduceMotion
    val palette = AuroraTheme.palette

    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn(tween(80)) else fadeIn(tween(150)) + scaleIn(AuroraMotion.folderSpring(), initialScale = 0.9f),
        exit = if (reduceMotion) fadeOut(tween(80)) else fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.92f),
    ) {
        val activeFolder = folder ?: return@AnimatedVisibility
        val fallbackTitle = stringResource(R.string.folder_default_name)
        val visibleChildren = remember(activeFolder.children, catalogByKey) {
            filterVisibleFolderChildren(activeFolder.children, catalogByKey)
        }
        var isEditingTitle by rememberSaveable(activeFolder.id.value) { mutableStateOf(false) }
        var draftTitle by rememberSaveable(activeFolder.id.value, activeFolder.title) {
            mutableStateOf(activeFolder.title.ifBlank { fallbackTitle })
        }
        var selectedChildForAction by remember { mutableStateOf<WorkspaceItem.App?>(null) }
        var childShortcuts by remember { mutableStateOf<List<AppShortcutItem>>(emptyList()) }
        var renameTarget by remember(activeFolder.id.value) { mutableStateOf<Pair<ComponentKey, String>?>(null) }
        var iconOverrideTarget by remember { mutableStateOf<Pair<ComponentKey, String>?>(null) }
        var uninstallConfirmTarget by remember { mutableStateOf<Pair<ComponentKey, String>?>(null) }
        var pendingPhotoPickTarget by remember { mutableStateOf<ComponentKey?>(null) }
        val scope = rememberCoroutineScope()

        val iconUpdatedNotice = stringResource(R.string.icon_override_updated_notice)
        val iconResetNotice = stringResource(R.string.icon_override_reset_notice)
        val renameUpdatedNotice = stringResource(R.string.rename_app_updated_notice)
        val renameResetNotice = stringResource(R.string.rename_app_reset_notice)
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
                runCatching { renameFocusRequester.requestFocus() }
            } else {
                runCatching { modalFocusRequester.requestFocus() }
            }
        }

        BackHandler(enabled = uninstallConfirmTarget != null) {
            uninstallConfirmTarget = null
        }
        BackHandler(enabled = renameTarget != null) {
            renameTarget = null
        }
        BackHandler(enabled = iconOverrideTarget != null) {
            iconOverrideTarget = null
        }
        BackHandler(enabled = selectedChildForAction != null) {
            selectedChildForAction = null
        }
        BackHandler(enabled = isEditingTitle) {
            draftTitle = activeFolder.title.ifBlank { fallbackTitle }
            isEditingTitle = false
        }

        val configuration = LocalConfiguration.current
        val folderLayout = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
            computeFolderModalLayoutMetrics(
                screenWidthDp = configuration.screenWidthDp,
                screenHeightDp = configuration.screenHeightDp,
            )
        }
        val maxGridHeight = (configuration.screenHeightDp * 0.54f).coerceIn(132f, 360f).dp
        val isCompactModal = folderLayout.isCompactHeight
        val modalPadding = if (isCompactModal) AuroraSpacing.md else AuroraSpacing.lg
        val effectiveIconSize = if (isCompactModal) iconSize.coerceAtMost(48.dp) else iconSize

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .imePadding()
                .focusRequester(modalFocusRequester)
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    if ((keyEvent.type == KeyEventType.KeyDown || keyEvent.type == KeyEventType.KeyUp) && keyEvent.key == Key.Escape) {
                        if (keyEvent.type == KeyEventType.KeyUp) {
                            when {
                                uninstallConfirmTarget != null -> uninstallConfirmTarget = null
                                renameTarget != null -> renameTarget = null
                                iconOverrideTarget != null -> iconOverrideTarget = null
                                selectedChildForAction != null -> selectedChildForAction = null
                                isEditingTitle -> {
                                    draftTitle = activeFolder.title.ifBlank { fallbackTitle }
                                    isEditingTitle = false
                                }
                                else -> onDismiss()
                            }
                        }
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(modalPadding),
        ) {
            GlassSurface(
                tier = glassTier,
                cornerRadius = AuroraRadii.folder,
                modifier = Modifier
                    .widthIn(max = folderLayout.maxWidthDp.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = if (glassTier == GlassTier.TIER_C_SOLID) 0.98f else 0.84f))
                        .padding(modalPadding),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactModal) AuroraSpacing.sm else AuroraSpacing.md),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isEditingTitle) {
                            OutlinedTextField(
                                value = draftTitle,
                                onValueChange = { draftTitle = it.take(36) },
                                singleLine = true,
                                label = { Text(stringResource(R.string.folder_rename_label)) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        onRenameFolder(activeFolder.id, draftTitle.trim().ifBlank { fallbackTitle })
                                        isEditingTitle = false
                                    },
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(renameFocusRequester),
                            )
                            IconButton(
                                onClick = {
                                    onRenameFolder(activeFolder.id, draftTitle.trim().ifBlank { fallbackTitle })
                                    isEditingTitle = false
                                },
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
                                onClick = {
                                    draftTitle = activeFolder.title.ifBlank { fallbackTitle }
                                    isEditingTitle = false
                                },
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
                            Column(modifier = Modifier.weight(1f)) {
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
                            IconButton(
                                onClick = { isEditingTitle = true },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.folder_rename_action),
                                    tint = palette.onSurface,
                                )
                            }
                            if (onSortAlphabetically != null && visibleChildren.size > 1) {
                                IconButton(
                                    onClick = { onSortAlphabetically(activeFolder.id) },
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = AuroraSpacing.minTouchTarget,
                                            minHeight = AuroraSpacing.minTouchTarget,
                                        )
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SortByAlpha,
                                        contentDescription = stringResource(R.string.folder_sort_alphabetical),
                                        tint = palette.onSurface,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = palette.onSurface,
                                )
                            }
                        }
                    }

                    val removeLabel = stringResource(R.string.folder_remove_item)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(folderLayout.columns),
                        contentPadding = PaddingValues(vertical = AuroraSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactModal) AuroraSpacing.sm else AuroraSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxGridHeight),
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
                            AppIconTile(
                                label = label,
                                iconBitmap = bmp,
                                iconSize = effectiveIconSize,
                                showLabel = true,
                                iconShape = iconShape,
                                monochromeEnabled = monochromeIcons,
                                isSuspendedOrPaused = entry?.isSuspended == true || entry?.isQuietModePaused == true,
                                isLocked = entry?.isLocked == true,
                                badgeCount = badge,
                                profileBadge = entry?.profileBadge ?: app.aurora.launcher.core.model.ProfileBadge.PERSONAL,
                                useWallpaperScrimForLabel = false,
                                accessibilityActions = listOf(
                                    CustomAccessibilityAction(removeLabel) {
                                        onRemoveChildFromFolder(child.id)
                                        true
                                    },
                                ),
                                onClick = { onAppClick(child.component) },
                                onLongClick = { selectedChildForAction = child },
                            )
                        }
                    }
                }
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
                                            onDismiss()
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
                                    onRemoveChildFromFolder(targetId)
                                },
                            )

                            if (onOpenAppInfo != null) {
                                FolderActionSheetRow(
                                    label = stringResource(R.string.quick_action_app_info),
                                    onClick = {
                                        val targetKey = actionTarget.component
                                        selectedChildForAction = null
                                        onOpenAppInfo(targetKey)
                                        onDismiss()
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
                                        if (isLocked && onAuthenticateBiometric != null) {
                                            scope.launch {
                                                val ok = onAuthenticateBiometric(unlockSettingsTitle, unlockSettingsSubtitle)
                                                if (ok) {
                                                    onToggleAppLocked(targetKey, false)
                                                }
                                            }
                                        } else {
                                            onToggleAppLocked(targetKey, !isLocked)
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
                )
            }

            // Uninstall confirmation protected by filterTouchesWhenObscured (section 11.3)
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
                                onDismiss()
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
