package app.sitara.music.core.common

sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>

    data class Failure(val error: Throwable) : Outcome<Nothing>
}

inline fun <T> outcomeOf(block: () -> T): Outcome<T> = try {
    Outcome.Success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    Outcome.Failure(e)
}

fun formatDuration(ms: Long): String {
    val t = ms.coerceAtLeast(0) / 1000
    val h = t / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatListening(ms: Long): String {
    val total = ms.coerceAtLeast(0) / 60_000
    val h = total / 60
    val m = total % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h h"
        else -> "$h h $m min"
    }
}

fun formatBytes(bytes: Long): String = when (val b = bytes.coerceAtLeast(0)) {
    in 0 until 999_500 -> "${(b + 500) / 1000} kB"
    in 999_500 until 999_950_000 -> "%.1f MB".format(b / 1e6)
    else -> "%.1f GB".format(b / 1e9)
}
