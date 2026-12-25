package com.ecosystemku.assistant.ui.apps.kronik

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ecosystemku.assistant.ui.apps.SafFileIo
import com.ecosystemku.assistant.ui.components.LocalRemToast
import com.ecosystemku.assistant.ui.theme.isEcosystemLightTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class KronikPhase {
    COVER,
    SPREAD,
    EDITOR
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun KronikScreen(
    windowState: KronikWindowUiState,
    actions: KronikActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    defaultOwnerName: String = KronikCoverConfig.DEFAULT_OWNER,
    onLoadMoreQuarters: () -> Unit = {}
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

    val entries = windowState.entries
    val chapters = remember(entries, windowState.startChapterIndex, windowState.startPageNumber) {
        KronikHelpers.groupEntriesIntoChapters(
            entries = entries,
            startChapterIndex = windowState.startChapterIndex,
            startPageNumber = windowState.startPageNumber
        )
    }
    val orderedEntries = remember(chapters) { chapters.flatMap { it.entries } }
    val globalChapterCount = maxOf(windowState.totalChapters, chapters.size)
    val globalPageCount = maxOf(windowState.totalPages, entries.size)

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
            KronikBookStage(
                activeTheme = activeTheme,
                coverConfig = coverConfig,
                chapters = chapters,
                totalChapterCount = globalChapterCount,
                totalPageCount = globalPageCount,
                hasOlderQuarters = windowState.hasOlderQuarters,
                isCoverPhase = phase == KronikPhase.COVER,
                isCoverFlipping = isCoverFlipping,
                showSettingsMenu = showSettingsMenu,
                selectMode = selectMode,
                selectedIds = selectedIds,
                onClose = onClose,
                onOpenCoverPicker = { showCoverPicker = true },
                onOpenCoverPickerFromSpread = {
                    showSettingsMenu = false
                    showCoverPicker = true
                },
                onOpenBook = ::triggerOpenBook,
                onCloseBook = ::triggerCloseBook,
                onToggleSettings = {
                    showSettingsMenu = !showSettingsMenu
                    if (!showSettingsMenu && selectMode) {
                        selectMode = false
                        selectedIds = emptySet()
                    }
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
                onLoadMoreQuarters = onLoadMoreQuarters
            )
        } else {
            KronikEditorStage(
                activeTheme = activeTheme,
                orderedEntries = orderedEntries,
                currentEntryId = currentEntryId,
                flipDirection = flipDirection,
                actions = actions,
                showMoodSheet = showMoodSheet,
                isDetectingMood = isDetectingMood,
                aiMoodHint = aiMoodHint,
                aiSuggestedMood = aiSuggestedMood,
                onBackToSpread = { phase = KronikPhase.SPREAD },
                onSelectEntry = { id, dir ->
                    flipDirection = dir
                    currentEntryId = id
                },
                onNewEntry = ::createNewEntryAndOpen,
                onOpenMoodSheet = {
                    aiMoodHint = ""
                    aiSuggestedMood = null
                    showMoodSheet = true
                },
                onDismissMoodSheet = { showMoodSheet = false },
                onDetectStateChange = { detecting, hint, suggested ->
                    isDetectingMood = detecting
                    aiMoodHint = hint
                    aiSuggestedMood = suggested
                },
                startPageNumber = windowState.startPageNumber,
                totalPageCount = globalPageCount
            )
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
