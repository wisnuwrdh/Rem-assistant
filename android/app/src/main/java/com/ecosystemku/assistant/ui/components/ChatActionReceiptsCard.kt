package com.ecosystemku.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.ChatActionReceiptItem
import com.ecosystemku.assistant.data.local.ChatContextTraceCodec
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans

@Composable
fun ChatActionReceiptsCard(
    receipts: List<ChatActionReceiptItem>,
    onOpenModule: (String) -> Unit,
    onUndoReceipt: (ChatActionReceiptItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (receipts.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        receipts.forEach { item ->
            val route = ChatContextTraceCodec.moduleRoute(item.kind)
            val canUndo = ChatContextTraceCodec.canUndo(item)
            val icon = when (item.kind.lowercase()) {
                "cuci" -> Icons.Outlined.AccountBalanceWallet
                "dailyos" -> Icons.Outlined.CheckCircle
                "kronik" -> Icons.AutoMirrored.Outlined.MenuBook
                "ideku" -> Icons.Outlined.Lightbulb
                "linkku" -> Icons.Outlined.Link
                "konten" -> Icons.Outlined.Campaign
                else -> Icons.Outlined.Psychology
            }
            val accent = if (item.undone) TextSubtle else SemanticSuccess

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SecondarySurface.copy(alpha = 0.92f))
                    .border(
                        1.dp,
                        if (item.undone) BorderSubtle else SemanticSuccess.copy(alpha = 0.28f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ChatContextTraceCodec.kindLabel(item.kind),
                            fontFamily = UiSans,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                        if (item.undone) {
                            Text(
                                text = "Dibatalkan",
                                fontFamily = UiSans,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = SemanticWarning
                            )
                        }
                    }
                    Text(
                        text = item.label,
                        fontFamily = UiSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (item.undone) TextSubtle else TextPrimary,
                        textDecoration = if (item.undone) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.detail.isNotBlank()) {
                        Text(
                            text = item.detail,
                            fontFamily = UiSans,
                            fontSize = 10.5.sp,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    if (canUndo) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, SemanticWarning.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                                .clickable { onUndoReceipt(item) }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Batal",
                                fontFamily = UiSans,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SemanticWarning
                            )
                        }
                    }
                    if (route != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(AccentBlue.copy(alpha = 0.14f))
                                .border(1.dp, AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(7.dp))
                                .clickable { onOpenModule(route) }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Buka",
                                fontFamily = UiSans,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue
                            )
                        }
                    }
                }
            }
        }
    }
}
