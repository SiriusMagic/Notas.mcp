package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.familia.ui.FamiliaEmptyState
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Section
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.theme.Covers
import com.zirakusa.notas.ui.theme.NotesColors

/**
 * «Administrar» carpetas: rename, cover (colour or picture), move up or down, and delete (asks first; the notes go back
 * to «Sin categoría»). The fixed folders are not here: they cannot be changed.
 */
@Composable fun FoldersScreen(state: NotesState, onNew: () -> Unit, onDelete: (Long) -> Unit, onCoverPicture: (Long) -> Unit, onBack: () -> Unit) {
    var renaming by remember { mutableStateOf<Folder?>(null) }
    var covering by remember { mutableStateOf<Folder?>(null) }
    Column(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = onBack)
            Text(stringResource(R.string.manage_folders), Modifier.weight(1f).padding(start = 16.dp), fontSize = 26.sp)
            RoundButton(Icons.Outlined.Add, stringResource(R.string.new_folder), onClick = onNew)
        }
        if (state.folders.isEmpty()) FamiliaEmptyState(Icons.Outlined.Add, stringResource(R.string.no_folders), stringResource(R.string.no_folders_text),
            Modifier.padding(top = 40.dp), stringResource(R.string.new_folder), onNew)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(state.folders, key = { _, f -> f.id }) { i, f ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(NotesColors.Card).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable { covering = f }) { CoverIcon(f, state.attachmentDir, 34) }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(f.name, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(state.count(Section.InFolder(f.id)).toString(), color = NotesColors.Muted, fontSize = 14.sp)
                    }
                    IconButton({ state.moveFolder(f.id, -1) }, enabled = i > 0) { Icon(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.move_up)) }
                    IconButton({ state.moveFolder(f.id, 1) }, enabled = i < state.folders.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.move_down)) }
                    IconButton({ renaming = f }) { Icon(Icons.Outlined.Edit, stringResource(R.string.rename)) }
                    IconButton({ onDelete(f.id) }) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete), tint = NotesColors.Danger) }
                }
            }
        }
    }
    renaming?.let { f ->
        val empty = stringResource(R.string.folder_name_empty)
        val repeated = stringResource(R.string.folder_name_repeated)
        InputDialog(stringResource(R.string.rename), f.name, 60, { renaming = null }, { state.renameFolder(f.id, it); renaming = null }, check = { name ->
            when (NotesRules.folderName(name, state.folders.filter { it.id != f.id }.map { it.name })) {
                NotesRules.FolderName.EMPTY -> empty; NotesRules.FolderName.REPEATED -> repeated; null -> null
            }
        })
    }
    covering?.let { f -> CoverPanel(f, { state.coverFolder(f.id, it); covering = null }, { onCoverPicture(f.id); covering = null }) { covering = null } }
}

/** «Portada»: no cover, one of the colours, or a picture from the gallery. */
@Composable private fun CoverPanel(f: Folder, onPick: (Int) -> Unit, onPicture: () -> Unit, onDone: () -> Unit) = BottomPanel(onDone) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Palette, null, tint = NotesColors.Muted)
        Text(stringResource(R.string.cover), Modifier.padding(start = 10.dp), fontSize = 20.sp)
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(Covers.all) { i, brush ->
            val on = f.coverFile == null && f.cover == i
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).then(if (brush != null) Modifier.background(brush) else Modifier.background(NotesColors.Chip))
                .border(3.dp, if (on) NotesColors.Accent else Color.Transparent, RoundedCornerShape(14.dp)).clickable { onPick(i) },
                contentAlignment = Alignment.Center) {
                if (brush == null) Icon(Icons.Outlined.Block, stringResource(R.string.no_cover), tint = NotesColors.Muted)
            }
        }
    }
    Row { Tile(Icons.Outlined.Image, stringResource(R.string.cover_picture), onClick = onPicture) }
}
