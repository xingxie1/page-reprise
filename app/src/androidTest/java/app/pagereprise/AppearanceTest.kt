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

    @Test fun launcherMaskPreservesThreeBookSpinesAndShelf() {
        val activity = screen.activity
        val icon = activity.packageManager.getApplicationIcon(activity.applicationInfo) as AdaptiveIconDrawable
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            icon.setBounds(0, 0, size, size)
            icon.draw(Canvas(bitmap))
            fun dark(x: Int, y: Int) = bitmap.getPixel(x, y).let { Color.alpha(it) == 255 && Color.green(it) in 65..120 }
            // Three separate spines at mid-height, with mint gaps and a shelf underneath.
            val center = (8 until size - 8).filter { dark(it, 49) }
            assertEquals(3, center.count { it - 1 !in center })
            assertTrue((60..84).any { y -> (18..77).count { x -> dark(x, y) } >= 54 })
            assertTrue((6..30).any { y -> bitmap.getPixel(48, y) == Color.rgb(182, 233, 216) })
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

    @Test fun dashboardUsesMintPaperAndDarkSystemBarIcons() {
        val hero = screen.onNodeWithTag("open-today").captureToImage().toPixelMap()
        val mint = Color.rgb(203, 233, 217)
        val samples = (4 until hero.width - 4 step 4).flatMap { x ->
            (4 until hero.height - 4 step 4).map { y -> hero[x, y].toArgb() }
        }
        assertTrue("Mint background fills most of the hero", samples.count { it == mint } > samples.size / 2)
        screen.runOnIdle {
            val window = screen.activity.window
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            assertTrue(bars.isAppearanceLightStatusBars)
            assertTrue(bars.isAppearanceLightNavigationBars)
        }
    }
}
