package app.pagereprise

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.pagereprise.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ConceptStudyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun longNotesKeepFeedbackVisibleAndTheNextDrawFollowsTheLayout() {
        val model = ui.activity.model
        ui.waitUntil(12000) { model.ready }
        val narrow = ui.activity.resources.configuration.screenWidthDp < 700
        val store = Store(ui.activity)
        val owner = model.owner
        val notes = listOf("指令周期", "总线周期").map { title ->
            val body = (1..30).joinToString("\n\n") { "第 ${it} 段笔记" } + "\n\n末段核对"
            Concepts.create("cs-co", Body(title = title, solution = body))
        }
        try {
            runBlocking { store.merge(owner, notes, false) }
            ui.runOnIdle { model.foreground(); model.selectConceptSubject("cs-co"); model.openConcepts() }
            ui.waitUntil(12000) { model.conceptDraw != null }
            val first = requireNotNull(model.conceptDraw)
            if (narrow) {
                ui.onNodeWithTag("concept-more").performClick()
                ui.onNodeWithText("跳过这条").performClick()
            } else ui.onNodeWithText("跳过").performClick()
            ui.waitUntil(12000) { model.conceptDraw?.id != first.id }
            assertTrue(model.concepts.filter { c -> notes.any { it.id == c.id } }.all { it.lastReview == null })
            val active = requireNotNull(model.conceptDraw)
            ui.onNodeWithText("显示内容").performClick()
            val grade = ui.onNodeWithText("记住")
            val initialBounds = grade.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            ui.waitUntil(12000) { ui.onAllNodesWithText("末段核对").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("末段核对").performScrollTo().assertIsDisplayed()
            assertEquals(initialBounds, grade.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
            if (narrow) ui.onNodeWithTag("concept-more").performClick()
            ui.onNodeWithTag("open-library").performClick()
            ui.onNodeWithText("‹ 返回").performClick()
            ui.waitUntil(12000) { ui.onAllNodesWithText("末段核对").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("末段核对").assertIsDisplayed()
            grade.performClick()
            ui.waitUntil(12000) { !model.busy && model.concepts.first { it.id == active.concept }.remembered == 1 }
            if (narrow) {
                assertNotEquals(active.id, model.conceptDraw?.id)
                ui.onNodeWithText("显示内容").assertIsDisplayed()
                ui.onNodeWithText("记住").assertDoesNotExist()
            } else {
                assertEquals(active.id, model.conceptDraw?.id)
                ui.onNodeWithText("已记住").assertIsDisplayed()
                ui.onNodeWithText("再抽一条").performClick()
            }
            ui.runOnIdle { model.rateConcept(active, false, advance = true) }
            ui.waitUntil(12000) { !model.busy }
            val graded = model.concepts.first { it.id == active.concept }
            assertEquals(1, graded.remembered)
            assertEquals(0, graded.forgotten)
        } finally {
            ui.runOnIdle { model.home() }
            runBlocking { store.transaction { notes.forEach { store.dao.eraseCard(owner, it.id) } } }
            store.db.close()
        }
    }
}
