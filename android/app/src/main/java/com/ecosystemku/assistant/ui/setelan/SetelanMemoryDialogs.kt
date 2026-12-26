package com.ecosystemku.assistant.ui.setelan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.MemoryClient
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun MemoryProfileSummaryDialog(
    memoryProfile: MemoryProfileData,
    hasSourceFacts: Boolean,
    isSynthesizing: Boolean,
    onRefresh: () -> Unit,
    onSaveSection: (index: Int?, title: String, body: String) -> Unit,
    onDeleteSection: (Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var showSectionEditor by remember { mutableStateOf(false) }
    var editTitle by remember { mutableStateOf("") }
    var editBody by remember { mutableStateOf("") }
    var confirmOverwriteRefresh by remember { mutableStateOf(false) }

    val statusText = when {
        isSynthesizing -> "Membuat ringkasan…"
        memoryProfile.updatedAt > 0L -> {
            val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("in", "ID")).format(Date(memoryProfile.updatedAt))
            if (memoryProfile.manuallyEdited) "Diedit manual • $stamp" else "Diperbarui $stamp"
        }
        else -> "Belum dirangkum"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DominantBg)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DominantBg.copy(alpha = 0.96f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .border(1.dp, BorderLight, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali",
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Ringkasan memori",
                        fontFamily = UiSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = statusText,
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = if (memoryProfile.manuallyEdited) AccentBlue else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ElevatedSurface)
                            .border(1.dp, BorderLight, CircleShape)
                            .clickable { menuOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Opsi Ringkasan Memori",
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(SecondarySurface)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text("Tambah Bagian", fontFamily = UiSans, fontSize = 13.sp, color = TextPrimary)
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuOpen = false
                                editingIndex = null
                                editTitle = ""
                                editBody = ""
                                showSectionEditor = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text("Perbarui Ringkasan", fontFamily = UiSans, fontSize = 13.sp, color = TextPrimary)
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                            },
                            enabled = !isSynthesizing && hasSourceFacts,
                            onClick = {
                                menuOpen = false
                                if (memoryProfile.manuallyEdited && memoryProfile.sections.isNotEmpty()) {
                                    confirmOverwriteRefresh = true
                                } else {
                                    onRefresh()
                                }
                            }
                        )
                        if (memoryProfile.sections.isNotEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text("Hapus Ringkasan", fontFamily = UiSans, fontSize = 13.sp, color = SemanticDanger)
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = SemanticDanger, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuOpen = false
                                    onClear()
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (memoryProfile.sections.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (isSynthesizing) {
                                "Rem sedang menyusun ringkasan memori tentangmu…"
                            } else if (hasSourceFacts) {
                                "Ringkasan memori belum disusun. Ketuk menu ⋮ di kanan atas lalu pilih Perbarui Ringkasan atau Tambah Bagian."
                            } else {
                                "Belum ada fakta personal tersimpan. Ngobrol dengan Rem, tambahkan fakta di Setelan, atau tulis bagian ringkasan secara manual."
                            },
                            fontFamily = UiSans,
                            fontSize = 13.5.sp,
                            lineHeight = 21.sp,
                            color = TextMuted
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(AccentBlue.copy(alpha = 0.16f))
                                .border(1.dp, AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable {
                                    editingIndex = null
                                    editTitle = ""
                                    editBody = ""
                                    showSectionEditor = true
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                            Text("Tambah Bagian Manual", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = AccentBlue)
                        }
                    }
                } else {
                    memoryProfile.sections.forEachIndexed { idx, sec ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sec.title,
                                    fontFamily = UiSans,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit bagian",
                                        tint = AccentBlue,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable {
                                                editingIndex = idx
                                                editTitle = sec.title
                                                editBody = sec.body
                                                showSectionEditor = true
                                            }
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Hapus bagian",
                                        tint = TextMuted,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { onDeleteSection(idx) }
                                    )
                                }
                            }
                            Text(
                                text = sec.body,
                                fontFamily = UiSans,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = TextPrimary.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSectionEditor) {
        AlertDialog(
            onDismissRequest = { showSectionEditor = false },
            containerColor = SecondarySurface,
            title = {
                Text(
                    text = if (editingIndex == null) "Tambah Bagian Ringkasan" else "Edit Bagian Ringkasan",
                    color = TextPrimary,
                    fontFamily = UiSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Judul Bagian", color = TextMuted, fontSize = 11.sp, fontFamily = UiSans)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        BasicTextField(
                            value = editTitle,
                            onValueChange = { editTitle = it.take(MemoryClient.MAX_PROFILE_SECTION_TITLE_CHARS) },
                            singleLine = true,
                            textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, fontFamily = UiSans),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (editTitle.isEmpty()) {
                                    Text("Misal: Pola Pikir & Prinsip", color = TextSubtle, fontSize = 12.5.sp, fontFamily = UiSans)
                                }
                                inner()
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Isi Ringkasan", color = TextMuted, fontSize = 11.sp, fontFamily = UiSans)
                        Text(
                            text = "${editBody.length}/${MemoryClient.MAX_PROFILE_SECTION_BODY_CHARS}",
                            color = if (editBody.length >= MemoryClient.MAX_PROFILE_SECTION_BODY_CHARS) SemanticWarning else TextSubtle,
                            fontSize = 10.5.sp,
                            fontFamily = UiSans
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        BasicTextField(
                            value = editBody,
                            onValueChange = { editBody = it.take(MemoryClient.MAX_PROFILE_SECTION_BODY_CHARS) },
                            singleLine = false,
                            textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = UiSans),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (editBody.isEmpty()) {
                                    Text("Tulis narasi tentang dirimu agar Rem mengingatnya…", color = TextSubtle, fontSize = 12.5.sp, fontFamily = UiSans)
                                }
                                inner()
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editTitle.isNotBlank() && editBody.isNotBlank(),
                    onClick = {
                        onSaveSection(editingIndex, editTitle, editBody)
                        showSectionEditor = false
                    }
                ) {
                    Text("Simpan", color = AccentBlue, fontFamily = UiSans, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSectionEditor = false }) {
                    Text("Batal", color = TextMuted, fontFamily = UiSans)
                }
            }
        )
    }

    if (confirmOverwriteRefresh) {
        RemAlertDialog(
            title = "Timpa Editan Manual?",
            description = "Ringkasan Memori memiliki editan manual. Memperbarui ringkasan lewat AI akan menggantikan seluruh isi ringkasan saat ini. Lanjutkan?",
            confirmText = "Perbarui",
            dismissText = "Batal",
            tone = RemAlertTone.WARNING,
            onConfirm = {
                confirmOverwriteRefresh = false
                onRefresh()
            },
            onDismiss = { confirmOverwriteRefresh = false }
        )
    }
}

@Composable
internal fun MemoryManagerDialog(
    memories: List<UserMemoryEntity>,
    summaries: List<ConversationSummaryEntity>,
    onEditMemory: (id: Long, category: String, value: String) -> Unit = { _, _, _ -> },
    onSetMemoryDeprecated: (id: Long, deprecated: Boolean) -> Unit = { _, _ -> },
    onDeleteMemory: (Long) -> Unit,
    onDeleteSummary: (Long) -> Unit,
    onCleanupNoisy: () -> Unit = {},
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("semua") }
    var selectedStatus by remember { mutableStateOf("semua") }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var confirmCleanupNoisy by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<UserMemoryEntity?>(null) }
    var pendingDeleteMemory by remember { mutableStateOf<UserMemoryEntity?>(null) }
    var pendingDeleteSummary by remember { mutableStateOf<ConversationSummaryEntity?>(null) }

    val dateFormatter = remember { SimpleDateFormat("dd MMM, HH:mm", Locale("in", "ID")) }
    val categories = remember { listOf("semua", "identitas", "preferensi", "kebiasaan", "tujuan", "catatan") }
    val statusFilters = remember { listOf("semua" to "Semua", "aktif" to "Aktif", "usang" to "Usang") }
    val activeCount = remember(memories) { memories.count { it.status == "active" } }
    val deprecatedCount = memories.size - activeCount

    val query = searchQuery.trim()
    val filteredMemories = remember(memories, selectedCategory, selectedStatus, query) {
        memories.filter { item ->
            val catOk = selectedCategory == "semua" || item.category.equals(selectedCategory, ignoreCase = true)
            val statusOk = when (selectedStatus) {
                "aktif" -> item.status == "active"
                "usang" -> item.status != "active"
                else -> true
            }
            val queryOk = query.isEmpty() ||
                item.factKey.contains(query, ignoreCase = true) ||
                item.factValue.contains(query, ignoreCase = true) ||
                item.category.contains(query, ignoreCase = true)
            catOk && statusOk && queryOk
        }
    }
    val filteredSummaries = remember(summaries, query) {
        summaries.filter { item ->
            query.isEmpty() || item.summaryText.contains(query, ignoreCase = true)
        }
    }

    editingMemory?.let { target ->
        EditMemoryFactDialog(
            item = target,
            onSave = { newCategory, newValue ->
                onEditMemory(target.id, newCategory, newValue)
                editingMemory = null
            },
            onDismiss = { editingMemory = null }
        )
    }

    pendingDeleteMemory?.let { target ->
        RemAlertDialog(
            title = "Hapus Fakta Permanen?",
            description = "Fakta \"${target.factKey}\" (${target.factValue}) akan dihapus permanen dari SQLite.",
            confirmText = "Hapus",
            dismissText = "Batal",
            tone = RemAlertTone.DANGER,
            onConfirm = {
                onDeleteMemory(target.id)
                pendingDeleteMemory = null
            },
            onDismiss = { pendingDeleteMemory = null }
        )
    }

    pendingDeleteSummary?.let { target ->
        RemAlertDialog(
            title = "Hapus Rangkuman Sesi?",
            description = "Rangkuman ini akan dihapus permanen dari SQLite.",
            confirmText = "Hapus",
            dismissText = "Batal",
            tone = RemAlertTone.DANGER,
            onConfirm = {
                onDeleteSummary(target.id)
                pendingDeleteSummary = null
            },
            onDismiss = { pendingDeleteSummary = null }
        )
    }

    if (confirmCleanupNoisy) {
        RemAlertDialog(
            title = "Bersihkan Fakta Sementara?",
            description = "Catatan transaksi satuan, saldo harian, link tersimpan, status harian, dan rangkuman rutin akan dihapus. Fakta identitas, preferensi, kebiasaan, dan tujuan tetap aman.",
            confirmText = "Bersihkan",
            dismissText = "Batal",
            tone = RemAlertTone.WARNING,
            onConfirm = {
                confirmCleanupNoisy = false
                onCleanupNoisy()
            },
            onDismiss = { confirmCleanupNoisy = false }
        )
    }

    if (confirmClearAll) {
        RemAlertDialog(
            title = "Hapus Semua Memori?",
            description = "Seluruh fakta personal (${memories.size}) dan rangkuman sesi (${summaries.size}) akan dihapus permanen dari SQLite.",
            confirmText = "Hapus Semua",
            dismissText = "Batal",
            tone = RemAlertTone.DANGER,
            onConfirm = {
                confirmClearAll = false
                onClearAll()
            },
            onDismiss = { confirmClearAll = false }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DominantBg)
                .statusBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DominantBg.copy(alpha = 0.96f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .border(1.dp, BorderLight, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali",
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Fakta & Rangkuman",
                        fontFamily = UiSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "${memories.size} fakta • ${summaries.size} rangkuman",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ElevatedSurface)
                            .border(1.dp, BorderLight, CircleShape)
                            .clickable { menuOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Opsi Memori",
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(SecondarySurface)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Bersihkan Fakta Sementara",
                                    fontFamily = UiSans,
                                    fontSize = 13.sp,
                                    color = if (memories.isNotEmpty() || summaries.isNotEmpty()) TextPrimary else TextSubtle
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = if (memories.isNotEmpty() || summaries.isNotEmpty()) AccentBlue else TextSubtle,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            enabled = memories.isNotEmpty() || summaries.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                confirmCleanupNoisy = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Bersihkan Semua",
                                    fontFamily = UiSans,
                                    fontSize = 13.sp,
                                    color = if (memories.isNotEmpty() || summaries.isNotEmpty()) SemanticDanger else TextSubtle
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = if (memories.isNotEmpty() || summaries.isNotEmpty()) SemanticDanger else TextSubtle,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            enabled = memories.isNotEmpty() || summaries.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                confirmClearAll = true
                            }
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

            // Tab & Search Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "Fakta (${memories.size})",
                        "Rangkuman (${summaries.size})"
                    ).forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) AccentBlue.copy(alpha = 0.2f) else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (active) AccentBlue.copy(alpha = 0.55f) else Color.Transparent,
                                    shape = RoundedCornerShape(9.dp)
                                )
                                .clickable { selectedTab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = UiSans,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) AccentBlue else TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Search bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (selectedTab == 0) "Cari label, nilai, atau kategori…" else "Cari isi rangkuman sesi…",
                                fontFamily = UiSans,
                                fontSize = 12.sp,
                                color = TextSubtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = UiSans, fontSize = 12.5.sp, color = TextPrimary),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Hapus Pencarian",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }

                if (selectedTab == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        statusFilters.forEach { (key, baseLabel) ->
                            val count = when (key) {
                                "aktif" -> activeCount
                                "usang" -> deprecatedCount
                                else -> memories.size
                            }
                            val active = key == selectedStatus
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) AccentBlue.copy(alpha = 0.2f) else ElevatedSurface)
                                    .border(
                                        1.dp,
                                        if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedStatus = key }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "$baseLabel ($count)",
                                    fontFamily = UiSans,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) AccentBlue else TextMuted
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            val active = cat == selectedCategory
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) AccentBlue.copy(alpha = 0.2f) else ElevatedSurface)
                                    .border(
                                        1.dp,
                                        if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = cat.replaceFirstChar { it.uppercase() },
                                    fontFamily = UiSans,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) AccentBlue else TextMuted
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedTab == 0) {
                    if (filteredMemories.isEmpty()) {
                        item {
                            Text(
                                text = if (memories.isEmpty()) {
                                    "Belum ada fakta personal tersimpan. Ngobrol dengan Rem atau tambahkan fakta manual di Setelan."
                                } else {
                                    "Tidak ada fakta yang cocok dengan pencarian/filter saat ini."
                                },
                                fontFamily = UiSans,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                                color = TextSubtle,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    } else {
                        items(filteredMemories, key = { "mem_${it.id}" }) { item ->
                            MemoryFactCard(
                                item = item,
                                dateFormatter = dateFormatter,
                                onEdit = { editingMemory = item },
                                onToggleDeprecated = {
                                    onSetMemoryDeprecated(item.id, item.status == "active")
                                },
                                onDelete = { pendingDeleteMemory = item }
                            )
                        }
                    }
                } else {
                    if (filteredSummaries.isEmpty()) {
                        item {
                            Text(
                                text = if (summaries.isEmpty()) {
                                    "Belum ada rangkuman sesi percakapan tersimpan."
                                } else {
                                    "Tidak ada rangkuman sesi yang cocok dengan pencarian."
                                },
                                fontFamily = UiSans,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                                color = TextSubtle,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    } else {
                        items(filteredSummaries, key = { "sum_${it.id}" }) { summary ->
                            MemorySummaryCard(
                                summary = summary,
                                dateFormatter = dateFormatter,
                                onDelete = { pendingDeleteSummary = summary }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryFactCard(
    item: UserMemoryEntity,
    dateFormatter: SimpleDateFormat,
    onEdit: () -> Unit,
    onToggleDeprecated: () -> Unit,
    onDelete: () -> Unit
) {
    val isDeprecated = item.status != "active"
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SecondarySurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDeprecated) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(SemanticWarning.copy(alpha = 0.2f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "USANG",
                            fontFamily = UiSans,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = SemanticWarning
                        )
                    }
                }
                Text(
                    text = item.category.uppercase(),
                    fontFamily = UiSans,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDeprecated) TextMuted else AccentBlue
                )
                Text(
                    text = "• ${item.factKey}",
                    fontFamily = UiSans,
                    fontSize = 10.5.sp,
                    color = TextSubtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.updatedAt > 0L) {
                    Text(
                        text = "• ${dateFormatter.format(Date(item.updatedAt))}",
                        fontFamily = UiSans,
                        fontSize = 10.sp,
                        color = TextSubtle,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = item.factValue,
                fontFamily = UiSans,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = if (isDeprecated) TextMuted else TextPrimary
            )
        }
        Box {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "Aksi Fakta",
                tint = TextMuted,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(20.dp)
                    .clickable { menuOpen = true }
            )
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.background(SecondarySurface)
            ) {
                DropdownMenuItem(
                    text = {
                        Text("Edit Fakta", fontFamily = UiSans, fontSize = 13.sp, color = TextPrimary)
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Edit, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isDeprecated) "Pulihkan (Aktif)" else "Tandai Usang",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isDeprecated) Icons.Outlined.Refresh else Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = if (isDeprecated) AccentBlue else SemanticWarning,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onToggleDeprecated()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text("Hapus Permanen", fontFamily = UiSans, fontSize = 13.sp, color = SemanticDanger)
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = SemanticDanger, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun EditMemoryFactDialog(
    item: UserMemoryEntity,
    onSave: (category: String, value: String) -> Unit,
    onDismiss: () -> Unit
) {
    val categories = remember { listOf("identitas", "preferensi", "kebiasaan", "tujuan", "catatan") }
    var selectedCategory by remember(item.id) {
        mutableStateOf(
            item.category.lowercase().takeIf { it in categories } ?: "catatan"
        )
    }
    var valueInput by remember(item.id) { mutableStateOf(item.factValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SecondarySurface,
        title = {
            Text(
                text = "Edit Fakta Memori",
                color = TextPrimary,
                fontFamily = UiSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Key: ${item.factKey}",
                    color = TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = UiSans,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("Kategori", color = TextMuted, fontSize = 11.sp, fontFamily = UiSans)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val active = cat == selectedCategory
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AccentBlue.copy(alpha = 0.2f) else ElevatedSurface)
                                .border(
                                    1.dp,
                                    if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedCategory = cat }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = cat.replaceFirstChar { it.uppercase() },
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) AccentBlue else TextMuted
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Nilai Fakta", color = TextMuted, fontSize = 11.sp, fontFamily = UiSans)
                    Text(
                        text = "${valueInput.length}/180",
                        color = if (valueInput.length >= 180) SemanticWarning else TextSubtle,
                        fontSize = 10.5.sp,
                        fontFamily = UiSans
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                    BasicTextField(
                        value = valueInput,
                        onValueChange = { valueInput = it.take(180) },
                        singleLine = false,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = UiSans),
                        cursorBrush = SolidColor(AccentBlue),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (valueInput.isEmpty()) {
                                Text("Masukkan nilai fakta…", color = TextSubtle, fontSize = 12.5.sp, fontFamily = UiSans)
                            }
                            inner()
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valueInput.isNotBlank(),
                onClick = { onSave(selectedCategory, valueInput) }
            ) {
                Text("Simpan", color = AccentBlue, fontFamily = UiSans, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = TextMuted, fontFamily = UiSans)
            }
        }
    )
}

@Composable
private fun MemorySummaryCard(
    summary: ConversationSummaryEntity,
    dateFormatter: SimpleDateFormat,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SecondarySurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (summary.createdAt > 0L) {
                Text(
                    text = "${dateFormatter.format(Date(summary.createdAt))} • ${summary.turnCount} pesan",
                    fontFamily = UiSans,
                    fontSize = 10.sp,
                    color = TextSubtle
                )
            }
            Text(
                text = summary.summaryText,
                fontFamily = UiSans,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = TextPrimary
            )
        }
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = "Hapus Rangkuman",
            tint = TextMuted,
            modifier = Modifier
                .padding(start = 10.dp)
                .size(17.dp)
                .clickable(onClick = onDelete)
        )
    }
}
