package org.splashform.awbGui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.logger.CompileStatus
import org.splashform.workbenchUi.CodeCompletions
import org.splashform.workbenchUi.CodeEditor
import org.splashform.workbenchUi.CodeEditorState
import org.splashform.workbenchUi.CodeLanguage
import org.splashform.workbenchUi.IconImage
import org.splashform.workbenchUi.StyledSpan
import org.splashform.workbenchUi.Tab
import org.splashform.workbenchUi.TabbedPane
import org.splashform.workbenchUi.TableColumn
import org.splashform.workbenchUi.TableView
import org.splashform.workbenchUi.TabsState

/** The tabs of the page of an archetype. */
enum class ArchetypeTab(val title: String) {
    SOURCE("Source"),
    VALIDITY("Validity")
}

/**
 * The page of the archetype selected in [state]: a tool bar with its id and compile state, over
 * its [ArchetypeTab]s (the tab selected kept from one archetype to the next).
 */
@Composable
fun ArchetypePage(state: LibraryState, tabs: TabsState, modifier: Modifier = Modifier) {
    val archetype = state.selected
    when (archetype) {
        null -> CentredText(if (state.library == null) "" else "Click an archetype to show it", modifier)
        else -> Column(modifier) {
            // shown afresh as the library is compiled
            val revision = state.compileRevision
            ArchetypeToolBar(archetype, revision)
            HorizontalDivider()
            TabbedPane(tabs, Modifier.fillMaxSize(), closable = false)
        }
    }
}

/** The tabs of the page of the archetype selected in [state]. */
fun archetypeTabs(state: LibraryState): TabsState =
    TabsState().also { tabs ->
        tabs.open(Tab(ArchetypeTab.SOURCE.name, ArchetypeTab.SOURCE.title) { state.selected?.let { it -> SourceView(it) } })
        tabs.open(Tab(ArchetypeTab.VALIDITY.name, ArchetypeTab.VALIDITY.title) { state.selected?.let { it -> ValidityView(it, state.compileRevision) } })
        tabs.select(ArchetypeTab.SOURCE.name)
    }

/** The tool bar of the page of [archetype]: its icon, id, and compile state. */
@Composable
private fun ArchetypeToolBar(archetype: ArchLibArchetype, revision: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AwbIcons.painter(archetype)?.let { it -> IconImage(it) }
        Text(archetype.id.physicalId, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
        Text(compileSummary(archetype, revision), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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

// ---- Source ----

/**
 * The source of [archetype]: the files of its definition (in cADL), in the `model` directory of
 * its shredded form, read only.
 */
@Composable
private fun SourceView(archetype: ArchLibArchetype) {
    val text by produceState<String?>(null, archetype) {
        value = withContext(Dispatchers.IO) { sourceText(archetype) }
    }
    when (val source = text) {
        null -> CentredText("")
        else -> {
            val editorState = remember(archetype, source) { CodeEditorState(source) }
            CodeEditor(editorState, PlainText, Modifier.fillMaxSize(), readOnly = true)
        }
    }
}

/**
 * The text of the definition of [archetype]: its definition files, one after another (each
 * headed by its name if several); or why there is none.
 */
fun sourceText(archetype: ArchLibArchetype): String {
    val directory = File(archetype.sourcePath, MODEL_DIR)
    val files = directory.listFiles()?.filter { it -> it.isFile }?.sortedBy { it -> it.name } ?: emptyList()
    return when {
        files.isEmpty() -> "-- no definition files in ${directory.path}"
        files.size == 1 -> files.single().readText()
        else -> files.joinToString("\n") { it -> "-- ${it.name}\n${it.readText()}" }
    }
}

private const val MODEL_DIR: String = "model"

/** Text shown as it is, not coloured, with no completions or links. */
private object PlainText : CodeLanguage {
    override fun spans(text: String): List<StyledSpan> = emptyList()
    override fun completions(text: String, caret: Int, isExplicit: Boolean): CodeCompletions? = null
    override fun linkAt(text: String, offset: Int): IntRange? = null
    override fun openLink(text: String, offset: Int) {}
}

// ---- Validity ----

/** The errors and warnings of the compile of [archetype], as of [revision]. */
@Composable
private fun ValidityView(archetype: ArchLibArchetype, revision: Int) {
    val statuses = remember(archetype, revision) { compileStatuses(archetype) }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Text(
            when {
                !archetype.compileAttempted -> "Not compiled yet"
                else -> "${archetype.compilationState.displayName}: ${statuses.count { it -> it.level == LogLevel.ERROR }} errors, ${statuses.count { it -> it.level == LogLevel.WARN }} warnings"
            },
            Modifier.padding(bottom = 8.dp),
            fontWeight = FontWeight.SemiBold
        )
        if (statuses.isNotEmpty())
            TableView(
                statuses,
                listOf(
                    TableColumn("Level", 0.08f) { it -> it.level.name.lowercase() },
                    TableColumn("Path", 0.30f, monospace = true) { it -> it.sourceArtefactPath },
                    TableColumn("Line", 0.06f) { it -> if (it.sourceLine > 0) it.sourceLine.toString() else "" },
                    TableColumn("Message", 0.56f) { it -> it.message }
                ),
                Modifier.fillMaxSize()
            )
    }
}

/**
 * The errors and warnings of [archetype] (errors first); none if they cannot be read now (being
 * changed by its compile under way).
 */
private fun compileStatuses(archetype: ArchLibArchetype): List<CompileStatus> =
    runCatching { archetype.errors.statuses.values.flatMap { it -> it.toList() } }
        .getOrDefault(emptyList())
        .filter { it -> it.level != LogLevel.OFF }
        .sortedBy { it -> it.level.ordinal }

/** [text] in the middle of the space given. */
@Composable
fun CentredText(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
