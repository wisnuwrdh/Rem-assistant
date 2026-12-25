package com.ecosystemku.assistant.live2d

import kotlinx.serialization.Serializable

object CostumePrefsKeys {
    const val PREF_ACTIVE_COSTUME = "asisten_rem_costume"
    const val PREF_INCLUDE_COSTUMES_MANUAL = "asisten_backup_include_costumes_manual"
    const val PREF_INCLUDE_COSTUMES_CLOUD = "asisten_backup_include_costumes_cloud"

    const val COSTUME_MAID_ID = "maid"
    const val COSTUME_SWIMSUIT_ID = "swimsuit"

    val RESERVED_IDS: Set<String> = setOf(COSTUME_MAID_ID, COSTUME_SWIMSUIT_ID)
}

@Serializable
data class CustomCostumeRecord(
    val id: String,
    val displayName: String,
    val importedAtMs: Long,
    val sizeBytes: Long,
    val textureCount: Int,
    val baseTextureSource: String,
    val physicsSource: String,
    val description: String = ""
)

@Serializable
data class CostumeIndexDto(
    val version: Int = 1,
    val costumes: List<CustomCostumeRecord> = emptyList()
)

data class CostumeOption(
    val id: String,
    val displayName: String,
    val isBuiltIn: Boolean,
    val modelUrl: String,
    val sizeBytes: Long = 0L,
    val importedAtMs: Long = 0L,
    val description: String = ""
) {
    /**
     * URL dengan cache-buster untuk kostum impor agar WebView tidak memakai tekstur lama
     * setelah kostum dihapus lalu diimpor ulang atau direstore.
     */
    fun versionedModelUrl(): String {
        if (isBuiltIn || importedAtMs <= 0L) return modelUrl
        val sep = if (modelUrl.contains('?')) '&' else '?'
        return "$modelUrl${sep}v=$importedAtMs"
    }
}
