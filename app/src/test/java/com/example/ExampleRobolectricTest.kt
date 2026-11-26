package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.PlayerProfileEntity
import com.example.poker.ui.screens.LobbyScreen
import com.example.poker.ui.viewmodel.LobbyUiState
import com.example.ui.theme.SafethPokerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches Safeth Poker`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Safeth Poker", appName)
    }

    @Test
    fun `lobby displays bankroll and opens buy-in sheet`() {
        var entered = false
        composeRule.setContent {
            SafethPokerTheme {
                LobbyScreen(
                    uiState = LobbyUiState(
                        profile = PlayerProfileEntity(alias = "Ace", practiceChips = 5_000L),
                        isLoaded = true,
                    ),
                    onClaimFreeRefill = {},
                    onUpdateAlias = {},
                    onOpenWalletScreen = {},
                    onEnterTable = { _, _ -> entered = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bankroll_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_seat_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_buyin_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(entered)
    }
}
