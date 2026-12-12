package app.aurora.launcher.core.designsystem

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Shared per-app icon override dialog supporting gallery photo import, active icon pack browsing,
 * and resetting back to the default icon.
 */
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
) {
    val palette = AuroraTheme.palette
    val inputShape = RoundedCornerShape(AuroraRadii.input)
    var searchField by remember(activeIconPackPackage) { mutableStateOf(TextFieldValue("")) }
    val searchQuery = searchField.text

    AlertDialog(
        onDismissRequest = onDismiss,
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

                    OutlinedTextField(
                        value = searchField,
                        onValueChange = { incoming ->
                            searchField = stripLineBreaksPreservingSelection(incoming)
                        },
                        singleLine = true,
                        shape = inputShape,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.icon_override_search_hint),
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurfaceSecondary,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = palette.onSurfaceSecondary,
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { searchField = TextFieldValue("") },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Clear,
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = palette.onSurfaceSecondary,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .auroraFocusRing(inputShape),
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(inputShape)
                            .background(palette.surfaceVariant)
                            .padding(AuroraSpacing.md),
                    ) {
                        Text(
                            text = stringResource(R.string.icon_override_no_pack_hint),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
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

private fun stripLineBreaksPreservingSelection(incoming: TextFieldValue): TextFieldValue {
    val text = incoming.text
    if (text.indexOf('\n') < 0 && text.indexOf('\r') < 0) return incoming
    val sanitized = buildString(text.length) {
        for (ch in text) {
            if (ch != '\n' && ch != '\r') append(ch)
        }
    }
    val rawStart = incoming.selection.start.coerceIn(0, text.length)
    val rawEnd = incoming.selection.end.coerceIn(0, text.length)
    var removedBeforeStart = 0
    for (i in 0 until rawStart) {
        if (text[i] == '\n' || text[i] == '\r') removedBeforeStart++
    }
    var removedBeforeEnd = 0
    for (i in 0 until rawEnd) {
        if (text[i] == '\n' || text[i] == '\r') removedBeforeEnd++
    }
    return TextFieldValue(
        text = sanitized,
        selection = TextRange(
            (rawStart - removedBeforeStart).coerceIn(0, sanitized.length),
            (rawEnd - removedBeforeEnd).coerceIn(0, sanitized.length),
        ),
        composition = null,
    )
}
