package com.ecosystemku.assistant.live2d

import java.io.File

object StageWallpaperStorage {

    fun listExistingFileNames(dir: File): Set<String> {
        if (!dir.exists() || !dir.isDirectory) return emptySet()
        return dir.listFiles()
            ?.filter { it.isFile }
            ?.map { it.name }
            ?.toSet()
            .orEmpty()
    }

    fun cleanupUnusedFiles(dir: File, keepFileNames: Set<String>): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        var deletedCount = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in keepFileNames) {
                if (file.delete()) deletedCount++
            }
        }
        return deletedCount
    }
}
