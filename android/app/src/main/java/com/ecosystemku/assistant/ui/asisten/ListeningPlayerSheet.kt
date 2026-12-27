package com.ecosystemku.assistant.ui.asisten

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.roundToInt
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.data.audio.DocumentBookPlayerHelpers
import com.ecosystemku.assistant.data.audio.DocumentSpeechPlanner
import com.ecosystemku.assistant.data.audio.ListeningPlayerState
import com.ecosystemku.assistant.data.audio.LocalMusicRepository
import com.ecosystemku.assistant.data.audio.LocalMusicSearchHelpers
import com.ecosystemku.assistant.data.audio.LocalMusicTrack
import com.ecosystemku.assistant.data.audio.SleepTimerPreset
import com.ecosystemku.assistant.data.local.ChatAttachmentStorage
import com.ecosystemku.assistant.data.local.PreparedDocument
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.StatusOnline
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningPlayerSheet(
    state: ListeningPlayerState,
    onMinimize: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousSection: () -> Unit,
    onNextSection: () -> Unit,
    onStepSentence: (Int) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSelectSection: (Int) -> Unit,
    onCycleSpeed: () -> Unit,
    onSelectSleepTimer: (SleepTimerPreset) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeatMode: () -> Unit = {},
    onOpenMusicLibrary: () -> Unit = {},
    onStopAndClose: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onMinimize() }

    val context = LocalContext.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSectionsSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showSectionTextDialog by remember { mutableStateOf(false) }
    var confirmDeleteDoc by remember { mutableStateOf(false) }

    val albumArtBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = state.isMusicMode,
        key2 = state.activeContentUri
    ) {
        if (!state.isMusicMode || state.activeContentUri.isBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val track = LocalMusicTrack(
                id = 0L,
                contentUri = state.activeContentUri,
                title = state.documentTitle,
                artist = state.artistName,
                albumArtUri = state.albumArtUri
            )
            val bytes = LocalMusicRepository.loadAlbumArtBytes(context, track) ?: return@withContext null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "listeningPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "coverPulse"
    )

    val bgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF132238),
                Color(0xFF0E131B),
                Color(0xFF090A0D)
            )
        )
    }

    val totalSentences = state.totalSentencesInSection.coerceAtLeast(1)
    val baseFraction = if (state.isMusicMode) {
        if (state.totalSectionDurationMs > 0L) {
            (state.elapsedInSectionMs.toFloat() / state.totalSectionDurationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
    } else if (totalSentences <= 1) {
        0f
    } else {
        (state.currentSentenceIndex.toFloat() / (totalSentences - 1).toFloat()).coerceIn(0f, 1f)
    }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(baseFraction) }
    val sliderFraction = if (dragging) dragFraction else baseFraction

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── Top Bar ──────────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onMinimize),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Perkecil Player",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (state.isMusicMode) "MEMAINKAN MUSIK LOKAL" else "MEMAINKAN DARI DOKUMEN",
                        fontFamily = UiSans,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = Color.White.copy(alpha = 0.70f)
                    )
                    Text(
                        text = if (state.isMusicMode) {
                            state.artistName.ifBlank { "Musik Lokal" }
                        } else {
                            state.documentTitle.ifBlank { "Bacaan Rem" }
                        },
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { showOverflowMenu = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Opsi Pemutar",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        modifier = Modifier.background(ElevatedSurface)
                    ) {
                        if (state.isMusicMode) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Pilih / Cari Lagu",
                                        fontFamily = UiSans,
                                        fontSize = 13.sp,
                                        color = TextPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.MusicNote,
                                        contentDescription = null,
                                        tint = AccentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenMusicLibrary()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Hentikan pemutar",
                                        fontFamily = UiSans,
                                        fontSize = 13.sp,
                                        color = TextMuted
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onStopAndClose()
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Lihat teks bagian ini",
                                        fontFamily = UiSans,
                                        fontSize = 13.sp,
                                        color = TextPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = AccentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showSectionTextDialog = true
                                }
                            )
                            if (state.storageFilename.isNotBlank()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Hapus dokumen",
                                            fontFamily = UiSans,
                                            fontSize = 13.sp,
                                            color = SemanticDanger
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = SemanticDanger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        confirmDeleteDoc = true
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // ── Hero Artwork Card ────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .aspectRatio(1f)
                    .scale(if (state.isPlaying) pulseScale else 1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF19273D))
                    .border(
                        width = if (state.isPlaying) 1.5.dp else 1.dp,
                        color = if (state.isPlaying) AccentBlue.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                val art = albumArtBitmap
                if (art != null) {
                    Image(
                        bitmap = art,
                        contentDescription = state.documentTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.rem_chat_avatar),
                        contentDescription = if (state.isMusicMode) "Rem Music" else "Rem Reader",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.58f)
                                )
                            )
                        )
                )

                val extBadge = state.documentExtension.uppercase(Locale.ROOT).ifBlank { "DOC" }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$extBadge · OFFLINE",
                        fontFamily = UiSans,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (state.isMusicMode) "Rem Music Player" else "Rem Voice Reader",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    if (state.currentSentenceText.isNotBlank()) {
                        Text(
                            text = state.currentSentenceText,
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // ── Error Banner (e.g., Piper missing) ───────────────────────
            val err = state.errorMessage
            if (!err.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SemanticWarning.copy(alpha = 0.16f))
                        .border(1.dp, SemanticWarning.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = err,
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Setelan",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentBlue
                    )
                }
            }

            // ── Section Title & Metadata ─────────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (state.isMusicMode) {
                        state.documentTitle.ifBlank { "Memuat lagu..." }
                    } else {
                        state.sectionTitle.ifBlank { "Memuat bagian..." }
                    },
                    fontFamily = EditorialSerif,
                    fontSize = 21.sp,
                    lineHeight = 25.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val sectionMeta = if (state.isMusicMode) {
                    val queueTag = if (state.totalSections > 0) " · Lagu ${state.currentSectionIndex + 1}/${state.totalSections}" else ""
                    "${state.artistName.ifBlank { "Artis Tidak Diketahui" }}$queueTag"
                } else if (state.totalSections > 0) {
                    "Bagian ${state.currentSectionIndex + 1} dari ${state.totalSections} · Kalimat ${state.currentSentenceIndex + 1}/$totalSentences · Sisa ~${DocumentSpeechPlanner.formatDurationLabel(state.remainingDocumentMs)}"
                } else {
                    state.documentTitle
                }
                Text(
                    text = sectionMeta,
                    fontFamily = UiSans,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ── Progress Slider ──────────────────────────────────────────
            Slider(
                value = sliderFraction,
                onValueChange = { next ->
                    dragging = true
                    dragFraction = next
                },
                onValueChangeFinished = {
                    val target = dragFraction
                    dragging = false
                    onSeekFraction(target)
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = DocumentSpeechPlanner.formatDurationLabel(state.elapsedInSectionMs),
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.68f)
                )
                Text(
                    text = DocumentSpeechPlanner.formatDurationLabel(state.totalSectionDurationMs),
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.68f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ── Main Transport Controls ──────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.isMusicMode) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.shuffleEnabled) StatusOnline.copy(alpha = 0.2f)
                                else Color.Transparent
                            )
                            .clickable(onClick = onToggleShuffle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shuffle,
                            contentDescription = "Acak Antrean",
                            tint = if (state.shuffleEnabled) StatusOnline else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    val speedLabel = String.format(Locale.US, "%.1fx", state.playbackSpeed)
                        .replace(".0x", "x")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onCycleSpeed)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = speedLabel,
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (kotlin.math.abs(state.playbackSpeed - 1.0f) > 0.05f) StatusOnline else Color.White
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPreviousSection),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = if (state.isMusicMode) "Lagu Sebelumnya" else "Bagian Sebelumnya",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isBuffering && state.isPlaying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = Color(0xFF0E131B)
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Jeda" else "Putar",
                            tint = Color(0xFF0E131B),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onNextSection),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = if (state.isMusicMode) "Lagu Berikutnya" else "Bagian Berikutnya",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                if (state.isMusicMode) {
                    val repeatActive = state.repeatMode != 0
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (repeatActive) StatusOnline.copy(alpha = 0.2f)
                                else Color.Transparent
                            )
                            .clickable(onClick = onCycleRepeatMode),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.repeatMode == 1) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                            contentDescription = "Mode Ulangi",
                            tint = if (repeatActive) StatusOnline else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    val timerActive = state.sleepTimerPreset != SleepTimerPreset.OFF
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (timerActive) StatusOnline.copy(alpha = 0.2f)
                                else Color.Transparent
                            )
                            .clickable { showSleepTimerSheet = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = "Timer Tidur",
                                tint = if (timerActive) StatusOnline else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            if (state.sleepTimerPreset == SleepTimerPreset.END_OF_SECTION) {
                                Text(
                                    text = "Bab",
                                    fontFamily = UiSans,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StatusOnline
                                )
                            } else if (state.sleepTimerRemainingMs > 0L) {
                                Text(
                                    text = DocumentSpeechPlanner.formatDurationLabel(state.sleepTimerRemainingMs),
                                    fontFamily = UiSans,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StatusOnline
                                )
                            }
                        }
                    }
                }
            }

            // ── Sentence / Seek Stepper Row ──────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onStepSentence(-1) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronLeft,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (state.isMusicMode) "-10d" else "Kalimat sblm",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                if (state.isMusicMode) {
                    Spacer(modifier = Modifier.width(12.dp))
                    val timerActive = state.sleepTimerPreset != SleepTimerPreset.OFF
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (timerActive) StatusOnline.copy(alpha = 0.2f)
                                else Color.White.copy(alpha = 0.1f)
                            )
                            .clickable { showSleepTimerSheet = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = "Timer Tidur",
                            tint = if (timerActive) StatusOnline else Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(14.dp)
                        )
                        val timerLabel = when {
                            state.sleepTimerPreset == SleepTimerPreset.END_OF_SECTION -> "Akhir lagu"
                            state.sleepTimerRemainingMs > 0L -> DocumentSpeechPlanner.formatDurationLabel(state.sleepTimerRemainingMs)
                            else -> "Timer"
                        }
                        Text(
                            text = timerLabel,
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            fontWeight = if (timerActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (timerActive) StatusOnline else Color.White.copy(alpha = 0.8f)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                } else {
                    Spacer(modifier = Modifier.width(18.dp))
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onStepSentence(1) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.isMusicMode) "+10d" else "Kalimat brikut",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.45f))

            // ── Bottom Utility Row (Read-Only Audio Output & Outline) ────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            runCatching {
                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    Intent(Settings.Panel.ACTION_VOLUME)
                                } else {
                                    Intent(Settings.ACTION_SOUND_SETTINGS)
                                }
                                context.startActivity(intent)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (state.isBluetoothOutput) {
                            Icons.Outlined.BluetoothAudio
                        } else {
                            Icons.AutoMirrored.Outlined.VolumeUp
                        },
                        contentDescription = "Perangkat Output",
                        tint = if (state.isBluetoothOutput) StatusOnline else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = state.audioOutputLabel,
                        fontFamily = UiSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (state.isBluetoothOutput) StatusOnline else Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { showSectionsSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                        contentDescription = if (state.isMusicMode) "Daftar Lagu" else "Daftar Bagian",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }

    if (showSectionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSectionsSheet = false },
            containerColor = ElevatedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = if (state.isMusicMode) {
                        "Antrean Lagu (${state.sectionTitles.size})"
                    } else {
                        "Daftar Bagian (${state.sectionTitles.size})"
                    },
                    fontFamily = UiSans,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(state.sectionTitles) { index, title ->
                        val active = index == state.currentSectionIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) AccentBlue.copy(alpha = 0.16f) else SecondarySurface
                                )
                                .border(
                                    1.dp,
                                    if (active) AccentBlue.copy(alpha = 0.45f) else BorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    showSectionsSheet = false
                                    onSelectSection(index)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${index + 1}.",
                                fontFamily = UiSans,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) AccentBlue else TextMuted
                            )
                            Text(
                                text = title,
                                fontFamily = UiSans,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) AccentBlue else TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSleepTimerSheet = false },
            containerColor = ElevatedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Timer Tidur",
                    fontFamily = UiSans,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                SleepTimerPreset.entries.forEach { preset ->
                    val active = state.sleepTimerPreset == preset
                    val presetLabel = if (state.isMusicMode && preset == SleepTimerPreset.END_OF_SECTION) {
                        "Akhir lagu ini"
                    } else {
                        preset.label
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) AccentBlue.copy(alpha = 0.16f) else SecondarySurface)
                            .border(
                                1.dp,
                                if (active) AccentBlue.copy(alpha = 0.45f) else BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                showSleepTimerSheet = false
                                onSelectSleepTimer(preset)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = presetLabel,
                            fontFamily = UiSans,
                            fontSize = 13.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) AccentBlue else TextPrimary
                        )
                        if (active) {
                            Text(
                                text = "Aktif",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSectionTextDialog && state.storageFilename.isNotBlank()) {
        val prepared by produceState<PreparedDocument?>(initialValue = null, key1 = state.storageFilename) {
            value = ChatAttachmentStorage.readPreparedDocument(context, state.storageFilename)
        }
        val activeChunk = prepared?.chunks?.getOrNull(state.currentSectionIndex)
        Dialog(
            onDismissRequest = { showSectionTextDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 28.dp)
                    .heightIn(min = 240.dp, max = 560.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ElevatedSurface)
                    .border(1.dp, BorderLight, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.sectionTitle.ifBlank { state.documentTitle },
                        fontFamily = UiSans,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Tutup",
                        tint = TextMuted,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable { showSectionTextDialog = false }
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = activeChunk?.content ?: "Memuat teks bagian ini...",
                        fontFamily = UiSans,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = TextPrimary
                    )
                }
            }
        }
    }

    if (confirmDeleteDoc && state.storageFilename.isNotBlank()) {
        RemAlertDialog(
            title = "Hapus Dokumen Ini?",
            description = "Pemutaran akan dihentikan dan teks hasil ekstrak '${state.documentTitle}' akan dihapus dari penyimpanan app.",
            confirmText = "Hapus",
            dismissText = "Batal",
            tone = RemAlertTone.DANGER,
            onConfirm = {
                confirmDeleteDoc = false
                onDeleteDocument(state.storageFilename)
            },
            onDismiss = { confirmDeleteDoc = false }
        )
    }
}

internal fun computeMiniBarProgress(elapsedMs: Long, totalMs: Long): Float {
    if (totalMs <= 0L) return 0f
    return (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

@Composable
fun ListeningNowPlayingMiniBar(
    state: ListeningPlayerState,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDismissStop: () -> Unit,
    modifier: Modifier = Modifier,
    onNextSection: (() -> Unit)? = null,
    onHideTemporarily: (() -> Unit)? = null
) {
    if (!state.isActive) return
    val density = LocalDensity.current
    val hideThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }
    var dragOffsetX by remember(state.activeContentUri, state.storageFilename, state.isActive) {
        mutableFloatStateOf(0f)
    }
    val swipeAlpha = (1f - (abs(dragOffsetX) / (hideThresholdPx * 1.4f))).coerceIn(0.25f, 1f)
    val progress = computeMiniBarProgress(state.elapsedInSectionMs, state.totalSectionDurationMs)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
            .alpha(swipeAlpha)
            .then(
                if (onHideTemporarily != null) {
                    Modifier.pointerInput(hideThresholdPx, onHideTemporarily) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (abs(dragOffsetX) >= hideThresholdPx) {
                                    onHideTemporarily()
                                }
                                dragOffsetX = 0f
                            },
                            onDragCancel = { dragOffsetX = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetX += dragAmount
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .background(SecondarySurface)
            .clickable(onClick = onOpenPlayer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.isMusicMode && state.activeContentUri.isNotBlank()) {
                MusicTrackCoverThumb(
                    contentUri = state.activeContentUri,
                    size = 28.dp,
                    cornerRadius = 7.dp,
                    fallbackIconSize = 16.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(AccentBlue.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = if (state.isMusicMode) {
                    state.documentTitle
                } else {
                    state.documentTitle.ifBlank { state.sectionTitle }
                },
                fontFamily = UiSans,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (state.totalSections > 1) {
                Text(
                    text = "${state.currentSectionIndex + 1}/${state.totalSections}",
                    fontFamily = UiSans,
                    fontSize = 10.sp,
                    color = TextMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(AccentBlue.copy(alpha = 0.18f))
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Jeda" else "Putar",
                    tint = AccentBlue,
                    modifier = Modifier.size(17.dp)
                )
            }
            if (onNextSection != null && state.totalSections > 1) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onNextSection),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Berikutnya",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismissStop),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Hentikan",
                    tint = TextMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(BorderSubtle)
        ) {
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .background(AccentBlue)
                )
            }
        }
    }
}

@Composable
private fun MusicTrackCoverThumb(
    contentUri: String,
    size: Dp,
    cornerRadius: Dp,
    fallbackIconSize: Dp
) {
    val context = LocalContext.current
    val maxPx = remember(size) { (size.value * 3f).toInt().coerceIn(96, 192) }
    val thumb by produceState<ImageBitmap?>(initialValue = null, key1 = contentUri, key2 = maxPx) {
        value = if (contentUri.isBlank()) {
            null
        } else {
            LocalMusicRepository.loadAlbumArtThumbnail(context, contentUri, maxPx)?.asImageBitmap()
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(AccentBlue.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = AccentBlue,
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicLibrarySheet(
    tracks: List<LocalMusicTrack>,
    folders: List<String> = emptyList(),
    isLoading: Boolean,
    needsPermission: Boolean,
    linkedFolderName: String?,
    onDismiss: () -> Unit,
    onPickMusicFolder: (Uri) -> Unit,
    onRefreshLibrary: () -> Unit,
    onUnlinkMusicFolder: () -> Unit,
    onPlayTrack: (tracks: List<LocalMusicTrack>, startIndex: Int, shuffle: Boolean) -> Unit,
    onPickedUris: (List<Uri>) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember(folders) { mutableStateOf<String?>(null) }
    val folderCounts = remember(tracks, folders) {
        val map = LinkedHashMap<String, Int>()
        folders.forEach { map[it] = 0 }
        tracks.forEach { tr ->
            if (tr.folderName.isNotBlank()) {
                map[tr.folderName] = (map[tr.folderName] ?: 0) + 1
            }
        }
        map
    }
    val folderScopedTracks = remember(tracks, selectedFolder) {
        val active = selectedFolder
        if (active == null) tracks else tracks.filter { it.folderName.equals(active, ignoreCase = true) }
    }
    val filteredTracks = remember(folderScopedTracks, searchQuery) {
        LocalMusicSearchHelpers.filterTracks(folderScopedTracks, searchQuery)
    }
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onPickMusicFolder(uri)
        }
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickedUris(uris)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Musik Lokal",
                        fontFamily = UiSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Putar gratis & offline tanpa menyalin file ke memori app",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable { audioPickerLauncher.launch(arrayOf("audio/*")) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Pilih File",
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = AccentBlue
                        )
                    }
                }
            }

            if (needsPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pilih folder musik Anda (misalnya folder Music) agar Rem hanya memindai lagu (.mp3, .flac, .m4a, .wav, .ogg, .aac, .opus) di folder tersebut beserta subfoldernya — rekaman suara di folder lain tidak akan ikut terbaca.",
                        fontFamily = UiSans,
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentBlue)
                            .clickable { folderPickerLauncher.launch(null) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Pilih Folder Musik",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Folder: ${linkedFolderName ?: "Folder Musik"}",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Muat ulang folder musik",
                        tint = AccentBlue,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onRefreshLibrary)
                    )
                    Text(
                        text = "Ganti",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccentBlue,
                        modifier = Modifier.clickable { folderPickerLauncher.launch(null) }
                    )
                    Text(
                        text = "Putus",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted,
                        modifier = Modifier.clickable(onClick = onUnlinkMusicFolder)
                    )
                }

                if (folderCounts.isNotEmpty()) {
                    val folderEntries = remember(folderCounts) { folderCounts.entries.toList() }
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "__all__") {
                            val active = selectedFolder == null
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) AccentBlue.copy(alpha = 0.16f) else SecondarySurface)
                                    .border(
                                        1.dp,
                                        if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { selectedFolder = null }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Semua (${tracks.size})",
                                    fontFamily = UiSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) AccentBlue else TextPrimary
                                )
                            }
                        }
                        items(items = folderEntries, key = { it.key }) { (folderName, count) ->
                            val active = selectedFolder == folderName
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) AccentBlue.copy(alpha = 0.16f) else SecondarySurface)
                                    .border(
                                        1.dp,
                                        if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable {
                                        selectedFolder = if (active) null else folderName
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "$folderName ($count)",
                                    fontFamily = UiSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) AccentBlue else TextPrimary
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Cari judul, artis, atau folder...",
                                fontFamily = UiSans,
                                fontSize = 13.sp,
                                color = TextSubtle
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = UiSans,
                                fontSize = 13.sp,
                                color = TextPrimary
                            ),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Hapus pencarian",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }

                if (filteredTracks.isNotEmpty()) {
                    val shuffleLabel = selectedFolder?.let {
                        "Putar Acak $it (${filteredTracks.size} lagu)"
                    } ?: "Putar Acak (${filteredTracks.size} lagu)"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentBlue.copy(alpha = 0.14f))
                            .border(1.dp, AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable {
                                onPlayTrack(filteredTracks, 0, true)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shuffle,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = shuffleLabel,
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = AccentBlue,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp
                            )
                        }
                    }

                    filteredTracks.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MusicNote,
                                contentDescription = null,
                                tint = TextSubtle,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = when {
                                    tracks.isEmpty() -> "Tidak ada file musik (MP3/FLAC/M4A/WAV/OGG) ditemukan di folder ini"
                                    selectedFolder != null && searchQuery.isBlank() -> "Folder \"$selectedFolder\" masih kosong"
                                    else -> "Tidak ada lagu yang cocok dengan '$searchQuery'"
                                },
                                fontFamily = UiSans,
                                fontSize = 12.5.sp,
                                color = TextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            itemsIndexed(
                                items = filteredTracks,
                                key = { _, item -> item.contentUri }
                            ) { index, track ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SecondarySurface)
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onPlayTrack(filteredTracks, index, false)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MusicTrackCoverThumb(
                                        contentUri = track.contentUri,
                                        size = 42.dp,
                                        cornerRadius = 10.dp,
                                        fallbackIconSize = 20.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            fontFamily = UiSans,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val artistLabel = track.artist.ifBlank { "Artis Tidak Diketahui" }
                                        val folderLabel = if (selectedFolder == null && track.folderName.isNotBlank()) {
                                            " · ${track.folderName}"
                                        } else {
                                            ""
                                        }
                                        val durLabel = if (track.durationMs > 0L) {
                                            " · ${DocumentSpeechPlanner.formatDurationLabel(track.durationMs)}"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "$artistLabel$folderLabel$durLabel",
                                            fontFamily = UiSans,
                                            fontSize = 11.sp,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Putar",
                                        tint = AccentBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

