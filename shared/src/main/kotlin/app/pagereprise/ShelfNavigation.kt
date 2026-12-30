package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class ShelfTab(val label: String, val icon: ShelfGlyph) {
    HOME("首页", ShelfGlyph.HOME), BOOK("错题本", ShelfGlyph.BOOK), STUDY("知识点", ShelfGlyph.LAYERS)
}

@Composable
internal fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(brandIcon(), null, Modifier.size(35.dp))
        Text("循页", fontSize = 23.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ShelfTabButton(model: StudyModel, tab: ShelfTab, modifier: Modifier, compact: Boolean, bottom: Boolean = false,
                           navigate: (() -> Unit) -> Unit = { it() }) {
    val colors = MaterialTheme.colorScheme
    val active = when (tab) {
        ShelfTab.HOME -> model.page == Page.HOME || model.page == Page.TODAY
        ShelfTab.BOOK -> model.page == Page.BOOK || (model.page == Page.EDITOR && !model.editor.concept)
        ShelfTab.STUDY -> model.page in listOf(Page.CONCEPTS, Page.CONCEPT_REVIEW, Page.CONCEPT_LIBRARY) ||
            (model.page == Page.EDITOR && model.editor.concept)
    }
    val tint = if (active) colors.primary else colors.onSurfaceVariant
    val click = modifier.clip(actionShape).background(if (active && !bottom) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
        .testTag("nav-" + tab.name).clickable(enabled = !model.busy, role = Role.Tab) {
            navigate {
                when (tab) {
                    ShelfTab.HOME -> model.home()
                    ShelfTab.BOOK -> model.openBook(model.subject, model.focus)
                    ShelfTab.STUDY -> model.openConcepts()
                }
            }
        }.semantics { selected = active }
    val label: @Composable () -> Unit = {
        ShelfIcon(tab.icon, Modifier.size(20.dp), tint)
        Text(tab.label, fontSize = if (compact) 12.sp else 15.sp, lineHeight = 19.sp,
            color = tint, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
    }
    if (compact) Column(click.heightIn(min = 59.dp), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) { label() }
    else Row(click.heightIn(min = 46.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)) { label() }
}

@Composable
internal fun ShelfRail(model: StudyModel, compact: Boolean, modifier: Modifier, navigate: (() -> Unit) -> Unit = { it() }) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxHeight().background(colors.surfaceVariant).testTag("main-rail")
        .padding(horizontal = if (compact) 9.dp else 15.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().height(if (compact) 60.dp else 74.dp).padding(start = if (compact) 0.dp else 9.dp),
            contentAlignment = if (compact) Alignment.Center else Alignment.CenterStart) {
            if (compact) Image(brandIcon(), "循页", Modifier.size(35.dp)) else Brand()
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            ShelfTab.entries.forEach { ShelfTabButton(model, it, Modifier.fillMaxWidth(), compact, navigate = navigate) }
            if (!compact && model.recentBooks.isNotEmpty()) {
                Text("最近打开", Modifier.padding(start = 14.dp, top = 26.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                model.recentBooks.forEach { (key, focus) ->
                    TextButton({ navigate { model.openBook(key, focus) } }, Modifier.fillMaxWidth(), enabled = !model.busy, shape = actionShape,
                        contentPadding = PaddingValues(horizontal = 12.dp)) {
                        SubjectMark(key, small = true)
                        Spacer(Modifier.width(12.dp))
                        Text(app.pagereprise.core.Subjects.name(key), Modifier.weight(1f), color = colors.onSurfaceVariant)
                    }
                }
            }
        }
        val syncStatus = when {
            model.session == null -> "本机试用"
            model.syncing -> "正在同步"
            model.syncFailed -> "同步失败"
            model.pending > 0 -> "待上传 ${model.pending} 项"
            model.lastSync == 0L -> "等待同步"
            else -> "已同步"
        }
        if (!compact && (model.page != Page.SETTINGS || model.session == null)) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            val tint = if (model.syncFailed) colors.error else colors.onSurfaceVariant
            ShelfIcon(ShelfGlyph.CLOUD, Modifier.size(17.dp), tint)
            Text(syncStatus, style = MaterialTheme.typography.labelMedium, color = tint)
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ if (model.page != Page.SETTINGS) navigate(model::settings) }, Modifier.weight(1f).semantics {
                if (compact) contentDescription = "设置"
            }, enabled = !model.busy, shape = actionShape, colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)) {
                ShelfIcon(ShelfGlyph.SETTINGS, Modifier.size(18.dp))
                if (!compact) {
                    Spacer(Modifier.width(10.dp))
                    Text("设置", Modifier.weight(1f))
                }
            }
            if (!compact) IconButton({ model.changeDarkMode(!model.darkMode) }, Modifier.size(44.dp).semantics {
                contentDescription = if (model.darkMode) "切换浅色" else "切换深色"
            }) {
                ShelfIcon(if (model.darkMode) ShelfGlyph.SUN else ShelfGlyph.MOON, Modifier.size(18.dp), colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ShelfBottomNav(model: StudyModel) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(4.dp)) {
        ShelfTab.entries.forEach { ShelfTabButton(model, it, Modifier.weight(1f), compact = true, bottom = true) }
    }
}

@Composable
internal fun RecordButton(model: StudyModel) {
    TextButton(onClick = { model.newEditor(if (model.page == Page.BOOK) model.subject else "") },
        modifier = Modifier.testTag("new-card").heightIn(min = 42.dp), enabled = !model.busy, shape = actionShape,
        contentPadding = PaddingValues(horizontal = 6.dp)) {
        ShelfIcon(ShelfGlyph.ADD, Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        BookActionLabel("录入错题")
    }
}
