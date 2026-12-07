package com.ecosystemku.assistant.data.audio

object TtsProviderRegistry {
    val providers: List<TtsProvider> = listOf(
        ElevenLabsTtsProvider,
        FishAudioTtsProvider
    )

    fun get(id: TtsProviderId): TtsProvider =
        providers.first { it.id == id }

    fun resolveCandidates(
        mode: TtsEngineMode,
        configProvider: (TtsProviderId) -> TtsProviderConfig
    ): List<Pair<TtsProvider, TtsProviderConfig>> {
        val targets: List<TtsProvider> = when (mode) {
            TtsEngineMode.AUTO -> providers
            TtsEngineMode.ELEVENLABS -> listOf(get(TtsProviderId.ELEVENLABS))
            TtsEngineMode.FISH_AUDIO -> listOf(get(TtsProviderId.FISH_AUDIO))
            TtsEngineMode.LOCAL_PIPER,
            TtsEngineMode.CLIPS_ONLY -> emptyList()
        }
        return targets.mapNotNull { provider ->
            val cfg = configProvider(provider.id)
            if (provider.isConfigured(cfg)) provider to cfg else null
        }
    }
}
