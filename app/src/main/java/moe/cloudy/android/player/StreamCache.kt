package moe.cloudy.android.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/** The stream cache shared across launches: a song heard again plays without waiting. */
@UnstableApi
object SimpleCacheHolder {
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache = synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "streams"),
            LeastRecentlyUsedCacheEvictor(512L * 1024 * 1024),
            StandaloneDatabaseProvider(context),
        ).also { cache = it }
    }
}
