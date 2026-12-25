package com.ecosystemku.assistant.ui.apps.linkku

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.data.local.LinkkuCategoryEntity
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal sealed class PinDialogRequest {
    data class EnterPrivateMode(val onSuccess: () -> Unit) : PinDialogRequest()
    data class VerifyOldPinForChange(val onVerified: () -> Unit) : PinDialogRequest()
    data class DecryptImport(val rawJson: String) : PinDialogRequest()
}

internal data class ConfirmDialogData(
    val title: String,
    val message: String,
    val confirmLabel: String = "Hapus",
    val isDanger: Boolean = true,
    val onConfirm: () -> Unit
)

@Composable
internal fun LinkkuDialogsHost(
    context: Context,
    uiState: LinkkuUiState,
    actions: LinkkuActions,
    privateMode: Boolean,
    currentCategory: String,
    normalCats: List<LinkkuCategoryEntity>,
    privCats: List<LinkkuCategoryEntity>,
    bottomSheetLink: LinkkuLinkEntity?,
    onBottomSheetLinkChange: (LinkkuLinkEntity?) -> Unit,
    showLinkDialog: Boolean,
    onShowLinkDialogChange: (Boolean) -> Unit,
    editingLink: LinkkuLinkEntity?,
    onEditingLinkChange: (LinkkuLinkEntity?) -> Unit,
    showSettingsDialog: Boolean,
    onShowSettingsDialogChange: (Boolean) -> Unit,
    showCatMgr: Boolean,
    onShowCatMgrChange: (Boolean) -> Unit,
    showPrivCatMgr: Boolean,
    onShowPrivCatMgrChange: (Boolean) -> Unit,
    showSetPinDialog: Boolean,
    onShowSetPinDialogChange: (Boolean) -> Unit,
    pinRequest: PinDialogRequest?,
    onPinRequestChange: (PinDialogRequest?) -> Unit,
    confirmDialog: ConfirmDialogData?,
    onConfirmDialogChange: (ConfirmDialogData?) -> Unit,
    onSelectCategory: (String) -> Unit,
    onResetComplete: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onSaveToHookBank: ((LinkkuLinkEntity) -> Unit)?,
    showToast: (String, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    // Bottom Sheet (Long-press actions)
    if (bottomSheetLink != null) {
        LinkkuLinkActionsSheet(
            sheetTarget = bottomSheetLink,
            onLoadBitmap = actions.onLoadBitmap,
            onDismiss = { onBottomSheetLinkChange(null) },
            onOpenUrl = { url -> openUrlInBrowser(context, url) { showToast(it, true) } },
            onCopyUrl = { url ->
                copyToClipboard(context, url)
                showToast("URL disalin", false)
            },
            onEdit = { target ->
                onEditingLinkChange(target)
                onShowLinkDialogChange(true)
            },
            onSaveToHookBank = onSaveToHookBank,
            onDeleteRequest = { target ->
                onConfirmDialogChange(
                    ConfirmDialogData(
                        title = "Hapus Link?",
                        message = "Link akan dihapus permanen.",
                        onConfirm = {
                            actions.onDeleteLink(target.id)
                            showToast("Dihapus", true)
                        }
                    )
                )
            }
        )
    }

    // Add/Edit Link Dialog
    if (showLinkDialog) {
        AddEditLinkDialog(
            editing = editingLink,
            defaultPrivate = privateMode,
            uiState = uiState,
            actions = actions,
            onRequirePin = { showToast("Atur PIN dulu di Pengaturan", true) },
            onDeleteTagRequest = { tag, isPriv, onDone ->
                onConfirmDialogChange(
                    ConfirmDialogData(
                        title = "Hapus tag \"$tag\"?",
                        message = "Tag akan dihapus dari semua link di mode ini.",
                        onConfirm = {
                            actions.onDeleteTagGlobally(tag, isPriv)
                            onDone()
                            showToast("Tag \"$tag\" dihapus", true)
                        }
                    )
                )
            },
            onDismiss = {
                onShowLinkDialogChange(false)
                onEditingLinkChange(null)
            },
            onSaved = { isEdit ->
                onShowLinkDialogChange(false)
                onEditingLinkChange(null)
                showToast(if (isEdit) "Diperbarui" else "Disimpan", false)
            }
        )
    }

    // Settings Dialog
    if (showSettingsDialog) {
        LinkkuSettingsDialog(
            hasPin = uiState.hasPin,
            onDismiss = { onShowSettingsDialogChange(false) },
            onOpenSetPin = {
                onShowSettingsDialogChange(false)
                if (uiState.hasPin) {
                    onPinRequestChange(
                        PinDialogRequest.VerifyOldPinForChange { onShowSetPinDialogChange(true) }
                    )
                } else {
                    onShowSetPinDialogChange(true)
                }
            },
            onExport = onExport,
            onImport = onImport,
            onReset = {
                onConfirmDialogChange(
                    ConfirmDialogData(
                        title = "Reset Semua Data?",
                        message = "Semua link, kategori, dan PIN Linkku dihapus permanen.",
                        onConfirm = {
                            actions.onResetLinkku()
                            onResetComplete()
                            showToast("Data direset", true)
                        }
                    )
                )
            }
        )
    }

    // Normal Category Manager
    if (showCatMgr) {
        CategoryManagerDialog(
            title = "Kelola Kategori",
            placeholder = "Nama kategori...",
            categories = normalCats,
            onAdd = { name ->
                scope.launch {
                    actions.onAddCategory(name, false)
                    showToast("Kategori ditambahkan", false)
                }
            },
            onDelete = { cat ->
                onConfirmDialogChange(
                    ConfirmDialogData(
                        title = "Hapus Kategori?",
                        message = "Link di kategori \"${cat.name}\" tidak terhapus.",
                        onConfirm = {
                            actions.onDeleteCategory(cat.id, false)
                            if (currentCategory == cat.id) onSelectCategory("all")
                            showToast("Kategori dihapus", true)
                        }
                    )
                )
            },
            onDismiss = { onShowCatMgrChange(false) }
        )
    }

    // Private Category Manager
    if (showPrivCatMgr) {
        CategoryManagerDialog(
            title = "Kelola Kategori Privat",
            placeholder = "Nama kategori privat...",
            categories = privCats,
            onAdd = { name ->
                scope.launch {
                    actions.onAddCategory(name, true)
                    showToast("Kategori privat ditambahkan", false)
                }
            },
            onDelete = { cat ->
                onConfirmDialogChange(
                    ConfirmDialogData(
                        title = "Hapus Kategori Privat?",
                        message = "Link di kategori \"${cat.name}\" tidak terhapus.",
                        onConfirm = {
                            actions.onDeleteCategory(cat.id, true)
                            if (currentCategory == cat.id) onSelectCategory("private-all")
                            showToast("Kategori privat dihapus", true)
                        }
                    )
                )
            },
            onDismiss = { onShowPrivCatMgrChange(false) }
        )
    }

    // PIN Keypad Dialog
    if (pinRequest != null) {
        val title = when (pinRequest) {
            is PinDialogRequest.EnterPrivateMode -> "Masukkan PIN"
            is PinDialogRequest.VerifyOldPinForChange -> "Verifikasi PIN Lama"
            is PinDialogRequest.DecryptImport -> "Masukkan PIN untuk Import"
        }
        PinEntryDialog(
            title = title,
            rawMode = pinRequest is PinDialogRequest.DecryptImport,
            onVerify = actions.onVerifyPin,
            onSuccess = { rawPin ->
                onPinRequestChange(null)
                when (pinRequest) {
                    is PinDialogRequest.EnterPrivateMode -> pinRequest.onSuccess()
                    is PinDialogRequest.VerifyOldPinForChange -> pinRequest.onVerified()
                    is PinDialogRequest.DecryptImport -> {
                        scope.launch {
                            when (val res = actions.onImportJson(pinRequest.rawJson, rawPin)) {
                                is LinkkuImportResult.Success -> showToast("${res.importedCount} link diimport", false)
                                is LinkkuImportResult.Error -> showToast(res.message, true)
                                else -> Unit
                            }
                        }
                    }
                }
            },
            onDismiss = { onPinRequestChange(null) }
        )
    }

    // Set New PIN Dialog
    if (showSetPinDialog) {
        SetPinDialog(
            onPinConfirmed = { newPin ->
                actions.onSetPin(newPin)
                onShowSetPinDialogChange(false)
                showToast("PIN diatur", false)
            },
            onDismiss = { onShowSetPinDialogChange(false) }
        )
    }

    // Confirm Dialog
    if (confirmDialog != null) {
        LinkkuConfirmDialog(
            data = confirmDialog,
            onDismiss = { onConfirmDialogChange(null) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LinkkuLinkActionsSheet(
    sheetTarget: LinkkuLinkEntity,
    onLoadBitmap: suspend (String) -> Bitmap?,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onEdit: (LinkkuLinkEntity) -> Unit,
    onSaveToHookBank: ((LinkkuLinkEntity) -> Unit)?,
    onDeleteRequest: (LinkkuLinkEntity) -> Unit
) {
    val domain = LinkkuHelpers.extractDomain(sheetTarget.url)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LkBg2,
        contentColor = LkText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(LkBg3),
                    contentAlignment = Alignment.Center
                ) {
                    RemoteThumbBox(
                        thumbUrl = sheetTarget.thumb,
                        faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=32",
                        fallbackLetter = (sheetTarget.title.ifBlank { domain }).take(1).uppercase(),
                        domain = domain,
                        onLoadBitmap = onLoadBitmap
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sheetTarget.title.ifBlank { domain },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = LkText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = domain,
                        fontSize = 11.sp,
                        color = LkText3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider(color = LkBorder)
            BottomSheetActionRow(Icons.Outlined.OpenInBrowser, "Buka Link", LkText) {
                val url = sheetTarget.url
                onDismiss()
                onOpenUrl(url)
            }
            HorizontalDivider(color = LkBorder)
            BottomSheetActionRow(Icons.Outlined.ContentCopy, "Salin URL", LkText) {
                val url = sheetTarget.url
                onDismiss()
                onCopyUrl(url)
            }
            HorizontalDivider(color = LkBorder)
            BottomSheetActionRow(Icons.Outlined.Edit, "Edit", LkText) {
                val target = sheetTarget
                onDismiss()
                onEdit(target)
            }
            if (!sheetTarget.isPrivate && onSaveToHookBank != null) {
                HorizontalDivider(color = LkBorder)
                BottomSheetActionRow(Icons.Outlined.Campaign, "Simpan ke Bank Hook", LkText) {
                    val target = sheetTarget
                    onDismiss()
                    onSaveToHookBank(target)
                }
            }
            HorizontalDivider(color = LkBorder)
            BottomSheetActionRow(Icons.Outlined.DeleteOutline, "Hapus", LkRed) {
                val target = sheetTarget
                onDismiss()
                onDeleteRequest(target)
            }
        }
    }
}

@Composable
internal fun LinkkuConfirmDialog(
    data: ConfirmDialogData,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LkBg2)
                .border(1.dp, LkBorder2, RoundedCornerShape(14.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(data.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = LkText)
            Text(data.message, fontSize = 12.sp, color = LkText2, lineHeight = 18.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Batal", color = LkText2, fontSize = 12.5.sp)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (data.isDanger) LkRed.copy(alpha = 0.14f) else LkText)
                        .border(
                            1.dp,
                            if (data.isDanger) LkRed.copy(alpha = 0.4f) else LkText,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable {
                            data.onConfirm()
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = data.confirmLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (data.isDanger) LkRed else LkBg
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddEditLinkDialog(
    editing: LinkkuLinkEntity?,
    defaultPrivate: Boolean,
    uiState: LinkkuUiState,
    actions: LinkkuActions,
    onRequirePin: () -> Unit,
    onDeleteTagRequest: (tag: String, isPriv: Boolean, onDone: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSaved: (isEdit: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var urlInput by remember(editing) { mutableStateOf(editing?.url.orEmpty()) }
    var titleInput by remember(editing) { mutableStateOf(editing?.title.orEmpty()) }
    var noteInput by remember(editing) { mutableStateOf(editing?.note.orEmpty()) }
    var isPrivate by remember(editing, defaultPrivate) {
        mutableStateOf(editing?.isPrivate ?: defaultPrivate)
    }
    var selectedCatId by remember(editing) {
        mutableStateOf(
            if (editing != null) {
                if (editing.isPrivate) editing.pcat else editing.cat
            } else ""
        )
    }
    var selectedTags by remember(editing) {
        mutableStateOf(editing?.let { LinkkuHelpers.parseTags(it.tagsJson) } ?: emptyList())
    }
    var newTagInput by remember { mutableStateOf("") }
    var fetchState by remember { mutableStateOf("") }
    var catMenuExpanded by remember { mutableStateOf(false) }

    val availableCats = remember(uiState.categories, isPrivate) {
        uiState.categories.filter { it.isPrivate == isPrivate }
    }
    val allModeTags = remember(uiState.links, uiState.extraTagsNormal, uiState.extraTagsPriv, isPrivate, selectedTags) {
        val fromLinks = uiState.links
            .filter { it.isPrivate == isPrivate }
            .flatMap { LinkkuHelpers.parseTags(it.tagsJson) }
        val extra = if (isPrivate) uiState.extraTagsPriv else uiState.extraTagsNormal
        (fromLinks + extra + selectedTags).distinct().sorted()
    }

    // Auto-fetch title on URL input
    LaunchedEffect(urlInput) {
        val trimmed = urlInput.trim()
        if (trimmed.length < 8 || editing != null) return@LaunchedEffect
        fetchState = "Fetch"
        delay(850L)
        val meta = actions.onFetchMeta(trimmed)
        if (meta.title.isNotBlank() && titleInput.isBlank()) {
            titleInput = meta.title
        }
        fetchState = if (meta.title.isNotBlank() || meta.thumb.isNotBlank()) "OK" else "-"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .imePadding()
                .clip(RoundedCornerShape(14.dp))
                .background(LkBg2)
                .border(1.dp, LkBorder2, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editing != null) "Edit Link" else "Tambah Link",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = LkText
                )
                TopIconButton(LkBorder, onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = LkText2, modifier = Modifier.size(14.dp))
                }
            }

            AddEditLinkFormBody(
                urlInput = urlInput,
                onUrlChange = { urlInput = it },
                fetchState = fetchState,
                titleInput = titleInput,
                onTitleChange = { titleInput = it },
                noteInput = noteInput,
                onNoteChange = { noteInput = it },
                availableCats = availableCats,
                selectedCatId = selectedCatId,
                onSelectCatId = { selectedCatId = it },
                catMenuExpanded = catMenuExpanded,
                onCatMenuExpandedChange = { catMenuExpanded = it },
                allModeTags = allModeTags,
                selectedTags = selectedTags,
                onToggleTag = { tag ->
                    selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
                },
                onDeleteTag = { tag ->
                    onDeleteTagRequest(tag, isPrivate) {
                        selectedTags = selectedTags - tag
                    }
                },
                newTagInput = newTagInput,
                onNewTagInputChange = { if (it.length <= 24) newTagInput = it },
                onAddTag = {
                    val t = newTagInput.trim()
                    if (t.isNotEmpty()) {
                        actions.onAddExtraTag(t, isPrivate)
                        if (t !in selectedTags) selectedTags = selectedTags + t
                        newTagInput = ""
                    }
                },
                isPrivate = isPrivate,
                onPrivateChange = { checked ->
                    if (checked && !uiState.hasPin) {
                        onRequirePin()
                    } else {
                        isPrivate = checked
                        selectedCatId = ""
                    }
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
                        .clickable { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Batal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = LkText2)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(LkText)
                        .clickable {
                            val rawUrl = urlInput.trim()
                            if (rawUrl.isEmpty()) return@clickable
                            val finalUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                                rawUrl
                            } else {
                                "https://$rawUrl"
                            }
                            scope.launch {
                                actions.onSaveLink(
                                    editing?.id,
                                    finalUrl,
                                    titleInput.trim(),
                                    noteInput.trim(),
                                    selectedCatId,
                                    selectedTags,
                                    isPrivate
                                )
                                onSaved(editing != null)
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Simpan", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LkBg)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditLinkFormBody(
    urlInput: String,
    onUrlChange: (String) -> Unit,
    fetchState: String,
    titleInput: String,
    onTitleChange: (String) -> Unit,
    noteInput: String,
    onNoteChange: (String) -> Unit,
    availableCats: List<LinkkuCategoryEntity>,
    selectedCatId: String,
    onSelectCatId: (String) -> Unit,
    catMenuExpanded: Boolean,
    onCatMenuExpandedChange: (Boolean) -> Unit,
    allModeTags: List<String>,
    selectedTags: List<String>,
    onToggleTag: (String) -> Unit,
    onDeleteTag: (String) -> Unit,
    newTagInput: String,
    onNewTagInputChange: (String) -> Unit,
    onAddTag: () -> Unit,
    isPrivate: Boolean,
    onPrivateChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DialogFieldLabel("URL *")
        DialogTextInput(
            value = urlInput,
            onValueChange = onUrlChange,
            placeholder = "https://..."
        )

        if (urlInput.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(LkBg3)
                    .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = urlInput.trim(),
                    fontSize = 10.5.sp,
                    color = LkText3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (fetchState.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(fetchState, fontSize = 10.5.sp, color = LkText2)
                }
            }
        }

        DialogFieldLabel("JUDUL")
        DialogTextInput(
            value = titleInput,
            onValueChange = onTitleChange,
            placeholder = "Auto-fetch dari URL..."
        )

        DialogFieldLabel("CATATAN")
        DialogTextInput(
            value = noteInput,
            onValueChange = onNoteChange,
            placeholder = "Catatan opsional...",
            singleLine = false,
            minHeightDp = 64
        )

        DialogFieldLabel("KATEGORI")
        Box {
            val selectedCatName = availableCats.firstOrNull { it.id == selectedCatId }?.name
                ?: "— Tanpa Kategori —"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(LkBg3)
                    .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
                    .clickable { onCatMenuExpandedChange(true) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(selectedCatName, fontSize = 12.sp, color = LkText)
                Icon(Icons.Outlined.ExpandMore, null, tint = LkText3, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(
                expanded = catMenuExpanded,
                onDismissRequest = { onCatMenuExpandedChange(false) },
                containerColor = LkBg3
            ) {
                DropdownMenuItem(
                    text = { Text("— Tanpa Kategori —", fontSize = 12.sp, color = LkText) },
                    onClick = {
                        onSelectCatId("")
                        onCatMenuExpandedChange(false)
                    }
                )
                availableCats.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text(cat.name, fontSize = 12.sp, color = LkText) },
                        onClick = {
                            onSelectCatId(cat.id)
                            onCatMenuExpandedChange(false)
                        }
                    )
                }
            }
        }

        DialogFieldLabel("TAGS")
        if (allModeTags.isEmpty()) {
            Text(
                text = "Belum ada tag — tambahkan di bawah",
                fontSize = 10.5.sp,
                color = LkText3
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                allModeTags.forEach { tag ->
                    val isOn = tag in selectedTags
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isOn) LkBg4 else LkBg3)
                            .border(1.dp, if (isOn) LkBorder2 else LkBorder, RoundedCornerShape(20.dp))
                            .clickable {
                                onToggleTag(tag)
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = tag,
                            fontSize = 10.5.sp,
                            fontWeight = if (isOn) FontWeight.Bold else FontWeight.Normal,
                            color = if (isOn) LkText else LkText3
                        )
                        Text(
                            text = "×",
                            fontSize = 12.sp,
                            color = LkText3,
                            modifier = Modifier.clickable {
                                onDeleteTag(tag)
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                DialogTextInput(
                    value = newTagInput,
                    onValueChange = onNewTagInputChange,
                    placeholder = "Tag baru..."
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(LkBg3)
                    .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
                    .clickable {
                        onAddTag()
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text("+ Tambah", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = LkText2)
            }
        }

        // Private toggle row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(LkBg3)
                .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.Lock, null, tint = LkText, modifier = Modifier.size(12.dp))
                    Text("Link Privat", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = LkText)
                }
                Text("Hanya muncul di Mode Privat", fontSize = 10.sp, color = LkText3)
            }
            Switch(
                checked = isPrivate,
                onCheckedChange = { checked ->
                    onPrivateChange(checked)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = LkPrAccent,
                    uncheckedThumbColor = LkText2,
                    uncheckedTrackColor = LkBorder
                )
            )
        }
    }
}

@Composable
internal fun LinkkuSettingsDialog(
    hasPin: Boolean,
    onDismiss: () -> Unit,
    onOpenSetPin: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onReset: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LkBg2)
                .border(1.dp, LkBorder2, RoundedCornerShape(14.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pengaturan", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = LkText)
                TopIconButton(LkBorder, onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = LkText2, modifier = Modifier.size(14.dp))
                }
            }

            DialogFieldLabel("KEAMANAN")
            SettingsActionRow(
                icon = Icons.Outlined.Lock,
                title = "PIN Privat",
                subtitle = if (hasPin) "Sudah diatur" else "Belum diatur",
                danger = false,
                onClick = onOpenSetPin
            )

            DialogFieldLabel("DATA")
            SettingsActionRow(
                icon = Icons.Outlined.Download,
                title = "Export Data",
                subtitle = "Download JSON",
                danger = false,
                onClick = onExport
            )
            SettingsActionRow(
                icon = Icons.Outlined.Upload,
                title = "Import Data",
                subtitle = "Dari file JSON",
                danger = false,
                onClick = onImport
            )
            SettingsActionRow(
                icon = Icons.Outlined.DeleteOutline,
                title = "Reset Semua Data",
                subtitle = "Hapus semua link & kategori",
                danger = true,
                onClick = onReset
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(LkBg3)
                    .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
                    .padding(10.dp)
            ) {
                Text("Linkku v2.0", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LkText)
                Text("Data tersimpan lokal di SQLite perangkat.", fontSize = 10.sp, color = LkText3)
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    danger: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(LkBg3)
            .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, null, tint = if (danger) LkRed else LkText, modifier = Modifier.size(16.dp))
            Column {
                Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (danger) LkRed else LkText)
                Text(subtitle, fontSize = 10.sp, color = if (danger) LkRed.copy(alpha = 0.65f) else LkText3)
            }
        }
        Icon(
            Icons.Outlined.ChevronRight,
            null,
            tint = if (danger) LkRed else LkText3,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
internal fun CategoryManagerDialog(
    title: String,
    placeholder: String,
    categories: List<LinkkuCategoryEntity>,
    onAdd: (String) -> Unit,
    onDelete: (LinkkuCategoryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var nameInput by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LkBg2)
                .border(1.dp, LkBorder2, RoundedCornerShape(14.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = LkText)
                TopIconButton(LkBorder, onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = LkText2, modifier = Modifier.size(14.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    DialogTextInput(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        placeholder = placeholder
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(LkText)
                        .clickable {
                            val clean = nameInput.trim()
                            if (clean.isNotEmpty()) {
                                onAdd(clean)
                                nameInput = ""
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text("Tambah", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LkBg)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (categories.isEmpty()) {
                    Text(
                        text = "Belum ada kategori",
                        fontSize = 11.sp,
                        color = LkText3,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    categories.forEach { cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(LkBg3)
                                .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Folder, null, tint = LkText3, modifier = Modifier.size(14.dp))
                                Text(cat.name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = LkText)
                            }
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Hapus",
                                tint = LkRed,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onDelete(cat) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PinEntryDialog(
    title: String,
    rawMode: Boolean,
    onVerify: (String) -> Boolean,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var buffer by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    fun submit() {
        if (buffer.length < 4) {
            errorMsg = "Masukkan 4 digit PIN"
            return
        }
        if (rawMode || onVerify(buffer)) {
            onSuccess(buffer)
        } else {
            errorMsg = "PIN salah"
            buffer = ""
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        PinKeypadCard(
            title = title,
            hint = null,
            buffer = buffer,
            errorMsg = errorMsg,
            onDigit = { d ->
                if (buffer.length < 4) {
                    errorMsg = ""
                    buffer += d
                    if (buffer.length == 4) submit()
                }
            },
            onBackspace = { if (buffer.isNotEmpty()) buffer = buffer.dropLast(1) },
            onOk = { submit() },
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun SetPinDialog(
    onPinConfirmed: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableStateOf(1) }
    var firstPin by remember { mutableStateOf("") }
    var buffer by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    fun submit() {
        if (buffer.length < 4) {
            errorMsg = "Masukkan 4 digit PIN"
            return
        }
        if (step == 1) {
            firstPin = buffer
            buffer = ""
            errorMsg = ""
            step = 2
        } else {
            if (buffer == firstPin) {
                onPinConfirmed(firstPin)
            } else {
                errorMsg = "PIN tidak cocok"
                step = 1
                firstPin = ""
                buffer = ""
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        PinKeypadCard(
            title = "Atur PIN Privat",
            hint = if (step == 1) "Masukkan PIN 4 digit baru" else "Konfirmasi PIN",
            buffer = buffer,
            errorMsg = errorMsg,
            onDigit = { d ->
                if (buffer.length < 4) {
                    errorMsg = ""
                    buffer += d
                    if (buffer.length == 4) submit()
                }
            },
            onBackspace = { if (buffer.isNotEmpty()) buffer = buffer.dropLast(1) },
            onOk = { submit() },
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun PinKeypadCard(
    title: String,
    hint: String?,
    buffer: String,
    errorMsg: String,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onOk: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(288.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LkBg2)
            .border(1.dp, LkBorder2, RoundedCornerShape(14.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = LkText)
            TopIconButton(LkBorder, onClick = onDismiss) {
                Icon(Icons.Outlined.Close, "Tutup", tint = LkText2, modifier = Modifier.size(14.dp))
            }
        }

        if (hint != null) {
            Text(hint, fontSize = 11.sp, color = LkText3)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) { idx ->
                val filled = idx < buffer.length
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(if (filled) LkPrAccent else Color.Transparent)
                        .border(1.5.dp, if (filled) LkPrAccent else LkBorder2, CircleShape)
                )
            }
        }

        Text(
            text = errorMsg,
            fontSize = 11.sp,
            color = LkRed,
            modifier = Modifier.height(16.dp)
        )

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("DEL", "0", "OK")
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row.forEach { key ->
                        val isOk = key == "OK"
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (isOk) LkPrDim else LkBg3)
                                .border(1.dp, if (isOk) LkPrBorder else LkBorder, RoundedCornerShape(7.dp))
                                .clickable {
                                    when (key) {
                                        "DEL" -> onBackspace()
                                        "OK" -> onOk()
                                        else -> onDigit(key)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when (key) {
                                "DEL" -> Icon(
                                    Icons.AutoMirrored.Outlined.Backspace,
                                    "Hapus",
                                    tint = LkText,
                                    modifier = Modifier.size(16.dp)
                                )
                                "OK" -> Text("OK", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = LkPrAccent)
                                else -> Text(key, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = LkText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogFieldLabel(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
        color = LkText3
    )
}

@Composable
private fun DialogTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true,
    minHeightDp: Int = 38
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeightDp.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(LkBg3)
            .border(1.dp, LkBorder, RoundedCornerShape(7.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = 12.sp, color = LkText3)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(fontSize = 12.sp, color = LkText),
            cursorBrush = SolidColor(LkText),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BottomSheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = tint.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}
