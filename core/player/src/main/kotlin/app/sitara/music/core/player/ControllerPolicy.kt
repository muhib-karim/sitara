package app.sitara.music.core.player

import androidx.media3.common.Player

data class ControllerIdentity(
    val packageName: String,
    val uid: Int,
    val isTrusted: Boolean,
    val isMediaNotification: Boolean,
    val isCar: Boolean,
)

enum class ControllerAccess { FULL, BROWSE, PLAYBACK_ONLY, REJECT }

object ControllerPolicy {
    private const val FIRST_APPLICATION_UID = 10_000

    val PLAYBACK_COMMANDS: Set<Int> = setOf(
        Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP,
        Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
        Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE,
        Player.COMMAND_GET_METADATA, Player.COMMAND_GET_AUDIO_ATTRIBUTES, Player.COMMAND_RELEASE,
    )

    val BROWSE_COMMANDS: Set<Int> = PLAYBACK_COMMANDS + Player.COMMAND_SET_MEDIA_ITEM

    fun access(caller: ControllerIdentity, ownUid: Int): ControllerAccess = when {
        caller.isCar -> ControllerAccess.BROWSE
        caller.isMediaNotification -> ControllerAccess.PLAYBACK_ONLY
        caller.uid == ownUid -> ControllerAccess.FULL
        caller.isTrusted || caller.uid in 0 until FIRST_APPLICATION_UID -> ControllerAccess.PLAYBACK_ONLY
        else -> ControllerAccess.REJECT
    }
}
