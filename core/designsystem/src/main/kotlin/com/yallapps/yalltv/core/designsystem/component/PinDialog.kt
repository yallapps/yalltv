package com.yallapps.yalltv.core.designsystem.component

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yallapps.yalltv.core.designsystem.R
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

private const val PIN_LENGTH = 4

/**
 * Numeric PIN entry usable with a remote (D-pad keypad and number keys) and by touch.
 * The PIN is submitted as soon as 4 digits are entered; [error] is shown under the dots.
 */
@Composable
fun PinDialog(
    title: String,
    isTv: Boolean,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    message: String? = null,
    error: String? = null,
) {
    var digits by remember { mutableStateOf("") }
    fun press(digit: Char) {
        if (digits.length >= PIN_LENGTH) return
        digits += digit
        if (digits.length == PIN_LENGTH) {
            val pin = digits
            digits = "" // ready for another attempt if this one is refused
            onSubmit(pin)
        }
    }
    fun erase() {
        digits = digits.dropLast(1)
    }
    val firstKey = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .background(YallTheme.colors.surfaceElevated, YallShapes.large)
                .padding(YallSpacing.xl)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (val code = event.key.nativeKeyCode) {
                        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> { press('0' + (code - KeyEvent.KEYCODE_0)); true }
                        KeyEvent.KEYCODE_DEL -> { erase(); true }
                        else -> false
                    }
                }
                .testTag("pin_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary, textAlign = TextAlign.Center)
            message?.let {
                Spacer(Modifier.height(YallSpacing.xs))
                Text(it, style = YallTheme.typography.body, color = YallTheme.colors.textSecondary, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(YallSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.md)) {
                repeat(PIN_LENGTH) { index ->
                    val filled = index < digits.length
                    Box(
                        Modifier
                            .size(16.dp)
                            .then(
                                if (filled) Modifier.background(YallTheme.colors.accent, CircleShape)
                                else Modifier.border(2.dp, YallTheme.colors.textTertiary, CircleShape),
                            ),
                    )
                }
            }
            Spacer(Modifier.height(YallSpacing.sm))
            Text(
                error.orEmpty(),
                style = YallTheme.typography.caption,
                color = YallTheme.colors.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("pin_error"),
            )
            Spacer(Modifier.height(YallSpacing.sm))
            val rows = listOf("123", "456", "789")
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    row.forEach { digit ->
                        PinKey(digit.toString(), isTv, { press(digit) }, if (digit == '1') Modifier.focusRequester(firstKey) else Modifier)
                    }
                }
                Spacer(Modifier.height(YallSpacing.sm))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                PinKey(stringResource(R.string.yall_pin_cancel), isTv, onDismiss)
                PinKey("0", isTv, { press('0') })
                PinKey("⌫", isTv, ::erase, contentDescription = stringResource(R.string.yall_pin_erase))
            }
        }
    }
    LaunchedEffect(Unit) { if (isTv) runCatching { firstKey.requestFocus() } }
}

@Composable
private fun PinKey(label: String, isTv: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val content: @Composable () -> Unit = {
        Box(Modifier.size(width = 88.dp, height = 56.dp), contentAlignment = Alignment.Center) {
            Text(label, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
        }
    }
    val tagged = modifier.testTag("pin_key_${contentDescription ?: label}")
    if (isTv) {
        TvFocusCard(onClick = onClick, shape = YallShapes.medium, modifier = tagged) { content() }
    } else {
        Box(
            tagged
                .width(88.dp)
                .background(YallTheme.colors.surfaceHighlight, YallShapes.medium)
                .clickable(onClick = onClick),
        ) { content() }
    }
}

/** Standard "enter the parental PIN" dialog; [wrongAttemptsLeft] / [lockedOut] describe the last refusal. */
@Composable
fun ParentalPinDialog(isTv: Boolean, onSubmit: (String) -> Unit, onDismiss: () -> Unit, wrongAttemptsLeft: Int? = null, lockedOut: Boolean = false) {
    PinDialog(
        title = stringResource(R.string.yall_pin_title),
        message = stringResource(R.string.yall_pin_message),
        error = when {
            lockedOut -> stringResource(R.string.yall_pin_locked_out)
            wrongAttemptsLeft != null -> stringResource(R.string.yall_pin_wrong, wrongAttemptsLeft)
            else -> null
        },
        isTv = isTv,
        onSubmit = onSubmit,
        onDismiss = onDismiss,
    )
}
