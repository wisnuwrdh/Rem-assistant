package com.ecosystemku.assistant.live2d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StageWallpaperStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun cleanupUnusedFiles_deletesOnlyUnreferencedFiles() {
        val dir = tempFolder.newFolder("stage_wallpaper")
        val manual = File(dir, "manual.jpg").apply { writeText("m") }
        val morning = File(dir, "slot_morning.jpg").apply { writeText("a") }
        val night = File(dir, "slot_night.jpg").apply { writeText("n") }
        val orphan = File(dir, "orphan.jpg").apply { writeText("o") }

        val deleted = StageWallpaperStorage.cleanupUnusedFiles(
            dir = dir,
            keepFileNames = setOf("manual.jpg", "slot_morning.jpg", "slot_night.jpg")
        )

        assertEquals(1, deleted)
        assertTrue(manual.exists())
        assertTrue(morning.exists())
        assertTrue(night.exists())
        assertFalse(orphan.exists())
    }

    @Test
    fun cleanupUnusedFiles_handlesMissingDirectorySafely() {
        val missingDir = File(tempFolder.root, "does_not_exist")
        val deleted = StageWallpaperStorage.cleanupUnusedFiles(missingDir, setOf("a.jpg"))
        assertEquals(0, deleted)
    }

    @Test
    fun listExistingFileNames_returnsOnlyRegularFileNames() {
        val dir = tempFolder.newFolder("stage_wallpaper_list")
        File(dir, "manual.jpg").writeText("m")
        File(dir, "slot_noon.jpg").writeText("n")
        File(dir, "nested_dir").mkdirs()

        val names = StageWallpaperStorage.listExistingFileNames(dir)
        assertEquals(setOf("manual.jpg", "slot_noon.jpg"), names)
    }
}
