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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val MAX_CUSTOM_APP_LABEL_LENGTH = 40

internal fun sanitizeRenameTextFieldValue(
    previous: TextFieldValue,
    incoming: TextFieldValue,
    maxLength: Int = MAX_CUSTOM_APP_LABEL_LENGTH,
): TextFieldValue {
    val hasLineBreak = incoming.text.indexOf('\n') >= 0 || incoming.text.indexOf('\r') >= 0
    if (!hasLineBreak && incoming.text.length <= maxLength) {
        return incoming
    }

    val sanitized = if (hasLineBreak) {
        buildString(incoming.text.length) {
            for (ch in incoming.text) {
                if (ch != '\n' && ch != '\r') append(ch)
            }
        }
    } else {
        incoming.text
    }

    val rawStart = incoming.selection.start.coerceIn(0, incoming.text.length)
    val rawEnd = incoming.selection.end.coerceIn(0, incoming.text.length)
    var adjustedStart = if (hasLineBreak) {
        var removed = 0
        for (i in 0 until rawStart) {
            val ch = incoming.text[i]
            if (ch == '\n' || ch == '\r') removed++
        }
        (rawStart - removed).coerceIn(0, sanitized.length)
    } else {
        rawStart
    }
    var adjustedEnd = if (hasLineBreak) {
        var removed = 0
        for (i in 0 until rawEnd) {
            val ch = incoming.text[i]
            if (ch == '\n' || ch == '\r') removed++
        }
        (rawEnd - removed).coerceIn(0, sanitized.length)
    } else {
        rawEnd
    }

    if (sanitized.length <= maxLength) {
        return TextFieldValue(
            text = sanitized,
            selection = TextRange(adjustedStart, adjustedEnd),
            composition = null,
        )
    }

    val overflow = sanitized.length - maxLength
    val finalText: String
    if (adjustedStart == adjustedEnd && adjustedStart >= overflow) {
        val cutStart = adjustedStart - overflow
        finalText = sanitized.removeRange(cutStart, adjustedStart)
        adjustedStart = cutStart
        adjustedEnd = cutStart
    } else if (previous.text.length <= maxLength && sanitized.length > previous.text.length && adjustedStart == adjustedEnd) {
        return previous.copy(composition = null)
    } else {
        finalText = sanitized.take(maxLength)
        adjustedStart = adjustedStart.coerceIn(0, finalText.length)
        adjustedEnd = adjustedEnd.coerceIn(0, finalText.length)
    }

    return TextFieldValue(
        text = finalText,
        selection = TextRange(adjustedStart, adjustedEnd),
        composition = null,
    )
}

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
    var draftField by remember(originalLabel, currentCustomLabel) {
        val initial = (currentCustomLabel?.takeIf { it.isNotBlank() } ?: originalLabel)
            .replace("\r", "")
            .replace("\n", "")
            .take(MAX_CUSTOM_APP_LABEL_LENGTH)
        mutableStateOf(
            TextFieldValue(
                text = initial,
                selection = TextRange(initial.length),
            ),
        )
    }
    val draft = draftField.text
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
                    value = draftField,
                    onValueChange = { incoming ->
                        draftField = sanitizeRenameTextFieldValue(
                            previous = draftField,
                            incoming = incoming,
                        )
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
                                onClick = { draftField = TextFieldValue("") },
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
