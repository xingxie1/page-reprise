package app.pagereprise

import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pagereprise.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotebookTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    @Test fun editorAndSettingsShareTheLocalImageConversionChoice() {
        val model = screen.activity.model
        screen.waitUntil(12000) { model.ready }
        screen.runOnIdle {
            model.setReadingKey("device-fixture-key")
            model.setAutomaticReading(false)
            model.newEditor("math")
        }
        try {
            screen.onNodeWithTag("auto-transcribe").performScrollTo().assertIsOff().performClick().assertIsOn()
            screen.runOnIdle { model.settings() }
            // Keep the tap above the gesture bar on short landscape windows.
            screen.onNodeWithTag("auto-transcribe-concept").performScrollTo()
            screen.onNodeWithTag("auto-transcribe").assertIsDisplayed().assertIsOn().performClick().assertIsOff()
            screen.runOnIdle {
                assertTrue(model.hasReadingKey)
                model.newEditor("english")
            }
            screen.onNodeWithTag("auto-transcribe").assertIsOff()
            assertEquals(0, model.readingCount)
        } finally { screen.runOnIdle { model.setReadingKey(null); model.home() } }
    }

    @Test fun syncedReadingNeedsNoKeyAndKeepsTheAnswerBehindReveal() {
        val model = screen.activity.model
        val hash = digest("fixture image".toByteArray())
        val question = "已同步的题面 " + newId().take(6)
        val answer = "答案只在展开后出现"
        val formula = """\frac{1}{2}"""
        val body = Body(pictures = listOf(hash), answers = listOf(hash)).withReading(false, hash, question + "\n\n$$" + formula + "$$")
            .withReading(true, hash, answer).withSuggestedTopic(false, hash, "分式运算")
        assertTrue(ReadingPrompts.system.contains("〔待核对〕"))
        assertNotNull(formulaImage("""\frac{1}{2}""", 24f, -1))
        val vault = Vault(screen.activity)
        val fixture = "synthetic-" + newId()
        try {
            vault.saveReadingKey("fixture-owner", fixture)
            assertEquals(fixture, vault.readingKey("fixture-owner"))
            assertNull(vault.readingKey("fixture-friend"))
        } finally { vault.saveReadingKey("fixture-owner", null) }
        screen.runOnIdle { model.newEditor("math"); model.change(body); model.saveCard() }
        screen.waitUntil(15000) { !model.busy && model.cards.any { it.body == body } }
        screen.runOnIdle { model.detail(model.cards.first { it.body == body }) }
        screen.onNodeWithText("题 · 分式运算", substring = true).assertExists()
        val first = screen.onNodeWithTag("read-mode-TEXT").assertTextEquals("题目").assertIsSelected()
        val original = screen.onNodeWithTag("read-mode-IMAGE").assertTextEquals("原图")
        val compare = screen.onNodeWithTag("read-mode-BOTH").assertTextEquals("对照")
        assertTrue(first.getUnclippedBoundsInRoot().right <= original.getUnclippedBoundsInRoot().left)
        assertTrue(original.getUnclippedBoundsInRoot().right <= compare.getUnclippedBoundsInRoot().left)
        screen.waitUntil(10000) { screen.onAllNodesWithContentDescription(formula).fetchSemanticsNodes().isNotEmpty() }
        val text = screen.onNodeWithText(question).assertExists()
        val image = screen.onNodeWithText("图片载入中或尚未缓存，可在联网后同步。")
        image.assertDoesNotExist()
        original.performClick().assertIsSelected()
        image.assertExists()
        text.assertDoesNotExist()
        compare.performClick().assertIsSelected()
        val reveal = screen.onNodeWithText("核对答案与错因")
        screen.waitUntil(10000) { screen.onAllNodesWithContentDescription(formula).fetchSemanticsNodes().isNotEmpty() }
        val imageBounds = image.getUnclippedBoundsInRoot()
        val textBounds = text.getUnclippedBoundsInRoot()
        val contentBounds = reveal.getUnclippedBoundsInRoot()
        if (contentBounds.right - contentBounds.left >= 510.dp) assertTrue(imageBounds.right <= textBounds.left)
        else assertTrue(imageBounds.bottom <= textBounds.top)
        screen.onNodeWithText(answer).assertDoesNotExist()
        reveal.performScrollTo().assertIsDisplayed().performClick()
        screen.onNodeWithText("收起答案与错因").assertExists()
        screen.waitUntil(5000) { screen.onAllNodesWithText(answer).fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText(answer).performScrollTo().assertIsDisplayed()
        screen.onNodeWithText("收起答案与错因").performScrollTo().performClick()
        screen.onNodeWithText(answer).assertDoesNotExist()
        assertEquals(0, model.readingCount)
    }

    private fun pickInBook(title: String) {
        screen.waitUntil(15000) { screen.activity.model.ready && screen.activity.model.book.any { it.label.contains(title) } }
        val narrow = screen.onAllNodesWithTag("book-directory").fetchSemanticsNodes().isNotEmpty()
        if (narrow) {
            screen.onNodeWithTag("book-directory").assertIsDisplayed().performTouchInput { click(center) }
            screen.waitUntil(5000) { screen.onAllNodesWithTag("book-index").fetchSemanticsNodes().isNotEmpty() }
        }
        val list = hasTestTag(if (narrow) "book-index" else "book-list")
        val label = hasText(title, substring = true)
        screen.onNode(list).performScrollToNode(label)
        screen.onNode(label and hasAnyAncestor(list)).performClick()
    }

    @Test fun touchSwitchesTheSubjectBookOrFilterFromTheStartOfTheSwipe() {
        val model = screen.activity.model
        screen.onNodeWithTag("home-list").performScrollToNode(hasTestTag("subject:english"))
        screen.onNodeWithTag("subject:english").performScrollTo().performTouchInput {
            click(Offset(width * .78f, height * .18f))
        }
        screen.onNodeWithTag("choose-book:false").assertIsDisplayed().assertIsSelected()
        screen.onNodeWithTag("choose-book:true").assertIsDisplayed().assertIsNotSelected().performClick()
        for (label in listOf("普通本", "重点本")) {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            screen.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val result = layouts.single()
            assertEquals(1, result.lineCount)
            assertEquals(label.length, result.getLineEnd(0, visibleEnd = true))
            assertFalse(result.isLineEllipsized(0))
            assertTrue(result.multiParagraph.maxIntrinsicWidth <= result.layoutInput.constraints.maxWidth)
        }
        val heading = screen.onNodeWithTag("book-switcher")
        heading.performTouchInput { swipeRight() }
        screen.runOnIdle { assertEquals("english", model.subject); assertFalse(model.focus) }
        heading.performTouchInput {
            down(Offset(width * .8f, height * .5f))
            moveTo(Offset(width * .55f, height * .5f), delayMillis = 100)
        }
        screen.onNodeWithTag("choose-book:true").assertIsSelected()
        heading.performTouchInput { cancel() }
        screen.onNodeWithTag("choose-book:false").assertIsSelected()
        heading.performTouchInput { swipeLeft() }
        heading.performTouchInput { swipeLeft() }
        screen.runOnIdle { assertTrue(model.focus) }
        val list = screen.onNodeWithTag("book-list")
        val search = screen.onNodeWithTag("book-search")
        val hasRail = screen.onAllNodesWithTag("book-directory").fetchSemanticsNodes().isEmpty()
        val searchBounds = if (hasRail) search.fetchSemanticsNode().boundsInRoot else null
        val filters = screen.onNodeWithTag("book-filters")
        val filterBounds = if (hasRail) filters.fetchSemanticsNode().boundsInRoot else null
        fun checkFilter(label: String) {
            if (hasRail) screen.onNodeWithTag("filter:" + label).assertIsSelected()
            else screen.onNodeWithTag("book-directory").assertTextContains(if (label == "全部") "目录" else label)
        }
        list.performTouchInput {
            down(Offset(width * .76f, height * .78f))
            moveTo(Offset(width * .51f, height * .78f), delayMillis = 100)
        }
        if (hasRail) assertEquals(searchBounds, search.fetchSemanticsNode().boundsInRoot)
        if (hasRail) {
            assertEquals(filterBounds, filters.fetchSemanticsNode().boundsInRoot)
            checkFilter("已到期")
        }
        list.performTouchInput { cancel() }
        checkFilter("全部")
        fun switchBelow(left: Boolean) = list.performTouchInput {
            val y = height * .88f
            val start = Offset(width * .8f, y)
            val end = Offset(width * .2f, y)
            if (left) swipe(start, end) else swipe(end, start)
        }
        for (filter in listOf("已到期", "已掌握", "待核对", "待核对")) {
            switchBelow(left = true)
            checkFilter(filter)
        }
        switchBelow(left = false)
        checkFilter("已掌握")
        if (!hasRail) screen.onNodeWithTag("book-directory").performClick()
        screen.onNodeWithTag("book-search").performTouchInput { swipeRight() }
        if (!hasRail) screen.onNodeWithText("返回题页").performClick()
        checkFilter("已掌握")
        screen.runOnIdle { assertTrue(model.focus) }
        screen.onNodeWithTag("choose-book:false").performClick()
        checkFilter("全部")
        if (hasRail) {
            screen.onNodeWithTag("main-rail").assertDoesNotExist()
            screen.onNodeWithTag("toggle-rail").performClick()
            screen.onNodeWithTag("nav-HOME").performClick()
        } else screen.onNodeWithContentDescription("返回").performClick()
        screen.waitUntil(10000) { model.page == Page.HOME }
        screen.onNodeWithTag("home-list").performScrollToNode(hasTestTag("book:english:true"))
        screen.onNodeWithTag("book:english:true").performTouchInput { click(center) }
        screen.onNodeWithTag("choose-book:true").assertIsSelected()
        screen.runOnIdle { assertTrue(model.focus) }
    }

    @Test fun captureRequiresSubjectAndSurvivesActivityRecreation() {
        val title = "积分换元 · " + newId().take(6)
        val model = screen.activity.model
        screen.onNodeWithTag("new-card").performClick()
        screen.onNodeWithTag("question-text").performTextInput(title)
        screen.onNodeWithTag("save-card").assertIsNotEnabled()
        screen.onNodeWithTag("editor-subject").performScrollTo().performClick()
        screen.onNodeWithTag("editor-subject:math").performClick()
        screen.onNodeWithTag("save-card").assertIsDisplayed().performClick()
        screen.waitUntil(10000) { model.cards.any { it.body.title == title } }
        screen.activityRule.scenario.recreate()
        screen.onNodeWithTag("home-list").performScrollToNode(hasTestTag("book:math:false"))
        screen.onNodeWithTag("book:math:false").assertIsDisplayed().performClick()
        screen.runOnIdle { screen.activity.model.message = "目录上方显示保存提示" }
        screen.onNodeWithText("目录上方显示保存提示").assertExists()
        if (screen.onAllNodesWithTag("book-directory").fetchSemanticsNodes().isNotEmpty()) {
            val notice = screen.onNodeWithText("目录上方显示保存提示").fetchSemanticsNode().boundsInRoot
            val directory = screen.onNodeWithTag("book-directory").fetchSemanticsNode().boundsInRoot
            assertTrue(notice.bottom <= directory.top)
        }
        pickInBook(title)
        screen.onNodeWithTag("folio-paper").assertIsDisplayed()
        screen.onNodeWithTag("book-directory").let { directory ->
            if (screen.onAllNodesWithTag("book-directory").fetchSemanticsNodes().isEmpty()) {
                screen.onNodeWithTag("book-search").assertIsDisplayed().assertTextEquals("")
            } else {
                screen.onNodeWithTag("book-search").assertDoesNotExist()
                directory.performClick()
                screen.onNodeWithTag("book-search").assertIsDisplayed().assertTextEquals("")
                screen.onNodeWithText("返回题页").performClick()
                screen.onNodeWithTag("folio-paper").assertIsDisplayed()
            }
        }
        val item = screen.activity.model.cards.first { it.body.title == title }
        assertEquals(StudyDays.today().plusDays(1), item.plan.due)
        assertFalse(item.plan.focus)
    }

    @Test fun realRoomAndUiConfirmPromotionWithoutMixingSubjects() {
        val model = screen.activity.model
        val store = Store(screen.activity.application)
        val day = StudyDays.today()
        fun stamp(ago: Long) = day.minusDays(ago).atTime(14, 0).atZone(StudyDays.zone).toInstant().toEpochMilli()
        val first = Event.create("cs", Body(title = "测试：进程的状态"), stamp(4))
        val wrong = Library.card(listOf(first))!!.answer(false, stamp(2))
        try {
            runBlocking { store.merge(model.owner, listOf(first, wrong), true) }
            screen.runOnIdle { model.foreground() }
            screen.waitUntil(10000) { model.cards.any { it.id == first.card } }
            screen.runOnIdle {
                model.openBook("cs", false)
                model.start(false, model.cards.filter { it.id == first.card })
            }
            screen.onNodeWithTag("check-answer").assertIsDisplayed().performClick()
            screen.onNodeWithTag("grade-wrong").assertIsDisplayed().performClick()
            screen.onNodeWithText("取消").performClick()
            assertEquals(1, model.cards.first { it.id == first.card }.plan.resets)
            screen.onNodeWithTag("grade-wrong").assertIsDisplayed().performClick()
            screen.onNodeWithText("确认移入重点本").performClick()
            screen.waitUntil(10000) { model.cards.firstOrNull { it.id == first.card }?.plan?.focus == true }
            val saved = runBlocking { Library.card(store.dao.item(model.owner, first.card).map { Codec.decode(it.payload) })!! }
            assertEquals("cs", saved.subject)
            assertEquals(day.plusDays(1), saved.plan.due)
            assertTrue(Library.book(listOf(saved), "math", true).isEmpty())
        } finally { store.db.close() }
    }

    @Test fun deleteRestoreThroughTheOrdinaryBook() {
        val model = screen.activity.model
        val store = Store(screen.activity.application)
        val title = "阅读主旨 · " + newId().take(8)
        val original = Event.create("english", Body(title = title))
        try {
            runBlocking { store.merge(model.owner, listOf(original), true) }
            screen.runOnIdle { model.foreground(); model.openBook("english", false) }
            screen.waitUntil(10000) { model.book.any { it.id == original.id } }
            pickInBook(title)
            screen.onNodeWithTag("card-actions").assertIsDisplayed().performClick()
            screen.onNodeWithText("删除错题").performScrollTo().performClick()
            screen.onNodeWithText("取消").performClick()
            assertTrue(model.book.any { it.id == original.id })
            screen.onNodeWithTag("card-actions").performClick()
            screen.onNodeWithText("删除错题").performScrollTo().performClick()
            screen.onNodeWithText("移入回收站").performClick()
            screen.waitUntil(10000) { model.page == Page.BOOK && model.discarded.any { it.id == original.id } }
            screen.onNodeWithTag("book-more").performClick()
            screen.onNodeWithText("回收站").performClick()
            screen.onNodeWithText(title, substring = true).assertIsDisplayed()
            screen.onNodeWithText("恢复到普通本").performClick()
            screen.waitUntil(10000) { model.book.any { it.id == original.id } }
            assertEquals(StudyDays.date(original.at).plusDays(1), model.book.single { it.id == original.id }.plan.due)
            screen.onNodeWithText(title, substring = true).assertDoesNotExist()
        } finally { store.db.close() }
    }

    @Test fun sharedImageNeedsExplicitSubjectAndDraftHasNoSchedule() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val activity = screen.activity
        val model = activity.model
        val resolver = activity.contentResolver
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "reprise-test-" + newId() + ".png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PageRepriseTest")
        }))
        try {
            requireNotNull(resolver.openOutputStream(uri)).use { output ->
                val image = Bitmap.createBitmap(240, 90, Bitmap.Config.ARGB_8888)
                image.eraseColor(android.graphics.Color.WHITE)
                image.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            screen.waitUntil(10000) { model.ready }
            val previous = model.cards.size
            screen.runOnIdle {
                activity.startActivity(Intent(activity, MainActivity::class.java).apply {
                    action = Intent.ACTION_SEND
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(resolver, "题图", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
            screen.waitUntil(12000) { model.page == Page.EDITOR && model.editor.body.pictures.size == 1 && !model.busy }
            val hash = model.editor.body.pictures.single()
            val draftId = model.editor.draft
            assertTrue(model.editor.subject.isEmpty())
            screen.onNodeWithTag("save-card").assertIsNotEnabled()
            screen.onNodeWithTag("editor-subject").performScrollTo().performClick()
            screen.onNodeWithTag("editor-subject:math").performClick()
            screen.runOnIdle {
                activity.startActivity(Intent(activity, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    setDataAndType(uri, "image/png")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
            }
            screen.waitUntil(12000) { model.editor.body.answers.size == 1 && !model.busy }
            assertEquals(draftId, model.editor.draft)
            assertEquals("math", model.editor.subject)
            assertEquals(listOf(hash), model.editor.body.pictures)
            val tasks = (activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).appTasks
            assertEquals(1, tasks.count { it.taskInfo.baseActivity?.className == MainActivity::class.java.name })
            screen.onNodeWithText("移到题干").performScrollTo().assertIsEnabled().performClick()
            screen.waitUntil(10000) { model.editor.body.pictures.size == 2 && model.editor.body.answers.isEmpty() }
            screen.onNodeWithText("暂存草稿").assertIsDisplayed().performClick()
            screen.waitUntil(10000) { model.drafts.any { it.draftId == draftId } }
            assertEquals(previous, model.cards.size)
            assertTrue(model.media.file(hash).length() > 0)
        } finally { resolver.delete(uri, null, null) }
    }

    @Test fun imageOpensFromTheBookAtFullWindowSize() {
        val activity = screen.activity
        val model = activity.model
        val store = Store(activity.application)
        try {
            val image = Bitmap.createBitmap(640, 240, Bitmap.Config.ARGB_8888)
            image.eraseColor(android.graphics.Color.WHITE)
            val bytes = java.io.ByteArrayOutputStream().apply { image.compress(Bitmap.CompressFormat.JPEG, 90, this) }.toByteArray()
            val hash = digest(bytes)
            val title = "看图 · " + newId().take(8)
            val original = Event.create("math", Body(title = title, pictures = listOf(hash)))
            model.media.accept(hash, bytes.inputStream())
            runBlocking { store.merge(model.owner, listOf(original), true) }
            screen.runOnIdle { model.foreground(); model.openBook("math", false) }
            screen.waitUntil(10000) { model.book.any { it.id == original.id } }
            pickInBook(title)
            val label = "题干图，点按放大"
            screen.waitUntil(10000) { screen.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
            screen.onNodeWithContentDescription(label).performScrollTo().performClick()
            val viewer = screen.onNodeWithTag("photo-viewer").assertIsDisplayed().fetchSemanticsNode()
            val host = activity.window.decorView
            assertTrue("Viewer width " + viewer.size.width + " / " + host.width, viewer.size.width >= host.width - 2)
            assertTrue("Viewer height " + viewer.size.height + " / " + host.height, viewer.size.height >= host.height - 2)
            screen.onNodeWithContentDescription("关闭大图").performClick()
            screen.onNodeWithTag("photo-viewer").assertDoesNotExist()
        } finally { store.db.close() }
    }
    @Test fun todayListsDueCardsAcrossSubjectsAndReturnsAfterOneReview() {
        val model = screen.activity.model
        val store = Store(screen.activity.application)
        val morning = StudyDays.today().minusDays(3).atStartOfDay(StudyDays.zone).toInstant().toEpochMilli()
        val first = Event.create("cs-os", Body(title = "分页"), morning)
        val last = Event.create("english", Body(title = "主旨"), morning + 1)
        try {
            runBlocking { store.merge(model.owner, listOf(last, first), true) }
            screen.runOnIdle { model.foreground() }
            screen.waitUntil(10000) { model.cards.any { it.id == first.id } }
            screen.onNodeWithTag("open-today").performClick()
            assertEquals(listOf(first.id, last.id), model.dueCards.map { it.id }.filter { it == first.id || it == last.id })
            screen.onNodeWithTag("today-list").performScrollToNode(hasTestTag("today-" + first.id))
            screen.onNodeWithTag("today-" + first.id).performClick()
            screen.onNodeWithTag("review-position").assertTextEquals("1 / 1")
            screen.onNodeWithTag("check-answer").assertIsDisplayed().performClick()
            screen.onNodeWithTag("grade-right").assertIsDisplayed().performClick()
            screen.waitUntil(10000) { model.page == Page.TODAY && model.dueCards.none { it.id == first.id } }
            assertTrue(model.dueCards.any { it.id == last.id })
            screen.runOnIdle { model.newEditor() }
            screen.onNodeWithTag("editor-subject").performScrollTo().performClick()
            screen.onNodeWithTag("editor-subject:cs-os").performScrollTo().performClick()
            assertEquals("cs-os", model.editor.subject)
            assertFalse("cs" in model.selectable)
            screen.runOnIdle { model.settings() }
            screen.onNodeWithText("408 学科设置").assertDoesNotExist()
            screen.onNodeWithText("复习规则").assertDoesNotExist()
        } finally { store.db.close() }
    }
}
