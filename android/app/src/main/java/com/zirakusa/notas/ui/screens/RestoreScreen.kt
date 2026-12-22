package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Backup
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.theme.NotesColors

/**
 * «Restaurar»: what the opened backup holds, and what to bring back — «Todo», one folder, or the notes you tick.
 * Nothing on the phone is replaced; notes already here are skipped. Locked notes ask for the phone's lock first.
 */
@Composable fun RestoreScreen(state: NotesState, c: Backup.Content, date: (Long) -> String, onRestore: (Backup.Plan) -> Unit, onBack: () -> Unit) {
    var selection by remember(c) { mutableStateOf<Backup.Selection>(Backup.Selection.All) }
    val plan = remember(c, selection, state.notes) { state.restorePlan(c, selection) }
    Column(Modifier.fillMaxSize().background(NotesColors.Background).statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = onBack)
            Column(Modifier.padding(start = 16.dp)) {
                Text(stringResource(R.string.backup_restore), fontSize = 24.sp)
                Text(stringResource(R.string.backup_of, date(c.createdAt)), color = NotesColors.Muted, fontSize = 14.sp)
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Choice(stringResource(R.string.restore_all), pluralStringResource(R.plurals.notes_count, c.notes.size, c.notes.size), selection == Backup.Selection.All) {
                selection = Backup.Selection.All } }
            item { Choice(stringResource(R.string.uncategorized), null, selection == Backup.Selection.InFolder(null)) { selection = Backup.Selection.InFolder(null) } }
            items(c.folders, key = { "f${it.id}" }) { f ->
                Choice(f.name, null, selection == Backup.Selection.InFolder(f.id)) { selection = Backup.Selection.InFolder(f.id) }
            }
            item { Text(stringResource(R.string.restore_pick_notes), color = NotesColors.Muted, modifier = Modifier.padding(top = 8.dp)) }
            items(c.notes, key = { "n${it.id}" }) { n ->
                val ids = (selection as? Backup.Selection.Notes)?.ids.orEmpty()
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NotesColors.Card).clickable {
                    val next = if (n.id in ids) ids - n.id else ids + n.id
                    selection = if (next.isEmpty()) Backup.Selection.All else Backup.Selection.Notes(next)
                }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tick(n.id in ids)
                    Text(NotesRules.displayTitle(n).ifEmpty { "—" }, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (n.locked) Icon(Icons.Outlined.Lock, stringResource(R.string.locked), tint = NotesColors.Muted)
                }
            }
        }
        Column(Modifier.navigationBarsPadding().padding(vertical = 12.dp)) {
            Text(stringResource(R.string.restore_summary, plan.notes.size, plan.newFolders.size, plan.tasks.size, plan.skipped), color = NotesColors.Muted, fontSize = 14.sp)
            if (plan.locked > 0) Text(stringResource(R.string.restore_locked), color = NotesColors.Muted, fontSize = 14.sp)
            val enabled = plan.notes.isNotEmpty() || plan.tasks.isNotEmpty()
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(54.dp).clip(CircleShape).background(if (enabled) NotesColors.Accent else NotesColors.Chip)
                .clickable(enabled = enabled) { onRestore(plan) }, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.restore_now), color = if (enabled) NotesColors.OnAccent else NotesColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            }
        }
    }
}

@Composable private fun Choice(title: String, subtitle: String?, on: Boolean, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) NotesColors.Chip else NotesColors.Card).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.height(20.dp).padding(end = 12.dp)) { Tick(on) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp)
            subtitle?.let { Text(it, color = NotesColors.Muted, fontSize = 13.sp) }
        }
    }
