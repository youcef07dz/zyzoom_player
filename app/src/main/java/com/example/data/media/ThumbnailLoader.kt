package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class ThumbnailLoader(private val context: Context) {
  companion object {
    private const val THUMB_WIDTH = 320
    private const val THUMB_HEIGHT = 180
    private const val MAX_DISK_CACHE_BYTES = 24L * 1024L * 1024L
    private const val JPEG_QUALITY = 76
    private const val MAX_CONCURRENT_DECODES = 3
  }

  private val maxMemBytes = run {
    val heapBytes = (Runtime.getRuntime().maxMemory() / 8L).toInt()
    heapBytes.coerceIn(4 * 1024 * 1024, 16 * 1024 * 1024)
  }

  private val memoryCache = object : LruCache<String, Bitmap>(maxMemBytes) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
  }

  private val diskCacheDir: File by lazy {
    File(context.cacheDir, "video_thumbs").apply { mkdirs() }
  }

  private val decodeSemaphore = Semaphore(MAX_CONCURRENT_DECODES)
  private val inFlight = ConcurrentHashMap<String, Deferred<Bitmap?>>()
  private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  private var lastCleanupMs = 0L

  /** Instant synchronous memory-cache hit so Compose renders cached frames on frame 0 with zero flicker. */
  fun getCachedThumbnail(videoUriString: String?): Bitmap? {
    if (videoUriString.isNullOrBlank()) return null
    val bmp = memoryCache.get(videoUriString)
    return if (bmp != null && !bmp.isRecycled) bmp else null
  }

  suspend fun loadThumbnail(videoUriString: String): Bitmap? {
    getCachedThumbnail(videoUriString)?.let { return it }

    val existing = inFlight[videoUriString]
    if (existing != null) {
      return existing.await()
    }

    val deferred = loaderScope.async {
      try {
        decodeSemaphore.withPermit {
          // Double-check memory cache after acquiring semaphore
          getCachedThumbnail(videoUriString)?.let { return@withPermit it }

          // 1. Check fast disk cache first (no hardware video decoder spin-up)
          val diskFile = diskFileFor(videoUriString)
          if (diskFile.exists() && diskFile.length() > 0L) {
            val decoded = BitmapFactory.decodeFile(
              diskFile.absolutePath,
              BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            )
            if (decoded != null) {
              diskFile.setLastModified(System.currentTimeMillis())
              memoryCache.put(videoUriString, decoded)
              return@withPermit decoded
            } else {
              runCatching { diskFile.delete() }
            }
          }

          // 2. Decode thumbnail efficiently (MediaStore system thumbnail first on API 29+)
          val bitmap = decodeSystemOrRetrieverThumbnail(Uri.parse(videoUriString))
          if (bitmap != null) {
            val compact = ensureCompactRgb565(bitmap)
            memoryCache.put(videoUriString, compact)
            saveToDiskCache(diskFile, compact)
            maybeCleanupDiskCache()
            return@withPermit compact
          }
          null
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
        null
      } finally {
        inFlight.remove(videoUriString)
      }
    }

    val raced = inFlight.putIfAbsent(videoUriString, deferred)
    return if (raced != null) {
      deferred.cancel()
      raced.await()
    } else {
      deferred.await()
    }
  }

  fun clearMemoryCache() {
    memoryCache.evictAll()
  }

  private fun decodeSystemOrRetrieverThumbnail(uri: Uri): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
      uri.scheme == "content" &&
      uri.authority == "media"
    ) {
      val systemThumb = runCatching {
        context.contentResolver.loadThumbnail(uri, Size(THUMB_WIDTH, THUMB_HEIGHT), null)
      }.getOrNull()
      if (systemThumb != null) return systemThumb
    }

    return withContextRetriever(uri)
  }

  private fun withContextRetriever(uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        ?.toLongOrNull() ?: 0L
      val targetUs = if (durationMs > 4_000L) 2_000_000L else (durationMs * 500L)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        retriever.getScaledFrameAtTime(
          targetUs,
          MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
          THUMB_WIDTH,
          THUMB_HEIGHT
        )
      } else {
        retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      }
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun ensureCompactRgb565(source: Bitmap): Bitmap {
    val scaled = if (source.width > THUMB_WIDTH * 1.4f || source.height > THUMB_HEIGHT * 1.4f) {
      val ratio = minOf(
        THUMB_WIDTH.toFloat() / source.width.toFloat(),
        THUMB_HEIGHT.toFloat() / source.height.toFloat()
      ).coerceAtMost(1f)
      val targetW = (source.width * ratio).toInt().coerceAtLeast(1)
      val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
      Bitmap.createScaledBitmap(source, targetW, targetH, true).also {
        if (it !== source) source.recycle()
      }
    } else {
      source
    }
    if (scaled.config == Bitmap.Config.RGB_565) return scaled
    return runCatching {
      val copy = scaled.copy(Bitmap.Config.RGB_565, false)
      if (copy != null) {
        if (copy !== scaled) scaled.recycle()
        copy
      } else scaled
    }.getOrDefault(scaled)
  }

  private fun saveToDiskCache(file: File, bitmap: Bitmap) {
    runCatching {
      val temp = File(diskCacheDir, "${file.name}.tmp")
      FileOutputStream(temp).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
      }
      if (!temp.renameTo(file)) {
        temp.delete()
      }
    }
  }

  private fun maybeCleanupDiskCache() {
    val now = System.currentTimeMillis()
    if (now - lastCleanupMs < 60_000L) return
    lastCleanupMs = now
    runCatching {
      val files = diskCacheDir.listFiles() ?: return@runCatching
      var totalBytes = files.sumOf { it.length() }
      if (totalBytes <= MAX_DISK_CACHE_BYTES) return@runCatching
      val sorted = files.sortedBy { it.lastModified() }
      val target = (MAX_DISK_CACHE_BYTES * 0.75f).toLong()
      for (file in sorted) {
        if (totalBytes <= target) break
        val size = file.length()
        if (file.delete()) totalBytes -= size
      }
    }
  }

  private fun diskFileFor(key: String): File {
    val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
    val hex = buildString(digest.size * 2) {
      for (b in digest) {
        val v = b.toInt() and 0xFF
        append("0123456789abcdef"[v ushr 4])
        append("0123456789abcdef"[v and 0x0F])
      }
    }
    return File(diskCacheDir, "$hex.jpg")
  }
}
