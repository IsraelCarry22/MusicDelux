package com.musicdelux.player.ui

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.musicdelux.player.data.Song
import java.io.File

/** Acciones sobre el archivo de la canción: tono de llamada y borrado. */
object SongFiles {

    enum class RingtoneResult { OK, NEEDS_PERMISSION, FAILED }

    fun setRingtone(context: Context, song: Song): RingtoneResult {
        if (!Settings.System.canWrite(context)) {
            // Android exige que el usuario active "Modificar ajustes del sistema" para esta app.
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return RingtoneResult.NEEDS_PERMISSION
        }
        return runCatching {
            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, song.uri)
            RingtoneResult.OK
        }.getOrDefault(RingtoneResult.FAILED)
    }

    /**
     * Borrado para Android 10 o menor. En Android 10 puede requerir confirmación del sistema:
     * en ese caso llama a [deleteLauncher] con el IntentSender y devuelve false.
     */
    fun deleteLegacy(context: Context, songs: List<Song>, deleteLauncher: ((IntentSender) -> Unit)?): Boolean {
        val resolver = context.contentResolver
        for (s in songs) {
            try {
                val rows = resolver.delete(s.uri, null, null)
                if (rows == 0) File(s.path).delete()
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException && deleteLauncher != null) {
                    deleteLauncher(e.userAction.actionIntent.intentSender)
                    return false
                }
                return false
            }
        }
        return true
    }
}
