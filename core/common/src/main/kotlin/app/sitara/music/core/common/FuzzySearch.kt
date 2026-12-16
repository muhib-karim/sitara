package app.sitara.music.core.common

import java.lang.ref.WeakReference
import java.text.Normalizer

data class ScoredMatch<T>(val item: T, val score: Int)

class NativeLibraryIndex<T>(
    items: List<T>,
    private val fields: (T) -> List<String>,
) : AutoCloseable {
    private val itemsSnapshot: List<T> = items.toList()
    private val lock = Any()
    private var closed = false
    private var activeQueries = 0
    private var nativeHandle: Long =
        if (itemsSnapshot.isNotEmpty() && SitaraNativeCore.isNativeActive) {
            SitaraNativeCore.createLibraryIndex(FuzzySearch.packRecordsUtf8(itemsSnapshot, fields))
        } else {
            0L
        }

    val size: Int get() = itemsSnapshot.size
    val isNative: Boolean get() = synchronized(lock) { !closed && nativeHandle > 0L }

    internal fun retainHandle(): Long = synchronized(lock) {
        if (!closed && nativeHandle > 0L) {
            activeQueries++
            nativeHandle
        } else {
            0L
        }
    }

    internal fun releaseHandle() {
        var toFree = 0L
        synchronized(lock) {
            activeQueries = (activeQueries - 1).coerceAtLeast(0)
            if (closed && activeQueries == 0 && nativeHandle > 0L) {
                toFree = nativeHandle
                nativeHandle = 0L
            }
        }
        if (toFree > 0L) SitaraNativeCore.freeLibraryIndex(toFree)
    }

    internal fun queryWithHandle(handle: Long, query: String, limit: Int): List<ScoredMatch<T>> {
        val packed = SitaraNativeCore.queryLibraryIndex(handle, query, limit)
        val out = ArrayList<ScoredMatch<T>>(packed.size / 2)
        var i = 0
        while (i + 1 < packed.size) {
            val idx = packed[i]
            val score = packed[i + 1]
            if (idx in itemsSnapshot.indices && score > 0) {
                out.add(ScoredMatch(itemsSnapshot[idx], score))
            }
            i += 2
        }
        return out
    }

    fun search(query: String, limit: Int = 50): List<ScoredMatch<T>> {
        if (limit <= 0 || itemsSnapshot.isEmpty()) return emptyList()
        val nq = FuzzySearch.normalize(query).ifEmpty { return emptyList() }
        val handle = retainHandle()
        if (handle > 0L) {
            try {
                return queryWithHandle(handle, query, limit)
            } finally {
                releaseHandle()
            }
        }
        return FuzzySearch.rankJvm(nq, itemsSnapshot, limit, fields)
    }

    override fun close() {
        var toFree = 0L
        synchronized(lock) {
            if (!closed) {
                closed = true
                if (activeQueries == 0 && nativeHandle > 0L) {
                    toFree = nativeHandle
                    nativeHandle = 0L
                }
            }
        }
        if (toFree > 0L) SitaraNativeCore.freeLibraryIndex(toFree)
    }
}

object FuzzySearch {
    private const val NATIVE_RANK_THRESHOLD = 128
    private const val MAX_CACHED_INDEXES = 4
    private val COMBINING = Regex("[\\u0300-\\u036F\\u1AB0-\\u1AFF\\u1DC0-\\u1DFF\\u20D0-\\u20FF\\uFE20-\\uFE2F]")
    private val SPACES = Regex("\\s+")

    private class CachedNativeIndex(
        val listRef: WeakReference<List<*>>,
        val size: Int,
        val fieldsClass: Class<*>,
        val fingerprint: Int,
        val index: NativeLibraryIndex<Any?>,
    )

    private val cacheLock = Any()
    private val indexCache = ArrayList<CachedNativeIndex>(MAX_CACHED_INDEXES)

    internal fun clearNativeCache() {
        val toClose: List<NativeLibraryIndex<Any?>>
        synchronized(cacheLock) {
            toClose = indexCache.map { it.index }
            indexCache.clear()
        }
        toClose.forEach { it.close() }
    }

    internal fun <T> packRecordsUtf8(items: List<T>, fields: (T) -> List<String>): ByteArray {
        val sb = StringBuilder(items.size * 48)
        for (i in items.indices) {
            if (i > 0) sb.append('\u001E')
            val raw = fields(items[i])
            if (raw.isEmpty()) {
                sb.append('\u001F').append('\u001F')
                continue
            }
            appendCleanField(sb, raw[0])
            sb.append('\u001F')
            if (raw.size > 1) appendCleanField(sb, raw[1])
            sb.append('\u001F')
            if (raw.size == 3) {
                appendCleanField(sb, raw[2])
            } else if (raw.size > 3) {
                for (j in 2 until raw.size) {
                    if (j > 2) sb.append(' ')
                    appendCleanField(sb, raw[j])
                }
            }
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun appendCleanField(sb: StringBuilder, value: String) {
        for (ch in value) {
            sb.append(if (ch == '\u001E' || ch == '\u001F') ' ' else ch)
        }
    }

    private fun <T> listFingerprint(items: List<T>, fields: (T) -> List<String>): Int {
        val n = items.size
        var h = n
        if (n > 0) {
            val probes = intArrayOf(0, n / 4, n / 2, (3 * n) / 4, n - 1)
            for (idx in probes) {
                h = 31 * h + fields(items[idx]).hashCode()
            }
        }
        return h
    }

    fun normalize(text: String): String {
        if (text.isEmpty()) return ""; val ascii = text.all { it.code < 0x80 }
        val collapsed = (if (ascii) text else COMBINING.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")).trim().replace(SPACES, " ").lowercase()
        return if (ascii) collapsed else Normalizer.normalize(collapsed, Normalizer.Form.NFC)
    }

    fun score(query: String, candidate: String): Int =
        normalize(query).ifEmpty { null }?.let { nq -> normalize(candidate).ifEmpty { null }?.let { nc -> scoreNorm(nq, nc, tokens(nq)) } } ?: 0

    fun <T> rank(query: String, items: Iterable<T>, limit: Int = 50, fields: (T) -> List<String>): List<ScoredMatch<T>> {
        if (limit <= 0) return emptyList()
        val nq = normalize(query).ifEmpty { return emptyList() }
        if (SitaraNativeCore.isNativeActive && items is List<T> && items.size >= NATIVE_RANK_THRESHOLD) {
            rankNativeCached(query, items, limit, fields)?.let { return it }
        }
        return rankJvm(nq, items, limit, fields)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> rankNativeCached(
        query: String,
        items: List<T>,
        limit: Int,
        fields: (T) -> List<String>,
    ): List<ScoredMatch<T>>? {
        val fp = listFingerprint(items, fields)
        val fClass = fields.javaClass
        val toClose = ArrayList<NativeLibraryIndex<Any?>>()
        var matchedIndex: NativeLibraryIndex<Any?>? = null
        var matchedHandle = 0L

        synchronized(cacheLock) {
            val it = indexCache.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                val ref = entry.listRef.get()
                if (ref == null) {
                    it.remove()
                    toClose.add(entry.index)
                } else if (ref === items && entry.size == items.size && entry.fieldsClass == fClass && entry.fingerprint == fp) {
                    val h = entry.index.retainHandle()
                    if (h > 0L) {
                        it.remove()
                        indexCache.add(entry)
                        matchedIndex = entry.index
                        matchedHandle = h
                        break
                    }
                }
            }
        }
        toClose.forEach { it.close() }

        val idx = matchedIndex
        if (idx != null && matchedHandle > 0L) {
            try {
                return idx.queryWithHandle(matchedHandle, query, limit) as List<ScoredMatch<T>>
            } finally {
                idx.releaseHandle()
            }
        }

        val built = NativeLibraryIndex(items as List<Any?>, fields as (Any?) -> List<String>)
        val builtHandle = built.retainHandle()
        if (builtHandle <= 0L) {
            built.close()
            return null
        }

        val evicted = ArrayList<NativeLibraryIndex<Any?>>()
        synchronized(cacheLock) {
            val it = indexCache.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                if (entry.listRef.get() == null) {
                    it.remove()
                    evicted.add(entry.index)
                }
            }
            while (indexCache.size >= MAX_CACHED_INDEXES) {
                evicted.add(indexCache.removeAt(0).index)
            }
            indexCache.add(CachedNativeIndex(WeakReference(items), items.size, fClass, fp, built))
        }
        evicted.forEach { it.close() }

        return try {
            built.queryWithHandle(builtHandle, query, limit) as List<ScoredMatch<T>>
        } finally {
            built.releaseHandle()
        }
    }

    internal fun <T> rankJvm(
        nq: String,
        items: Iterable<T>,
        limit: Int,
        fields: (T) -> List<String>,
    ): List<ScoredMatch<T>> {
        val toks = tokens(nq)
        return items.mapNotNull { item ->
            val raw = fields(item).ifEmpty { return@mapNotNull null }; val norm = raw.map(::normalize)
            var best = norm.withIndex().maxOf { (i, nf) -> if (nf.isEmpty()) 0 else scoreNorm(nq, nf, toks) * if (i == 0) 2 else 1 }
            if (best == 0 && toks.size > 1 && norm.count { it.isNotEmpty() } > 1) best = scoreNorm(nq, norm.filter { it.isNotEmpty() }.joinToString(" "), toks)
            if (best > 0) ScoredMatch(item, best) else null
        }.sortedByDescending { it.score }.let { if (it.size > limit) it.subList(0, limit) else it }
    }

    private fun scoreNorm(nq: String, nc: String, toks: List<String>): Int {
        if (nc == nq) return 10_000
        if (nc.startsWith(nq)) return (8_000 + (nq.length * 900) / nc.length).coerceIn(8_000, 9_999)
        wordBoundary(nc, nq).takeIf { it >= 0 }?.let { wb ->
            val bonus = if (wb + nq.length == nc.length || !nc[wb + nq.length].isLetterOrDigit()) 350 else 0
            return (6_000 + bonus + (nq.length * 400) / nc.length + (200 - wb * 6).coerceAtLeast(0)).coerceIn(6_000, 7_999)
        }
        nc.indexOf(nq).takeIf { it >= 0 }?.let { return (4_000 + (nq.length * 600) / nc.length + (300 - it * 8).coerceAtLeast(0)).coerceIn(4_000, 5_999) }
        if (toks.size > 1) scoreTokens(toks, nc).let { if (it > 0) return it }
        return scoreSubseq(nq, nc)
    }

    private fun scoreTokens(toks: List<String>, nc: String): Int {
        var total = 0; var prev = -1; var ordered = true
        for (t in toks) { val (pos, q) = bestToken(nc, t) ?: return 0; total += q; if (pos < prev) ordered = false; prev = pos }
        return (2_000 + total / toks.size + if (ordered) 350 else 0).coerceIn(2_000, 3_999)
    }

    private fun bestToken(nc: String, tok: String): Pair<Int, Int>? {
        fun fullWord(at: Int) = at + tok.length == nc.length || !nc[at + tok.length].isLetterOrDigit()
        if (nc.startsWith(tok)) return 0 to if (fullWord(0)) 1_500 else 1_300
        wordBoundary(nc, tok).takeIf { it >= 0 }?.let { return it to if (fullWord(it)) 1_350 else 1_100 }
        return nc.indexOf(tok).takeIf { it >= 0 }?.let { it to 750 }
    }

    private fun scoreSubseq(nq: String, nc: String): Int {
        val compact = nq.filter { it != ' ' }; val qLen = compact.length; if (qLen == 0 || qLen > nc.length) return 0
        var best = 0; var from = 0; var starts = 0
        while (starts++ < 8 && from <= nc.length - qLen) {
            val sp = nc.indexOf(compact[0], from).takeIf { it >= 0 } ?: break
            var ci = sp; var prev = -1; var first = -1; var last = -1; var consec = 0; var bounds = 0
            for (qc in compact) {
                val f = nc.indexOf(qc, ci); if (f < 0) { first = -1; break }
                if (first < 0) first = f; if (prev >= 0 && f == prev + 1) consec++; if (f == 0 || !nc[f - 1].isLetterOrDigit()) bounds++; prev = f; last = f; ci = f + 1
            }
            if (first < 0) break; val span = last - first + 1; val gap = (span - qLen).coerceAtLeast(0)
            val pen = (gap * 20).coerceAtMost(900) + ((gap - 45).coerceAtLeast(0) * 2).coerceAtMost(150)
            best = maxOf(best, (600 + (qLen * 500) / span + (consec * 350) / qLen + (bounds * 300) / qLen - pen - (first * 5).coerceAtMost(120)).coerceIn(1, 1_999)); from = sp + 1
        }
        return best
    }

    private fun wordBoundary(nc: String, needle: String): Int {
        var idx = nc.indexOf(needle); var best = -1
        while (idx >= 0) {
            if (idx > 0 && !nc[idx - 1].isLetterOrDigit()) {
                if (idx + needle.length == nc.length || !nc[idx + needle.length].isLetterOrDigit()) return idx
                if (best < 0) best = idx
            }
            idx = nc.indexOf(needle, idx + 1)
        }
        return best
    }

    private fun tokens(s: String) = if (' ' !in s) listOf(s) else s.split(' ').filter(String::isNotEmpty)
}
