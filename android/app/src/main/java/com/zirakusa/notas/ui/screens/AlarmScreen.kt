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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.notas.R
import com.zirakusa.notas.ui.theme.NotesColors
import kotlinx.coroutines.delay

/** «Alarma»: full screen (also over the lock screen) with the time, the note or task, and Posponer / Hecho / Descartar. */
@Composable fun AlarmScreen(text: String, onSnooze: () -> Unit, onDone: () -> Unit, onClose: () -> Unit, clock: () -> Long = System::currentTimeMillis) {
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = clock() } }
    Column(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Box(Modifier.weight(1f))
        Icon(Icons.Outlined.Alarm, null, Modifier.size(64.dp), tint = NotesColors.Accent)
        Text(stamp(now, "HH:mm"), fontSize = 72.sp, fontWeight = FontWeight.Bold)
        Text(text.ifBlank { stringResource(R.string.reminder) }, fontSize = 24.sp, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Big(stringResource(R.string.snooze), false, Modifier.weight(1f), onSnooze)
            Big(stringResource(R.string.done), true, Modifier.weight(1f), onDone)
        }
        Text(stringResource(R.string.dismiss), Modifier.clip(CircleShape).clickable(onClick = onClose).padding(14.dp), color = NotesColors.Muted, fontSize = 18.sp)
    }
}

@Composable private fun Big(label: String, main: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.height(64.dp).clip(CircleShape).background(if (main) NotesColors.Accent else NotesColors.Card).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (main) NotesColors.OnAccent else NotesColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
