package app.aurora.launcher.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal fun resolveAuroraSearchPillMinHeightDp(compact: Boolean): Int =
    if (compact) 44 else 48

internal fun resolveAuroraSearchPillFillAlpha(isDark: Boolean): Float =
    if (isDark) 0.78f else 0.92f

internal fun sanitizeSingleLineSearchValue(incoming: TextFieldValue): TextFieldValue {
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

/** Shared frosted search field reused across launcher surfaces and dialogs. */
@Composable
fun AuroraSearchPill(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    focusRequester: FocusRequester? = null,
    onSearch: () -> Unit = {},
    onClear: (() -> Unit)? = null,
    clearContentDescription: String = "",
) {
    val palette = AuroraTheme.palette
    val pillShape = RoundedCornerShape(AuroraRadii.input)
    val minHeight = resolveAuroraSearchPillMinHeightDp(compact).dp
    val fillAlpha = resolveAuroraSearchPillFillAlpha(palette.isDark)
    val textStyle = if (compact) AuroraTypography.bodyMedium else AuroraTypography.bodyLarge
    val defaultClearCd = stringResource(R.string.action_clear)
    val resolvedClearCd = clearContentDescription.ifEmpty { defaultClearCd }
    val keyboardController = LocalSoftwareKeyboardController.current
    val fallbackFocusRequester = remember { FocusRequester() }
    val effectiveFocusRequester = focusRequester ?: fallbackFocusRequester
    var isInputFocused by remember { mutableStateOf(false) }
    val borderColor = if (isInputFocused) {
        palette.accent
    } else {
        palette.outline.copy(alpha = 0.95f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else AuroraSpacing.sm),
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .clip(pillShape)
            .background(palette.surfaceVariant.copy(alpha = fillAlpha))
            .border(
                width = 1.dp,
                color = borderColor,
                shape = pillShape,
            )
            .auroraFocusRing(pillShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                runCatching { effectiveFocusRequester.requestFocus() }
                keyboardController?.show()
            }
            .padding(
                start = if (compact) 12.dp else AuroraSpacing.md,
                end = if (value.text.isNotEmpty()) AuroraSpacing.xs else if (compact) 12.dp else AuroraSpacing.md,
            ),
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(if (compact) 18.dp else 20.dp),
        )
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = if (compact) 8.dp else 10.dp),
        ) {
            if (value.text.isEmpty()) {
                Text(
                    text = placeholder,
                    style = textStyle,
                    color = palette.onSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { incoming ->
                    onValueChange(sanitizeSingleLineSearchValue(incoming))
                },
                singleLine = true,
                textStyle = textStyle.copy(color = palette.onSurface),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { onSearch() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(effectiveFocusRequester)
                    .onFocusChanged { focusState ->
                        isInputFocused = focusState.hasFocus || focusState.isFocused
                    },
            )
        }
        if (value.text.isNotEmpty()) {
            IconButton(
                onClick = {
                    if (onClear != null) {
                        onClear()
                    } else {
                        onValueChange(TextFieldValue(""))
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .auroraFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Clear,
                    contentDescription = resolvedClearCd,
                    tint = palette.onSurfaceSecondary,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }
        }
    }
}
