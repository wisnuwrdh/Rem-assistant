package com.ecosystemku.assistant.ui.apps.kronik

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.KronikHabitLogDto
import com.ecosystemku.assistant.data.network.KronikMoodDetectResult
import com.ecosystemku.assistant.ui.components.RemDatePickerDialog
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KronikJournalPageEditor(
    theme: KronikBookTheme,
    entry: KronikEntryEntity,
    entryNumber: Int,
    totalEntries: Int,
    onBackToSpread: () -> Unit,
    onArchive: () -> Unit,
    onNewEntry: () -> Unit,
    onOpenMoodPicker: () -> Unit,
    onUpdateLive: (title: String?, content: String?, date: String?) -> Unit,
    onFlushSave: (title: String, content: String, date: String) -> Unit,
    onSwipeNext: () -> Unit,
    onSwipePrev: () -> Unit,
    modifier: Modifier = Modifier
) {
    var titleText by remember(entry.id) { mutableStateOf(entry.title) }
    var contentText by remember(entry.id) { mutableStateOf(entry.content) }
    var dateText by remember(entry.id) { mutableStateOf(entry.date) }

    var isTypingIndicator by remember { mutableStateOf(false) }
    var showPageMenu by remember(entry.id) { mutableStateOf(false) }
    var confirmArchive by remember(entry.id) { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showSwipeHint by remember(entry.id) { mutableStateOf(true) }

    val mood = KronikMood.fromStatus(entry.moodStatus)
    val habitLogs = remember(entry.habitsLogJson) { KronikHelpers.parseHabitLogs(entry.habitsLogJson) }
    val paperFont = if (theme.useSerifFont) FontFamily.Serif else FontFamily.SansSerif
    val hasMarginLine = theme.paperMarginColor.alpha > 0f
    val contentStartPad = if (hasMarginLine) 60.dp else 22.dp

    LaunchedEffect(entry.id) {
        delay(2600)
        showSwipeHint = false
    }

    LaunchedEffect(confirmArchive) {
        if (confirmArchive) {
            delay(3000)
            confirmArchive = false
        }
    }

    DisposableEffect(entry.id) {
        onDispose {
            onFlushSave(titleText, contentText, dateText)
        }
    }

    val scrollState = rememberScrollState()
    var dragAccumX by remember { mutableStateOf(0f) }
    var dragAccumY by remember { mutableStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(theme.paperLight, theme.paperDark)))
            .drawBehind {
                drawKronikPaperBackground(
                    theme = theme,
                    lineStepPx = 32.sp.toPx(),
                    topOffsetPx = 112.dp.toPx(),
                    marginXPx = 50.dp.toPx(),
                    spineShadowWidthPx = 20.dp.toPx(),
                    cornerSizePx = 22.dp.toPx()
                )
            }
            .pointerInput(entry.id) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragAccumX = 0f
                        dragAccumY = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        dragAccumX += dragAmount
                        dragAccumY += kotlin.math.abs(change.position.y - change.previousPosition.y)
                    },
                    onDragEnd = {
                        if (kotlin.math.abs(dragAccumX) > 90f && kotlin.math.abs(dragAccumX) > dragAccumY * 1.4f) {
                            onFlushSave(titleText, contentText, dateText)
                            if (dragAccumX < 0f) onSwipeNext() else onSwipePrev()
                        }
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(start = contentStartPad, end = 22.dp, top = 12.dp, bottom = 90.dp)
        ) {
            KronikEditorTopBar(
                theme = theme,
                paperFont = paperFont,
                isTypingIndicator = isTypingIndicator,
                mood = mood,
                entryNumber = entryNumber,
                totalEntries = totalEntries,
                showPageMenu = showPageMenu,
                confirmArchive = confirmArchive,
                onBack = {
                    onFlushSave(titleText, contentText, dateText)
                    onBackToSpread()
                },
                onOpenMoodPicker = {
                    onFlushSave(titleText, contentText, dateText)
                    onOpenMoodPicker()
                },
                onNewEntry = {
                    onFlushSave(titleText, contentText, dateText)
                    onNewEntry()
                },
                onTogglePageMenu = {
                    showPageMenu = !showPageMenu
                    confirmArchive = false
                },
                onArchiveClick = {
                    if (!confirmArchive) {
                        confirmArchive = true
                    } else {
                        showPageMenu = false
                        onArchive()
                    }
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Judul & Tanggal
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (titleText.isEmpty()) {
                        Text(
                            text = "Judul lembaran...",
                            fontFamily = paperFont,
                            fontStyle = FontStyle.Italic,
                            fontSize = 20.sp,
                            color = theme.inkLight
                        )
                    }
                    BasicTextField(
                        value = titleText,
                        onValueChange = {
                            titleText = it
                            isTypingIndicator = true
                            onUpdateLive(it, null, null)
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = paperFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = theme.inkColor
                        ),
                        cursorBrush = SolidColor(theme.paperAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = KronikHelpers.formatShortIdDate(dateText),
                    fontFamily = paperFont,
                    fontStyle = FontStyle.Italic,
                    fontSize = 12.sp,
                    letterSpacing = 0.6.sp,
                    color = theme.inkMid,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { showDatePicker = true }
                        .padding(vertical = 4.dp)
                )

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 1.dp, color = theme.chapterBorder)
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Area tulis isi jurnal
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 380.dp)
            ) {
                if (contentText.isEmpty()) {
                    Text(
                        text = "Tulis sesuatu...",
                        fontFamily = paperFont,
                        fontStyle = FontStyle.Italic,
                        fontSize = 15.sp,
                        lineHeight = 32.sp,
                        color = theme.inkLight
                    )
                }
                BasicTextField(
                    value = contentText,
                    onValueChange = {
                        contentText = it
                        isTypingIndicator = true
                        onUpdateLive(null, it, null)
                    },
                    textStyle = TextStyle(
                        fontFamily = paperFont,
                        fontSize = 15.sp,
                        lineHeight = 32.sp,
                        letterSpacing = 0.2.sp,
                        color = theme.inkColor
                    ),
                    cursorBrush = SolidColor(theme.paperAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 380.dp)
                )
            }

            KronikQuestLogSection(
                theme = theme,
                paperFont = paperFont,
                habitLogs = habitLogs
            )
        }

        if (showSwipeHint) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = null,
                    tint = theme.inkLight,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = "GESER HALAMAN",
                    fontFamily = paperFont,
                    fontSize = 9.sp,
                    letterSpacing = 2.4.sp,
                    color = theme.inkLight
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = theme.inkLight,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }

    LaunchedEffect(isTypingIndicator) {
        if (isTypingIndicator) {
            delay(900)
            isTypingIndicator = false
        }
    }

    if (showDatePicker) {
        val initDate = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: LocalDate.now()
        RemDatePickerDialog(
            initialDate = initDate,
            title = "Pilih Tanggal",
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                val newDate = picked.toString()
                dateText = newDate
                onUpdateLive(null, null, newDate)
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun KronikEditorTopBar(
    theme: KronikBookTheme,
    paperFont: FontFamily,
    isTypingIndicator: Boolean,
    mood: KronikMood?,
    entryNumber: Int,
    totalEntries: Int,
    showPageMenu: Boolean,
    confirmArchive: Boolean,
    onBack: () -> Unit,
    onOpenMoodPicker: () -> Unit,
    onNewEntry: () -> Unit,
    onTogglePageMenu: () -> Unit,
    onArchiveClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable { onBack() }
                .padding(vertical = 6.dp, horizontal = 6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Kembali ke Daftar Isi",
                tint = theme.inkMid,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Daftar Isi",
                fontFamily = paperFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                letterSpacing = 0.6.sp,
                color = theme.inkMid
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isTypingIndicator) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(theme.paperAccent.copy(alpha = 0.65f))
                )
            }

            // Tombol pilih mood
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(theme.chapterBg)
                    .border(
                        1.dp,
                        if (mood != null) theme.paperAccent.copy(alpha = 0.65f) else theme.chapterBorder,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable { onOpenMoodPicker() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                KronikMoodIcon(
                    mood = mood,
                    tint = if (mood != null) theme.paperAccent else theme.inkMid,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = mood?.status ?: "mood",
                    fontFamily = paperFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (mood != null) theme.inkColor else theme.inkMid
                )
            }

            Text(
                text = "$entryNumber / $totalEntries",
                fontFamily = paperFont,
                fontSize = 10.5.sp,
                letterSpacing = 1.sp,
                color = theme.inkMid
            )

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(theme.chapterBg)
                    .border(1.dp, theme.chapterBorder, CircleShape)
                    .clickable { onNewEntry() },
                contentAlignment = Alignment.Center
            ) {
                Text("+", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = theme.paperAccent)
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onTogglePageMenu() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = "Opsi Lembaran",
                    tint = if (showPageMenu) theme.inkColor else theme.inkMid,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (showPageMenu) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(theme.paperLight)
                .border(1.dp, theme.chapterBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (confirmArchive) "Arsipkan lembaran ini?" else "Opsi lembaran",
                fontFamily = paperFont,
                fontSize = 11.5.sp,
                color = theme.inkColor
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (confirmArchive) Color(0xFFB3261E) else Color(0x1AB3261E)
                        )
                        .clickable { onArchiveClick() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (confirmArchive) "Ya, Arsipkan" else "Arsipkan",
                        fontFamily = paperFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (confirmArchive) Color.White else Color(0xFFB3261E)
                    )
                }
            }
        }
    }
}

@Composable
private fun KronikQuestLogSection(
    theme: KronikBookTheme,
    paperFont: FontFamily,
    habitLogs: List<KronikHabitLogDto>
) {
    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(thickness = 1.dp, color = theme.chapterBorder.copy(alpha = 0.6f))
    Spacer(modifier = Modifier.height(10.dp))

    if (habitLogs.isEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "QUEST LOG",
                fontFamily = paperFont,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.2.sp,
                color = theme.inkLight
            )
            Text(
                text = "Belum ada aktivitas tercatat",
                fontFamily = paperFont,
                fontStyle = FontStyle.Italic,
                fontSize = 11.sp,
                color = theme.inkLight
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "QUEST LOG",
                fontFamily = paperFont,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.4.sp,
                color = theme.inkMid
            )
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 1.dp,
                color = theme.chapterBorder.copy(alpha = 0.5f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            habitLogs.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KronikFourPointStar(
                        color = theme.paperAccent.copy(alpha = 0.75f),
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .size(9.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.habitName,
                            fontFamily = paperFont,
                            fontSize = 12.sp,
                            color = theme.inkColor
                        )
                        if (item.category.isNotBlank()) {
                            Text(
                                text = item.category,
                                fontFamily = paperFont,
                                fontStyle = FontStyle.Italic,
                                fontSize = 10.sp,
                                color = theme.inkLight
                            )
                        }
                    }
                    val timeStr = KronikHelpers.formatTimeFromIso(item.completedAt)
                    if (timeStr.isNotEmpty()) {
                        Text(
                            text = timeStr,
                            fontFamily = paperFont,
                            fontSize = 10.sp,
                            color = theme.inkLight
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KronikMoodSheet(
    entryId: String,
    moodStatus: String?,
    isDetectingMood: Boolean,
    aiMoodHint: String,
    aiSuggestedMood: KronikMood?,
    onSelectMood: (String, KronikMood?) -> Unit,
    onDetectMood: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentMood = KronikMood.fromStatus(moodStatus)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF221609),
        contentColor = KronikGold
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "PILIH SUASANA HATI",
                fontFamily = FontFamily.Serif,
                fontSize = 11.sp,
                letterSpacing = 3.2.sp,
                color = KronikGold.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Grid 4 kolom untuk 7 mood
            KronikMood.entries.chunked(4).forEach { rowMoods ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowMoods.forEach { mood ->
                        val isActive = currentMood == mood || aiSuggestedMood == mood
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isActive) KronikGold.copy(alpha = 0.14f)
                                    else Color.White.copy(alpha = 0.03f)
                                )
                                .border(
                                    1.dp,
                                    if (isActive) KronikGold.copy(alpha = 0.45f)
                                    else KronikGold.copy(alpha = 0.12f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSelectMood(entryId, mood)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            KronikMoodIcon(
                                mood = mood,
                                tint = KronikGoldBright,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = mood.status,
                                fontFamily = FontFamily.Serif,
                                fontSize = 10.sp,
                                color = if (isActive) KronikGold else KronikGold.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(4 - rowMoods.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = KronikGold.copy(alpha = 0.14f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(KronikGold.copy(alpha = 0.10f))
                        .border(1.dp, KronikGold.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                        .clickable(enabled = !isDetectingMood) {
                            onDetectMood()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDetectingMood) {
                        CircularProgressIndicator(
                            color = KronikGold,
                            strokeWidth = 1.8.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = KronikGold.copy(alpha = 0.8f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "DETEKSI MOOD",
                                fontFamily = FontFamily.Serif,
                                fontSize = 10.5.sp,
                                letterSpacing = 1.8.sp,
                                color = KronikGold.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                Text(
                    text = "hapus",
                    fontFamily = FontFamily.Serif,
                    fontSize = 11.5.sp,
                    color = Color(0xFFD87A6A).copy(alpha = 0.75f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            onSelectMood(entryId, null)
                            onDismiss()
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            if (aiMoodHint.isNotEmpty()) {
                Text(
                    text = aiMoodHint,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = 11.sp,
                    color = KronikGold.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
internal fun KronikEditorStage(
    activeTheme: KronikBookTheme,
    orderedEntries: List<KronikEntryEntity>,
    currentEntryId: String?,
    flipDirection: Int,
    actions: KronikActions,
    showMoodSheet: Boolean,
    isDetectingMood: Boolean,
    aiMoodHint: String,
    aiSuggestedMood: KronikMood?,
    onBackToSpread: () -> Unit,
    onSelectEntry: (String, Int) -> Unit,
    onNewEntry: () -> Unit,
    onOpenMoodSheet: () -> Unit,
    onDismissMoodSheet: () -> Unit,
    onDetectStateChange: (Boolean, String, KronikMood?) -> Unit,
    startPageNumber: Int = 1,
    totalPageCount: Int = orderedEntries.size
) {
    val scope = rememberCoroutineScope()
    val activeIndex = orderedEntries.indexOfFirst { it.id == currentEntryId }.let { idx ->
        if (idx >= 0) idx else orderedEntries.lastIndex.coerceAtLeast(0)
    }
    val activeEntry = orderedEntries.getOrNull(activeIndex)

    if (activeEntry == null) {
        LaunchedEffect(Unit) { onBackToSpread() }
    } else {
        AnimatedContent(
            targetState = activeEntry.id,
            transitionSpec = {
                if (flipDirection >= 0) {
                    (slideInHorizontally(tween(300)) { it / 2 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(300)) { -it / 2 } + fadeOut(tween(220)))
                } else {
                    (slideInHorizontally(tween(300)) { -it / 2 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(300)) { it / 2 } + fadeOut(tween(220)))
                }
            },
            label = "kronikPageFlip"
        ) { targetId ->
            val entryForPage = orderedEntries.firstOrNull { it.id == targetId } ?: activeEntry
            val pageIdx = orderedEntries.indexOfFirst { it.id == entryForPage.id }.coerceAtLeast(0)
            val safeStartPage = startPageNumber.coerceAtLeast(1)
            val effectiveTotal = maxOf(totalPageCount, safeStartPage + orderedEntries.size - 1).coerceAtLeast(1)

            KronikJournalPageEditor(
                theme = activeTheme,
                entry = entryForPage,
                entryNumber = safeStartPage + pageIdx,
                totalEntries = effectiveTotal,
                onBackToSpread = onBackToSpread,
                onArchive = {
                    val nextFallback = orderedEntries.getOrNull(pageIdx + 1)?.id
                        ?: orderedEntries.getOrNull(pageIdx - 1)?.id
                    actions.onArchiveEntry(entryForPage.id)
                    if (nextFallback != null && orderedEntries.size > 1) {
                        onSelectEntry(nextFallback, -1)
                    } else {
                        onBackToSpread()
                    }
                },
                onNewEntry = onNewEntry,
                onOpenMoodPicker = onOpenMoodSheet,
                onUpdateLive = { t, c, d ->
                    actions.onUpdateEntry(entryForPage.id, t, c, d)
                },
                onFlushSave = { t, c, d ->
                    actions.onFlushEntry(entryForPage.id, t, c, d)
                },
                onSwipeNext = {
                    if (pageIdx < orderedEntries.lastIndex) {
                        onSelectEntry(orderedEntries[pageIdx + 1].id, 1)
                    }
                },
                onSwipePrev = {
                    if (pageIdx > 0) {
                        onSelectEntry(orderedEntries[pageIdx - 1].id, -1)
                    } else {
                        onBackToSpread()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showMoodSheet) {
            KronikMoodSheet(
                entryId = activeEntry.id,
                moodStatus = activeEntry.moodStatus,
                isDetectingMood = isDetectingMood,
                aiMoodHint = aiMoodHint,
                aiSuggestedMood = aiSuggestedMood,
                onSelectMood = { id, mood -> actions.onSetMood(id, mood) },
                onDetectMood = {
                    val text = activeEntry.content.trim()
                    if (text.length < 10) {
                        onDetectStateChange(false, "Tulis dulu isi jurnalnya ya...", aiSuggestedMood)
                    } else {
                        scope.launch {
                            onDetectStateChange(true, "Menganalisis...", aiSuggestedMood)
                            var nextHint = ""
                            var nextSuggested = aiSuggestedMood
                            when (val res = actions.onDetectMoodAi(text)) {
                                is KronikMoodDetectResult.Success -> {
                                    val matched = KronikMood.fromStatus(res.mood)
                                    if (matched != null) {
                                        nextSuggested = matched
                                        nextHint = "AI menyarankan: ${matched.status} — ketuk ikon untuk konfirmasi"
                                    } else {
                                        nextHint = "Mood tidak terdeteksi, pilih manual ya"
                                    }
                                }
                                is KronikMoodDetectResult.Failure -> {
                                    nextHint = res.message
                                }
                            }
                            onDetectStateChange(false, nextHint, nextSuggested)
                        }
                    }
                },
                onDismiss = onDismissMoodSheet
            )
        }
    }
}
