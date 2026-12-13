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
import kotlin.math.abs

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
                val expected = (if (night) nightColors else mintColors).primaryContainer.toArgb()
                val samples = (1..7).map { index -> hero[hero.width / 30, hero.height * index / 8].toArgb() }
                assertTrue("Landscape should use the selected palette", samples.count { tint ->
                    abs(Color.red(tint) - Color.red(expected)) <= 6 && abs(Color.green(tint) - Color.green(expected)) <= 6 &&
                        abs(Color.blue(tint) - Color.blue(expected)) <= 6
                } >= 5)
                assertTrue("The right side should contain the landscape", hero[hero.width * 9 / 10, hero.height / 2].toArgb() !in samples)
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
