package com.ecosystemku.assistant.ui.apps.kronik

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.network.KronikMoodDetectResult
import com.ecosystemku.assistant.ui.apps.SafFileIo
import com.ecosystemku.assistant.ui.components.LocalRemToast
import com.ecosystemku.assistant.ui.components.RemDatePickerDialog
import com.ecosystemku.assistant.ui.theme.isEcosystemLightTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private val KronikGold = Color(0xFFC8A050)
private val KronikGoldBright = Color(0xFFC9A84C)

private enum class KronikPhase {
    COVER,
    SPREAD,
    EDITOR
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun KronikScreen(
    entries: List<KronikEntryEntity>,
    actions: KronikActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    defaultOwnerName: String = KronikCoverConfig.DEFAULT_OWNER
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val remToast = LocalRemToast.current

    var coverConfig by remember {
        mutableStateOf(KronikCoverStore.load(context, defaultOwnerName))
    }
    val activeTheme = coverConfig.theme

    var phase by rememberSaveable { mutableStateOf(KronikPhase.COVER) }
    var isCoverFlipping by remember { mutableStateOf(false) }
    var currentEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var flipDirection by remember { mutableIntStateOf(1) } // 1 = forward, -1 = backward

    var showSettingsMenu by remember { mutableStateOf(false) }
    var showCoverPicker by remember { mutableStateOf(false) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    var showMoodSheet by remember { mutableStateOf(false) }
    var isDetectingMood by remember { mutableStateOf(false) }
    var aiMoodHint by remember { mutableStateOf("") }
    var aiSuggestedMood by remember { mutableStateOf<KronikMood?>(null) }

    // Sync Android status bar & navigation bar icon contrast with active screen surface
    val useLightSystemBars = (phase == KronikPhase.EDITOR) || activeTheme.isLightStudio
    DisposableEffect(view, useLightSystemBars) {
        if (!view.isInEditMode) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = useLightSystemBars
                controller.isAppearanceLightNavigationBars = useLightSystemBars
            }
        }
        onDispose {
            if (!view.isInEditMode) {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = isEcosystemLightTheme
                    controller.isAppearanceLightNavigationBars = isEcosystemLightTheme
                }
            }
        }
    }

    // Android Back button navigation inside Kronik
    BackHandler {
        when {
            showCoverPicker -> showCoverPicker = false
            showMoodSheet -> showMoodSheet = false
            phase == KronikPhase.EDITOR -> phase = KronikPhase.SPREAD
            phase == KronikPhase.SPREAD -> {
                isCoverFlipping = false
                showSettingsMenu = false
                selectMode = false
                selectedIds = emptySet()
                phase = KronikPhase.COVER
            }
            else -> onClose()
        }
    }

    // SAF Export JSON
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val jsonStr = try {
                    actions.onExportJson()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    remToast?.warning("Gagal mengekspor data Kronik")
                    return@launch
                }
                SafFileIo.writeUtf8(context, uri, jsonStr)
                    .onSuccess {
                        remToast?.success("Backup Kronik berhasil disimpan")
                    }.onFailure {
                        remToast?.warning("Gagal mengekspor data Kronik")
                    }
            }
        }
    }

    // SAF Import JSON
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = SafFileIo.readUtf8(context, uri).getOrElse {
                    remToast?.warning("Gagal impor: format file tidak valid")
                    return@launch
                }
                try {
                    val importedCount = actions.onImportJson(raw)
                    remToast?.success("$importedCount lembaran Kronik berhasil diimpor")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    remToast?.warning("Gagal impor: format file tidak valid")
                }
            }
        }
    }

    fun triggerOpenBook() {
        if (isCoverFlipping || phase != KronikPhase.COVER) return
        isCoverFlipping = true
        scope.launch {
            delay(520)
            phase = KronikPhase.SPREAD
            isCoverFlipping = false
        }
    }

    fun triggerCloseBook() {
        showSettingsMenu = false
        selectMode = false
        selectedIds = emptySet()
        phase = KronikPhase.COVER
    }

    val chapters = remember(entries) { KronikHelpers.groupEntriesIntoChapters(entries) }
    val orderedEntries = remember(chapters) { chapters.flatMap { it.entries } }

    fun openEditorFor(entryId: String?) {
        scope.launch {
            val targetId = when {
                entryId != null -> entryId
                orderedEntries.isNotEmpty() -> orderedEntries.last().id
                else -> actions.onCreateEntry().id
            }
            currentEntryId = targetId
            flipDirection = 1
            phase = KronikPhase.EDITOR
        }
    }

    fun createNewEntryAndOpen() {
        scope.launch {
            val created = actions.onCreateEntry()
            currentEntryId = created.id
            flipDirection = 1
            phase = KronikPhase.EDITOR
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(activeTheme.studioTop, activeTheme.studioBottom)
                )
            )
            .imePadding()
    ) {
        // Ambient studio accent glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            activeTheme.studioAccent.copy(alpha = if (activeTheme.isLightStudio) 0.14f else 0.10f),
                            Color.Transparent
                        ),
                        radius = 900f
                    )
                )
        )

        if (phase != KronikPhase.EDITOR) {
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
                                tint = activeTheme.studioInk.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Apps",
                                fontFamily = FontFamily.Serif,
                                fontSize = 13.5.sp,
                                letterSpacing = 1.sp,
                                color = activeTheme.studioInk.copy(alpha = 0.85f)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (chapters.size > 1) {
                                    "${chapters.size} BAB · ${entries.size} HAL"
                                } else {
                                    "${entries.size} LEMBARAN"
                                },
                                fontFamily = FontFamily.Serif,
                                fontSize = 10.sp,
                                letterSpacing = 1.8.sp,
                                color = activeTheme.studioInkMuted.copy(alpha = 0.85f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (activeTheme.isLightStudio) Color.White.copy(alpha = 0.72f)
                                        else Color.Black.copy(alpha = 0.34f)
                                    )
                                    .border(
                                        1.dp,
                                        activeTheme.studioInk.copy(alpha = 0.22f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { showCoverPicker = true }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Palette,
                                    contentDescription = "Ganti Cover",
                                    tint = activeTheme.studioInk,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Cover",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = activeTheme.studioInk
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Book container (Cover + Spread)
                    Box(
                        modifier = Modifier
                            .size(width = bookWidth, height = bookHeight)
                            .shadow(28.dp, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (phase == KronikPhase.COVER) {
                            KronikBookCover(
                                config = coverConfig,
                                entryCount = entries.size,
                                chapterCount = chapters.size,
                                isFlipping = isCoverFlipping,
                                onOpen = ::triggerOpenBook,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            KronikBookSpread(
                                theme = activeTheme,
                                chapters = chapters,
                                showSettingsMenu = showSettingsMenu,
                                selectMode = selectMode,
                                selectedIds = selectedIds,
                                onToggleSettings = {
                                    showSettingsMenu = !showSettingsMenu
                                    if (!showSettingsMenu && selectMode) {
                                        selectMode = false
                                        selectedIds = emptySet()
                                    }
                                },
                                onOpenCoverPicker = {
                                    showSettingsMenu = false
                                    showCoverPicker = true
                                },
                                onToggleSelectMode = {
                                    selectMode = !selectMode
                                    selectedIds = emptySet()
                                },
                                onToggleSelectItem = { id ->
                                    selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                                },
                                onDeleteSelected = {
                                    if (selectedIds.isNotEmpty()) {
                                        actions.onDeleteEntries(selectedIds)
                                        selectedIds = emptySet()
                                        selectMode = false
                                        showSettingsMenu = false
                                    }
                                },
                                onExport = {
                                    showSettingsMenu = false
                                    exportLauncher.launch("kronik-backup-${KronikHelpers.todayDateStr()}.json")
                                },
                                onImport = {
                                    showSettingsMenu = false
                                    importLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                onOpenEntry = { id -> openEditorFor(id) },
                                onTogglePin = { id -> actions.onTogglePin(id) },
                                onNewEntry = { createNewEntryAndOpen() },
                                onSwipeCloseBook = ::triggerCloseBook,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (phase == KronikPhase.COVER) {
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
                                .clickable { triggerCloseBook() }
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
        } else {
            val activeIndex = orderedEntries.indexOfFirst { it.id == currentEntryId }.let { idx ->
                if (idx >= 0) idx else orderedEntries.lastIndex.coerceAtLeast(0)
            }
            val activeEntry = orderedEntries.getOrNull(activeIndex)

            if (activeEntry == null) {
                LaunchedEffect(Unit) { phase = KronikPhase.SPREAD }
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

                    KronikJournalPageEditor(
                        theme = activeTheme,
                        entry = entryForPage,
                        entryNumber = pageIdx + 1,
                        totalEntries = orderedEntries.size.coerceAtLeast(1),
                        onBackToSpread = { phase = KronikPhase.SPREAD },
                        onArchive = {
                            val nextFallback = orderedEntries.getOrNull(pageIdx + 1)?.id
                                ?: orderedEntries.getOrNull(pageIdx - 1)?.id
                            actions.onArchiveEntry(entryForPage.id)
                            if (nextFallback != null && orderedEntries.size > 1) {
                                flipDirection = -1
                                currentEntryId = nextFallback
                            } else {
                                phase = KronikPhase.SPREAD
                            }
                        },
                        onNewEntry = ::createNewEntryAndOpen,
                        onOpenMoodPicker = {
                            aiMoodHint = ""
                            aiSuggestedMood = null
                            showMoodSheet = true
                        },
                        onUpdateLive = { t, c, d ->
                            actions.onUpdateEntry(entryForPage.id, t, c, d)
                        },
                        onFlushSave = { t, c, d ->
                            actions.onFlushEntry(entryForPage.id, t, c, d)
                        },
                        onSwipeNext = {
                            if (pageIdx < orderedEntries.lastIndex) {
                                flipDirection = 1
                                currentEntryId = orderedEntries[pageIdx + 1].id
                            }
                        },
                        onSwipePrev = {
                            if (pageIdx > 0) {
                                flipDirection = -1
                                currentEntryId = orderedEntries[pageIdx - 1].id
                            } else {
                                phase = KronikPhase.SPREAD
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (showMoodSheet) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val currentMood = KronikMood.fromStatus(activeEntry.moodStatus)

                    ModalBottomSheet(
                        onDismissRequest = { showMoodSheet = false },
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
                                                    actions.onSetMood(activeEntry.id, mood)
                                                    showMoodSheet = false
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
                                            val text = activeEntry.content.trim()
                                            if (text.length < 10) {
                                                aiMoodHint = "Tulis dulu isi jurnalnya ya..."
                                            } else {
                                                scope.launch {
                                                    isDetectingMood = true
                                                    aiMoodHint = "Menganalisis..."
                                                    when (val res = actions.onDetectMoodAi(text)) {
                                                        is KronikMoodDetectResult.Success -> {
                                                            val matched = KronikMood.fromStatus(res.mood)
                                                            if (matched != null) {
                                                                aiSuggestedMood = matched
                                                                aiMoodHint = "AI menyarankan: ${matched.status} — ketuk ikon untuk konfirmasi"
                                                            } else {
                                                                aiMoodHint = "Mood tidak terdeteksi, pilih manual ya"
                                                            }
                                                        }
                                                        is KronikMoodDetectResult.Failure -> {
                                                            aiMoodHint = res.message
                                                        }
                                                    }
                                                    isDetectingMood = false
                                                }
                                            }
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
                                            actions.onSetMood(activeEntry.id, null)
                                            showMoodSheet = false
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
            }
        }

        if (showCoverPicker) {
            KronikCoverPickerSheet(
                config = coverConfig,
                onUpdateConfig = { next ->
                    coverConfig = next
                    KronikCoverStore.save(context, next)
                },
                onDismiss = { showCoverPicker = false },
                defaultOwnerName = defaultOwnerName
            )
        }
    }
}

@Composable
private fun KronikBookCover(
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
private fun KronikBookSpread(
    theme: KronikBookTheme,
    chapters: List<KronikChapter>,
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

    LaunchedEffect(latestChapterKey, chapters.size) {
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
                modifier = Modifier.width(22.dp)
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
private fun KronikFourPointStar(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KronikJournalPageEditor(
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
            // Topbar editor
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
                        .clickable {
                            onFlushSave(titleText, contentText, dateText)
                            onBackToSpread()
                        }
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
                            .clickable {
                                onFlushSave(titleText, contentText, dateText)
                                onOpenMoodPicker()
                            }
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
                            .clickable {
                                onFlushSave(titleText, contentText, dateText)
                                onNewEntry()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = theme.paperAccent)
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                showPageMenu = !showPageMenu
                                confirmArchive = false
                            },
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
                                .clickable {
                                    if (!confirmArchive) {
                                        confirmArchive = true
                                    } else {
                                        showPageMenu = false
                                        onArchive()
                                    }
                                }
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

            // Quest Log (habits_log)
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
