package com.f2w.subframe

import android.app.Application
import com.f2w.subframe.data.db.SubFrameDatabase
import com.f2w.subframe.data.media.ThumbnailLoader
import com.f2w.subframe.data.prefs.PreferencesRepository
import com.f2w.subframe.data.repository.MediaLibraryRepository
import com.f2w.subframe.data.repository.SubtitleRepository
import com.f2w.subframe.data.subtitle.OfflineSttEngine
import com.f2w.subframe.data.subtitle.SubtitleTranslator
import com.f2w.subframe.data.subtitle.TranslationModelManager
import com.f2w.subframe.data.subtitle.VoskModelManager

class SubFrameApp : Application() {
  lateinit var database: SubFrameDatabase
    private set
  lateinit var preferencesRepository: PreferencesRepository
    private set
  lateinit var mediaLibraryRepository: MediaLibraryRepository
    private set
  lateinit var subtitleRepository: SubtitleRepository
    private set
  lateinit var voskModelManager: VoskModelManager
    private set
  lateinit var offlineSttEngine: OfflineSttEngine
    private set
  lateinit var translationModelManager: TranslationModelManager
    private set
  lateinit var subtitleTranslator: SubtitleTranslator
    private set
  lateinit var thumbnailLoader: ThumbnailLoader
    private set

  override fun onCreate() {
    super.onCreate()
    database = SubFrameDatabase.getInstance(this)
    preferencesRepository = PreferencesRepository(this)
    mediaLibraryRepository = MediaLibraryRepository(
      context = this,
      folderDao = database.linkedFolderDao(),
      videoMetaDao = database.videoMetaDao(),
      subtitleDao = database.subtitleDao()
    )
    subtitleRepository = SubtitleRepository(
      context = this,
      subtitleDao = database.subtitleDao(),
      videoMetaDao = database.videoMetaDao()
    )
    voskModelManager = VoskModelManager(this)
    offlineSttEngine = OfflineSttEngine(
      context = this,
      subtitleRepository = subtitleRepository,
      mediaLibraryRepository = mediaLibraryRepository,
      modelManager = voskModelManager
    )
    translationModelManager = TranslationModelManager(this)
    subtitleTranslator = SubtitleTranslator(
      subtitleRepository = subtitleRepository,
      mediaLibraryRepository = mediaLibraryRepository,
      translationModelManager = translationModelManager
    )
    thumbnailLoader = ThumbnailLoader(this)
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    when {
      level >= TRIM_MEMORY_COMPLETE || level == TRIM_MEMORY_RUNNING_CRITICAL -> {
        thumbnailLoader.clearMemoryCache()
        offlineSttEngine.evictCachedModelIfIdle()
      }
      level >= TRIM_MEMORY_UI_HIDDEN -> {
        thumbnailLoader.trimMemoryCache(0.5f)
      }
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    thumbnailLoader.clearMemoryCache()
    offlineSttEngine.evictCachedModelIfIdle()
  }
}
