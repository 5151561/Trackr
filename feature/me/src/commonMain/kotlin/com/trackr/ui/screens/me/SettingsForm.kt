package com.trackr.ui.screens.me

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrActionBar
import com.trackr.core.designsystem.component.TrackrActionButton
import com.trackr.core.designsystem.component.TrackrSettingsCard
import com.trackr.core.designsystem.component.TrackrSettingsTextField

@Composable
internal fun SettingsActionBar(
    label: String,
    tag: String,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    TrackrActionBar(
        buttons = listOf(
            TrackrActionButton(
                label = label,
                modifier = Modifier.testTag(tag),
                enabled = enabled,
                fillWidth = true,
                leadingIconContent = leadingIcon,
                onClick = onClick,
            ),
        ),
    )
}

@Composable
internal fun SettingsFormGroup(
    modifier: Modifier = Modifier,
    padding: Int = 18,
    gap: Int = 12,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    TrackrSettingsCard(
        modifier = modifier,
        color = color,
        classicPadding = 16.dp,
        bentoPadding = padding.dp,
        gap = gap.dp,
        content = content,
    )
}

@Composable
internal fun SettingsInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    testTag: String? = null,
) {
    TrackrSettingsTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        modifier = modifier,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        isPassword = isPassword,
        keyboardType = keyboardType,
        testTag = testTag,
    )
}
