package com.nashrulmalik.awqat.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.PrayerAlarm
import java.io.File

/** [uri] is what [PrayerAlarm.sound] keeps. */
data class Sound(val uri: String, val title: String)

/** The sounds that an alarm can have: the phone's own, and copies of files that the user has added. */
object Sounds {
    /** Copies, since a file may be moved or lie in the cloud, and readable before the phone is unlocked. Too large for the backup. */
    private fun folder(context: Context) = File(context.createDeviceProtectedStorageContext().noBackupFilesDir, "sounds")

    fun ofPhone(context: Context): List<Sound> = runCatching {
        val manager = RingtoneManager(context.applicationContext).apply { setType(RingtoneManager.TYPE_ALARM) }
        manager.cursor.use { cursor ->
            List(cursor.count) { i ->
                cursor.moveToPosition(i)
                Sound(manager.getRingtoneUri(i).toString(), cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX))
            }
        }
    }.getOrDefault(emptyList())

    fun ofUser(context: Context): List<Sound> = folder(context).listFiles().orEmpty().filter { !it.name.startsWith(PART) }
        .map { Sound(Uri.fromFile(it).toString(), it.nameWithoutExtension) }.sortedBy { it.title.lowercase() }

    /** Null if it is not a sound that this phone can play. Takes a while. */
    fun add(context: Context, source: Uri, isPlayable: (File) -> Boolean = ::hasSound): Sound? {
        val folder = folder(context).apply { mkdirs() }
        val part = File.createTempFile(PART, null, folder)
        return runCatching {
            context.contentResolver.openInputStream(source)!!.use { input -> part.outputStream().use(input::copyTo) }
            check(isPlayable(part))
            val name = (name(context, source) ?: context.getString(R.string.alarm_sound)).replace(Regex("[/\\\\\\p{Cntrl}]"), " ").trim(' ', '.').takeLast(60)
            val target = generateSequence(1) { it + 1 }
                .map { n -> File(folder, if (n == 1) name else "${name.substringBeforeLast('.')} ($n).${name.substringAfterLast('.', "")}") }
                .first { !it.exists() }
            check(part.renameTo(target))
            Sound(Uri.fromFile(target).toString(), target.nameWithoutExtension)
        }.getOrNull().also { part.delete() }
    }

    fun remove(context: Context, sound: Sound) {
        ofUserFile(context, sound.uri)?.delete()
    }

    /** What the user calls [sound], or null if it is gone. */
    fun title(context: Context, sound: String?): String? {
        if (sound == PrayerAlarm.SILENT) return context.getString(R.string.sound_silent)
        if (sound == null) {
            val actual = runCatching { RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM) }.getOrNull()
            val name = actual?.let { title(context, it.toString()) }
            return if (name == null) context.getString(R.string.alarm_default_sound) else context.getString(R.string.sound_default, name)
        }
        if (Uri.parse(sound).scheme == "file") return ofUserFile(context, sound)?.nameWithoutExtension
        val listed = runCatching {
            context.contentResolver.query(Uri.parse(sound), arrayOf(MediaStore.Audio.Media.TITLE), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return listed ?: runCatching { RingtoneManager.getRingtone(context, Uri.parse(sound))?.getTitle(context) }.getOrNull()
    }

    /** Plays at the volume of alarms; null for the default sound. */
    fun play(context: Context, sound: String?, loop: Boolean): Ringtone? = runCatching {
        val uri = sound?.let(Uri::parse) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (uri.scheme == "file" && ofUserFile(context, uri.toString()) == null) return null
        RingtoneManager.getRingtone(context, uri)?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            isLooping = loop
            play()
        }?.takeIf { it.isPlaying }
    }.getOrNull()

    private fun ofUserFile(context: Context, uri: String): File? =
        Uri.parse(uri).path?.let { File(folder(context), File(it).name) }?.takeIf { it.exists() }

    private fun name(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }?.takeIf { it.isNotBlank() }

    private fun hasSound(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null
        } finally {
            retriever.release()
        }
    }

    private const val PART = ".part"
}
