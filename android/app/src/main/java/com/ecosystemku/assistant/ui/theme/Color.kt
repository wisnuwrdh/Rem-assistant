package com.ecosystemku.assistant.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

var isEcosystemLightTheme by mutableStateOf(false)

// ── 60-30-10 Design Tokens (Reactive Dark / Light) ──────────────────────
val DominantBg: Color
    get() = if (isEcosystemLightTheme) Color(0xFFF3F5F8) else Color(0xFF0F0E0C)
val SecondarySurface: Color
    get() = if (isEcosystemLightTheme) Color(0xFFFFFFFF) else Color(0xFF1A1917)
val ElevatedSurface: Color
    get() = if (isEcosystemLightTheme) Color(0xFFEDF1F7) else Color(0xFF232220)
val AccentBlue: Color
    get() = if (isEcosystemLightTheme) Color(0xFF336BE3) else Color(0xFF5B9CF6)

val TextPrimary: Color
    get() = if (isEcosystemLightTheme) Color(0xFF151922) else Color(0xFFF0EFE9)
val TextMuted: Color
    get() = if (isEcosystemLightTheme) Color(0xFF5A6373) else Color(0xFF9A9994)
val TextSubtle: Color
    get() = if (isEcosystemLightTheme) Color(0xFF8A93A3) else Color(0xFF6B6A67)
val BorderSubtle: Color
    get() = if (isEcosystemLightTheme) Color(0x12151922) else Color(0x0FFFFFFF)
val BorderLight: Color
    get() = if (isEcosystemLightTheme) Color(0x1F151922) else Color(0x1EFFFFFF)

// ── Status & Semantic Tokens ────────────────────────────────────────────
val StatusOnline: Color
    get() = if (isEcosystemLightTheme) Color(0xFF16A34A) else Color(0xFF4ADE80)
val StatusSpeaking: Color
    get() = if (isEcosystemLightTheme) Color(0xFF2563EB) else Color(0xFF60A5FA)
val SemanticSuccess: Color
    get() = if (isEcosystemLightTheme) Color(0xFF16A34A) else Color(0xFF22C55E)
val SemanticWarning: Color
    get() = if (isEcosystemLightTheme) Color(0xFFD97706) else Color(0xFFF59E0B)
val SemanticDanger: Color
    get() = if (isEcosystemLightTheme) Color(0xFFDC2626) else Color(0xFFEF4444)

// ── Module Accents ──────────────────────────────────────────────────────
val AppDailyOs: Color
    get() = if (isEcosystemLightTheme) Color(0xFF1E7E72) else Color(0xFF2F8F83)
val AppIdeKu: Color
    get() = if (isEcosystemLightTheme) Color(0xFF4F46E5) else Color(0xFF6366F1)
val AppKronik: Color
    get() = if (isEcosystemLightTheme) Color(0xFFA17B1A) else Color(0xFFC9A84C)
val AppCuciMoney: Color
    get() = if (isEcosystemLightTheme) Color(0xFF24527E) else Color(0xFF2F5D8A)
val AppCuciMoneyLight: Color
    get() = if (isEcosystemLightTheme) Color(0xFF2B6CB0) else Color(0xFF5A97D1)
val AppLinkKu: Color
    get() = if (isEcosystemLightTheme) Color(0xFF7C3AED) else Color(0xFF8B5CF6)
val AppHesych: Color
    get() = if (isEcosystemLightTheme) Color(0xFF059669) else Color(0xFF10B981)
val AppKontenKu: Color
    get() = if (isEcosystemLightTheme) Color(0xFFE11D48) else Color(0xFFF43F5E)
