package app.pagereprise

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

private data class InstallEvent(val id: Int, val result: Int, val confirmation: Intent?)
private val installResult = MutableStateFlow<InstallEvent?>(null)
private const val REPLAY = "app.pagereprise.RESUME_INSTALL_CONFIRMATION"
private fun sessionPrefs(context: Context) = context.getSharedPreferences("update-session", Context.MODE_PRIVATE)

// The system owns the pending intent, including any OEM-only extras in its confirmation intent.
// Recover it if Android recreates our process while the user is in installation-source settings.
private fun pendingConfirmation(context: Context, id: Int, result: Intent? = null): PendingIntent? {
    val relay = Intent(context, UpdateResultReceiver::class.java).setAction(REPLAY)
    result?.extras?.let { relay.putExtras(it) }
    val flags = if (result == null) PendingIntent.FLAG_NO_CREATE else PendingIntent.FLAG_UPDATE_CURRENT
    return PendingIntent.getBroadcast(context, id, relay, flags or PendingIntent.FLAG_IMMUTABLE)
}

private fun statusReceiver(context: Context, id: Int): PendingIntent {
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    return PendingIntent.getBroadcast(context, id, Intent(context, UpdateResultReceiver::class.java), flags)
}

private fun clearSession(context: Context, id: Int) {
    val prefs = sessionPrefs(context)
    if (prefs.getInt("session", -1) != id) return
    pendingConfirmation(context, id)?.cancel()
    prefs.edit().clear().commit()
}

class UpdateResultReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (id < 0 || id != sessionPrefs(context).getInt("session", -1)) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val confirmation = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (intent.action != REPLAY && confirmation != null) pendingConfirmation(context, id, intent)
        } else clearSession(context, id)
        installResult.value = InstallEvent(id, status, confirmation)
    }
}

private fun bootCount(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

internal fun restoreUpdateSession(context: Context, updates: AppUpdates) {
    val prefs = sessionPrefs(context)
    val id = prefs.getInt("session", -1)
    if (id < 0) return
    val installer = context.packageManager.packageInstaller
    val info = installer.getSessionInfo(id)
    if (info == null || !info.isSealed || info.appPackageName != context.packageName) {
        if (info != null && !info.isSealed && info.appPackageName == context.packageName) runCatching { installer.abandonSession(id) }
        clearSession(context, id)
        return
    }
    updates.awaitingSystemInstall()
    val confirmation = pendingConfirmation(context, id)
    val boot = bootCount(context)
    if (confirmation != null) runCatching { confirmation.send() }
    else if (prefs.getInt("boot", boot) != boot) runCatching {
        installer.openSession(id).use { it.commit(statusReceiver(context, id).intentSender) }
        prefs.edit().putInt("boot", boot).apply()
    }.onFailure { updates.finished("系统未能恢复安装，可在设置重试") }
}

@Suppress("DEPRECATION")
private suspend fun installApk(context: Context, update: PreparedUpdate) = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val apk = requireNotNull(pm.getPackageArchiveInfo(update.file.path, flags)) { "无法读取更新 APK" }
    val self = pm.getPackageInfo(context.packageName, flags)
    fun PackageInfo.code() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
    fun PackageInfo.signers() = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners?.toSet() else signatures?.toSet()
    require(apk.packageName == self.packageName && apk.versionName == update.release.version &&
        apk.code() == update.release.androidCode.toLong() && apk.code() > self.code() &&
        !apk.signers().isNullOrEmpty() && apk.signers() == self.signers()) { "安装包的应用、版本或签名不匹配" }
    val installer = pm.packageInstaller
    val prefs = sessionPrefs(context)
    val previous = prefs.getInt("session", -1)
    if (previous >= 0) {
        val info = installer.getSessionInfo(previous)
        if (info != null && info.isSealed) {
            require(info.appPackageName == context.packageName) { "请等待系统完成上一项安装" }
            // Never abandon a committed session when a scanner or confirmation screen is still running.
            pendingConfirmation(context, previous)?.send()
            return@withContext
        }
        if (info != null) installer.abandonSession(previous)
        clearSession(context, previous)
    }
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(context.packageName)
        setSize(update.asset.size)
        if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
    }
    val id = installer.createSession(params)
    try {
        check(prefs.edit().putInt("session", id).putInt("code", update.release.androidCode)
            .putInt("boot", bootCount(context)).commit())
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, update.asset.size).use { out ->
                update.file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            session.commit(statusReceiver(context, id).intentSender)
        }
    } catch (e: Exception) {
        runCatching { installer.abandonSession(id) }
        clearSession(context, id)
        throw e
    }
}

@Composable
internal fun UpdateHost(model: StudyModel) {
    val updates = model.updates ?: return
    val context = LocalContext.current
    ObserveInstallSession(updates)
    var openingPermission by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        openingPermission = false
        if (!context.packageManager.canRequestPackageInstalls()) updates.later()
    }
    if (!model.canInstallUpdate || !updates.autoInstall || openingPermission) return
    if (context.packageManager.canRequestPackageInstalls()) {
        LaunchedEffect(updates.prepared) { updates.begin { installApk(context.applicationContext, it) } }
    } else {
        AlertDialog(onDismissRequest = updates::later, title = { Text("允许循页安装更新？") },
            text = { Text("新版已下载。请在系统设置中允许来自循页的安装，返回后会继续更新。") },
            confirmButton = { TextButton(onClick = {
                openingPermission = true
                runCatching { permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))) }
                    .onFailure { openingPermission = false; updates.finished("请在系统设置中允许循页安装应用") }
            }) { Text("打开系统设置") } },
            dismissButton = { TextButton(onClick = updates::later) { Text("稍后") } })
    }
}

@Composable
internal fun ObserveInstallSession(updates: AppUpdates) {
    val context = LocalContext.current
    val result by installResult.collectAsState()
    var shown by remember { mutableStateOf<Pair<Int, String?>?>(null) }
    LaunchedEffect(result, updates.active) {
        val event = result ?: return@LaunchedEffect
        if (event.result == PackageInstaller.STATUS_PENDING_USER_ACTION && !updates.active) return@LaunchedEffect
        if (!installResult.compareAndSet(event, null)) return@LaunchedEffect
        when (event.result) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (sessionPrefs(context).getInt("session", -1) != event.id) return@LaunchedEffect
                val intent = event.confirmation
                val prompt = event.id to intent?.toUri(Intent.URI_INTENT_SCHEME)
                if (intent != null && shown == prompt) return@LaunchedEffect
                updates.awaitingSystemInstall()
                // A confirmation Activity may close as soon as it hands off to a system security scan.
                // Only the package installer's terminal callback can cancel or finish this session.
                runCatching { context.startActivity(requireNotNull(intent)); shown = prompt }
                    .onFailure { updates.finished("系统安装界面未能打开，可在设置继续") }
            }
            PackageInstaller.STATUS_SUCCESS -> updates.finished("更新已完成", retry = false)
            PackageInstaller.STATUS_FAILURE_ABORTED -> updates.finished("安装已取消，可在设置重试")
            PackageInstaller.STATUS_FAILURE_STORAGE -> updates.finished("存储空间不足，清理空间后可重试")
            else -> updates.finished("系统未完成安装，可在设置重试（" + event.result + "）")
        }
    }
    LaunchedEffect(updates.active, updates.installing) {
        if (!updates.active || !updates.installing) return@LaunchedEffect
        val app = context.applicationContext
        val prefs = sessionPrefs(app)
        val installer = app.packageManager.packageInstaller
        while (updates.installing) {
            delay(3000)
            val id = prefs.getInt("session", -1)
            if (id < 0 || installer.getSessionInfo(id) != null) continue
            // Give a terminal callback priority if the system has just removed the session.
            delay(1000)
            if (prefs.getInt("session", -1) != id || installer.getSessionInfo(id) != null) continue
            @Suppress("DEPRECATION")
            val installed = app.packageManager.getPackageInfo(app.packageName, 0).versionCode
            val complete = installed >= prefs.getInt("code", Int.MAX_VALUE)
            clearSession(app, id)
            updates.finished(if (complete) "更新已完成" else "系统已结束安装，可在设置重试", retry = !complete)
        }
    }
}
