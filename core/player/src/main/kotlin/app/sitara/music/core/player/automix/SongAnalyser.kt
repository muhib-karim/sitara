package app.sitara.music.core.player.automix

import app.sitara.music.core.model.RegionBeats
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface SongBeatsStore {
    suspend fun get(trackId: String): SongBeats?
    suspend fun put(beats: SongBeats)
}

enum class SongSide { INTRO, OUTRO }

class Pcm(val samples: FloatArray, val sampleRate: Int, val startMs: Long)

fun interface RegionDecoder {
    suspend fun decode(track: Track, side: SongSide): Pcm?
}

class AnalysisDeferredException : Exception("analysis deferred")

const val REGION_MS = 30_000L

class SongAnalyser(
    private val scope: CoroutineScope,
    private val store: SongBeatsStore?,
    private val decoder: RegionDecoder,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    var enabled = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) { jobs.values.forEach(Job::cancel); jobs.clear() }
        }

    private val known = object : LinkedHashMap<String, SongBeats>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongBeats>?) = size > MEMORY_SONGS
    }
    private val failed = mutableSetOf<Pair<String, SongSide>>()
    private val jobs = mutableMapOf<Pair<String, SongSide>, Job>()
    private val oneAtATime = Mutex()

    fun beatsOf(trackId: String): SongBeats? = known[trackId]

    fun follow(current: Track?, next: Track?) {
        if (!enabled) return
        val wanted = listOfNotNull(current?.let { it to SongSide.OUTRO }, next?.let { it to SongSide.INTRO })
        val keys = wanted.mapTo(HashSet()) { (track, side) -> track.id to side }
        jobs.keys.filter { it !in keys }.forEach { jobs.remove(it)?.cancel() }
        wanted.forEach { (track, side) -> ask(track, side) }
    }

    private fun ask(track: Track, side: SongSide) {
        val key = track.id to side
        if (key in jobs || key in failed || known[track.id]?.has(side) == true) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                oneAtATime.withLock {
                    val beats = try {
                        findOrAnalyse(track, side)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: AnalysisDeferredException) {
                        return@withLock
                    } catch (_: Exception) {
                        null
                    }
                    currentCoroutineContext().ensureActive()
                    if (beats?.has(side) == true) known[track.id] = merge(known[track.id], beats) else failed.add(key)
                }
            } finally {
                if (jobs[key] === currentCoroutineContext()[Job]) jobs.remove(key)
            }
        }
        jobs[key] = job
        job.start()
    }

    private suspend fun findOrAnalyse(track: Track, side: SongSide): SongBeats? {
        val stored = store?.get(track.id)
        if (stored?.has(side) == true) return stored
        val region = withContext(work) {
            val pcm = decoder.decode(track, side) ?: return@withContext null
            currentCoroutineContext().ensureActive()
            val (samples, rate) = downsampleForAnalysis(pcm.samples, pcm.sampleRate)
            BeatTracker.analyse(samples, rate, pcm.startMs).let { RegionBeats(it.grid, it.loudnessDb, it.firstSoundMs, it.lastSoundMs) }
        } ?: return stored
        val found = if (side == SongSide.INTRO) SongBeats(track.id, intro = region) else SongBeats(track.id, outro = region)
        currentCoroutineContext().ensureActive()
        store?.put(found)
        return merge(stored, found)
    }

    private fun SongBeats.has(side: SongSide) = if (side == SongSide.INTRO) intro != null else outro != null
    private fun merge(old: SongBeats?, new: SongBeats) = SongBeats(new.trackId, new.intro ?: old?.intro, new.outro ?: old?.outro)

    companion object {
        const val VERSION = 1
        private const val MEMORY_SONGS = 64
    }
}
