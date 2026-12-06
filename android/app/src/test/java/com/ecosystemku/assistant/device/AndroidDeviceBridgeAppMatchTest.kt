package com.ecosystemku.assistant.device

import android.provider.Settings
import com.ecosystemku.assistant.domain.asisten.TargetResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidDeviceBridgeAppMatchTest {
    private val sampleApps = listOf(
        InstalledAppInfo("com.whatsapp", "WhatsApp"),
        InstalledAppInfo("com.whatsapp.w4b", "WA Business"),
        InstalledAppInfo("com.google.android.youtube", "YouTube"),
        InstalledAppInfo("com.instagram.android", "Instagram")
    )

    @Test
    fun exactAndAliasMatchesResolveUnambiguously() {
        val yt = AndroidDeviceBridge.matchInstalledApps(sampleApps, "yt")
        assertTrue(yt is TargetResolution.Found)
        assertEquals("com.google.android.youtube", (yt as TargetResolution.Found).item.packageName)

        val ig = AndroidDeviceBridge.matchInstalledApps(sampleApps, "ig")
        assertTrue(ig is TargetResolution.Found)
        assertEquals("com.instagram.android", (ig as TargetResolution.Found).item.packageName)

        val exactWab = AndroidDeviceBridge.matchInstalledApps(sampleApps, "WA Business")
        assertTrue(exactWab is TargetResolution.Found)
        assertEquals("com.whatsapp.w4b", (exactWab as TargetResolution.Found).item.packageName)
    }

    @Test
    fun ambiguousWaQueryReturnsBothWhatsAppCandidates() {
        val res = AndroidDeviceBridge.matchInstalledApps(sampleApps, "wa")
        assertTrue(res is TargetResolution.Ambiguous)
        val labels = (res as TargetResolution.Ambiguous).candidates.map { it.label }
        assertTrue("WhatsApp" in labels && "WA Business" in labels)
    }

    @Test
    fun missingAppReturnsNotFound() {
        val res = AndroidDeviceBridge.matchInstalledApps(sampleApps, "AplikasiFiktif")
        assertTrue(res is TargetResolution.NotFound)

        val unrelatedApps = listOf(
            InstalledAppInfo("org.thoughtcrime.securesms", "Signal"),
            InstalledAppInfo("com.figma.mirror", "Figma"),
            InstalledAppInfo("org.python.app", "Python"),
            InstalledAppInfo("com.example.pinjaman", "Pinjaman Cepat")
        )
        assertTrue(AndroidDeviceBridge.matchInstalledApps(unrelatedApps, "ig") is TargetResolution.NotFound)
        assertTrue(AndroidDeviceBridge.matchInstalledApps(unrelatedApps, "yt") is TargetResolution.NotFound)
        assertTrue(AndroidDeviceBridge.matchInstalledApps(unrelatedApps, "jam") is TargetResolution.NotFound)
    }

    @Test
    fun systemSettingsKeywordsMapToExpectedActions() {
        assertEquals(Settings.ACTION_WIFI_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("wifi"))
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("bluetooth"))
        assertEquals(Settings.ACTION_VOICE_INPUT_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("asisten"))
        assertEquals(Settings.ACTION_VOICE_INPUT_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("suara default"))
        assertEquals(Settings.ACTION_BATTERY_SAVER_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("baterai"))
        assertEquals(Settings.ACTION_DATE_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("tanggal"))
        assertEquals(Settings.ACTION_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("sesuatu_umum"))
    }

    @Test
    fun externalLaunchEventClassificationExcludesPermissionRequests() {
        assertTrue(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.OpenAppPackage("com.whatsapp", "WhatsApp")))
        assertTrue(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.OpenSystemSettings("wifi")))
        assertTrue(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.OpenUrl("https://example.com")))
        assertFalse(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.RequestPermission("perm", "lbl")))
    }
}
