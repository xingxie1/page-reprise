package app.pagereprise

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import androidx.core.view.WindowCompat
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AppearanceTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    @Test fun launcherMaskPreservesPagesSpineAndLeaf() {
        val activity = screen.activity
        val icon = activity.packageManager.getApplicationIcon(activity.applicationInfo) as AdaptiveIconDrawable
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            icon.setBounds(0, 0, size, size)
            icon.draw(Canvas(bitmap))
            assertEquals(Color.rgb(232, 255, 246), bitmap.getPixel(30, 52))
            assertEquals(Color.rgb(145, 215, 180), bitmap.getPixel(66, 52))
            assertEquals(Color.rgb(17, 104, 84), bitmap.getPixel(48, 56))
            assertTrue((18..45).any { y -> bitmap.getPixel(59, y) == Color.rgb(246, 228, 184) })
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun settingsSwitchesExposeTheirStateAndReadingSizePersistsInPreferences() {
        val model = screen.activity.model
        val original = model.readingSize
        try {
            screen.runOnIdle { model.resizeReading(17 - original); model.settings() }
            screen.onNodeWithTag("large-reading").performScrollTo().assertIsOff().performClick().assertIsOn()
            screen.runOnIdle { assertEquals(21, model.readingSize); model.home(); model.settings() }
            screen.onNodeWithTag("large-reading").performScrollTo().assertIsOn().performClick().assertIsOff()
            screen.runOnIdle { assertEquals(17, model.readingSize) }
        } finally { screen.runOnIdle { model.resizeReading(original - model.readingSize); model.home() } }
    }

    @Test fun dashboardAndSystemBarsUseTheSelectedPalette() {
        val model = screen.activity.model
        val original = model.darkMode
        try {
            for (night in listOf(false, true)) {
                screen.runOnIdle { model.settings() }
                val toggle = screen.onNodeWithTag("dark-mode").performScrollTo()
                if (model.darkMode != night) toggle.performClick()
                if (night) toggle.assertIsOn() else toggle.assertIsOff()
                screen.runOnIdle { model.home() }
                val hero = screen.onNodeWithTag("open-today").captureToImage().toPixelMap()
                val expected = if (night) Color.rgb(34, 41, 66) else Color.rgb(230, 241, 235)
                assertTrue((16 until hero.height - 16 step 4).count { y -> hero[hero.width / 7, y].toArgb() == expected } > 5)
                screen.runOnIdle {
                    val window = screen.activity.window
                    val bars = WindowCompat.getInsetsController(window, window.decorView)
                    assertEquals(!night, bars.isAppearanceLightStatusBars)
                    assertEquals(!night, bars.isAppearanceLightNavigationBars)
                }
            }
        } finally { screen.runOnIdle { model.changeDarkMode(original); model.home() } }
    }
}
