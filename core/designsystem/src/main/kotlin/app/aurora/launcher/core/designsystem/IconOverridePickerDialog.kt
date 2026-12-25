package app.aurora.launcher.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal fun shouldShowOpenIconSettingsAction(
    activeIconPackPackage: String?,
    hasOpenIconSettingsCallback: Boolean,
): Boolean = activeIconPackPackage.isNullOrBlank() && hasOpenIconSettingsCallback

/** Per-app icon override dialog supporting photo import, active icon pack browsing, and reset. */
@Composable
fun IconOverridePickerDialog(
    appLabel: String,
    activeIconPackPackage: String?,
    hasOverride: Boolean,
    onDismiss: () -> Unit,
    onPickPhoto: () -> Unit,
    onLoadPackDrawables: suspend (String) -> List<String>,
    onLoadPackDrawablePreview: suspend (String, String) -> ImageBitmap?,
    onSelectPackDrawable: (packPackage: String, drawableName: String) -> Unit,
    onResetDefault: () -> Unit,
    onOpenIconSettings: (() -> Unit)? = null,
) {
    val palette = AuroraTheme.palette
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputShape = RoundedCornerShape(AuroraRadii.input)
    var searchField by remember(activeIconPackPackage) { mutableStateOf(TextFieldValue("")) }
    val searchQuery = searchField.text

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(AuroraRadii.card),
        containerColor = palette.surface,
        titleContentColor = palette.onSurface,
        textContentColor = palette.onSurface,
        title = {
            Text(
                text = stringResource(R.string.icon_override_dialog_title, appLabel),
                style = AuroraTypography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onPickPhoto,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    shape = inputShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                        .auroraFocusRing(inputShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(AuroraSpacing.sm))
                    Text(
                        text = stringResource(R.string.icon_override_pick_photo),
                        style = AuroraTypography.labelLarge,
                    )
                }

                val packPackage = activeIconPackPackage?.takeIf { it.isNotBlank() }
                if (packPackage != null) {
                    val drawables by produceState<List<String>?>(
                        initialValue = null,
                        key1 = packPackage,
                    ) {
                        value = onLoadPackDrawables(packPackage)
                    }

                    Text(
                        text = stringResource(R.string.icon_override_pick_from_pack),
                        style = AuroraTypography.labelLarge,
                        color = palette.onSurface,
                        modifier = Modifier.padding(top = AuroraSpacing.xs),
                    )

                    AuroraSearchPill(
                        value = searchField,
                        onValueChange = { incoming ->
                            searchField = incoming
                        },
                        placeholder = stringResource(R.string.icon_override_search_hint),
                        compact = true,
                        onSearch = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val loaded = drawables
                    when {
                        loaded == null -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 96.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        else -> {
                            val trimmed = searchQuery.trim()
                            val filtered = remember(loaded, trimmed) {
                                if (trimmed.isEmpty()) {
                                    loaded
                                } else {
                                    loaded.filter { it.contains(trimmed, ignoreCase = true) }
                                }
                            }
                            if (filtered.isEmpty()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(inputShape)
                                        .background(palette.surfaceVariant)
                                        .padding(AuroraSpacing.md),
                                ) {
                                    Text(
                                        text = stringResource(R.string.library_empty_title),
                                        style = AuroraTypography.bodyMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(4),
                                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                    contentPadding = PaddingValues(vertical = AuroraSpacing.xs),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp),
                                ) {
                                    items(
                                        items = filtered,
                                        key = { it },
                                    ) { drawableName ->
                                        val previewBitmap by produceState<ImageBitmap?>(
                                            initialValue = null,
                                            key1 = packPackage,
                                            key2 = drawableName,
                                        ) {
                                            value = onLoadPackDrawablePreview(packPackage, drawableName)
                                        }
                                        val tileShape = SquircleShape.Default
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(tileShape)
                                                .background(palette.surfaceVariant)
                                                .border(
                                                    width = 1.dp,
                                                    color = palette.outline.copy(alpha = 0.28f),
                                                    shape = tileShape,
                                                )
                                                .auroraFocusRing(tileShape)
                                                .semantics { contentDescription = drawableName }
                                                .clickable(
                                                    role = Role.Button,
                                                    onClickLabel = drawableName,
                                                ) {
                                                    onSelectPackDrawable(packPackage, drawableName)
                                                },
                                        ) {
                                            val bmp = previewBitmap
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    filterQuality = FilterQuality.High,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Text(
                                                    text = drawableName.take(1).uppercase(),
                                                    style = AuroraTypography.labelMedium,
                                                    color = palette.onSurfaceSecondary,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(inputShape)
                            .background(palette.surfaceVariant)
                            .border(
                                width = 1.dp,
                                color = palette.outline.copy(alpha = 0.22f),
                                shape = inputShape,
                            )
                            .padding(AuroraSpacing.md),
                    ) {
                        Text(
                            text = stringResource(R.string.icon_override_no_pack_hint),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        val openIconSettings = onOpenIconSettings
                        if (shouldShowOpenIconSettingsAction(activeIconPackPackage, openIconSettings != null) && openIconSettings != null) {
                            val tonalFill = lerp(
                                palette.surface,
                                palette.accent,
                                if (palette.isDark) 0.20f else 0.12f,
                            )
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    openIconSettings()
                                },
                                shape = inputShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = tonalFill,
                                    contentColor = palette.onSurface,
                                ),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = palette.accent.copy(alpha = if (palette.isDark) 0.34f else 0.26f),
                                ),
                                contentPadding = PaddingValues(
                                    horizontal = AuroraSpacing.md,
                                    vertical = AuroraSpacing.xs,
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .auroraFocusRing(inputShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(AuroraSpacing.sm))
                                Text(
                                    text = stringResource(R.string.icon_override_open_settings),
                                    style = AuroraTypography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (hasOverride) {
                    OutlinedButton(
                        onClick = onResetDefault,
                        shape = inputShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                            .auroraFocusRing(inputShape),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            tint = palette.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(AuroraSpacing.sm))
                        Text(
                            text = stringResource(R.string.icon_override_reset_default),
                            style = AuroraTypography.labelLarge,
                            color = palette.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .auroraFocusRing(inputShape),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = palette.onSurface,
                )
            }
        },
    )
}
