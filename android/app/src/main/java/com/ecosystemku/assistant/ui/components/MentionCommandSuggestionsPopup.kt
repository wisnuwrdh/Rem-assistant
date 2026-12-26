package com.ecosystemku.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.domain.asisten.ListeningCommandHelper
import com.ecosystemku.assistant.domain.asisten.MentionCommandKind
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.UiSans

@Composable
fun MentionCommandSuggestionsPopup(
    inputText: String,
    isThinking: Boolean,
    onApplyMention: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val mentionSuggestions = remember(inputText) {
        ListeningCommandHelper.getMentionSuggestions(inputText)
    }
    if (mentionSuggestions.isEmpty() || isThinking) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        mentionSuggestions.forEach { suggestion ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElevatedSurface)
                    .border(1.dp, AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable {
                        onApplyMention(
                            ListeningCommandHelper.applyCommandMention(inputText, suggestion.command)
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = when (suggestion.kind) {
                        MentionCommandKind.LISTENING_BOOK -> Icons.AutoMirrored.Outlined.MenuBook
                        MentionCommandKind.PLAY_MUSIC -> Icons.Outlined.MusicNote
                        MentionCommandKind.AMBIENT -> Icons.Outlined.GraphicEq
                        MentionCommandKind.TODO -> Icons.Outlined.CheckCircle
                        MentionCommandKind.HABIT -> Icons.Outlined.LocalFireDepartment
                        MentionCommandKind.CUCI -> Icons.Outlined.AccountBalanceWallet
                    },
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = suggestion.command,
                        fontFamily = UiSans,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentBlue
                    )
                    Text(
                        text = suggestion.description,
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
