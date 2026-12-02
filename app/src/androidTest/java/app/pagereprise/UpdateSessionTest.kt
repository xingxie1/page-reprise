package app.pagereprise

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.pagereprise.core.Edition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class UpdateSessionTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun closingOrReplayingAConfirmationLeavesTheOriginalSystemSessionInCharge() {
        val activity = ui.activity
        val installer = activity.packageManager.packageInstaller
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply { setAppPackageName(activity.packageName) })
        val prefs = activity.getSharedPreferences("update-session", Context.MODE_PRIVATE)
        val job = SupervisorJob()
        val updates = AppUpdates("0.1.0", Edition.ANDROID, File(activity.cacheDir, "session-test"),
            CoroutineScope(job + Dispatchers.Main.immediate))
        val action = activity.packageName + ".TEST_CONFIRM_INSTALL"
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Some system UIs immediately finish their Activity while a scanner still owns the install.
        val monitor = instrumentation.addMonitor(IntentFilter(action), Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true)
        val receiver = UpdateResultReceiver()
        fun report(status: Int, session: Int = id) = receiver.onReceive(activity, Intent()
            .putExtra(PackageInstaller.EXTRA_SESSION_ID, session).putExtra(PackageInstaller.EXTRA_STATUS, status)
            .putExtra(Intent.EXTRA_INTENT, Intent(action)))
        try {
            assertTrue(prefs.edit().putInt("session", id).commit())
            ui.runOnUiThread {
                updates.awaitingSystemInstall()
                updates.foreground()
                activity.setContent { ObserveInstallSession(updates) }
                report(PackageInstaller.STATUS_PENDING_USER_ACTION)
            }
            ui.waitUntil(8000) { monitor.hits == 1 }
            ui.runOnIdle { assertTrue(updates.installing); updates.background() }
            ui.runOnIdle { report(PackageInstaller.STATUS_PENDING_USER_ACTION) }
            ui.runOnIdle { updates.foreground() }
            ui.runOnIdle {
                assertEquals(1, monitor.hits)
                assertEquals(id, prefs.getInt("session", -1))
                assertTrue(updates.installing)
                report(PackageInstaller.STATUS_FAILURE_ABORTED, id + 1)
            }
            ui.runOnIdle { assertTrue(updates.installing); report(PackageInstaller.STATUS_FAILURE_ABORTED) }
            ui.waitUntil(8000) { !updates.installing }
            assertTrue(updates.retryAvailable)
            assertEquals(-1, prefs.getInt("session", -1))
        } finally {
            instrumentation.removeMonitor(monitor)
            job.cancel()
            prefs.edit().clear().commit()
            installer.abandonSession(id)
        }
    }
}
