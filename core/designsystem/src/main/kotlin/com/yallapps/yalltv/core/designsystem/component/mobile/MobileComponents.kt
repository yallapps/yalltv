package com.yallapps.yalltv.core.designsystem.component.mobile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

enum class YallButtonStyle { Primary, Secondary, Destructive }

/** Touch button (≥48dp target). */
@Composable
fun YallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: YallButtonStyle = YallButtonStyle.Primary,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val colors = YallTheme.colors
    val content: @Composable () -> Unit = {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(YallSpacing.xs))
        }
        Text(text, style = YallTheme.typography.label)
    }
    val padding = PaddingValues(horizontal = YallSpacing.lg, vertical = YallSpacing.sm)
    when (style) {
        YallButtonStyle.Primary -> Button(
            onClick = onClick,
            modifier = modifier.heightIn(min = 48.dp),
            enabled = enabled,
            shape = YallShapes.pill,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
        ) { content() }

        YallButtonStyle.Secondary, YallButtonStyle.Destructive -> {
            val tint = if (style == YallButtonStyle.Destructive) colors.error else colors.textPrimary
            OutlinedButton(
                onClick = onClick,
                modifier = modifier.heightIn(min = 48.dp),
                enabled = enabled,
                shape = YallShapes.pill,
                contentPadding = padding,
                border = BorderStroke(1.dp, if (style == YallButtonStyle.Destructive) colors.error.copy(alpha = 0.6f) else colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tint),
            ) { content() }
        }
    }
}

/** Elevated content card; clickable only when [onClick] is provided. */
@Composable
fun YallCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(
        containerColor = YallTheme.colors.surfaceElevated,
        contentColor = YallTheme.colors.textPrimary,
    )
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.padding(YallSpacing.md), content = content) }
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = YallShapes.large, colors = colors, content = inner)
    } else {
        Card(modifier = modifier, shape = YallShapes.large, colors = colors, content = inner)
    }
}

@Composable
fun YallTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = YallTheme.colors
    OutlinedTextField(
        keyboardOptions = keyboardOptions,
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier,
        singleLine = singleLine,
        isError = isError,
        visualTransformation = visualTransformation,
        supportingText = supportingText?.let { { Text(it) } },
        shape = YallShapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.outline,
            focusedLabelColor = colors.accent,
            cursorColor = colors.accent,
        ),
    )
}

/** Confirmation dialog for destructive or important actions. A null [dismissLabel] shows the confirm button only. */
@Composable
fun YallConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    val colors = YallTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(title, style = YallTheme.typography.title) },
        text = { Text(message, style = YallTheme.typography.body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = if (destructive) colors.error else colors.accent)
            }
        },
        dismissButton = dismissLabel?.let { label ->
            { TextButton(onClick = onDismiss) { Text(label, color = colors.textSecondary) } }
        },
    )
}
