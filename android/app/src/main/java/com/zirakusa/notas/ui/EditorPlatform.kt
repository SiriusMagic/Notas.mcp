package com.zirakusa.notas.ui

import android.graphics.Bitmap
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Links
import java.io.File

/** Plays a voice recording (MediaPlayer in the app; nothing in tests). One at a time. */
interface SoundPlayer {
    fun play(file: File, from: Int = 0): Boolean = false
    fun pause() = Unit
    fun seek(ms: Int) = Unit
    fun playing(file: File): Boolean = false
    fun position(file: File): Int = 0
}

/** «Compartir»: as text (as before), as a PDF or as a picture. */
enum class ShareKind { TEXT, PDF, IMAGE }

/** What the editor asks of the phone (camera, gallery, dictation, sharing, microphone…). Tests use the empty default. */
interface EditorPlatform {
    fun takePhoto() = Unit
    fun pickPhoto() = Unit
    fun recognizeText() = Unit
    fun dictate() = Unit
    fun share() = Unit
    fun pinToHome() = Unit
    fun compressImages() = Unit
    fun saveDrawing(bitmap: Bitmap) = Unit
    /** Before the first reminder: asks to show notifications (Android 13+). */
    fun allowNotifications() = Unit
    /** ✦ «Generar»: Arka, by IPC (nothing in tests). */
    val ai: AiClient get() = AiClient.Missing

    /** «Grabar»: the microphone, asked only when the person taps «Grabar», after the explanation. */
    val audio: AudioEngine get() = object : AudioEngine {}
    val player: SoundPlayer get() = object : SoundPlayer {}
    fun canRecord(): Boolean = false
    fun askMicrophone(done: (Boolean) -> Unit) = done(false)
    /** «Elegir de grabaciones»: a sound file chosen with the system picker, copied into the note. */
    fun pickRecording() = Unit

    /** PDF pages or the long picture for the preview (null: too long). */
    fun previewPdf(watermark: Boolean, width: Int): List<Bitmap>? = null
    fun previewImage(watermark: Boolean): Bitmap? = null
    /** Opens the share sheet with the PDF or picture. */
    fun send(kind: ShareKind, watermark: Boolean) = Unit
    /** Saves the PDF or picture where the person chooses (system file picker). */
    fun save(kind: ShareKind, watermark: Boolean) = Unit

    /** «Fondo propio»: a picture from the gallery as the note's background. */
    fun pickBackdrop() = Unit
    /** «Recortar» / doodle: [bitmap] replaces the photo [a]. */
    fun replacePhoto(a: Attachment, bitmap: Bitmap) = Unit
    /** «Guardar imagen»: a copy of a photo or drawing where the person chooses. */
    fun exportFile(a: Attachment) = Unit
    /** A tap on a detected link: open, call, write, add as contact or copy. */
    fun link(link: Links.Link, action: LinkAction) = Unit
}

enum class LinkAction { OPEN, CALL, MESSAGE, CONTACT, COPY }
