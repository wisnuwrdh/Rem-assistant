# ElevenLabs Indonesian TTS (Chat & Call Mode) Design

**Goal:** Allow users to configure ElevenLabs as a cloud TTS provider in `Setelan` and use it for Indonesian speech output in both normal chat and hands-free Call Mode without generating `[JA]...[/JA]` tags.

## Approaches Considered

1. **ElevenLabs TTS for Chat + Call Mode (keeping `SpeechRecognizer` + Rem LLM)** *(Selected)* — Uses ElevenLabs `/v1/text-to-speech/{voice_id}/stream` for Indonesian audio output in both normal chat and `RemCallScreen`, while keeping on-device `SpeechRecognizer` (`id-ID`) and Rem's local LLM pipeline (Memories, Knowledge Graph, 5 productivity modules).
2. **ElevenLabs Scribe STT + ElevenLabs TTS** — Adds extra paid STT API latency/cost and audio recording pipeline changes when the user only requested ElevenLabs TTS setup and Call Mode playback.
3. **ElevenLabs Conversational AI WebSocket** — Bypasses Rem's local LLM, memory graph, and module actions.

## Architecture & Behavior

- **Credentials (`ApiKeyStore`):** Add `ELEVENLABS_API_KEY` (AES-256-GCM encrypted), `ELEVENLABS_VOICE_ID`, `ELEVENLABS_MODEL` (default `eleven_flash_v2_5`), and `ELEVENLABS_BASE_URL` (default `https://api.elevenlabs.io/v1`), plus `isElevenLabsConfigured()`.
- **Engine Mode (`TtsEngineMode`):** Add `ELEVENLABS`. In `AUTO`, priority is: ElevenLabs (when API Key & Voice ID are configured) → Fish Audio (when Fish Key is configured) → Supertonic 3 Local → Android TTS (`id-ID`) → bundled clips.
- **No `[JA]` Generation (`RemChatOrchestrator`):** `includeJapaneseTts` remains `true` only when Fish Audio is active (`!usesElevenLabs && usesFishAudio`), so ElevenLabs receives clean Indonesian text normalized by `IndonesianTtsNormalizer` and streamed via `CallSentenceSplitter`.
- **Playback & Lip-Sync (`TtsAudioManager` + `InMemoryWavRegistry`):** Fetch MP3 bytes in RAM (`Dispatchers.IO`), register under `memwav://<gen>_<idx>/audio.mp3`, and play via `ExoPlayer` (preserving `TeeAudioProcessor` lip-sync and `CallAudioRouter` routing). In Call Mode, `getCallEngineLabel()` displays `"ElevenLabs · Cloud"`, and network/API failures fall back to Supertonic / Android TTS.
- **Settings UI (`SetelanScreen` & `AsistenViewModel`):** Add an "ElevenLabs Cloud (Indonesia · Chat & Call)" config card with the 4 fields and a "Test Suara" button.
