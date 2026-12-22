package com.f2w.subframe.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class ThumbnailCacheStats(
  val count: Int = 0,
  val sizeBytes: Long = 0L
)

class ThumbnailLoader(private val context: Context) {
  companion object {
    private const val THUMB_WIDTH = 320
    private const val THUMB_HEIGHT = 180
    private const val MAX_DISK_CACHE_BYTES = 48L * 1024L * 1024L
    private const val JPEG_QUALITY = 76
    private const val MAX_CONCURRENT_DECODES = 3
    private const val NEGATIVE_CACHE_TTL_MS = 5L * 60L * 1000L
    private const val MAX_NEGATIVE_CACHE_ENTRIES = 512
    private const val TOUCH_THROTTLE_MS = 6L * 60L * 60L * 1000L
    private const val CLEANUP_THROTTLE_MS = 60_000L
  }

  private val maxMemBytes = run {
    val heapBytes = (Runtime.getRuntime().maxMemory() / 6L).toInt()
    heapBytes.coerceIn(6 * 1024 * 1024, 24 * 1024 * 1024)
  }

  private val memoryCache = object : LruCache<String, Bitmap>(maxMemBytes) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
  }

  private val diskCacheDir: File by lazy {
    File(context.cacheDir, "video_thumbs").apply { mkdirs() }
  }

  // Maps "<sha1>.jpg" -> byte length so fast-scroll cache misses skip filesystem stat() calls
  private val diskIndex = ConcurrentHashMap<String, Long>()
  private val diskIndexLock = Any()

  @Volatile
  private var diskIndexLoaded = false

  // Bounded TTL map so corrupt/DRM videos don't trigger repeated expensive decoder stalls on scroll
  private val negativeCache = ConcurrentHashMap<String, Long>()

  // Guards ONLY slow video-frame decoding; fast disk-cache reads bypass it completely
  private val decodeSemaphore = Semaphore(MAX_CONCURRENT_DECODES)
  private val activeDecodes = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()

  @Volatile
  private var lastCleanupMs = 0L

  /** Instant synchronous memory-cache hit so Compose renders cached frames on frame 0 with zero flicker. */
  fun getCachedThumbnail(videoUriString: String?, lastModifiedMs: Long = 0L): Bitmap? {
    if (videoUriString.isNullOrBlank()) return null
    val key = videoUriString
    val bmp = memoryCache.get(key)
    return if (bmp != null && !bmp.isRecycled) bmp else null
  }

  suspend fun loadThumbnail(videoUriString: String, lastModifiedMs: Long = 0L): Bitmap? {
    if (videoUriString.isBlank()) return null
    val cacheKey = videoUriString

    // 1. Instant RAM hit (0 ms, no IO, no semaphore)
    getCachedFromKey(cacheKey)?.let { return it }

    // 2. Skip recently failed URIs
    if (isNegativelyCached(cacheKey)) return null

    // 3. Join any already-active decode for the same key without consuming a permit
    activeDecodes[cacheKey]?.let { return it.await() }

    // 4. Fast disk-cache read path (completely unblocked by slow MediaMetadataRetriever decodes)
    val fileName = diskFileNameFor(cacheKey)
    val diskHit = withContext(Dispatchers.IO) {
      readFromDiskCache(cacheKey, fileName, lastModifiedMs)
    }
    if (diskHit != null) return diskHit

    // 5. Cold video frame extraction (cancellable while waiting in queue so visible items win after fast flings)
    return decodeSemaphore.withPermit {
      // Re-check caches after acquiring permit
      getCachedFromKey(cacheKey)?.let { return@withPermit it }
      if (isNegativelyCached(cacheKey)) return@withPermit null
      activeDecodes[cacheKey]?.let { return@withPermit it.await() }

      val myDeferred = CompletableDeferred<Bitmap?>()
      val existing = activeDecodes.putIfAbsent(cacheKey, myDeferred)
      if (existing != null) {
        return@withPermit existing.await()
      }

      try {
        val result = withContext(Dispatchers.IO + NonCancellable) {
          // Check disk once more in case a previous worker just wrote it
          readFromDiskCache(cacheKey, fileName, lastModifiedMs)?.let { return@withContext it }

          val raw = decodeSystemOrRetrieverThumbnail(Uri.parse(videoUriString))
          if (raw != null) {
            val compact = ensureCompactRgb565(raw)
            memoryCache.put(cacheKey, compact)
            negativeCache.remove(cacheKey)
            saveToDiskCache(fileName, compact)
            maybeCleanupDiskCache()
            compact
          } else {
            recordNegativeCache(cacheKey)
            null
          }
        }
        myDeferred.complete(result)
        result
      } catch (ce: CancellationException) {
        myDeferred.cancel(ce)
        throw ce
      } catch (_: Throwable) {
        recordNegativeCache(cacheKey)
        myDeferred.complete(null)
        null
      } finally {
        activeDecodes.remove(cacheKey, myDeferred)
      }
    }
  }

  suspend fun getCacheStats(): ThumbnailCacheStats = withContext(Dispatchers.IO) {
    ensureDiskIndexLoaded()
    synchronized(diskIndexLock) {
      var count = 0
      var bytes = 0L
      for ((_, size) in diskIndex) {
        count++
        bytes += size
      }
      ThumbnailCacheStats(count = count, sizeBytes = bytes)
    }
  }

  suspend fun clearAllCaches(): ThumbnailCacheStats = withContext(Dispatchers.IO) {
    memoryCache.evictAll()
    negativeCache.clear()
    synchronized(diskIndexLock) {
      runCatching {
        diskCacheDir.listFiles()?.forEach { file ->
          runCatching { file.delete() }
        }
      }
      diskIndex.clear()
      diskIndexLoaded = true
      lastCleanupMs = 0L
    }
    ThumbnailCacheStats(count = 0, sizeBytes = 0L)
  }

  /** Keeps the hottest thumbnails in RAM when UI goes to background so returning feels instant. */
  fun trimMemoryCache(fraction: Float = 0.5f) {
    val targetBytes = (maxMemBytes * fraction.coerceIn(0f, 1f)).toInt()
    if (targetBytes <= 0) {
      memoryCache.evictAll()
    } else {
      memoryCache.trimToSize(targetBytes)
    }
  }

  fun clearMemoryCache() {
    memoryCache.evictAll()
  }

  private fun getCachedFromKey(cacheKey: String): Bitmap? {
    val bmp = memoryCache.get(cacheKey)
    return if (bmp != null && !bmp.isRecycled) bmp else null
  }

  private fun isNegativelyCached(cacheKey: String): Boolean {
    val failedAt = negativeCache[cacheKey] ?: return false
    if (System.currentTimeMillis() - failedAt <= NEGATIVE_CACHE_TTL_MS) {
      return true
    }
    negativeCache.remove(cacheKey, failedAt)
    return false
  }

  private fun recordNegativeCache(cacheKey: String) {
    if (negativeCache.size >= MAX_NEGATIVE_CACHE_ENTRIES) {
      val now = System.currentTimeMillis()
      negativeCache.entries.removeIf { now - it.value > NEGATIVE_CACHE_TTL_MS }
      if (negativeCache.size >= MAX_NEGATIVE_CACHE_ENTRIES) {
        negativeCache.clear()
      }
    }
    negativeCache[cacheKey] = System.currentTimeMillis()
  }

  private fun ensureDiskIndexLoaded() {
    if (diskIndexLoaded) return
    synchronized(diskIndexLock) {
      if (diskIndexLoaded) return
      diskIndex.clear()
      val files = diskCacheDir.listFiles()
      if (files != null) {
        for (file in files) {
          if (file.isFile && file.name.endsWith(".jpg") && file.length() > 0L) {
            diskIndex[file.name] = file.length()
          } else if (file.isFile && file.name.endsWith(".tmp")) {
            runCatching { file.delete() }
          }
        }
      }
      diskIndexLoaded = true
    }
  }

  private fun readFromDiskCache(cacheKey: String, fileName: String, videoLastModifiedMs: Long): Bitmap? {
    ensureDiskIndexLoaded()
    if (!diskIndex.containsKey(fileName)) return null
    val diskFile = File(diskCacheDir, fileName)
    if (!diskFile.exists() || diskFile.length() <= 0L) {
      diskIndex.remove(fileName)
      return null
    }
    val fileModifiedMs = diskFile.lastModified()
    if (videoLastModifiedMs > 0L && fileModifiedMs > 0L && videoLastModifiedMs > fileModifiedMs + 1_000L) {
      runCatching { diskFile.delete() }
      diskIndex.remove(fileName)
      return null
    }
    val decoded = runCatching {
      BitmapFactory.decodeFile(
        diskFile.absolutePath,
        BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
      )
    }.getOrNull()
    if (decoded != null) {
      val now = System.currentTimeMillis()
      if (now - fileModifiedMs > TOUCH_THROTTLE_MS) {
        runCatching { diskFile.setLastModified(now) }
      }
      memoryCache.put(cacheKey, decoded)
      return decoded
    } else {
      runCatching { diskFile.delete() }
      diskIndex.remove(fileName)
      return null
    }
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

  private fun saveToDiskCache(fileName: String, bitmap: Bitmap) {
    runCatching {
      val target = File(diskCacheDir, fileName)
      val temp = File(diskCacheDir, "$fileName.tmp")
      FileOutputStream(temp).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
      }
      if (temp.renameTo(target)) {
        val size = target.length()
        if (size > 0L) diskIndex[fileName] = size
      } else {
        temp.delete()
      }
    }
  }

  private fun maybeCleanupDiskCache() {
    val now = System.currentTimeMillis()
    if (now - lastCleanupMs < CLEANUP_THROTTLE_MS) return
    lastCleanupMs = now
    synchronized(diskIndexLock) {
      runCatching {
        val files = diskCacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") } ?: return@runCatching
        var totalBytes = files.sumOf { it.length() }
        if (totalBytes <= MAX_DISK_CACHE_BYTES) return@runCatching
        val sorted = files.sortedBy { it.lastModified() }
        val target = (MAX_DISK_CACHE_BYTES * 0.75f).toLong()
        for (file in sorted) {
          if (totalBytes <= target) break
          val size = file.length()
          if (file.delete()) {
            totalBytes -= size
            diskIndex.remove(file.name)
          }
        }
      }
    }
  }

  private fun diskFileNameFor(cacheKey: String): String {
    val digest = MessageDigest.getInstance("SHA-1").digest(cacheKey.toByteArray())
    val hex = buildString(digest.size * 2) {
      for (b in digest) {
        val v = b.toInt() and 0xFF
        append("0123456789abcdef"[v ushr 4])
        append("0123456789abcdef"[v and 0x0F])
      }
    }
    return "$hex.jpg"
  }
}
