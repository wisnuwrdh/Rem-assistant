package com.ecosystemku.assistant.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngine
import com.ecosystemku.assistant.domain.stresstest.StressHorizon
import com.ecosystemku.assistant.domain.stresstest.StressTestReport
import com.ecosystemku.assistant.domain.stresstest.StressTestScenario
import com.ecosystemku.assistant.domain.stresstest.StressTestSnapshot
import com.ecosystemku.assistant.domain.stresstest.StressVerdict
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class StressPreviewMode {
    WISHLIST,
    IDEA_PROJECT,
    KONTEN_TARGET
}

@Composable
fun StressTestPreviewSheet(
    initialScenario: StressTestScenario,
    mode: StressPreviewMode,
    snapshotProvider: suspend () -> StressTestSnapshot,
    onDiscussWithRem: (StressTestReport, StressTestScenario) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = true, onBack = onDismiss)

    var snapshot by remember { mutableStateOf<StressTestSnapshot?>(null) }
    var horizon by remember(initialScenario) { mutableStateOf(initialScenario.horizon) }
    var wishlistOption by remember(initialScenario) { mutableIntStateOf(0) } // 0=Tunai, 1=Cicil 6 bln, 2=Tunda 2 bln
    var ideaLoadOption by remember(initialScenario) { mutableIntStateOf(1) } // 0=3h, 1=7h, 2=12h
    var kontenTarget by remember(initialScenario) {
        mutableIntStateOf((initialScenario.targetWeeklyContent ?: 3).coerceIn(1, 7))
    }

    val activeScenario = remember(initialScenario, mode, horizon, wishlistOption, ideaLoadOption, kontenTarget) {
        when (mode) {
            StressPreviewMode.WISHLIST -> {
                val baseAmount = initialScenario.oneTimeSpendRupiah
                when (wishlistOption) {
                    1 -> initialScenario.copy(
                        title = "${initialScenario.title} (Cicil 6 Bln)",
                        horizon = horizon,
                        oneTimeSpendRupiah = 0L,
                        monthlyCostDeltaRupiah = (baseAmount / 6L).coerceAtLeast(1L),
                        delayStartMonths = 0
                    )
                    2 -> initialScenario.copy(
                        title = "${initialScenario.title} (Tunda 2 Bln)",
                        horizon = horizon,
                        oneTimeSpendRupiah = baseAmount,
                        monthlyCostDeltaRupiah = 0L,
                        delayStartMonths = 2
                    )
                    else -> initialScenario.copy(
                        title = "${initialScenario.title} (Tunai)",
                        horizon = horizon,
                        oneTimeSpendRupiah = baseAmount,
                        monthlyCostDeltaRupiah = 0L,
                        delayStartMonths = 0
                    )
                }
            }
            StressPreviewMode.IDEA_PROJECT -> {
                val (hours, todos, label) = when (ideaLoadOption) {
                    0 -> Triple(3f, 1, "Ringan +3j/mgg")
                    2 -> Triple(12f, 4, "Berat +12j/mgg")
                    else -> Triple(7f, 2, "Sedang +7j/mgg")
                }
                initialScenario.copy(
                    title = "${initialScenario.title} ($label)",
                    horizon = horizon,
                    addedActiveProjects = 1,
                    addedWeeklyHours = hours,
                    addedWeeklyTodos = todos
                )
            }
            StressPreviewMode.KONTEN_TARGET -> {
                initialScenario.copy(
                    title = "Target $kontenTarget Konten/Minggu",
                    horizon = horizon,
                    targetWeeklyContent = kontenTarget
                )
            }
        }
    }

    var report by remember { mutableStateOf<StressTestReport?>(null) }

    LaunchedEffect(initialScenario) {
        snapshot = withContext(Dispatchers.IO) { snapshotProvider() }
    }

    LaunchedEffect(snapshot, activeScenario) {
        val snap = snapshot ?: return@LaunchedEffect
        report = withContext(Dispatchers.Default) {
            FutureStressTestEngine.evaluate(snap, activeScenario)
        }
    }

    val blocker = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6000000))
            .clickable(interactionSource = blocker, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "UJI DAMPAK (0-TOKEN)",
                        color = AccentBlue,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = activeScenario.title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(ElevatedSurface)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = TextMuted, modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick tweak controls per mode
            when (mode) {
                StressPreviewMode.WISHLIST -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("Beli Tunai", "Cicil 6 Bln", "Tunda 2 Bln").forEachIndexed { idx, label ->
                            StressChip(
                                label = label,
                                selected = wishlistOption == idx,
                                onClick = { wishlistOption = idx },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                StressPreviewMode.IDEA_PROJECT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("Ringan +3j", "Sedang +7j", "Berat +12j").forEachIndexed { idx, label ->
                            StressChip(
                                label = label,
                                selected = ideaLoadOption == idx,
                                onClick = { ideaLoadOption = idx },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                StressPreviewMode.KONTEN_TARGET -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Target tayang mingguan", color = TextMuted, fontSize = 12.sp)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(DominantBg)
                                    .clickable { if (kontenTarget > 1) kontenTarget-- },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Remove, null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                            }
                            Text("$kontenTarget / mgg", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(DominantBg)
                                    .clickable { if (kontenTarget < 7) kontenTarget++ },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Add, null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Horizon selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StressHorizon.entries.forEach { h ->
                    StressChip(
                        label = "${h.days} Hari",
                        selected = horizon == h,
                        onClick = { horizon = h },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val curReport = report
            if (curReport == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = AccentBlue)
                }
            } else {
                val verdictColor = verdictColorFor(curReport.overallVerdict)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Overall verdict banner
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(verdictColor.copy(alpha = 0.14f))
                            .border(1.dp, verdictColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Putusan: ${curReport.overallVerdict.label.uppercase()}",
                                color = verdictColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val bookSuffix = curReport.resolvedBookName?.let { " · Buku $it" }.orEmpty()
                            Text(
                                text = "Proyeksi ${curReport.horizonDays} hari$bookSuffix",
                                color = TextMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    if (curReport.confidenceNote.isNotBlank()) {
                        Text(
                            text = curReport.confidenceNote,
                            color = SemanticWarning,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    }

                    // Impacted domains first, then informational
                    val sortedDomains = curReport.domainImpacts.sortedByDescending { it.isImpactedByScenario }
                    sortedDomains.forEach { d ->
                        val col = if (d.isImpactedByScenario) verdictColorFor(d.verdict) else TextSubtle
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(d.domain, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (d.isImpactedByScenario) d.verdict.label else "Info",
                                    color = col,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(d.headline, color = TextMuted, fontSize = 11.5.sp)
                            d.metrics.forEach { m ->
                                Text("• $m", color = TextPrimary.copy(alpha = 0.88f), fontSize = 11.sp)
                            }
                            d.risks.forEach { r ->
                                Text("! $r", color = col, fontSize = 11.sp)
                            }
                        }
                    }

                    if (curReport.dominoEffects.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElevatedSurface)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Efek Domino", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            curReport.dominoEffects.forEach { eff ->
                                Text("• $eff", color = TextMuted, fontSize = 11.sp)
                            }
                        }
                    }

                    if (curReport.alternativesSuggested.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElevatedSurface)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Pembanding Cepat", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            curReport.alternativesSuggested.forEach { alt ->
                                Text("• $alt", color = TextMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentBlue)
                        .clickable { onDiscussWithRem(curReport, activeScenario) }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Diskusikan di Chat Rem",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StressChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) AccentBlue.copy(alpha = 0.18f) else ElevatedSurface)
            .border(1.dp, if (selected) AccentBlue else BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) AccentBlue else TextMuted,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun verdictColorFor(verdict: StressVerdict): Color = when (verdict) {
    StressVerdict.AMAN -> SemanticSuccess
    StressVerdict.KUNING -> SemanticWarning
    StressVerdict.MERAH -> SemanticDanger
}
