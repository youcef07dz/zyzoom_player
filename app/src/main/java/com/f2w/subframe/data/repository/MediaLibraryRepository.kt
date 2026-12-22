package com.f2w.subframe.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import com.f2w.subframe.data.db.LinkedFolderDao
import com.f2w.subframe.data.db.LinkedFolderEntity
import com.f2w.subframe.data.db.SubtitleDao
import com.f2w.subframe.data.db.VideoMetaDao
import com.f2w.subframe.data.db.VideoMetaEntity
import com.f2w.subframe.data.model.DeviceScanResult
import com.f2w.subframe.data.model.FolderBrowserItem
import com.f2w.subframe.data.model.FolderContents
import com.f2w.subframe.data.model.VideoBrowserItem
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class MediaLibraryRepository(
  private val context: Context,
  private val folderDao: LinkedFolderDao,
  private val videoMetaDao: VideoMetaDao,
  private val subtitleDao: SubtitleDao
) {
  companion object {
    const val MEDIASTORE_BUCKET_PREFIX = "mediastore_bucket://"

    private val VIDEO_EXTENSIONS = setOf(
      "mp4", "mkv", "webm", "mov", "m4v", "avi", "3gp", "ts", "flv", "wmv", "mpg", "mpeg", "ogv"
    )

    fun requiredVideoPermission(): String =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
      } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
      }

    fun hasVideoPermission(context: Context): Boolean =
      ContextCompat.checkSelfPermission(context, requiredVideoPermission()) == PackageManager.PERMISSION_GRANTED
  }

  val rootFoldersFlow: Flow<List<FolderBrowserItem>> = combine(
    folderDao.observeAll(),
    videoMetaDao.observeAll(),
    subtitleDao.observeTrackCountsByVideo()
  ) { folders, videos, counts ->
    val countMap = HashMap<String, Int>(counts.size)
    for (row in counts) countMap[row.videoUri] = row.count

    val subtitledByRoot = HashMap<String, Int>()
    for (video in videos) {
      val root = video.rootTreeUri ?: continue
      if ((countMap[video.uri] ?: 0) > 0) {
        subtitledByRoot[root] = (subtitledByRoot[root] ?: 0) + 1
      }
    }

    folders.map { folder ->
      FolderBrowserItem(
        uri = folder.treeUri,
        name = folder.displayName,
        isRootLink = true,
        isMediaStoreBucket = false,
        displayPath = folder.displayName,
        videoCount = folder.videoCount,
        subfolderCount = folder.subfolderCount,
        totalSizeBytes = folder.totalSizeBytes,
        subtitledCount = subtitledByRoot[folder.treeUri] ?: 0,
        lastScannedMs = folder.lastScannedMs,
        previewVideoUri = folder.previewVideoUri
      )
    }
  }.distinctUntilChanged().flowOn(Dispatchers.Default)

  val cachedDeviceVideosFlow: Flow<List<VideoBrowserItem>> = combine(
    videoMetaDao.observeByParentPrefix("$MEDIASTORE_BUCKET_PREFIX%"),
    subtitleDao.observeTrackCountsByVideo()
  ) { videos, counts ->
    val countMap = HashMap<String, Int>(counts.size)
    for (row in counts) countMap[row.videoUri] = row.count
    videos.map { it.toBrowserItem(countMap[it.uri] ?: 0) }
  }.distinctUntilChanged().flowOn(Dispatchers.Default)

  private val cachedDeviceEntitiesFlow: Flow<List<VideoMetaEntity>> =
    videoMetaDao.observeByParentPrefix("$MEDIASTORE_BUCKET_PREFIX%")

  val cachedAutoFoldersFlow: Flow<List<FolderBrowserItem>> = combine(
    cachedDeviceEntitiesFlow,
    subtitleDao.observeTrackCountsByVideo()
  ) { videos, counts ->
    val countMap = HashMap<String, Int>(counts.size)
    for (row in counts) countMap[row.videoUri] = row.count
    val bucketMap = linkedMapOf<String, BucketAccumulator>()

    for (video in videos) {
      val bucketUri = video.parentFolderUri
      val name = video.folderName.ifBlank {
        video.displayPath.substringAfterLast('/').ifBlank { "Videos" }
      }
      val acc = bucketMap.getOrPut(bucketUri) {
        BucketAccumulator(
          uri = bucketUri,
          name = name,
          displayPath = video.displayPath,
          previewVideoUri = video.uri,
          latestModifiedMs = video.lastModifiedMs
        )
      }
      acc.videoCount++
      acc.totalSizeBytes += video.sizeBytes
      if ((countMap[video.uri] ?: 0) > 0) acc.subtitledCount++
      if (video.lastModifiedMs > acc.latestModifiedMs) {
        acc.latestModifiedMs = video.lastModifiedMs
        acc.previewVideoUri = video.uri
      }
    }

    bucketMap.values.map { acc ->
      FolderBrowserItem(
        uri = acc.uri,
        name = acc.name,
        isRootLink = false,
        isMediaStoreBucket = true,
        displayPath = acc.displayPath,
        videoCount = acc.videoCount,
        subfolderCount = 0,
        totalSizeBytes = acc.totalSizeBytes,
        subtitledCount = acc.subtitledCount,
        lastScannedMs = acc.latestModifiedMs,
        previewVideoUri = acc.previewVideoUri
      )
    }.sortedBy { it.name.lowercase() }
  }.distinctUntilChanged().flowOn(Dispatchers.Default)

  val recentVideosFlow: Flow<List<VideoBrowserItem>> = combine(
    videoMetaDao.observeRecent(),
    subtitleDao.observeTrackCountsByVideo()
  ) { videos, counts ->
    val countMap = HashMap<String, Int>(counts.size)
    for (row in counts) countMap[row.videoUri] = row.count
    videos.map { it.toBrowserItem(countMap[it.uri] ?: 0) }
  }.distinctUntilChanged().flowOn(Dispatchers.Default)

  fun observeMediaStoreVideoChanges(): Flow<Unit> = callbackFlow {
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
      MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        trySend(Unit)
      }
    }
    context.contentResolver.registerContentObserver(collection, true, observer)
    awaitClose {
      runCatching { context.contentResolver.unregisterContentObserver(observer) }
    }
  }

  fun observeVideoMeta(videoUri: String): Flow<VideoMetaEntity?> = videoMetaDao.observeByUri(videoUri)

  suspend fun scanDeviceVideos(): DeviceScanResult =
    withContext(Dispatchers.IO) {
      if (!hasVideoPermission(context)) {
        return@withContext DeviceScanResult(0, 0, 0, 0, 0)
      }

      val existingList = videoMetaDao.getByParentPrefix("$MEDIASTORE_BUCKET_PREFIX%")
      val existingByUri = HashMap<String, VideoMetaEntity>(existingList.size * 2)
      for (entity in existingList) {
        existingByUri[entity.uri] = entity
      }

      val projection = buildList {
        add(MediaStore.Video.Media._ID)
        add(MediaStore.Video.Media.DISPLAY_NAME)
        add(MediaStore.Video.Media.DURATION)
        add(MediaStore.Video.Media.SIZE)
        add(MediaStore.Video.Media.DATE_MODIFIED)
        add(MediaStore.Video.Media.WIDTH)
        add(MediaStore.Video.Media.HEIGHT)
        add(MediaStore.Video.Media.BUCKET_ID)
        add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          add(MediaStore.Video.Media.RELATIVE_PATH)
        } else {
          @Suppress("DEPRECATION")
          add(MediaStore.Video.Media.DATA)
        }
      }.toTypedArray()

      val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
      } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
      }

      val toUpsert = ArrayList<VideoMetaEntity>()
      val seenUris = HashSet<String>(existingList.size * 2)
      val seenBuckets = HashSet<String>()
      var addedCount = 0
      var updatedCount = 0
      var querySucceeded = false

      runCatching {
        context.contentResolver.query(
          collection,
          projection,
          null,
          null,
          "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        )?.use { cursor ->
          querySucceeded = true
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
          val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
          val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
          val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
          val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
          val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
          val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
          val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
          val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
          val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
          } else {
            @Suppress("DEPRECATION")
            cursor.getColumnIndex(MediaStore.Video.Media.DATA)
          }

          while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val name = cursor.getString(nameCol) ?: continue
            val durationMs = if (cursor.isNull(durCol)) 0L else cursor.getLong(durCol)
            val sizeBytes = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
            val dateModSec = if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol)
            val dateModMs = if (dateModSec > 1_000_000_000_000L) dateModSec else dateModSec * 1000L
            val width = if (cursor.isNull(wCol)) 0 else cursor.getInt(wCol)
            val height = if (cursor.isNull(hCol)) 0 else cursor.getInt(hCol)
            val bucketId = cursor.getString(bucketIdCol) ?: "unknown"
            val bucketName = cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Videos"
            val rawPath = if (pathCol >= 0 && !cursor.isNull(pathCol)) cursor.getString(pathCol) else ""
            val cleanPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              rawPath.trimEnd('/')
            } else {
              rawPath.substringBeforeLast('/', "")
            }.ifBlank { bucketName }

            val contentUri = ContentUris.withAppendedId(collection, id)
            val uriStr = contentUri.toString()
            val bucketUri = "$MEDIASTORE_BUCKET_PREFIX$bucketId"
            val ext = name.substringAfterLast('.', "mp4").lowercase()

            seenUris.add(uriStr)
            seenBuckets.add(bucketUri)

            val existing = existingByUri[uriStr]
            if (existing == null) {
              toUpsert.add(
                VideoMetaEntity(
                  uri = uriStr,
                  parentFolderUri = bucketUri,
                  rootTreeUri = null,
                  title = name,
                  extension = ext,
                  displayPath = cleanPath,
                  folderName = bucketName,
                  durationMs = durationMs,
                  sizeBytes = sizeBytes,
                  width = width,
                  height = height,
                  lastModifiedMs = dateModMs
                )
              )
              addedCount++
            } else {
              val candidate = existing.copy(
                parentFolderUri = bucketUri,
                title = name,
                extension = ext,
                displayPath = cleanPath,
                folderName = bucketName,
                durationMs = if (durationMs > 0L) durationMs else existing.durationMs,
                sizeBytes = if (sizeBytes > 0L) sizeBytes else existing.sizeBytes,
                width = if (width > 0) width else existing.width,
                height = if (height > 0) height else existing.height,
                lastModifiedMs = if (dateModMs > 0L) dateModMs else existing.lastModifiedMs
              )
              if (candidate != existing) {
                toUpsert.add(candidate)
                updatedCount++
              }
            }
          }
        }
      }

      val staleUris = if (querySucceeded) {
        existingList.asSequence()
          .map { it.uri }
          .filterNot { it in seenUris }
          .toList()
      } else {
        emptyList()
      }

      if (toUpsert.isNotEmpty() || staleUris.isNotEmpty()) {
        videoMetaDao.syncDeviceVideos(toUpsert, staleUris)
      }

      DeviceScanResult(
        totalVideos = seenUris.size,
        totalFolders = seenBuckets.size,
        addedCount = addedCount,
        updatedCount = updatedCount,
        removedCount = staleUris.size
      )
    }

  private data class BucketAccumulator(
    val uri: String,
    val name: String,
    val displayPath: String,
    var previewVideoUri: String?,
    var latestModifiedMs: Long = 0L,
    var videoCount: Int = 0,
    var totalSizeBytes: Long = 0L,
    var subtitledCount: Int = 0
  )

  suspend fun addLinkedFolder(treeUri: Uri): Result<FolderBrowserItem> = withContext(Dispatchers.IO) {
    runCatching {
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          treeUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
      }
      val folderName = queryTreeDisplayName(treeUri) ?: "Video Folder"
      val scan = scanFolderStats(treeUri)
      val entity = LinkedFolderEntity(
        treeUri = treeUri.toString(),
        displayName = folderName,
        videoCount = scan.videoCount,
        subfolderCount = scan.subfolderCount,
        totalSizeBytes = scan.totalSizeBytes,
        previewVideoUri = scan.firstVideoUri,
        lastScannedMs = System.currentTimeMillis()
      )
      folderDao.upsert(entity)
      FolderBrowserItem(
        uri = entity.treeUri,
        name = entity.displayName,
        isRootLink = true,
        displayPath = entity.displayName,
        videoCount = entity.videoCount,
        subfolderCount = entity.subfolderCount,
        totalSizeBytes = entity.totalSizeBytes,
        subtitledCount = 0,
        lastScannedMs = entity.lastScannedMs,
        previewVideoUri = entity.previewVideoUri
      )
    }
  }

  suspend fun refreshLinkedFolder(treeUriString: String) = withContext(Dispatchers.IO) {
    runCatching {
      val treeUri = Uri.parse(treeUriString)
      val folderName = queryTreeDisplayName(treeUri) ?: "Video Folder"
      val scan = scanFolderStats(treeUri)
      folderDao.upsert(
        LinkedFolderEntity(
          treeUri = treeUriString,
          displayName = folderName,
          videoCount = scan.videoCount,
          subfolderCount = scan.subfolderCount,
          totalSizeBytes = scan.totalSizeBytes,
          previewVideoUri = scan.firstVideoUri,
          lastScannedMs = System.currentTimeMillis()
        )
      )
    }
  }

  suspend fun removeLinkedFolder(treeUriString: String) = withContext(Dispatchers.IO) {
    folderDao.delete(treeUriString)
  }

  suspend fun loadFolderContents(
    rootTreeUriString: String,
    folderDocumentUriString: String,
    folderDisplayPath: String,
    subtitleCountMap: Map<String, Int>
  ): FolderContents = withContext(Dispatchers.IO) {
    val rootTreeUri = Uri.parse(rootTreeUriString)
    val docId = if (folderDocumentUriString == rootTreeUriString) {
      DocumentsContract.getTreeDocumentId(rootTreeUri)
    } else {
      DocumentsContract.getDocumentId(Uri.parse(folderDocumentUriString))
    }

    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootTreeUri, docId)
    val projection = arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_SIZE,
      DocumentsContract.Document.COLUMN_LAST_MODIFIED
    )

    val subfolders = mutableListOf<FolderBrowserItem>()
    val videos = mutableListOf<VideoBrowserItem>()
    val toUpsert = mutableListOf<VideoMetaEntity>()
    val folderDisplayName = folderDisplayPath.substringAfterLast('/').ifBlank { "Folder" }

    val resolver = context.contentResolver
    runCatching {
      resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
        val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

        while (cursor.moveToNext()) {
          val childDocId = cursor.getString(idCol) ?: continue
          val name = cursor.getString(nameCol) ?: continue
          if (name.startsWith(".")) continue
          val mime = cursor.getString(mimeCol) ?: ""
          val size = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
          val lastMod = if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol)
          val childUri = DocumentsContract.buildDocumentUriUsingTree(rootTreeUri, childDocId)

          if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
            val childStats = scanFolderStatsDirect(rootTreeUri, childDocId, maxDepth = 1)
            val subPath = if (folderDisplayPath.isBlank()) name else "$folderDisplayPath/$name"
            subfolders.add(
              FolderBrowserItem(
                uri = childUri.toString(),
                name = name,
                isRootLink = false,
                displayPath = subPath,
                videoCount = childStats.videoCount,
                subfolderCount = childStats.subfolderCount,
                totalSizeBytes = childStats.totalSizeBytes,
                subtitledCount = 0,
                lastScannedMs = System.currentTimeMillis(),
                previewVideoUri = childStats.firstVideoUri
              )
            )
          } else if (isVideoDocument(name, mime)) {
            val uriStr = childUri.toString()
            val ext = name.substringAfterLast('.', "mp4").lowercase()
            val existing = videoMetaDao.getByUri(uriStr)
            val entity = existing?.copy(
              title = name,
              extension = ext,
              displayPath = folderDisplayPath,
              folderName = folderDisplayName,
              sizeBytes = if (size > 0L) size else existing.sizeBytes,
              lastModifiedMs = if (lastMod > 0L) lastMod else existing.lastModifiedMs,
              parentFolderUri = folderDocumentUriString,
              rootTreeUri = rootTreeUriString
            ) ?: VideoMetaEntity(
              uri = uriStr,
              parentFolderUri = folderDocumentUriString,
              rootTreeUri = rootTreeUriString,
              title = name,
              extension = ext,
              displayPath = folderDisplayPath,
              folderName = folderDisplayName,
              sizeBytes = size,
              lastModifiedMs = lastMod
            )
            if (entity != existing) {
              toUpsert.add(entity)
            }
            videos.add(entity.toBrowserItem(subtitleCountMap[uriStr] ?: 0))
          }
        }
      }
    }

    if (toUpsert.isNotEmpty()) {
      videoMetaDao.syncDeviceVideos(toUpsert, emptyList())
    }

    FolderContents(
      subfolders = subfolders.sortedBy { it.name.lowercase() },
      videos = videos
    )
  }

  suspend fun registerExternalVideo(videoUri: Uri): VideoBrowserItem = withContext(Dispatchers.IO) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        videoUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION
      )
    }
    val uriStr = videoUri.toString()
    val existing = videoMetaDao.getByUri(uriStr)
    val info = queryOpenableMetadata(videoUri)
    val title = info.first.ifBlank { existing?.title ?: "Video" }
    val size = if (info.second > 0L) info.second else (existing?.sizeBytes ?: 0L)
    val ext = title.substringAfterLast('.', "mp4").lowercase()

    val mediaMeta = if (existing == null || existing.durationMs == 0L) {
      readMediaMetadata(videoUri)
    } else {
      MediaMetaTuple(existing.durationMs, existing.width, existing.height)
    }

    val entity = (existing ?: VideoMetaEntity(
      uri = uriStr,
      parentFolderUri = "",
      rootTreeUri = null,
      title = title,
      extension = ext,
      displayPath = "Opened File"
    )).copy(
      title = title,
      extension = ext,
      sizeBytes = size,
      durationMs = mediaMeta.durationMs,
      width = mediaMeta.width,
      height = mediaMeta.height,
      lastModifiedMs = System.currentTimeMillis()
    )
    videoMetaDao.upsert(entity)
    entity.toBrowserItem(0)
  }

  suspend fun enrichVideoMetadataIfNeeded(videoUriString: String): VideoMetaEntity? =
    withContext(Dispatchers.IO) {
      val existing = videoMetaDao.getByUri(videoUriString) ?: return@withContext null
      if (existing.durationMs > 0L && existing.width > 0) return@withContext existing
      val meta = readMediaMetadata(Uri.parse(videoUriString))
      if (meta.durationMs > 0L || meta.width > 0) {
        val updated = existing.copy(
          durationMs = if (meta.durationMs > 0L) meta.durationMs else existing.durationMs,
          width = if (meta.width > 0) meta.width else existing.width,
          height = if (meta.height > 0) meta.height else existing.height
        )
        videoMetaDao.upsert(updated)
        updated
      } else {
        existing
      }
    }

  suspend fun updatePlaybackProgress(videoUri: String, positionMs: Long, durationMs: Long) =
    withContext(Dispatchers.IO) {
      val existing = videoMetaDao.getByUri(videoUri)
      if (existing == null) {
        val registered = registerExternalVideo(Uri.parse(videoUri))
        videoMetaDao.updatePlaybackProgress(
          uri = registered.uri,
          positionMs = positionMs.coerceAtLeast(0L),
          playedAtMs = System.currentTimeMillis(),
          durationMs = durationMs.coerceAtLeast(0L)
        )
      } else {
        videoMetaDao.updatePlaybackProgress(
          uri = videoUri,
          positionMs = positionMs.coerceAtLeast(0L),
          playedAtMs = System.currentTimeMillis(),
          durationMs = durationMs.coerceAtLeast(0L)
        )
      }
    }

  suspend fun resetProgress(videoUri: String) = withContext(Dispatchers.IO) {
    videoMetaDao.resetProgress(videoUri)
  }

  suspend fun setActiveSubtitleTrack(videoUri: String, trackId: Long?) = withContext(Dispatchers.IO) {
    videoMetaDao.setActiveSubtitleTrack(videoUri, trackId)
  }

  suspend fun getVideoMeta(videoUri: String): VideoMetaEntity? = withContext(Dispatchers.IO) {
    videoMetaDao.getByUri(videoUri)
  }

  private fun queryTreeDisplayName(treeUri: Uri): String? {
    val docId = DocumentsContract.getTreeDocumentId(treeUri)
    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
    return runCatching {
      context.contentResolver.query(
        docUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null
      )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
      }
    }.getOrNull() ?: docId.substringAfterLast(':').substringAfterLast('/').ifBlank { null }
  }

  private fun queryOpenableMetadata(uri: Uri): Pair<String, Long> {
    var name = ""
    var size = 0L
    runCatching {
      context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          if (!cursor.isNull(0)) name = cursor.getString(0)
          if (!cursor.isNull(1)) size = cursor.getLong(1)
        }
      }
    }
    return name to size
  }

  private data class ScanStats(
    val videoCount: Int,
    val subfolderCount: Int,
    val totalSizeBytes: Long,
    val firstVideoUri: String?
  )

  private fun scanFolderStats(treeUri: Uri): ScanStats {
    val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
    return scanFolderStatsDirect(treeUri, rootDocId, maxDepth = 2)
  }

  private fun scanFolderStatsDirect(treeUri: Uri, parentDocId: String, maxDepth: Int): ScanStats {
    var videos = 0
    var subfolders = 0
    var totalSize = 0L
    var firstVideoUri: String? = null
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection = arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_SIZE
    )
    runCatching {
      context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
        while (cursor.moveToNext()) {
          val childId = cursor.getString(idCol) ?: continue
          val name = cursor.getString(nameCol) ?: continue
          if (name.startsWith(".")) continue
          val mime = cursor.getString(mimeCol) ?: ""
          val size = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
          if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
            subfolders++
            if (maxDepth > 0) {
              val nested = scanFolderStatsDirect(treeUri, childId, maxDepth - 1)
              videos += nested.videoCount
              totalSize += nested.totalSizeBytes
              if (firstVideoUri == null) firstVideoUri = nested.firstVideoUri
            }
          } else if (isVideoDocument(name, mime)) {
            videos++
            totalSize += size
            if (firstVideoUri == null) {
              firstVideoUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
            }
          }
        }
      }
    }
    return ScanStats(videos, subfolders, totalSize, firstVideoUri)
  }

  private fun isVideoDocument(name: String, mime: String): Boolean {
    if (mime.startsWith("video/")) return true
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in VIDEO_EXTENSIONS
  }

  private data class MediaMetaTuple(val durationMs: Long, val width: Int, val height: Int)

  private fun readMediaMetadata(uri: Uri): MediaMetaTuple {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
      val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
      val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
      MediaMetaTuple(dur, w, h)
    } catch (_: Throwable) {
      MediaMetaTuple(0L, 0, 0)
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun VideoMetaEntity.toBrowserItem(subtitleTrackCount: Int): VideoBrowserItem =
    VideoBrowserItem(
      uri = uri,
      parentFolderUri = parentFolderUri,
      rootTreeUri = rootTreeUri,
      title = title,
      extension = extension,
      displayPath = displayPath,
      durationMs = durationMs,
      sizeBytes = sizeBytes,
      width = width,
      height = height,
      lastPositionMs = lastPositionMs,
      lastPlayedMs = lastPlayedMs,
      lastModifiedMs = lastModifiedMs,
      activeSubtitleTrackId = activeSubtitleTrackId,
      subtitleTrackCount = subtitleTrackCount
    )
}
