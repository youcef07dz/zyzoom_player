package com.f2w.subframe.data.subtitle

import android.content.Context
import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.coroutineContext

object VoskModelUnpacker {
  private const val ASSET_MODEL_DIR = "model-en-us"
  private const val TARGET_DIR_NAME = "vosk-model-en-us"
  private const val UUID_FILE = "uuid"

  suspend fun ensureModelReady(context: Context): File = withContext(Dispatchers.IO) {
    val assets = context.assets
    val expectedUuid = readAssetText(assets, "$ASSET_MODEL_DIR/$UUID_FILE")
      ?: throw IOException("Offline Vosk English model is not bundled in assets ($ASSET_MODEL_DIR).")

    val targetDir = File(context.filesDir, TARGET_DIR_NAME)
    val installedUuidFile = File(targetDir, UUID_FILE)
    if (installedUuidFile.exists() && installedUuidFile.readText().trim() == expectedUuid.trim()) {
      val graphDir = File(targetDir, "graph")
      if (graphDir.exists() && targetDir.list()?.isNotEmpty() == true) {
        return@withContext targetDir
      }
    }

    if (targetDir.exists()) {
      targetDir.deleteRecursively()
    }
    targetDir.mkdirs()

    copyAssetDirectory(assets, ASSET_MODEL_DIR, targetDir)
    targetDir
  }

  private fun readAssetText(assets: AssetManager, path: String): String? {
    return runCatching {
      assets.open(path).bufferedReader().use { it.readText() }
    }.getOrNull()
  }

  private suspend fun copyAssetDirectory(
    assets: AssetManager,
    assetPath: String,
    destDir: File
  ) {
    coroutineContext.ensureActive()
    val children = assets.list(assetPath) ?: emptyArray()
    if (children.isEmpty()) {
      copyAssetFile(assets, assetPath, destDir)
      return
    }
    if (!destDir.exists()) {
      destDir.mkdirs()
    }
    for (child in children) {
      coroutineContext.ensureActive()
      val childAssetPath = "$assetPath/$child"
      val childDest = File(destDir, child)
      val grandChildren = assets.list(childAssetPath) ?: emptyArray()
      if (grandChildren.isEmpty()) {
        copyAssetFile(assets, childAssetPath, childDest)
      } else {
        copyAssetDirectory(assets, childAssetPath, childDest)
      }
    }
  }

  private fun copyAssetFile(assets: AssetManager, assetPath: String, destFile: File) {
    destFile.parentFile?.mkdirs()
    assets.open(assetPath).use { input ->
      FileOutputStream(destFile).use { output ->
        val buffer = ByteArray(16 * 1024)
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
          output.write(buffer, 0, read)
        }
        output.flush()
      }
    }
  }
}
