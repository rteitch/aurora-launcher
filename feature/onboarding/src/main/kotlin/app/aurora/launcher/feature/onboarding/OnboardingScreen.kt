package app.aurora.launcher.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.core.designsystem.AuroraIsometricLogo
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.LiveHomePreviewCard
import app.aurora.launcher.core.designsystem.ProceduralWallpaperCanvas
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.homeLayoutLabelRes
import app.aurora.launcher.core.designsystem.wallpaperStyleLabelRes
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.model.WallpaperStyle

internal val ONBOARDING_FEATURED_WALLPAPERS: List<WallpaperStyle> = listOf(
    WallpaperStyle.BOREALIS_TWILIGHT,
    WallpaperStyle.SOLAR_FLARE,
    WallpaperStyle.AURA_FLOW,
    WallpaperStyle.MIDNIGHT_AURORA,
    WallpaperStyle.IVORY_MIST,
    WallpaperStyle.GLACIER_MORNING,
)

internal data class OnboardingLayoutMetrics(
    val isCompactLandscape: Boolean,
    val isTablet: Boolean,
    val maxContentWidthDp: Int,
    val useHorizontalActionBar: Boolean,
    val useCompactLivePreview: Boolean,
    val horizontalPaddingDp: Int,
    val topPaddingDp: Int,
    val sectionSpacingDp: Int,
    val wallpaperCardWidthDp: Int,
    val wallpaperCardHeightDp: Int,
)

internal fun computeOnboardingLayoutMetrics(
    screenWidthDp: Int,
    screenHeightDp: Int,
): OnboardingLayoutMetrics {
    val isCompactLandscape = ViewportClassifier.isLandscapeCompactHeight(screenWidthDp, screenHeightDp)
    val isTablet = !isCompactLandscape && screenWidthDp >= 840
    return OnboardingLayoutMetrics(
        isCompactLandscape = isCompactLandscape,
        isTablet = isTablet,
        maxContentWidthDp = when {
            isTablet -> 760
            isCompactLandscape -> 720
            else -> 560
        },
        useHorizontalActionBar = isCompactLandscape || isTablet,
        useCompactLivePreview = isCompactLandscape,
        horizontalPaddingDp = if (isCompactLandscape) 20 else 24,
        topPaddingDp = if (isCompactLandscape) 10 else 12,
        sectionSpacingDp = if (isCompactLandscape) 10 else 12,
        wallpaperCardWidthDp = when {
            isCompactLandscape -> 88
            isTablet -> 112
            else -> 100
        },
        wallpaperCardHeightDp = when {
            isCompactLandscape -> 104
            isTablet -> 144
            else -> 128
        },
    )
}

internal fun onboardingHomeLayoutLabelRes(style: HomeLayoutStyle): Int = homeLayoutLabelRes(style)

internal fun onboardingHomeLayoutDescRes(style: HomeLayoutStyle): Int = when (style) {
    HomeLayoutStyle.CLASSIC_GRID -> R.string.settings_home_layout_classic_desc
    HomeLayoutStyle.THUMB_REACH -> R.string.settings_home_layout_thumb_reach_desc
    HomeLayoutStyle.FOCUS_LIST -> R.string.settings_home_layout_focus_list_desc
}

internal fun onboardingWallpaperLabelRes(style: WallpaperStyle): Int = wallpaperStyleLabelRes(style)

internal fun resolveOnboardingPreviewSettings(settings: LauncherSettings): LauncherSettings =
    if (settings.showBottomSearchPill) settings else settings.copy(showBottomSearchPill = true)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = AuroraTheme.palette
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val ctaMaxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1
    val layoutMetrics = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        computeOnboardingLayoutMetrics(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDefaultRoleState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.completeOnboarding(onFinished)
    }

    val launchSetDefault: () -> Unit = {
        val intent = viewModel.buildRequestRoleIntent()
        if (intent != null) {
            runCatching { roleLauncher.launch(intent) }
                .onFailure { viewModel.completeOnboarding(onFinished) }
        } else {
            viewModel.completeOnboarding(onFinished)
        }
    }

    val previewSettings = remember(state.settings) {
        resolveOnboardingPreviewSettings(state.settings)
    }

    BackHandler(onBack = { viewModel.completeOnboarding(onFinished) })

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyUp) {
                        viewModel.completeOnboarding(onFinished)
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = layoutMetrics.maxContentWidthDp.dp)
                .fillMaxSize(),
        ) {
            // Keep primary CTAs pinned while options scroll.
            val optionsContent: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs)) {
                    Text(
                        text = stringResource(R.string.settings_home_layout_title),
                        style = AuroraTypography.titleMedium,
                        color = palette.onBackground,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        modifier = Modifier.selectableGroup(),
                    ) {
                        val layouts = listOf(
                            HomeLayoutStyle.CLASSIC_GRID,
                            HomeLayoutStyle.THUMB_REACH,
                            HomeLayoutStyle.FOCUS_LIST,
                        )
                        layouts.forEach { layoutStyle ->
                            SelectableOptionChip(
                                label = stringResource(onboardingHomeLayoutLabelRes(layoutStyle)),
                                selected = state.settings.homeLayoutStyle == layoutStyle,
                                onClick = { viewModel.selectHomeLayoutStyle(layoutStyle) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(onboardingHomeLayoutDescRes(state.settings.homeLayoutStyle)),
                        style = AuroraTypography.bodySmall,
                        color = palette.onSurfaceSecondary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.settings_wallpaper_label),
                        style = AuroraTypography.titleMedium,
                        color = palette.onBackground,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                    ) {
                        items(
                            items = ONBOARDING_FEATURED_WALLPAPERS,
                            key = { it.name },
                        ) { style ->
                            OnboardingWallpaperCard(
                                style = style,
                                label = stringResource(onboardingWallpaperLabelRes(style)),
                                selected = state.settings.wallpaperStyle == style,
                                potatoMode = state.settings.potatoModeEnabled,
                                width = layoutMetrics.wallpaperCardWidthDp.dp,
                                height = layoutMetrics.wallpaperCardHeightDp.dp,
                                onClick = { viewModel.selectWallpaperStyle(style) },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.onboarding_theme_label),
                        style = AuroraTypography.titleMedium,
                        color = palette.onBackground,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier.selectableGroup(),
                    ) {
                        val themes = listOf(
                            ThemeMode.SYSTEM to R.string.settings_theme_system,
                            ThemeMode.LIGHT to R.string.settings_theme_light,
                            ThemeMode.DARK to R.string.settings_theme_dark,
                        )
                        themes.forEach { (mode, labelRes) ->
                            SelectableOptionChip(
                                label = stringResource(labelRes),
                                selected = state.settings.themeMode == mode,
                                onClick = { viewModel.selectTheme(mode) },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.onboarding_grid_label),
                        style = AuroraTypography.titleMedium,
                        color = palette.onBackground,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier.selectableGroup(),
                    ) {
                        val presets = listOf(
                            GridPreset.GRID_4X5 to "4 x 5",
                            GridPreset.GRID_4X6 to "4 x 6",
                            GridPreset.GRID_5X5 to "5 x 5",
                            GridPreset.GRID_5X6 to "5 x 6",
                        )
                        presets.forEach { (preset, label) ->
                            SelectableOptionChip(
                                label = label,
                                selected = state.settings.gridPreset == preset,
                                onClick = { viewModel.selectGridPreset(preset) },
                            )
                        }
                    }
                }
            }

            if (layoutMetrics.isCompactLandscape) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(
                            horizontal = layoutMetrics.horizontalPaddingDp.dp,
                            vertical = layoutMetrics.topPaddingDp.dp,
                        ),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        modifier = Modifier
                            .weight(0.46f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        ) {
                            AuroraIsometricLogo(size = 32.dp)
                            Text(
                                text = stringResource(R.string.aurora_app_name),
                                style = AuroraTypography.titleMedium,
                                color = palette.accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = stringResource(R.string.onboarding_headline),
                            style = AuroraTypography.titleLarge,
                            color = palette.onBackground,
                        )
                        LiveHomePreviewCard(
                            settings = previewSettings,
                            hasValidCustomWallpaper = !previewSettings.customWallpaperPath.isNullOrBlank(),
                            title = stringResource(R.string.settings_preview_title),
                            caption = stringResource(R.string.onboarding_preview_caption),
                            compact = true,
                            showGridAndThemeSummary = true,
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(layoutMetrics.sectionSpacingDp.dp),
                        modifier = Modifier
                            .weight(0.54f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = AuroraSpacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_subtitle),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        optionsContent()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = layoutMetrics.horizontalPaddingDp.dp,
                            end = layoutMetrics.horizontalPaddingDp.dp,
                            top = layoutMetrics.topPaddingDp.dp,
                            bottom = AuroraSpacing.md,
                        ),
                    verticalArrangement = Arrangement.spacedBy(layoutMetrics.sectionSpacingDp.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    ) {
                        AuroraIsometricLogo(size = 44.dp)
                        Text(
                            text = stringResource(R.string.aurora_app_name),
                            style = AuroraTypography.titleMedium,
                            color = palette.accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Text(
                        text = stringResource(R.string.onboarding_headline),
                        style = AuroraTypography.headlineMedium,
                        color = palette.onBackground,
                    )

                    Text(
                        text = stringResource(R.string.onboarding_subtitle),
                        style = AuroraTypography.bodyLarge,
                        color = palette.onSurfaceSecondary,
                    )

                    LiveHomePreviewCard(
                        settings = previewSettings,
                        hasValidCustomWallpaper = !previewSettings.customWallpaperPath.isNullOrBlank(),
                        title = stringResource(R.string.settings_preview_title),
                        caption = stringResource(R.string.onboarding_preview_caption),
                        compact = layoutMetrics.useCompactLivePreview,
                        showGridAndThemeSummary = true,
                    )

                    optionsContent()
                }
            }

            HorizontalDivider(color = palette.outline.copy(alpha = 0.22f))
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .padding(
                        horizontal = layoutMetrics.horizontalPaddingDp.dp,
                        vertical = if (layoutMetrics.isCompactLandscape) AuroraSpacing.sm else AuroraSpacing.md,
                    ),
            ) {
                if (state.isDefaultHome) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = palette.accent,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_default_active),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                        )
                    }
                    Button(
                        onClick = { viewModel.completeOnboarding(onFinished) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent,
                        ),
                        shape = RoundedCornerShape(AuroraRadii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_cta_enter_home),
                            style = AuroraTypography.titleMedium,
                            maxLines = ctaMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else if (layoutMetrics.useHorizontalActionBar) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.completeOnboarding(onFinished) },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_cta_preview),
                                style = AuroraTypography.titleSmall,
                                color = palette.onBackground,
                                maxLines = ctaMaxLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = launchSetDefault,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_cta_set_default),
                                style = AuroraTypography.titleSmall,
                                maxLines = ctaMaxLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = launchSetDefault,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent,
                        ),
                        shape = RoundedCornerShape(AuroraRadii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_cta_set_default),
                            style = AuroraTypography.titleMedium,
                            maxLines = ctaMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.completeOnboarding(onFinished) },
                        shape = RoundedCornerShape(AuroraRadii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_cta_preview),
                            style = AuroraTypography.titleMedium,
                            color = palette.onBackground,
                            maxLines = ctaMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingWallpaperCard(
    style: WallpaperStyle,
    label: String,
    selected: Boolean,
    potatoMode: Boolean,
    width: Dp,
    height: Dp,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val shape = RoundedCornerShape(AuroraRadii.card)
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(shape)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) palette.accent else palette.outline.copy(alpha = 0.85f),
                shape = shape,
            )
            .auroraFocusRing(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        ProceduralWallpaperCanvas(
            style = style,
            customWallpaperPath = null,
            potatoMode = potatoMode,
            thumbnailMode = true,
            modifier = Modifier.fillMaxSize(),
        )

        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .border(1.dp, palette.onAccent.copy(alpha = 0.7f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xC80D131D))
                .padding(horizontal = 6.dp, vertical = 5.dp),
        ) {
            Text(
                text = label,
                style = AuroraTypography.labelSmall,
                color = Color(0xFFF8FAFC),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SelectableOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
) {
    val palette = AuroraTheme.palette
    val shape = RoundedCornerShape(AuroraRadii.input)
    val labelMaxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
        modifier = Modifier
            .defaultMinSize(minWidth = 76.dp, minHeight = AuroraSpacing.minTouchTarget)
            .clip(shape)
            .background(if (selected) palette.accent else palette.surface)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.outline.copy(alpha = 0.85f),
                shape = shape,
            )
            .auroraFocusRing(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = AuroraSpacing.sm),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (selected) palette.onAccent else palette.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = AuroraTypography.bodyMedium,
            color = if (selected) palette.onAccent else palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = labelMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
