package com.ecosystemku.assistant.ui.setelan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.notifications.ProactiveCategory
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans

/**
 * Konten sub-halaman Setelan -> Notifikasi & Izin (Pengingat Daily OS,
 * WorkManager proaktif 0-token, jam tenang, serta izin kalender/lokasi/asisten/mikrofon).
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.setelanNotifIzinItems(
    profileName: String,
    hasNotifPerm: Boolean,
    notifHabitEnabled: Boolean,
    notifTodoEnabled: Boolean,
    notifHabitTime: String,
    notifTodoTime: String,
    proactiveNotifEnabled: Boolean,
    proactiveFinanceEnabled: Boolean,
    proactiveHabitsEnabled: Boolean,
    proactiveReflectionEnabled: Boolean,
    proactiveIdeasEnabled: Boolean,
    proactiveCalendarEnabled: Boolean,
    proactiveQuietStart: String,
    proactiveQuietEnd: String,
    hasCalPerm: Boolean,
    deviceLocationOptIn: Boolean,
    hasLocPerm: Boolean,
    isDefaultAssist: Boolean,
    twsAssistDirectCallEnabled: Boolean,
    hasMicPerm: Boolean,
    hasBatteryIgnoreOptIn: Boolean,
    onPickTime: (current: String, subtitle: String, onPicked: (String) -> Unit) -> Unit,
    onSetNotifTimes: (String, String) -> Unit,
    onToggleNotifHabit: (Boolean) -> Unit,
    onToggleNotifTodo: (Boolean) -> Unit,
    onToggleProactiveNotif: (Boolean) -> Unit,
    onSetProactiveCategoryEnabled: (ProactiveCategory, Boolean) -> Unit,
    onSetProactiveQuietHours: (String, String) -> Unit,
    onCheckProactiveClick: () -> Unit,
    onTestNotificationClick: () -> Unit,
    onRequestCalPermission: () -> Unit,
    onToggleDeviceLocation: () -> Unit,
    onRequestAssistRole: () -> Unit,
    onToggleTwsAssistDirectCall: (Boolean) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestBatteryIgnore: () -> Unit
) {
    val defaultDailySubtitle = "Rem akan mengingatkan $profileName setiap hari"

    // 4. Notifikasi (AlarmManager, WorkManager Proaktif, & Runtime Permission)
    item(key = "notif_izin_notifications") {
        SettingsSection(
            title = "NOTIFIKASI",
            badgeText = if (hasNotifPerm && (notifHabitEnabled || notifTodoEnabled || proactiveNotifEnabled)) {
                "Izin Aktif"
            } else {
                null
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NotificationRow(
                    title = "Pengingat Habit",
                    subtitle = "Sesuai hari aktif Daily OS",
                    time = notifHabitTime,
                    enabled = notifHabitEnabled,
                    onTimeClick = {
                        onPickTime(notifHabitTime, defaultDailySubtitle) { picked ->
                            onSetNotifTimes(picked, notifTodoTime)
                        }
                    },
                    onToggle = onToggleNotifHabit
                )
                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                NotificationRow(
                    title = "Pengingat To-Do",
                    subtitle = "Hanya jika ada tugas pending",
                    time = notifTodoTime,
                    enabled = notifTodoEnabled,
                    onTimeClick = {
                        onPickTime(notifTodoTime, defaultDailySubtitle) { picked ->
                            onSetNotifTimes(notifHabitTime, picked)
                        }
                    },
                    onToggle = onToggleNotifTodo
                )
                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                // Notifikasi Proaktif Lintas Modul (0-token WorkManager)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleProactiveNotif(!proactiveNotifEnabled) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Notifikasi Proaktif Lintas Modul",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Cek lokal tiap 4 jam • maks 2/hari (0-token)",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                    NotifSwitchPill(checked = proactiveNotifEnabled)
                }

                if (proactiveNotifEnabled) {
                    val categoryOptions = listOf(
                        Triple(ProactiveCategory.FINANCE, "Keuangan", proactiveFinanceEnabled),
                        Triple(ProactiveCategory.HABITS, "Habit & To-Do", proactiveHabitsEnabled),
                        Triple(ProactiveCategory.REFLECTION, "Kronik", proactiveReflectionEnabled),
                        Triple(ProactiveCategory.IDEAS, "IdeKu", proactiveIdeasEnabled),
                        Triple(ProactiveCategory.CALENDAR, "Kalender", proactiveCalendarEnabled)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categoryOptions.forEach { (cat, chipLabel, isOn) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isOn) AccentBlue.copy(alpha = 0.16f) else ElevatedSurface)
                                    .border(
                                        1.dp,
                                        if (isOn) AccentBlue.copy(alpha = 0.5f) else BorderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSetProactiveCategoryEnabled(cat, !isOn) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = chipLabel,
                                    fontFamily = UiSans,
                                    fontSize = 11.sp,
                                    fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isOn) AccentBlue else TextMuted
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Jam Tenang (Quiet Hours)",
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            color = TextMuted
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QuietHourChip(
                                time = proactiveQuietStart,
                                onClick = {
                                    onPickTime(
                                        proactiveQuietStart,
                                        "Mulai jam tenang notifikasi proaktif"
                                    ) { picked ->
                                        onSetProactiveQuietHours(picked, proactiveQuietEnd)
                                    }
                                }
                            )
                            Text("–", fontFamily = UiSans, fontSize = 11.5.sp, color = TextSubtle)
                            QuietHourChip(
                                time = proactiveQuietEnd,
                                onClick = {
                                    onPickTime(
                                        proactiveQuietEnd,
                                        "Selesai jam tenang notifikasi proaktif"
                                    ) { picked ->
                                        onSetProactiveQuietHours(proactiveQuietStart, picked)
                                    }
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCheckProactiveClick)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Cek Proaktif",
                            fontFamily = UiSans,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onTestNotificationClick)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Test Notifikasi",
                            fontFamily = UiSans,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = AccentBlue
                        )
                    }
                }
            }
        }
    }

    // 4b. Akses Perangkat (Kalender, Lokasi, Asisten Default, Mikrofon, Baterai)
    item(key = "notif_izin_permissions") {
        SettingsSection(
            title = "AKSES PERANGKAT",
            badgeText = if (hasCalPerm || (deviceLocationOptIn && hasLocPerm) || isDefaultAssist) "Aktif" else null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DevicePermissionRow(
                    title = "Baca Kalender",
                    subtitle = if (hasCalPerm) {
                        "Rem dapat mengecek jadwal kalender perangkat"
                    } else {
                        "Perlu izin baca kalender agar Rem bisa cek agenda"
                    },
                    granted = hasCalPerm,
                    grantedLabel = "Diizinkan",
                    actionLabel = "Izinkan",
                    alwaysShowAction = false,
                    onAction = onRequestCalPermission
                )

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Izinkan Rem Baca Lokasi",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Opsional • Lokasi perkiraan hanya dibaca saat ditanya",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                    NotifSwitchPill(
                        checked = deviceLocationOptIn && hasLocPerm,
                        modifier = Modifier.clickable(onClick = onToggleDeviceLocation)
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                DevicePermissionRow(
                    title = "Asisten Digital Default",
                    subtitle = if (isDefaultAssist) {
                        "Aktif • Tahan tombol Home untuk memanggil Rem (pastikan gesture Asisten aktif di Setelan Navigasi)"
                    } else {
                        "Ketuk Atur lalu pilih Asisten Rem agar muncul saat menekan tahan tombol Home"
                    },
                    granted = isDefaultAssist,
                    grantedLabel = "Aktif",
                    actionLabel = if (isDefaultAssist) "Setelan" else "Atur",
                    alwaysShowAction = true,
                    onAction = onRequestAssistRole
                )

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleTwsAssistDirectCall(!twsAssistDirectCallEnabled) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Ketuk Asisten TWS → Mode Telepon",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Saat TWS tersambung, gesture Asisten TWS langsung masuk Mode Telepon; tahan tombol Home tetap buka overlay Tanya Rem",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                    NotifSwitchPill(checked = twsAssistDirectCallEnabled)
                }

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                DevicePermissionRow(
                    title = "Izin Mikrofon",
                    subtitle = if (hasMicPerm) {
                        "Aktif • Diperlukan untuk Mode Telepon & input suara"
                    } else {
                        "Diperlukan agar Mode Telepon & input suara Rem bisa mendengar suaramu"
                    },
                    granted = hasMicPerm,
                    grantedLabel = "Diizinkan",
                    actionLabel = "Izinkan",
                    alwaysShowAction = false,
                    onAction = onRequestMicPermission
                )

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                DevicePermissionRow(
                    title = "Abaikan Optimasi Baterai",
                    subtitle = if (hasBatteryIgnoreOptIn) {
                        "Aktif • Jaringan & Mode Telepon tetap stabil saat layar HP mati"
                    } else {
                        "Disarankan agar HP (HiOS) tidak memutus Mode Telepon saat layar mati"
                    },
                    granted = hasBatteryIgnoreOptIn,
                    grantedLabel = "Tanpa Batas",
                    actionLabel = "Atur",
                    alwaysShowAction = false,
                    onAction = onRequestBatteryIgnore
                )
            }
        }
    }
}

@Composable
internal fun NotifSwitchPill(
    checked: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = Modifier
            .width(42.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) AccentBlue else ElevatedSurface)
            .border(1.dp, if (checked) AccentBlue else BorderLight, RoundedCornerShape(50))
            .then(modifier)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(if (checked) DominantBg else TextMuted)
        )
    }
}

@Composable
private fun QuietHourChip(
    time: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ElevatedSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = time,
            fontFamily = UiSans,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary
        )
    }
}

@Composable
private fun DevicePermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    grantedLabel: String,
    actionLabel: String,
    alwaysShowAction: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontFamily = UiSans,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                fontFamily = UiSans,
                fontSize = 11.sp,
                color = TextMuted
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (granted) {
                NestedPill {
                    Text(
                        text = grantedLabel,
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = SemanticSuccess,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            if (!granted || alwaysShowAction) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = actionLabel,
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccentBlue
                    )
                }
            }
        }
    }
}
