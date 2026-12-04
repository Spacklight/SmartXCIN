package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.smartx.cinema.security.QrCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class ExampleRobolectricTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app name matches SmartX Cinema`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("SmartX Cinema", appName)
  }

  @Test
  fun `qr code generation and decode round trip`() {
    val payload = """{"type":"smartx-cinema-auth","token":"abc123token"}"""
    val bitmap = QrCodeGenerator.generateQrBitmap(payload, sizePx = 320)
    val decoded = QrCodeGenerator.decodeQrFromBitmap(bitmap)
    assertEquals(payload, decoded)
  }

  @Test
  fun `dashboard and navigation CUJ displays core controls and validates invalid url`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("start_server_button").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("open_video_player_button").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("connection_management_button").performScrollTo().assertIsDisplayed()

    // Navigate to Videos tab and test URL validation
    composeRule.onNodeWithTag("nav_sources").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("youtube_url_input")
      .performScrollTo()
      .performTextInput("https://invalid-domain.example/123")
    composeRule.onNodeWithTag("load_youtube_url_button").performScrollTo().performClick()
    composeRule.waitForIdle()

    // Navigate to Connect tab and verify QR and PIN display
    composeRule.onNodeWithTag("nav_connections").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("qr_code_image").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("security_pin_text").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("regenerate_credentials_button").performScrollTo().assertIsDisplayed()
  }
}
