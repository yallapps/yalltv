package com.yallapps.yalltv

import android.content.Intent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end flows through the real activity, Hilt graph, ViewModels, import pipeline and Room
 * (storage replaced by in-memory test modules, network served by a local MockWebServer).
 */
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = PHONE)
class AppNavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Before
    fun setUp() = hiltRule.inject()

    private fun launch(formFactor: String): ActivityScenario<MainActivity> {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_FORM_FACTOR, formFactor)
        return ActivityScenario.launch(intent)
    }

    @Test
    fun mobileShellNavigatesBetweenSections() {
        launch("mobile").use {
            awaitText(TAGLINE)

            composeRule.onNodeWithTag("mobile_nav_LIVE").performClick()
            awaitText("No channels yet")

            composeRule.onNodeWithTag("mobile_nav_SETTINGS").performClick()
            awaitText("Manage sources")

            composeRule.onNodeWithTag("mobile_nav_HOME").performClick()
            awaitText(TAGLINE)
        }
    }

    @Test
    fun mobileHomeShortcutOpensSeries() {
        launch("mobile").use {
            composeRule.onNodeWithTag("home_shortcut_SERIES").performClick()
            awaitText("No series yet")
        }
    }

    @Test
    fun addM3uSourceThenBrowseFavoriteAndPlay() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody(PLAYLIST))
        server.start()
        try {
            launch("mobile").use {
                // Home shows its loading state first: wait for the call to action.
                composeRule.waitUntil(IMPORT_TIMEOUT_MS) { composeRule.onAllNodes(hasTestTag("home_add_source")).fetchSemanticsNodes().isNotEmpty() }
                composeRule.onNodeWithTag("home_add_source").performClick()
                composeRule.onNodeWithTag("sources_add").performClick()

                composeRule.onNodeWithTag("field_name").performTextInput("Synthetic playlist")
                composeRule.onNodeWithTag("field_url").performTextInput(server.url("/list.m3u").toString())
                composeRule.onNodeWithTag("add_submit").performClick()

                // Back on the sources list, the import report appears once the background import is done.
                composeRule.waitUntil(IMPORT_TIMEOUT_MS) {
                    composeRule.onAllNodesWithText("Imported:", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                awaitText("Imported: 2 channels · 2 categories · 1 duplicate ignored", substring = true)

                composeRule.onNodeWithTag("mobile_nav_LIVE").performClick()
                composeRule.waitUntil(IMPORT_TIMEOUT_MS) { composeRule.onAllNodes(hasText("Synthetic News")).fetchSemanticsNodes().isNotEmpty() }
                awaitText("Synthetic Sport")

                composeRule.onAllNodesWithContentDescription("Add to favorites")[0].performClick()
                composeRule.onNodeWithText("Favorites").performClick()
                composeRule.waitUntil(IMPORT_TIMEOUT_MS) {
                    composeRule.onAllNodesWithContentDescription("Remove from favorites").fetchSemanticsNodes().size == 1
                }

                composeRule.onNodeWithText("Synthetic News").performClick()
                composeRule.onNodeWithTag("player_root").assertIsDisplayed()
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    @Config(qualifiers = TV)
    fun tvShellNavigatesWithTheRemote() {
        launch("tv").use {
            awaitHomeFocus()

            composeRule.onNodeWithTag("tv_nav_MOVIES").requestFocus().performKeyInput { pressKey(Key.DirectionCenter) }
            awaitText("No movies yet")

            composeRule.onNodeWithTag("tv_nav_SETTINGS").requestFocus().performKeyInput { pressKey(Key.DirectionCenter) }
            awaitText("Manage sources")
        }
    }

    @Test
    @Config(qualifiers = TV)
    fun tvHomeAddSourceOpensSources() {
        launch("tv").use {
            composeRule.waitUntil(IMPORT_TIMEOUT_MS) { composeRule.onAllNodesWithText("Add a source").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home_hero_add_source").requestFocus().performKeyInput { pressKey(Key.DirectionCenter) }
            awaitText("No source yet")
        }
    }

    /** TV Home places its initial focus once loaded; act on the remote only after that, or Home takes focus back. */
    private fun awaitHomeFocus() {
        awaitText(TAGLINE)
        composeRule.waitUntil(IMPORT_TIMEOUT_MS) {
            composeRule.onAllNodes(hasTestTag("home_hero_add_source") and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Screens render a loading state first: wait for [text] before asserting it is visible. */
    private fun awaitText(text: String, substring: Boolean = false) {
        composeRule.waitUntil(IMPORT_TIMEOUT_MS) { composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
    }

    @Test
    fun settingsOpenTheSupportPage() {
        launch("mobile").use {
            composeRule.onNodeWithTag("mobile_nav_SETTINGS").performClick()
            awaitText("Manage sources")
            // Settings is a lazy list: bring the row into view before tapping it.
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_support"))
            composeRule.onNodeWithTag("settings_support").performClick()
            awaitText("Free, with no ads and no subscription.")
            // Test builds carry no donation link: the page says so instead of showing an empty list.
            awaitText("Donation links are coming soon", substring = true)
        }
    }

    @Test
    @Config(qualifiers = TV)
    fun tvHomeSupportTileOpensTheSupportPage() {
        launch("tv").use {
            awaitHomeFocus()
            // The tile is last in its row: reach it with the remote, as a user would.
            composeRule.onNodeWithTag("home_shortcut_SOURCES").requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
            composeRule.waitUntil(IMPORT_TIMEOUT_MS) {
                composeRule.onAllNodes(hasTestTag("home_shortcut_SUPPORT") and isFocused()).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("home_shortcut_SUPPORT").performKeyInput { pressKey(Key.DirectionCenter) }
            awaitText("Support YallTV")
            composeRule.onNodeWithTag("support_screen").assertIsDisplayed()
        }
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithContentDescription(label: String) =
        onAllNodes(androidx.compose.ui.test.hasContentDescription(label))

    private companion object {
        const val TAGLINE = "Your content. Your screen. Your experience."
        const val IMPORT_TIMEOUT_MS = 30_000L
        val PLAYLIST = """
            #EXTM3U
            #EXTINF:-1 tvg-id="news.synthetic" group-title="News",Synthetic News
            https://example.invalid/live/news.m3u8
            #EXTINF:-1 group-title="Sports",Synthetic Sport
            https://example.invalid/live/sport.m3u8
            #EXTINF:-1 group-title="News",Synthetic News (copy)
            https://example.invalid/live/news.m3u8
        """.trimIndent()
    }
}

private const val PHONE = "en-w411dp-h914dp-port-xxhdpi"
private const val TV = "en-w960dp-h540dp-land-television-xhdpi"
