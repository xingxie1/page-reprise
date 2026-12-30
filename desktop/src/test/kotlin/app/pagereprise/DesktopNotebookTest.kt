package app.pagereprise

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.pagereprise.core.*
import com.sun.jna.platform.win32.KnownFolders
import com.sun.jna.platform.win32.Shell32Util
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.File
import javax.swing.SwingUtilities

class DesktopNotebookTest {
    @get:Rule val ui = createComposeRule()
    @get:Rule val temp = TemporaryFolder()
    private lateinit var platform: StudyPlatform
    private lateinit var model: StudyModel
    private val job = SupervisorJob()

    @Before fun open() {
        platform = StudyPlatform(temp.newFolder())
        model = StudyModel(platform, CoroutineScope(job + Dispatchers.Main))
        ui.setContent { Box(Modifier.requiredSize(900.dp, 680.dp)) { RepriseApp(model) } }
        ui.waitUntil(10000) { model.ready }
    }

    @After fun close() {
        model.close()
        runBlocking { job.cancelAndJoin() }
        platform.store.close()
    }

    private fun paste(color: Int) {
        val image = BufferedImage(90, 45, BufferedImage.TYPE_INT_RGB).apply { setRGB(30, 20, color) }
        val clipboard = object : Transferable {
            override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
            override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
            override fun getTransferData(flavor: DataFlavor): Any = if (isDataFlavorSupported(flavor)) image else throw UnsupportedFlavorException(flavor)
        }
        ui.runOnIdle { model.shared(transferImages(clipboard)) }
        ui.waitUntil(10000) { !model.busy }
    }

    @Test fun knowledgeDeletionRestoresHistoryAndClearsTheCurrentDraw() {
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

    @Test fun knowledgeNotesUseTheirOwnDraftsImagesSubjectsAndReviewFeedback() {
        ui.onNodeWithTag("open-concepts").performClick()
        ui.onNodeWithText("知识点复习").assertDoesNotExist()
        ui.onNodeWithTag("concept-library").assertDoesNotExist()
        ui.onNodeWithTag("concept-scope").assertDoesNotExist()
        ui.onNodeWithTag("concept-more").performClick()
        ui.onNodeWithTag("concept-scope").performClick()
        ui.onNodeWithTag("concept-scope:all").assertIsSelected()
        ui.onNodeWithTag("concept-scope:cs-os").performClick()
        ui.onNodeWithTag("concept-more").performClick()
        ui.onNodeWithTag("new-concept").performClick()
        ui.onNodeWithTag("auto-transcribe-concept").assertIsOff()
        paste(0x228822)
        paste(0x224488)
        val photos = model.editor.body.pictures
        assertEquals(2, photos.size)
        assertTrue(model.editor.body.answers.isEmpty())
        ui.onNodeWithTag("concept-cue").performScrollTo().performTextInput("死锁的条件")
        ui.runOnIdle { model.correctReading(ReadingPage(false, photos.first()), "互斥和循环等待") }
        ui.onNodeWithText("暂存草稿").assertIsDisplayed().performClick()
        ui.waitUntil(10000) { !model.busy && model.page == Page.CONCEPTS }
        ui.onNodeWithTag("concept-directory").performClick()
        ui.onNodeWithText("继续录入 · 死锁的条件").performScrollTo().performClick()
        ui.onNodeWithTag("save-card").assertIsDisplayed().performClick()
        ui.waitUntil(10000) { !model.busy && model.concepts.size == 1 }
        val note = model.concepts.single()
        ui.onNodeWithTag("concept-more").performClick()
        ui.onNodeWithTag("concept-scope").performClick()
        ui.onNodeWithTag("concept-scope:math").performClick()
        ui.onNodeWithTag("empty-add-concept").assertIsDisplayed()
        ui.onNodeWithTag("concept-draw").assertDoesNotExist()
        ui.onNodeWithTag("concept-more").performClick()
        ui.onNodeWithTag("concept-scope").performClick()
        ui.onNodeWithTag("concept-scope:all").performClick()
        ui.waitUntil(10000) { model.page == Page.CONCEPT_REVIEW }
        ui.onNodeWithText("互斥和循环等待").assertDoesNotExist()
        ui.onNodeWithTag("concept-library").assertDoesNotExist()
        ui.onNodeWithTag("concept-directory").performClick()
        val directory = ui.onNodeWithTag("concept-library").fetchSemanticsNode().boundsInRoot
        val paper = ui.onNodeWithTag("concept-study-card").fetchSemanticsNode().boundsInRoot
        assertTrue(directory.right <= paper.left)
        ui.onNodeWithText("跳过").performClick()
        assertNull(model.concepts.single().lastReview)
        ui.onNodeWithText("显示内容").performClick()
        ui.onNodeWithText("互斥和循环等待").assertExists()
        ui.onNodeWithTag("concept-text").assertIsSelected()
        val secondOriginal = ui.onNodeWithContentDescription("第 2 张知识点原图")
        ui.waitUntil(10000) { ui.onAllNodesWithContentDescription("第 2 张知识点原图").fetchSemanticsNodes().isNotEmpty() }
        secondOriginal.assertExists()
        ui.onNodeWithTag("concept-originals").performClick()
        ui.onNodeWithText("互斥和循环等待").assertDoesNotExist()
        val firstOriginal = ui.onNodeWithContentDescription("第 1 张知识点原图")
        ui.waitUntil(10000) { ui.onAllNodesWithContentDescription("第 1 张知识点原图").fetchSemanticsNodes().isNotEmpty() }
        firstOriginal.performScrollTo().performClick()
        ui.runOnIdle { assertEquals(photos.first(), model.viewedPhoto?.hash); model.closePhoto() }
        ui.onNodeWithTag("open-library").performClick()
        val search = ui.onNodeWithTag("concept-search")
        search.assertTextEquals("").assertContentDescriptionEquals("搜索知识点、正文或来源")
        search.performTextReplacement("找不到的条目")
        ui.onNodeWithText("没有匹配的知识点").assertIsDisplayed()
        search.performTextReplacement("循环等待")
        ui.onNodeWithTag("concept-" + note.id).performClick()
        ui.onNodeWithText("编辑知识点").assertExists()
        ui.onNodeWithText("‹ 返回").performClick()
        search.assertTextContains("循环等待")
        ui.onNodeWithText("‹ 返回").performClick()
        ui.onNodeWithTag("concept-originals").assertIsSelected()
        ui.onNodeWithTag("concept-directory").performClick()
        val draw = model.conceptDraw!!
        ui.onNodeWithText("忘记").performClick()
        ui.waitUntil(10000) { !model.busy && model.concepts.single().forgotten == 1 }
        ui.runOnIdle { model.rateConcept(draw, true) }
        ui.waitUntil(10000) { !model.busy }
        listOf(4.0, 2.0, 1.0, 0.75, 0.5).forEachIndexed { i, expectedWeight ->
            ui.onNodeWithText("再抽一条").performClick()
            ui.onNodeWithText("显示内容").performClick()
            ui.onNodeWithText("记住").performClick()
            ui.waitUntil(10000) { !model.busy && model.concepts.single().remembered == i + 1 }
            assertEquals(expectedWeight, model.concepts.single().baseWeight, 0.0)
        }
        ui.onNodeWithTag("concept-" + note.id).performClick()
        ui.onNodeWithTag("concept-more").performClick()
        ui.onNodeWithText("查看知识点详情").performClick()
        ui.onNodeWithText("编辑知识点").performClick()
        ui.onNodeWithTag("concept-cue").performTextReplacement("死锁的必要条件")
        ui.onNodeWithTag("save-card").assertIsDisplayed().performClick()
        ui.waitUntil(10000) { !model.busy && model.concepts.single().cue == "死锁的必要条件" }
        assertEquals(5, model.concepts.single().remembered)
        assertTrue(model.cards.isEmpty())
        assertTrue(model.dueCards.isEmpty())
    }

    @Test fun bookSubjectMenuKeepsTheBookTypeAndChangesTheSubject() {
        ui.runOnIdle { model.openBook("english", true) }
        ui.onNodeWithTag("book-subject").performClick()
        ui.onNodeWithTag("book-subject:english").assertIsSelected()
        ui.onNodeWithTag("book-subject:cs-os").performScrollTo().performClick()
        ui.onNodeWithTag("book-subject-menu").assertDoesNotExist()
        ui.onNodeWithTag("book-subject").assertTextContains("操作系统")
        ui.onNodeWithTag("choose-book:true").assertIsSelected()
        ui.runOnIdle { assertEquals("cs-os", model.subject) }
    }

    @Test fun questionTextOpensFirstAndCanBeComparedEditedAndExported() {
        ui.runOnIdle { model.newEditor("math") }
        paste(0x188090)
        paste(0x312451)
        val q = model.editor.body.pictures.single()
        val a = model.editor.body.answers.single()
        val formula = """\int_0^1 x\,dx"""
        ui.runOnIdle {
            model.change(model.editor.body.copy(title = "手填积分题干").withSuggestedTopic(false, q, "定积分"))
            assertTrue(model.correctReading(ReadingPage(false, q), "计算下列积分\n\n$$" + formula + "$$"))
            assertTrue(model.correctReading(ReadingPage(true, a), "只在展开后显示"))
            model.saveCard()
        }
        ui.waitUntil(10000) { !model.busy && model.cards.isNotEmpty() }
        ui.runOnIdle { model.openBook("math", false) }
        val search = ui.onNodeWithTag("book-search")
        val row = ui.onNodeWithText("第 001 题 · 定积分")
        for (query in listOf("手填积分题干", "#001", "定积分")) {
            search.performTextReplacement(query)
            row.assertExists()
        }
        row.performClick()
        ui.onNodeWithText("手填积分题干").assertExists()
        val question = ui.onNodeWithTag("read-mode-TEXT").assertTextEquals("题目").assertIsSelected()
        val original = ui.onNodeWithTag("read-mode-IMAGE").assertTextEquals("原图")
        val compare = ui.onNodeWithTag("read-mode-BOTH").assertTextEquals("对照")
        assertTrue(question.fetchSemanticsNode().boundsInRoot.right <= original.fetchSemanticsNode().boundsInRoot.left)
        assertTrue(original.fetchSemanticsNode().boundsInRoot.right <= compare.fetchSemanticsNode().boundsInRoot.left)
        ui.waitUntil(10000) { ui.onAllNodesWithContentDescription(formula).fetchSemanticsNodes().isNotEmpty() }
        val photo = ui.onNodeWithContentDescription("题干图，点按放大")
        photo.assertDoesNotExist()
        original.performClick().assertIsSelected()
        ui.onNodeWithText("计算下列积分").assertDoesNotExist()
        ui.waitUntil(10000) { ui.onAllNodesWithContentDescription("题干图，点按放大").fetchSemanticsNodes().isNotEmpty() }
        compare.performClick().assertIsSelected()
        ui.waitUntil(10000) {
            ui.onAllNodesWithContentDescription("题干图，点按放大").fetchSemanticsNodes().isNotEmpty() &&
                ui.onAllNodesWithContentDescription(formula).fetchSemanticsNodes().isNotEmpty()
        }
        val text = ui.onNodeWithText("计算下列积分")
        assertTrue(photo.getUnclippedBoundsInRoot().right <= text.getUnclippedBoundsInRoot().left)
        ui.onNodeWithText("只在展开后显示").assertDoesNotExist()
        ui.onNodeWithText("核对答案与错因").performScrollTo().performClick()
        ui.onNodeWithText("只在展开后显示").assertExists()
        val out = temp.newFile("reading.md")
        ui.runOnIdle { model.exportReading(model.cards.single(), OutputFile { content -> out.outputStream().use(content) }) }
        ui.waitUntil(10000) { !model.busy }
        assertTrue(out.readText().contains(formula))
        assertTrue(out.readText().contains("#001 · 定积分"))
        assertTrue(out.readText().contains("只在展开后显示"))
        ui.onNodeWithTag("card-actions").assertIsDisplayed().performClick()
        ui.onNodeWithText("编辑题目").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(Page.EDITOR, model.page); assertEquals(model.cards.single().id, model.editor.card) }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun subjectCardChooserAndMouseDragsUseTheStartingRegion() {
        val subject = ui.onNodeWithTag("subject:math")
        subject.performScrollTo().performMouseInput { click(Offset(width * .85f, height * .18f)) }
        ui.onNodeWithTag("choose-book:false").assertIsDisplayed().assertIsSelected()
        ui.onNodeWithTag("choose-book:true").assertIsDisplayed().assertIsNotSelected().performClick()
        ui.runOnIdle { assertEquals("math", model.subject); assertTrue(model.focus) }
        fun drag(node: SemanticsNodeInteraction, left: Boolean, y: Float = .5f) {
            node.performMouseInput {
                moveTo(Offset(width * (if (left) .8f else .2f), height * y))
                press()
                moveTo(Offset(width * (if (left) .2f else .8f), height * y), delayMillis = 120)
                release()
            }
        }
        val heading = ui.onNodeWithTag("book-switcher")
        val list = ui.onNodeWithTag("book-list")
        drag(heading, left = false)
        ui.runOnIdle { assertFalse(model.focus) }
        ui.onNodeWithTag("choose-book:false").assertIsSelected()
        drag(list, left = true, y = .85f)
        ui.onNodeWithTag("filter:已到期").assertIsSelected()
        drag(ui.onNodeWithTag("book-search"), left = true)
        ui.onNodeWithTag("filter:已到期").assertIsSelected()
        ui.runOnIdle { assertFalse(model.focus) }
        ui.onNodeWithTag("choose-book:true").performClick()
        ui.onNodeWithTag("filter:全部").assertIsSelected()
        ui.onNodeWithTag("toggle-rail").performClick()
        ui.onNodeWithTag("nav-HOME").performClick()
        ui.onNodeWithTag("book:math:true").performMouseInput { click() }
        ui.onNodeWithTag("choose-book:true").assertIsSelected()
        ui.runOnIdle { assertTrue(model.focus) }
    }

    @Test fun filterAndSlidingListFollowTheSameGestureWhileSearchAndPreviewStayStill() {
        val card = Event.create("math", Body(title = "明天复习的题", solution = "预览中的解法"))
        runBlocking { platform.store.merge(model.owner, listOf(card), true) }
        ui.runOnIdle { model.foreground(); model.openBook("math", false) }
        ui.waitUntil(10000) { model.book.size == 1 }
        ui.onNodeWithText("#001  明天复习的题").performClick()
        ui.onNodeWithText("核对答案与错因").performScrollTo().performClick()
        val list = ui.onNodeWithTag("book-list")
        val search = ui.onNodeWithTag("book-search")
        val filters = ui.onNodeWithTag("book-filters")
        val preview = ui.onNodeWithText("预览中的解法")
        fun pixels(node: SemanticsNodeInteraction): IntArray {
            val img = node.captureToImage()
            return IntArray(img.width * img.height).also { img.readPixels(it) }
        }
        fun checkSlide(forward: Boolean) {
            val before = pixels(search)
            val chips = pixels(filters)
            val right = pixels(preview)
            val startX = list.fetchSemanticsNode().positionInRoot.x
            val listWidth = list.fetchSemanticsNode().size.width
            ui.mainClock.autoAdvance = false
            try {
                list.performTouchInput {
                    val start = if (forward) .82f else .18f
                    val end = if (forward) .43f else .57f
                    down(Offset(width * start, height * .72f))
                    moveTo(Offset(width * end, height * .72f), delayMillis = 120)
                }
                ui.mainClock.advanceTimeBy(32)
                ui.onNodeWithTag(if (forward) "filter:已到期" else "filter:全部").assertIsSelected()
                assertArrayEquals("Search box", before, pixels(search))
                assertFalse("The tab fill moves before release", chips.contentEquals(pixels(filters)))
                assertArrayEquals("Wide preview", right, pixels(preview))
                val delta = list.fetchSemanticsNode().positionInRoot.x - startX
                assertEquals("The page moves the same distance as the finger", listWidth * (if (forward) -.39f else .39f), delta, 2f)
                list.performTouchInput { up() }
            } finally { ui.mainClock.autoAdvance = true }
            ui.waitForIdle()
        }
        checkSlide(true)
        ui.onNodeWithTag("filter:已到期").assertIsSelected()
        preview.assertDoesNotExist()
        ui.onNodeWithText("今天没有到期题目").assertIsDisplayed()
        list.performTouchInput { swipeRight() }
        ui.onNodeWithTag("folio-paper").assertExists()
        ui.onNodeWithTag("filter:全部").assertIsSelected()
        list.performTouchInput { swipe(Offset(width * .7f, height * .8f), Offset(width * .7f - 22f, height * .8f)) }
        ui.onNodeWithTag("filter:全部").assertIsSelected()
    }

    @Test fun typingInTheSearchFieldKeepsTheCurrentPageAndQuery() {
        ui.onNodeWithTag("book:math:false").performClick()
        val search = ui.onNodeWithTag("book-search")
        search.performClick().performTextInput("二重")
        search.performTextInput("积分")
        search.assertIsFocused().assertTextContains("二重积分")
        ui.onNodeWithTag("filter:已到期").performClick()
        search.assertTextContains("二重积分")
        ui.onNodeWithTag("choose-book:true").performClick()
        search.assertTextEquals("").assertContentDescriptionEquals("搜索题号、知识点或题干")
        ui.onNodeWithTag("filter:全部").assertIsSelected()
    }

    @Test fun globalSearchOpensTheExactQuestionAndChoiceFeedbackKeepsTheSchedule() {
        val prompt = "求数列的极限。\n\nA. 0\nB. 1\nC. 2\nD. 不存在"
        val first = Event.create("math", Body(title = "矩阵的秩"))
        val target = Event.create("math", Body(title = prompt, solution = "答案：B\n\n用等价无穷小计算。").withManualTopic("极限"))
        runBlocking { platform.store.merge(model.owner, listOf(first, target), true) }
        ui.runOnIdle { model.foreground() }
        ui.waitUntil(10000) { model.cards.size == 2 }
        ui.onNodeWithTag("open-search").performClick()
        ui.onNodeWithText("可以搜索题干、知识点或来源").assertDoesNotExist()
        ui.onNodeWithTag("library-query").assertTextEquals("").assertContentDescriptionEquals("输入关键词、题号或科目")
            .performTextInput("数列的极限")
        val result = ui.onNodeWithTag("search-card:" + target.id)
        ui.waitUntil(10000) { ui.onAllNodesWithTag("search-card:" + target.id).fetchSemanticsNodes().isNotEmpty() }
        result.performClick()
        ui.onNodeWithTag("book-item:" + target.id).assertIsSelected()
        ui.onNodeWithTag("choice-A").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("已选 A · 正确答案 B").assertDoesNotExist()
        ui.onNodeWithText("核对答案与错因").performScrollTo().performClick()
        ui.onNodeWithText("已选 A · 正确答案 B").assertExists()
        ui.onNodeWithTag("reading-settings").performClick()
        ui.onNodeWithTag("reading-tone-WHITE").performClick().assertIsSelected()
        ui.onNodeWithTag("reading-tone-NIGHT").performClick().assertIsSelected()
        ui.runOnIdle {
            assertEquals(ReadingTone.NIGHT, model.readingTone)
            assertEquals(1L, platform.prefs.getLong("dark-mode", 0))
            assertEquals(0L, platform.prefs.getLong("warm-paper", 1))
            assertTrue(model.cards.all { it.history.isEmpty() })
        }
    }

    @Test fun folioOpensFirstPagesWithinResultsAndClearsAnswersWhenTurning() {
        val fixtures = listOf("甲", "乙", "丙").map { Event.create("math", Body(title = "页" + it, solution = "解" + it)) }
        runBlocking { platform.store.merge(model.owner, fixtures, true) }
        ui.runOnIdle { model.foreground(); model.openBook("math", false) }
        ui.waitUntil(10000) { model.book.size == 3 }
        val ordered = ui.runOnIdle { model.book }
        ui.onNodeWithTag("book-position").assertTextEquals("1 / 3")
        ui.onNodeWithTag("book-prev").assertIsNotEnabled()
        ui.onNodeWithTag("book-item:" + ordered[0].id).assertIsSelected()
        ui.onNodeWithText("核对答案与错因").performScrollTo().performClick()
        ui.onNodeWithText(ordered[0].body.solution).assertExists()
        ui.onNodeWithTag("book-next").performClick()
        ui.onNodeWithTag("book-position").assertTextEquals("2 / 3")
        ui.onNodeWithTag("book-item:" + ordered[1].id).assertIsSelected()
        ui.onNodeWithText(ordered[1].body.solution).assertDoesNotExist()
        ui.onNodeWithTag("book-search").performTextReplacement(ordered.last().body.title)
        ui.onNodeWithTag("book-position").assertTextEquals("1 / 1")
        ui.onNodeWithTag("book-next").assertIsNotEnabled()
    }

    @Test fun railAndFocusModePreserveSearchSelectedCardAndOpenAnswer() {
        val example = Event.create("math", Body(title = "线性代数", solution = "二次型"))
        runBlocking { platform.store.merge(model.owner, listOf(example), false) }
        ui.runOnIdle { model.foreground(); model.openBook("math", false) }
        ui.waitUntil(10000) { model.book.size == 1 }
        ui.onNodeWithTag("main-rail").assertDoesNotExist()
        ui.onNodeWithTag("book-search").performTextInput("代数")
        ui.onNodeWithText("核对答案与错因").performScrollTo().performClick()
        val paper = ui.onNodeWithTag("folio-paper")
        val before = paper.fetchSemanticsNode().size.width
        ui.onNodeWithTag("toggle-rail").performClick()
        ui.onNodeWithTag("main-rail").assertIsDisplayed()
        assertTrue(before > paper.fetchSemanticsNode().size.width)
        ui.onNodeWithTag("toggle-rail").performClick()
        ui.onNodeWithTag("focus-mode").performClick()
        ui.onNodeWithTag("book-search").assertDoesNotExist()
        assertTrue(before < paper.fetchSemanticsNode().size.width)
        ui.onNodeWithTag("focus-mode").performClick()
        ui.onNodeWithTag("book-search").assertTextContains("代数")
        ui.onNodeWithTag("book-item:" + example.id).assertIsSelected()
        ui.onNodeWithText("二次型").assertExists()
        ui.onNodeWithTag("toggle-rail").performClick()
        ui.onNodeWithTag("nav-HOME").performClick()
        ui.onNodeWithTag("book:math:false").performClick()
        ui.onNodeWithTag("main-rail").assertDoesNotExist()
    }

    @Test fun imageImportStartsInTheWindowsPicturesFolder() {
        SwingUtilities.invokeAndWait {
            val chooser = imageFileChooser()
            val pictures = runCatching { File(Shell32Util.getKnownFolderPath(KnownFolders.FOLDERID_Pictures)) }.getOrNull()
            if (pictures?.isDirectory == true) assertEquals(pictures.canonicalFile, chooser.currentDirectory.canonicalFile)
            assertTrue(chooser.isMultiSelectionEnabled)
            assertTrue(chooser.fileFilter.accept(File("test.png")))
            assertFalse(chooser.fileFilter.accept(File("backup.zip")))
        }
    }

    @Test fun scrollingTheThumbnailStripKeepsSearchAvailableAndSwipesFilterItsResults() {
        val cards = (1..30).map { Event.create("math", Body(title = "练习 " + it)) }
        runBlocking { platform.store.merge(model.owner, cards, true) }
        ui.runOnIdle { model.foreground(); model.openBook("math", false) }
        ui.waitUntil(10000) { model.book.size == cards.size }
        val list = ui.onNodeWithTag("book-list")
        list.performTouchInput { swipeUp() }
        ui.runOnIdle { assertFalse(model.focus); assertEquals(Page.BOOK, model.page) }
        list.performScrollToIndex(20)
        ui.onNodeWithTag("book-search").assertIsDisplayed()
        list.performTouchInput { swipeLeft() }
        ui.onNodeWithTag("filter:已到期").assertIsSelected()
        ui.onNodeWithText("今天没有到期题目").assertIsDisplayed()
    }

    @Test fun editorKeepsActionsVisibleAndProtectsNotesWhenNavigating() {
        ui.onNodeWithTag("new-card").performClick()
        ui.onNodeWithTag("nav-BOOK").assertIsSelected()
        ui.onNodeWithText("请先添加题干图或文字").assertDoesNotExist()
        ui.onNodeWithText("有图片时可留空").assertDoesNotExist()
        ui.onNodeWithText("手动输入").performClick()
        ui.onNodeWithTag("question-text").assertIsFocused()
        val prompt = ui.onNodeWithText("添加题干图").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val answer = ui.onNodeWithText("添加答案图").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(prompt.right < answer.left)
        assertEquals(prompt.top, answer.top)
        val save = ui.onNodeWithTag("save-card").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(save.top > answer.bottom)
        ui.onNodeWithTag("editor-source").performScrollTo().performTextInput("习题 3.2")
        assertEquals(save, ui.onNodeWithTag("save-card").fetchSemanticsNode().boundsInRoot)
        val draft = model.editor.draft
        ui.onNodeWithTag("nav-STUDY").performClick()
        ui.onNodeWithText("暂存离开").performClick()
        ui.waitUntil(10000) { !model.busy && model.page == Page.CONCEPTS }
        val saved = model.drafts.single { it.draftId == draft }
        ui.runOnIdle { model.draft(saved) }
        ui.onNodeWithTag("editor-source").assertTextContains("习题 3.2")
        ui.onNodeWithTag("nav-HOME").performClick()
        ui.onNodeWithText("放弃改动").performClick()
        ui.runOnIdle { assertEquals(Page.HOME, model.page) }
    }

    @Test fun captureTwiceResumeDraftViewAndRestoreFromSubjectTrash() {
        ui.onNodeWithTag("new-card").performClick()
        paste(0x00FF00)
        ui.onNodeWithTag("save-card").assertIsNotEnabled()
        val draft = model.editor.draft
        ui.onNodeWithTag("editor-subject").performScrollTo().performClick()
        ui.onNodeWithTag("editor-subject:math").performClick()
        paste(0xFF0000)
        assertEquals(draft, model.editor.draft)
        assertEquals(1, model.editor.body.pictures.size)
        assertEquals(1, model.editor.body.answers.size)
        ui.onNodeWithTag("question-text").performScrollTo().performTextInput("积分草稿")
        ui.onNodeWithText("暂存草稿").assertIsDisplayed().performClick()
        ui.waitUntil(10000) { model.page == Page.HOME && model.drafts.size == 1 }
        assertTrue(model.cards.isEmpty())
        ui.onNodeWithTag("home-list").performScrollToNode(hasText("继续录入  ·  积分草稿"))
        ui.onNodeWithText("继续录入  ·  积分草稿").performClick()
        ui.onNodeWithTag("save-card").assertIsDisplayed().performClick()
        ui.waitUntil(10000) { model.cards.size == 1 && model.page == Page.HOME }
        assertTrue(model.drafts.isEmpty())
        assertEquals(StudyDays.today().plusDays(1), model.cards.single().plan.due)
        ui.onNodeWithTag("book:math:false").performClick()
        ui.onNodeWithText("#001  积分草稿").performClick()
        ui.onNodeWithTag("read-mode-TEXT").assertDoesNotExist()
        ui.waitUntil(10000) { ui.onAllNodesWithContentDescription("题干图，点按放大").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription("题干图，点按放大").performScrollTo().performClick()
        ui.onNodeWithTag("photo-viewer").assertExists()
        ui.onNodeWithContentDescription("关闭大图").performClick()
        ui.onNodeWithTag("card-actions").assertIsDisplayed().performClick()
        ui.onNodeWithText("删除错题").performScrollTo().performClick()
        ui.onNodeWithText("移入回收站").performClick()
        ui.waitUntil(10000) { model.discarded.size == 1 && model.cards.isEmpty() }
        ui.onNodeWithTag("book-more").performClick()
        ui.onNodeWithText("回收站").performClick()
        ui.onNodeWithText("恢复到普通本").performScrollTo().performClick()
        ui.waitUntil(10000) { model.discarded.isEmpty() && model.cards.size == 1 }
        assertEquals("math", model.cards.single().subject)
    }

    @Test fun guessingTwicePromotesOnlyWithinTheCurrentSubject() {
        val day = StudyDays.today()
        fun stamp(ago: Long) = day.minusDays(ago).atTime(13, 0).atZone(StudyDays.zone).toInstant().toEpochMilli()
        val created = Event.create("cs", Body(title = "缓存映射"), stamp(5))
        val wrong = Library.card(listOf(created))!!.answer(false, stamp(3))
        runBlocking { platform.store.merge(model.owner, listOf(created, wrong), true) }
        ui.runOnIdle { model.foreground() }
        ui.waitUntil(10000) { model.cards.size == 1 }
        ui.onNodeWithTag("book:cs:false").performScrollTo().performClick()
        ui.onNodeWithTag("book-more").performClick()
        ui.onNodeWithText("开始到期复习").performClick()
        ui.onNodeWithTag("check-answer").assertIsDisplayed().performClick()
        ui.onNodeWithTag("grade-wrong").assertIsDisplayed().performClick()
        ui.onNodeWithText("确认移入重点本").performClick()
        ui.waitUntil(10000) { model.cards.single().plan.focus }
        val card = model.cards.single()
        assertEquals(day.plusDays(1), card.plan.due)
        assertTrue(Library.book(model.cards, "math", true).isEmpty())
        assertTrue(Library.book(model.cards, "cs", false).isEmpty())
    }
    @Test fun dashboardQueueTracksTheSelectedBookAndRequiresRevealForEachGrade() {
        val at = StudyDays.today().minusDays(2).atStartOfDay(StudyDays.zone).toInstant().toEpochMilli()
        val first = Event.create("math", Body(title = "矩阵", solution = "秩"), at)
        val second = Event.create("english", Body(title = "长难句", solution = "定语从句"), at + 10)
        runBlocking { platform.store.merge(model.owner, listOf(second, first), true) }
        ui.runOnIdle { model.foreground() }
        ui.waitUntil(10000) { model.dueCards.size == 2 }
        ui.onNodeWithTag("start-today").performClick()
        assertEquals(listOf(first.id, second.id), model.queue.map { it.card })
        ui.onNodeWithTag("turn-" + second.id).performClick()
        ui.onNodeWithTag("grade-right").assertDoesNotExist()
        assertEquals("english", model.subject)
        ui.onNodeWithTag("check-answer").performClick()
        ui.onNodeWithText("定语从句").assertExists()
        ui.onNodeWithTag("grade-right").performClick()
        ui.waitUntil(10000) { !model.busy && model.queue.size == 1 }
        assertEquals("math", model.subject)
        ui.onNodeWithTag("grade-right").assertDoesNotExist()
        assertEquals(first.id, model.book.single().id)
        assertEquals(first.id, model.dueCards.single().id)
        assertEquals(List(7) { 0 }, reviewWeek(model.cards, model.today))
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 1), reviewWeek(model.cards, model.today.plusDays(1)))
        ui.onNodeWithTag("review-position").assertTextEquals("2 / 2")
        ui.onNodeWithTag("check-answer").performClick()
        ui.onNodeWithTag("grade-right").performClick()
        ui.waitUntil(10000) { !model.busy && model.queue.isEmpty() }
        ui.onNodeWithTag("review-complete").assertIsDisplayed()
        ui.onNodeWithText("已复习 2 道题 · 今日待办已清空").assertExists()
        ui.onNodeWithText("返回首页").performClick()
        ui.runOnIdle { assertEquals(Page.HOME, model.page) }
    }

    @Test fun todayOpensOneDueCardAndReturnsToTheSortedList() {
        val at = StudyDays.today().minusDays(2).atStartOfDay(StudyDays.zone).toInstant().toEpochMilli()
        val old = Event.create("cs-os", Body(title = "缺页"), at)
        val next = Event.create("english", Body(title = "段意"), at + 10)
        runBlocking { platform.store.merge(model.owner, listOf(next, old), true) }
        ui.runOnIdle { model.foreground() }
        ui.waitUntil(10000) { model.dueCards.size == 2 }
        ui.onNodeWithText("我的错题本").assertIsDisplayed()
        ui.onNodeWithText("知识点库").assertDoesNotExist()
        ui.onNodeWithText("今日待复习").assertDoesNotExist()
        ui.onNodeWithTag("open-today").performClick()
        ui.onNodeWithText("按录入时间", substring = true).assertDoesNotExist()
        assertEquals(listOf(old.id, next.id), model.dueCards.map { it.id })
        ui.onNodeWithTag("today-" + old.id).performClick()
        ui.onNodeWithTag("check-answer").assertIsDisplayed().performClick()
        ui.onNodeWithTag("grade-right").assertIsDisplayed().performClick()
        ui.waitUntil(10000) { model.page == Page.TODAY && model.dueCards.size == 1 }
        ui.onNodeWithTag("today-" + next.id).assertExists()
    }
}
