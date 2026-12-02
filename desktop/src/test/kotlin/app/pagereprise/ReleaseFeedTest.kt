package app.pagereprise

import app.pagereprise.core.*
import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import com.sun.net.httpserver.HttpServer
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class ReleaseFeedTest {
    @get:Rule val tmp = TemporaryFolder()
    private val bytes = ByteArray(64000) { (it % 251).toByte() }
    private val asset = ReleaseFile("PageReprise-0.4.0.apk", bytes.size.toLong(), digest(bytes))
    private val release = Release("0.4.0", 5, asset, asset.copy(name = "PageReprise-0.4.0-Windows-x64.exe"))
    private lateinit var server: HttpServer
    private lateinit var feed: ReleaseFeed

    @Before fun open() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        feed = ReleaseFeed("http://127.0.0.1:" + server.address.port) {
            check(it.contentEquals("fixture".toByteArray()))
            release
        }
        server.createContext("/latest/download/PageReprise-update.json") { request ->
            val data = "fixture".toByteArray()
            request.sendResponseHeaders(200, data.size.toLong())
            request.responseBody.use { it.write(data) }
        }
        server.start()
    }

    @After fun close() { server.stop(0) }

    @Test fun oneSettingsTapDuringAnAutomaticCheckAndOneTapAfterCancellationUseTheSameDownload() {
        val directory = tmp.newFolder()
        val checked = CountDownLatch(1)
        val continueCheck = CountDownLatch(1)
        val manifests = AtomicInteger()
        val downloads = AtomicInteger()
        val installs = AtomicInteger()
        val fixture = ReleaseFeed("http://127.0.0.1:" + server.address.port) {
            manifests.incrementAndGet()
            checked.countDown()
            check(continueCheck.await(8, TimeUnit.SECONDS))
            release
        }
        server.createContext("/download/v0.4.0/" + asset.name) { response ->
            downloads.incrementAndGet()
            response.sendResponseHeaders(200, bytes.size.toLong())
            response.responseBody.use { it.write(bytes) }
        }
        // Simulate a previous interrupted handoff. A deliberate tap must override its cooldown.
        File(directory, "last-install").writeText(release.version)
        val job = SupervisorJob()
        val state = AppUpdates("0.3.0", Edition.ANDROID, directory, CoroutineScope(job + Dispatchers.Main), 1, fixture)
        try {
            runBlocking {
                withContext(Dispatchers.Main) { state.foreground() }
                assertTrue(checked.await(8, TimeUnit.SECONDS))
                withContext(Dispatchers.Main) { state.check() }
                continueCheck.countDown()
                withContext(Dispatchers.Main) {
                    withTimeout(8000) { while (state.prepared == null) delay(10) }
                    assertTrue("The first tap must survive the in-flight check", state.autoInstall)
                    assertFalse(state.canRequest)
                    assertEquals("准备安装", state.actionLabel)
                    repeat(2) { state.begin { installs.incrementAndGet() } }
                    withTimeout(8000) { while (installs.get() == 0) delay(10) }
                    state.finished("已取消")
                    assertEquals("重试安装", state.actionLabel)
                    assertTrue(state.canRequest)
                    state.background()
                    state.foreground()
                    state.check()
                    assertTrue("A verified package is ready immediately, even offline", state.autoInstall)
                    repeat(2) { state.begin { installs.incrementAndGet() } }
                    withTimeout(8000) { while (installs.get() < 2) delay(10) }
                }
            }
            assertEquals(1, manifests.get())
            assertEquals(1, downloads.get())
            assertEquals(2, installs.get())
        } finally { continueCheck.countDown(); runBlocking { job.cancelAndJoin() } }
    }

    @Test fun settingsCanInstallAfterRestartWithoutNetworkOnlyWithAValidCachedManifestAndBinary() {
        val dir = tmp.newFolder()
        server.createContext("/download/v0.4.0/" + asset.name) { response ->
            response.sendResponseHeaders(200, bytes.size.toLong())
            response.responseBody.use { it.write(bytes) }
        }
        val prepared = feed.prepare(feed.manifest(), Edition.ANDROID, dir) {}
        assertTrue(prepared.asset.matches(prepared.file))
        val offline = ReleaseFeed("http://127.0.0.1:1") { data ->
            require(data.contentEquals("fixture".toByteArray()))
            release
        }
        val job = SupervisorJob()
        try {
            val state = AppUpdates("0.3.0", Edition.ANDROID, dir, CoroutineScope(job + Dispatchers.Main), 1, offline)
            runBlocking(Dispatchers.Main) {
                state.check()
                withTimeout(5000) { while (state.checking) delay(10) }
                assertTrue(state.autoInstall)
                assertFalse(state.canRequest)
                val handedOff = CompletableDeferred<PreparedUpdate>()
                state.begin { handedOff.complete(it) }
                assertEquals(prepared, withTimeout(5000) { handedOff.await() })
            }
            File(dir, "prepared.json").writeText("unverified")
            assertNull(offline.cached(dir, Edition.ANDROID))
            File(dir, "prepared.json").writeText("fixture")
            prepared.file.writeBytes(ByteArray(bytes.size))
            assertNull(offline.cached(dir, Edition.ANDROID))
        } finally { runBlocking { job.cancelAndJoin() } }
    }

    @Test fun resumesDownloadsChecksSignedHashAndReusesOnlyVerifiedCache() {
        val calls = AtomicInteger()
        server.createContext("/download/v0.4.0/" + asset.name) { request ->
            calls.incrementAndGet()
            val start = request.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            if (start > 0) request.responseHeaders.set("Content-Range", "bytes " + start + "-" + (bytes.size - 1) + "/" + bytes.size)
            request.sendResponseHeaders(if (start > 0) 206 else 200, (bytes.size - start).toLong())
            request.responseBody.use { it.write(bytes, start, bytes.size - start) }
        }
        val dir = tmp.newFolder()
        val part = File(dir, asset.name + ".part")
        part.writeBytes(bytes.copyOf(9093))
        assertEquals(release, feed.latest())
        val prepared = feed.download(release, Edition.ANDROID, dir) {}
        assertTrue(asset.matches(prepared.file))
        assertFalse(part.exists())
        feed.download(release, Edition.ANDROID, dir) {}
        assertEquals(1, calls.get())
        prepared.file.writeBytes(ByteArray(bytes.size))
        feed.download(release, Edition.ANDROID, dir) {}
        assertEquals(2, calls.get())
        assertTrue(asset.matches(prepared.file))
    }

    @Test fun discardsSameSizeCorruptedDownloadAndCanRetryAfterRangeRefusal() {
        val dir = tmp.newFolder()
        File(dir, asset.name + ".part").writeBytes(bytes.copyOf(300))
        val good = AtomicInteger()
        server.createContext("/download/v0.4.0/" + asset.name) { request ->
            if (request.requestHeaders.getFirst("Range") != null) {
                request.sendResponseHeaders(416, -1)
                request.close()
            } else {
                request.sendResponseHeaders(200, bytes.size.toLong())
                request.responseBody.use { it.write(if (good.get() == 0) ByteArray(bytes.size) else bytes) }
            }
        }
        assertThrows(IOException::class.java) { feed.download(release, Edition.ANDROID, dir) {} }
        assertFalse(File(dir, asset.name).exists())
        good.set(1)
        assertTrue(asset.matches(feed.download(release, Edition.ANDROID, dir) {}.file))
    }
}
