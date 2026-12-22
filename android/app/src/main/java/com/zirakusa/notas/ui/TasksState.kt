package com.zirakusa.notas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.notas.data.NoteStore
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.data.TaskSort

/** «Tareas»: short lines to tick off. [editing] is the task in the «Nueva tarea» / edit dialog. */
class TasksState(
    private val store: NoteStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val reminders: ReminderScheduler = object : ReminderScheduler {},
    private val onChange: () -> Unit = {},
) {
    var tasks by mutableStateOf(store.tasks()); private set
    var editing by mutableStateOf<Task?>(null); private set

    /** «Ordenar»: newest first or by reminder time. */
    var sort by mutableStateOf(TaskSort.of(store.setting(SORT)) ?: TaskSort.RECENT); private set
    fun changeSort(next: TaskSort) { sort = next; store.putSetting(SORT, next.key) }

    fun visible(query: String) = NotesRules.visibleTasks(tasks, query, sort)

    fun startNew() { editing = Task(text = "") }
    fun edit(task: Task) { editing = task }
    fun cancel() { editing = null }

    /**
     * «Hecho»: keeps the text (one line, at most 500 characters) and the reminder ([remindAt] null = none, a past
     * time is dropped); an empty text sends the task to the trash.
     */
    fun done(text: String, remindAt: Long? = editing?.remindAt, repeat: Repeat = editing?.repeat ?: Repeat.ONCE) {
        val task = editing ?: return
        editing = null
        val clean = text.replace('\n', ' ').trim().take(500)
        val now = clock()
        val remind = remindAt?.takeIf { it > now }
        if (clean.isEmpty()) {
            if (task.id != 0L) { reminders.cancel(TASK, task.id); store.saveTask(task.copy(deletedAt = now, remindAt = null)) }
        } else {
            val saved = task.copy(text = clean, remindAt = remind, repeat = if (remind == null) Repeat.ONCE else repeat, createdAt = task.createdAt.takeIf { it > 0 } ?: now,
                updatedAt = if (clean != task.text || task.id == 0L) now else task.updatedAt)
            val id = store.saveTask(saved)
            if (remind != null && !saved.done) reminders.set(TASK, id, remind, clean) else reminders.cancel(TASK, id)
        }
        reload()
    }

    fun toggle(task: Task) {
        val next = task.copy(done = !task.done, updatedAt = clock())
        store.saveTask(next)
        if (next.done) reminders.cancel(TASK, task.id) else next.remindAt?.takeIf { it > clock() }?.let { reminders.set(TASK, task.id, it, task.text) }
        reload()
    }

    /** «Eliminar»: to the tasks' «Eliminadas recientemente» (30 days); [restore] brings it back. */
    fun delete(task: Task) { editing = null; reminders.cancel(TASK, task.id); store.saveTask(task.copy(deletedAt = clock(), remindAt = null)); reload() }

    /** The tasks' trash, newest first; the ones past 30 days are removed when it is read. */
    var trash by mutableStateOf(emptyList<Task>()); private set
    var showTrash by mutableStateOf(false); private set
    fun openTrash(open: Boolean = true) { showTrash = open; if (open) loadTrash() }
    private fun loadTrash() {
        val now = clock()
        store.trashedTasks().filter { NotesRules.taskExpired(it, now) }.forEach { store.deleteTask(it.id) }
        trash = store.trashedTasks().sortedByDescending { it.deletedAt }
    }
    fun restore(task: Task) { store.saveTask(task.copy(deletedAt = null)); loadTrash(); reload() }
    /** «Eliminar definitivamente»: only after the person said yes in the dialog on the phone. */
    fun deleteForever(task: Task) { store.deleteTask(task.id); loadTrash() }

    /** «Seleccionar»: ids chosen with a long press; acts on all of them at once. */
    var selected by mutableStateOf(emptySet<Long>()); private set
    val selecting get() = selected.isNotEmpty()
    fun select(task: Task) { selected = if (task.id in selected) selected - task.id else selected + task.id }
    fun selectAll(list: List<Task>) { selected = list.map { it.id }.toSet() }
    fun clearSelection() { selected = emptySet() }
    fun completeSelected(done: Boolean = true) {
        tasks.filter { it.id in selected }.forEach { if (it.done != done) toggleQuiet(it) }
        selected = emptySet(); reload()
    }
    fun deleteSelected() {
        val now = clock()
        tasks.filter { it.id in selected }.forEach { reminders.cancel(TASK, it.id); store.saveTask(it.copy(deletedAt = now, remindAt = null)) }
        selected = emptySet(); reload()
    }
    private fun toggleQuiet(task: Task) {
        val next = task.copy(done = !task.done, updatedAt = clock())
        store.saveTask(next)
        if (next.done) reminders.cancel(TASK, task.id) else next.remindAt?.takeIf { it > clock() }?.let { reminders.set(TASK, task.id, it, task.text) }
    }

    /** «Buscar en tareas»: the tasks' own search box. */
    var query by mutableStateOf(""); private set
    fun search(text: String) { query = text.take(200) }

    /** The list cut in «Vencidas», «Hoy», «Más tarde», «Sin fecha» and «Completadas». */
    fun sections(query: String) = NotesRules.taskSections(visible(query), clock())

    /** Reminders still to come, to set again after the phone restarts. */
    fun upcomingReminders(): List<Task> = store.tasks().filter { !it.done && (it.remindAt ?: 0) > clock() }

    private fun reload() { tasks = store.tasks(); onChange() }

    /** Reads the tasks again (an AI or the widget changed them). */
    fun refresh() { tasks = store.tasks() }

    companion object {
        const val TASK = "task"
        private const val SORT = "task_sort"
    }
}
