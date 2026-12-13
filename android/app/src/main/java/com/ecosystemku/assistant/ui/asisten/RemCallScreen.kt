package com.ecosystemku.assistant.ui.asisten

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material3.Icon
import com.ecosystemku.assistant.data.audio.CallAudioRoute
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.StatusOnline
import com.ecosystemku.assistant.ui.theme.StatusSpeaking
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

private enum class RemCallPhase {
    LISTENING,
    THINKING,
    SPEAKING,
    MUTED,
    ERROR
}

@Composable
fun RemCallScreen(
    uiState: AsistenUiState,
    mouthLevelFlow: StateFlow<Float>,
    streamingTextFlow: StateFlow<String>,
    thinkingStatusFlow: StateFlow<String> = MutableStateFlow(""),
    onSendCallMessage: (String) -> Unit,
    onToggleMicMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onBargeIn: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) {
        onEndCall()
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val mouthLevel by mouthLevelFlow.collectAsStateWithLifecycle()
    val streamingText by streamingTextFlow.collectAsStateWithLifecycle()
    val thinkingStatus by thinkingStatusFlow.collectAsStateWithLifecycle()

    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val speechAvailable = remember(context) { SpeechRecognizer.isRecognitionAvailable(context) }
    var micRms by remember { mutableFloatStateOf(0f) }
    var isRecognizerListening by remember { mutableStateOf(false) }
    var liveTranscript by remember { mutableStateOf("") }
    var speechError by remember {
        mutableStateOf(if (speechAvailable) null else "Pengenal suara tidak tersedia di perangkat ini.")
    }
    var listenRetryTrigger by remember { mutableIntStateOf(0) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val isSpeakingOrBusy = uiState.isSpeaking || uiState.isCallAudioBusy
    val shouldListen = isLifecycleResumed &&
        speechAvailable &&
        !uiState.isCallMicMuted &&
        !uiState.isThinking &&
        !isSpeakingOrBusy

    val currentShouldListen by rememberUpdatedState(shouldListen)
    val currentOnSendCallMessage by rememberUpdatedState(onSendCallMessage)

    // Satu instance SpeechRecognizer selama sesi telepon berlangsung (di Main thread)
    var hasDeliveredSessionResult by remember { mutableStateOf(false) }
    var lastSentTranscript by remember { mutableStateOf("") }
    var lastSentAtMs by remember { mutableStateOf(0L) }

    DisposableEffect(speechAvailable) {
        if (!speechAvailable) {
            onDispose {}
        } else {
            var disposed = false
            val sr = runCatching {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            }.getOrNull()
            recognizer = sr

            if (sr == null) {
                speechError = "Gagal menginisialisasi pengenal suara."
            } else {
                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (disposed) return
                        hasDeliveredSessionResult = false
                        isRecognizerListening = true
                        speechError = null
                    }

                    override fun onBeginningOfSpeech() {
                        if (disposed) return
                        isRecognizerListening = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        if (disposed) return
                        micRms = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        if (disposed) return
                        isRecognizerListening = false
                        micRms = 0f
                    }

                    override fun onError(error: Int) {
                        if (disposed) return
                        isRecognizerListening = false
                        micRms = 0f
                        if (!currentShouldListen) return

                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                                liveTranscript = ""
                                listenRetryTrigger++
                            }
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                            SpeechRecognizer.ERROR_CLIENT -> {
                                runCatching { sr.cancel() }
                                scope.launch {
                                    delay(500L)
                                    if (!disposed && currentShouldListen) {
                                        listenRetryTrigger++
                                    }
                                }
                            }
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                speechError = "Izin mikrofon diperlukan untuk mode telepon."
                            }
                            SpeechRecognizer.ERROR_AUDIO -> {
                                speechError = "Gagal merekam audio dari mikrofon."
                            }
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                                speechError = "Koneksi pengenal suara bermasalah, mencoba ulang..."
                                scope.launch {
                                    delay(900L)
                                    if (!disposed && currentShouldListen) {
                                        listenRetryTrigger++
                                    }
                                }
                            }
                            else -> {
                                scope.launch {
                                    delay(500L)
                                    if (!disposed && currentShouldListen) {
                                        listenRetryTrigger++
                                    }
                                }
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        if (disposed || hasDeliveredSessionResult) return
                        hasDeliveredSessionResult = true
                        isRecognizerListening = false
                        micRms = 0f
                        val matches = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            .orEmpty()
                        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val spoken = VoiceTranscriptHelper.pickBestCandidate(matches, scores)
                            .ifBlank { VoiceTranscriptHelper.normalizeAppTerms(liveTranscript) }
                            .trim()
                        liveTranscript = ""

                        val nowMs = System.currentTimeMillis()
                        val isRapidDuplicate = spoken.isNotBlank() &&
                            spoken.equals(lastSentTranscript, ignoreCase = true) &&
                            (nowMs - lastSentAtMs) < 1_500L

                        if (spoken.isNotBlank() && !isRapidDuplicate && currentShouldListen) {
                            lastSentTranscript = spoken
                            lastSentAtMs = nowMs
                            currentOnSendCallMessage(spoken)
                        } else if (currentShouldListen) {
                            listenRetryTrigger++
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (disposed) return
                        val rawPartial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (rawPartial.isNotEmpty()) {
                            liveTranscript = VoiceTranscriptHelper.normalizeAppTerms(rawPartial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            onDispose {
                disposed = true
                recognizer = null
                runCatching {
                    sr?.cancel()
                    sr?.destroy()
                }
            }
        }
    }

    // Jeda proteksi gema (~450 ms di Speaker / ~280 ms di TWS/Headset) setelah audio Rem berhenti sebelum mikrofon menyala lagi
    LaunchedEffect(shouldListen, listenRetryTrigger, recognizer) {
        val activeSr = recognizer ?: return@LaunchedEffect
        if (!shouldListen) {
            isRecognizerListening = false
            micRms = 0f
            liveTranscript = ""
            runCatching { activeSr.cancel() }
            return@LaunchedEffect
        }
        val echoGuardDelayMs = if (uiState.callAudioRoute == CallAudioRoute.SPEAKER) 450L else 280L
        delay(echoGuardDelayMs)
        if (!isActive || !currentShouldListen) return@LaunchedEffect
        speechError = null
        hasDeliveredSessionResult = false
        runCatching {
            activeSr.startListening(buildCallSpeechIntent(context))
        }.onFailure { err ->
            isRecognizerListening = false
            speechError = err.message ?: "Gagal menyalakan mikrofon."
        }
    }

    // Timer durasi panggilan
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            elapsedSeconds++
        }
    }
    val durationText = remember(elapsedSeconds) {
        String.format(Locale.US, "%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
    }

    val phase = when {
        isSpeakingOrBusy -> RemCallPhase.SPEAKING
        uiState.isThinking -> RemCallPhase.THINKING
        speechError != null -> RemCallPhase.ERROR
        uiState.isCallMicMuted -> RemCallPhase.MUTED
        else -> RemCallPhase.LISTENING
    }

    val targetPulseLevel = when (phase) {
        RemCallPhase.SPEAKING -> mouthLevel.coerceIn(0f, 1f)
        RemCallPhase.LISTENING -> if (isRecognizerListening) micRms.coerceIn(0f, 1f) else 0.08f
        RemCallPhase.THINKING -> 0.22f
        RemCallPhase.MUTED, RemCallPhase.ERROR -> 0f
    }
    val smoothPulse by animateFloatAsState(
        targetValue = targetPulseLevel,
        animationSpec = tween(durationMillis = 100),
        label = "callPulseLevel"
    )
    val idleBreath by rememberInfiniteTransition(label = "callBreath").animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "callBreathScale"
    )

    val phaseAccentColor = when (phase) {
        RemCallPhase.SPEAKING -> StatusSpeaking
        RemCallPhase.THINKING -> AccentBlue
        RemCallPhase.LISTENING -> StatusOnline
        RemCallPhase.MUTED -> TextSubtle
        RemCallPhase.ERROR -> SemanticDanger
    }

    val statusLabel = when (phase) {
        RemCallPhase.SPEAKING -> "Berbicara…"
        RemCallPhase.THINKING -> thinkingStatus.ifBlank { "Berpikir…" }
        RemCallPhase.LISTENING -> if (isRecognizerListening) "Mendengarkan…" else "Menyiapkan mikrofon…"
        RemCallPhase.MUTED -> "Mikrofon dibisukan"
        RemCallPhase.ERROR -> speechError ?: "Mikrofon bermasalah"
    }

    val latestAssistantText = remember(uiState.messages, streamingText, uiState.isThinking) {
        if (streamingText.isNotBlank()) {
            streamingText
        } else {
            uiState.messages.lastOrNull { it.role == "assistant" }?.content.orEmpty()
        }
    }

    val canBargeIn = phase == RemCallPhase.SPEAKING || phase == RemCallPhase.THINKING

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DominantBg)
    ) {
        // Aura radial latar belakang lembut sesuai fase panggilan
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        phaseAccentColor.copy(alpha = 0.20f + smoothPulse * 0.14f),
                        phaseAccentColor.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.40f),
                    radius = size.maxDimension * 0.52f
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Panggilan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SecondarySurface.copy(alpha = 0.85f))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = uiState.callEngineLabel,
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SecondarySurface.copy(alpha = 0.85f))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = durationText,
                        fontFamily = UiSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Avatar Rem Statis + Glow Ring RMS
            val outerScale = when (phase) {
                RemCallPhase.SPEAKING, RemCallPhase.LISTENING -> idleBreath + smoothPulse * 0.30f
                RemCallPhase.THINKING -> idleBreath * 1.05f
                else -> 1f
            }
            val innerScale = when (phase) {
                RemCallPhase.SPEAKING, RemCallPhase.LISTENING -> 1.04f + smoothPulse * 0.16f
                RemCallPhase.THINKING -> 1.04f
                else -> 1f
            }

            Box(
                modifier = Modifier
                    .size(216.dp)
                    .clickable(enabled = canBargeIn) { onBargeIn() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(198.dp)
                        .scale(outerScale)
                        .clip(CircleShape)
                        .background(phaseAccentColor.copy(alpha = 0.12f + smoothPulse * 0.14f))
                )
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .scale(innerScale)
                        .clip(CircleShape)
                        .background(phaseAccentColor.copy(alpha = 0.20f + smoothPulse * 0.16f))
                )
                Image(
                    painter = painterResource(id = R.drawable.rem_chat_avatar),
                    contentDescription = "Avatar Rem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(144.dp)
                        .shadow(16.dp, CircleShape, ambientColor = phaseAccentColor, spotColor = phaseAccentColor)
                        .clip(CircleShape)
                        .border(2.5.dp, phaseAccentColor, CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Rem",
                fontFamily = EditorialSerif,
                fontSize = 32.sp,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SecondarySurface.copy(alpha = 0.90f))
                    .border(1.dp, BorderLight, RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(phaseAccentColor)
                )
                Text(
                    text = statusLabel,
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (phase == RemCallPhase.ERROR) SemanticDanger else TextPrimary
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Pratinjau transkrip / respons aktif yang ringkas
            val displayCaption = when {
                liveTranscript.isNotBlank() -> "${uiState.profileName}: $liveTranscript"
                phase == RemCallPhase.SPEAKING || phase == RemCallPhase.THINKING -> latestAssistantText
                else -> "Bicara santai, Rem otomatis mendengarkan ${uiState.profileName}."
            }
            val captionScroll = rememberScrollState()
            LaunchedEffect(displayCaption) {
                captionScroll.animateScrollTo(captionScroll.maxValue)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp, max = 128.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SecondarySurface.copy(alpha = 0.78f))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
                    .verticalScroll(captionScroll)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayCaption,
                    fontFamily = UiSans,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = if (liveTranscript.isNotBlank() || phase == RemCallPhase.SPEAKING || phase == RemCallPhase.THINKING) {
                        TextPrimary
                    } else {
                        TextMuted
                    },
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tombol Tap untuk Menyela (Barge-in) saat Rem berpikir atau berbicara
            Box(
                modifier = Modifier.height(42.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = canBargeIn,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, AccentBlue.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable(role = Role.Button, onClick = onBargeIn)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PanTool,
                            contentDescription = "Sela Bicara Rem",
                            tint = AccentBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tap untuk menyela",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Bilah Kontrol Bawah ala WhatsApp Call
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(SecondarySurface.copy(alpha = 0.94f))
                    .border(1.dp, BorderLight, RoundedCornerShape(28.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (routeIcon, routeLabel, routeActive) = when (uiState.callAudioRoute) {
                    CallAudioRoute.BLUETOOTH -> Triple(Icons.Outlined.BluetoothAudio, "TWS / BT", true)
                    CallAudioRoute.WIRED_HEADSET -> Triple(Icons.Outlined.Headset, "Headset", true)
                    CallAudioRoute.SPEAKER -> Triple(Icons.AutoMirrored.Outlined.VolumeUp, "Speaker", true)
                    CallAudioRoute.EARPIECE -> Triple(Icons.Outlined.PhoneInTalk, "Earpiece", false)
                }
                CallControlCircleButton(
                    icon = routeIcon,
                    label = routeLabel,
                    active = routeActive,
                    activeColor = AccentBlue,
                    onClick = onToggleSpeaker
                )

                CallControlCircleButton(
                    icon = if (uiState.isCallMicMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                    label = if (uiState.isCallMicMuted) "Dibisukan" else "Mikrofon",
                    active = uiState.isCallMicMuted,
                    activeColor = SemanticDanger,
                    onClick = onToggleMicMute
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .shadow(10.dp, CircleShape, ambientColor = SemanticDanger, spotColor = SemanticDanger)
                            .clip(CircleShape)
                            .background(SemanticDanger)
                            .clickable(role = Role.Button, onClick = onEndCall),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = "Akhiri Panggilan",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = "Akhiri",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun CallControlCircleButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(if (active) activeColor.copy(alpha = 0.20f) else ElevatedSurface)
                .border(
                    width = 1.dp,
                    color = if (active) activeColor.copy(alpha = 0.60f) else BorderLight,
                    shape = CircleShape
                )
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else TextPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            fontFamily = UiSans,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) activeColor else TextMuted
        )
    }
}

private fun buildCallSpeechIntent(context: Context): Intent {
    return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }
}
