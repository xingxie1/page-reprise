package app.pagereprise

import android.app.Activity
import android.app.Instrumentation
import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class AlbumImportTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun bothImageButtonsUseThePhotoPickerAndKeepTheSelectedOrder() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val activity = ui.activity
        val resolver = activity.contentResolver
        val launch = AlbumPicker().createIntent(activity, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        assertEquals("image/*", launch.type)
        if (Build.VERSION.SDK_INT >= 35) {
            assertEquals(MediaStore.ACTION_PICK_IMAGES, launch.action)
            assertEquals(MediaStore.PICK_IMAGES_TAB_ALBUMS, launch.getIntExtra(MediaStore.EXTRA_PICK_IMAGES_LAUNCH_TAB, -1))
            assertTrue(launch.getBooleanExtra(MediaStore.EXTRA_PICK_IMAGES_IN_ORDER, false))
        } else if (launch.action == Intent.ACTION_OPEN_DOCUMENT) {
            assertNull(Intent(Intent.ACTION_PICK).setType("image/*").resolveActivity(activity.packageManager))
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val match = IntentFilter(requireNotNull(launch.action)).apply {
            addDataType("image/*")
            launch.categories.orEmpty().forEach(::addCategory)
        }
        val images = mutableListOf<Uri>()
        fun image(color: Int): Uri {
            val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "album-" + System.nanoTime() + ".png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PageRepriseTest")
            }))
            images.add(uri)
            val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(color)
                requireNotNull(resolver.openOutputStream(uri)).use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally { bitmap.recycle() }
            return uri
        }
        fun select(button: String, data: Intent?, received: () -> Boolean) {
            val result = Instrumentation.ActivityResult(if (data == null) Activity.RESULT_CANCELED else Activity.RESULT_OK, data)
            val monitor = instrumentation.addMonitor(match, result, true)
            try {
                ui.onNodeWithText(button).performScrollTo().performClick()
                ui.waitUntil(10000) { monitor.hits == 1 && received() }
            } finally { instrumentation.removeMonitor(monitor) }
        }
        try {
            val first = image(android.graphics.Color.BLUE)
            val second = image(android.graphics.Color.GREEN)
            ui.onNodeWithTag("new-card").performClick()
            val model = activity.model
            val narrow = activity.resources.configuration.screenWidthDp < 700
            fun studyMenu() {
                if (narrow) ui.onNodeWithTag("concept-more").performClick()
            }
            val stem = Intent().apply {
                clipData = ClipData.newUri(resolver, "题干", first).apply { addItem(ClipData.Item(second)) }
            }
            val question = ui.onNodeWithText("添加题干图").getUnclippedBoundsInRoot()
            val answer = ui.onNodeWithText("添加答案图").getUnclippedBoundsInRoot()
            if (narrow) assertTrue(question.bottom < answer.top) else assertTrue(question.right < answer.left)
            val save = ui.onNodeWithTag("save-card").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            select("添加题干图", stem) { model.editor.body.pictures.size == 2 && !model.busy }
            if (narrow) {
                val add = ui.onNodeWithTag("import-answer").getUnclippedBoundsInRoot()
                val field = ui.onNodeWithTag("question-text").getUnclippedBoundsInRoot()
                assertTrue(add.bottom < field.top)
            }
            val pictures = model.editor.body.pictures
            assertNotEquals(pictures[0], pictures[1])
            select("添加答案图", Intent().setData(second)) { model.editor.body.answers.size == 1 && !model.busy }
            assertEquals(listOf(pictures[1]), model.editor.body.answers)
            select("继续添加", null) { !model.busy }
            assertEquals(save, ui.onNodeWithTag("save-card").assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
            assertEquals(pictures, model.editor.body.pictures)
            assertEquals(1, model.editor.body.answers.size)
            ui.runOnIdle { model.home() }
            ui.onNodeWithTag("open-concepts").performClick()
            ui.onNodeWithText("知识点复习").assertDoesNotExist()
            ui.onNodeWithTag("concept-more").performClick()
            ui.onNodeWithTag("concept-scope").performClick()
            ui.onNodeWithTag("concept-scope:all").assertIsSelected()
            ui.onNodeWithTag("concept-scope:cs-net").performClick()
            ui.onNodeWithTag("concept-more").performClick()
            ui.onNodeWithTag("new-concept").performClick()
            ui.onNodeWithTag("auto-transcribe-concept").assertIsOff()
            select("添加知识点图片", stem) { model.editor.body.pictures.size == 2 && !model.busy }
            assertEquals(pictures, model.editor.body.pictures)
            assertTrue(model.editor.body.answers.isEmpty())
            ui.onNodeWithTag("concept-cue").performScrollTo().performTextInput("滑动窗口的用途")
            val id = model.editor.draft
            val cardsBefore = model.cards
            ui.onNodeWithTag("save-card").assertIsDisplayed().performClick()
            ui.waitUntil(10000) { !model.busy && model.concepts.any { it.id == id } }
            ui.waitUntil(10000) { model.conceptDraw != null && model.page == Page.CONCEPT_REVIEW }
            val picked = model.concepts.first { it.id == model.conceptDraw?.concept }
            assertEquals("cs-net", picked.subject)
            if (narrow) {
                ui.onNodeWithText("记住").assertDoesNotExist()
                ui.onNodeWithText("忘记").assertDoesNotExist()
                ui.onNodeWithTag("open-library").assertDoesNotExist()
                ui.onNodeWithTag("new-concept").assertDoesNotExist()
                ui.onNodeWithTag("new-card").assertDoesNotExist()
            }
            ui.onNodeWithText("显示内容").assertIsDisplayed().performClick()
            val draw = requireNotNull(model.conceptDraw).id
            ui.onNodeWithTag("concept-library").assertDoesNotExist()
            if (!narrow) {
                ui.onNodeWithTag("concept-directory").performClick()
                ui.onNodeWithTag("concept-library").assertIsDisplayed()
                ui.onNodeWithTag("concept-directory").performClick()
                ui.onNodeWithTag("concept-library").assertDoesNotExist()
            }
            studyMenu()
            ui.onNodeWithTag("open-library").performClick()
            ui.onNodeWithTag("concept-library").assertIsDisplayed()
            ui.onNodeWithTag("concept-study-card").assertDoesNotExist()
            ui.onNodeWithText("‹ 返回").performClick()
            assertEquals(draw, model.conceptDraw?.id)
            assertTrue(model.conceptRevealed)
            ui.onNodeWithText("忘记").performClick()
            ui.waitUntil(10000) { !model.busy && model.concepts.first { it.id == picked.id }.forgotten == picked.forgotten + 1 }
            for (expectedWeight in listOf(4.0, 2.0, 1.0, 0.75, 0.5)) {
                val graded = ui.runOnIdle { requireNotNull(model.conceptDraw).id }
                ui.onNodeWithText("再抽一条").assertIsEnabled().performClick()
                ui.waitUntil(10000) { model.conceptDraw?.let { it.id != graded && it.remembered == null } == true }
                ui.onNodeWithText("记住").assertDoesNotExist()
                ui.onNodeWithText("显示内容").performClick()
                ui.onNodeWithText("记住").assertIsEnabled().performClick()
                ui.waitUntil(10000) { !model.busy && model.conceptDraw?.remembered == true }
                assertEquals(expectedWeight, model.concepts.single { it.id == picked.id }.baseWeight, 0.0)
            }
            ui.onNodeWithTag("concept-more").performClick()
            ui.onNodeWithTag("concept-scope").performClick()
            ui.onNodeWithTag("concept-scope:cs-net").assertIsSelected()
            ui.onNodeWithTag("concept-scope:all").performClick()
            ui.onNodeWithTag("concept-scope").assertDoesNotExist()
            assertNull(model.conceptSubject)
            assertEquals(cardsBefore, model.cards)
        } finally { images.forEach { resolver.delete(it, null, null) } }
    }
}
