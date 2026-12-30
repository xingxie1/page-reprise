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

    @Test fun knowledgeDeletionRestoresHistoryAndClearsTheCurrentDraw() {
        val model = ui.activity.model
        ui.waitUntil(12000) { model.ready }
        val title = "删除验收-" + newId()
        val before = model.cards
        ui.runOnIdle {
            model.selectConceptSubject("english")
            model.openConcepts()
            model.newConcept()
            model.change(Body(title = title, solution = "需要核对的正文"))
            model.saveCard()
        }
        ui.waitUntil(12000) { !model.busy && model.concepts.any { it.cue == title } && model.conceptDraw != null }
        val note = model.concepts.single { it.cue == title }
        ui.onNodeWithText("显示内容").performClick()
        ui.onNodeWithText("忘记").performClick()
        ui.waitUntil(12000) { !model.busy && model.concepts.first { it.id == note.id }.forgotten == 1 }
        val draw = requireNotNull(model.conceptDraw)
        ui.runOnIdle { model.openConceptLibrary() }
        ui.onNodeWithTag("concept-actions:" + note.id).performClick()
        ui.onNodeWithText("删除知识点").performClick()
        ui.onNodeWithText("取消").performClick()
        assertTrue(model.concepts.any { it.id == note.id })
        ui.onNodeWithTag("concept-actions:" + note.id).performClick()
        ui.onNodeWithText("删除知识点").performClick()
        ui.onNodeWithText("移入回收站").performClick()
        ui.waitUntil(12000) { !model.busy && model.discardedConcepts.any { it.id == note.id } }
        ui.onNodeWithTag("concept-" + note.id).assertDoesNotExist()
        assertNull(model.conceptDraw)
        ui.runOnIdle { model.openConcepts() }
        ui.onNodeWithTag("empty-add-concept").assertIsDisplayed()
        ui.onNodeWithText("记住").assertDoesNotExist()
        ui.runOnIdle { model.rateConcept(draw, true); model.openConceptLibrary() }
        ui.waitUntil(12000) { !model.busy }
        ui.onNodeWithTag("open-concept-trash").performClick()
        ui.onNodeWithTag("concept-scope").performClick()
        ui.onNodeWithTag("concept-scope:math").performClick()
        ui.onNodeWithTag("restore-concept:" + note.id).assertDoesNotExist()
        ui.onNodeWithTag("concept-scope").performClick()
        ui.onNodeWithTag("concept-scope:english").performClick()
        ui.onNodeWithTag("restore-concept:" + note.id).performScrollTo().performClick()
        ui.waitUntil(12000) { !model.busy && model.concepts.any { it.id == note.id } }
        val restored = model.concepts.first { it.id == note.id }
        assertEquals(note.body, restored.body)
        assertEquals(1, restored.forgotten)
        assertEquals(0, restored.remembered)
        ui.onNodeWithText("‹ 返回").performClick()
        ui.onNodeWithTag("concept-" + note.id).performClick()
        ui.onNodeWithTag("delete-concept").performClick()
        ui.onNodeWithText("移入回收站").performClick()
        ui.waitUntil(12000) { !model.busy && model.page == Page.CONCEPT_LIBRARY && model.concepts.none { it.id == note.id } }
        assertEquals(before, model.cards)
    }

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
            val cue = ui.onNodeWithTag("recall-prompt").fetchSemanticsNode().boundsInRoot
            val paper = ui.onNodeWithTag("concept-study-card").fetchSemanticsNode().boundsInRoot
            assertTrue(cue.left < paper.left + paper.width / 4 && cue.top < paper.top + paper.height / 4)
            ui.onNodeWithText("显示内容").performClick()
            assertEquals(cue, ui.onNodeWithTag("recall-prompt").fetchSemanticsNode().boundsInRoot)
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
