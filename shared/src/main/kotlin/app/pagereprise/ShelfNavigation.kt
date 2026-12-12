package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
    HOME("首页", ShelfGlyph.HOME), BOOK("错题本", ShelfGlyph.BOOK), STUDY("知识点", ShelfGlyph.CARDS)
}

@Composable
internal fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(brandIcon(), null, Modifier.size(32.dp))
        Text("循页", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ShelfTabButton(model: StudyModel, tab: ShelfTab, modifier: Modifier, compact: Boolean, bottom: Boolean = false,
                           navigate: (() -> Unit) -> Unit = { it() }) {
    val colors = MaterialTheme.colorScheme
    val active = when (tab) {
        ShelfTab.HOME -> model.page == Page.HOME
        ShelfTab.BOOK -> model.page == Page.BOOK || (model.page == Page.EDITOR && !model.editor.concept)
        ShelfTab.STUDY -> model.page in listOf(Page.CONCEPTS, Page.CONCEPT_REVIEW, Page.CONCEPT_LIBRARY) ||
            (model.page == Page.EDITOR && model.editor.concept)
    }
    val tint = if (active) colors.primary else colors.onSurface
    val click = modifier.clip(shelfShape).background(if (active && !bottom) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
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
        Box(Modifier.fillMaxWidth().height(64.dp).padding(start = if (compact) 0.dp else 9.dp),
            contentAlignment = if (compact) Alignment.Center else Alignment.CenterStart) {
            if (compact) Image(brandIcon(), "循页", Modifier.size(35.dp)) else Brand()
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            ShelfTab.entries.forEach { ShelfTabButton(model, it, Modifier.fillMaxWidth(), compact, navigate = navigate) }
            if (!compact && model.recentBooks.isNotEmpty()) {
                Text("最近打开", Modifier.padding(start = 14.dp, top = 26.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                model.recentBooks.forEach { (key, focus) ->
                    TextButton({ navigate { model.openBook(key, focus) } }, Modifier.fillMaxWidth(), enabled = !model.busy) {
                        ShelfIcon(ShelfGlyph.BOOK, Modifier.size(17.dp))
                        Spacer(Modifier.width(9.dp))
                        Text(app.pagereprise.core.Subjects.name(key), Modifier.weight(1f), color = colors.onSurface)
                    }
                }
            }
        }
        if (!compact) Text(when {
            model.session == null -> "本机试用"
            model.syncing -> "正在同步"
            model.pending > 0 -> "待上传 " + model.pending + " 项"
            model.lastSync == 0L -> "等待同步"
            else -> "最近同步 " + app.pagereprise.core.StudyDays.date(model.lastSync)
        }, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        TextButton({ navigate(model::settings) }, enabled = !model.busy, modifier = Modifier.fillMaxWidth().semantics {
            if (compact) contentDescription = "设置"
        }) {
            ShelfIcon(ShelfGlyph.SETTINGS)
            if (!compact) { Spacer(Modifier.width(12.dp)); Text("设置", Modifier.weight(1f)) }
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
    Button(onClick = { model.newEditor(if (model.page == Page.BOOK) model.subject else "") },
        modifier = Modifier.testTag("new-card"), enabled = !model.busy, shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 14.dp)) {
        ShelfIcon(ShelfGlyph.ADD, Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("录入错题")
    }
}
