package com.ecosystemku.assistant.device

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.ecosystemku.assistant.domain.asisten.TargetResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

sealed interface DeviceActionEvent {
    data class OpenUrl(val url: String) : DeviceActionEvent
    data class ShareText(val text: String) : DeviceActionEvent
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : DeviceActionEvent
    data class SetTimer(val seconds: Int, val label: String) : DeviceActionEvent
    data class AddCalendarEvent(
        val title: String,
        val startMs: Long,
        val endMs: Long,
        val location: String,
        val description: String
    ) : DeviceActionEvent
    data class OpenAppPackage(val packageName: String, val appLabel: String) : DeviceActionEvent
    data class OpenSystemSettings(val target: String) : DeviceActionEvent
    data class PlayLocalMusic(val query: String) : DeviceActionEvent
    data class PlayAmbient(val query: String, val durationMinutes: Int? = null) : DeviceActionEvent
    data object StopAmbient : DeviceActionEvent
    data class SetStageCostume(val query: String) : DeviceActionEvent
    data class SetStageParticle(val effectQuery: String, val densityQuery: String? = null) : DeviceActionEvent
    data class SetStageHidden(val hidden: Boolean) : DeviceActionEvent
    data class ControlMedia(val command: String) : DeviceActionEvent
    data object EndCall : DeviceActionEvent
    data class RequestPermission(val permission: String, val reasonLabel: String) : DeviceActionEvent
}

object AndroidDeviceBridge {

    private val APP_ALIASES: Map<String, List<String>> = mapOf(
        "wa" to listOf("whatsapp", "wa"),
        "whatsapp" to listOf("whatsapp", "wa"),
        "yt" to listOf("youtube"),
        "ig" to listOf("instagram"),
        "tele" to listOf("telegram"),
        "galeri" to listOf("galeri", "gallery", "photos", "foto"),
        "kamera" to listOf("kamera", "camera"),
        "kalkulator" to listOf("kalkulator", "calculator"),
        "jam" to listOf("jam", "clock"),
        "play store" to listOf("play store", "google play store", "google play"),
        "playstore" to listOf("play store", "google play store", "google play"),
        "setelan" to listOf("setelan", "pengaturan", "settings"),
        "pengaturan" to listOf("pengaturan", "setelan", "settings")
    )

    fun isExternalLaunchEvent(event: DeviceActionEvent): Boolean = when (event) {
        is DeviceActionEvent.OpenUrl,
        is DeviceActionEvent.ShareText,
        is DeviceActionEvent.SetAlarm,
        is DeviceActionEvent.SetTimer,
        is DeviceActionEvent.AddCalendarEvent,
        is DeviceActionEvent.OpenAppPackage,
        is DeviceActionEvent.OpenSystemSettings -> true
        is DeviceActionEvent.PlayLocalMusic,
        is DeviceActionEvent.PlayAmbient,
        DeviceActionEvent.StopAmbient,
        is DeviceActionEvent.SetStageCostume,
        is DeviceActionEvent.SetStageParticle,
        is DeviceActionEvent.SetStageHidden,
        is DeviceActionEvent.ControlMedia,
        DeviceActionEvent.EndCall,
        is DeviceActionEvent.RequestPermission -> false
    }

    fun executeAction(context: Context, event: DeviceActionEvent): String? {
        return when (event) {
            is DeviceActionEvent.OpenUrl -> openSafeUrl(context, event.url)
            is DeviceActionEvent.ShareText -> sharePlainText(context, event.text)
            is DeviceActionEvent.SetAlarm -> launchSystemAlarm(context, event.hour, event.minute, event.label)
            is DeviceActionEvent.SetTimer -> launchSystemTimer(context, event.seconds, event.label)
            is DeviceActionEvent.AddCalendarEvent -> launchAddCalendarEvent(
                context = context,
                title = event.title,
                startMs = event.startMs,
                endMs = event.endMs,
                location = event.location,
                description = event.description
            )
            is DeviceActionEvent.OpenAppPackage -> openInstalledPackage(context, event.packageName, event.appLabel)
            is DeviceActionEvent.OpenSystemSettings -> openSystemSettings(context, event.target)
            is DeviceActionEvent.PlayLocalMusic,
            is DeviceActionEvent.PlayAmbient,
            DeviceActionEvent.StopAmbient,
            is DeviceActionEvent.SetStageCostume,
            is DeviceActionEvent.SetStageParticle,
            is DeviceActionEvent.SetStageHidden,
            is DeviceActionEvent.ControlMedia,
            DeviceActionEvent.EndCall,
            is DeviceActionEvent.RequestPermission -> null
        }
    }

    fun queryLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
        }.getOrDefault(emptyList())

        val selfPkg = context.packageName
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isEmpty() || pkg == selfPkg) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                InstalledAppInfo(packageName = pkg, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun resolveInstalledApp(context: Context, appQuery: String): TargetResolution<InstalledAppInfo> {
        val apps = queryLaunchableApps(context)
        return matchInstalledApps(apps, appQuery)
    }

    fun matchInstalledApps(
        apps: List<InstalledAppInfo>,
        rawQuery: String
    ): TargetResolution<InstalledAppInfo> {
        val clean = rawQuery.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || apps.isEmpty()) return TargetResolution.NotFound

        val terms = buildList {
            add(clean)
            APP_ALIASES[clean]?.forEach { if (it !in this) add(it) }
        }

        val scored = apps.mapNotNull { app ->
            val lbl = app.label.trim().lowercase(Locale.ROOT)
            val pkg = app.packageName.trim().lowercase(Locale.ROOT)
            val lblWords = lbl.split(Regex("""[\s._-]+""")).filter { it.isNotEmpty() }
            var bestScore = 0
            for (term in terms) {
                val isPrimary = term == clean
                val score = when {
                    lbl == term || pkg == term -> if (isPrimary) 100 else 80
                    lbl.startsWith(term) -> if (isPrimary) 80 else 70
                    term in lblWords -> if (isPrimary) 65 else 55
                    term.length >= 4 && pkg.endsWith(".$term") -> 50
                    term.length >= 4 && lbl.contains(term) -> if (isPrimary) 45 else 35
                    else -> 0
                }
                if (score > bestScore) bestScore = score
            }
            if (bestScore > 0) app to bestScore else null
        }.sortedByDescending { it.second }

        if (scored.isEmpty()) return TargetResolution.NotFound
        val topScore = scored.first().second
        val topTier = scored.filter { it.second >= topScore - 15 && it.second >= 45 }.map { it.first }
        return when {
            topScore >= 95 && scored.count { it.second >= 95 } == 1 -> TargetResolution.Found(scored.first().first)
            topTier.size == 1 -> TargetResolution.Found(topTier.first())
            topTier.size > 1 -> TargetResolution.Ambiguous(topTier.take(6))
            else -> TargetResolution.NotFound
        }
    }

    fun listLaunchableApps(context: Context, query: String): String {
        val apps = queryLaunchableApps(context)
        if (apps.isEmpty()) return "Tidak ada aplikasi launcher lain yang terdeteksi."
        val clean = query.trim()
            .replace(Regex("""^(?:daftar\s+|list\s+|cari\s+|semua\s+)?(?:apps|aplikasi)\s*""", RegexOption.IGNORE_CASE), "")
            .trim()
            .lowercase(Locale.ROOT)
        val filtered = if (clean.isBlank()) {
            apps
        } else {
            val terms = listOf(clean) + APP_ALIASES[clean].orEmpty()
            apps.filter { app ->
                val hay = "${app.label} ${app.packageName}".lowercase(Locale.ROOT)
                terms.any { hay.contains(it) }
            }
        }
        val list = filtered.take(25)
        if (list.isEmpty()) {
            return "Tidak ditemukan aplikasi terpasang yang cocok dengan \"$clean\"."
        }
        return buildString {
            append("Aplikasi terpasang (${filtered.size} ditemukan, menampilkan ${list.size}):\n")
            list.forEach { app ->
                append("- ${app.label} (${app.packageName})\n")
            }
        }.trim()
    }

    fun openInstalledPackage(context: Context, packageName: String, appLabel: String = packageName): String? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return "Aplikasi $appLabel tidak memiliki layar utama untuk dibuka"
        return try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            null
        } catch (_: ActivityNotFoundException) {
            "Gagal membuka $appLabel"
        } catch (e: Exception) {
            e.message ?: "Gagal membuka $appLabel"
        }
    }

    fun resolveSystemSettingsAction(target: String): String {
        val q = target.trim().lowercase(Locale.ROOT)
        return when {
            q.contains("wifi") || q.contains("wi-fi") || q.contains("internet") || q.contains("jaringan") ->
                Settings.ACTION_WIFI_SETTINGS
            q.contains("bluetooth") || Regex("""\bbt\b""").containsMatchIn(q) || Regex("""\btws\b""").containsMatchIn(q) ->
                Settings.ACTION_BLUETOOTH_SETTINGS
            q.contains("lokasi") || q.contains("location") || q.contains("gps") ->
                Settings.ACTION_LOCATION_SOURCE_SETTINGS
            q.contains("baterai") || q.contains("battery") || q.contains("daya") ->
                Settings.ACTION_BATTERY_SAVER_SETTINGS
            q.contains("asisten") || q.contains("assistant") || q.contains("suara default") || q.contains("voice") ->
                Settings.ACTION_VOICE_INPUT_SETTINGS
            q.contains("suara") || q.contains("sound") || q.contains("audio") || q.contains("volume") ->
                Settings.ACTION_SOUND_SETTINGS
            q.contains("tampilan") || q.contains("layar") || q.contains("display") || q.contains("kecerahan") ->
                Settings.ACTION_DISPLAY_SETTINGS
            q.contains("notifikasi") || q.contains("notification") ->
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
                } else {
                    Settings.ACTION_APPLICATION_SETTINGS
                }
            q.contains("penyimpanan") || q.contains("storage") || q.contains("memori") ->
                Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            q.contains("tanggal") || q.contains("date") || q.contains("waktu") || q.contains("jam") ->
                Settings.ACTION_DATE_SETTINGS
            q.contains("aplikasi") || q.contains("apps") || Regex("""\bapp\b""").containsMatchIn(q) ->
                Settings.ACTION_APPLICATION_SETTINGS
            q.contains("keamanan") || q.contains("security") || q.contains("sidik jari") || q.contains("biometrik") ->
                Settings.ACTION_SECURITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
    }

    fun isDefaultDigitalAssistant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }
        }
        val activeAssistant = runCatching {
            Settings.Secure.getString(context.contentResolver, "assistant")
                ?: Settings.Secure.getString(context.contentResolver, "voice_interaction_service")
        }.getOrNull().orEmpty()
        return activeAssistant.contains(context.packageName)
    }

    fun createRequestAssistantRoleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
        if (!roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) || roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            return null
        }
        return runCatching { roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT) }.getOrNull()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }
            .getOrDefault(true)
    }

    fun createIgnoreBatteryOptimizationsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun openSystemSettings(context: Context, target: String): String? {
        val action = resolveSystemSettingsAction(target)
        val fallbacks = buildList {
            add(action)
            if (action == Settings.ACTION_VOICE_INPUT_SETTINGS) {
                add(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            }
            add(Settings.ACTION_SETTINGS)
        }.distinct()
        for (candidate in fallbacks) {
            try {
                val intent = Intent(candidate).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return null
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (e: Exception) {
                return e.message ?: "Gagal membuka Pengaturan sistem"
            }
        }
        return "Gagal membuka Pengaturan sistem"
    }

    fun openSafeUrl(context: Context, rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: return "URL tidak valid"
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return "Hanya URL http/https yang diizinkan"
        }
        if (uri.host.isNullOrBlank()) {
            return "Host URL tidak valid"
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            "Tidak ada browser yang dapat membuka URL"
        } catch (e: Exception) {
            e.message ?: "Gagal membuka URL"
        }
    }

    fun sharePlainText(context: Context, text: String): String? {
        val clean = text.trim()
        if (clean.isEmpty()) return "Teks bagikan kosong"
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, clean)
            }
            val chooser = Intent.createChooser(sendIntent, "Bagikan dari Rem").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            null
        } catch (e: Exception) {
            e.message ?: "Gagal membuka menu bagikan"
        }
    }

    fun launchSystemAlarm(context: Context, hour: Int, minute: Int, label: String): String? {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                if (label.isNotBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.take(80))
                }
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            "Tidak ada aplikasi Jam yang mendukung set alarm"
        } catch (e: Exception) {
            e.message ?: "Gagal membuka pengaturan alarm"
        }
    }

    fun launchSystemTimer(context: Context, seconds: Int, label: String): String? {
        val safeSec = seconds.coerceIn(1, 86_400)
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, safeSec)
                if (label.isNotBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.take(80))
                }
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            "Tidak ada aplikasi Jam yang mendukung set timer"
        } catch (e: Exception) {
            e.message ?: "Gagal membuka pengaturan timer"
        }
    }

    fun launchAddCalendarEvent(
        context: Context,
        title: String,
        startMs: Long,
        endMs: Long,
        location: String,
        description: String
    ): String? {
        return try {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Jadwal dari Rem" })
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs.coerceAtLeast(startMs + 1_800_000L))
                if (location.isNotBlank()) {
                    putExtra(CalendarContract.Events.EVENT_LOCATION, location)
                }
                if (description.isNotBlank()) {
                    putExtra(CalendarContract.Events.DESCRIPTION, description)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            "Tidak ada aplikasi Kalender di perangkat"
        } catch (e: Exception) {
            e.message ?: "Gagal membuka Kalender"
        }
    }

    fun readBatteryStatus(context: Context): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val pct = run {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt()
            else bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
        }
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1

        val statusStr = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> {
                val src = when (plugged) {
                    BatteryManager.BATTERY_PLUGGED_AC -> "AC"
                    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Nirkabel"
                    else -> "Charger"
                }
                "Sedang diisi ($src)"
            }
            BatteryManager.BATTERY_STATUS_FULL -> "Penuh"
            BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Tidak sedang diisi"
            else -> "Status tidak diketahui"
        }
        val pctLabel = if (pct >= 0) "$pct%" else "tidak terbaca"
        val tempLabel = if (tempTenths > 0) ", suhu ${String.format(Locale.US, "%.1f", tempTenths / 10f)}°C" else ""
        return "Baterai perangkat: $pctLabel ($statusStr$tempLabel)."
    }

    fun hasCalendarPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun readCalendarEvents(context: Context, targetDateStr: String? = null): String = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) {
            return@withContext "Izin membaca Kalender (READ_CALENDAR) belum diberikan. Sampaikan ke Tuan untuk mengizinkan akses Kalender agar Rem bisa mengecek jadwal."
        }
        val zone = ZoneId.systemDefault()
        val parsedDate = targetDateStr?.trim()?.takeIf { Regex("""^\d{4}-\d{2}-\d{2}$""").matches(it) }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val startDate = parsedDate ?: LocalDate.now(zone)
        val endDate = if (parsedDate != null) parsedDate.plusDays(1) else startDate.plusDays(7)
        val startMs = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = endDate.atStartOfDay(zone).toInstant().toEpochMilli()

        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION
        )

        val items = mutableListOf<String>()
        val timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
        val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.getDefault())

        runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, startMs)
            android.content.ContentUris.appendId(builder, endMs)
            context.contentResolver.query(
                builder.build(),
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val idxLoc = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                while (cursor.moveToNext() && items.size < 20) {
                    val title = if (idxTitle >= 0) cursor.getString(idxTitle).orEmpty().ifBlank { "(Tanpa judul)" } else "(Tanpa judul)"
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else begin
                    val allDay = idxAllDay >= 0 && cursor.getInt(idxAllDay) == 1
                    val loc = if (idxLoc >= 0) cursor.getString(idxLoc).orEmpty().trim() else ""
                    val whenLabel = if (allDay) {
                        "${Instant.ofEpochMilli(begin).atZone(zone).toLocalDate().format(dateFmt)} (seharian)"
                    } else {
                        val bZdt = Instant.ofEpochMilli(begin).atZone(zone)
                        val eZdt = Instant.ofEpochMilli(end).atZone(zone)
                        "${bZdt.format(timeFmt)}-${String.format(Locale.US, "%02d:%02d", eZdt.hour, eZdt.minute)}"
                    }
                    val locPart = if (loc.isNotBlank()) " @ $loc" else ""
                    items.add("- $whenLabel: $title$locPart")
                }
            }
        }.onFailure { err ->
            return@withContext "Gagal membaca kalender perangkat: ${err.message ?: "error"}"
        }

        if (items.isEmpty()) {
            val rangeDesc = if (parsedDate != null) "tanggal $startDate" else "7 hari ke depan ($startDate s.d. ${endDate.minusDays(1)})"
            "Kalender perangkat: tidak ada jadwal pada $rangeDesc."
        } else {
            val rangeDesc = if (parsedDate != null) "tanggal $startDate" else "7 hari ke depan"
            "Jadwal Kalender Perangkat ($rangeDesc, ${items.size} acara):\n${items.joinToString("\n")}"
        }
    }

    suspend fun readTodayCalendarEventsForProactive(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<com.ecosystemku.assistant.notifications.ProactiveCalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) return@withContext emptyList()
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val startMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION
        )
        val out = mutableListOf<com.ecosystemku.assistant.notifications.ProactiveCalendarEvent>()
        runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, startMs)
            android.content.ContentUris.appendId(builder, endMs)
            context.contentResolver.query(
                builder.build(),
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val idxLoc = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                while (cursor.moveToNext() && out.size < 15) {
                    val title = if (idxTitle >= 0) cursor.getString(idxTitle).orEmpty().trim() else ""
                    if (title.isEmpty()) continue
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else begin
                    val allDay = idxAllDay >= 0 && cursor.getInt(idxAllDay) == 1
                    val loc = if (idxLoc >= 0) cursor.getString(idxLoc).orEmpty().trim() else ""
                    out.add(
                        com.ecosystemku.assistant.notifications.ProactiveCalendarEvent(
                            title = title,
                            beginMs = begin,
                            endMs = end,
                            allDay = allDay,
                            location = loc
                        )
                    )
                }
            }
        }
        out
    }

    suspend fun readCoarseLocation(context: Context, optInEnabled: Boolean): String = withContext(Dispatchers.IO) {
        if (!optInEnabled) {
            return@withContext "Akses lokasi belum diaktifkan. Tuan dapat mengaktifkan 'Izinkan Rem Baca Lokasi' di tab Setelan terlebih dahulu."
        }
        if (!hasLocationPermission(context)) {
            return@withContext "Izin lokasi (ACCESS_COARSE_LOCATION) belum diberikan di perangkat. Sampaikan ke Tuan untuk mengizinkan akses lokasi."
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext "Layanan lokasi perangkat tidak tersedia."

        val providers = buildList {
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        val bestLast: Location? = providers.mapNotNull { prov ->
            runCatching {
                @Suppress("MissingPermission")
                lm.getLastKnownLocation(prov)
            }.getOrNull()
        }.maxByOrNull { it.time }

        if (bestLast == null) {
            return@withContext "Lokasi terakhir perangkat belum tersedia (pastikan GPS/Lokasi perangkat aktif)."
        }

        val lat = bestLast.latitude
        val lon = bestLast.longitude
        val placeLabel = resolveGeocoderLabel(context, lat, lon)
        val coordStr = String.format(Locale.US, "%.4f, %.4f", lat, lon)
        if (placeLabel.isNotBlank()) {
            "Perkiraan lokasi perangkat saat ini: $placeLabel (koordinat sekitar $coordStr)."
        } else {
            "Perkiraan lokasi perangkat saat ini: koordinat sekitar $coordStr."
        }
    }

    private suspend fun resolveGeocoderLabel(context: Context, lat: Double, lon: Double): String {
        if (!Geocoder.isPresent()) return ""
        val geocoder = Geocoder(context, Locale("id", "ID"))
        return withTimeoutOrNull(2_500L) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lon, 1) { list ->
                            val addr = list.firstOrNull()
                            val label = listOfNotNull(
                                addr?.subLocality?.takeIf { it.isNotBlank() },
                                addr?.locality?.takeIf { it.isNotBlank() },
                                addr?.subAdminArea?.takeIf { it.isNotBlank() },
                                addr?.adminArea?.takeIf { it.isNotBlank() },
                                addr?.countryName?.takeIf { it.isNotBlank() }
                            ).distinct().joinToString(", ")
                            if (cont.isActive) cont.resume(label)
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val addr = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                    listOfNotNull(
                        addr?.subLocality?.takeIf { it.isNotBlank() },
                        addr?.locality?.takeIf { it.isNotBlank() },
                        addr?.subAdminArea?.takeIf { it.isNotBlank() },
                        addr?.adminArea?.takeIf { it.isNotBlank() },
                        addr?.countryName?.takeIf { it.isNotBlank() }
                    ).distinct().joinToString(", ")
                }
            }.getOrDefault("")
        }.orEmpty()
    }
}
