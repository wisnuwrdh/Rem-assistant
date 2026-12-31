package com.ecosystemku.assistant.ui.asisten

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.GraphicEq
import com.ecosystemku.assistant.data.audio.AmbientMixPreset
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.data.audio.ListeningPlayerState
import com.ecosystemku.assistant.data.audio.LocalMusicTrack
import com.ecosystemku.assistant.data.local.ChatAttachmentStorage
import com.ecosystemku.assistant.data.local.ChatAttachmentsCodec
import com.ecosystemku.assistant.data.local.ChatChoicesCodec
import com.ecosystemku.assistant.data.local.ChatChoicesData
import com.ecosystemku.assistant.data.local.ChatContextTraceCodec
import com.ecosystemku.assistant.data.local.ChatContextTraceData
import com.ecosystemku.assistant.data.local.ChatActionReceiptItem
import com.ecosystemku.assistant.data.local.ChatContextTraceItem
import com.ecosystemku.assistant.data.local.ChatDocumentProcessor
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import com.ecosystemku.assistant.data.local.LlmProfileSlot
import com.ecosystemku.assistant.data.local.PreparedDocument
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.network.ReasoningEffortPreset
import com.ecosystemku.assistant.data.skills.SkillUiItem
import com.ecosystemku.assistant.live2d.WebViewLive2DStageController
import com.ecosystemku.assistant.ui.components.LocalRemToast
import com.ecosystemku.assistant.ui.components.MentionCommandSuggestionsPopup
import com.ecosystemku.assistant.ui.components.reasoningPresetSubtitle
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.components.ChatActionReceiptsCard
import com.ecosystemku.assistant.ui.components.RemFormattedText
import com.ecosystemku.assistant.ui.components.RemInputDialog
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.StatusOnline
import com.ecosystemku.assistant.ui.theme.StatusSpeaking
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import com.ecosystemku.assistant.ui.theme.isEcosystemLightTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AsistenScreen(
    uiState: AsistenUiState,
    stageController: WebViewLive2DStageController,
    inputTextFlow: StateFlow<String> = MutableStateFlow(""),
    streamingTextFlow: StateFlow<String> = MutableStateFlow(""),
    thinkingStatusFlow: StateFlow<String> = MutableStateFlow(""),
    idleBubbleTextFlow: StateFlow<String?> = MutableStateFlow(null),
    onInputChanged: (String) -> Unit,
    onSend: () -> Unit,
    onAddImageUris: (List<Uri>) -> Unit = {},
    onAddDocumentUris: (List<Uri>) -> Unit = {},
    onRemovePendingAttachment: (String) -> Unit = {},
    onCancelGeneration: () -> Unit = {},
    onStageDragDelta: (Float) -> Unit,
    onToggleStageHidden: () -> Unit = {},
    onDismissError: () -> Unit,
    onDismissLastError: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onDismissKronikBanner: () -> Unit = {},
    onRetryModel: () -> Unit = {},
    onToggleMute: () -> Unit = {},
    onToggleVoiceClipMute: () -> Unit = {},
    onToggleVoiceAutoSend: (Boolean) -> Unit = {},
    onClearChat: () -> Unit = {},
    onSelectChoices: (Long, List<String>) -> Unit = { _, _ -> },
    onNewChatSession: () -> Unit = {},
    onStartTemporaryChat: () -> Unit = {},
    onExitTemporaryChat: () -> Unit = {},
    onSwitchChatSession: (Long) -> Unit = {},
    onRenameChatSession: (Long, String) -> Unit = { _, _ -> },
    onDeleteChatSession: (Long) -> Unit = {},
    onDeleteMessage: (Long) -> Unit = {},
    onRegenerateMessage: (Long) -> Unit = {},
    onStartCall: () -> Unit = {},
    onDetachActiveSkill: (String) -> Unit = {},
    onTogglePinSkill: (String) -> Unit = {},
    onSetReasoningEffortPreset: (ReasoningEffortPreset) -> Unit = {},
    onSelectLlmProfile: (LlmProfileSlot) -> Unit = {},
    onOpenModule: (String) -> Unit = {},
    onUndoActionReceipt: (Long, ChatActionReceiptItem) -> Unit = { _, _ -> },
    listeningState: ListeningPlayerState = ListeningPlayerState(),
    onOpenListeningPlayer: () -> Unit = {},
    onToggleListeningPlayPause: () -> Unit = {},
    onNextListeningTrack: () -> Unit = {},
    onHideListeningMiniBar: () -> Unit = {},
    onShowListeningMiniBar: () -> Unit = {},
    onStopListeningPlayer: () -> Unit = {},
    onListenDocument: (String) -> Unit = {},
    onConsumeListeningPickerRequest: () -> Unit = {},
    onCancelPendingListeningUpload: () -> Unit = {},
    onDismissMusicLibrary: () -> Unit = {},
    onPickMusicFolder: (Uri) -> Unit = {},
    onRefreshMusicLibrary: () -> Unit = {},
    onUnlinkMusicFolder: () -> Unit = {},
    onPlayMusicTrack: (List<LocalMusicTrack>, Int, Boolean) -> Unit = { _, _, _ -> },
    onPlayMusicUris: (List<Uri>) -> Unit = {},
    onToggleAmbientPlaying: () -> Unit = {},
    onSetAmbientChannelVolume: (String, Float) -> Unit = { _, _ -> },
    onApplyAmbientPreset: (AmbientMixPreset) -> Unit = {},
    onSaveCustomAmbientMix: (String) -> Unit = {},
    onDeleteCustomAmbientMix: (String) -> Unit = {},
    onSetAmbientTimerMinutes: (Int) -> Unit = {},
    onResetAmbientVolumes: () -> Unit = {},
    onImportCustomAmbientMusic: (Uri) -> Unit = {},
    onClearCustomAmbientMusic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lightTheme = isEcosystemLightTheme
    LaunchedEffect(lightTheme) {
        stageController.setTheme(lightTheme)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(DominantBg)
            .imePadding()
    ) {
        val focusManager = LocalFocusManager.current
        LaunchedEffect(uiState.isChatOpen) {
            if (!uiState.isChatOpen) {
                focusManager.clearFocus()
            }
        }

        val totalHeightPx = with(LocalDensity.current) { maxHeight.toPx().coerceAtLeast(1f) }
        val targetStageWeight = when {
            uiState.isStageHidden -> 0f
            uiState.isChatOpen -> uiState.stageFraction
            else -> 1f
        }
        val animatedStageWeight by animateFloatAsState(
            targetValue = targetStageWeight,
            animationSpec = tween(durationMillis = 280),
            label = "stageWeightAnim"
        )
        val stageWeight = animatedStageWeight.coerceIn(0f, 1f)
        val sheetWeight = (1f - stageWeight).coerceIn(0f, 1f)

        Column(modifier = Modifier.fillMaxSize()) {

            // ══════════════════════════════════════════════════════════════
            // BAGIAN ATAS (~56-58%): Panggung Live2D + Aura Biru + Editorial
            // Tetap terpasang (0.dp saat hidden) agar WebView tidak reload.
            // ══════════════════════════════════════════════════════════════
            val isStageCollapsed = stageWeight <= 0.005f
            val stageBoxModifier = if (!isStageCollapsed) {
                Modifier
                    .fillMaxWidth()
                    .weight(stageWeight)
                    .clipToBounds()
                    .background(DominantBg)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(0.dp)
                    .clipToBounds()
            }
            Box(modifier = stageBoxModifier) {
                // Aura cahaya radial biru neon fallback sebelum WebView siap
                if (!uiState.isStageHidden && !uiState.isModelReady) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    AccentBlue.copy(alpha = 0.26f),
                                    AccentBlue.copy(alpha = 0.09f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.55f),
                                radius = size.maxDimension * 0.55f
                            )
                        )
                    }
                }

                // Kanvas Live2D Offline (tetap terpasang saat hidden / Mode Telepon tanpa reload ulang)
                key(uiState.stageGeneration) {
                    AndroidView(
                        factory = { ctx ->
                            stageController.createWebView(ctx).apply {
                                visibility = if (isStageCollapsed) View.INVISIBLE else View.VISIBLE
                            }
                        },
                        update = { wv ->
                            val targetVisibility = if (isStageCollapsed) View.INVISIBLE else View.VISIBLE
                            if (wv.visibility != targetVisibility) {
                                wv.visibility = targetVisibility
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (!uiState.isStageHidden && stageWeight > 0.12f) {
                    // Loading indikator sebelum model siap
                    if (!uiState.isCallModeActive && !uiState.isModelReady && uiState.modelError == null) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = AccentBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Model gagal dimuat / konteks WebGL hilang → tampilkan alasan + tombol muat ulang
                    if (!uiState.isCallModeActive && uiState.modelError != null) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Rem gagal ditampilkan",
                                fontFamily = UiSans,
                                fontSize = 14.sp,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiState.modelError,
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                            TextButton(onClick = onRetryModel) {
                                Text(text = "Muat Ulang", color = AccentBlue)
                            }
                        }
                    }

                    // Idle / Touch Thought Bubble (terisolasi StateFlow-nya sendiri)
                    IdleThoughtBubble(
                        idleBubbleTextFlow = idleBubbleTextFlow,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 20.dp, bottom = 32.dp)
                    )

                    // Floating Status Tag ("Rem · idle / berbicara… / status aktif")
                    StageStatusPill(
                        isSpeaking = uiState.isSpeaking,
                        isThinking = uiState.isThinking,
                        currentExpression = uiState.currentExpression,
                        thinkingStatusFlow = thinkingStatusFlow,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 20.dp, bottom = 28.dp)
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // BAGIAN BAWAH (~42-44%, atau penuh saat hidden): Draggable Chat Sheet
            // ══════════════════════════════════════════════════════════════
            if (sheetWeight > 0.01f) {
                val sheetSizeModifier = if (stageWeight <= 0.005f) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .statusBarsPadding()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .weight(sheetWeight)
                }
                val sheetShape = if (uiState.isStageHidden && stageWeight <= 0.005f) {
                    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                } else {
                    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                }
                val sheetTopColor = if (lightTheme) {
                    SecondarySurface.copy(alpha = 0.98f)
                } else {
                    Color(0xFF201F1D).copy(alpha = 0.94f)
                }
                Column(
                    modifier = sheetSizeModifier
                        .clip(sheetShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    sheetTopColor,
                                    SecondarySurface
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = BorderLight,
                            shape = sheetShape
                        )
                ) {
                var showSkillPicker by remember { mutableStateOf(false) }
                val activeSession = uiState.chatSessions.firstOrNull { it.id == uiState.currentSessionId }
                val activeSkillIds = remember(
                    uiState.isTemporaryChat,
                    uiState.temporaryActiveSkillIds,
                    activeSession?.activeSkillIdsJson
                ) {
                    if (uiState.isTemporaryChat) {
                        uiState.temporaryActiveSkillIds
                    } else {
                        SkillJsonListCodec.decode(activeSession?.activeSkillIdsJson)
                    }
                }
                val pinnedSkillIds = if (uiState.isTemporaryChat) {
                    uiState.temporaryPinnedSkillIds
                } else {
                    uiState.pinnedSkillIds
                }
                val selectableSkills = remember(uiState.skills) {
                    uiState.skills.filter { it.enabled && !it.isExclusive }
                }
                val hasSelectableSkills = selectableSkills.isNotEmpty()

                // Drag Handle + Header Mini Sheet Chat
                val headerDragModifier = if (!uiState.isStageHidden) {
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(totalHeightPx) {
                            detectVerticalDragGestures { _, dragAmount ->
                                onStageDragDelta(dragAmount / totalHeightPx)
                            }
                        }
                } else {
                    Modifier.fillMaxWidth()
                }
                Column(
                    modifier = headerDragModifier,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!uiState.isStageHidden) {
                        Box(
                            modifier = Modifier
                                .padding(top = 10.dp, bottom = 8.dp)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(TextSubtle.copy(alpha = 0.7f))
                        )
                    } else {
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    var menuExpanded by remember { mutableStateOf(false) }
                    var showSessionsDialog by remember { mutableStateOf(false) }
                    var confirmClearChat by remember { mutableStateOf(false) }
                    var showAmbientSheet by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.isTemporaryChat) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(AccentBlue.copy(alpha = 0.14f))
                                    .border(1.dp, AccentBlue.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                    .clickable { onExitTemporaryChat() }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Obrolan Temporary",
                                    tint = AccentBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Temporary",
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Keluar Temporary",
                                    tint = TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(ElevatedSurface.copy(alpha = 0.7f))
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(999.dp))
                                    .clickable { showSessionsDialog = true }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = "Log Obrolan",
                                    tint = AccentBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = activeSession?.title ?: "Obrolan Baru",
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .widthIn(max = 180.dp)
                                )
                                if (uiState.chatSessions.size > 1) {
                                    Text(
                                        text = "${uiState.chatSessions.size}",
                                        fontFamily = UiSans,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AccentBlue,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (listeningState.isActive && uiState.isListeningMiniBarHidden && !uiState.showListeningPlayer) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(AccentBlue.copy(alpha = 0.14f))
                                        .clickable(
                                            role = Role.Button,
                                            onClickLabel = "Tampilkan Bar Musik",
                                            onClick = onShowListeningMiniBar
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MusicNote,
                                        contentDescription = "Tampilkan Bar Musik",
                                        tint = AccentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.ambientState.isPlaying) AccentBlue.copy(alpha = 0.14f)
                                        else Color.Transparent
                                    )
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "Suara Alam",
                                        onClick = { showAmbientSheet = true }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GraphicEq,
                                    contentDescription = "Suara Alam",
                                    tint = if (uiState.ambientState.isPlaying) AccentBlue else TextMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        enabled = !uiState.isThinking,
                                        role = Role.Button,
                                        onClickLabel = "Obrolan Baru",
                                        onClick = onNewChatSession
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddComment,
                                    contentDescription = "Obrolan Baru",
                                    tint = if (uiState.isThinking) TextSubtle else AccentBlue,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            role = Role.Button,
                                            onClickLabel = "Opsi Obrolan",
                                            onClick = { menuExpanded = true }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreHoriz,
                                        contentDescription = "Opsi Obrolan",
                                        tint = TextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = ElevatedSurface,
                                    tonalElevation = 0.dp,
                                    shadowElevation = 10.dp,
                                    border = BorderStroke(1.dp, BorderLight)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Obrolan Baru",
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                tint = AccentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        enabled = !uiState.isThinking,
                                        onClick = {
                                            menuExpanded = false
                                            onNewChatSession()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (uiState.isTemporaryChat) {
                                                    "Keluar Obrolan Temporary"
                                                } else {
                                                    "Obrolan Temporary (Read-Only)"
                                                },
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (uiState.isTemporaryChat) {
                                                    Icons.Outlined.Close
                                                } else {
                                                    Icons.Outlined.Lock
                                                },
                                                contentDescription = null,
                                                tint = AccentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        enabled = !uiState.isThinking || uiState.isTemporaryChat,
                                        onClick = {
                                            menuExpanded = false
                                            if (uiState.isTemporaryChat) {
                                                onExitTemporaryChat()
                                            } else {
                                                onStartTemporaryChat()
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (uiState.isStageHidden) {
                                                    "Tampilkan Panggung Rem"
                                                } else {
                                                    "Sembunyikan Rem (Chat Aja)"
                                                },
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (uiState.isStageHidden) {
                                                    Icons.Outlined.Visibility
                                                } else {
                                                    Icons.Outlined.VisibilityOff
                                                },
                                                contentDescription = null,
                                                tint = AccentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onToggleStageHidden()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Log Obrolan (${uiState.chatSessions.size})",
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.History,
                                                contentDescription = null,
                                                tint = AccentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            showSessionsDialog = true
                                        }
                                    )
                                    HorizontalDivider(color = BorderSubtle)
                                    if (uiState.aiConfig.isAltLlmConfigured) {
                                        val isAltActive = uiState.aiConfig.activeChatProfile == LlmProfileSlot.ALT
                                        val targetSlot = if (isAltActive) LlmProfileSlot.PRIMARY else LlmProfileSlot.ALT
                                        val targetLabel = uiState.aiConfig.labelFor(targetSlot)
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = if (isAltActive) {
                                                            "Kembali ke: $targetLabel"
                                                        } else {
                                                            "Pakai Profil: $targetLabel"
                                                        },
                                                        fontFamily = UiSans,
                                                        fontSize = 13.sp,
                                                        color = if (isAltActive) AccentBlue else SemanticWarning
                                                    )
                                                    Text(
                                                        text = "Aktif: ${uiState.aiConfig.activeChatProfileLabel()} (${uiState.aiConfig.activeChatModelLabel()})",
                                                        fontFamily = UiSans,
                                                        fontSize = 10.5.sp,
                                                        color = TextMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Tune,
                                                    contentDescription = null,
                                                    tint = if (isAltActive) AccentBlue else SemanticWarning,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            enabled = !uiState.isThinking,
                                            onClick = {
                                                menuExpanded = false
                                                onSelectLlmProfile(targetSlot)
                                            }
                                        )
                                        HorizontalDivider(color = BorderSubtle)
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (uiState.isMuted) "Nyalakan Suara TTS" else "Matikan Suara TTS (Mute)",
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (uiState.isMuted) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                                                contentDescription = null,
                                                tint = AccentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onToggleMute()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (uiState.isVoiceClipMuted) "Nyalakan Voice Klip" else "Matikan Voice Klip",
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (uiState.isVoiceClipMuted) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                                                contentDescription = null,
                                                tint = AccentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onToggleVoiceClipMute()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (uiState.isTemporaryChat) {
                                                    "Bersihkan Obrolan Temporary"
                                                } else {
                                                    "Bersihkan Obrolan Sesi Ini"
                                                },
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = TextMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            confirmClearChat = true
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.skillsEnabled && activeSkillIds.isNotEmpty()) {
                        ActiveSessionSkillsBar(
                            activeSkillIds = activeSkillIds,
                            pinnedSkillIds = pinnedSkillIds,
                            allSkills = uiState.skills,
                            isThinking = uiState.isThinking,
                            onDetachSkill = onDetachActiveSkill
                        )
                    }

                    if (uiState.aiConfig.activeChatProfile == LlmProfileSlot.ALT && uiState.aiConfig.isAltLlmConfigured) {
                        val altLabel = uiState.aiConfig.labelFor(LlmProfileSlot.ALT)
                        val primaryLabel = uiState.aiConfig.labelFor(LlmProfileSlot.PRIMARY)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SemanticWarning.copy(alpha = 0.1f))
                                .border(1.dp, SemanticWarning.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = SemanticWarning,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Profil $altLabel aktif · ${uiState.aiConfig.llmAltModel}",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Ke $primaryLabel",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !uiState.isThinking) {
                                        onSelectLlmProfile(LlmProfileSlot.PRIMARY)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (uiState.isTemporaryChat) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AccentBlue.copy(alpha = 0.08f))
                                .border(1.dp, AccentBlue.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Mode Temporary Read-Only: riwayat, memori, & pengubahan data dinonaktifkan.",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = TextMuted,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (confirmClearChat) {
                        RemAlertDialog(
                            title = if (uiState.isTemporaryChat) "Bersihkan Obrolan Temporary?" else "Bersihkan Obrolan?",
                            description = if (uiState.isTemporaryChat) {
                                "Semua pesan temporary di layar ini akan dihapus. Lanjutkan, ${uiState.profileName}?"
                            } else {
                                "Semua pesan di sesi ini akan dihapus dari layar obrolan. Lanjutkan, ${uiState.profileName}?"
                            },
                            confirmText = "Bersihkan",
                            dismissText = "Batal",
                            tone = RemAlertTone.DANGER,
                            onConfirm = {
                                confirmClearChat = false
                                onClearChat()
                            },
                            onDismiss = { confirmClearChat = false }
                        )
                    }

                    if (showAmbientSheet) {
                        AmbientMixerSheet(
                            state = uiState.ambientState,
                            onDismiss = { showAmbientSheet = false },
                            onTogglePlaying = onToggleAmbientPlaying,
                            onChangeChannelVolume = onSetAmbientChannelVolume,
                            onApplyPreset = onApplyAmbientPreset,
                            onSaveCustomMix = onSaveCustomAmbientMix,
                            onDeleteCustomMix = onDeleteCustomAmbientMix,
                            onSetTimerMinutes = onSetAmbientTimerMinutes,
                            onResetVolumes = onResetAmbientVolumes,
                            onImportCustomMusic = onImportCustomAmbientMusic,
                            onClearCustomMusic = onClearCustomAmbientMusic
                        )
                    }

                    if (showSessionsDialog) {
                        ChatSessionsDialog(
                            sessions = uiState.chatSessions,
                            currentSessionId = uiState.currentSessionId,
                            profileName = uiState.profileName,
                            isThinking = uiState.isThinking,
                            onDismiss = { showSessionsDialog = false },
                            onNewSession = {
                                showSessionsDialog = false
                                onNewChatSession()
                            },
                            onSwitchSession = { sid ->
                                showSessionsDialog = false
                                onSwitchChatSession(sid)
                            },
                            onRenameSession = onRenameChatSession,
                            onDeleteSession = onDeleteChatSession
                        )
                    }

                    if (showSkillPicker && hasSelectableSkills) {
                        SkillPickerDialog(
                            selectableSkills = selectableSkills,
                            activeSkillIds = activeSkillIds,
                            pinnedSkillIds = pinnedSkillIds,
                            isThinking = uiState.isThinking,
                            onTogglePinSkill = onTogglePinSkill,
                            onDismiss = { showSkillPicker = false }
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                }

                var previewImageFilename by remember { mutableStateOf<String?>(null) }
                var previewDocumentFilename by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(listeningState.isActive) {
                    if (listeningState.isActive) {
                        onShowListeningMiniBar()
                    }
                }

                AnimatedVisibility(
                    visible = listeningState.isActive && !uiState.showListeningPlayer && !uiState.isListeningMiniBarHidden,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    ListeningNowPlayingMiniBar(
                        state = listeningState,
                        onOpenPlayer = onOpenListeningPlayer,
                        onTogglePlayPause = onToggleListeningPlayPause,
                        onNextSection = onNextListeningTrack,
                        onHideTemporarily = onHideListeningMiniBar,
                        onDismissStop = onStopListeningPlayer
                    )
                }

                // Daftar Pesan Chat (Room Persistent + Live Streaming terisolasi)
                ChatMessageList(
                    messages = uiState.messages,
                    isThinking = uiState.isThinking,
                    profileName = uiState.profileName,
                    streamingTextFlow = streamingTextFlow,
                    thinkingStatusFlow = thinkingStatusFlow,
                    onSelectChoices = onSelectChoices,
                    onDeleteMessage = onDeleteMessage,
                    onRegenerateMessage = onRegenerateMessage,
                    onPreviewImage = { previewImageFilename = it },
                    onPreviewDocument = { previewDocumentFilename = it },
                    onListenDocument = onListenDocument,
                    onOpenModule = onOpenModule,
                    onUndoActionReceipt = onUndoActionReceipt,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )

                val lastErr = uiState.lastErrorDetail
                if (!lastErr.isNullOrBlank()) {
                    var showFullErrorDialog by remember(lastErr) { mutableStateOf(false) }
                    val clipboardManager = LocalClipboardManager.current
                    val remToast = LocalRemToast.current

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SemanticWarning.copy(alpha = 0.12f))
                            .border(1.dp, SemanticWarning.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable { showFullErrorDialog = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = SemanticWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lastErr,
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Ketuk untuk detail lengkap & salin",
                                fontFamily = UiSans,
                                fontSize = 10.sp,
                                color = TextMuted
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Tutup error",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .clickable { onDismissLastError() }
                        )
                    }

                    if (showFullErrorDialog) {
                        RemAlertDialog(
                            title = "Detail Error Server",
                            description = lastErr,
                            confirmText = "Setelan",
                            dismissText = "Tutup",
                            tone = RemAlertTone.WARNING,
                            secondaryConfirmText = "Salin",
                            onSecondaryConfirm = {
                                clipboardManager.setText(AnnotatedString(lastErr))
                                showFullErrorDialog = false
                                remToast?.success("Detail error disalin")
                            },
                            onConfirm = {
                                showFullErrorDialog = false
                                onOpenSettings()
                            },
                            onDismiss = { showFullErrorDialog = false }
                        )
                    }
                }

                // Capsule Input Bar (terisolasi dari AsistenUiState agar ketikan tidak me-recompose parent)
                ChatInputCapsule(
                    inputTextFlow = inputTextFlow,
                    pendingAttachments = uiState.pendingAttachments,
                    isThinking = uiState.isThinking,
                    isTemporaryChat = uiState.isTemporaryChat,
                    profileName = uiState.profileName,
                    voiceAutoSendEnabled = uiState.voiceAutoSendEnabled,
                    reasoningEffortPreset = uiState.reasoningEffortPreset,
                    showSkillsAction = uiState.skillsEnabled && hasSelectableSkills,
                    activeSkillsCount = activeSkillIds.size,
                    requestDocumentPickerForListening = uiState.requestDocumentPickerForListening,
                    onConsumeListeningPickerRequest = onConsumeListeningPickerRequest,
                    onCancelPendingListeningUpload = onCancelPendingListeningUpload,
                    onToggleVoiceAutoSend = onToggleVoiceAutoSend,
                    onSetReasoningEffortPreset = onSetReasoningEffortPreset,
                    onOpenSkillPicker = { showSkillPicker = true },
                    onInputChanged = onInputChanged,
                    onAddImageUris = onAddImageUris,
                    onAddDocumentUris = onAddDocumentUris,
                    onRemovePendingAttachment = onRemovePendingAttachment,
                    onPreviewDocument = { previewDocumentFilename = it },
                    onSend = onSend,
                    onCancelGeneration = onCancelGeneration,
                    onStartCall = onStartCall
                )

                previewImageFilename?.let { filename ->
                    ImageZoomPreviewDialog(
                        filename = filename,
                        onDismiss = { previewImageFilename = null }
                    )
                }

                previewDocumentFilename?.let { filename ->
                    DocumentPreviewDialog(
                        filename = filename,
                        onListenClick = {
                            previewDocumentFilename = null
                            onListenDocument(filename)
                        },
                        onDismiss = { previewDocumentFilename = null }
                    )
                }

                if (uiState.showMusicPickerSheet) {
                    MusicLibrarySheet(
                        tracks = uiState.musicLibraryTracks,
                        folders = uiState.musicLibraryFolders,
                        isLoading = uiState.isLoadingMusicLibrary,
                        needsPermission = uiState.musicPickerNeedsPermission,
                        linkedFolderName = uiState.linkedMusicFolderName,
                        onDismiss = onDismissMusicLibrary,
                        onPickMusicFolder = onPickMusicFolder,
                        onRefreshLibrary = onRefreshMusicLibrary,
                        onUnlinkMusicFolder = onUnlinkMusicFolder,
                        onPlayTrack = onPlayMusicTrack,
                        onPickedUris = onPlayMusicUris
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun ChatAttachmentThumbnail(
    filename: String,
    maxSizePx: Int = 512,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = filename) {
        value = ChatAttachmentStorage.decodeThumbnailBitmap(context, filename, maxSizePx)
            ?.asImageBitmap()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = "Lampiran gambar",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(SecondarySurface),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = AccentBlue
            )
        }
    }
}

@Composable
private fun ImageZoomPreviewDialog(
    filename: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = filename) {
        value = ChatAttachmentStorage.decodeThumbnailBitmap(context, filename, 1280)
            ?.asImageBitmap()
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = newScale
                        offset = if (newScale > 1f) offset + pan else Offset.Zero
                    }
                }
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) {
                    if (scale <= 1.05f) onDismiss() else {
                        scale = 1f
                        offset = Offset.Zero
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = "Pratinjau gambar",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            } else {
                CircularProgressIndicator(color = AccentBlue)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(ElevatedSurface.copy(alpha = 0.85f))
                    .border(1.dp, BorderLight, CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Tutup Pratinjau",
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatDocumentCard(
    filename: String,
    compact: Boolean = false,
    onClick: () -> Unit,
    onListenClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val displayName = remember(filename) { ChatAttachmentStorage.displayNameForAttachment(filename) }
    val extLabel = remember(filename) {
        ChatDocumentProcessor.documentExtension(filename).uppercase(Locale.ROOT).ifEmpty { "DOC" }
    }
    val metaLabel by produceState(initialValue = extLabel, key1 = filename) {
        val doc = ChatAttachmentStorage.readPreparedDocument(context, filename)
        value = if (doc != null) {
            "${ChatDocumentProcessor.formatFileSize(doc.rawByteSize)} · ${doc.chunks.size} bagian"
        } else {
            extLabel
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SecondarySurface)
            .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 8.dp else 9.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 30.dp else 34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(AccentBlue.copy(alpha = 0.14f))
                .border(1.dp, AccentBlue.copy(alpha = 0.25f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = extLabel,
                fontFamily = UiSans,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = AccentBlue
            )
        }
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = displayName,
                fontFamily = UiSans,
                fontSize = if (compact) 11.5.sp else 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaLabel,
                fontFamily = UiSans,
                fontSize = 10.sp,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onListenClick != null && !compact) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(AccentBlue.copy(alpha = 0.15f))
                    .border(1.dp, AccentBlue.copy(alpha = 0.30f), CircleShape)
                    .clickable(onClick = onListenClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Headset,
                    contentDescription = "Dengarkan Dokumen",
                    tint = AccentBlue,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun DocumentPreviewDialog(
    filename: String,
    onListenClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val remToast = LocalRemToast.current
    val displayName = remember(filename) { ChatAttachmentStorage.displayNameForAttachment(filename) }
    val loadState by produceState<Pair<Boolean, PreparedDocument?>>(initialValue = false to null, key1 = filename) {
        val loaded = ChatAttachmentStorage.readPreparedDocument(context, filename)
        value = true to loaded
    }
    val isLoaded = loadState.first
    val prepared = loadState.second

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 28.dp)
                .heightIn(min = 240.dp, max = 640.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ElevatedSurface)
                .border(1.dp, BorderLight, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        fontFamily = UiSans,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when {
                        prepared != null -> "${prepared.extension.uppercase(Locale.ROOT)} · ${ChatDocumentProcessor.formatFileSize(prepared.rawByteSize)} · ${prepared.lineCount} baris · ${prepared.chunks.size} bagian"
                        !isLoaded -> "Memuat dokumen..."
                        else -> "Dokumen tidak tersedia"
                    }
                    Text(
                        text = subtitle,
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
                if (prepared != null && onListenClick != null) {
                    Icon(
                        imageVector = Icons.Outlined.Headset,
                        contentDescription = "Dengarkan Dokumen",
                        tint = AccentBlue,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onListenClick)
                    )
                }
                if (prepared != null) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Salin Isi Dokumen",
                        tint = AccentBlue,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable {
                                clipboardManager.setText(AnnotatedString(prepared.formattedText))
                                remToast?.success("Isi dokumen disalin")
                            }
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Tutup",
                    tint = TextMuted,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(onClick = onDismiss)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

            val doc = prepared
            if (!isLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = AccentBlue
                    )
                }
            } else if (doc == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Dokumen tidak ditemukan atau sudah dihapus dari penyimpanan.",
                        fontFamily = UiSans,
                        fontSize = 12.5.sp,
                        color = TextMuted
                    )
                }
            } else {
                val maxPreviewChars = 80_000
                val previewText = remember(doc) {
                    if (doc.formattedText.length > maxPreviewChars) {
                        doc.formattedText.take(maxPreviewChars) +
                            "\n\n... [Pratinjau dibatasi 80.000 karakter pertama dari ${doc.formattedText.length} karakter. Rem tetap bisa membaca seluruh bagian lewat pencarian dokumen.]"
                    } else {
                        doc.formattedText
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = previewText,
                        fontFamily = if (doc.extension == "json") FontFamily.Monospace else UiSans,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubbleRow(
    isUser: Boolean,
    text: String,
    profileName: String = "Tuan",
    messageId: Long? = null,
    attachments: List<String> = emptyList(),
    choices: ChatChoicesData? = null,
    contextTrace: ChatContextTraceData? = null,
    isThinking: Boolean = false,
    onSelectChoices: (List<String>) -> Unit = {},
    onDeleteMessage: (() -> Unit)? = null,
    onRegenerateMessage: (() -> Unit)? = null,
    onPreviewImage: (String) -> Unit = {},
    onPreviewDocument: (String) -> Unit = {},
    onListenDocument: (String) -> Unit = {},
    onOpenModule: (String) -> Unit = {},
    onUndoActionReceipt: (ChatActionReceiptItem) -> Unit = {}
) {
    var bubbleMenuExpanded by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    val remToast = LocalRemToast.current
    val allowActions = messageId != null
    val clearSelection = {
        focusManager.clearFocus(force = true)
        textToolbar.hide()
    }

    val bubbleActionMenu: @Composable () -> Unit = {
        if (allowActions) {
            DropdownMenu(
                expanded = bubbleMenuExpanded,
                onDismissRequest = { bubbleMenuExpanded = false },
                modifier = Modifier.background(ElevatedSurface)
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Salin Pesan",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        bubbleMenuExpanded = false
                        clearSelection()
                        clipboardManager.setText(AnnotatedString(text))
                        remToast?.success("Pesan sudah Rem salin untuk $profileName")
                    }
                )
                if (!isUser && onRegenerateMessage != null && !isThinking) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Ulangi Jawaban",
                                fontFamily = UiSans,
                                fontSize = 13.sp,
                                color = TextPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            bubbleMenuExpanded = false
                            clearSelection()
                            onRegenerateMessage()
                        }
                    )
                }
                if (onDeleteMessage != null && !isThinking) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Hapus Pesan",
                                fontFamily = UiSans,
                                fontSize = 13.sp,
                                color = TextPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            bubbleMenuExpanded = false
                            clearSelection()
                            onDeleteMessage()
                        }
                    )
                }
            }
        }
    }

    if (isUser) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = clearSelection
                ),
            horizontalArrangement = Arrangement.End
        ) {
            Box {
                val userBubbleBg = if (isEcosystemLightTheme) AccentBlue.copy(alpha = 0.11f) else ElevatedSurface
                val userBubbleBorder = if (isEcosystemLightTheme) AccentBlue.copy(alpha = 0.22f) else BorderSubtle
                Column(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                        .background(userBubbleBg)
                        .border(1.dp, userBubbleBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                        .then(
                            if (allowActions) {
                                Modifier.combinedClickable(
                                    onClick = clearSelection,
                                    onLongClick = {
                                        clearSelection()
                                        bubbleMenuExpanded = true
                                    }
                                )
                            } else Modifier
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val imageAttachments = remember(attachments) {
                        attachments.filter { ChatAttachmentStorage.isImageAttachment(it) }
                    }
                    val docAttachments = remember(attachments) {
                        attachments.filter { ChatAttachmentStorage.isDocumentAttachment(it) }
                    }
                    if (imageAttachments.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            imageAttachments.forEach { filename ->
                                ChatAttachmentThumbnail(
                                    filename = filename,
                                    modifier = Modifier
                                        .size(if (imageAttachments.size == 1) 168.dp else 112.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                                        .clickable { onPreviewImage(filename) }
                                )
                            }
                        }
                    }
                    if (docAttachments.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            docAttachments.forEach { filename ->
                                ChatDocumentCard(
                                    filename = filename,
                                    compact = false,
                                    onClick = { onPreviewDocument(filename) },
                                    onListenClick = { onListenDocument(filename) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    if (text.isNotBlank()) {
                        Text(
                            text = text,
                            fontFamily = UiSans,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }
                bubbleActionMenu()
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = clearSelection
                ),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            // Avatar Mini Melingkar Rem
            Image(
                painter = painterResource(id = R.drawable.rem_chat_avatar),
                contentDescription = "Rem",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(1.dp, BorderLight, CircleShape)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.widthIn(max = 276.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp))
                            .then(
                                if (allowActions) {
                                    Modifier.combinedClickable(
                                        onClick = clearSelection,
                                        onLongClick = {
                                            clearSelection()
                                            bubbleMenuExpanded = true
                                        }
                                    )
                                } else Modifier
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        RemFormattedText(
                            text = text,
                            fontFamily = UiSans,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = TextPrimary,
                            selectable = allowActions
                        )
                    }
                    bubbleActionMenu()
                }

                if (contextTrace != null && contextTrace.actions.isNotEmpty()) {
                    ChatActionReceiptsCard(
                        receipts = contextTrace.actions,
                        onOpenModule = onOpenModule,
                        onUndoReceipt = onUndoActionReceipt
                    )
                }

                if (contextTrace != null && contextTrace.items.isNotEmpty()) {
                    ContextTraceStrip(
                        trace = contextTrace,
                        onOpenModule = onOpenModule
                    )
                }

                if (choices != null && choices.items.isNotEmpty()) {
                    ChatChoicesCard(
                        choices = choices,
                        isThinking = isThinking,
                        onSelectChoices = onSelectChoices
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatChoicesCard(
    choices: ChatChoicesData,
    isThinking: Boolean,
    onSelectChoices: (List<String>) -> Unit
) {
    val isLocked = choices.selected.isNotEmpty()
    val isMulti = choices.mode.equals("multi", ignoreCase = true)
    var draftSelected by remember(choices) { mutableStateOf(choices.selected.toSet()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SecondarySurface)
            .border(1.dp, BorderLight, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(
            text = if (isMulti) "Pilih satu atau lebih" else "Pilih salah satu",
            fontFamily = UiSans,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted
        )

        if (isMulti) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                choices.items.forEach { item ->
                    val isActive = if (isLocked) item in choices.selected else item in draftSelected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) AccentBlue.copy(alpha = 0.13f) else Color.Transparent)
                            .border(
                                1.dp,
                                if (isActive) AccentBlue.copy(alpha = 0.38f) else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = !isLocked && !isThinking) {
                                draftSelected = if (item in draftSelected) draftSelected - item else draftSelected + item
                            }
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (isActive) TextPrimary else Color.Transparent)
                                .border(1.5.dp, if (isActive) TextPrimary else TextSubtle, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = DominantBg,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Text(
                            text = item,
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            color = if (isLocked && !isActive) TextMuted else TextPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pickedOrdered = choices.items.filter { it in draftSelected }
                Text(
                    text = when {
                        isLocked -> "Dipilih: ${choices.selected.joinToString(", ")}"
                        pickedOrdered.isNotEmpty() -> "Dipilih: ${pickedOrdered.joinToString(", ")}"
                        else -> "Dipilih: Belum ada"
                    },
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = if (isLocked) FontWeight.Medium else FontWeight.Normal,
                    color = if (isLocked) StatusOnline else TextMuted,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )

                if (!isLocked) {
                    val canSubmit = pickedOrdered.isNotEmpty() && !isThinking
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (canSubmit) AccentBlue else AccentBlue.copy(alpha = 0.4f))
                            .clickable(enabled = canSubmit, role = Role.Button) {
                                onSelectChoices(pickedOrdered)
                            }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Kirim",
                            fontFamily = UiSans,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DominantBg
                        )
                    }
                }
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                choices.items.forEach { item ->
                    val isSelected = item in choices.selected
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                when {
                                    isSelected -> TextPrimary
                                    isLocked -> ElevatedSurface.copy(alpha = 0.52f)
                                    else -> ElevatedSurface
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    isSelected -> TextPrimary
                                    isLocked -> BorderSubtle
                                    else -> BorderLight
                                },
                                RoundedCornerShape(999.dp)
                            )
                            .clickable(enabled = !isLocked && !isThinking, role = Role.Button) {
                                onSelectChoices(listOf(item))
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = item,
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = when {
                                isSelected -> DominantBg
                                isLocked -> TextMuted
                                else -> TextPrimary
                            }
                        )
                    }
                }
            }

            if (isLocked) {
                Text(
                    text = "Dipilih: ${choices.selected.joinToString(", ")}",
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = StatusOnline
                )
            }
        }
    }
}

@Composable
private fun IdleThoughtBubble(
    idleBubbleTextFlow: StateFlow<String?>,
    modifier: Modifier = Modifier
) {
    val bubbleText by idleBubbleTextFlow.collectAsStateWithLifecycle()
    androidx.compose.animation.AnimatedVisibility(
        visible = bubbleText != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 220.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SecondarySurface.copy(alpha = 0.90f))
                .border(1.dp, BorderLight, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Text(
                text = bubbleText.orEmpty(),
                fontFamily = UiSans,
                fontSize = 12.5.sp,
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun StageStatusPill(
    isSpeaking: Boolean,
    isThinking: Boolean,
    currentExpression: String,
    thinkingStatusFlow: StateFlow<String>,
    modifier: Modifier = Modifier
) {
    val thinkingStatus by thinkingStatusFlow.collectAsStateWithLifecycle()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(40.dp))
            .background(SecondarySurface.copy(alpha = 0.80f))
            .border(1.dp, BorderLight, RoundedCornerShape(40.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        val statusDotColor = if (isSpeaking) StatusSpeaking else StatusOnline
        val statusText = when {
            isSpeaking -> "berbicara…"
            isThinking -> thinkingStatus.ifBlank { "memproses…" }
            currentExpression != "none" -> currentExpression
            else -> "idle"
        }
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(statusDotColor)
        )
        Text(
            text = "Rem",
            fontFamily = UiSans,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary
        )
        Text(
            text = "· $statusText",
            fontFamily = UiSans,
            fontSize = 11.sp,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 185.dp)
        )
    }
}

@Composable
private fun ThinkingStatusBubble(
    statusText: String,
    elapsedSeconds: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        Image(
            painter = painterResource(id = R.drawable.rem_chat_avatar),
            contentDescription = "Rem",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(34.dp)
                .clip(CircleShape)
                .border(1.dp, BorderLight, CircleShape)
        )

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            modifier = Modifier
                .widthIn(max = 276.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp))
                .background(ElevatedSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            CircularProgressIndicator(
                color = AccentBlue,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = statusText.ifBlank { "Sedang memproses…" },
                fontFamily = UiSans,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = TextMuted,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (elapsedSeconds > 0) {
                Text(
                    text = "${elapsedSeconds}d",
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    color = TextSubtle
                )
            }
        }
    }
}

@Composable
private fun ChatMessageList(
    messages: List<ChatMessageEntity>,
    isThinking: Boolean,
    profileName: String,
    streamingTextFlow: StateFlow<String>,
    thinkingStatusFlow: StateFlow<String>,
    onSelectChoices: (Long, List<String>) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onRegenerateMessage: (Long) -> Unit,
    onPreviewImage: (String) -> Unit,
    onPreviewDocument: (String) -> Unit = {},
    onListenDocument: (String) -> Unit = {},
    onOpenModule: (String) -> Unit = {},
    onUndoActionReceipt: (Long, ChatActionReceiptItem) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val streamingText by streamingTextFlow.collectAsStateWithLifecycle()
    val thinkingStatus by thinkingStatusFlow.collectAsStateWithLifecycle()
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(isThinking) {
        if (isThinking) {
            elapsedSeconds = 0
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        } else {
            elapsedSeconds = 0
        }
    }

    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    val totalItems = messages.size + if (streamingText.isNotEmpty() || isThinking) 1 else 0

    // Animasi scroll hanya saat jumlah item bertambah (bukan per-token saat streaming)
    LaunchedEffect(totalItems) {
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    // Throttle scroll saat streaming berlangsung agar tidak membatalkan animasi per-karakter
    LaunchedEffect(streamingText) {
        if (streamingText.isNotEmpty() && totalItems > 0) {
            delay(100L)
            listState.scrollToItem(totalItems - 1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null
        ) {
            focusManager.clearFocus(force = true)
            textToolbar.hide()
        },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(messages, key = { it.id }) { msg ->
            val decodedChoices = remember(msg.choicesJson) { ChatChoicesCodec.decode(msg.choicesJson) }
            val decodedAttachments = remember(msg.attachmentsJson) { ChatAttachmentsCodec.decode(msg.attachmentsJson) }
            val decodedTrace = remember(msg.contextTraceJson) {
                if (msg.role == "assistant") ChatContextTraceCodec.decode(msg.contextTraceJson) else null
            }
            ChatBubbleRow(
                isUser = msg.role == "user",
                text = msg.content,
                profileName = profileName,
                messageId = msg.id,
                attachments = decodedAttachments,
                choices = decodedChoices,
                contextTrace = decodedTrace,
                isThinking = isThinking,
                onSelectChoices = { picked -> onSelectChoices(msg.id, picked) },
                onDeleteMessage = { onDeleteMessage(msg.id) },
                onRegenerateMessage = { onRegenerateMessage(msg.id) },
                onPreviewImage = onPreviewImage,
                onPreviewDocument = onPreviewDocument,
                onListenDocument = onListenDocument,
                onOpenModule = onOpenModule,
                onUndoActionReceipt = { receipt -> onUndoActionReceipt(msg.id, receipt) }
            )
        }

        if (streamingText.isNotEmpty()) {
            item(key = "streaming") {
                ChatBubbleRow(isUser = false, text = streamingText, profileName = profileName)
            }
        } else if (isThinking) {
            item(key = "thinking") {
                ThinkingStatusBubble(
                    statusText = thinkingStatus,
                    elapsedSeconds = elapsedSeconds
                )
            }
        }
    }
}

@Composable
private fun ChatInputCapsule(
    inputTextFlow: StateFlow<String>,
    pendingAttachments: List<String>,
    isThinking: Boolean,
    isTemporaryChat: Boolean = false,
    profileName: String,
    voiceAutoSendEnabled: Boolean,
    reasoningEffortPreset: ReasoningEffortPreset = ReasoningEffortPreset.AUTO,
    showSkillsAction: Boolean = false,
    activeSkillsCount: Int = 0,
    requestDocumentPickerForListening: Boolean = false,
    onConsumeListeningPickerRequest: () -> Unit = {},
    onCancelPendingListeningUpload: () -> Unit = {},
    onToggleVoiceAutoSend: (Boolean) -> Unit,
    onSetReasoningEffortPreset: (ReasoningEffortPreset) -> Unit = {},
    onOpenSkillPicker: () -> Unit = {},
    onInputChanged: (String) -> Unit,
    onAddImageUris: (List<Uri>) -> Unit,
    onAddDocumentUris: (List<Uri>) -> Unit = {},
    onRemovePendingAttachment: (String) -> Unit,
    onPreviewDocument: (String) -> Unit = {},
    onSend: () -> Unit,
    onCancelGeneration: () -> Unit = {},
    onStartCall: () -> Unit = {}
) {
    val context = LocalContext.current
    val remToast = LocalRemToast.current
    val inputText by inputTextFlow.collectAsStateWithLifecycle()
    var showVoiceDialog by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf("voice") }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showReasoningChoices by remember { mutableStateOf(false) }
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
                remToast?.warning("Gagal membuka pemilih dokumen")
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
            remToast?.warning("Izin mikrofon diperlukan agar Rem bisa mendengar $profileName")
        }
    }

    if (showVoiceDialog) {
        RemVoiceInputDialog(
            profileName = profileName,
            autoSendEnabled = voiceAutoSendEnabled,
            onToggleAutoSend = onToggleVoiceAutoSend,
            onDismiss = { showVoiceDialog = false },
            onResult = { spoken ->
                showVoiceDialog = false
                appendSpokenText(spoken)
            },
            onAutoSendResult = { spoken ->
                showVoiceDialog = false
                appendSpokenText(spoken)
                if (!isThinking) {
                    onSend()
                }
            },
            onFallbackSystemVoice = {
                showVoiceDialog = false
                launchSystemSpeechFallback()
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MentionCommandSuggestionsPopup(
            inputText = inputText,
            isThinking = isThinking,
            onApplyMention = onInputChanged,
            modifier = Modifier.weight(1f, fill = false)
        )

        if (pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pendingAttachments.forEach { filename ->
                    if (ChatAttachmentStorage.isDocumentAttachment(filename)) {
                        Box(modifier = Modifier.widthIn(min = 148.dp, max = 216.dp)) {
                            ChatDocumentCard(
                                filename = filename,
                                compact = true,
                                onClick = { onPreviewDocument(filename) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 6.dp, top = 4.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(DominantBg.copy(alpha = 0.92f))
                                    .border(1.dp, BorderLight, CircleShape)
                                    .clickable(enabled = !isThinking) { onRemovePendingAttachment(filename) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Hapus Lampiran",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.size(64.dp)) {
                            ChatAttachmentThumbnail(
                                filename = filename,
                                maxSizePx = 256,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(DominantBg.copy(alpha = 0.85f))
                                    .border(1.dp, BorderLight, CircleShape)
                                    .clickable(enabled = !isThinking) { onRemovePendingAttachment(filename) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Hapus Lampiran",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = 140.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ElevatedSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp))
                .padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Tombol + (Lampirkan Gambar/Dokumen & Tingkat Penalaran)
            Box {
                val imgSlotsLeft = ChatAttachmentStorage.remainingImageSlots(pendingAttachments)
                val docSlotsLeft = ChatAttachmentStorage.remainingDocumentSlots(pendingAttachments)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, CircleShape)
                        .clickable(
                            enabled = !isThinking,
                            role = Role.Button,
                            onClick = {
                                showReasoningChoices = false
                                showAttachMenu = true
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Tambah lampiran atau atur penalaran",
                        tint = if (!isThinking) TextPrimary else TextSubtle,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = {
                        showAttachMenu = false
                        showReasoningChoices = false
                    },
                    shape = RoundedCornerShape(22.dp),
                    containerColor = ElevatedSurface,
                    tonalElevation = 0.dp,
                    shadowElevation = 12.dp,
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.widthIn(min = 244.dp, max = 286.dp)
                ) {
                    val itemPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    if (!showReasoningChoices) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Kamera",
                                    fontFamily = UiSans,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (imgSlotsLeft > 0) TextPrimary else TextSubtle
                                )
                            },
                            leadingIcon = {
                                AttachMenuCircleIcon(
                                    icon = Icons.Outlined.CameraAlt,
                                    enabled = imgSlotsLeft > 0
                                )
                            },
                            contentPadding = itemPadding,
                            onClick = {
                                showAttachMenu = false
                                showReasoningChoices = false
                                if (imgSlotsLeft <= 0) {
                                    remToast?.warning("Maksimal ${ChatAttachmentStorage.MAX_ATTACHMENTS_PER_MESSAGE} gambar per pesan")
                                } else {
                                    runCatching {
                                        val (uri, file) = ChatAttachmentStorage.createCameraTempUri(context)
                                        pendingCameraUri = uri
                                        pendingCameraFile = file
                                        cameraLauncher.launch(uri)
                                    }.onFailure {
                                        remToast?.warning("Kamera tidak tersedia di perangkat ini")
                                    }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Galeri",
                                    fontFamily = UiSans,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (imgSlotsLeft > 0) TextPrimary else TextSubtle
                                )
                            },
                            leadingIcon = {
                                AttachMenuCircleIcon(
                                    icon = Icons.Outlined.PhotoLibrary,
                                    enabled = imgSlotsLeft > 0
                                )
                            },
                            contentPadding = itemPadding,
                            onClick = {
                                showAttachMenu = false
                                showReasoningChoices = false
                                if (imgSlotsLeft <= 0) {
                                    remToast?.warning("Maksimal ${ChatAttachmentStorage.MAX_ATTACHMENTS_PER_MESSAGE} gambar per pesan")
                                } else {
                                    runCatching {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }.onFailure {
                                        remToast?.warning("Gagal membuka galeri")
                                    }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Dokumen",
                                    fontFamily = UiSans,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (docSlotsLeft > 0) TextPrimary else TextSubtle
                                )
                            },
                            leadingIcon = {
                                AttachMenuCircleIcon(
                                    icon = Icons.Outlined.Description,
                                    enabled = docSlotsLeft > 0
                                )
                            },
                            contentPadding = itemPadding,
                            onClick = {
                                showAttachMenu = false
                                showReasoningChoices = false
                                if (docSlotsLeft <= 0) {
                                    remToast?.warning("Maksimal ${ChatAttachmentStorage.MAX_DOCUMENTS_PER_MESSAGE} dokumen per pesan")
                                } else {
                                    runCatching {
                                        documentLauncher.launch(ChatAttachmentStorage.SUPPORTED_DOCUMENT_MIME_TYPES)
                                    }.onFailure {
                                        remToast?.warning("Gagal membuka pemilih dokumen")
                                    }
                                }
                            }
                        )
                        if (showSkillsAction) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = "Skill",
                                            fontFamily = UiSans,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextPrimary
                                        )
                                        if (activeSkillsCount > 0) {
                                            Text(
                                                text = "$activeSkillsCount aktif di sesi",
                                                fontFamily = UiSans,
                                                fontSize = 11.sp,
                                                color = AccentBlue
                                            )
                                        }
                                    }
                                },
                                leadingIcon = {
                                    AttachMenuCircleIcon(
                                        icon = Icons.Outlined.AutoAwesome,
                                        active = activeSkillsCount > 0
                                    )
                                },
                                contentPadding = itemPadding,
                                onClick = {
                                    showAttachMenu = false
                                    showReasoningChoices = false
                                    onOpenSkillPicker()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "Tingkat penalaran",
                                        fontFamily = UiSans,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = reasoningEffortPreset.label,
                                        fontFamily = UiSans,
                                        fontSize = 11.sp,
                                        color = if (reasoningEffortPreset != ReasoningEffortPreset.AUTO) AccentBlue else TextMuted
                                    )
                                }
                            },
                            leadingIcon = {
                                AttachMenuCircleIcon(
                                    icon = Icons.Outlined.Tune,
                                    active = reasoningEffortPreset != ReasoningEffortPreset.AUTO
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            contentPadding = itemPadding,
                            onClick = { showReasoningChoices = true }
                        )
                    } else {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Tingkat penalaran",
                                    fontFamily = UiSans,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            },
                            leadingIcon = {
                                AttachMenuCircleIcon(
                                    icon = Icons.Outlined.Tune,
                                    active = reasoningEffortPreset != ReasoningEffortPreset.AUTO
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowUp,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            contentPadding = itemPadding,
                            onClick = { showReasoningChoices = false }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = BorderSubtle,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                        ReasoningEffortPreset.entries.forEach { preset ->
                            val isSelected = preset == reasoningEffortPreset
                            DropdownMenuItem(
                                text = {
                                    Column(modifier = Modifier.padding(start = 4.dp)) {
                                        Text(
                                            text = preset.label,
                                            fontFamily = UiSans,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) AccentBlue else TextPrimary
                                        )
                                        Text(
                                            text = reasoningPresetSubtitle(preset),
                                            fontFamily = UiSans,
                                            fontSize = 11.sp,
                                            color = TextSubtle
                                        )
                                    }
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = AccentBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                onClick = {
                                    onSetReasoningEffortPreset(preset)
                                    showReasoningChoices = false
                                    showAttachMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 34.dp, max = 126.dp)
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputText.isEmpty()) {
                    val hasPendingDocs = pendingAttachments.any { ChatAttachmentStorage.isDocumentAttachment(it) }
                    Text(
                        text = when {
                            hasPendingDocs -> "Tanya atau minta analisis file (opsional)..."
                            pendingAttachments.isNotEmpty() -> "Tambah keterangan (opsional)..."
                            isTemporaryChat -> "Ketik pesan temporary (Read-Only)..."
                            else -> "Ketik pesan..."
                        },
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        color = TextSubtle
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    singleLine = false,
                    maxLines = 5,
                    textStyle = TextStyle(
                        fontFamily = UiSans,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = TextPrimary
                    ),
                    cursorBrush = SolidColor(AccentBlue),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Tombol Mikrofon (Input Suara STT Custom Rem + fallback sistem)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .shadow(8.dp, CircleShape, ambientColor = AccentBlue, spotColor = AccentBlue)
                    .clip(CircleShape)
                    .background(AccentBlue)
                    .clickable(
                        enabled = !isThinking,
                        role = Role.Button,
                        onClick = {
                            val hasMicPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMicPerm) {
                                if (SpeechRecognizer.isRecognitionAvailable(context)) {
                                    showVoiceDialog = true
                                } else {
                                    launchSystemSpeechFallback()
                                }
                            } else {
                                pendingMicAction = "voice"
                                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = "Input Suara",
                    tint = DominantBg,
                    modifier = Modifier.size(17.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Tombol Dinamis: Stop (isThinking) -> Kirim (ada teks/lampiran) -> Call (kosong)
            val hasInput = inputText.isNotBlank() || pendingAttachments.isNotEmpty()
            if (isThinking) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(StatusSpeaking)
                        .clickable(role = Role.Button, onClickLabel = "Hentikan Respons", onClick = onCancelGeneration),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(DominantBg)
                    )
                }
            } else if (hasInput) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AccentBlue)
                        .clickable(role = Role.Button, onClickLabel = "Kirim Pesan", onClick = onSend),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Kirim Pesan",
                        tint = DominantBg,
                        modifier = Modifier.size(15.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(StatusOnline.copy(alpha = 0.18f))
                        .border(1.dp, StatusOnline.copy(alpha = 0.50f), CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Mode Telepon Rem",
                            onClick = {
                                val hasMicPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMicPerm) {
                                    onStartCall()
                                } else {
                                    pendingMicAction = "call"
                                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Call,
                        contentDescription = "Mode Telepon Rem",
                        tint = StatusOnline,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachMenuCircleIcon(
    icon: ImageVector,
    enabled: Boolean = true,
    active: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(
                if (active) AccentBlue.copy(alpha = 0.16f) else TextPrimary.copy(alpha = 0.08f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> TextSubtle
                active -> AccentBlue
                else -> TextPrimary
            },
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ChatSessionsDialog(
    sessions: List<ChatSessionEntity>,
    currentSessionId: Long,
    profileName: String,
    isThinking: Boolean,
    onDismiss: () -> Unit,
    onNewSession: () -> Unit,
    onSwitchSession: (Long) -> Unit,
    onRenameSession: (Long, String) -> Unit,
    onDeleteSession: (Long) -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    var renamingSession by remember { mutableStateOf<ChatSessionEntity?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var deletingSession by remember { mutableStateOf<ChatSessionEntity?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(ElevatedSurface)
                .border(1.dp, BorderLight, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Log Obrolan",
                    fontFamily = EditorialSerif,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
                Text(
                    text = "${sessions.size} sesi tersimpan",
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    color = TextMuted
                )
            }

            HorizontalDivider(color = BorderSubtle)

            if (sessions.isEmpty()) {
                Text(
                    text = "Belum ada sesi obrolan tersimpan.",
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sessions, key = { it.id }) { session ->
                        val isActive = session.id == currentSessionId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isActive) AccentBlue.copy(alpha = 0.14f) else SecondarySurface
                                )
                                .border(
                                    1.dp,
                                    if (isActive) AccentBlue.copy(alpha = 0.45f) else BorderSubtle,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable(enabled = !isThinking) { onSwitchSession(session.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = session.title.ifBlank { "Obrolan" },
                                        fontFamily = UiSans,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isActive) {
                                        Text(
                                            text = "Aktif",
                                            fontFamily = UiSans,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = StatusOnline
                                        )
                                    }
                                }
                                Text(
                                    text = formatter.format(Date(session.updatedAt)),
                                    fontFamily = UiSans,
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            renamingSession = session
                                            renameDraft = session.title
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Ubah Judul Sesi",
                                        tint = TextMuted,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isThinking) { deletingSession = session },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Hapus Sesi",
                                        tint = if (isThinking) TextSubtle else TextMuted,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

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
                        .background(if (isThinking) TextSubtle.copy(alpha = 0.25f) else AccentBlue)
                        .clickable(enabled = !isThinking) { onNewSession() }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = DominantBg,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Baru",
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DominantBg
                    )
                }

                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Tutup",
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        color = AccentBlue
                    )
                }
            }
        }
    }

    val targetRename = renamingSession
    if (targetRename != null) {
        RemInputDialog(
            subtitle = "Ubah Judul Obrolan",
            value = renameDraft,
            onValueChange = { renameDraft = it },
            placeholder = "Judul sesi",
            maxLength = 60,
            confirmText = "Simpan",
            dismissText = "Batal",
            onConfirm = {
                onRenameSession(targetRename.id, renameDraft)
                renamingSession = null
            },
            onDismiss = { renamingSession = null }
        )
    }

    val targetDelete = deletingSession
    if (targetDelete != null) {
        RemAlertDialog(
            title = "Hapus Obrolan?",
            description = "Semua riwayat chat di sesi \"${targetDelete.title.ifBlank { "Obrolan" }}\" akan dihapus permanen. Lanjutkan, $profileName?",
            confirmText = "Hapus",
            dismissText = "Batal",
            tone = RemAlertTone.DANGER,
            onConfirm = {
                deletingSession = null
                onDeleteSession(targetDelete.id)
            },
            onDismiss = { deletingSession = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveSessionSkillsBar(
    activeSkillIds: List<String>,
    pinnedSkillIds: Set<String>,
    allSkills: List<SkillUiItem>,
    isThinking: Boolean,
    onDetachSkill: (String) -> Unit
) {
    val skillsById = remember(allSkills) { allSkills.associateBy { it.id } }
    var inspectedSkillId by remember { mutableStateOf<String?>(null) }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        activeSkillIds.forEach { skillId ->
            val skill = skillsById[skillId]
            val title = skill?.title?.ifBlank { skillId } ?: skillId
            val isPinned = skillId in pinnedSkillIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(AccentBlue.copy(alpha = if (isPinned) 0.16f else 0.10f))
                    .border(
                        1.dp,
                        AccentBlue.copy(alpha = if (isPinned) 0.50f else 0.30f),
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { inspectedSkillId = skillId }
                    .padding(start = 9.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (isPinned) "$title • Pin" else title,
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp)
                )
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Lepas skill $title",
                    tint = if (isThinking) TextSubtle else TextMuted,
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isThinking) { onDetachSkill(skillId) }
                )
            }
        }
    }

    val targetId = inspectedSkillId
    if (targetId != null) {
        val targetSkill = skillsById[targetId]
        val title = targetSkill?.title?.ifBlank { targetId } ?: targetId
        val isPinned = targetId in pinnedSkillIds
        val detailDesc = buildString {
            val desc = targetSkill?.description?.trim().orEmpty()
            if (desc.isNotEmpty()) {
                append(desc).append("\n\n")
            }
            if ((targetSkill?.refFileCount ?: 0) > 0) {
                append("Referensi terpasang: ${targetSkill?.refFileCount} file.\n")
            }
            if (isPinned) {
                append("Skill ini dipin manual di sesi ini dan tetap aktif sampai dilepas.")
            } else {
                append("Skill ini aktif otomatis untuk topik terkait dan akan meluruh otomatis jika topik berpindah.")
            }
        }
        RemAlertDialog(
            title = title,
            description = detailDesc,
            confirmText = if (isThinking) "Tutup" else "Lepas dari Sesi",
            dismissText = "Batal",
            onConfirm = {
                if (!isThinking) {
                    onDetachSkill(targetId)
                }
                inspectedSkillId = null
            },
            onDismiss = { inspectedSkillId = null }
        )
    }
}

@Composable
private fun SkillPickerDialog(
    selectableSkills: List<SkillUiItem>,
    activeSkillIds: List<String>,
    pinnedSkillIds: Set<String>,
    isThinking: Boolean,
    onTogglePinSkill: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(ElevatedSurface)
                .border(1.dp, BorderLight, RoundedCornerShape(20.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Pin Skill ke Sesi Ini",
                fontFamily = UiSans,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = "Rem memuat skill otomatis saat dibutuhkan. Pin skill di bawah agar selalu aktif sepanjang sesi ini.",
                fontFamily = UiSans,
                fontSize = 12.sp,
                color = TextMuted
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(selectableSkills, key = { it.id }) { skill ->
                    val isPinned = skill.id in pinnedSkillIds
                    val isActiveOnly = !isPinned && skill.id in activeSkillIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isPinned) AccentBlue.copy(alpha = 0.12f)
                                else SecondarySurface
                            )
                            .border(
                                1.dp,
                                if (isPinned) AccentBlue.copy(alpha = 0.40f) else BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = !isThinking) {
                                onTogglePinSkill(skill.id)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = skill.title.ifBlank { skill.id },
                                fontFamily = UiSans,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = skill.description.trim().ifBlank {
                                if (isActiveOnly) "Aktif otomatis di sesi ini" else skill.id
                            }
                            Text(
                                text = if (isActiveOnly) "Aktif otomatis • $subtitle" else subtitle,
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                color = TextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isPinned) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Dipin",
                                tint = AccentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Tutup",
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        color = AccentBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextTraceStrip(
    trace: ChatContextTraceData,
    onOpenModule: (String) -> Unit
) {
    var expanded by remember(trace) { mutableStateOf(false) }
    val summaryLabel = remember(trace) { ChatContextTraceCodec.summarizeHeader(trace.items) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(SecondarySurface.copy(alpha = 0.85f))
                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded }
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = AccentBlue,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = summaryLabel,
                fontFamily = UiSans,
                fontSize = 11.sp,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = if (expanded) "Tutup sumber" else "Lihat sumber",
                tint = TextMuted,
                modifier = Modifier.size(14.dp)
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SecondarySurface.copy(alpha = 0.92f))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                trace.items.forEach { item ->
                    val route = ChatContextTraceCodec.moduleRoute(item.kind)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentBlue.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = ChatContextTraceCodec.kindLabel(item.kind),
                                fontFamily = UiSans,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue,
                                maxLines = 1
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = item.label,
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.detail.isNotBlank()) {
                                Text(
                                    text = item.detail,
                                    fontFamily = UiSans,
                                    fontSize = 10.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (route != null) {
                            Text(
                                text = "Buka",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onOpenModule(route) }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}



