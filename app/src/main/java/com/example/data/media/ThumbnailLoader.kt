package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ThumbnailLoader(private val context: Context) {
  private val memoryCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
  }

  suspend fun loadThumbnail(videoUriString: String): Bitmap? {
    memoryCache.get(videoUriString)?.let { return it }
    return withContext(Dispatchers.IO) {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, Uri.parse(videoUriString))
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
          ?.toLongOrNull() ?: 0L
        val targetUs = if (durationMs > 4_000L) 2_000_000L else (durationMs * 500L)
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
          retriever.getScaledFrameAtTime(
            targetUs,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            480,
            270
          )
        } else {
          retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
        if (bitmap != null) {
          memoryCache.put(videoUriString, bitmap)
        }
        bitmap
      } catch (_: Throwable) {
        null
      } finally {
        runCatching { retriever.release() }
      }
    }
  }
}
