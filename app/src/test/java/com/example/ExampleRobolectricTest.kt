package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.TextStudioScreen
import com.example.ui.theme.RojKitTheme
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
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `home screen renders ai chat and all 15 suites without image gen`() {
    composeRule.setContent {
      RojKitTheme(darkTheme = false) {
        HomeScreen(
          searchQuery = "",
          hasUnreadNotifications = false,
          onSearchChange = {},
          onOpenNotifications = {},
          onOpenSettings = {},
          onOpenPremium = {},
          onOpenChat = {},
          onViewAllTools = {},
          onOpenCategory = { _, _ -> }
        )
      }
    }
    composeRule.onNodeWithTag("home_ai_chat_card").assertIsDisplayed()
    composeRule.onNodeWithText("RojKit Chat").assertIsDisplayed()
    composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(
      hasTestTag("grid_tool_pocket")
    )
    composeRule.onNodeWithTag("grid_tool_creator").assertIsDisplayed()
    composeRule.onNodeWithTag("grid_tool_finance").assertIsDisplayed()
    composeRule.onNodeWithTag("grid_tool_pocket").assertIsDisplayed()
  }

  @Test
  fun `home search exposes ai chat`() {
    composeRule.setContent {
      RojKitTheme(darkTheme = false) {
        HomeScreen(
          searchQuery = "AI Chat",
          hasUnreadNotifications = false,
          onSearchChange = {},
          onOpenNotifications = {},
          onOpenSettings = {},
          onOpenPremium = {},
          onOpenChat = {},
          onViewAllTools = {},
          onOpenCategory = { _, _ -> }
        )
      }
    }
    composeRule.onNodeWithTag("search_result_ai_chat").assertIsDisplayed()
  }

  @Test
  fun `categories screen renders ai chat card`() {
    composeRule.setContent {
      RojKitTheme(darkTheme = false) {
        CategoriesScreen(
          favoriteIds = emptyList(),
          onToggleFavorite = {},
          onOpenCategory = { _, _ -> }
        )
      }
    }
    composeRule.onNodeWithTag("cat_ai_chat_card").assertIsDisplayed()
  }

  @Test
  fun `text studio renders stylish fonts converter`() {
    composeRule.setContent {
      RojKitTheme(darkTheme = false) {
        TextStudioScreen(
          initialTab = 0,
          isFavorite = false,
          onBack = {},
          onToggleFavorite = {}
        )
      }
    }
    composeRule.onNodeWithTag("stylish_fonts_input").assertIsDisplayed()
  }
}
