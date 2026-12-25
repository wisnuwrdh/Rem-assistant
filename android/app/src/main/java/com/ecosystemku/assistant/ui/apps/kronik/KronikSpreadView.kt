package com.ecosystemku.assistant.ui.apps.kronik

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.KronikEntryEntity

internal val KronikGold = Color(0xFFC8A050)
internal val KronikGoldBright = Color(0xFFC9A84C)

@Composable
internal fun KronikStudioTopBar(
    theme: KronikBookTheme,
    chapterCount: Int,
    entryCount: Int,
    onClose: () -> Unit,
    onOpenCoverPicker: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onClose() }
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Kembali",
                tint = theme.studioInk.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Apps",
                fontFamily = FontFamily.Serif,
                fontSize = 13.5.sp,
                letterSpacing = 1.sp,
                color = theme.studioInk.copy(alpha = 0.85f)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (chapterCount > 1) {
                    "${chapterCount} BAB · ${entryCount} HAL"
                } else {
                    "${entryCount} LEMBARAN"
                },
                fontFamily = FontFamily.Serif,
                fontSize = 10.sp,
                letterSpacing = 1.8.sp,
                color = theme.studioInkMuted.copy(alpha = 0.85f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (theme.isLightStudio) Color.White.copy(alpha = 0.72f)
                        else Color.Black.copy(alpha = 0.34f)
                    )
                    .border(
                        1.dp,
                        theme.studioInk.copy(alpha = 0.22f),
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { onOpenCoverPicker() }
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Palette,
                    contentDescription = "Ganti Cover",
                    tint = theme.studioInk,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Cover",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.studioInk
                )
            }
        }
    }
}

@Composable
internal fun KronikBookStage(
    activeTheme: KronikBookTheme,
    coverConfig: KronikCoverConfig,
    chapters: List<KronikChapter>,
    totalChapterCount: Int,
    totalPageCount: Int,
    hasOlderQuarters: Boolean,
    isCoverPhase: Boolean,
    isCoverFlipping: Boolean,
    showSettingsMenu: Boolean,
    selectMode: Boolean,
    selectedIds: Set<String>,
    onClose: () -> Unit,
    onOpenCoverPicker: () -> Unit,
    onOpenCoverPickerFromSpread: () -> Unit,
    onOpenBook: () -> Unit,
    onCloseBook: () -> Unit,
    onToggleSettings: () -> Unit,
    onToggleSelectMode: () -> Unit,
    onToggleSelectItem: (String) -> Unit,
    onDeleteSelected: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onNewEntry: () -> Unit,
    onLoadMoreQuarters: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val bookWidth = minOf(310.dp, maxWidth * 0.86f)
        val bookHeight = minOf(430.dp, (maxHeight - 116.dp).coerceAtLeast(260.dp))

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar tombol kembali ke Apps Hub + info + tombol Ganti Cover
            KronikStudioTopBar(
                theme = activeTheme,
                chapterCount = totalChapterCount,
                entryCount = totalPageCount,
                onClose = onClose,
                onOpenCoverPicker = onOpenCoverPicker
            )

            Spacer(modifier = Modifier.weight(1f))

            // Book container (Cover + Spread)
            Box(
                modifier = Modifier
                    .size(width = bookWidth, height = bookHeight)
                    .shadow(28.dp, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (isCoverPhase) {
                    KronikBookCover(
                        config = coverConfig,
                        entryCount = totalPageCount,
                        chapterCount = totalChapterCount,
                        isFlipping = isCoverFlipping,
                        onOpen = onOpenBook,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    KronikBookSpread(
                        theme = activeTheme,
                        chapters = chapters,
                        hasOlderQuarters = hasOlderQuarters,
                        showSettingsMenu = showSettingsMenu,
                        selectMode = selectMode,
                        selectedIds = selectedIds,
                        onToggleSettings = onToggleSettings,
                        onOpenCoverPicker = onOpenCoverPickerFromSpread,
                        onToggleSelectMode = onToggleSelectMode,
                        onToggleSelectItem = onToggleSelectItem,
                        onDeleteSelected = onDeleteSelected,
                        onExport = onExport,
                        onImport = onImport,
                        onOpenEntry = onOpenEntry,
                        onTogglePin = onTogglePin,
                        onNewEntry = onNewEntry,
                        onLoadMoreQuarters = onLoadMoreQuarters,
                        onSwipeCloseBook = onCloseBook,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isCoverPhase) {
                Text(
                    text = "KETUK / GESER UNTUK MEMBUKA",
                    fontFamily = if (activeTheme.useSerifFont) FontFamily.Serif else FontFamily.SansSerif,
                    fontSize = 10.5.sp,
                    letterSpacing = 2.6.sp,
                    color = activeTheme.studioInkMuted.copy(alpha = 0.82f)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onCloseBook() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null,
                        tint = activeTheme.studioInk.copy(alpha = 0.78f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "KEMBALI KE COVER",
                        fontFamily = if (activeTheme.useSerifFont) FontFamily.Serif else FontFamily.SansSerif,
                        fontSize = 10.5.sp,
                        letterSpacing = 2.2.sp,
                        color = activeTheme.studioInk.copy(alpha = 0.78f)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun KronikBookCover(
    config: KronikCoverConfig,
    entryCount: Int,
    chapterCount: Int,
    isFlipping: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = config.theme
    val rotation by animateFloatAsState(
        targetValue = if (isFlipping) -155f else 0f,
        animationSpec = tween(durationMillis = 520),
        label = "bookCoverRotate"
    )
    var dragAccum by remember { mutableStateOf(0f) }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                    onDragEnd = {
                        if (dragAccum < -45f) onOpen()
                    }
                )
            }
            .clickable { onOpen() }
    ) {
        // Stack kertas di belakang cover (kelihatan saat cover terangkat)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 22.dp)
                .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                .background(Brush.verticalGradient(listOf(theme.paperLight, theme.paperDark)))
        )

        // Tepian halaman di sebelah kanan
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(vertical = 4.dp)
                .width(12.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                .background(Brush.horizontalGradient(theme.pageEdgeColors))
        )

        // Spine buku di kiri
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(24.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp))
                .background(Brush.horizontalGradient(theme.spineColors))
                .border(1.dp, theme.spineBorder, RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "KRONIK",
                fontFamily = if (theme.useSerifFont) FontFamily.Serif else FontFamily.SansSerif,
                fontSize = 8.5.sp,
                letterSpacing = 2.4.sp,
                color = if (theme.isLightStudio || theme == KronikBookTheme.ORBIT || theme == KronikBookTheme.BAUHAUS || theme == KronikBookTheme.HIGHLIGHTER || theme == KronikBookTheme.DUNE || theme == KronikBookTheme.SISYPHUS) {
                    theme.inkLight
                } else {
                    Color.White.copy(alpha = 0.42f)
                },
                modifier = Modifier.graphicsLayer { rotationZ = -90f }
            )
        }

        // Cover depan dengan animasi putar 3D
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 22.dp, end = 6.dp)
                .graphicsLayer {
                    rotationY = rotation
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    cameraDistance = 14f * density
                }
                .clip(RoundedCornerShape(topEnd = 9.dp, bottomEnd = 9.dp))
                .background(Brush.linearGradient(colors = theme.coverColors))
                .border(1.dp, theme.coverBorder, RoundedCornerShape(topEnd = 9.dp, bottomEnd = 9.dp)),
            contentAlignment = Alignment.Center
        ) {
            KronikThemedCoverFace(
                config = config,
                entryCount = entryCount,
                chapterCount = chapterCount,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KronikBookSpread(
    theme: KronikBookTheme,
    chapters: List<KronikChapter>,
    hasOlderQuarters: Boolean,
    showSettingsMenu: Boolean,
    selectMode: Boolean,
    selectedIds: Set<String>,
    onToggleSettings: () -> Unit,
    onOpenCoverPicker: () -> Unit,
    onToggleSelectMode: () -> Unit,
    onToggleSelectItem: (String) -> Unit,
    onDeleteSelected: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onNewEntry: () -> Unit,
    onLoadMoreQuarters: () -> Unit,
    onSwipeCloseBook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var confirmBatchDelete by remember(selectedIds.size, selectMode) { mutableStateOf(false) }
    var dragAccum by remember { mutableStateOf(0f) }
    val latestChapterKey = chapters.lastOrNull()?.key
    var expandedChapterKeys by remember(latestChapterKey) {
        mutableStateOf(latestChapterKey?.let(::setOf).orEmpty())
    }
    val listState = rememberLazyListState()
    val paperFont = if (theme.useSerifFont) FontFamily.Serif else FontFamily.SansSerif

    LaunchedEffect(latestChapterKey) {
        if (chapters.size > 1 && latestChapterKey != null) {
            listState.scrollToItem((chapters.size - 1).coerceAtLeast(0))
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                    onDragEnd = {
                        if (dragAccum > 65f) onSwipeCloseBook()
                        else if (dragAccum < -65f) onNewEntry()
                    }
                )
            }
    ) {
        // Cover strip di kiri (mengikuti tema cover aktif)
        Box(
            modifier = Modifier
                .width(20.dp)
                .fillMaxHeight()
                .background(Brush.verticalGradient(theme.spineColors))
        )

        // Kertas Daftar Isi mengikuti tema aktif
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Brush.verticalGradient(listOf(theme.paperLight, theme.paperDark)))
                .drawBehind {
                    drawKronikPaperBackground(
                        theme = theme,
                        lineStepPx = 28.dp.toPx(),
                        topOffsetPx = 54.dp.toPx(),
                        marginXPx = 34.dp.toPx(),
                        spineShadowWidthPx = 16.dp.toPx(),
                        cornerSizePx = 18.dp.toPx()
                    )
                }
        ) {
            val contentStartPad = if (theme.paperMarginColor.alpha > 0f) 44.dp else 18.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = contentStartPad, end = 14.dp, top = 16.dp, bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = "Daftar Isi",
                            fontFamily = paperFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            letterSpacing = 0.6.sp,
                            color = theme.inkColor
                        )
                        Text(
                            text = "CATATAN HARIAN",
                            fontFamily = paperFont,
                            fontSize = 9.sp,
                            letterSpacing = 2.4.sp,
                            color = theme.inkLight
                        )
                    }

                    Icon(
                        imageVector = Icons.Outlined.MoreHoriz,
                        contentDescription = "Pengaturan Daftar Isi",
                        tint = if (showSettingsMenu) theme.inkColor else theme.inkMid,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onToggleSettings() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(theme.paperAccent.copy(alpha = 0.35f), Color.Transparent)
                            )
                        )
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (showSettingsMenu) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(theme.paperLight)
                            .border(1.dp, theme.chapterBorder, RoundedCornerShape(6.dp))
                    ) {
                        SpreadMenuItem(
                            icon = Icons.Outlined.Palette,
                            label = "Ganti Cover & Kertas",
                            tint = theme.paperAccent,
                            fontFamily = paperFont,
                            onClick = onOpenCoverPicker
                        )
                        HorizontalDivider(thickness = 1.dp, color = theme.chapterBorder.copy(alpha = 0.45f))
                        SpreadMenuItem(
                            icon = Icons.Outlined.CheckBox,
                            label = if (selectMode) "Mode Pilih: Aktif" else "Pilih Lembaran",
                            tint = if (selectMode) theme.paperAccent else theme.inkColor,
                            fontFamily = paperFont,
                            onClick = onToggleSelectMode
                        )
                        if (selectMode) {
                            SpreadMenuItem(
                                icon = Icons.Outlined.Close,
                                label = if (confirmBatchDelete) "Yakin hapus ${selectedIds.size} lembaran?" else "Hapus Dipilih (${selectedIds.size})",
                                tint = Color(0xFFB3261E),
                                fontFamily = paperFont,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
                                        if (!confirmBatchDelete) confirmBatchDelete = true
                                        else {
                                            confirmBatchDelete = false
                                            onDeleteSelected()
                                        }
                                    }
                                }
                            )
                        } else {
                            HorizontalDivider(thickness = 1.dp, color = theme.chapterBorder.copy(alpha = 0.45f))
                            SpreadMenuItem(icon = Icons.Outlined.FileUpload, label = "Export Data (JSON)", tint = theme.inkColor, fontFamily = paperFont, onClick = onExport)
                            SpreadMenuItem(icon = Icons.Outlined.FileDownload, label = "Import Data (JSON)", tint = theme.inkColor, fontFamily = paperFont, onClick = onImport)
                        }
                    }
                }

                if (chapters.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            KronikFourPointStar(color = theme.inkLight, modifier = Modifier.size(12.dp))
                            Text(
                                text = "Belum ada lembaran.\nKetuk tombol di bawah untuk mulai",
                                fontFamily = paperFont,
                                fontStyle = FontStyle.Italic,
                                fontSize = 11.5.sp,
                                lineHeight = 19.sp,
                                color = theme.inkMid,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp)
                    ) {
                        chapters.forEach { chapter ->
                            val isExpanded = chapter.key in expandedChapterKeys
                            item(key = "chapter_${chapter.key}") {
                                KronikChapterHeaderRow(
                                    theme = theme,
                                    chapter = chapter,
                                    isExpanded = isExpanded,
                                    onToggle = {
                                        expandedChapterKeys = if (isExpanded) {
                                            expandedChapterKeys - chapter.key
                                        } else {
                                            expandedChapterKeys + chapter.key
                                        }
                                    }
                                )
                            }
                            if (isExpanded) {
                                itemsIndexed(chapter.entries, key = { _, item -> item.id }) { idx, entry ->
                                    KronikSpreadEntryRow(
                                        theme = theme,
                                        entry = entry,
                                        pageNumber = chapter.startPageNumber + idx,
                                        selectMode = selectMode,
                                        isSelected = entry.id in selectedIds,
                                        onClick = {
                                            if (selectMode) onToggleSelectItem(entry.id)
                                            else onOpenEntry(entry.id)
                                        },
                                        onLongClick = {
                                            if (!selectMode) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onTogglePin(entry.id)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        if (hasOlderQuarters) {
                            item(key = "load_more_quarters") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp, bottom = 2.dp)
                                        .defaultMinSize(minHeight = 40.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(theme.chapterBg.copy(alpha = 0.5f))
                                        .border(0.8.dp, theme.chapterBorder, RoundedCornerShape(6.dp))
                                        .clickable(onClick = onLoadMoreQuarters)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Muat bab lebih lama",
                                        fontFamily = paperFont,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.5.sp,
                                        color = theme.paperAccent
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(theme.chapterBg)
                        .border(1.dp, theme.chapterBorder, RoundedCornerShape(6.dp))
                        .clickable { onNewEntry() }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KronikFourPointStar(
                        color = theme.paperAccent,
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "+ Lembaran Baru",
                        fontFamily = paperFont,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = theme.paperAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun KronikChapterHeaderRow(
    theme: KronikBookTheme,
    chapter: KronikChapter,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    val paperFont = if (theme.useSerifFont) FontFamily.Serif else FontFamily.SansSerif
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(if (isExpanded) theme.chapterBg else theme.chapterBg.copy(alpha = 0.45f))
                .border(0.8.dp, theme.chapterBorder, RoundedCornerShape(5.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isExpanded) "▾" else "▸",
                fontFamily = paperFont,
                fontSize = 11.sp,
                color = theme.paperAccent,
                modifier = Modifier.width(14.dp)
            )
            Text(
                text = "Bab ${chapter.romanNumeral}",
                fontFamily = paperFont,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = theme.inkColor
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "· ${chapter.periodLabel}",
                fontFamily = paperFont,
                fontStyle = FontStyle.Italic,
                fontSize = 10.sp,
                color = theme.inkMid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${chapter.entries.size}",
                fontFamily = paperFont,
                fontSize = 10.sp,
                color = theme.inkLight
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KronikSpreadEntryRow(
    theme: KronikBookTheme,
    entry: KronikEntryEntity,
    pageNumber: Int,
    selectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val mood = KronikMood.fromStatus(entry.moodStatus)
    val paperFont = if (theme.useSerifFont) FontFamily.Serif else FontFamily.SansSerif
    val rowBg = if (entry.pinned) theme.chapterBg.copy(alpha = 0.55f) else Color.Transparent

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(rowBg)
                .then(
                    if (mood != null) {
                        Modifier.drawBehind {
                            drawRect(
                                color = Color(mood.tocAccentHex),
                                size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)
                            )
                        }
                    } else Modifier
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(vertical = 7.dp, horizontal = if (mood != null) 7.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectMode) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (isSelected) theme.chapterBg else Color.Transparent)
                        .border(1.dp, theme.chapterBorder, RoundedCornerShape(3.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Dipilih",
                            tint = theme.paperAccent,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }

            Text(
                text = "$pageNumber",
                fontFamily = paperFont,
                fontStyle = FontStyle.Italic,
                fontSize = 10.sp,
                color = theme.inkLight,
                maxLines = 1,
                modifier = Modifier
                    .defaultMinSize(minWidth = 24.dp)
                    .padding(end = 4.dp)
            )

            Text(
                text = entry.title.ifBlank { "(tanpa judul)" },
                fontFamily = paperFont,
                fontSize = 12.sp,
                color = theme.inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = KronikHelpers.formatShortIdDate(entry.date),
                fontFamily = paperFont,
                fontStyle = FontStyle.Italic,
                fontSize = 9.5.sp,
                color = theme.inkLight
            )

            if (entry.pinned) {
                Text(
                    text = "📌",
                    fontSize = 10.sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            if (mood != null) {
                KronikMoodIcon(
                    mood = mood,
                    tint = theme.paperAccent.copy(alpha = 0.85f),
                    modifier = Modifier
                        .padding(start = 5.dp)
                        .size(13.dp)
                )
            }
        }
        HorizontalDivider(thickness = 0.6.dp, color = theme.paperPatternColor)
    }
}

@Composable
internal fun KronikFourPointStar(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = size.width / 2f
        val ry = size.height / 2f
        val pinch = 0.22f
        val p = Path().apply {
            moveTo(cx, 0f)
            quadraticTo(cx + rx * pinch, cy - ry * pinch, size.width, cy)
            quadraticTo(cx + rx * pinch, cy + ry * pinch, cx, size.height)
            quadraticTo(cx - rx * pinch, cy + ry * pinch, 0f, cy)
            quadraticTo(cx - rx * pinch, cy - ry * pinch, cx, 0f)
            close()
        }
        drawPath(p, color = color)
    }
}

@Composable
private fun KronikFourPointStarRow(
    color: Color,
    starSize: androidx.compose.ui.unit.Dp,
    spacing: androidx.compose.ui.unit.Dp
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) {
            KronikFourPointStar(color = color, modifier = Modifier.size(starSize))
        }
    }
}

@Composable
private fun SpreadMenuItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    fontFamily: FontFamily = FontFamily.Serif,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Text(label, fontFamily = fontFamily, fontSize = 11.5.sp, color = tint)
    }
}
