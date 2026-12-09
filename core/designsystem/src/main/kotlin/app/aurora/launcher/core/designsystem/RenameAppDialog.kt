package app.aurora.launcher.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val MAX_CUSTOM_APP_LABEL_LENGTH = 40

/**
 * Shared dialog for assigning or clearing a custom display label for an installed app.
 */
@Composable
fun RenameAppDialog(
    originalLabel: String,
    currentCustomLabel: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val cardShape = RoundedCornerShape(AuroraRadii.card)
    val inputShape = RoundedCornerShape(AuroraRadii.input)
    val hasCustomLabel = !currentCustomLabel.isNullOrBlank()
    var draft by remember(originalLabel, currentCustomLabel) {
        mutableStateOf(
            (currentCustomLabel?.takeIf { it.isNotBlank() } ?: originalLabel)
                .take(MAX_CUSTOM_APP_LABEL_LENGTH),
        )
    }
    val trimmedDraft = draft.trim()
    val canSave = trimmedDraft.isNotEmpty()
    val unfocusedBorder = if (palette.isDark) palette.onSurfaceSecondary else palette.outline

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = cardShape,
        containerColor = palette.surface,
        titleContentColor = palette.onSurface,
        textContentColor = palette.onSurface,
        title = {
            Text(
                text = stringResource(R.string.rename_app_dialog_title, originalLabel),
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
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { input ->
                        draft = input.replace("\n", "").take(MAX_CUSTOM_APP_LABEL_LENGTH)
                    },
                    singleLine = true,
                    shape = inputShape,
                    label = {
                        Text(
                            text = stringResource(R.string.rename_app_input_label),
                            style = AuroraTypography.bodyMedium,
                        )
                    },
                    supportingText = {
                        Text(
                            text = "${draft.length} / $MAX_CUSTOM_APP_LABEL_LENGTH",
                            style = AuroraTypography.bodySmall,
                            color = palette.onSurfaceSecondary,
                        )
                    },
                    trailingIcon = if (draft.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { draft = "" },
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
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canSave) {
                                onSave(trimmedDraft)
                            }
                        },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.onSurface,
                        unfocusedTextColor = palette.onSurface,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = unfocusedBorder,
                        focusedLabelColor = palette.accent,
                        unfocusedLabelColor = palette.onSurfaceSecondary,
                        cursorColor = palette.accent,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedTrailingIconColor = palette.onSurfaceSecondary,
                        unfocusedTrailingIconColor = palette.onSurfaceSecondary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .auroraFocusRing(inputShape),
                )

                if (hasCustomLabel) {
                    OutlinedButton(
                        onClick = onReset,
                        shape = inputShape,
                        border = BorderStroke(1.dp, palette.error),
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
                            text = stringResource(R.string.rename_app_reset_default),
                            style = AuroraTypography.labelLarge,
                            color = palette.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(trimmedDraft) },
                enabled = canSave,
                shape = inputShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                    disabledContainerColor = palette.surfaceVariant,
                    disabledContentColor = palette.onSurfaceSecondary,
                ),
                modifier = Modifier
                    .defaultMinSize(minWidth = 72.dp, minHeight = 44.dp)
                    .auroraFocusRing(inputShape),
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    style = AuroraTypography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = inputShape,
                modifier = Modifier
                    .defaultMinSize(minWidth = 64.dp, minHeight = 44.dp)
                    .auroraFocusRing(inputShape),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = AuroraTypography.labelLarge,
                    color = palette.onSurface,
                )
            }
        },
    )
}
