package com.zirakusa.notas.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.zirakusa.notas.R
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Section
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zirakusa.notas.ui.screens.AskDialog
import com.zirakusa.notas.ui.screens.BackupActions
import com.zirakusa.notas.ui.screens.OfferDialog
import com.zirakusa.notas.ui.screens.BackupScreen
import com.zirakusa.notas.ui.screens.FoldersScreen
import com.zirakusa.notas.ui.screens.stamp
import com.zirakusa.notas.ui.screens.EditorScreen
import com.zirakusa.notas.ui.screens.DrawerLinks
import com.zirakusa.notas.ui.screens.FolderDrawer
import com.zirakusa.notas.ui.screens.SettingsScreen
import com.zirakusa.notas.ui.screens.WidgetKind
import com.zirakusa.notas.ui.screens.WidgetsScreen
import com.zirakusa.notas.ui.screens.InputDialog
import com.zirakusa.notas.ui.screens.NotesScreen
import com.zirakusa.notas.ui.theme.NotesColors
import kotlinx.coroutines.launch

/** What the app asks of the phone outside the editor (widgets, feedback page, Gateway Hub, backups, folder pictures). */
class AppActions(
    val pinWidget: (WidgetKind) -> Unit = {}, val feedback: () -> Unit = {}, val openArka: () -> Unit = {},
    val backup: BackupActions = BackupActions(), val coverPicture: (Long) -> Unit = {},
)

/**
 * Drawer + list, or the editor, and the folder dialogs. [askUnlock] runs the phone's lock and calls its
 * argument when it says yes (opening «Bloqueado»).
 */
@Composable fun NotesApp(
    state: NotesState, tasks: TasksState, askUnlock: (() -> Unit) -> Unit = {}, now: () -> Long = System::currentTimeMillis,
    platform: @Composable (Editing) -> EditorPlatform = { remember { object : EditorPlatform {} } },
    allowNotifications: () -> Unit = {},
    actions: AppActions = AppActions(),
) {
    var deleting by remember { mutableStateOf<Long?>(null) }
    var naming by remember { mutableStateOf(false) }
    val back = { state.page = Page.MAIN }
    HubTold()
    AskDialog(state) { tasks.refresh() }
    OfferDialog(state)
    if (state.intro) return com.zirakusa.notas.ui.screens.WelcomePages { state.intro = false }
    when (state.page) {
        Page.MAIN -> Unit
        Page.SETTINGS -> return SettingsScreen(state, onMcp = actions.openArka, onBack = back)
        Page.WIDGETS -> return WidgetsScreen(NotesRules.visible(state.notes, Section.All), tasks.tasks,
            { NotesRules.shortDate(it.updatedAt, now()) }, actions.pinWidget, back)
        Page.FOLDERS -> {
            FoldersScreen(state, { naming = true }, { deleting = it }, actions.coverPicture, back)
            return FolderDialogs(state, naming, deleting, { naming = false }, { deleting = null })
        }
        Page.BACKUP -> {
            val b = actions.backup
            // Locked notes leave the app only after the phone's lock says yes.
            return BackupScreen(state, BackupActions(
                create = { locked -> if (locked) askUnlock { b.create(true) } else b.create(false) },
                share = { locked -> if (locked) askUnlock { b.share(true) } else b.share(false) },
                open = b.open, import = b.import,
                restore = { plan -> if (plan.locked > 0) askUnlock { b.restore(plan) } else b.restore(plan) },
            ), { stamp(it, "dd/MM/yyyy HH:mm") }, back)
        }
    }
    val e = state.editing
    BoxWithConstraints {
        val wide = maxWidth >= 840.dp
        if (e != null && !wide) return@BoxWithConstraints EditorScreen(state, e, platform(e), now())
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(if (wide && e != null) 0.42f else 1f)) {
                Main(state, tasks, askUnlock, now, allowNotifications, actions, { naming = true }, { deleting = it })
            }
            if (wide && e != null) Box(Modifier.weight(0.58f)) { EditorScreen(state, e, platform(e), now()) }
        }
    }
    FolderDialogs(state, naming, deleting, { naming = false }, { deleting = null })
}

/** The drawer and the list (left pane on big screens). */
@Composable private fun Main(state: NotesState, tasks: TasksState, askUnlock: (() -> Unit) -> Unit, now: () -> Long, allowNotifications: () -> Unit,
    actions: AppActions, onNewFolder: () -> Unit, onDeleteFolder: (Long) -> Unit) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val fixed = mapOf(
        Section.All to stringResource(R.string.all_notes), Section.Uncategorized to stringResource(R.string.uncategorized),
        Section.Locked to stringResource(R.string.locked), Section.Trash to stringResource(R.string.trash),
    )
    ModalNavigationDrawer(
        drawerContent = {
            FolderDrawer(state, { s ->
                state.tab = Tab.NOTES
                if (state.pick(s)) scope.launch { drawer.close() } else askUnlock { state.unlock(); scope.launch { drawer.close() } }
            }, { onNewFolder() }, onDeleteFolder, DrawerLinks(
                widgets = { state.page = Page.WIDGETS; scope.launch { drawer.close() } },
                feedback = actions.feedback,
                settings = { state.page = Page.SETTINGS; scope.launch { drawer.close() } },
                manage = { state.page = Page.FOLDERS; scope.launch { drawer.close() } },
                backup = { state.page = Page.BACKUP; scope.launch { drawer.close() } },
            ))
        },
        drawerState = drawer,
    ) {
        NotesScreen(state, tasks, state.sectionTitle { fixed.getValue(it) }, { NotesRules.shortDate(it.updatedAt, now()) }, allowNotifications,
            marks = { state.kinds[it.id].orEmpty() }, now = now()) { scope.launch { drawer.open() } }
    }
}

/** «Nueva carpeta» and «Eliminar carpeta» (asks first; its notes go back to «Sin categoría»). */
@Composable private fun FolderDialogs(state: NotesState, naming: Boolean, deleting: Long?, doneNaming: () -> Unit, doneDeleting: () -> Unit) {
    if (naming) NameDialog(state.folders.map { it.name }, onDone = { doneNaming(); if (it != null) state.addFolder(it) })
    deleting?.let { id ->
        val name = state.folders.firstOrNull { it.id == id }?.name.orEmpty()
        AlertDialog(doneDeleting,
            confirmButton = { TextButton({ doneDeleting(); state.deleteFolder(id) }) { Text(stringResource(R.string.delete), color = NotesColors.Danger) } },
            dismissButton = { TextButton(doneDeleting) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.delete_folder)) }, text = { Text(stringResource(R.string.delete_folder_info, name)) })
    }
}

@Composable private fun NameDialog(existing: List<String>, onDone: (String?) -> Unit) {
    val empty = stringResource(R.string.folder_name_empty)
    val repeated = stringResource(R.string.folder_name_repeated)
    InputDialog(stringResource(R.string.new_folder), "", 60, { onDone(null) }, { onDone(it) }, check = { name ->
        when (NotesRules.folderName(name, existing)) {
            NotesRules.FolderName.EMPTY -> empty
            NotesRules.FolderName.REPEATED -> repeated
            null -> null
        }
    })
}
