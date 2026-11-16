@file:JvmName("ArchetypeWorkbenchGui")

package org.splashform.awbGui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import kotlinx.coroutines.launch
import bmmCompiler.BmmEnv
import org.jetbrains.skia.Image as SkiaImage
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.LoggerConfig
import org.splashform.workbenchUi.ConsolePane
import org.splashform.workbenchUi.HorizontalSplitPane
import org.splashform.workbenchUi.IconImage
import org.splashform.workbenchUi.PlacedWindowEffects
import org.splashform.workbenchUi.TreeView
import org.splashform.workbenchUi.teeLoggerTo

/**
 * Archetype workbench: a desktop (Compose Multiplatform) browser of archetype libraries, each in
 * a window of its own. Usage: `ArchetypeWorkbenchGui [--cfg <config file>] [--bmm-cfg <BMM config
 * file>] [<library name or root directory>]`; the config file is [AwbConfig.DEFAULT_FILE] if not
 * given, and the BMM config file (of the reference models) [BmmEnv.DEFAULT_CONFIG_FILE]. The
 * windows open when the workbench last ended are opened again, and one showing the library given,
 * if not shown by one of those; if none, one showing the current library of the config, if any.
 */
fun main(args: Array<String>) {
    val options = mapOf(CFG_OPTION to optionValue(args, CFG_OPTION), BMM_CFG_OPTION to optionValue(args, BMM_CFG_OPTION))
    val config = AwbConfig(options[CFG_OPTION]?.let { it -> File(it) } ?: AwbConfig.DEFAULT_FILE)
    val bmmConfigFile = options[BMM_CFG_OPTION]?.let { it -> File(it) } ?: BmmEnv.DEFAULT_CONFIG_FILE
    LoggerConfig.autoDetect(config.loggingLevel)
    val optionIndexes = listOf(CFG_OPTION, BMM_CFG_OPTION).map { it -> args.indexOf(it) }.filter { it -> it >= 0 }.flatMap { it -> listOf(it, it + 1) }
    val initialLibrary = args.filterIndexed { i, _ -> i !in optionIndexes }.firstOrNull()
    application {
        val appScope = rememberCoroutineScope()
        val app = remember {
            AwbApp(config, bmmConfigFile, appScope, onExit = { exitApplication() }).also { it ->
                // the log also goes to the consoles of the windows, as well as where it is routed above
                teeLoggerTo { it.windows.map { window -> window.state.console } }
                it.openInitialWindows(initialLibrary)
                config.loadError?.let { error -> Logger.error { "Cannot read the config file ${config.file.path}: $error" } }
            }
        }
        val icon = remember { appIcon() }
        app.windows.forEach { it -> key(it) { AwbWindowView(app, it, icon) } }
    }
}

/** The value of the [option] in [args]; null if none. */
private fun optionValue(args: Array<String>, option: String): String? {
    val index = args.indexOf(option)
    return if (index >= 0) args.getOrNull(index + 1) else null
}

/** The window [awbWindow] of [app]. */
@Composable
private fun AwbWindowView(app: AwbApp, awbWindow: AwbWindow, icon: Painter) {
    val state = awbWindow.state
    Window(
        onCloseRequest = { app.closeWindow(awbWindow) },
        title = awbWindow.libraryName?.let { it -> "$WINDOW_TITLE - $it" } ?: WINDOW_TITLE,
        icon = icon,
        state = awbWindow.windowState
    ) {
        PlacedWindowEffects(awbWindow)
        ReloadConfigOnFocus(app)
        LaunchedEffect(Unit) {
            if (app.config.loadError != null)
                state.isConsoleExpanded = true
            awbWindow.initialLibrary?.let { it -> state.openLibrary(it) }
        }
        AwbMenuBar(app, awbWindow)
        AwbTheme {
            WindowContent(app, state)
        }
    }
}

/** The icon of the application (the SPLASH logo), shown by the window manager. */
private fun appIcon(): Painter =
    BitmapPainter(SkiaImage.makeFromEncoded(AwbApp::class.java.getResourceAsStream(APP_ICON)!!.use { it -> it.readBytes() }).toComposeImageBitmap())

// ---- Menus ----

@Composable
private fun FrameWindowScope.AwbMenuBar(app: AwbApp, awbWindow: AwbWindow) {
    val state = awbWindow.state
    MenuBar {
        Menu("File", mnemonic = 'F') {
            Item("New window") { app.openWindow(null) }
            Separator()
            Menu("Open library") {
                app.config.libraries.keys.forEach { name ->
                    Item(name, enabled = !state.isLoading) { openLibrary(app, state, name) }
                }
            }
            Separator()
            Item("Close window") { app.closeWindow(awbWindow) }
            Item("Exit") { app.exit() }
        }
        Menu("Library", mnemonic = 'L') {
            Item("Compile", enabled = state.library != null && state.compileProgress == null) { state.compileLibrary(fromScratch = false) }
            Item("Compile from scratch", enabled = state.library != null && state.compileProgress == null) { state.compileLibrary(fromScratch = true) }
            Item("Stop compiling", enabled = state.compileProgress != null) { state.cancelCompile() }
        }
        Menu("View", mnemonic = 'V') {
            LibraryTreeMode.entries.forEach { mode ->
                RadioButtonItem(mode.title, selected = state.treeMode == mode, enabled = state.library != null) { state.showTree(mode) }
            }
            Separator()
            CheckboxItem("Console", checked = state.isConsoleExpanded) { it -> state.isConsoleExpanded = it }
        }
    }
}

/**
 * Show the library [name] in the window of [state], unless shown in another, which is then
 * brought to the front. It is opened in the scope of the application, not of what asked for it,
 * which may be gone meanwhile (e.g. the list of the libraries, once one is opening).
 */
private fun openLibrary(app: AwbApp, state: LibraryState, name: String) {
    when (val other = app.windowShowing(name, except = state)) {
        null -> app.scope.launch { state.openLibrary(name) }
        else -> other.toFront()
    }
}

/** Read the config file of [app] again whenever the window is focused, if it was changed meanwhile. */
@Composable
private fun FrameWindowScope.ReloadConfigOnFocus(app: AwbApp) {
    DisposableEffect(window) {
        val listener = object : WindowAdapter() {
            override fun windowGainedFocus(e: WindowEvent?) {
                app.reloadConfigIfChanged()
            }
        }
        window.addWindowFocusListener(listener)
        onDispose { window.removeWindowFocusListener(listener) }
    }
}

// ---- Content ----

@Composable
private fun WindowContent(app: AwbApp, state: LibraryState) {
    val tabs = remember(state) { archetypeTabs(state) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HorizontalSplitPane(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                initialFirstWidth = TREE_WIDTH.dp,
                first = { LibraryPanel(app, state) },
                second = { ArchetypePage(state, tabs, Modifier.fillMaxSize()) }
            )
            ConsolePane(state.console, state.isConsoleExpanded, onToggle = { state.isConsoleExpanded = !state.isConsoleExpanded })
            HorizontalDivider()
            StatusBar(state)
        }
    }
}

/**
 * The tree of the library of [state], with buttons to switch between its trees over it, and the
 * progress of its compile under it; if no library is shown, the libraries that can be opened.
 */
@Composable
private fun LibraryPanel(app: AwbApp, state: LibraryState) {
    val treeState = state.treeState
    Column(Modifier.fillMaxSize().padding(4.dp)) {
        when {
            treeState != null -> {
                TreeModeBar(state)
                TreeView(
                    state = treeState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    selectedId = state.selectedId,
                    onSelect = { it -> state.select(it) },
                    icon = { it ->
                        // shown afresh as the library is compiled
                        state.compileRevision
                        libraryTreeIcon(it)
                    }
                )
                state.compileProgress?.let { it -> CompileProgressBar(it) }
            }
            state.isLoading -> CentredText("")
            else -> LibraryChoice(app, state, Modifier.weight(1f))
        }
    }
}

/** The buttons switching between the trees of the library of [state]. */
@Composable
private fun TreeModeBar(state: LibraryState) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LibraryTreeMode.entries.forEach { mode ->
            val isSelected = state.treeMode == mode
            Row(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                    .clickable { state.showTree(mode) }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AwbIcons.tool(if (mode == LibraryTreeMode.SEMANTIC) "archetype_catalog" else "file_system")?.let { it -> IconImage(it) }
                Text(if (mode == LibraryTreeMode.SEMANTIC) "RM classes" else "Files", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** The progress of the compile of a library. */
@Composable
private fun CompileProgressBar(progress: CompileProgress) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        HorizontalDivider()
        Text(
            "Compiling ${progress.done} / ${progress.total}",
            Modifier.padding(vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall
        )
        LinearProgressIndicator(
            progress = { if (progress.total > 0) progress.done.toFloat() / progress.total else 0f },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** The libraries of the config, to open one in the window of [state]. */
@Composable
private fun LibraryChoice(app: AwbApp, state: LibraryState, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(8.dp)) {
        Text("Open a library:", Modifier.padding(bottom = 4.dp), fontWeight = FontWeight.SemiBold)
        app.config.libraries.forEach { (name, path) ->
            TextButton(onClick = { openLibrary(app, state, name) }) {
                Column {
                    Text(name)
                    Text(path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StatusBar(state: LibraryState) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state.isLoading)
            CircularProgressIndicator(Modifier.size(14.dp).padding(end = 4.dp), strokeWidth = 2.dp)
        Text(state.status, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AwbTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(), content = content)
}

private const val WINDOW_TITLE: String = "Archetype Workbench"
private const val APP_ICON: String = "/icons/app/splash-logo.png"
private const val CFG_OPTION: String = "--cfg"
private const val BMM_CFG_OPTION: String = "--bmm-cfg"
private const val TREE_WIDTH: Int = 380
