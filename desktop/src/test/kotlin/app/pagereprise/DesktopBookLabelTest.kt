package app.pagereprise

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class DesktopBookLabelTest {
    @get:Rule val ui = createComposeRule()

    @Test fun narrowColumnsKeepWholeLabelsEvenWithEnlargedSystemText() {
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.8f)) {
                androidx.compose.foundation.layout.Row {
                    for (label in listOf("普通本", "重点本", "待核对", "总题数")) {
                        Box(Modifier.width(43.dp)) {
                            BookLabel(label, MaterialTheme.typography.labelLarge, 43.dp)
                        }
                    }
                }
            }
        }
        for (label in listOf("普通本", "重点本", "待核对", "总题数")) {
            val layouts = mutableListOf<TextLayoutResult>()
            ui.onNodeWithText(label).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val result = layouts.single()
            assertEquals(1, result.lineCount)
            assertEquals(label.length, result.getLineEnd(0, visibleEnd = true))
            assertFalse(result.isLineEllipsized(0))
            // Compare the actual text advance with the column, not the rounded glyph box.
            assertTrue(result.multiParagraph.maxIntrinsicWidth <= result.layoutInput.constraints.maxWidth)
            assertTrue(result.getLineRight(0) - result.getLineLeft(0) <= 43f)
        }
    }
}
