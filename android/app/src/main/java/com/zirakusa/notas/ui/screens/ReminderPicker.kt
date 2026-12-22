package com.zirakusa.notas.ui.screens

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.notas.data.Repeat
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.zirakusa.notas.R
import com.zirakusa.notas.ui.theme.NotesColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * «Recordatorio»: a day, then an hour, then «Repetir» and (for notes) the style: «Aviso» (a notification) or «Alarma»
 * (full screen with sound, also over the lock screen). [onPick] gets the moment, or null for «Quitar» (when [current] exists).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ReminderPicker(current: Long?, repeat: Repeat, alarm: Boolean, onPick: (Long?, Repeat, Boolean) -> Unit, onCancel: () -> Unit,
    withStyle: Boolean = true) {
    val zone = ZoneId.systemDefault()
    val start = current?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: Instant.now().atZone(zone).plusHours(1)
    val date = rememberDatePickerState(start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    val time = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var at by remember { mutableStateOf<Long?>(null) }
    var every by remember { mutableStateOf(repeat) }
    var loud by remember { mutableStateOf(alarm) }
    val clear: @Composable () -> Unit = { if (current != null) TextButton({ onPick(null, Repeat.ONCE, false) }) { Text(stringResource(R.string.remove), color = NotesColors.Danger) } else TextButton(onCancel) { Text(stringResource(R.string.cancel)) } }
    when {
        day == null -> DatePickerDialog(onCancel, confirmButton = {
            TextButton({ day = date.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } }) { Text(stringResource(R.string.next)) }
        }, dismissButton = clear) { DatePicker(date) }
        at == null -> AlertDialog(onCancel, confirmButton = {
            TextButton({ at = day!!.atTime(LocalTime.of(time.hour, time.minute)).atZone(zone).toInstant().toEpochMilli() }) { Text(stringResource(R.string.next)) }
        }, dismissButton = clear, text = { TimePicker(time) })
        else -> AlertDialog(onCancel, confirmButton = { TextButton({ onPick(at, every, loud && withStyle) }) { Text(stringResource(R.string.done)) } },
            dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.repeat)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Repeat.entries.forEach { r ->
                        Row(Modifier.fillMaxWidth().clickable { every = r }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(every == r, { every = r })
                            Text(repeatName(r))
                        }
                    }
                    if (withStyle) {
                        Text(stringResource(R.string.reminder_style), Modifier.padding(top = 12.dp, bottom = 4.dp), color = NotesColors.Muted)
                        listOf(false to R.string.banner_style, true to R.string.alarm_style).forEach { (value, label) ->
                            Row(Modifier.fillMaxWidth().clickable { loud = value }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(loud == value, { loud = value })
                                Text(stringResource(label))
                            }
                        }
                        if (loud) Text(stringResource(R.string.alarm_style_help), color = NotesColors.Muted, fontSize = 13.sp)
                    }
                }
            })
    }
}
