package com.zirakusa.notas

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.zirakusa.notas.data.NoteStore
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.Repeats
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.data.Weekly
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.ReminderScheduler
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.widget.Widgets

/**
 * Reminders of notes and tasks and the weekly summary: one alarm each (the same inexact alarm as before 1.0.0, which
 * Android may hold a few minutes while the phone sleeps; no exact-alarm permission). When it rings, a notification with
 * «Hecho», «Posponer 10 min» and «Descartar» that opens the note (or «Tareas»); with the alarm style, also a full
 * screen with sound. A repeating reminder sets its next time when it rings.
 */
class AlarmReminders(private val context: Context) : ReminderScheduler {
    override fun set(kind: String, id: Long, at: Long, text: String) {
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(kind, id, text))
    }

    override fun cancel(kind: String, id: Long) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(kind, id, ""))
    }

    private fun pending(kind: String, id: Long, text: String): PendingIntent = PendingIntent.getBroadcast(
        context, requestCode(kind, id),
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_ID, id).putExtra(EXTRA_TEXT, text),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val EXTRA_KIND = "kind"
        const val EXTRA_ID = "id"
        const val EXTRA_TEXT = "text"
        const val CHANNEL = "reminders"
        const val ALARM_CHANNEL = "alarms"
        const val DONE = "com.zirakusa.notas.reminder.DONE"
        const val SNOOZE = "com.zirakusa.notas.reminder.SNOOZE"
        const val DISMISS = "com.zirakusa.notas.reminder.DISMISS"
        fun requestCode(kind: String, id: Long) = when (kind) { NotesState.NOTE -> 0; TasksState.TASK -> 1; else -> 2 } + (id * 4).toInt()

        /** Sets again every reminder still to come (after a restart), moving repeating ones to their next time. */
        fun restoreAll(context: Context, store: NoteStore, now: Long = System.currentTimeMillis()) {
            val alarms = AlarmReminders(context)
            store.notes().filter { it.deletedAt == null && it.remindAt != null }.forEach { n ->
                val at = Repeats.upcoming(n.remindAt!!, n.repeat, now) ?: return@forEach
                if (at != n.remindAt) store.save(n.copy(remindAt = at))
                alarms.set(NotesState.NOTE, n.id, at, NotesRules.displayTitle(n))
            }
            store.tasks().filter { !it.done && it.remindAt != null }.forEach { t ->
                val at = Repeats.upcoming(t.remindAt!!, t.repeat, now) ?: return@forEach
                if (at != t.remindAt) store.saveTask(t.copy(remindAt = at))
                alarms.set(TasksState.TASK, t.id, at, t.text)
            }
            if (store.setting("weekly") == "1") alarms.set(NotesState.SUMMARY, 1, Weekly.next(now), "")
        }
    }
}

/** The alarm rang, or a button of its notification was tapped. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(AlarmReminders.EXTRA_KIND) ?: return
        val id = intent.getLongExtra(AlarmReminders.EXTRA_ID, 0)
        val store = SqlNoteStore(context.applicationContext)
        val code = AlarmReminders.requestCode(kind, id)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        when (intent.action) {
            AlarmReminders.DISMISS -> return manager.cancel(code)
            AlarmReminders.SNOOZE -> {
                manager.cancel(code)
                return AlarmReminders(context).set(kind, id, System.currentTimeMillis() + Repeats.SNOOZE_MS, intent.getStringExtra(AlarmReminders.EXTRA_TEXT).orEmpty())
            }
            AlarmReminders.DONE -> { manager.cancel(code); done(store, kind, id); Widgets.refresh(context); return }
        }
        if (kind == NotesState.SUMMARY) return summary(context, store, manager)
        val (text, alarm) = when (kind) {
            NotesState.NOTE -> store.notes().firstOrNull { it.id == id && it.deletedAt == null }
                // What is behind the phone's lock doesn't show in a notification or over the lock screen.
                ?.let { (if (it.locked) context.getString(R.string.locked_note) else NotesRules.displayTitle(it)) to it.alarm }
            else -> store.tasks().firstOrNull { it.id == id && !it.done }?.let { it.text to false }
        } ?: return
        next(context, store, kind, id)
        show(context, manager, kind, id, text.ifEmpty { intent.getStringExtra(AlarmReminders.EXTRA_TEXT).orEmpty() }, alarm)
    }

    /** A repeating reminder moves to its next time (and its alarm is set); a single one stays until «Hecho» or edited. */
    private fun next(context: Context, store: NoteStore, kind: String, id: Long) {
        val now = System.currentTimeMillis()
        if (kind == NotesState.NOTE) store.notes().firstOrNull { it.id == id }?.let { n ->
            if (n.repeat == Repeat.ONCE || n.remindAt == null) return
            val at = Repeats.upcoming(n.remindAt, n.repeat, now) ?: return
            store.save(n.copy(remindAt = at)); AlarmReminders(context).set(kind, id, at, NotesRules.displayTitle(n))
        } else store.tasks().firstOrNull { it.id == id }?.let { t ->
            if (t.repeat == Repeat.ONCE || t.remindAt == null) return
            val at = Repeats.upcoming(t.remindAt, t.repeat, now) ?: return
            store.saveTask(t.copy(remindAt = at)); AlarmReminders(context).set(kind, id, at, t.text)
        }
    }

    /** «Hecho»: a note's single reminder goes away; a task is ticked (and its alarms stop). */
    private fun done(store: NoteStore, kind: String, id: Long) {
        if (kind == NotesState.NOTE) store.notes().firstOrNull { it.id == id }?.let { if (it.repeat == Repeat.ONCE) store.save(it.copy(remindAt = null)) }
        else store.tasks().firstOrNull { it.id == id }?.let { store.saveTask(it.copy(done = true, updatedAt = System.currentTimeMillis())) }
    }

    private fun show(context: Context, manager: NotificationManager, kind: String, id: Long, text: String, alarm: Boolean) {
        manager.createNotificationChannel(NotificationChannel(AlarmReminders.CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(AlarmReminders.ALARM_CHANNEL, context.getString(R.string.alarm_style), NotificationManager.IMPORTANCE_HIGH))
        val code = AlarmReminders.requestCode(kind, id)
        val open = Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(if (kind == NotesState.NOTE) MainActivity.EXTRA_NOTE else MainActivity.EXTRA_TASKS, id)
        fun action(name: String) = PendingIntent.getBroadcast(context, code * 8 + name.length,
            Intent(context, ReminderReceiver::class.java).setAction(name).putExtra(AlarmReminders.EXTRA_KIND, kind)
                .putExtra(AlarmReminders.EXTRA_ID, id).putExtra(AlarmReminders.EXTRA_TEXT, text),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(context, if (alarm) AlarmReminders.ALARM_CHANNEL else AlarmReminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(if (kind == NotesState.NOTE) R.string.reminder_note else R.string.reminder_task))
            .setContentText(text)
            .setAutoCancel(true)
        val openPending = PendingIntent.getActivity(context, code, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        builder.setContentIntent(openPending)
            // Android shows three buttons: «Ver» opens the note (or «Tareas»); swiping the notification away dismisses it.
            .addAction(0, context.getString(R.string.see), openPending)
            .addAction(0, context.getString(R.string.done), action(AlarmReminders.DONE))
            .addAction(0, context.getString(R.string.snooze), action(AlarmReminders.SNOOZE))
            .setDeleteIntent(action(AlarmReminders.DISMISS))
        if (alarm) {
            val screen = Intent(context, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(AlarmReminders.EXTRA_KIND, kind).putExtra(AlarmReminders.EXTRA_ID, id).putExtra(AlarmReminders.EXTRA_TEXT, text)
            builder.setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(PendingIntent.getActivity(context, code + 1_000_000, screen, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE), true)
        }
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) manager.notify(code, builder.build())
    }

    private fun summary(context: Context, store: NoteStore, manager: NotificationManager) {
        if (store.setting("weekly") != "1") return
        val now = System.currentTimeMillis()
        AlarmReminders(context).set(NotesState.SUMMARY, 1, Weekly.next(now), "")
        val (written, open) = Weekly.counts(store.notes(), store.tasks(), now)
        manager.createNotificationChannel(NotificationChannel(AlarmReminders.CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH))
        val tap = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, AlarmReminders.CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.weekly_title))
            .setContentText(context.resources.getQuantityString(R.plurals.weekly_text, written, written, open))
            .setAutoCancel(true).setContentIntent(tap).build()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) manager.notify(AlarmReminders.requestCode(NotesState.SUMMARY, 1), n)
    }
}

/** Alarms are forgotten when the phone restarts: sets again the reminders still to come. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AlarmReminders.restoreAll(context, SqlNoteStore(context.applicationContext))
    }
}
