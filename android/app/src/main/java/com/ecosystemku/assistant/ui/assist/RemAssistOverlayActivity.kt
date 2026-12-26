package com.ecosystemku.assistant.ui.assist

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.assist.AssistCallLaunchPolicy
import com.ecosystemku.assistant.data.local.ChatAttachmentStorage
import com.ecosystemku.assistant.data.local.ChatAttachmentsCodec
import com.ecosystemku.assistant.data.local.ChatChoicesCodec
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.network.ReasoningEffortPreset
import com.ecosystemku.assistant.device.AndroidDeviceBridge
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.ui.asisten.RemVoiceInputDialog
import com.ecosystemku.assistant.ui.components.MentionCommandSuggestionsPopup
import com.ecosystemku.assistant.ui.components.ReasoningEffortMenuSection
import com.ecosystemku.assistant.ui.components.RemFormattedText
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.EcosystemKuTheme
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import java.io.File

/**
 * Overlay Asisten Digital ringkas ("Tanya Rem") yang muncul di atas aplikasi lain
 * saat user menekan tahan tombol Home / gesture asisten atau Quick Settings Tile.
 */
class RemAssistOverlayActivity : FragmentActivity() {

    private val viewModel: AssistOverlayViewModel by viewModels()
    private var isDirectCallRedirect = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (maybeRedirectToDirectCall(intent)) {
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val inputText by viewModel.inputText.collectAsStateWithLifecycle()
            val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
            val thinkingStatus by viewModel.thinkingStatus.collectAsStateWithLifecycle()

            val devicePermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (!granted) {
                    viewModel.showBannerMessage("Izin perangkat belum diberikan")
                }
            }

            LaunchedEffect(viewModel) {
                viewModel.deviceEvents.collect { event ->
                    when (event) {
                        is DeviceActionEvent.RequestPermission -> {
                            devicePermLauncher.launch(event.permission)
                        }
                        is DeviceActionEvent.PlayLocalMusic -> {
                            viewModel.playLocalMusicByQuery(event.query)
                        }
                        is DeviceActionEvent.PlayAmbient -> {
                            viewModel.executeAmbientCommand(event.query, event.durationMinutes)
                        }
                        DeviceActionEvent.StopAmbient -> {
                            viewModel.stopAmbientPlayback()
                        }
                        is DeviceActionEvent.SetStageCostume,
                        is DeviceActionEvent.SetStageParticle,
                        is DeviceActionEvent.SetStageHidden -> {
                            viewModel.showBannerMessage("Kontrol panggung hanya tersedia di layar utama Asisten Rem.")
                        }
                        is DeviceActionEvent.ControlMedia -> {
                            viewModel.handleMediaControlCommand(event.command)
                        }
                        is DeviceActionEvent.EndCall -> Unit
                        else -> {
                            val err = AndroidDeviceBridge.executeAction(this@RemAssistOverlayActivity, event)
                            if (!err.isNullOrBlank()) {
                                viewModel.showBannerMessage(err)
                            } else if (AndroidDeviceBridge.isExternalLaunchEvent(event)) {
                                finish()
                            }
                        }
                    }
                }
            }

            LaunchedEffect(uiState.pendingOpenApp) {
                val targetApp = uiState.pendingOpenApp ?: return@LaunchedEffect
                viewModel.consumeOpenApp()
                val launchAction = when (targetApp) {
                    "kronik" -> DailyOsNotificationHelper.ACTION_OPEN_KRONIK
                    "linkku" -> DailyOsNotificationHelper.ACTION_OPEN_LINKKU
                    "cuci_money", "cucimoney" -> DailyOsNotificationHelper.ACTION_OPEN_CUCIMONEY
                    "ideku" -> DailyOsNotificationHelper.ACTION_OPEN_IDEKU
                    "daily_os", "dailyos" -> DailyOsNotificationHelper.ACTION_OPEN_DAILYOS
                    "kontenku" -> DailyOsNotificationHelper.ACTION_OPEN_KONTENKU
                    else -> DailyOsNotificationHelper.ACTION_OPEN_ASISTEN
                }
                launchMainActivity(launchAction)
            }

            EcosystemKuTheme(themeMode = uiState.themeMode) {
                AssistOverlaySheet(
                    uiState = uiState,
                    inputText = inputText,
                    streamingText = streamingText,
                    thinkingStatus = thinkingStatus,
                    requestDocumentPickerForListening = uiState.requestDocumentPickerForListening,
                    onConsumeListeningPickerRequest = viewModel::consumeListeningDocumentPickerRequest,
                    onCancelPendingListeningUpload = viewModel::cancelPendingListeningUpload,
                    onInputChanged = viewModel::onInputChanged,
                    onToggleVoiceAutoSend = viewModel::toggleVoiceAutoSend,
                    onSetReasoningEffortPreset = viewModel::setReasoningEffortPreset,
                    onAddImageUris = viewModel::addPendingImageUris,
                    onAddDocumentUris = viewModel::addPendingDocumentUris,
                    onRemovePendingAttachment = viewModel::removePendingAttachment,
                    onSend = viewModel::sendMessage,
                    onCancelGeneration = viewModel::cancelGeneration,
                    onSelectChoices = viewModel::selectMessageChoices,
                    onToggleRecentPreview = viewModel::toggleRecentPreview,
                    onStartNewSession = viewModel::startNewSession,
                    onCollapseCard = viewModel::collapseResponseCard,
                    onOpenFullRem = { launchMainActivity(DailyOsNotificationHelper.ACTION_OPEN_ASISTEN) },
                    onStartCall = { launchMainActivity(DailyOsNotificationHelper.ACTION_START_CALL) },
                    onStopAudio = viewModel::stopAudio,
                    onBannerMessage = viewModel::showBannerMessage,
                    onDismiss = {
                        viewModel.stopAudioAndStream()
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (maybeRedirectToDirectCall(intent)) {
            return
        }
        viewModel.resetOverlayTurnForFreshInvoke()
        viewModel.reloadPrefs()
    }

    override fun onResume() {
        super.onResume()
        if (!isDirectCallRedirect) {
            viewModel.reloadPrefs()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isDirectCallRedirect) {
            viewModel.stopAudioAndStream()
        }
    }

    override fun onDestroy() {
        if (!isDirectCallRedirect) {
            viewModel.stopAudioAndStream()
        }
        super.onDestroy()
    }

    private fun maybeRedirectToDirectCall(launchIntent: Intent?): Boolean {
        if (!AssistCallLaunchPolicy.shouldLaunchDirectCallForIntent(this, launchIntent?.action)) {
            isDirectCallRedirect = false
            return false
        }
        isDirectCallRedirect = true
        startActivity(AssistCallLaunchPolicy.createAssistTargetIntent(this, launchDirectCall = true))
        finish()
        return true
    }

    private fun launchMainActivity(action: String) {
        viewModel.stopAudioAndStream()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION, action)
        }
        startActivity(intent)
        finish()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistOverlaySheet(
    uiState: AssistOverlayUiState,
    inputText: String,
    streamingText: String,
    thinkingStatus: String,
    requestDocumentPickerForListening: Boolean = false,
    onConsumeListeningPickerRequest: () -> Unit = {},
    onCancelPendingListeningUpload: () -> Unit = {},
    onInputChanged: (String) -> Unit,
    onToggleVoiceAutoSend: (Boolean) -> Unit,
    onSetReasoningEffortPreset: (ReasoningEffortPreset) -> Unit,
    onAddImageUris: (List<Uri>) -> Unit,
    onAddDocumentUris: (List<Uri>) -> Unit,
    onRemovePendingAttachment: (String) -> Unit,
    onSend: () -> Unit,
    onCancelGeneration: () -> Unit,
    onSelectChoices: (Long, List<String>) -> Unit,
    onToggleRecentPreview: () -> Unit,
    onStartNewSession: () -> Unit,
    onCollapseCard: () -> Unit,
    onOpenFullRem: () -> Unit,
    onStartCall: () -> Unit,
    onStopAudio: () -> Unit,
    onBannerMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showPlusMenu by remember { mutableStateOf(false) }
    var showReasoningChoices by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf("voice") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(ChatAttachmentStorage.MAX_ATTACHMENTS_PER_MESSAGE)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddImageUris(uris)
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddDocumentUris(uris)
        } else {
            onCancelPendingListeningUpload()
        }
    }

    LaunchedEffect(requestDocumentPickerForListening) {
        if (requestDocumentPickerForListening) {
            onConsumeListeningPickerRequest()
            runCatching {
                documentLauncher.launch(ChatAttachmentStorage.SUPPORTED_DOCUMENT_MIME_TYPES)
            }.onFailure {
                onCancelPendingListeningUpload()
                onBannerMessage("Pemilih dokumen tidak dapat dibuka di perangkat ini")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        val capturedFile = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && capturedUri != null) {
            onAddImageUris(listOf(capturedUri))
        } else {
            runCatching { capturedFile?.delete() }
        }
    }

    fun appendSpokenText(spoken: String) {
        val clean = spoken.trim()
        if (clean.isNotEmpty()) {
            val combined = if (inputText.isBlank()) clean else "${inputText.trim()} $clean"
            onInputChanged(combined)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            appendSpokenText(matches?.firstOrNull().orEmpty())
        }
    }

    fun launchSystemSpeechFallback() {
        runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Bicara dengan Rem...")
            }
            speechLauncher.launch(intent)
        }.onFailure {
            onBannerMessage("Pengenalan suara tidak tersedia di perangkat ini")
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingMicAction == "call") {
                onStartCall()
            } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
                showVoiceDialog = true
            } else {
                launchSystemSpeechFallback()
            }
        } else {
            onBannerMessage("Izin mikrofon diperlukan agar Rem bisa mendengar ${uiState.profileName}")
        }
    }

    if (showVoiceDialog) {
        RemVoiceInputDialog(
            profileName = uiState.profileName,
            autoSendEnabled = uiState.voiceAutoSendEnabled,
            onToggleAutoSend = onToggleVoiceAutoSend,
            onDismiss = { showVoiceDialog = false },
            onResult = { spoken ->
                showVoiceDialog = false
                appendSpokenText(spoken)
            },
            onAutoSendResult = { spoken ->
                showVoiceDialog = false
                appendSpokenText(spoken)
                if (!uiState.isThinking) {
                    onSend()
                }
            },
            onFallbackSystemVoice = {
                showVoiceDialog = false
                launchSystemSpeechFallback()
            }
        )
    }

    val displayedMessages = remember(uiState.sessionMessages, uiState.overlayStartUserMsgId, uiState.showRecentPreview) {
        when {
            uiState.overlayStartUserMsgId != null -> {
                val idx = uiState.sessionMessages.indexOfFirst { it.id == uiState.overlayStartUserMsgId }
                if (idx >= 0) uiState.sessionMessages.drop(idx) else uiState.sessionMessages.takeLast(2)
            }
            uiState.showRecentPreview -> uiState.sessionMessages.takeLast(2)
            else -> emptyList()
        }
    }

    val showCard = displayedMessages.isNotEmpty() ||
        uiState.isThinking ||
        streamingText.isNotEmpty() ||
        uiState.errorMessage != null ||
        uiState.bannerMessage != null

    val scrollState = rememberScrollState()
    LaunchedEffect(displayedMessages.size, streamingText, uiState.isThinking) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.24f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = showCard,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(),
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 3 })
            ) {
                Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp)),
                        shape = RoundedCornerShape(24.dp),
                        color = SecondarySurface,
                        shadowElevation = 12.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.rem_chat_avatar),
                                        contentDescription = "Rem",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, BorderLight, CircleShape)
                                    )
                                    Column {
                                        Text(
                                            text = "Rem",
                                            fontFamily = UiSans,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary
                                        )
                                        val sub = when {
                                            uiState.isSpeaking -> "Berbicara..."
                                            uiState.isThinking -> thinkingStatus.ifBlank { "Menyusun jawaban..." }
                                            uiState.showRecentPreview && uiState.overlayStartUserMsgId == null -> "Obrolan terbaru"
                                            else -> "Siap membantu"
                                        }
                                        Text(
                                            text = sub,
                                            fontFamily = UiSans,
                                            fontSize = 11.sp,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onCollapseCard,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Tutup kartu",
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            uiState.errorMessage?.let { err ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 120.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SemanticDanger.copy(alpha = 0.14f))
                                        .border(1.dp, SemanticDanger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = err,
                                        fontFamily = UiSans,
                                        fontSize = 12.sp,
                                        color = SemanticDanger
                                    )
                                }
                            }

                            uiState.bannerMessage?.let { banner ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SemanticWarning.copy(alpha = 0.14f))
                                        .border(1.dp, SemanticWarning.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = banner,
                                        fontFamily = UiSans,
                                        fontSize = 12.sp,
                                        color = TextPrimary
                                    )
                                }
                            }

                            if (displayedMessages.isNotEmpty() || streamingText.isNotEmpty() || uiState.isThinking) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .verticalScroll(scrollState),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    displayedMessages.forEach { msg ->
                                        OverlayMessageItem(
                                            msg = msg,
                                            isThinking = uiState.isThinking,
                                            onSelectChoices = { picked -> onSelectChoices(msg.id, picked) }
                                        )
                                    }
                                    if (streamingText.isNotEmpty()) {
                                        RemFormattedText(
                                            text = streamingText,
                                            fontFamily = UiSans,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp,
                                            color = TextPrimary,
                                            selectable = false
                                        )
                                    } else if (uiState.isThinking) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = AccentBlue
                                            )
                                            Text(
                                                text = thinkingStatus.ifBlank { "Rem sedang berpikir..." },
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

            // Quick Action Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlayQuickChip(
                    icon = Icons.Rounded.History,
                    label = "Terbaru",
                    highlighted = uiState.showRecentPreview && uiState.overlayStartUserMsgId == null,
                    onClick = onToggleRecentPreview
                )
                OverlayQuickChip(
                    icon = Icons.Rounded.AddComment,
                    label = "Obrolan Baru",
                    highlighted = false,
                    onClick = onStartNewSession
                )
                Spacer(modifier = Modifier.weight(1f))
                OverlayQuickChip(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = "Buka Rem",
                    highlighted = false,
                    onClick = onOpenFullRem
                )
            }

            MentionCommandSuggestionsPopup(
                inputText = inputText,
                isThinking = uiState.isThinking,
                onApplyMention = onInputChanged,
                modifier = Modifier.weight(1f, fill = false)
            )

            // Pending attachment pills
            if (uiState.pendingAttachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    uiState.pendingAttachments.forEachIndexed { idx, filename ->
                        val isDoc = ChatAttachmentStorage.isDocumentAttachment(filename)
                        val pillLabel = if (isDoc) {
                            ChatAttachmentStorage.displayNameForAttachment(filename)
                        } else {
                            "Gambar ${idx + 1}"
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SecondarySurface,
                            modifier = Modifier.border(1.dp, BorderLight, RoundedCornerShape(50))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isDoc) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = AccentBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = pillLabel,
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus lampiran",
                                    tint = TextMuted,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onRemovePendingAttachment(filename) }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom "Tanya Rem..." Capsule
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp, max = 148.dp)
                    .border(1.dp, BorderLight, RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                color = SecondarySurface,
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box {
                        IconButton(
                            onClick = {
                                showReasoningChoices = false
                                showPlusMenu = true
                            },
                            enabled = !uiState.isThinking,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Tambah lampiran, obrolan baru, atau atur penalaran",
                                tint = if (uiState.isThinking) TextSubtle else TextMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showPlusMenu,
                            onDismissRequest = {
                                showPlusMenu = false
                                showReasoningChoices = false
                            }
                        ) {
                            if (!showReasoningChoices) {
                                DropdownMenuItem(
                                    text = { Text("Galeri Foto", fontFamily = UiSans) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                                    },
                                    onClick = {
                                        showPlusMenu = false
                                        showReasoningChoices = false
                                        runCatching {
                                            galleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }.onFailure {
                                            onBannerMessage("Galeri tidak dapat dibuka di perangkat ini")
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Ambil Foto", fontFamily = UiSans) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                    },
                                    onClick = {
                                        showPlusMenu = false
                                        showReasoningChoices = false
                                        runCatching {
                                            val (uri, file) = ChatAttachmentStorage.createCameraTempUri(context)
                                            pendingCameraUri = uri
                                            pendingCameraFile = file
                                            cameraLauncher.launch(uri)
                                        }.onFailure {
                                            pendingCameraUri = null
                                            runCatching { pendingCameraFile?.delete() }
                                            pendingCameraFile = null
                                            onBannerMessage("Kamera tidak dapat dibuka di perangkat ini")
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Dokumen (.pdf / .md / .txt / .json)", fontFamily = UiSans) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Description, contentDescription = null)
                                    },
                                    onClick = {
                                        showPlusMenu = false
                                        showReasoningChoices = false
                                        runCatching {
                                            documentLauncher.launch(ChatAttachmentStorage.SUPPORTED_DOCUMENT_MIME_TYPES)
                                        }.onFailure {
                                            onBannerMessage("Pemilih dokumen tidak dapat dibuka di perangkat ini")
                                        }
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Obrolan Baru", fontFamily = UiSans) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.AddComment, contentDescription = null)
                                },
                                onClick = {
                                    showPlusMenu = false
                                    showReasoningChoices = false
                                    onStartNewSession()
                                }
                            )
                            ReasoningEffortMenuSection(
                                selected = uiState.reasoningEffortPreset,
                                expanded = showReasoningChoices,
                                onToggleExpanded = { showReasoningChoices = !showReasoningChoices },
                                onSelect = { preset ->
                                    onSetReasoningEffortPreset(preset)
                                    showReasoningChoices = false
                                    showPlusMenu = false
                                }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp, max = 116.dp)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "Tanya Rem...",
                                fontFamily = UiSans,
                                fontSize = 15.sp,
                                color = TextSubtle
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = onInputChanged,
                            singleLine = false,
                            textStyle = TextStyle(
                                fontFamily = UiSans,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                color = TextPrimary
                            ),
                            cursorBrush = SolidColor(AccentBlue),
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (!uiState.isThinking && (inputText.isNotBlank() || uiState.pendingAttachments.isNotEmpty())) {
                                        onSend()
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    IconButton(
                        onClick = {
                            onStopAudio()
                            pendingMicAction = "voice"
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                if (SpeechRecognizer.isRecognitionAvailable(context)) {
                                    showVoiceDialog = true
                                } else {
                                    launchSystemSpeechFallback()
                                }
                            } else {
                                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Input suara",
                            tint = TextMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            onStopAudio()
                            pendingMicAction = "call"
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                onStartCall()
                            } else {
                                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Mode panggilan",
                            tint = AccentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (uiState.isThinking) {
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp, bottom = 1.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(SemanticDanger.copy(alpha = 0.16f))
                                .border(1.dp, SemanticDanger.copy(alpha = 0.45f), CircleShape)
                                .clickable(onClick = onCancelGeneration),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Hentikan",
                                tint = SemanticDanger,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (inputText.isNotBlank() || uiState.pendingAttachments.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp, bottom = 1.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AccentBlue)
                                .clickable(onClick = onSend),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Kirim",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverlayMessageItem(
    msg: ChatMessageEntity,
    isThinking: Boolean,
    onSelectChoices: (List<String>) -> Unit
) {
    val attachments = remember(msg.attachmentsJson) { ChatAttachmentsCodec.decode(msg.attachmentsJson) }
    val choices = remember(msg.choicesJson) { ChatChoicesCodec.decode(msg.choicesJson) }

    if (msg.role == "user") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AccentBlue.copy(alpha = 0.14f))
                    .border(1.dp, AccentBlue.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (attachments.isNotEmpty()) {
                    val imgCount = attachments.count { ChatAttachmentStorage.isImageAttachment(it) }
                    val docNames = attachments
                        .filter { ChatAttachmentStorage.isDocumentAttachment(it) }
                        .map { ChatAttachmentStorage.displayNameForAttachment(it) }
                    val summaryLabel = buildList {
                        if (imgCount > 0) add("$imgCount gambar")
                        if (docNames.isNotEmpty()) add(docNames.joinToString(", "))
                    }.joinToString(" · ")
                    Text(
                        text = summaryLabel,
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccentBlue,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (msg.content.isNotBlank()) {
                    Text(
                        text = msg.content,
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = TextPrimary
                    )
                }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RemFormattedText(
                text = msg.content,
                fontFamily = UiSans,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = TextPrimary
            )
            if (choices != null && choices.selected.isEmpty() && !isThinking) {
                if (choices.mode == "multi") {
                    val selectedList = remember(msg.id) { mutableStateListOf<String>() }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            choices.items.forEach { item ->
                                val picked = item in selectedList
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (picked) AccentBlue.copy(alpha = 0.18f) else ElevatedSurface,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .border(
                                            1.dp,
                                            if (picked) AccentBlue else BorderLight,
                                            RoundedCornerShape(50)
                                        )
                                        .clickable {
                                            if (picked) selectedList.remove(item) else selectedList.add(item)
                                        }
                                ) {
                                    Text(
                                        text = item,
                                        fontFamily = UiSans,
                                        fontSize = 12.sp,
                                        color = if (picked) AccentBlue else TextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        if (selectedList.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = AccentBlue,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onSelectChoices(selectedList.toList()) }
                            ) {
                                Text(
                                    text = "Kirim Pilihan (${selectedList.size})",
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        choices.items.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ElevatedSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .border(1.dp, BorderLight, RoundedCornerShape(50))
                                    .clickable { onSelectChoices(listOf(item)) }
                            ) {
                                Text(
                                    text = item,
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayQuickChip(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlighted) AccentBlue.copy(alpha = 0.2f) else SecondarySurface,
        shadowElevation = 4.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(
                1.dp,
                if (highlighted) AccentBlue else BorderLight,
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) AccentBlue else TextPrimary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                fontFamily = UiSans,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) AccentBlue else TextPrimary
            )
        }
    }
}
