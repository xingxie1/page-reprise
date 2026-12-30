package app.pagereprise

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.net.ssl.SSLHandshakeException

class DesktopSyncStatusTest {
    @get:Rule val ui = createComposeRule()
    @get:Rule val temp = TemporaryFolder()

    @Test fun failedRefreshOverridesOldSuccessWithoutChangingLastSync() {
        val platform = StudyPlatform(temp.newFolder())
        // The invalid URL fails before the client can make a network request.
        val session = Session("invalid://test", "test", "test@example.invalid", "fixture", "", "", 0)
        val lastSuccess = 1_780_000_000_000L
        platform.vault.write(session)
        platform.prefs.putLong("synced:" + session.owner, lastSuccess)
        val job = SupervisorJob()
        val model = StudyModel(platform, CoroutineScope(job + Dispatchers.Main))
        try {
            ui.setContent { Box(Modifier.requiredSize(1140.dp, 800.dp)) { RepriseApp(model) } }
            ui.waitUntil(10000) { model.ready }
            ui.runOnIdle { model.sync() }
            ui.waitUntil(10000) { !model.syncing && model.syncFailed }
            assertEquals(lastSuccess, model.lastSync)
            ui.onNodeWithText("已同步").assertDoesNotExist()
            ui.onNodeWithText("同步失败").assertIsDisplayed()
            ui.onNodeWithTag("sync-error").performScrollTo().performClick()
            ui.onNodeWithText("上次成功同步", substring = true).assertIsDisplayed()
            ui.onNodeWithText("同步失败 · ", substring = true).assertIsDisplayed()
        } finally {
            model.close()
            runBlocking { job.cancelAndJoin() }
            platform.store.close()
        }
    }

    @Test fun handshakeErrorExplainsWhatToCheck() {
        val message = syncFailureMessage(SSLHandshakeException("Remote host terminated the handshake"))
        assertTrue(message.contains("同步失败") && message.contains("系统代理"))
        assertFalse(message.contains("Remote host"))
    }
}
