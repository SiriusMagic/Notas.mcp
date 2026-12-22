package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.familia.ui.FamiliaCaption
import com.zirakusa.familia.ui.FamiliaGroup
import com.zirakusa.familia.ui.FamiliaItem
import com.zirakusa.familia.ui.FamiliaSwitch
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Backup
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.theme.NotesColors

/** What «Copias locales» asks of the phone: the system file picker and the share sheet. */
class BackupActions(
    val create: (withLocked: Boolean) -> Unit = {}, val share: (withLocked: Boolean) -> Unit = {}, val open: () -> Unit = {},
    val import: () -> Unit = {}, val restore: (Backup.Plan) -> Unit = {},
)

/**
 * «Copias locales»: make a backup file where you choose (no storage permission), share one to another phone, open one
 * to restore it (whole, a folder or some notes) and import text or Markdown files as notes. Locked notes go only if
 * you switch them on and the phone's lock says yes; the trash never goes.
 */
@Composable fun BackupScreen(state: NotesState, a: BackupActions, date: (Long) -> String, onBack: () -> Unit) {
    state.restoring?.let { return RestoreScreen(state, it, date, a.restore) { state.restoring = null } }
    var withLocked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = onBack)
            Text(stringResource(R.string.local_backups), Modifier.padding(start = 16.dp), fontSize = 26.sp)
        }
        val last = state.lastBackup
        Text(last?.let { stringResource(R.string.backup_last, date(it.first), it.second / 1024) } ?: stringResource(R.string.backup_never), color = NotesColors.Muted)
        FamiliaGroup {
            FamiliaItem(Icons.Outlined.Backup, stringResource(R.string.backup_create), stringResource(R.string.backup_create_text)) { a.create(withLocked) }
            FamiliaItem(Icons.Outlined.Share, stringResource(R.string.backup_share), stringResource(R.string.backup_share_text)) { a.share(withLocked) }
            FamiliaSwitch(stringResource(R.string.backup_locked), stringResource(R.string.backup_locked_text), withLocked) { withLocked = it }
        }
        FamiliaGroup {
            FamiliaItem(Icons.Outlined.Restore, stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_text), onClick = a.open)
            FamiliaItem(Icons.Outlined.FileOpen, stringResource(R.string.import_files), stringResource(R.string.import_files_text), onClick = a.import)
        }
        FamiliaCaption(stringResource(R.string.backup_help))
    }
}
