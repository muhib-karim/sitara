package app.sitara.music.core.player

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect

internal class SystemEqualiserSession(private val announce: (open: Boolean, sessionId: Int) -> Unit) {
    private var openSession = NO_SESSION

    fun update(wanted: Boolean, sessionId: Int) {
        val next = if (wanted) sessionId else NO_SESSION
        if (next == openSession) return
        if (openSession != NO_SESSION) announce(false, openSession)
        if (next != NO_SESSION) announce(true, next)
        openSession = next
    }

    fun close() = update(false, NO_SESSION)

    companion object {
        const val NO_SESSION = 0
    }
}

fun Context.hasSystemEqualiser(): Boolean = packageManager.queryIntentActivities(Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL), 0).isNotEmpty()

fun systemEqualiserPanel(context: Context, sessionId: Int): Intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
    .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
    .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
    .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
