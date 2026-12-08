package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class ReadmeScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Composable
  private fun DashboardTestHost() {
    MyApplicationTheme(darkTheme = true, dynamicColor = false) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
          TopAppBar(
            title = {
              Column {
                Text(
                  text = "VV Pixel",
                  style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold
                  ),
                  color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                  text = "Pixel Companion Utility",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background
            )
          )
        }
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentAlignment = Alignment.TopCenter
        ) {
          DashboardScreen(
            modifier = Modifier.widthIn(max = 640.dp),
            sensorX = 2.4f,
            sensorY = 0.3f,
            sensorZ = 9.8f
          )
        }
      }
    }
  }

  @Test
  fun capture_app_dashboard() {
    composeTestRule.setContent { DashboardTestHost() }
    composeTestRule.waitForIdle()
    composeTestRule.onRoot().captureRoboImage(filePath = "../docs/screenshots/app_dashboard.png")
  }

  @Test
  fun capture_app_dashboard_qs() {
    composeTestRule.setContent { DashboardTestHost() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("core_permissions_card").performScrollTo()
    composeTestRule.waitForIdle()
    composeTestRule.onRoot().captureRoboImage(filePath = "../docs/screenshots/app_dashboard_qs.png")
  }

  @Test
  fun capture_volume_overlay() {
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = true, dynamicColor = false) {
        VolumeBarOverlayScreen(
          currentVolume = 10,
          maxVolume = 15,
          isMuted = false,
          onVolumeChange = {},
          onMuteToggle = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "../docs/screenshots/app_volume_overlay.png")
  }

  @Test
  fun capture_ringer_dialog() {
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = true, dynamicColor = false) {
        RingerModeDialogScreen(onDismiss = {})
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "../docs/screenshots/app_ringer_dialog.png")
  }
}
