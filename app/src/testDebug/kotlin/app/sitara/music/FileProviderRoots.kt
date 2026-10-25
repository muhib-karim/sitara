package app.sitara.music

import androidx.core.content.FileProvider

/**
 * FileProvider keeps each authority's roots in a static map for the life of the process, while Robolectric gives every
 * test its own data folder: after one test has shared a file, the next is refused for a cache folder that is not the
 * cached one ("Failed to find configured root"). Tests that share files forget the cached roots first.
 */
fun forgetFileProviderRoots() {
    val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>
    synchronized(cache) { cache.clear() }
}
