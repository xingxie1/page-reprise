package app.pagereprise

import app.pagereprise.core.*
import com.google.gson.JsonParser
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReadingWorkflowTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun knowledgeImageChoiceUsesItsOwnPromptAndKeepsManualCorrections() = runBlocking {
        val platform = StudyPlatform(temp.newFolder())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val roles = mutableListOf<ImageRole>()
        val reader = ImageTranscriber { _, _, role, subject ->
            assertEquals("cs-os", subject)
            roles += role
            Transcription("等待其他进程持有的资源。", "死锁的必要条件")
        }
        val bytes = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(50, 32, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val file = InputFile(bytes::inputStream)
        try {
            withContext(Dispatchers.Main) {
                val model = StudyModel(platform, scope, reader)
                suspend fun until(done: () -> Boolean) = withTimeout(10000) { while (!done()) delay(10) }
                until { model.ready }
                assertTrue(model.setReadingKey("test-key-" + newId()))
                model.setAutomaticReading(true, concept = false)
                model.openConcepts()
                model.selectConceptSubject("cs-os")
                model.shared(listOf(file))
                until { !model.busy && model.editor.concept && model.editor.body.pictures.isNotEmpty() }
                assertTrue(roles.isEmpty())
                model.setAutomaticReading(true, concept = true)
                model.shared(listOf(file))
                until { !model.busy && model.readingCount == 0 && roles.isNotEmpty() }
                val hash = model.editor.body.pictures.first()
                assertEquals(listOf(ImageRole.CONCEPT), roles)
                assertEquals("死锁的必要条件", model.editor.body.conceptCue)
                assertTrue(model.editor.body.answers.isEmpty())
                model.setAutomaticReading(false, concept = true)
                assertTrue(model.automaticReadingFor(false))
                assertTrue(model.correctReading(ReadingPage(false, hash), "校对后的笔记"))
                model.saveCard()
                until { !model.busy && model.concepts.size == 1 }
                val note = model.concepts.single()
                assertEquals("校对后的笔记", note.body.reading(false, hash))
                assertTrue(model.cards.isEmpty())
                model.editConcept(note)
                assertEquals(0, model.readingCount)
                assertEquals(1, roles.size)
                model.close()
            }
        } finally { scope.cancel(); platform.store.close() }
    }

    @Test fun requestUsesOneImageRolePromptAndCurrentOfficialModel() {
        val file = temp.newFile().apply { writeBytes(byteArrayOf(1, 2, 3)) }
        var status = 200
        var reason = "stop"
        var role = ImageRole.ANSWER
        var result = """{"markdown":"阅读稿","knowledge_point":"数列极限"}"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("https://api.deepseek.com/chat/completions", request.url.toString())
            assertEquals("Bearer fixture", request.header("Authorization"))
            val payload = JsonParser.parseString(Buffer().also { request.body!!.writeTo(it) }.readUtf8()).asJsonObject
            assertEquals("deepseek-flash", payload["model"].asString)
            assertEquals("json_object", payload.getAsJsonObject("response_format")["type"].asString)
            val messages = payload.getAsJsonArray("messages")
            assertEquals(2, messages.size())
            assertTrue(messages[0].asJsonObject["content"].asString.contains("〔待核对〕"))
            val parts = messages[1].asJsonObject.getAsJsonArray("content")
            assertEquals(2, parts.size())
            if (role == ImageRole.CONCEPT) {
                assertEquals(ReadingPrompts.concept, messages[0].asJsonObject["content"].asString)
                assertTrue(parts[0].asJsonObject["text"].asString.contains("知识点笔记"))
                assertTrue(parts[0].asJsonObject["text"].asString.contains("数学"))
            } else assertTrue(parts[0].asJsonObject["text"].asString.contains("参考答案"))
            val image = parts[1].asJsonObject.getAsJsonObject("image_url")
            assertEquals("data:image/jpeg;base64,AQID", image["url"].asString)
            assertEquals("original", image["detail"].asString)
            val choices = listOf(mapOf("finish_reason" to reason, "message" to mapOf("content" to result, "reasoning_content" to "discard")))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("test")
                .body(Codec.json.toJson(mapOf("choices" to choices)).toResponseBody()).build()
        }.build()
        fun read() = runBlocking { DeepSeekReader(client).transcribe("fixture", file, role, "math") }
        assertEquals(Transcription("阅读稿", "数列极限"), read())
        role = ImageRole.CONCEPT
        assertEquals(Transcription("阅读稿", "数列极限"), read())
        for (point in listOf("null", "[]", "\"未知\"", "\"" + "过长".repeat(30) + "\"")) {
            result = """{"markdown":"保留原文","knowledge_point":""" + point + "}"
            assertEquals(Transcription("保留原文"), read())
        }
        result = """{"knowledge_point":"数列极限"}"""
        assertThrows(IllegalStateException::class.java) { read() }
        reason = "length"
        assertTrue(assertThrows(IllegalStateException::class.java) { read() }.message!!.contains("完整"))
        status = 402
        assertTrue(assertThrows(IllegalStateException::class.java) { read() }.message!!.contains("余额"))
        assertFalse(ReadingPrompts.page(false, "cs-ds").contains("誊写本图已有的参考答案"))
        assertTrue(renderableFormula("""\int_0^1 \frac{x}{2}\,dx"""))
        assertNotNull(formulaImage("""\int_0^1 \frac{x}{2}\,dx""", 18f, -1))
    }

    @Test fun failedOrCancelledPagesStayEditableAndNeverRequeueOnOpen() = runBlocking {
        val platform = StudyPlatform(temp.newFolder("skip"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var calls = 0
        val reader = ImageTranscriber { _, _, _, _ ->
            calls++
            if (calls == 1) throw IllegalStateException("余额不足")
            awaitCancellation()
        }
        val bytes = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(12, 10, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        try {
            withContext(Dispatchers.Main) {
                val model = StudyModel(platform, scope, reader)
                suspend fun until(ok: () -> Boolean) = withTimeout(10000) { while (!ok()) delay(10) }
                until { model.ready }
                model.newEditor("english")
                model.importImages(listOf(InputFile(bytes::inputStream)), false)
                until { !model.busy }
                val target = ReadingPage(false, model.editor.body.pictures.single())
                assertEquals(0, calls)
                model.setReadingKey("synthetic-device-key")
                model.setAutomaticReading(true)
                assertEquals(0, calls)
                model.recognize(target)
                until { model.readingError(target) == "余额不足" }
                model.recognize(target)
                until { calls == 2 }
                model.saveCard()
                model.stopReading()
                until { !model.busy && model.cards.size == 1 }
                val card = model.cards.single()
                assertTrue(model.media.file(target.hash).isFile)
                assertNull(card.body.reading(false, target.hash))
                model.editCard(card)
                assertEquals(2, calls)
                model.recognize(target)
                until { calls == 3 }
                model.correctReading(target, "手工转写")
                model.saveCard()
                until { !model.busy }
                assertEquals("手工转写", model.cards.single().body.reading(false, target.hash))
                model.close()
            }
        } finally { scope.cancel(); platform.store.close() }
    }

    @Test fun personalKeyOnlyTranscribesImportedPagesAndSaveWaitsForBothSides() = runBlocking {
        val platform = StudyPlatform(temp.newFolder("record"))
        val other = StudyPlatform(temp.newFolder("read"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var gate = CompletableDeferred<Unit>()
        val roles = mutableListOf<Boolean>()
        val fakeKey = "local-test-" + newId()
        val reader = ImageTranscriber { key, image, role, _ ->
            val answer = role == ImageRole.ANSWER
            assertEquals(fakeKey, key)
            assertTrue(image.isFile)
            roles.add(answer)
            gate.await()
            if (answer) Transcription("答案原文", "极限运算") else Transcription("题面原文", "数列极限")
        }
        val bytes = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val image = InputFile(bytes::inputStream)
        try {
            withContext(Dispatchers.Main) {
                val model = StudyModel(platform, scope, reader)
                suspend fun until(ok: () -> Boolean) = withTimeout(10000) { while (!ok()) delay(15) }
                until { model.ready }
                model.setReadingKey(fakeKey)
                model.setAutomaticReading(true)
                assertFalse(platform.directory.walk().filter { it.extension == "dpapi" }.single().readBytes().toString(Charsets.ISO_8859_1).contains(fakeKey))
                assertNull(platform.vault.readingKey("another-account"))
                model.newEditor("math")
                model.importImages(listOf(image, image), false)
                until { !model.busy && roles == listOf(false) }
                model.shared(listOf(image))
                until { !model.busy && model.readingCount == 2 }
                model.saveCard()
                assertTrue(model.busy)
                gate.complete(Unit)
                until { !model.busy && model.cards.size == 1 }
                val card = model.cards.single()
                val hash = card.body.pictures.first()
                assertEquals(listOf(false, true), roles)
                assertEquals("题面原文", card.body.reading(false, hash))
                assertEquals("答案原文", card.body.reading(true, hash))
                assertEquals("第 001 题 · 数列极限", card.label)
                val event = Codec.decode(platform.store.dao.entries(model.owner).single().payload)
                assertFalse(Codec.encode(event).contains(fakeKey))
                val older = event.copy(body = event.body!!.copy(knowledge = null))
                other.store.merge(model.owner, listOf(older), true)
                other.store.merge(model.owner, listOf(event, older, event), false)
                val cached = other.store.dao.entries(model.owner).single()
                assertTrue(cached.pending)
                assertEquals(event, Codec.decode(cached.payload))
                assertEquals(card.label, Library.project(listOf(Codec.decode(cached.payload))).single().label)
                assertNull(other.vault.readingKey(model.owner))
                model.editCard(card)
                assertEquals(0, model.readingCount)
                assertTrue(model.correctReading(ReadingPage(false, hash), "人工校对"))
                model.setAutomaticReading(false)
                // Simulate an already transcribed 0.5.1 card and a manual title typed during a backfill.
                model.change(model.editor.body.copy(knowledge = null))
                gate = CompletableDeferred()
                model.recognize(ReadingPage(false, hash), topicOnly = true)
                until { roles.size == 3 }
                model.change(model.editor.body.withManualTopic("夹逼准则"))
                gate.complete(Unit)
                model.saveCard()
                until { !model.busy }
                val saved = model.cards.single()
                assertEquals("人工校对", saved.body.reading(false, hash))
                assertEquals("数列极限", saved.body.suggestedTopic)
                assertEquals("第 001 题 · 夹逼准则", saved.label)
                assertEquals(listOf(false, true, false), roles)
                model.setReadingKey(null)
                assertNull(platform.vault.readingKey(model.owner))
                model.close()
            }
        } finally { scope.cancel(); platform.store.close(); other.store.close() }
    }

    @Test fun imageOnlyIsRememberedAndNeverBackfillsWhenEnabledAgain() = runBlocking {
        val platform = StudyPlatform(temp.newFolder("choice"))
        val owner = "local:" + newId()
        platform.prefs.putString("guest", owner)
        platform.vault.saveReadingKey(owner, "fixture-existing-key")
        val roles = mutableListOf<Boolean>()
        val wait = CompletableDeferred<Unit>()
        val reader = ImageTranscriber { _, _, role, _ -> roles.add(role == ImageRole.ANSWER); wait.await(); Transcription("已识别", "图的遍历") }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        fun image(color: Int): InputFile {
            val bitmap = BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB).apply { setRGB(12, 15, color) }
            val bytes = ByteArrayOutputStream().also { ImageIO.write(bitmap, "png", it) }.toByteArray()
            return InputFile(bytes::inputStream)
        }
        try {
            withContext(Dispatchers.Main) {
                suspend fun until(ok: () -> Boolean) = withTimeout(10000) { while (!ok()) delay(10) }
                val upgraded = StudyModel(platform, scope, reader)
                until { upgraded.ready }
                assertTrue(upgraded.automaticReading)
                upgraded.setAutomaticReading(false)
                upgraded.close()
                val model = StudyModel(platform, scope, reader)
                until { model.ready }
                assertFalse(model.automaticReading)
                assertTrue(model.hasReadingKey)
                model.newEditor("math")
                model.importImages(listOf(image(1)), false)
                until { !model.busy }
                model.shared(listOf(image(2)))
                until { !model.busy }
                model.cropPhoto(true, 0, listOf(0f, 0f, .8f, .8f))
                until { !model.busy }
                model.movePhoto(true, 0)
                assertEquals(0, roles.size)
                model.setAutomaticReading(true)
                assertEquals(0, model.readingCount)
                model.shared(listOf(image(3), image(0xffffff)))
                until { !model.busy && roles.size == 1 }
                model.setAutomaticReading(false)
                assertEquals(0, model.readingCount)
                wait.complete(Unit)
                val target = ReadingPage(false, model.editor.body.pictures.first())
                model.recognize(target)
                until { model.readingCount == 0 }
                assertEquals(listOf(true, false), roles)
                assertEquals("已识别", model.editor.body.reading(false, target.hash))
                assertTrue(model.editor.body.readings!!.answers.isEmpty())
                model.setReadingKey("fixture-replacement-key")
                assertFalse(model.automaticReading)
                model.close()
            }
        } finally { scope.cancel(); platform.store.close() }
    }
}
