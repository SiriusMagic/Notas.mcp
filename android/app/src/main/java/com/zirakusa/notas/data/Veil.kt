package com.zirakusa.notas.data

/**
 * What may leave the app: the only door for the notes, tasks and folders that go to Arka or Inicio. [Secrets] finds the
 * codes, passwords, cards and accounts; here they become «•». A note is read whole (folder, title and text together), so
 * «PIN banco» as the title and «4821» as the text is still a code; and under a title or a heading like «Contraseñas» short
 * lines are hidden too, because a password can look like any word.
 */
class Veil {
    /** Something of what was shown was hidden. */
    var hid = false; private set

    /** A note as it may leave, and whether something of it was [hidden]. */
    class Seen(val note: Note, val hidden: Boolean)

    fun text(text: String): String = show(text, Secrets.hidden(text)).also { if (it != text) hid = true }
    fun task(t: Task) = t.copy(text = text(t.text))
    fun note(n: Note, folders: List<Folder>): Note = of(n, folders).also { if (it.hidden) hid = true }.note
    /** [s] goes out: what it hid counts. */
    fun out(s: Seen): Note = s.note.also { if (s.hidden) hid = true }

    companion object {
        fun of(n: Note, folders: List<Folder>): Seen {
            val folder = folders.firstOrNull { it.id == n.folderId }?.name.orEmpty()
            val whole = n.title + "\n" + n.body
            val marks = marks(whole)
            // The marks of size, colour, photos… are not words: a code with one of them inside is still a code.
            val at = whole.indices.filter { !marks[it] }.toIntArray()
            val clean = String(CharArray(at.size) { whole[at[it]] })
            val hidden = Secrets.hidden(clean, Secrets.level(folder)) ?: BooleanArray(clean.length)
            named(clean, names(folder) || names(n.title), hidden)
            if (hidden.none { it }) return Seen(n, false)
            val out = whole.toCharArray()
            hidden.forEachIndexed { i, h -> if (h && !out[at[i]].isWhitespace()) out[at[i]] = '•' }
            return Seen(n.copy(title = String(out, 0, n.title.length), body = String(out, n.title.length + 1, n.body.length)), true)
        }

        private fun show(text: String, hidden: BooleanArray?) = if (hidden == null) text else
            String(CharArray(text.length) { if (hidden[it] && !text[it].isWhitespace()) '•' else text[it] })

        private val STYLE = Regex("\\[(size|color|bg)=[^\\]\\n]{1,10}\\]|\\[/(size|color|bg)\\]|\\[/?(center|right)\\]")
        private val FILE = Regex("(?m)^\\[(img|audio):[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.[A-Za-z0-9]{1,5}\\]$")

        private fun marks(text: String) = BooleanArray(text.length).also { out ->
            (STYLE.findAll(text) + FILE.findAll(text)).forEach { m -> for (i in m.range) out[i] = true }
        }

        /** Lines under a name like «Contraseñas»: what follows «:», «=», a tab or a table bar, or the whole of a short line. */
        private fun named(text: String, all: Boolean, hidden: BooleanArray) {
            var start = text.indexOf('\n') + 1                                                       // past the title
            var heading = false
            while (start < text.length) {
                val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
                val line = text.substring(start, end)
                val from = start + TextEdits.prefixOf(line).length
                val body = text.substring(from, end)
                val cut = body.trimStart('|', ' ').let { b -> SPLIT.find(b)?.let { body.length - b.length + it.range.last + 1 } }
                val words = body.split(' ', '\t').count { w -> w.any { it.isLetterOrDigit() } }
                when {
                    words == 0 && body.isBlank() -> heading = false
                    cut == null && words <= 4 && names(body) -> heading = true
                    !all && !heading -> Unit
                    cut != null -> for (i in from + cut until end) hidden[i] = true
                    words <= 3 -> for (i in from until end) hidden[i] = true
                }
                start = end + 1
            }
        }
        private val SPLIT = Regex("[:=|\\t]| [-–—] ")

        /** «Contraseñas», «Claves del banco», «PIN»: what comes under it is a secret. */
        private fun names(text: String) = NotesRules.fold(text).split(WORD).any { w -> w in NAMES || STARTS.any(w::startsWith) }
        private val WORD = Regex("[^\\p{L}\\p{N}]+")
        private val NAMES = setOf("clave", "claves", "pin", "pins", "pines", "nip", "nips", "pass", "passwd", "pwd", "senha", "senhas", "cvv", "token", "tokens")
        private val STARTS = listOf("contrasen", "password", "passcode", "passphrase", "credencial", "credential")

        /** For a person's eyes before saying yes: characters that show nothing, or turn the order of the text around, as «�». */
        fun plain(text: String): String = buildString(text.length) {
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                i += Character.charCount(cp)
                if (cp != '\n'.code && cp != '\t'.code && (Character.getType(cp).toByte() in UNSEEN || cp in BLANKS)) append('\uFFFD') else appendCodePoint(cp)
            }
        }
        private val UNSEEN = setOf(Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
            Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR)
        private val BLANKS = setOf(0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800)
    }
}
