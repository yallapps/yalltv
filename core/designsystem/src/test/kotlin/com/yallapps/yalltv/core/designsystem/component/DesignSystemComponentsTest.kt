package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.yallapps.yalltv.core.designsystem.component.mobile.YallButton
import com.yallapps.yalltv.core.designsystem.component.tv.TvButton
import com.yallapps.yalltv.core.designsystem.component.tv.TvToggleRow
import com.yallapps.yalltv.core.designsystem.theme.YallMobileTheme
import com.yallapps.yalltv.core.designsystem.theme.YallTvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class DesignSystemComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun emptyStateShowsTitleMessageAndAction() {
        var clicked = false
        compose.setContent {
            YallMobileTheme {
                EmptyState(
                    title = "Nothing here yet",
                    message = "Synthetic message",
                    action = { YallButton(text = "Do it", onClick = { clicked = true }) },
                )
            }
        }
        compose.onNodeWithText("Nothing here yet").assertIsDisplayed()
        compose.onNodeWithText("Synthetic message").assertIsDisplayed()
        compose.onNodeWithText("Do it").performClick()
        assertTrue(clicked)
    }

    @Test
    fun logoExposesAccessibleName() {
        compose.setContent { YallMobileTheme { YallLogo() } }
        compose.onNodeWithContentDescription("YallTV").assertIsDisplayed()
    }

    /** TV components are driven by the remote: focus, then DPAD_CENTER. */
    @Test
    fun tvToggleRowFlipsValueWithDpadCenter() {
        val changes = mutableListOf<Boolean>()
        compose.setContent {
            YallTvTheme {
                TvToggleRow(title = "Reduce motion", checked = false, onCheckedChange = { changes += it })
            }
        }
        compose.onNodeWithText("Reduce motion").requestFocus().performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(listOf(true), changes)
    }

    @Test
    fun tvButtonIsActivatedWithDpadCenter() {
        var clicks = 0
        compose.setContent { YallTvTheme { TvButton(text = "Play", onClick = { clicks++ }) } }
        compose.onNodeWithText("Play").requestFocus().performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(1, clicks)
    }

    @Test
    fun loadingIndicatorUsesLabelForAccessibility() {
        compose.setContent { YallMobileTheme(reduceMotion = true) { LoadingIndicator(label = "Importing") } }
        compose.onNodeWithContentDescription("Importing").assertIsDisplayed()
    }
}
