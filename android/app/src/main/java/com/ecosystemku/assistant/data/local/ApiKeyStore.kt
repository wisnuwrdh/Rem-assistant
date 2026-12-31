package com.ecosystemku.assistant.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.audio.TtsProviderConfig
import com.ecosystemku.assistant.data.audio.TtsProviderId
import com.ecosystemku.assistant.data.audio.TtsProviderRegistry
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AiConfigField(
    val prefKey: String,
    val title: String,
    val isSecret: Boolean,
    val placeholder: String,
    val helper: String,
    val emptyLabel: String
) {
    LLM_BASE_URL(
        prefKey = "llm_base_url",
        title = "Base URL LLM",
        isSecret = false,
        placeholder = "https://openrouter.ai/api/v1",
        helper = "Endpoint OpenAI-compatible. Akhiran /chat/completions otomatis ditambahkan bila belum ada.",
        emptyLabel = "Belum diisi (wajib)"
    ),
    LLM_MODEL(
        prefKey = "llm_model",
        title = "Model LLM",
        isSecret = false,
        placeholder = "openai/gpt-4o-mini",
        helper = "Nama ID model persis sesuai penyedia LLM (dipakai untuk chat, memori, & semua modul AI).",
        emptyLabel = "Belum diisi (wajib)"
    ),
    LLM_API_KEY(
        prefKey = "llm_api_key",
        title = "API Key LLM",
        isSecret = true,
        placeholder = "sk-...",
        helper = "Disimpan terenkripsi AES-256-GCM di Android Keystore perangkat ini.",
        emptyLabel = "Belum diisi (wajib)"
    ),
    LLM_VISION_MODEL(
        prefKey = "llm_vision_model",
        title = "Model Vision (Opsional)",
        isSecret = false,
        placeholder = "google/gemini-2.0-flash-001",
        helper = "Opsional: dipakai khusus saat mengirim gambar agar model utama tetap hemat. Kosongkan untuk memakai Model LLM utama.",
        emptyLabel = "Pakai Model Utama"
    ),
    LLM_VISION_BASE_URL(
        prefKey = "llm_vision_base_url",
        title = "Base URL Vision (Opsional)",
        isSecret = false,
        placeholder = "https://openrouter.ai/api/v1",
        helper = "Opsional: isi hanya jika penyedia Vision berbeda dari Base URL LLM utama.",
        emptyLabel = "Pakai Base URL Utama"
    ),
    LLM_VISION_API_KEY(
        prefKey = "llm_vision_api_key",
        title = "API Key Vision (Opsional)",
        isSecret = true,
        placeholder = "sk-...",
        helper = "Opsional: isi hanya jika penyedia Vision membutuhkan API Key terpisah.",
        emptyLabel = "Pakai API Key Utama"
    ),
    STT_BASE_URL(
        prefKey = "stt_base_url",
        title = "Base URL STT (Opsional)",
        isSecret = false,
        placeholder = "https://api.openai.com/v1",
        helper = "Opsional: endpoint Whisper (/audio/transcriptions). Kosongkan untuk memakai Base URL LLM utama.",
        emptyLabel = "Pakai Base URL Utama"
    ),
    STT_MODEL(
        prefKey = "stt_model",
        title = "Model STT (Opsional)",
        isSecret = false,
        placeholder = "whisper-1",
        helper = "Opsional: ID model transkripsi (mis. whisper-1 atau whisper-large-v3-turbo). Default: whisper-1.",
        emptyLabel = "whisper-1"
    ),
    STT_API_KEY(
        prefKey = "stt_api_key",
        title = "API Key STT (Opsional)",
        isSecret = true,
        placeholder = "sk-...",
        helper = "Opsional: isi hanya jika penyedia STT membutuhkan API Key terpisah dari LLM utama.",
        emptyLabel = "Pakai API Key Utama"
    ),
    LLM_PRIMARY_LABEL(
        prefKey = "llm_primary_label",
        title = "Nama Profil Utama",
        isSecret = false,
        placeholder = "Mis. Paket 170M",
        helper = "Label pendek untuk tombol pindah cepat profil utama di chat & Setelan.",
        emptyLabel = "Utama"
    ),
    LLM_ALT_LABEL(
        prefKey = "llm_alt_label",
        title = "Nama Profil Alternatif",
        isSecret = false,
        placeholder = "Mis. Uncensored / Cadangan",
        helper = "Label pendek untuk tombol pindah cepat profil alternatif di chat & Setelan.",
        emptyLabel = "Alternatif"
    ),
    LLM_ALT_BASE_URL(
        prefKey = "llm_alt_base_url",
        title = "Base URL Alternatif",
        isSecret = false,
        placeholder = "https://openrouter.ai/api/v1",
        helper = "Endpoint OpenAI-compatible untuk profil alternatif (dipakai khusus chat saat aktif; latar belakang tetap memakai Profil Utama).",
        emptyLabel = "Belum diisi (opsional)"
    ),
    LLM_ALT_MODEL(
        prefKey = "llm_alt_model",
        title = "Model LLM Alternatif",
        isSecret = false,
        placeholder = "deepseek-v4.1-flash:uncensored",
        helper = "Nama ID model persis untuk profil alternatif.",
        emptyLabel = "Belum diisi (opsional)"
    ),
    LLM_ALT_API_KEY(
        prefKey = "llm_alt_api_key",
        title = "API Key Alternatif",
        isSecret = true,
        placeholder = "sk-...",
        helper = "Disimpan terenkripsi AES-256-GCM di Android Keystore perangkat ini.",
        emptyLabel = "Belum diisi (opsional)"
    )
}

enum class LlmProfileSlot(
    val key: String,
    val defaultLabel: String
) {
    PRIMARY("primary", "Utama"),
    ALT("alt", "Alternatif");

    companion object {
        fun fromKey(raw: String?): LlmProfileSlot =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: PRIMARY
    }
}

internal object LlmProfileConfigStoreLogic {
    const val PREF_ACTIVE_PROFILE = "cfg_llm_active_profile"

    fun baseUrlField(slot: LlmProfileSlot): AiConfigField = when (slot) {
        LlmProfileSlot.PRIMARY -> AiConfigField.LLM_BASE_URL
        LlmProfileSlot.ALT -> AiConfigField.LLM_ALT_BASE_URL
    }

    fun modelField(slot: LlmProfileSlot): AiConfigField = when (slot) {
        LlmProfileSlot.PRIMARY -> AiConfigField.LLM_MODEL
        LlmProfileSlot.ALT -> AiConfigField.LLM_ALT_MODEL
    }

    fun apiKeyField(slot: LlmProfileSlot): AiConfigField = when (slot) {
        LlmProfileSlot.PRIMARY -> AiConfigField.LLM_API_KEY
        LlmProfileSlot.ALT -> AiConfigField.LLM_ALT_API_KEY
    }

    fun labelField(slot: LlmProfileSlot): AiConfigField = when (slot) {
        LlmProfileSlot.PRIMARY -> AiConfigField.LLM_PRIMARY_LABEL
        LlmProfileSlot.ALT -> AiConfigField.LLM_ALT_LABEL
    }

    fun isValidHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)

    fun readField(
        field: AiConfigField,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): String = if (field.isSecret) {
        val raw = storage.getString("enc_${field.prefKey}")
        if (raw.isNullOrEmpty()) "" else decrypt(raw).trim()
    } else {
        storage.getString("cfg_${field.prefKey}")?.trim().orEmpty()
    }

    fun isProfileConfigured(
        slot: LlmProfileSlot,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): Boolean {
        val base = readField(baseUrlField(slot), storage, decrypt)
        val model = readField(modelField(slot), storage, decrypt)
        val key = readField(apiKeyField(slot), storage, decrypt)
        return isValidHttpUrl(base) && model.isNotBlank() && key.isNotBlank()
    }

    fun getProfileLabel(
        slot: LlmProfileSlot,
        storage: TtsPrefsStorage
    ): String = storage.getString("cfg_${labelField(slot).prefKey}")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.take(28)
        ?: slot.defaultLabel

    fun getActiveChatProfile(
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): LlmProfileSlot {
        val saved = LlmProfileSlot.fromKey(storage.getString(PREF_ACTIVE_PROFILE))
        return if (saved == LlmProfileSlot.ALT && isProfileConfigured(LlmProfileSlot.ALT, storage, decrypt)) {
            LlmProfileSlot.ALT
        } else {
            LlmProfileSlot.PRIMARY
        }
    }

    fun setActiveChatProfile(
        slot: LlmProfileSlot,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): Boolean {
        if (slot == LlmProfileSlot.ALT && !isProfileConfigured(LlmProfileSlot.ALT, storage, decrypt)) {
            return false
        }
        storage.putString(PREF_ACTIVE_PROFILE, slot.key)
        return true
    }

    fun sanitizeActiveProfileAfterEdit(
        editedField: AiConfigField,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ) {
        val affectsAlt = editedField == AiConfigField.LLM_ALT_BASE_URL ||
            editedField == AiConfigField.LLM_ALT_MODEL ||
            editedField == AiConfigField.LLM_ALT_API_KEY
        if (affectsAlt &&
            LlmProfileSlot.fromKey(storage.getString(PREF_ACTIVE_PROFILE)) == LlmProfileSlot.ALT &&
            !isProfileConfigured(LlmProfileSlot.ALT, storage, decrypt)
        ) {
            storage.putString(PREF_ACTIVE_PROFILE, LlmProfileSlot.PRIMARY.key)
        }
    }
}

enum class TtsFieldKind(
    val keySuffix: String,
    val title: String,
    val isSecret: Boolean
) {
    API_KEY(keySuffix = "api_key", title = "API Key", isSecret = true),
    VOICE_ID(keySuffix = "voice_id", title = "Voice ID", isSecret = false),
    MODEL(keySuffix = "model", title = "Model", isSecret = false),
    BASE_URL(keySuffix = "base_url", title = "Base URL", isSecret = false),
    LANGUAGE(keySuffix = "language", title = "Bahasa TTS", isSecret = false)
}

interface TtsPrefsStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

private class SharedPrefsTtsStorage(
    private val prefs: SharedPreferences
) : TtsPrefsStorage {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }
}

data class TtsProviderSnapshot(
    val providerId: TtsProviderId,
    val maskedApiKey: String = "Belum diisi",
    val voiceId: String = "Belum diisi",
    val model: String = "Bawaan",
    val baseUrl: String = "Bawaan",
    val languageCode: String = TtsLanguagePreset.INDONESIAN,
    val isConfigured: Boolean = false
) {
    fun displayFor(kind: TtsFieldKind): String = when (kind) {
        TtsFieldKind.API_KEY -> maskedApiKey
        TtsFieldKind.VOICE_ID -> voiceId
        TtsFieldKind.MODEL -> model
        TtsFieldKind.BASE_URL -> baseUrl
        TtsFieldKind.LANGUAGE -> TtsLanguagePreset.displayLabel(languageCode)
    }

    fun isFilled(kind: TtsFieldKind): Boolean = when (kind) {
        TtsFieldKind.API_KEY -> maskedApiKey != "Belum diisi"
        TtsFieldKind.VOICE_ID -> voiceId != "Belum diisi" && !voiceId.startsWith("Bawaan")
        TtsFieldKind.MODEL -> !model.startsWith("Bawaan")
        TtsFieldKind.BASE_URL -> !baseUrl.startsWith("Bawaan")
        TtsFieldKind.LANGUAGE -> true
    }
}

internal object TtsConfigStoreLogic {
    private fun primaryKey(providerId: TtsProviderId, kind: TtsFieldKind): String {
        val prefix = if (kind.isSecret) "enc" else "cfg"
        return "${prefix}_tts_${providerId.key}_${kind.keySuffix}"
    }

    private fun legacyKeys(providerId: TtsProviderId, kind: TtsFieldKind): List<String> = when (providerId) {
        TtsProviderId.ELEVENLABS -> when (kind) {
            TtsFieldKind.API_KEY -> listOf("enc_elevenlabs_api_key")
            TtsFieldKind.VOICE_ID -> listOf("cfg_elevenlabs_voice_id")
            TtsFieldKind.MODEL -> listOf("cfg_elevenlabs_model")
            TtsFieldKind.BASE_URL -> listOf("cfg_elevenlabs_base_url")
            TtsFieldKind.LANGUAGE -> emptyList()
        }
        TtsProviderId.FISH_AUDIO -> when (kind) {
            TtsFieldKind.API_KEY -> listOf("enc_tts_api_key", "enc_fish_audio")
            TtsFieldKind.VOICE_ID -> listOf("cfg_tts_voice_id")
            TtsFieldKind.MODEL -> listOf("cfg_tts_model")
            TtsFieldKind.BASE_URL -> listOf("cfg_tts_base_url")
            TtsFieldKind.LANGUAGE -> emptyList()
        }
    }

    fun getField(
        providerId: TtsProviderId,
        kind: TtsFieldKind,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): String {
        val keysToCheck = listOf(primaryKey(providerId, kind)) + legacyKeys(providerId, kind)
        val raw = keysToCheck.firstNotNullOfOrNull { k ->
            storage.getString(k)?.takeIf { it.isNotBlank() }
        }
        val resolved = if (raw == null) {
            ""
        } else if (kind.isSecret) {
            decrypt(raw).trim()
        } else {
            raw.trim()
        }
        if (kind == TtsFieldKind.LANGUAGE) {
            val defaultLang = TtsProviderRegistry.get(providerId).spec.defaultLanguageCode
            return TtsLanguagePreset.normalizeCode(resolved, fallback = defaultLang)
        }
        return resolved
    }

    fun setField(
        providerId: TtsProviderId,
        kind: TtsFieldKind,
        value: String,
        storage: TtsPrefsStorage,
        encrypt: (String) -> String
    ) {
        val clean = if (kind == TtsFieldKind.LANGUAGE) {
            TtsLanguagePreset.normalizeCode(value, fallback = "")
        } else {
            value.trim()
        }
        val pKey = primaryKey(providerId, kind)
        if (clean.isEmpty()) {
            storage.putString(pKey, null)
            legacyKeys(providerId, kind).forEach { storage.putString(it, null) }
        } else if (kind.isSecret) {
            val encrypted = encrypt(clean)
            if (encrypted.isNotEmpty()) {
                storage.putString(pKey, encrypted)
            }
        } else {
            storage.putString(pKey, clean)
        }
    }

    fun getProviderConfig(
        providerId: TtsProviderId,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): TtsProviderConfig {
        return TtsProviderConfig(
            apiKey = getField(providerId, TtsFieldKind.API_KEY, storage, decrypt),
            voiceId = getField(providerId, TtsFieldKind.VOICE_ID, storage, decrypt),
            model = getField(providerId, TtsFieldKind.MODEL, storage, decrypt),
            baseUrl = getField(providerId, TtsFieldKind.BASE_URL, storage, decrypt),
            languageCode = getField(providerId, TtsFieldKind.LANGUAGE, storage, decrypt)
        )
    }

    fun displayField(
        providerId: TtsProviderId,
        kind: TtsFieldKind,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): String {
        val spec = TtsProviderRegistry.get(providerId).spec
        val raw = getField(providerId, kind, storage, decrypt)
        return when (kind) {
            TtsFieldKind.API_KEY -> {
                if (raw.isEmpty()) "Belum diisi"
                else if (raw.length <= 4) "••••"
                else "•••• ${raw.takeLast(4)}"
            }
            TtsFieldKind.VOICE_ID -> raw.ifEmpty {
                if (spec.requiresVoiceId) "Belum diisi" else "Bawaan"
            }
            TtsFieldKind.MODEL -> raw.ifEmpty { "Bawaan (${spec.defaultModel})" }
            TtsFieldKind.BASE_URL -> raw.ifEmpty { "Bawaan (${spec.displayName})" }
            TtsFieldKind.LANGUAGE -> TtsLanguagePreset.displayLabel(raw)
        }
    }

    fun snapshotFor(
        providerId: TtsProviderId,
        storage: TtsPrefsStorage,
        decrypt: (String) -> String
    ): TtsProviderSnapshot {
        val provider = TtsProviderRegistry.get(providerId)
        val cfg = getProviderConfig(providerId, storage, decrypt)
        return TtsProviderSnapshot(
            providerId = providerId,
            maskedApiKey = displayField(providerId, TtsFieldKind.API_KEY, storage, decrypt),
            voiceId = displayField(providerId, TtsFieldKind.VOICE_ID, storage, decrypt),
            model = displayField(providerId, TtsFieldKind.MODEL, storage, decrypt),
            baseUrl = displayField(providerId, TtsFieldKind.BASE_URL, storage, decrypt),
            languageCode = cfg.languageCode,
            isConfigured = provider.isConfigured(cfg)
        )
    }
}

data class AiConfigSnapshot(
    val llmBaseUrl: String = AiConfigField.LLM_BASE_URL.emptyLabel,
    val llmModel: String = AiConfigField.LLM_MODEL.emptyLabel,
    val llmMaskedKey: String = AiConfigField.LLM_API_KEY.emptyLabel,
    val llmPrimaryLabel: String = AiConfigField.LLM_PRIMARY_LABEL.emptyLabel,
    val llmAltLabel: String = AiConfigField.LLM_ALT_LABEL.emptyLabel,
    val llmAltBaseUrl: String = AiConfigField.LLM_ALT_BASE_URL.emptyLabel,
    val llmAltModel: String = AiConfigField.LLM_ALT_MODEL.emptyLabel,
    val llmAltMaskedKey: String = AiConfigField.LLM_ALT_API_KEY.emptyLabel,
    val activeChatProfile: LlmProfileSlot = LlmProfileSlot.PRIMARY,
    val isAltLlmConfigured: Boolean = false,
    val llmVisionModel: String = AiConfigField.LLM_VISION_MODEL.emptyLabel,
    val llmVisionBaseUrl: String = AiConfigField.LLM_VISION_BASE_URL.emptyLabel,
    val llmVisionMaskedKey: String = AiConfigField.LLM_VISION_API_KEY.emptyLabel,
    val sttBaseUrl: String = AiConfigField.STT_BASE_URL.emptyLabel,
    val sttModel: String = AiConfigField.STT_MODEL.emptyLabel,
    val sttMaskedKey: String = AiConfigField.STT_API_KEY.emptyLabel,
    val isLlmConfigured: Boolean = false,
    val ttsProviders: Map<TtsProviderId, TtsProviderSnapshot> = emptyMap()
) {
    fun displayFor(field: AiConfigField): String = when (field) {
        AiConfigField.LLM_BASE_URL -> llmBaseUrl
        AiConfigField.LLM_MODEL -> llmModel
        AiConfigField.LLM_API_KEY -> llmMaskedKey
        AiConfigField.LLM_PRIMARY_LABEL -> llmPrimaryLabel
        AiConfigField.LLM_ALT_LABEL -> llmAltLabel
        AiConfigField.LLM_ALT_BASE_URL -> llmAltBaseUrl
        AiConfigField.LLM_ALT_MODEL -> llmAltModel
        AiConfigField.LLM_ALT_API_KEY -> llmAltMaskedKey
        AiConfigField.LLM_VISION_MODEL -> llmVisionModel
        AiConfigField.LLM_VISION_BASE_URL -> llmVisionBaseUrl
        AiConfigField.LLM_VISION_API_KEY -> llmVisionMaskedKey
        AiConfigField.STT_BASE_URL -> sttBaseUrl
        AiConfigField.STT_MODEL -> sttModel
        AiConfigField.STT_API_KEY -> sttMaskedKey
    }

    fun isFilled(field: AiConfigField): Boolean = displayFor(field) != field.emptyLabel

    fun labelFor(slot: LlmProfileSlot): String = when (slot) {
        LlmProfileSlot.PRIMARY -> llmPrimaryLabel.ifBlank { LlmProfileSlot.PRIMARY.defaultLabel }
        LlmProfileSlot.ALT -> llmAltLabel.ifBlank { LlmProfileSlot.ALT.defaultLabel }
    }

    fun activeChatProfileLabel(): String = labelFor(activeChatProfile)

    fun activeChatModelLabel(): String = when (activeChatProfile) {
        LlmProfileSlot.PRIMARY -> llmModel
        LlmProfileSlot.ALT -> llmAltModel
    }

    fun isProfileConfigured(slot: LlmProfileSlot): Boolean = when (slot) {
        LlmProfileSlot.PRIMARY -> isLlmConfigured
        LlmProfileSlot.ALT -> isAltLlmConfigured
    }

    fun isActiveChatConfigured(): Boolean = isProfileConfigured(activeChatProfile)

    fun ttsSnapshot(providerId: TtsProviderId): TtsProviderSnapshot =
        ttsProviders[providerId] ?: TtsProviderSnapshot(providerId = providerId)
}

object ApiKeyStore {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "ecosystemku_apikey_master"
    private const val PREFS_NAME = "secure_apikeys_prefs"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun prefs(context: Context? = appContext) =
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getValue(field: AiConfigField, context: Context? = appContext): String {
        val p = prefs(context) ?: return ""
        return if (field.isSecret) {
            val raw = p.getString("enc_${field.prefKey}", null)
            if (raw.isNullOrEmpty()) "" else decrypt(raw)
        } else {
            p.getString("cfg_${field.prefKey}", "")?.trim().orEmpty()
        }
    }

    fun setValue(field: AiConfigField, value: String, context: Context? = appContext) {
        val p = prefs(context) ?: return
        val clean = value.trim()
        val editor = p.edit()
        if (field.isSecret) {
            val key = "enc_${field.prefKey}"
            if (clean.isEmpty()) editor.remove(key) else editor.putString(key, encrypt(clean))
        } else {
            val key = "cfg_${field.prefKey}"
            if (clean.isEmpty()) editor.remove(key) else editor.putString(key, clean)
        }
        editor.apply()
        LlmProfileConfigStoreLogic.sanitizeActiveProfileAfterEdit(field, SharedPrefsTtsStorage(p), ::decrypt)
    }

    fun getActiveChatProfile(context: Context? = appContext): LlmProfileSlot {
        val p = prefs(context) ?: return LlmProfileSlot.PRIMARY
        return LlmProfileConfigStoreLogic.getActiveChatProfile(SharedPrefsTtsStorage(p), ::decrypt)
    }

    fun setActiveChatProfile(slot: LlmProfileSlot, context: Context? = appContext): Boolean {
        val p = prefs(context) ?: return false
        return LlmProfileConfigStoreLogic.setActiveChatProfile(slot, SharedPrefsTtsStorage(p), ::decrypt)
    }

    fun getProfileLabel(slot: LlmProfileSlot, context: Context? = appContext): String {
        val p = prefs(context) ?: return slot.defaultLabel
        return LlmProfileConfigStoreLogic.getProfileLabel(slot, SharedPrefsTtsStorage(p))
    }

    fun isProfileConfigured(slot: LlmProfileSlot, context: Context? = appContext): Boolean {
        val p = prefs(context) ?: return false
        return LlmProfileConfigStoreLogic.isProfileConfigured(slot, SharedPrefsTtsStorage(p), ::decrypt)
    }

    fun isChatLlmConfigured(context: Context? = appContext): Boolean =
        isProfileConfigured(getActiveChatProfile(context), context) ||
            isProfileConfigured(LlmProfileSlot.PRIMARY, context)

    fun displayValue(field: AiConfigField, context: Context? = appContext): String {
        val raw = getValue(field, context)
        if (raw.isEmpty()) return field.emptyLabel
        if (!field.isSecret) return raw
        return if (raw.length <= 4) "••••" else "•••• ${raw.takeLast(4)}"
    }

    fun getTtsField(
        providerId: TtsProviderId,
        kind: TtsFieldKind,
        context: Context? = appContext
    ): String {
        val p = prefs(context) ?: return if (kind == TtsFieldKind.LANGUAGE) {
            TtsProviderRegistry.get(providerId).spec.defaultLanguageCode
        } else ""
        return TtsConfigStoreLogic.getField(providerId, kind, SharedPrefsTtsStorage(p), ::decrypt)
    }

    fun setTtsField(
        providerId: TtsProviderId,
        kind: TtsFieldKind,
        value: String,
        context: Context? = appContext
    ) {
        val p = prefs(context) ?: return
        TtsConfigStoreLogic.setField(providerId, kind, value, SharedPrefsTtsStorage(p), ::encrypt)
    }

    fun getTtsProviderConfig(
        providerId: TtsProviderId,
        context: Context? = appContext
    ): TtsProviderConfig {
        val p = prefs(context) ?: return TtsProviderConfig(
            languageCode = TtsProviderRegistry.get(providerId).spec.defaultLanguageCode
        )
        return TtsConfigStoreLogic.getProviderConfig(providerId, SharedPrefsTtsStorage(p), ::decrypt)
    }

    fun isTtsProviderConfigured(
        providerId: TtsProviderId,
        context: Context? = appContext
    ): Boolean = TtsProviderRegistry.get(providerId).isConfigured(getTtsProviderConfig(providerId, context))

    fun isLlmConfigured(context: Context? = appContext): Boolean =
        isProfileConfigured(LlmProfileSlot.PRIMARY, context)

    fun snapshot(context: Context? = appContext): AiConfigSnapshot {
        val p = prefs(context)
        val ttsSnapshots = if (p != null) {
            val storage = SharedPrefsTtsStorage(p)
            TtsProviderRegistry.providers.associate { provider ->
                provider.id to TtsConfigStoreLogic.snapshotFor(provider.id, storage, ::decrypt)
            }
        } else {
            TtsProviderRegistry.providers.associate { provider ->
                provider.id to TtsProviderSnapshot(
                    providerId = provider.id,
                    languageCode = provider.spec.defaultLanguageCode
                )
            }
        }
        val activeProfile = getActiveChatProfile(context)
        return AiConfigSnapshot(
            llmBaseUrl = displayValue(AiConfigField.LLM_BASE_URL, context),
            llmModel = displayValue(AiConfigField.LLM_MODEL, context),
            llmMaskedKey = displayValue(AiConfigField.LLM_API_KEY, context),
            llmPrimaryLabel = getProfileLabel(LlmProfileSlot.PRIMARY, context),
            llmAltLabel = getProfileLabel(LlmProfileSlot.ALT, context),
            llmAltBaseUrl = displayValue(AiConfigField.LLM_ALT_BASE_URL, context),
            llmAltModel = displayValue(AiConfigField.LLM_ALT_MODEL, context),
            llmAltMaskedKey = displayValue(AiConfigField.LLM_ALT_API_KEY, context),
            activeChatProfile = activeProfile,
            isAltLlmConfigured = isProfileConfigured(LlmProfileSlot.ALT, context),
            llmVisionModel = displayValue(AiConfigField.LLM_VISION_MODEL, context),
            llmVisionBaseUrl = displayValue(AiConfigField.LLM_VISION_BASE_URL, context),
            llmVisionMaskedKey = displayValue(AiConfigField.LLM_VISION_API_KEY, context),
            sttBaseUrl = displayValue(AiConfigField.STT_BASE_URL, context),
            sttModel = displayValue(AiConfigField.STT_MODEL, context),
            sttMaskedKey = displayValue(AiConfigField.STT_API_KEY, context),
            isLlmConfigured = isLlmConfigured(context),
            ttsProviders = ttsSnapshots
        )
    }

    fun getCloudPassphrase(context: Context? = appContext): String {
        val p = prefs(context) ?: return ""
        val raw = p.getString("enc_cloud_passphrase", null)
        return if (raw.isNullOrEmpty()) "" else decrypt(raw)
    }

    fun setCloudPassphrase(passphrase: String, context: Context? = appContext) {
        val p = prefs(context) ?: return
        val clean = passphrase.trim()
        val editor = p.edit()
        if (clean.isEmpty()) {
            editor.remove("enc_cloud_passphrase")
        } else {
            editor.putString("enc_cloud_passphrase", encrypt(clean))
        }
        editor.apply()
    }

    fun hasCloudPassphrase(context: Context? = appContext): Boolean =
        getCloudPassphrase(context).isNotEmpty()

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val enc = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "$iv:$enc"
        }.getOrDefault("")
    }

    private fun decrypt(payload: String): String {
        return runCatching {
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
