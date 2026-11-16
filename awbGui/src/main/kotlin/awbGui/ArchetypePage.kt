package org.splashform.awbGui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.workbenchUi.IconImage
import org.splashform.workbenchUi.Tab
import org.splashform.workbenchUi.TabbedPane
import org.splashform.workbenchUi.TabsState

/** The tabs of the page of an archetype. */
enum class ArchetypeTab(val title: String) {
    DESCRIPTION("Description"),
    TERMINOLOGY("Terminology"),
    ANNOTATIONS("Annotations"),
    INTERFACE("Interface"),
    SLOTS("Slots"),
    SOURCE("Source"),
    FLAT("Flat"),
    OPT("OPT"),
    VALIDITY("Validity"),
    ADL14_CODES("Adl14 codes")
}

/**
 * The page of the archetype selected in [state]: a tool bar with its id, compile state, the
 * language and form (differential or flat) to show it in, over its [ArchetypeTab]s (the tab
 * selected kept from one archetype to the next).
 */
@Composable
fun ArchetypePage(state: LibraryState, tabs: TabsState, modifier: Modifier = Modifier) {
    val archetype = state.selected
    when (archetype) {
        null -> CentredText(if (state.library == null) "" else "Click an archetype to show it", modifier)
        else -> Column(modifier) {
            // shown afresh as the library is compiled
            val revision = state.compileRevision
            ArchetypeToolBar(state, archetype, revision)
            HorizontalDivider()
            TabbedPane(tabs, Modifier.fillMaxSize(), closable = false)
        }
    }
}

/**
 * The tabs of the page of the archetype selected in [state]; those with sub-tabs keep the one
 * selected while other tabs are shown.
 */
fun archetypeTabs(state: LibraryState): TabsState {
    val terminologyTabs = subTabs(TerminologyTab.entries.map { it -> it.name to it.title })
    val flatTabs = subTabs(SerialisationFormat.entries.map { it -> it.name to it.title })
    val optTabs = subTabs(SerialisationFormat.entries.map { it -> it.name to it.title })
    val interfaceView = InterfaceViewState()
    fun tab(tab: ArchetypeTab, content: @Composable (ArchLibArchetype) -> Unit): Tab =
        Tab(tab.name, tab.title) { state.selected?.let { it -> content(it) } }
    return TabsState().also { tabs ->
        tabs.open(tab(ArchetypeTab.DESCRIPTION) { it -> DescriptionView(state, it) })
        tabs.open(tab(ArchetypeTab.TERMINOLOGY) { it -> TerminologyView(state, it, terminologyTabs) })
        tabs.open(tab(ArchetypeTab.ANNOTATIONS) { it -> AnnotationsView(state, it) })
        tabs.open(tab(ArchetypeTab.INTERFACE) { it -> InterfaceView(state, it, interfaceView) })
        tabs.open(tab(ArchetypeTab.SLOTS) { it -> SlotsView(state, it, state.slotRevision) })
        tabs.open(tab(ArchetypeTab.SOURCE) { it -> SourceView(it) })
        tabs.open(tab(ArchetypeTab.FLAT) { it -> FlatView(state, it, flatTabs) })
        tabs.open(tab(ArchetypeTab.OPT) { it -> OptView(state, it, optTabs) })
        tabs.open(tab(ArchetypeTab.VALIDITY) { it -> ValidityView(it, state.compileRevision) })
        tabs.open(tab(ArchetypeTab.ADL14_CODES) { it -> Adl14CodesView(it) })
        tabs.select(ArchetypeTab.DESCRIPTION.name)
    }
}

/**
 * The state of sub-tabs, with ids and titles [idsAndTitles], whose pages are drawn by the page of
 * the tab holding them (see [SubTabbedPane]); the first selected.
 */
fun subTabs(idsAndTitles: List<Pair<String, String>>): TabsState =
    TabsState().also { tabs ->
        idsAndTitles.forEach { (id, title) -> tabs.open(Tab(id, title) {}) }
        idsAndTitles.firstOrNull()?.let { (id, _) -> tabs.select(id) }
    }

/** The strip of sub-tabs [tabs], over the [page] of the one selected (by its id). */
@Composable
fun SubTabbedPane(tabs: TabsState, page: @Composable (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.tabs.forEach { tab ->
                ToggleChip(tab.title, tab.id == tabs.selectedId) { tabs.select(tab.id) }
            }
        }
        HorizontalDivider()
        tabs.selectedId?.let { it -> Box(Modifier.fillMaxSize()) { page(it) } }
    }
}

/** A small button showing [text], highlighted if [isSelected]. */
@Composable
fun ToggleChip(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium
    )
}

/**
 * The tool bar of the page of [archetype]: its icon, id, and compile state (as of [revision]);
 * the form (differential or flat) and language to show it in.
 */
@Composable
private fun ArchetypeToolBar(state: LibraryState, archetype: ArchLibArchetype, revision: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AwbIcons.painter(archetype)?.let { it -> IconImage(it) }
        Text(archetype.id.physicalId, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
        Text(compileSummary(archetype, revision), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        ToggleChip("Differential", !state.isFlatView) { state.isFlatView = false }
        ToggleChip("Flat", state.isFlatView) { state.isFlatView = true }
        LanguageSelector(state, archetype)
    }
}

/** The choice of the language to show archetypes in, among those of [archetype]. */
@Composable
private fun LanguageSelector(state: LibraryState, archetype: ArchLibArchetype) {
    val languages = archetype.differentialArchetype?.languagesAvailable?.sorted() ?: emptyList()
    var isExpanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { isExpanded = true }, enabled = languages.isNotEmpty()) {
            Text("Language: ${shownLanguage(state, archetype) ?: "-"} ▾", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
        }
        DropdownMenu(expanded = isExpanded, onDismissRequest = { isExpanded = false }) {
            languages.forEach { language ->
                DropdownMenuItem(text = { Text(language) }, onClick = {
                    state.language = language
                    isExpanded = false
                })
            }
        }
    }
}

/**
 * The language to show [archetype] in: that chosen in [state] if it has it, else its original
 * language; null if it is not parsed.
 */
fun shownLanguage(state: LibraryState, archetype: ArchLibArchetype): String? {
    val differential = archetype.differentialArchetype ?: return null
    return state.language?.takeIf { it -> it in differential.languagesAvailable } ?: differential.originalLanguage
}

/** The compile state of [archetype], with its numbers of errors and warnings, as of [revision]. */
@Suppress("UNUSED_PARAMETER")
private fun compileSummary(archetype: ArchLibArchetype, revision: Int): String {
    val state = archetype.compilationState
    val errors = archetype.errors
    return when {
        !archetype.compileAttempted -> state.displayName
        else -> "${state.displayName} - ${errors.errorCount} errors, ${errors.warningCount} warnings"
    }
}

/** [text] in the middle of the space given. */
@Composable
fun CentredText(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
