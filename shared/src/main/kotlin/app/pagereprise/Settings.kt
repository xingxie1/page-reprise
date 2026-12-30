package app.pagereprise

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pagereprise.core.*

@Composable
internal fun Settings(model: StudyModel, rail: Boolean) {
    var endpoint by rememberSaveable { mutableStateOf(model.serviceAddress) }
    var key by remember { mutableStateOf(model.publishableKey) }
    var email by rememberSaveable { mutableStateOf(model.session?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var showLogin by rememberSaveable(model.owner) { mutableStateOf(false) }
    var transfer by remember { mutableStateOf(false) }
    var logout by remember { mutableStateOf(false) }
    val exporter = rememberDocumentExporter(receive = model::export)
    val importer = rememberBackupImporter(model::stage)
    val colors = MaterialTheme.colorScheme
    val auth = model.session
    var account by rememberSaveable(model.owner) { mutableStateOf(false) }
    var backup by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 700.dp
        Column(Modifier.widthIn(max = 930.dp).fillMaxSize().padding(horizontal = if (rail) 34.dp else 0.dp)) {
            PageTitle(model, "设置", rail)
            HorizontalDivider(color = colors.outlineVariant)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = if (rail) 0.dp else 18.dp)) {
                SettingGroup("账号与同步", wide) {
                    if (auth == null) {
                        SettingRow("本机试用", "换机前请先登录并迁入题库。") {
                            TextButton({ showLogin = !showLogin }) { Text(if (showLogin) "收起登录" else "登录受邀账号") }
                        }
                        if (showLogin) {
                            Text("服务地址和公开密钥由邀请你的人提供。无需百度或夸克密码。")
                            OutlinedTextField(endpoint, { endpoint = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Supabase HTTPS 服务地址") })
                            OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Publishable key / anon key") })
                            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("邮箱") })
                            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("密码（首次激活时自行设置）") })
                            OutlinedTextField(invite, { invite = it }, Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("首次激活的邮件邀请码（已激活留空）") })
                            Button(onClick = { model.login(endpoint, key, email, password, invite) }, enabled = !model.busy && endpoint.isNotBlank() && key.isNotBlank() && email.isNotBlank() && password.isNotBlank()) {
                                Text(if (invite.isBlank()) "登录" else "激活并登录")
                            }
                        }
                    } else {
                        val last = if (model.lastSync > 0) {
                            val stamp = Instant.ofEpochMilli(model.lastSync).atZone(StudyDays.zone)
                            val format = if (stamp.year == model.today.year) "M月d日 HH:mm" else "yyyy年M月d日 HH:mm"
                            "上次同步 " + stamp.format(DateTimeFormatter.ofPattern(format))
                        } else "尚未完成首次同步"
                        SettingRow(auth.email, last) {
                            TextButton(onClick = model::sync, enabled = !model.syncing) {
                                ShelfIcon(ShelfGlyph.SYNC, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (model.syncing) "同步中" else "立即同步")
                            }
                        }
                        if (!model.syncing && model.syncText.isNotBlank() && model.syncText != "已同步")
                            Text(model.syncText, style = MaterialTheme.typography.bodySmall, color = colors.error)
                        SettingsDisclosure("账号管理", account) { account = !account }
                        if (account) {
                            TextButton({ transfer = true }, enabled = !model.busy) { Text("把本机错题和知识点复制到此账号") }
                            TextButton({ logout = true }, enabled = !model.syncing && !model.busy) { Text("退出此账号", color = colors.error) }
                        }
                    }
                }
                SettingGroup("外观与阅读", wide) {
                    ShelfSwitch("深色模式", model.darkMode, "dark-mode", model::changeDarkMode)
                    ShelfSwitch("放大阅读文字", model.readingSize > 17, "large-reading") {
                        model.resizeReading((if (it) 21 else 17) - model.readingSize)
                    }
                }
                SettingGroup("图片识别", wide) { ReadingKeySettings(model) }
                SettingGroup("数据与版本", wide) {
                    SettingsDisclosure("备份与恢复", backup) { backup = !backup }
                    if (backup) {
                        Text("包含错题、知识点、原图、识别文字和复习记录。", style = MaterialTheme.typography.bodySmall)
                        if (auth == null) Text("试用备份绑定本次安装。换机请先迁入受邀账号，账号备份可跨设备恢复。",
                            style = MaterialTheme.typography.bodySmall)
                        TextButton({ exporter("循页-" + model.today + ".zip") }, enabled = !model.busy) { Text("导出备份包") }
                        TextButton({ importer() }, enabled = !model.busy) { Text("选择备份并预览") }
                        Text("备份含私有笔记，请妥善保管，避免公开分享。", style = MaterialTheme.typography.bodySmall)
                    }
                    model.updates?.let { updates ->
                        SettingRow("版本更新", updates.installed.toString()) {
                            TextButton({ updates.check() }, enabled = updates.canRequest) { Text(updates.actionLabel) }
                        }
                        if (updates.status.isNotBlank()) Text(updates.status, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    model.preview?.let { preview ->
        val summary = remember(preview) {
            val books = Library.project(preview.index.events).groupBy { it.subject }.map { (key, cards) ->
                Subjects.name(key) + "：普通 " + cards.count { !it.trashed && !it.plan.focus } + "，重点 " + cards.count { it.plan.focus } +
                    "，回收站 " + cards.count { (it.expiresAt ?: 0L) > System.currentTimeMillis() }
            }
            (books + ("知识点 " + Concepts.project(preview.index.events).size + " 条")).joinToString("\n")
        }
        Confirm("合并此备份？", "账号：" + (model.session?.email ?: "本机试用") + "\n备份日：" + StudyDays.date(preview.index.savedAt) + "\n" + summary, "确认合并", model::restoreCancel, model::restore)
    }
    if (transfer) Confirm("迁入本机试用题库？", "已保存的错题、知识点、图片与复习记录会复制到当前账号并同步。", "确认复制", { transfer = false }) {
        transfer = false; model.importGuest()
    }
    if (logout) Confirm("退出账号？", "本设备缓存仍按账号隔离；未上传的记录需再次登录同一账号后同步。", "退出", { logout = false }) {
        logout = false; model.logout()
    }
}

@Composable
private fun SettingGroup(title: String, wide: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val heading: @Composable () -> Unit = {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    }
    Row(Modifier.fillMaxWidth().padding(vertical = if (wide) 22.dp else 14.dp)) {
        if (wide) Box(Modifier.width(186.dp)) { heading() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (!wide) heading()
            content()
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SettingRow(label: String, detail: String, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action()
    }
}

@Composable
private fun SettingsDisclosure(label: String, open: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = toggle).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
        ShelfIcon(if (open) ShelfGlyph.UP else ShelfGlyph.DOWN, Modifier.size(16.dp))
    }
}

@Composable
internal fun ReadingKeySettings(model: StudyModel) {
    var edit by remember(model.owner) { mutableStateOf(false) }
    var replacing by remember(model.owner) { mutableStateOf(false) }
    SettingRow("DeepSeek", if (model.hasReadingKey) "本机已配置 Key" else "本机未配置 Key") {
        TextButton(onClick = { edit = true }) { Text(if (model.hasReadingKey) "管理 Key" else "设置本机 Key") }
    }
    AutomaticReadingSwitch(model)
    AutomaticReadingSwitch(model, concept = true)
    Text("开启后，对应的新图会发给 DeepSeek，按你的 Key 计费。", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (edit && model.hasReadingKey) {
        AlertDialog(onDismissRequest = { edit = false }, title = { Text("本机 DeepSeek Key") },
            confirmButton = { TextButton({ edit = false; replacing = true }) { Text("更换本机 Key") } },
            dismissButton = { TextButton({ edit = false; model.setReadingKey(null) }) { Text("清除本机 Key") } })
    }
    if (replacing || (edit && !model.hasReadingKey)) ReadingKeyDialog(model) { edit = false; replacing = false }
}

@Composable
internal fun AutomaticReadingSwitch(model: StudyModel, concept: Boolean = false) {
    var needsKey by remember(model.owner) { mutableStateOf(false) }
    val enabled = model.automaticReadingFor(concept)
    val tag = if (concept) "auto-transcribe-concept" else "auto-transcribe"
    val change: (Boolean) -> Unit = {
        if (it && !model.hasReadingKey) needsKey = true
        else {
            model.setAutomaticReading(it, concept)
        }
    }
    if (model.page == Page.EDITOR) EditorReadingSwitch(enabled, tag, change)
    else ShelfSwitch(if (concept) "自动识别知识点图片" else "自动识别错题图片", enabled, tag, change)
    if (needsKey) ReadingKeyDialog(model, action = "保存并启用", saved = { model.setAutomaticReading(true, concept) }) { needsKey = false }
}

@Composable
internal fun ReadingKeyDialog(model: StudyModel, action: String = "保存 Key", saved: () -> Unit = {}, close: () -> Unit) {
    var key by remember(model.owner) { mutableStateOf("") }
    val links = LocalUriHandler.current
    AlertDialog(onDismissRequest = close, title = { Text("本机 DeepSeek API Key") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("识别时，图片会直接发给 DeepSeek，按你的账号计费。密钥由系统加密保存在此设备。")
            TextButton(onClick = { runCatching { links.openUri("https://platform.deepseek.com/api_keys") }
                .onFailure { model.message = "请在浏览器打开 platform.deepseek.com/api_keys" } }) { Text("打开 DeepSeek 密钥页面") }
            OutlinedTextField(key, { key = it }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                label = { Text("API Key") })
        }
    }, confirmButton = { TextButton(enabled = key.trim().length in 12..512 && key.trim().all { it.code in 33..126 },
        onClick = { if (model.setReadingKey(key)) { key = ""; saved(); close() } }) { Text(action) } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } })
}
