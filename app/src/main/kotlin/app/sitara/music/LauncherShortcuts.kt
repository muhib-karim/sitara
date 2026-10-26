package app.sitara.music

/**
 * Actions sent by the launcher's static shortcuts (res/xml/shortcuts.xml).
 *
 * Each shortcut targets [MainActivity] explicitly, so the actions never leave the app. A normal
 * launcher tap arrives with [android.content.Intent.ACTION_MAIN] instead and opens the app as usual.
 */
const val SHORTCUT_ACTION_SEARCH = "app.sitara.music.action.SEARCH"
const val SHORTCUT_ACTION_LIKED = "app.sitara.music.action.LIKED"
const val SHORTCUT_ACTION_NOW_PLAYING = "app.sitara.music.action.NOW_PLAYING"

/** Where a launcher shortcut lands once its intent reaches the activity. */
enum class ShortcutTarget {
    /** The Search tab, ready for typing. */
    SEARCH,

    /** Liked songs, on top of Library. */
    LIKED_SONGS,

    /** Now Playing, expanded over whatever is open. */
    NOW_PLAYING,
}

/** The shortcut [action] belongs to, or null for the plain launcher intent and unknown actions. */
fun shortcutTarget(action: String?): ShortcutTarget? = when (action) {
    SHORTCUT_ACTION_SEARCH -> ShortcutTarget.SEARCH
    SHORTCUT_ACTION_LIKED -> ShortcutTarget.LIKED_SONGS
    SHORTCUT_ACTION_NOW_PLAYING -> ShortcutTarget.NOW_PLAYING
    else -> null
}
