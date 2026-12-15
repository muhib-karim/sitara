package app.sitara.music.core.player

class EngineGate {
    private var engine: PlaybackEngine? = null
    private val pending = ArrayDeque<(PlaybackEngine) -> Unit>()

    fun run(action: (PlaybackEngine) -> Unit) { engine?.let(action) ?: pending.addLast(action) }

    fun attach(engine: PlaybackEngine?) {
        this.engine = engine
        if (engine != null) while (pending.isNotEmpty()) pending.removeFirst()(engine)
    }
}
