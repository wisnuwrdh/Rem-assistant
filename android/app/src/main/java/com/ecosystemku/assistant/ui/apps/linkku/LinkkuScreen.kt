package com.ecosystemku.assistant.ui.apps.linkku

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import com.ecosystemku.assistant.ui.components.RemFloatingToastPill
import com.ecosystemku.assistant.ui.components.RemToastData
import com.ecosystemku.assistant.ui.components.RemToastVariant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import com.ecosystemku.assistant.ui.apps.SafFileIo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkkuScreen(
    uiState: LinkkuUiState,
    actions: LinkkuActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSaveToHookBank: ((LinkkuLinkEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var privateMode by remember { mutableStateOf(false) }
    var currentCategory by remember { mutableStateOf("all") }
    var filterMode by remember { mutableStateOf("all") } // "all" | "recent"
    var searchQuery by remember { mutableStateOf("") }

    var showLinkDialog by remember { mutableStateOf(false) }
    var editingLink by remember { mutableStateOf<LinkkuLinkEntity?>(null) }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCatMgr by remember { mutableStateOf(false) }
    var showPrivCatMgr by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var pinRequest by remember { mutableStateOf<PinDialogRequest?>(null) }
    var bottomSheetLink by remember { mutableStateOf<LinkkuLinkEntity?>(null) }
    var confirmDialog by remember { mutableStateOf<ConfirmDialogData?>(null) }

    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastIsError by remember { mutableStateOf(false) }

    fun showToast(msg: String, isError: Boolean = false) {
        toastMessage = msg
        toastIsError = isError
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2600L)
            toastMessage = null
        }
    }

    BackHandler {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            bottomSheetLink != null -> bottomSheetLink = null
            showLinkDialog -> showLinkDialog = false
            showSettingsDialog -> showSettingsDialog = false
            showCatMgr -> showCatMgr = false
            showPrivCatMgr -> showPrivCatMgr = false
            showSetPinDialog -> showSetPinDialog = false
            pinRequest != null -> pinRequest = null
            else -> onClose()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = try {
                    actions.onExportJson()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    showToast("Gagal export: ${t.message}", true)
                    return@launch
                }
                SafFileIo.writeUtf8(context, uri, payload)
                    .onSuccess {
                        showToast("Export berhasil")
                    }.onFailure {
                        showToast("Gagal export: ${it.message}", true)
                    }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = SafFileIo.readUtf8(context, uri).getOrElse {
                    showToast("Gagal membaca file", true)
                    return@launch
                }
                when (val res = actions.onImportJson(raw, null)) {
                    is LinkkuImportResult.Success -> showToast("${res.importedCount} link diimport")
                    is LinkkuImportResult.NeedsPin -> {
                        showSettingsDialog = false
                        pinRequest = PinDialogRequest.DecryptImport(res.rawJson)
                    }
                    is LinkkuImportResult.Error -> showToast(res.message, true)
                }
            }
        }
    }

    val activeBg = if (privateMode) LkPrBg else LkBg
    val activeBorder = if (privateMode) LkPrBorder else LkBorder
    val normalCats = remember(uiState.categories) { uiState.categories.filter { !it.isPrivate } }
    val privCats = remember(uiState.categories) { uiState.categories.filter { it.isPrivate } }

    val pubLinks = remember(uiState.links) { uiState.links.filter { !it.isPrivate } }
    val privLinks = remember(uiState.links) { uiState.links.filter { it.isPrivate } }

    val filteredLinks = remember(uiState.links, privateMode, currentCategory, searchQuery, filterMode) {
        var list = if (privateMode) privLinks else pubLinks
        if (currentCategory != "all" && currentCategory != "private-all") {
            list = if (privateMode) {
                list.filter { it.pcat == currentCategory }
            } else {
                list.filter { it.cat == currentCategory }
            }
        }
        if (searchQuery.isNotBlank()) {
            val lq = searchQuery.trim().lowercase()
            list = list.filter { item ->
                item.title.lowercase().contains(lq) ||
                    item.url.lowercase().contains(lq) ||
                    item.note.lowercase().contains(lq) ||
                    LinkkuHelpers.parseTags(item.tagsJson).any { it.lowercase().contains(lq) }
            }
        }
        if (filterMode == "recent") {
            list = list.sortedByDescending { it.ts }.take(20)
        }
        list
    }

    val pageTitle = remember(privateMode, currentCategory, normalCats, privCats) {
        when {
            privateMode && currentCategory == "private-all" -> "Semua Privat"
            privateMode -> privCats.firstOrNull { it.id == currentCategory }?.name
                ?: normalCats.firstOrNull { it.id == currentCategory }?.name
                ?: "Kategori"
            currentCategory == "all" -> "Semua Link"
            else -> normalCats.firstOrNull { it.id == currentCategory }?.name ?: "Kategori"
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        modifier = modifier,
        drawerContent = {
            LinkkuDrawerContent(
                privateMode = privateMode,
                activeBg = activeBg,
                activeBorder = activeBorder,
                currentCategory = currentCategory,
                pubLinks = pubLinks,
                privLinks = privLinks,
                normalCats = normalCats,
                privCats = privCats,
                onSelectCategory = { currentCategory = it },
                onOpenCatMgr = { showCatMgr = true },
                onOpenPrivCatMgr = { showPrivCatMgr = true },
                onExitPrivateMode = {
                    privateMode = false
                    currentCategory = "all"
                },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(activeBg)
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LinkkuTopBar(
                    privateMode = privateMode,
                    activeBg = activeBg,
                    activeBorder = activeBorder,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onClose = onClose,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onTogglePrivateMode = {
                        if (privateMode) {
                            privateMode = false
                            currentCategory = "all"
                        } else if (!uiState.hasPin) {
                            showToast("Atur PIN dulu di Pengaturan", true)
                        } else {
                            pinRequest = PinDialogRequest.EnterPrivateMode {
                                privateMode = true
                                currentCategory = "private-all"
                            }
                        }
                    },
                    onOpenSettings = { showSettingsDialog = true }
                )
                LinkkuFeedContent(
                    pageTitle = pageTitle,
                    searchQuery = searchQuery,
                    currentCategory = currentCategory,
                    filterMode = filterMode,
                    filteredLinks = filteredLinks,
                    normalCats = normalCats,
                    privCats = privCats,
                    actions = actions,
                    onFilterModeChange = { filterMode = it },
                    onOpenUrl = { url -> openUrlInBrowser(context, url) { showToast(it, true) } },
                    onLongPressLink = { bottomSheetLink = it }
                )
            }

            // FAB +
            FloatingActionButton(
                onClick = {
                    editingLink = null
                    showLinkDialog = true
                },
                containerColor = if (privateMode) LkPrAccent else LkText,
                contentColor = LkBg,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 22.dp)
                    .size(54.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah Link", modifier = Modifier.size(24.dp))
            }

            // Floating Rem Toast Pill
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
            ) {
                RemFloatingToastPill(
                    toast = RemToastData(
                        id = 1L,
                        message = toastMessage.orEmpty(),
                        variant = if (toastIsError) RemToastVariant.WARNING else RemToastVariant.SUCCESS
                    ),
                    onDismiss = { toastMessage = null }
                )
            }
        }
    }

    LinkkuDialogsHost(
        context = context,
        uiState = uiState,
        actions = actions,
        privateMode = privateMode,
        currentCategory = currentCategory,
        normalCats = normalCats,
        privCats = privCats,
        bottomSheetLink = bottomSheetLink,
        onBottomSheetLinkChange = { bottomSheetLink = it },
        showLinkDialog = showLinkDialog,
        onShowLinkDialogChange = { showLinkDialog = it },
        editingLink = editingLink,
        onEditingLinkChange = { editingLink = it },
        showSettingsDialog = showSettingsDialog,
        onShowSettingsDialogChange = { showSettingsDialog = it },
        showCatMgr = showCatMgr,
        onShowCatMgrChange = { showCatMgr = it },
        showPrivCatMgr = showPrivCatMgr,
        onShowPrivCatMgrChange = { showPrivCatMgr = it },
        showSetPinDialog = showSetPinDialog,
        onShowSetPinDialogChange = { showSetPinDialog = it },
        pinRequest = pinRequest,
        onPinRequestChange = { pinRequest = it },
        confirmDialog = confirmDialog,
        onConfirmDialogChange = { confirmDialog = it },
        onSelectCategory = { currentCategory = it },
        onResetComplete = {
            privateMode = false
            currentCategory = "all"
            showSettingsDialog = false
        },
        onExport = {
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            exportLauncher.launch("linkku-$dateStr.json")
        },
        onImport = {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        },
        onSaveToHookBank = onSaveToHookBank,
        showToast = ::showToast
    )
}
