package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.db.LinkedFolderDao
import com.example.data.db.LinkedFolderEntity
import com.example.data.db.SubtitleDao
import com.example.data.db.VideoMetaDao
import com.example.data.db.VideoMetaEntity
import com.example.data.model.FolderBrowserItem
import com.example.data.model.FolderContents
import com.example.data.model.VideoBrowserItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class MediaLibraryRepository(
  private val context: Context,
  private val folderDao: LinkedFolderDao,
  private val videoMetaDao: VideoMetaDao,
  private val subtitleDao: SubtitleDao
) {
  companion object {
    private val VIDEO_EXTENSIONS = setOf(
      "mp4", "mkv", "webm", "mov", "m4v", "avi", "3gp", "ts", "flv", "wmv", "mpg", "mpeg", "ogv"
    )
  }

  val rootFoldersFlow: Flow<List<FolderBrowserItem>> = combine(
    folderDao.observeAll(),
    videoMetaDao.observeAll(),
    subtitleDao.observeTrackCountsByVideo()
  ) { folders, videos, counts ->
    val countMap = counts.associate { it.videoUri to it.count }
    folders.map { folder ->
      val folderVideos = videos.filter { it.rootTreeUri == folder.treeUri }
      val subtitled = folderVideos.count { (countMap[it.uri] ?: 0) > 0 }
      FolderBrowserItem(
        uri = folder.treeUri,
        name = folder.displayName,
        isRootLink = true,
        videoCount = folder.videoCount,
        subfolderCount = folder.subfolderCount,
        totalSizeBytes = folder.totalSizeBytes,
        subtitledCount = subtitled,
        lastScannedMs = folder.lastScannedMs,
        previewVideoUri = folder.previewVideoUri
      )
    }
  }

  val recentVideosFlow: Flow<List<VideoBrowserItem>> = combine(
    videoMetaDao.observeRecent(),
    subtitleDao.observeTrackCountsByVideo()
  ) { videos, counts ->
    val countMap = counts.associate { it.videoUri to it.count }
    videos.map { it.toBrowserItem(countMap[it.uri] ?: 0) }
  }

  fun observeVideoMeta(videoUri: String): Flow<VideoMetaEntity?> = videoMetaDao.observeByUri(videoUri)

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
            subfolders.add(
              FolderBrowserItem(
                uri = childUri.toString(),
                name = name,
                isRootLink = false,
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
              sizeBytes = size,
              lastModifiedMs = lastMod
            )
            videoMetaDao.upsert(entity)
            videos.add(entity.toBrowserItem(subtitleCountMap[uriStr] ?: 0))
          }
        }
      }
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
      extension = ext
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
