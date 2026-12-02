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
private fun ShelfTabButton(model: StudyModel, tab: ShelfTab, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val active = when (tab) {
        ShelfTab.HOME -> model.page == Page.HOME
        ShelfTab.BOOK -> model.page == Page.BOOK
        ShelfTab.STUDY -> model.page in listOf(Page.CONCEPTS, Page.CONCEPT_REVIEW, Page.CONCEPT_LIBRARY)
    }
    Row(modifier.clip(shelfShape).background(if (active) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
        .clickable(enabled = !model.busy, role = Role.Tab) {
            when (tab) {
                ShelfTab.HOME -> model.home()
                ShelfTab.BOOK -> model.openBook(model.subject, model.focus)
                ShelfTab.STUDY -> model.openConcepts()
            }
        }.semantics { selected = active }.heightIn(min = 48.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
        ShelfIcon(tab.icon, Modifier.size(18.dp), colors.primary)
        Text(tab.label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
    }
}

@Composable
internal fun ShelfRail(model: StudyModel) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.width(130.dp).fillMaxHeight().background(colors.surfaceVariant).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.height(54.dp).padding(start = 6.dp), contentAlignment = Alignment.CenterStart) { Brand() }
        ShelfTab.entries.forEach { ShelfTabButton(model, it, Modifier.fillMaxWidth()) }
        Spacer(Modifier.weight(1f))
        TextButton(model::settings, enabled = !model.busy) { ShelfIcon(ShelfGlyph.SETTINGS); Spacer(Modifier.width(8.dp)); Text("设置") }
    }
    VerticalDivider(color = colors.outlineVariant)
}

@Composable
internal fun ShelfBottomNav(model: StudyModel) {
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(color = colors.outlineVariant)
    Row(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 4.dp, vertical = 2.dp)) {
        ShelfTab.entries.forEach { ShelfTabButton(model, it, Modifier.weight(1f)) }
    }
}

@Composable
internal fun RecordButton(model: StudyModel) {
    OutlinedButton(onClick = { model.newEditor(if (model.page == Page.BOOK) model.subject else "") },
        modifier = Modifier.testTag("new-card"), enabled = !model.busy, shape = shelfShape,
        contentPadding = PaddingValues(horizontal = 12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        ShelfIcon(ShelfGlyph.ADD, Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("录入错题")
    }
}
