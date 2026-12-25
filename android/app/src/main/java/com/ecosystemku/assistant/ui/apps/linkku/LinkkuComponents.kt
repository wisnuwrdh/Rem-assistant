package com.ecosystemku.assistant.ui.apps.linkku

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.LinkkuCategoryEntity
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import androidx.compose.foundation.layout.ColumnScope

internal val LkBg = Color(0xFF0C0C0E)
internal val LkBg2 = Color(0xFF111114)
internal val LkBg3 = Color(0xFF18181C)
internal val LkBg4 = Color(0xFF1E1E24)
internal val LkBorder = Color(0xFF26262E)
internal val LkBorder2 = Color(0xFF32323C)
internal val LkText = Color(0xFFF0F0F2)
internal val LkText2 = Color(0xFF8A8A9A)
internal val LkText3 = Color(0xFF5A5A6C)
internal val LkGreen = Color(0xFF4ADE80)
internal val LkRed = Color(0xFFF87171)

internal val LkPrBg = Color(0xFF0D0A13)
internal val LkPrBorder = Color(0xFF2A1A38)
internal val LkPrAccent = Color(0xFFC084FC)
internal val LkPrDim = Color(0x1AC084FC)

@Composable
internal fun LinkkuDrawerContent(
    privateMode: Boolean,
    activeBg: Color,
    activeBorder: Color,
    currentCategory: String,
    pubLinks: List<LinkkuLinkEntity>,
    privLinks: List<LinkkuLinkEntity>,
    normalCats: List<LinkkuCategoryEntity>,
    privCats: List<LinkkuCategoryEntity>,
    onSelectCategory: (String) -> Unit,
    onOpenCatMgr: () -> Unit,
    onOpenPrivCatMgr: () -> Unit,
    onExitPrivateMode: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = activeBg,
        drawerContentColor = LkText,
        modifier = Modifier.width(248.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp)
        ) {
            if (!privateMode) {
                SidebarLabel("SEMUA")
                SidebarItem(
                    label = "Semua Link",
                    count = pubLinks.size,
                    active = currentCategory == "all",
                    isPrivate = false,
                    icon = { Icon(Icons.Outlined.Link, null, modifier = Modifier.size(14.dp)) },
                    onClick = {
                        onSelectCategory("all")
                        onCloseDrawer()
                    }
                )
                HorizontalDivider(color = activeBorder, modifier = Modifier.padding(vertical = 8.dp))
                SidebarLabel("KATEGORI")
                normalCats.forEach { cat ->
                    val cnt = pubLinks.count { it.cat == cat.id }
                    SidebarItem(
                        label = cat.name,
                        count = cnt,
                        active = currentCategory == cat.id,
                        isPrivate = false,
                        icon = { Icon(Icons.Outlined.Folder, null, modifier = Modifier.size(14.dp)) },
                        onClick = {
                            onSelectCategory(cat.id)
                            onCloseDrawer()
                        }
                    )
                }
                HorizontalDivider(color = activeBorder, modifier = Modifier.padding(vertical = 8.dp))
                SidebarItem(
                    label = "Kelola Kategori",
                    count = null,
                    active = false,
                    isPrivate = false,
                    muted = true,
                    icon = { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(14.dp)) },
                    onClick = {
                        onCloseDrawer()
                        onOpenCatMgr()
                    }
                )
            } else {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Lock, null, tint = LkPrAccent, modifier = Modifier.size(13.dp))
                    Text(
                        text = "Mode Privat",
                        color = LkPrAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                SidebarItem(
                    label = "Semua Privat",
                    count = privLinks.size,
                    active = currentCategory == "private-all",
                    isPrivate = true,
                    icon = { Icon(Icons.Outlined.Link, null, modifier = Modifier.size(14.dp)) },
                    onClick = {
                        onSelectCategory("private-all")
                        onCloseDrawer()
                    }
                )
                HorizontalDivider(color = activeBorder, modifier = Modifier.padding(vertical = 8.dp))
                SidebarLabel("KATEGORI")
                val populatedPrivCats = privCats.filter { c -> privLinks.any { it.pcat == c.id } }
                if (populatedPrivCats.isEmpty()) {
                    Text(
                        text = "Belum ada",
                        fontSize = 11.sp,
                        color = LkText3,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                } else {
                    populatedPrivCats.forEach { cat ->
                        val cnt = privLinks.count { it.pcat == cat.id }
                        SidebarItem(
                            label = cat.name,
                            count = cnt,
                            active = currentCategory == cat.id,
                            isPrivate = true,
                            icon = { Icon(Icons.Outlined.Folder, null, modifier = Modifier.size(14.dp)) },
                            onClick = {
                                onSelectCategory(cat.id)
                                onCloseDrawer()
                            }
                        )
                    }
                }
                HorizontalDivider(color = activeBorder, modifier = Modifier.padding(vertical = 8.dp))
                SidebarItem(
                    label = "Kelola Kategori Privat",
                    count = null,
                    active = false,
                    isPrivate = true,
                    muted = true,
                    icon = { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(14.dp)) },
                    onClick = {
                        onCloseDrawer()
                        onOpenPrivCatMgr()
                    }
                )
                SidebarItem(
                    label = "Keluar Mode Privat",
                    count = null,
                    active = false,
                    isPrivate = true,
                    muted = true,
                    icon = { Icon(Icons.AutoMirrored.Outlined.ExitToApp, null, modifier = Modifier.size(14.dp)) },
                    onClick = {
                        onExitPrivateMode()
                        onCloseDrawer()
                    }
                )
            }
        }
    }
}

@Composable
internal fun LinkkuTopBar(
    privateMode: Boolean,
    activeBg: Color,
    activeBorder: Color,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onOpenDrawer: () -> Unit,
    onTogglePrivateMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    // Topbar
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(activeBg.copy(alpha = 0.94f))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, activeBorder, RoundedCornerShape(8.dp))
                .clickable { onClose() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Kembali ke Apps",
                tint = LkText2,
                modifier = Modifier.size(16.dp)
            )
        }

        // Logo Linkku + pm dot
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.size(22.dp)) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .border(1.8.dp, LkText, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = LkText,
                        modifier = Modifier.size(11.dp)
                    )
                }
                if (privateMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(LkPrAccent)
                            .border(1.5.dp, activeBg, CircleShape)
                    )
                }
            }
            Text(
                text = "Linkku",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = LkText,
                letterSpacing = (-0.4).sp
            )
        }

        // Search bar
        Row(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(LkBg3)
                .border(1.dp, activeBorder, RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.Search, null, tint = LkText3, modifier = Modifier.size(14.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text("Cari link...", fontSize = 12.sp, color = LkText3, maxLines = 1)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 12.sp, color = LkText),
                    cursorBrush = SolidColor(if (privateMode) LkPrAccent else LkText),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Hapus cari",
                    tint = LkText3,
                    modifier = Modifier
                        .size(13.dp)
                        .clickable { onSearchQueryChange("") }
                )
            }
        }

        // Drawer button
        TopIconButton(
            border = activeBorder,
            onClick = onOpenDrawer
        ) {
            Icon(Icons.Outlined.Menu, "Kategori", tint = LkText2, modifier = Modifier.size(16.dp))
        }

        // Private mode toggle
        TopIconButton(
            border = if (privateMode) LkPrBorder else activeBorder,
            onClick = onTogglePrivateMode
        ) {
            Icon(
                imageVector = Icons.Outlined.VisibilityOff,
                contentDescription = "Mode Privat",
                tint = if (privateMode) LkPrAccent else LkText2,
                modifier = Modifier.size(15.dp)
            )
        }

        // Settings button
        TopIconButton(
            border = activeBorder,
            onClick = onOpenSettings
        ) {
            Icon(Icons.Outlined.Settings, "Pengaturan", tint = LkText2, modifier = Modifier.size(15.dp))
        }
    }
    HorizontalDivider(color = activeBorder)
}

@Composable
internal fun ColumnScope.LinkkuFeedContent(
    pageTitle: String,
    searchQuery: String,
    currentCategory: String,
    filterMode: String,
    filteredLinks: List<LinkkuLinkEntity>,
    normalCats: List<LinkkuCategoryEntity>,
    privCats: List<LinkkuCategoryEntity>,
    actions: LinkkuActions,
    onFilterModeChange: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onLongPressLink: (LinkkuLinkEntity) -> Unit
) {
        // Content header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = pageTitle,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = LkText
                )
                Text(
                    text = "${filteredLinks.size} link",
                    fontSize = 11.sp,
                    color = LkText3
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChipPill("Semua", filterMode == "all") { onFilterModeChange("all") }
                FilterChipPill("Terbaru", filterMode == "recent") { onFilterModeChange("recent") }
            }
        }

        // Links List / Empty State
        if (filteredLinks.isEmpty()) {
            LinkkuEmptyState(
                isSearch = searchQuery.isNotBlank(),
                isCategory = currentCategory != "all" && currentCategory != "private-all",
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredLinks, key = { it.id }) { item ->
                    val catName = if (item.isPrivate) {
                        privCats.firstOrNull { it.id == item.pcat }?.name
                    } else {
                        normalCats.firstOrNull { it.id == item.cat }?.name
                    }
                    LinkkuCard(
                        link = item,
                        categoryName = catName,
                        actions = actions,
                        onOpenUrl = { onOpenUrl(item.url) },
                        onLongPress = { onLongPressLink(item) }
                    )
                }
            }
        }
}

@Composable
internal fun TopIconButton(
    border: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .border(1.dp, border, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun SidebarLabel(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.1.sp,
        color = LkText3,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun SidebarItem(
    label: String,
    count: Int?,
    active: Boolean,
    isPrivate: Boolean,
    muted: Boolean = false,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val activeAccent = if (isPrivate) LkPrAccent else LkText
    val activeBg = if (isPrivate) LkPrDim else Color(0x12F0F0F2)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (active) activeBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(16.dp)
                    .background(if (active) activeAccent else Color.Transparent)
            )
            icon()
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                color = when {
                    active -> activeAccent
                    muted -> LkText3
                    else -> LkText2
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (count != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(LkBg4)
                    .border(1.dp, LkBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text("$count", fontSize = 10.sp, color = LkText3)
            }
        }
    }
}

@Composable
internal fun FilterChipPill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (active) LkBg4 else Color.Transparent)
            .border(1.dp, if (active) LkBorder2 else LkBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = if (active) LkText else LkText3,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun LinkkuCard(
    link: LinkkuLinkEntity,
    categoryName: String?,
    actions: LinkkuActions,
    onOpenUrl: () -> Unit,
    onLongPress: () -> Unit
) {
    val domain = remember(link.url) { LinkkuHelpers.extractDomain(link.url) }
    val tags = remember(link.tagsJson) { LinkkuHelpers.parseTags(link.tagsJson) }
    var noteExpanded by remember(link.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LkBg2)
            .border(1.dp, LkBorder, RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onOpenUrl,
                onLongClick = onLongPress
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            // Left square 88dp thumbnail
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .background(LkBg3),
                contentAlignment = Alignment.Center
            ) {
                RemoteThumbBox(
                    thumbUrl = link.thumb,
                    faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=32",
                    fallbackLetter = (link.title.ifBlank { domain }).take(1).uppercase(),
                    domain = domain,
                    onLoadBitmap = actions.onLoadBitmap
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = domain,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LkText3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!categoryName.isNullOrBlank()) {
                        Text(
                            text = "· $categoryName",
                            fontSize = 10.5.sp,
                            color = LkText3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (link.title.isNotBlank()) {
                    Text(
                        text = link.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = LkText,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = domain,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        color = LkText3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (link.note.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { noteExpanded = !noteExpanded }
                    ) {
                        Text(
                            text = link.note,
                            fontSize = 10.5.sp,
                            color = LkText2,
                            lineHeight = 15.sp,
                            maxLines = if (noteExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (noteExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = LkText3,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        tags.forEach { t ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(LkBg4)
                                    .border(1.dp, LkBorder, RoundedCornerShape(20.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(t, fontSize = 9.sp, color = LkText3)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = LkBorder)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = LinkkuHelpers.formatRelativeTime(link.ts),
                fontSize = 10.sp,
                color = LkText3
            )
            Text(
                text = "Tahan untuk opsi",
                fontSize = 9.5.sp,
                color = LkText3.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
internal fun RemoteThumbBox(
    thumbUrl: String,
    faviconUrl: String,
    fallbackLetter: String,
    domain: String,
    onLoadBitmap: suspend (String) -> Bitmap?
) {
    var bitmap by remember(thumbUrl, faviconUrl) { mutableStateOf<Bitmap?>(null) }
    var isRealThumb by remember(thumbUrl) { mutableStateOf(false) }

    LaunchedEffect(thumbUrl, faviconUrl) {
        bitmap = null
        isRealThumb = false
        if (thumbUrl.isNotBlank()) {
            val b = onLoadBitmap(thumbUrl)
            if (b != null) {
                bitmap = b
                isRealThumb = true
                return@LaunchedEffect
            }
        }
        val fav = onLoadBitmap(faviconUrl)
        if (fav != null) {
            bitmap = fav
            isRealThumb = false
        }
    }

    val hue = remember(domain) { LinkkuHelpers.domainHue(domain) }
    val fallbackBg = remember(hue) { Color.hsl(hue, 0.16f, 0.13f) }

    val bmp = bitmap
    if (bmp != null && isRealThumb) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fallbackBg),
            contentAlignment = Alignment.Center
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, LkBorder2, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = fallbackLetter,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = LkText2
                    )
                }
            }
        }
    }
}

@Composable
internal fun LinkkuEmptyState(
    isSearch: Boolean,
    isCategory: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(LkBg3)
                .border(1.dp, LkBorder, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when {
                    isSearch -> Icons.Outlined.Search
                    isCategory -> Icons.Outlined.Folder
                    else -> Icons.Outlined.Link
                },
                contentDescription = null,
                tint = LkText3,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = when {
                isSearch -> "Tidak ditemukan"
                isCategory -> "Kategori kosong"
                else -> "Belum ada link"
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = LkText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                isSearch -> "Coba kata kunci lain"
                isCategory -> "Belum ada link di kategori ini"
                else -> "Simpan link favoritmu di sini, akses kapan saja."
            },
            fontSize = 11.5.sp,
            color = LkText3
        )
        if (!isSearch) {
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = if (isCategory) "Tap tombol + untuk menambah" else "Tap tombol + untuk mulai",
                fontSize = 10.5.sp,
                color = LkText3
            )
        }
    }
}

internal fun openUrlInBrowser(context: Context, rawUrl: String, onError: (String) -> Unit) {
    val clean = rawUrl.trim()
    val url = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        onError("Tidak dapat membuka tautan")
    }
}

internal fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Linkku URL", text))
}
