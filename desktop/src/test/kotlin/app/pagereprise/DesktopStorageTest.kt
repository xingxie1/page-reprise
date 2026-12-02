package app.pagereprise

import app.pagereprise.core.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

class DesktopStorageTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun portableBackupRetainsBothPicturesHistoryAndOwnershipAcrossInstallations() = runBlocking {
        val source = StudyPlatform(temp.newFolder("source"))
        val target = StudyPlatform(temp.newFolder("destination"))
        val account = "project:account"
        val zip = temp.newFile("backup.zip")
        try {
            val media = source.media(account)
            val transparent = BufferedImage(80, 40, BufferedImage.TYPE_INT_ARGB)
            transparent.setRGB(30, 20, 0xff007744.toInt())
            val bytes = ByteArrayOutputStream().apply { ImageIO.write(transparent, "png", this) }.toByteArray()
            val question = media.import(InputFile { bytes.inputStream() })
            val answer = media.crop(question, 0f, .5f, 1f, 1f)
            assertEquals(20, ImageIO.read(media.file(answer)).height)
            assertEquals(0xFFFFFF, ImageIO.read(media.file(question)).getRGB(0, 0) and 0xFFFFFF)
            val at = System.currentTimeMillis() - 4 * 86_400_000L
            val created = Event.create("math", Body(title = "积分", pictures = listOf(question), answers = listOf(answer)), at)
            val missed = Library.card(listOf(created))!!.answer(false, at + 2 * 86_400_000L)
            val events = listOf(created, missed)
            source.store.merge(account, events, true)
            writeAtomically(zip) { Backup.write(it, account, events) { hash -> media.file(hash).inputStream() } }
            assertTrue(runCatching { Backup.preview(zip.inputStream(), "other", target.cacheDir) }.isFailure)
            Backup.preview(zip.inputStream(), account, target.cacheDir).use { restored ->
                repeat(2) { target.store.importWithImages(account, restored.index.events) { File(restored.directory, it).inputStream() } }
            }
            val received = target.store.dao.entries(account).map { Codec.decode(it.payload) }
            assertEquals(Library.card(events), Library.card(received))
            assertArrayEquals(media.file(question).readBytes(), target.media(account).file(question).readBytes())
            assertTrue(target.store.dao.entries("other").isEmpty())
        } finally { source.store.close(); target.store.close() }
        Store(target.directory).use { reopened -> assertEquals(2, reopened.dao.entries(account).size) }
    }

    @Test fun pastDeadlineAndRetriesCannotResurrectTheCardOrItsPictures() = runBlocking {
        val dir = temp.newFolder()
        val guest = "local:" + newId()
        val media = Media(dir, guest)
        val raw = "image bytes".toByteArray()
        val hash = digest(raw)
        media.accept(hash, raw.inputStream())
        val created = Event.create("english", Body(pictures = listOf(hash)))
        val trashed = Library.card(listOf(created))!!.trash()
        val end = trashed.at + TRASH_LIFETIME
        Store(dir).use { store ->
            store.merge(guest, listOf(created, trashed), true)
            assertEquals(end, store.maintain(guest, end - 1))
            assertTrue(media.file(hash).exists())
            store.maintain(guest, end)
            store.importWithImages(guest, listOf(created)) { error("Expired images should never be requested") }
            assertEquals(Kind.PURGE, Codec.decode(store.dao.item(guest, created.id).single().payload).kind)
            assertFalse(media.file(hash).exists())
        }
    }

    @Test fun concurrentWritesAndFailedRestoreLeaveConsistentData() = runBlocking {
        val owner = "local:" + newId()
        val missing = digest("missing".toByteArray())
        val broken = Event.create("math", Body(pictures = listOf(missing)))
        val item = Event.create("cs", Body(title = "调度"))
        Store(temp.newFolder()).use { store ->
            assertTrue(runCatching { store.importWithImages(owner, listOf(broken)) { error("Interrupted") } }.isFailure)
            assertTrue(store.dao.entries(owner).isEmpty())
            coroutineScope { repeat(8) { launch(Dispatchers.Default) { store.merge(owner, listOf(item), true) } } }
            assertEquals(1, store.dao.entries(owner).size)
            store.dao.sent(owner, listOf(item.id))
            assertFalse(store.dao.entries(owner).single().pending)
        }
    }

    @Test fun conceptBackupMergesAcrossInstallationsAndKeepsAPhotoAfterAQuestionExpires() = runBlocking {
        val source = StudyPlatform(temp.newFolder())
        val target = StudyPlatform(temp.newFolder())
        val owner = "local:" + newId()
        val raw = "shared image".toByteArray()
        val hash = digest(raw)
        try {
            source.media(owner).accept(hash, raw.inputStream())
            val root = Concepts.create("cs-os", Body(pictures = listOf(hash)).withReading(false, hash, "定义").withSuggestedTopic(false, hash, "死锁"))
            val note = Concepts.concept(listOf(root))!!
            val rated = note.rate(newId(), false)
            val question = Event.create("math", Body(pictures = listOf(hash)))
            val mark = Library.card(listOf(question))!!.trash()
            source.store.merge(owner, listOf(root, rated, question, mark), true)
            source.store.maintain(owner, mark.at + TRASH_LIFETIME)
            assertTrue(source.media(owner).file(hash).isFile)
            val events = source.store.dao.entries(owner).map { Codec.decode(it.payload) }
            val zip = ByteArrayOutputStream()
            Backup.write(zip, owner, events) { source.media(owner).file(it).inputStream() }
            Backup.preview(zip.toByteArray().inputStream(), owner, target.cacheDir).use { staged ->
                assertEquals(5, staged.index.version)
                repeat(2) { target.store.importWithImages(owner, staged.index.events) { staged.directory.resolve(it).inputStream() } }
            }
            val restored = target.store.dao.entries(owner).map { Codec.decode(it.payload) }
            val copy = Concepts.project(restored).single()
            assertEquals(Concepts.project(events), listOf(copy))
            assertEquals("死锁", copy.cue)
            assertEquals(1, copy.forgotten)
            assertTrue(Library.project(restored).isEmpty())
            assertArrayEquals(raw, target.media(owner).file(hash).readBytes())
            val deleted = copy.trash()
            source.store.merge(owner, listOf(deleted), true)
            val trashZip = ByteArrayOutputStream()
            Backup.write(trashZip, owner, source.store.dao.entries(owner).map { Codec.decode(it.payload) }) {
                source.media(owner).file(it).inputStream()
            }
            Backup.preview(trashZip.toByteArray().inputStream(), owner, target.cacheDir).use { staged ->
                repeat(2) { target.store.importWithImages(owner, staged.index.events) { staged.directory.resolve(it).inputStream() } }
            }
            val trashed = Concepts.project(target.store.dao.entries(owner).map { Codec.decode(it.payload) }).single()
            assertTrue(trashed.trashed)
            assertEquals(1, trashed.forgotten)
            val expired = deleted.at + TRASH_LIFETIME
            assertEquals(expired, target.store.maintain(owner, expired - 1))
            target.store.maintain(owner, expired)
            target.store.importWithImages(owner, restored) { error("An expired concept cannot restore its old images") }
            assertTrue(Concepts.project(target.store.dao.entries(owner).map { Codec.decode(it.payload) }).isEmpty())
            assertFalse(target.media(owner).file(hash).exists())
        } finally { source.store.close(); target.store.close() }
    }

    @Test fun desktopSessionSurvivesRestartUnderCurrentWindowsUser() {
        val path = File(temp.newFolder(), "session.dpapi")
        val session = Session("https://example.test", "public-key", "test@example.test", newId(), "sample-access", "sample-refresh", 123)
        Vault(path).write(session)
        assertFalse(String(path.readBytes(), Charsets.ISO_8859_1).contains("sample-refresh"))
        assertEquals(session, Vault(path).read())
        Vault(path).write(null)
        assertNull(Vault(path).read())
    }

    @Test fun versionTwoDraftsRemainInTheQuestionBookAfterUpgrade() = runBlocking {
        val directory = temp.newFolder()
        Class.forName("org.sqlite.JDBC")
        java.sql.DriverManager.getConnection("jdbc:sqlite:" + File(directory, "circulation.db").absolutePath).use { db ->
            db.createStatement().use {
                it.execute("CREATE TABLE drafts(owner TEXT NOT NULL, draftId TEXT NOT NULL, subject TEXT NOT NULL, bodyJson TEXT NOT NULL, savedAt INTEGER NOT NULL, PRIMARY KEY(owner,draftId))")
                it.execute("INSERT INTO drafts VALUES('owner','old','math','{}',1)")
                it.execute("PRAGMA user_version=2")
            }
        }
        Store(directory).use { store ->
            assertFalse(store.dao.drafts("owner").single().concept)
            store.dao.saveDraft(Draft("owner", "new", "math", "{}", 2, concept = true))
        }
        Store(directory).use { store ->
            assertEquals(listOf(true, false), store.dao.drafts("owner").map { it.concept })
        }
    }
}
