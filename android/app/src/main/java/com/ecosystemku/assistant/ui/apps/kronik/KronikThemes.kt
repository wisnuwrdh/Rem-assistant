package com.ecosystemku.assistant.ui.apps.kronik

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class KronikPaperPattern {
    LINES,
    DOTS,
    GRID
}

enum class KronikBookTheme(
    val id: String,
    val displayName: String,
    val studioTop: Color,
    val studioBottom: Color,
    val studioInk: Color,
    val studioInkMuted: Color,
    val studioAccent: Color,
    val isLightStudio: Boolean,
    val spineColors: List<Color>,
    val spineBorder: Color,
    val coverColors: List<Color>,
    val coverBorder: Color,
    val swatchTop: Color,
    val swatchBottom: Color,
    val swatchMark: Color,
    val paperLight: Color,
    val paperDark: Color,
    val paperPattern: KronikPaperPattern,
    val paperPatternColor: Color,
    val paperMarginColor: Color,
    val paperCornerAccent: Color,
    val inkColor: Color,
    val inkMid: Color,
    val inkLight: Color,
    val paperAccent: Color,
    val chapterBg: Color,
    val chapterBorder: Color,
    val useSerifFont: Boolean,
    val pageEdgeColors: List<Color>
) {
    ESPRESSO(
        id = "espresso",
        displayName = "Espresso Klasik",
        studioTop = Color(0xFF22140A),
        studioBottom = Color(0xFF090503),
        studioInk = Color(0xFFF7EFE2),
        studioInkMuted = Color(0xFFD6C5AE),
        studioAccent = Color(0xFFE5B963),
        isLightStudio = false,
        spineColors = listOf(Color(0xFF120701), Color(0xFF3D2008), Color(0xFF261205)),
        spineBorder = Color(0xFF5A3010),
        coverColors = listOf(Color(0xFF3F2209), Color(0xFF2B1505), Color(0xFF190C02)),
        coverBorder = Color(0xFF5A3010),
        swatchTop = Color(0xFF3F2209),
        swatchBottom = Color(0xFF190C02),
        swatchMark = Color(0xFFE5B963),
        paperLight = Color(0xFFF7EEDB),
        paperDark = Color(0xFFEFE2C4),
        paperPattern = KronikPaperPattern.LINES,
        paperPatternColor = Color(0x2E8C663A),
        paperMarginColor = Color(0x3DD27878),
        paperCornerAccent = Color.Transparent,
        inkColor = Color(0xFF2F1D0B),
        inkMid = Color(0xBD4D3216),
        inkLight = Color(0x945C3E1E),
        paperAccent = Color(0xFF7A5320),
        chapterBg = Color(0x29A8804A),
        chapterBorder = Color(0x4278562C),
        useSerifFont = true,
        pageEdgeColors = listOf(Color(0xFFCDB891), Color(0xFFEFE3C8), Color(0xFFF8EFDA))
    ),
    ORBIT(
        id = "orbit",
        displayName = "Lavender Orbit",
        studioTop = Color(0xFFE6DDFA),
        studioBottom = Color(0xFFC8B8EB),
        studioInk = Color(0xFF221836),
        studioInkMuted = Color(0xFF4B3B6B),
        studioAccent = Color(0xFF5C398F),
        isLightStudio = true,
        spineColors = listOf(Color(0xFFDCD2ED), Color(0xFFF6F3FC), Color(0xFFE5DCF4)),
        spineBorder = Color(0xFFC5B4E3),
        coverColors = listOf(Color(0xFFFFFFFF), Color(0xFFFAF7FF)),
        coverBorder = Color(0xFFD5C6EE),
        swatchTop = Color(0xFFFFFFFF),
        swatchBottom = Color(0xFF9A7BC9),
        swatchMark = Color(0xFF5C398F),
        paperLight = Color(0xFFFCFAFF),
        paperDark = Color(0xFFF3EEFC),
        paperPattern = KronikPaperPattern.DOTS,
        paperPatternColor = Color(0x365C398F),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFF8B69C4),
        inkColor = Color(0xFF221836),
        inkMid = Color(0xCC4B3B6B),
        inkLight = Color(0x9E554378),
        paperAccent = Color(0xFF5C398F),
        chapterBg = Color(0x1A5C398F),
        chapterBorder = Color(0x3D5C398F),
        useSerifFont = false,
        pageEdgeColors = listOf(Color(0xFFCFC0EB), Color(0xFFEEE7FA), Color(0xFFFAF7FF))
    ),
    COBALT(
        id = "cobalt",
        displayName = "Cobalt Studio",
        studioTop = Color(0xFF49535E),
        studioBottom = Color(0xFF252C34),
        studioInk = Color(0xFFF5F9FD),
        studioInkMuted = Color(0xFFC7D4E2),
        studioAccent = Color(0xFF53B4FF),
        isLightStudio = false,
        spineColors = listOf(Color(0xFF065799), Color(0xFF0C78CF), Color(0xFF0864AE)),
        spineBorder = Color(0xFF298CE0),
        coverColors = listOf(Color(0xFF1184DF), Color(0xFF096EC1)),
        coverBorder = Color(0xFF3398E8),
        swatchTop = Color(0xFF1184DF),
        swatchBottom = Color(0xFF096EC1),
        swatchMark = Color(0xFFFFFFFF),
        paperLight = Color(0xFFFFFFFF),
        paperDark = Color(0xFFF1F7FD),
        paperPattern = KronikPaperPattern.LINES,
        paperPatternColor = Color(0x240B74CC),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFF0C78CF),
        inkColor = Color(0xFF0F2338),
        inkMid = Color(0xCC2C4F73),
        inkLight = Color(0xA336597D),
        paperAccent = Color(0xFF0A66B3),
        chapterBg = Color(0x1A0B74CC),
        chapterBorder = Color(0x3D0B74CC),
        useSerifFont = false,
        pageEdgeColors = listOf(Color(0xFFB8D3EB), Color(0xFFE7F2FC), Color(0xFFFFFFFF))
    ),
    SISYPHUS(
        id = "sisyphus",
        displayName = "Crimson Ascent",
        studioTop = Color(0xFFDA281F),
        studioBottom = Color(0xFF8F140E),
        studioInk = Color(0xFFFAF6F0),
        studioInkMuted = Color(0xFFF2D4CE),
        studioAccent = Color(0xFFFFD166),
        isLightStudio = false,
        spineColors = listOf(Color(0xFFDCD7CD), Color(0xFFF2EEE5), Color(0xFFE6E0D4)),
        spineBorder = Color(0xFFC9C2B6),
        coverColors = listOf(Color(0xFFF4F1EA), Color(0xFFEFEBE2)),
        coverBorder = Color(0xFFD2CCC0),
        swatchTop = Color(0xFFF4F1EA),
        swatchBottom = Color(0xFFD9231B),
        swatchMark = Color(0xFF191C21),
        paperLight = Color(0xFFF6F3EC),
        paperDark = Color(0xFFECE6DA),
        paperPattern = KronikPaperPattern.GRID,
        paperPatternColor = Color(0x14191C21),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFFD9231B),
        inkColor = Color(0xFF191C21),
        inkMid = Color(0xCC3F444E),
        inkLight = Color(0xA34C515C),
        paperAccent = Color(0xFFB81C15),
        chapterBg = Color(0x10191C21),
        chapterBorder = Color(0x57D9231B),
        useSerifFont = false,
        pageEdgeColors = listOf(Color(0xFFCCC4B4), Color(0xFFECE7DB), Color(0xFFF6F3EC))
    ),
    QUILL(
        id = "quill",
        displayName = "Unwritten Ink",
        studioTop = Color(0xFF2B2D36),
        studioBottom = Color(0xFF15161B),
        studioInk = Color(0xFFF7F7F5),
        studioInkMuted = Color(0xFFC6C8D2),
        studioAccent = Color(0xFFE64545),
        isLightStudio = false,
        spineColors = listOf(Color(0xFF0B0C0F), Color(0xFF23252D), Color(0xFF14151A)),
        spineBorder = Color(0xFF343742),
        coverColors = listOf(Color(0xFF181920), Color(0xFF131419)),
        coverBorder = Color(0xFF323540),
        swatchTop = Color(0xFF15161B),
        swatchBottom = Color(0xFFF7F7F5),
        swatchMark = Color(0xFFE64545),
        paperLight = Color(0xFFFAFAF8),
        paperDark = Color(0xFFF0F0EC),
        paperPattern = KronikPaperPattern.LINES,
        paperPatternColor = Color(0x1F15161B),
        paperMarginColor = Color(0x38D62D2D),
        paperCornerAccent = Color(0xFFD62D2D),
        inkColor = Color(0xFF15161B),
        inkMid = Color(0xCC3B3F4A),
        inkLight = Color(0xA3474B57),
        paperAccent = Color(0xFFB82323),
        chapterBg = Color(0x1015161B),
        chapterBorder = Color(0x52D62D2D),
        useSerifFont = true,
        pageEdgeColors = listOf(Color(0xFFCFCFC9), Color(0xFFEFEFEB), Color(0xFFFAFAF8))
    ),
    EMERALD(
        id = "emerald",
        displayName = "Emerald Type",
        studioTop = Color(0xFF13A24C),
        studioBottom = Color(0xFF085D2A),
        studioInk = Color(0xFFF4FFF8),
        studioInkMuted = Color(0xFFCBEFD8),
        studioAccent = Color(0xFFA9F5C2),
        isLightStudio = false,
        spineColors = listOf(Color(0xFF0A7836), Color(0xFF14A34D), Color(0xFF0E8D40)),
        spineBorder = Color(0xFF25B35D),
        coverColors = listOf(Color(0xFF12A04B), Color(0xFF0D8E40)),
        coverBorder = Color(0xFF2BB562),
        swatchTop = Color(0xFF11A04A),
        swatchBottom = Color(0xFF097133),
        swatchMark = Color(0xFFFFFFFF),
        paperLight = Color(0xFFF7FBF8),
        paperDark = Color(0xFFEAF4EE),
        paperPattern = KronikPaperPattern.DOTS,
        paperPatternColor = Color(0x38109A47),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFF109A47),
        inkColor = Color(0xFF111C16),
        inkMid = Color(0xCC264733),
        inkLight = Color(0xA32D543C),
        paperAccent = Color(0xFF0C7837),
        chapterBg = Color(0x1A109A47),
        chapterBorder = Color(0x47109A47),
        useSerifFont = false,
        pageEdgeColors = listOf(Color(0xFFB6D6C1), Color(0xFFE6F3EA), Color(0xFFF7FBF8))
    ),
    BAUHAUS(
        id = "bauhaus",
        displayName = "Bauhaus Arcs",
        studioTop = Color(0xFF524C66),
        studioBottom = Color(0xFF2A2638),
        studioInk = Color(0xFFF7F5FC),
        studioInkMuted = Color(0xFFD0C9E3),
        studioAccent = Color(0xFFF2BE42),
        isLightStudio = false,
        spineColors = listOf(Color(0xFFDEDBE8), Color(0xFFF8F7FC), Color(0xFFE8E5F2)),
        spineBorder = Color(0xFFC9C4DA),
        coverColors = listOf(Color(0xFFFFFFFF), Color(0xFFF9F8FC)),
        coverBorder = Color(0xFFD5D0E6),
        swatchTop = Color(0xFF533B96),
        swatchBottom = Color(0xFFFFFFFF),
        swatchMark = Color(0xFFF2BE42),
        paperLight = Color(0xFFFFFFFF),
        paperDark = Color(0xFFF6F5FB),
        paperPattern = KronikPaperPattern.LINES,
        paperPatternColor = Color(0x1E533B96),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFFF2BE42),
        inkColor = Color(0xFF231C3D),
        inkMid = Color(0xCC423866),
        inkLight = Color(0xA3504578),
        paperAccent = Color(0xFF533B96),
        chapterBg = Color(0x33F2BE42),
        chapterBorder = Color(0x47533B96),
        useSerifFont = false,
        pageEdgeColors = listOf(Color(0xFFCDC5E3), Color(0xFFEEEBF8), Color(0xFFFFFFFF))
    ),
    HIGHLIGHTER(
        id = "highlighter",
        displayName = "Neon Highlighter",
        studioTop = Color(0xFF242628),
        studioBottom = Color(0xFF111213),
        studioInk = Color(0xFFF5F7F2),
        studioInkMuted = Color(0xFFC9CEC2),
        studioAccent = Color(0xFFD8FF1F),
        isLightStudio = false,
        spineColors = listOf(Color(0xFFDCDCDC), Color(0xFFF9F9F7), Color(0xFFE9E9E5)),
        spineBorder = Color(0xFFC8CAC4),
        coverColors = listOf(Color(0xFFFFFFFF), Color(0xFFFAFAFA)),
        coverBorder = Color(0xFFD4D6D0),
        swatchTop = Color(0xFFFFFFFF),
        swatchBottom = Color(0xFFD8FF1F),
        swatchMark = Color(0xFF121412),
        paperLight = Color(0xFFFFFFFF),
        paperDark = Color(0xFFF7F9F2),
        paperPattern = KronikPaperPattern.LINES,
        paperPatternColor = Color(0x2460760C),
        paperMarginColor = Color(0x5CAACC00),
        paperCornerAccent = Color(0xFFD8FF1F),
        inkColor = Color(0xFF141614),
        inkMid = Color(0xCC3B4230),
        inkLight = Color(0xA3444C38),
        paperAccent = Color(0xFF4A5C00),
        chapterBg = Color(0x47D8FF1F),
        chapterBorder = Color(0x524A5C00),
        useSerifFont = true,
        pageEdgeColors = listOf(Color(0xFFD4D8CC), Color(0xFFF1F4EA), Color(0xFFFFFFFF))
    ),
    MUSTARD(
        id = "mustard",
        displayName = "Mustard Sketch",
        studioTop = Color(0xFF177C72),
        studioBottom = Color(0xFF0A4741),
        studioInk = Color(0xFFFFFDF4),
        studioInkMuted = Color(0xFFC6EAE4),
        studioAccent = Color(0xFFF5BF18),
        isLightStudio = false,
        spineColors = listOf(Color(0xFFC99907), Color(0xFFF5BF18), Color(0xFFDEA90B)),
        spineBorder = Color(0xFFAA8105),
        coverColors = listOf(Color(0xFFF6C21E), Color(0xFFEFB70E)),
        coverBorder = Color(0xFFC99907),
        swatchTop = Color(0xFFF5BF18),
        swatchBottom = Color(0xFF0F6E64),
        swatchMark = Color(0xFF18191B),
        paperLight = Color(0xFFFFFDF4),
        paperDark = Color(0xFFF9F2D8),
        paperPattern = KronikPaperPattern.DOTS,
        paperPatternColor = Color(0x380F6E64),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFFF5BF18),
        inkColor = Color(0xFF191A1C),
        inkMid = Color(0xCC443F2C),
        inkLight = Color(0xA34F4A34),
        paperAccent = Color(0xFF0B544C),
        chapterBg = Color(0x47F5BF18),
        chapterBorder = Color(0x520F6E64),
        useSerifFont = false,
        pageEdgeColors = listOf(Color(0xFFDFD2A5), Color(0xFFF7EFD2), Color(0xFFFFFDF4))
    ),
    HORIZON(
        id = "horizon",
        displayName = "Azure Horizon",
        studioTop = Color(0xFFA4C7E6),
        studioBottom = Color(0xFF77A5D1),
        studioInk = Color(0xFF122844),
        studioInkMuted = Color(0xFF284A73),
        studioAccent = Color(0xFF1D5394),
        isLightStudio = true,
        spineColors = listOf(Color(0xFF17447A), Color(0xFF2764AB), Color(0xFF1D508C)),
        spineBorder = Color(0xFF3976BD),
        coverColors = listOf(Color(0xFF2764AB), Color(0xFF215796)),
        coverBorder = Color(0xFF3E78BA),
        swatchTop = Color(0xFF245FA3),
        swatchBottom = Color(0xFFF7F6F2),
        swatchMark = Color(0xFFEEF57A),
        paperLight = Color(0xFFFCFDFF),
        paperDark = Color(0xFFEEF4FB),
        paperPattern = KronikPaperPattern.LINES,
        paperPatternColor = Color(0x24245FA3),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFF245FA3),
        inkColor = Color(0xFF132A47),
        inkMid = Color(0xCC2C496E),
        inkLight = Color(0xA3395880),
        paperAccent = Color(0xFF1D5394),
        chapterBg = Color(0x1A245FA3),
        chapterBorder = Color(0x42245FA3),
        useSerifFont = true,
        pageEdgeColors = listOf(Color(0xFFC0D4EB), Color(0xFFEBF2FA), Color(0xFFFCFDFF))
    ),
    DUNE(
        id = "dune",
        displayName = "Terracotta Dune",
        studioTop = Color(0xFF646567),
        studioBottom = Color(0xFF38393B),
        studioInk = Color(0xFFFAF7F1),
        studioInkMuted = Color(0xFFD6D1C9),
        studioAccent = Color(0xFFEB6A28),
        isLightStudio = false,
        spineColors = listOf(Color(0xFFCBC6BC), Color(0xFFEFECE4), Color(0xFFDFDAD0)),
        spineBorder = Color(0xFFBDB7AB),
        coverColors = listOf(Color(0xFFEFECE4), Color(0xFFE9E5DB)),
        coverBorder = Color(0xFFC8C2B6),
        swatchTop = Color(0xFFEFECE4),
        swatchBottom = Color(0xFF222426),
        swatchMark = Color(0xFFDC540F),
        paperLight = Color(0xFFFAF7F1),
        paperDark = Color(0xFFEFE9DE),
        paperPattern = KronikPaperPattern.GRID,
        paperPatternColor = Color(0x14222426),
        paperMarginColor = Color.Transparent,
        paperCornerAccent = Color(0xFFDC540F),
        inkColor = Color(0xFF1E2022),
        inkMid = Color(0xCC443F39),
        inkLight = Color(0xA3524C45),
        paperAccent = Color(0xFFB84006),
        chapterBg = Color(0x1FDC540F),
        chapterBorder = Color(0x4DB84006),
        useSerifFont = false,
        pageEdgeColors = listOf(Color(0xFFD1C9BC), Color(0xFFEEE8DD), Color(0xFFFAF7F1))
    );

    companion object {
        fun fromId(id: String?): KronikBookTheme =
            entries.firstOrNull { it.id == id } ?: ESPRESSO
    }
}

data class KronikCoverConfig(
    val theme: KronikBookTheme = KronikBookTheme.ESPRESSO,
    val title: String = DEFAULT_TITLE,
    val subtitle: String = DEFAULT_SUBTITLE,
    val owner: String = DEFAULT_OWNER
) {
    companion object {
        const val DEFAULT_TITLE = "Kronik"
        const val DEFAULT_SUBTITLE = "jurnal pribadi"
        const val DEFAULT_OWNER = "Mahfud"
    }
}

object KronikCoverStore {
    private const val PREFS_NAME = "kronik_cover_prefs"
    private const val KEY_THEME_ID = "theme_id"
    private const val KEY_TITLE = "cover_title"
    private const val KEY_SUBTITLE = "cover_subtitle"
    private const val KEY_OWNER = "cover_owner"

    fun load(context: Context, fallbackOwner: String = KronikCoverConfig.DEFAULT_OWNER): KronikCoverConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val theme = KronikBookTheme.fromId(prefs.getString(KEY_THEME_ID, KronikBookTheme.ESPRESSO.id))
        val title = prefs.getString(KEY_TITLE, null)?.takeIf { it.isNotBlank() } ?: KronikCoverConfig.DEFAULT_TITLE
        val subtitle = prefs.getString(KEY_SUBTITLE, null)?.takeIf { it.isNotBlank() } ?: KronikCoverConfig.DEFAULT_SUBTITLE
        val defaultOwner = fallbackOwner.ifBlank { KronikCoverConfig.DEFAULT_OWNER }
        val owner = prefs.getString(KEY_OWNER, null)?.takeIf { it.isNotBlank() } ?: defaultOwner
        return KronikCoverConfig(theme = theme, title = title, subtitle = subtitle, owner = owner)
    }

    fun save(context: Context, config: KronikCoverConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_ID, config.theme.id)
            .putString(KEY_TITLE, config.title)
            .putString(KEY_SUBTITLE, config.subtitle)
            .putString(KEY_OWNER, config.owner)
            .apply()
    }
}

fun DrawScope.drawKronikPaperBackground(
    theme: KronikBookTheme,
    lineStepPx: Float,
    topOffsetPx: Float,
    marginXPx: Float,
    spineShadowWidthPx: Float,
    cornerSizePx: Float
) {
    when (theme.paperPattern) {
        KronikPaperPattern.LINES -> {
            var y = topOffsetPx
            while (y < size.height) {
                drawLine(
                    color = theme.paperPatternColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += lineStepPx
            }
        }
        KronikPaperPattern.DOTS -> {
            val step = (lineStepPx * 0.62f).coerceAtLeast(16f)
            var y = step
            while (y < size.height) {
                var x = step
                while (x < size.width) {
                    drawCircle(
                        color = theme.paperPatternColor,
                        radius = 1.6f,
                        center = Offset(x, y)
                    )
                    x += step
                }
                y += step
            }
        }
        KronikPaperPattern.GRID -> {
            val step = (lineStepPx * 0.72f).coerceAtLeast(18f)
            var y = step
            while (y < size.height) {
                drawLine(theme.paperPatternColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
            var x = step
            while (x < size.width) {
                drawLine(theme.paperPatternColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
        }
    }

    if (theme.paperMarginColor.alpha > 0f) {
        drawLine(
            color = theme.paperMarginColor,
            start = Offset(marginXPx, 0f),
            end = Offset(marginXPx, size.height),
            strokeWidth = 1.2f
        )
    }

    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0x24000000), Color.Transparent),
            startX = 0f,
            endX = spineShadowWidthPx
        )
    )

    if (theme.paperCornerAccent.alpha > 0f && cornerSizePx > 0f) {
        val tri = Path().apply {
            moveTo(size.width - cornerSizePx, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, cornerSizePx)
            close()
        }
        drawPath(tri, color = theme.paperCornerAccent)
    }
}

@Composable
fun KronikThemedCoverFace(
    config: KronikCoverConfig,
    entryCount: Int,
    chapterCount: Int,
    modifier: Modifier = Modifier
) {
    val theme = config.theme
    val title = config.title.ifBlank { KronikCoverConfig.DEFAULT_TITLE }
    val subtitle = config.subtitle.ifBlank { KronikCoverConfig.DEFAULT_SUBTITLE }
    val owner = config.owner.ifBlank { KronikCoverConfig.DEFAULT_OWNER }
    val lembaranLabel = "$entryCount LEMBARAN"
    val babLabel = "${chapterCount.coerceAtLeast(1)} BAB"

    Box(modifier = modifier) {
        when (theme) {
            KronikBookTheme.ESPRESSO -> EspressoCoverBody(title, subtitle, owner)
            KronikBookTheme.ORBIT -> OrbitCoverBody(title, subtitle, owner, lembaranLabel)
            KronikBookTheme.COBALT -> CobaltCoverBody(title, subtitle, owner, babLabel)
            KronikBookTheme.SISYPHUS -> SisyphusCoverBody(title, subtitle, owner)
            KronikBookTheme.QUILL -> QuillCoverBody(title, subtitle, owner)
            KronikBookTheme.EMERALD -> EmeraldCoverBody(title, subtitle, owner)
            KronikBookTheme.BAUHAUS -> BauhausCoverBody(title, subtitle, owner, "$lembaranLabel · $babLabel")
            KronikBookTheme.HIGHLIGHTER -> HighlighterCoverBody(title, subtitle, owner)
            KronikBookTheme.MUSTARD -> MustardCoverBody(title, subtitle, owner, "$lembaranLabel · $babLabel")
            KronikBookTheme.HORIZON -> HorizonCoverBody(title, owner)
            KronikBookTheme.DUNE -> DuneCoverBody(title, subtitle, owner)
        }
    }
}

@Composable
private fun EspressoCoverBody(title: String, subtitle: String, owner: String) {
    val gold = Color(0xFFE4BD6D)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .border(1.dp, Color(0x3DB47832), RoundedCornerShape(6.dp))
                .padding(7.dp)
                .border(1.dp, Color(0x21B47832), RoundedCornerShape(4.dp))
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            KronikCoverStarRow(gold.copy(alpha = 0.72f), 11.dp, 10.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 27.sp,
                    letterSpacing = 1.sp,
                    color = Color(0xFFEBD08C),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(1.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, gold.copy(alpha = 0.7f), Color.Transparent)))
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = subtitle,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                    color = Color(0xFFEBD08C).copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )
            }
            KronikCoverStarRow(gold.copy(alpha = 0.72f), 11.dp, 10.dp)
        }
        Text(
            text = owner.uppercase(),
            fontFamily = FontFamily.Serif,
            fontSize = 9.5.sp,
            letterSpacing = 2.2.sp,
            color = Color(0xFFEBD08C).copy(alpha = 0.75f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp)
        )
    }
}

@Composable
private fun OrbitCoverBody(title: String, subtitle: String, owner: String, badgeText: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val topY = h * 0.44f
                    fun px(x: Float) = w * (x / 260f)
                    fun py(y: Float) = topY + (h - topY) * (y / 230f)

                    val cloudBg = Path().apply {
                        moveTo(0f, py(44f))
                        cubicTo(px(38f), py(44f), px(52f), py(18f), px(92f), py(18f))
                        cubicTo(px(122f), py(18f), px(134f), py(42f), px(170f), py(42f))
                        cubicTo(px(208f), py(42f), px(224f), py(20f), w, py(24f))
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    val wave = Path().apply {
                        moveTo(0f, py(66f))
                        cubicTo(px(48f), py(54f), px(88f), py(78f), px(136f), py(68f))
                        cubicTo(px(186f), py(58f), px(214f), py(44f), w, py(52f))
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    val orbitPivot = Offset(px(132f), py(84f))
                    val outerOvalColor = Color.White.copy(alpha = 0.78f)
                    val outerOvalTopLeft = Offset(px(80f), py(62f))
                    val outerOvalSize = Size(px(104f), py(106f) - py(62f))
                    val outerOvalStroke = Stroke(width = 3f)
                    val innerOvalTopLeft = Offset(px(98f), py(71f))
                    val innerOvalSize = Size(px(68f), py(97f) - py(71f))
                    val innerOvalStroke = Stroke(width = 2.4f)
                    val visorTopLeft = Offset(px(128f), py(168f))
                    val visorSize = Size(px(84f), py(204f) - py(168f))
                    val visorCorner = CornerRadius(px(18f), px(18f))
                    val visorStroke = Stroke(width = 3f)
                    val c1 = Offset(px(48f), py(36f))
                    val c2 = Offset(px(212f), py(86f))
                    val c3 = Offset(px(52f), py(148f))
                    val planetCenter = Offset(px(170f), py(186f))
                    val eyeLeft = Offset(px(152f), py(186f))
                    val eyeRight = Offset(px(188f), py(184f))
                    val r1 = px(18f)
                    val r2 = px(17f)
                    val rOrbitDot = px(6f)
                    val r3 = px(11f)
                    val rPlanet = px(54f)
                    val rEyeLeft = px(5.5f)
                    val rEyeRight = px(4f)

                    onDrawBehind {
                        drawPath(cloudBg, Color(0xFFEFE9FB))
                        drawPath(wave, Color(0xFF9A7BC9))

                        drawCircle(Color(0x99A88CD6), radius = r1, center = c1)
                        drawCircle(Color(0xB86B46A3), radius = r2, center = c2)

                        rotate(degrees = -18f, pivot = orbitPivot) {
                            drawOval(
                                color = outerOvalColor,
                                topLeft = outerOvalTopLeft,
                                size = outerOvalSize,
                                style = outerOvalStroke
                            )
                            drawOval(
                                color = Color(0xFFF2EAFF),
                                topLeft = innerOvalTopLeft,
                                size = innerOvalSize,
                                style = innerOvalStroke
                            )
                        }
                        drawCircle(Color(0xFFFFD873), radius = rOrbitDot, center = orbitPivot)
                        drawCircle(Color(0xFFE25D7D), radius = r3, center = c3)

                        // Stylized visor planet bottom-right
                        drawCircle(Color(0xFF3A245D), radius = rPlanet, center = planetCenter)
                        drawRoundRect(
                            color = Color(0xFF5E3A8E),
                            topLeft = visorTopLeft,
                            size = visorSize,
                            cornerRadius = visorCorner
                        )
                        drawRoundRect(
                            color = Color(0xFFD5C4F2),
                            topLeft = visorTopLeft,
                            size = visorSize,
                            cornerRadius = visorCorner,
                            style = visorStroke
                        )
                        drawCircle(Color(0xFFFFD873), radius = rEyeLeft, center = eyeLeft)
                        drawCircle(Color(0xFFB79DF0), radius = rEyeRight, center = eyeRight)
                    }
                }
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                    .background(Color(0xFF5C398F))
                    .padding(horizontal = 18.dp, vertical = 7.dp)
            ) {
                Text(
                    text = owner.uppercase(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = title.uppercase(),
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                color = Color(0xFF271B3D),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = subtitle.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color(0xFF5B487D),
                textAlign = TextAlign.Center
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xB8271B3D))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = badgeText,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun CobaltCoverBody(title: String, subtitle: String, owner: String, babLabel: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val topY = h * 0.46f
                    fun px(x: Float) = w * (x / 260f)
                    fun py(y: Float) = topY + (h - topY) * (y / 200f)
                    val outline = Color(0xFF0D2945)
                    val stroke = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

                    val bgCloud = Path().apply {
                        moveTo(px(18f), h)
                        cubicTo(px(18f), py(150f), px(56f), py(136f), px(86f), py(158f))
                        cubicTo(px(108f), py(120f), px(156f), py(118f), px(176f), py(150f))
                        cubicTo(px(206f), py(134f), px(246f), py(150f), px(248f), h)
                        close()
                    }
                    val leftBody = Path().apply {
                        moveTo(px(46f), h)
                        cubicTo(px(48f), py(176f), px(92f), py(176f), px(94f), h)
                    }
                    val centerTorso = Path().apply {
                        moveTo(px(110f), h)
                        lineTo(px(118f), py(154f))
                        lineTo(px(156f), py(154f))
                        lineTo(px(164f), h)
                        close()
                    }
                    val pointingArm = Path().apply {
                        moveTo(px(118f), py(158f))
                        lineTo(px(72f), py(118f))
                        lineTo(px(82f), py(108f))
                        lineTo(px(128f), py(144f))
                    }
                    val rightBody = Path().apply {
                        moveTo(px(178f), h)
                        cubicTo(px(180f), py(170f), px(228f), py(170f), px(230f), h)
                    }
                    val leftHeadCenter = Offset(px(70f), py(154f))
                    val leftHeadR = px(16f)
                    val centerHeadCenter = Offset(px(136f), py(126f))
                    val centerHeadR = px(19f)
                    val rightHeadCenter = Offset(px(204f), py(144f))
                    val rightHeadR = px(17f)
                    val eye1 = Offset(px(132f), py(123f))
                    val eye2 = Offset(px(143f), py(123f))
                    val eye3 = Offset(px(200f), py(142f))
                    val eye4 = Offset(px(210f), py(142f))

                    onDrawBehind {
                        drawPath(bgCloud, Color.White)

                        // Left character
                        drawCircle(Color.White, radius = leftHeadR, center = leftHeadCenter)
                        drawCircle(outline, radius = leftHeadR, center = leftHeadCenter, style = stroke)
                        drawPath(leftBody, Color.White)
                        drawPath(leftBody, outline, style = stroke)

                        // Center character pointing forward
                        drawCircle(Color.White, radius = centerHeadR, center = centerHeadCenter)
                        drawCircle(outline, radius = centerHeadR, center = centerHeadCenter, style = stroke)
                        drawPath(centerTorso, Color(0xFF4AAAF7))
                        drawPath(centerTorso, outline, style = stroke)
                        drawPath(pointingArm, Color.White)
                        drawPath(pointingArm, outline, style = stroke)

                        // Right character
                        drawCircle(Color.White, radius = rightHeadR, center = rightHeadCenter)
                        drawCircle(outline, radius = rightHeadR, center = rightHeadCenter, style = stroke)
                        drawPath(rightBody, Color(0xFF52B1FA))
                        drawPath(rightBody, outline, style = stroke)

                        // Eyes
                        drawCircle(outline, radius = 2.4f, center = eye1)
                        drawCircle(outline, radius = 2.4f, center = eye2)
                        drawCircle(outline, radius = 2.2f, center = eye3)
                        drawCircle(outline, radius = 2.2f, center = eye4)
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFD447)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("K", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = Color(0xFF0E2742))
                }
                Text(
                    text = "catatan pribadi",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFE6F4FF)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                fontSize = 29.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 31.sp,
                letterSpacing = (-0.4).sp,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFDFF0FF)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFFFD447))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Milik $owner · $babLabel",
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
    }
}

@Composable
private fun SisyphusCoverBody(title: String, subtitle: String, owner: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val topY = h * 0.54f
                    fun px(x: Float) = w * (x / 260f)
                    fun py(y: Float) = topY + (h - topY) * (y / 185f)
                    val ink = Color(0xFF181B20)
                    val red = Color(0xFFD9231B)

                    val headCenter = Offset(px(75f), py(64f))
                    val headR = px(3.2f)
                    val torsoPath = Path().apply {
                        moveTo(px(64f), py(85f)); lineTo(px(71f), py(69f)); lineTo(px(77f), py(72f)); lineTo(px(70f), py(88f)); close()
                    }
                    val backLegPath = Path().apply {
                        moveTo(px(65f), py(85f)); lineTo(px(53f), py(109f)); lineTo(px(58f), py(109f)); lineTo(px(68f), py(87f)); close()
                    }
                    val frontLegPath = Path().apply {
                        moveTo(px(68f), py(85f)); lineTo(px(77f), py(81f)); lineTo(px(74f), py(96f)); lineTo(px(70f), py(96f)); lineTo(px(72f), py(85f)); lineTo(px(66f), py(88f)); close()
                    }
                    val arm1Start = Offset(px(73f), py(70f))
                    val arm1End = Offset(px(83f), py(61f))
                    val arm2Start = Offset(px(75f), py(73f))
                    val arm2End = Offset(px(83f), py(67f))
                    val boulderCenter = Offset(px(94f), py(53f))
                    val boulderR = px(19f)
                    val leftSlopePath = Path().apply {
                        moveTo(0f, py(148f))
                        lineTo(px(166f), py(18f))
                        lineTo(px(210f), h)
                        lineTo(0f, h)
                        close()
                    }
                    val rightSlopePath = Path().apply {
                        moveTo(px(166f), py(18f))
                        lineTo(w, py(126f))
                        lineTo(w, h)
                        lineTo(px(206f), h)
                        close()
                    }
                    val ridgeShadowPath = Path().apply {
                        moveTo(px(166f), py(18f))
                        lineTo(px(184f), py(74f))
                        lineTo(px(172f), py(96f))
                        lineTo(px(204f), py(132f))
                        lineTo(px(206f), h)
                        lineTo(px(182f), h)
                        close()
                    }
                    val crack1Start = Offset(px(126f), py(56f))
                    val crack1End = Offset(px(106f), py(82f))
                    val crack2Start = Offset(px(100f), py(118f))
                    val crack2End = Offset(px(76f), py(158f))

                    onDrawBehind {
                        // Pushing Sisyphus silhouette tucked onto slope
                        drawCircle(ink, radius = headR, center = headCenter)
                        drawPath(torsoPath, ink)
                        drawPath(backLegPath, ink)
                        drawPath(frontLegPath, ink)
                        drawLine(ink, arm1Start, arm1End, strokeWidth = 3f, cap = StrokeCap.Round)
                        drawLine(ink, arm2Start, arm2End, strokeWidth = 3f, cap = StrokeCap.Round)

                        // Red boulder
                        drawCircle(red, radius = boulderR, center = boulderCenter)

                        // Mountain slopes
                        drawPath(leftSlopePath, red)
                        drawPath(rightSlopePath, ink)
                        drawPath(ridgeShadowPath, ink)
                        drawLine(ink, crack1Start, crack1End, strokeWidth = 3.5f, cap = StrokeCap.Round)
                        drawLine(ink, crack2Start, crack2End, strokeWidth = 3.5f, cap = StrokeCap.Round)
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(
                text = "Menyimpan pikiran, refleksi harian, dan langkah kecil setiap hari.",
                fontSize = 9.5.sp,
                fontStyle = FontStyle.Italic,
                lineHeight = 13.sp,
                color = Color(0xFF2F333A),
                modifier = Modifier.fillMaxWidth(0.88f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title.uppercase(),
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 2.2.sp,
                color = Color(0xFF16181D)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .background(Color(0xFF23262B))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = subtitle.uppercase(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                    color = Color(0xFFF4F1EA)
                )
            }
        }

        Text(
            text = owner.uppercase(),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.8.sp,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = 14.dp)
        )
    }
}

@Composable
private fun QuillCoverBody(title: String, subtitle: String, owner: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    fun px(x: Float) = w * (x / 260f)
                    fun py(y: Float) = h * (y / 390f)

                    val inkWave = Path().apply {
                        moveTo(0f, py(268f))
                        cubicTo(px(52f), py(266f), px(106f), py(252f), px(132f), py(224f))
                        cubicTo(px(144f), py(210f), px(132f), py(202f), px(108f), py(198f))
                        cubicTo(px(86f), py(194f), px(88f), py(184f), px(118f), py(178f))
                        cubicTo(px(148f), py(172f), px(158f), py(156f), px(168f), py(130f))
                        cubicTo(px(186f), py(80f), px(216f), py(38f), px(232f), py(42f))
                        cubicTo(px(244f), py(46f), px(232f), py(94f), px(206f), py(132f))
                        cubicTo(px(190f), py(156f), px(168f), py(164f), px(166f), py(178f))
                        cubicTo(px(164f), py(198f), px(172f), py(234f), px(206f), py(240f))
                        cubicTo(px(230f), py(244f), px(248f), py(238f), w, py(236f))
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    val nibStart = Offset(px(166f), py(134f))
                    val nibEnd = Offset(px(208f), py(74f))
                    onDrawBehind {
                        drawPath(inkWave, Color(0xFFF7F7F5))
                        drawLine(
                            color = Color(0xFF15161B),
                            start = nibStart,
                            end = nibEnd,
                            strokeWidth = 2.6f,
                            cap = StrokeCap.Round
                        )
                    }
                }
        )

        // Top crimson bookmark ribbon tab
        Box(
            modifier = Modifier
                .padding(start = 16.dp)
                .width(15.dp)
                .height(10.dp)
                .background(Color(0xFFD62D2D))
        )

        Column(
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .padding(start = 22.dp, top = 34.dp)
        ) {
            Text(
                text = title,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 23.sp,
                color = Color(0xFFE64545)
            )
            Text(
                text = "$subtitle.",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 24.sp,
                color = Color.White
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 22.dp, end = 22.dp, bottom = 16.dp)
        ) {
            Text(
                text = owner,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color(0xFF16181E)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Catatan pribadi, jejak kebiasaan, dan refleksi harian.",
                fontSize = 9.sp,
                lineHeight = 12.sp,
                color = Color(0xFF414552),
                modifier = Modifier.fillMaxWidth(0.78f)
            )
        }
    }
}

@Composable
private fun EmeraldCoverBody(title: String, subtitle: String, owner: String) {
    val words = title.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val wordTop = words.firstOrNull() ?: "Kronik"
    val wordBottom = if (words.size >= 2) words.drop(1).joinToString(" ") else (subtitle.trim().split(Regex("\\s+")).firstOrNull() ?: "Pribadi")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Text(
            text = "JURNAL",
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
            color = Color.White,
            modifier = Modifier.padding(top = 10.dp)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 26.dp, y = (-12).dp)
                .rotate(-90f)
        ) {
            Text(
                text = wordTop,
                fontSize = 48.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.5).sp,
                color = Color(0xFF131815),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = wordBottom,
                fontSize = 50.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.5).sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "$subtitle untuk menjaga fokus dan ritme harian.",
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = Color(0xFFF2FFF6),
                modifier = Modifier.fillMaxWidth(0.52f)
            )
            Text(
                text = owner.uppercase(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.8.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BauhausCoverBody(title: String, subtitle: String, owner: String, footerText: String) {
    val purple = Color(0xFF533B96)
    val amber = Color(0xFFF2BE42)

    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    fun px(x: Float) = w * (x / 260f)
                    fun py(y: Float) = h * (y / 380f)

                    val thinStroke = Stroke(width = 7f)
                    val thickStroke = Stroke(width = 8f)
                    val arc1TopLeft = Offset(px(184f), -py(40f))
                    val arc1Size = Size(px(80f), py(80f))
                    val arc2TopLeft = Offset(px(200f), -py(24f))
                    val arc2Size = Size(px(48f), py(48f))
                    val dot1Center = Offset(px(248f), py(46f))
                    val dot1R = px(13f)
                    val dot2Center = Offset(px(212f), py(52f))
                    val dot2R = px(5f)
                    val arc3TopLeft = Offset(-px(55f), py(190f))
                    val arc3Size = Size(px(110f), py(110f))
                    val arc4TopLeft = Offset(-px(82f), py(162f))
                    val arc4Size = Size(px(164f), py(164f))
                    val dot3Center = Offset(px(96f), py(208f))
                    val dot3R = px(7f)
                    val arc5TopLeft = Offset(px(74f), py(222f))
                    val arc5Size = Size(px(112f), py(112f))
                    val ringCenter = Offset(px(48f), py(314f))
                    val ringR = px(23f)
                    val dot4Center = Offset(px(102f), py(356f))
                    val dot4R = px(15f)

                    onDrawBehind {
                        // Top-right arcs
                        drawArc(
                            color = purple,
                            startAngle = 0f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = arc1TopLeft,
                            size = arc1Size,
                            style = thinStroke
                        )
                        drawArc(
                            color = amber,
                            startAngle = 0f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = arc2TopLeft,
                            size = arc2Size,
                            style = thinStroke
                        )
                        drawCircle(purple, radius = dot1R, center = dot1Center)
                        drawCircle(amber, radius = dot2R, center = dot2Center)

                        // Bottom-left Bauhaus pattern
                        drawArc(
                            color = amber,
                            startAngle = 270f,
                            sweepAngle = 90f,
                            useCenter = true,
                            topLeft = arc3TopLeft,
                            size = arc3Size
                        )
                        drawArc(
                            color = purple,
                            startAngle = 270f,
                            sweepAngle = 90f,
                            useCenter = false,
                            topLeft = arc4TopLeft,
                            size = arc4Size,
                            style = thickStroke
                        )
                        drawCircle(purple, radius = dot3R, center = dot3Center)
                        drawArc(
                            color = purple,
                            startAngle = 90f,
                            sweepAngle = 90f,
                            useCenter = true,
                            topLeft = arc5TopLeft,
                            size = arc5Size
                        )
                        drawCircle(amber, radius = ringR, center = ringCenter, style = thickStroke)
                        drawCircle(amber, radius = dot4R, center = dot4Center)
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth(0.66f)
                .padding(start = 18.dp, top = 20.dp)
        ) {
            Text(
                text = owner.uppercase(),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = purple
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = title.uppercase(),
                fontSize = 18.sp,
                letterSpacing = 0.8.sp,
                color = Color(0xFF2F2556)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Catatan pribadi, daftar bab, dan log harian.",
                fontSize = 8.5.sp,
                lineHeight = 12.sp,
                color = Color(0xFF56526A)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 52.dp)
                .offset(x = 28.dp, y = (-26).dp)
                .rotate(-90f)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = purple,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = subtitle,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFAD6F00),
                maxLines = 1,
                softWrap = false
            )
        }

        Text(
            text = footerText,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            color = Color(0xFF463A70),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 14.dp)
        )
    }
}

@Composable
private fun HighlighterCoverBody(title: String, subtitle: String, owner: String) {
    val neon = Color(0xFFD8FF1F)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 44.dp, bottom = 20.dp)
    ) {
        // Highlighter marker top-right
        Spacer(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 26.dp, y = (-48).dp)
                .size(width = 120.dp, height = 74.dp)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val pivot = Offset(w * 0.5f, h * 0.5f)
                    val bodyTopLeft = Offset(w * 0.45f, h * 0.14f)
                    val bodySize = Size(w * 0.65f, h * 0.44f)
                    val bodyCorner = CornerRadius(6f, 6f)
                    val gripTopLeft = Offset(w * 0.30f, h * 0.16f)
                    val gripSize = Size(w * 0.18f, h * 0.40f)
                    val gripCorner = CornerRadius(3f, 3f)
                    val collarPath = Path().apply {
                        moveTo(w * 0.30f, h * 0.20f)
                        lineTo(w * 0.15f, h * 0.28f)
                        lineTo(w * 0.15f, h * 0.44f)
                        lineTo(w * 0.30f, h * 0.52f)
                        close()
                    }
                    val tipPath = Path().apply {
                        moveTo(w * 0.15f, h * 0.30f)
                        lineTo(w * 0.06f, h * 0.34f)
                        lineTo(w * 0.06f, h * 0.43f)
                        lineTo(w * 0.15f, h * 0.42f)
                        close()
                    }
                    onDrawBehind {
                        rotate(degrees = -18f, pivot = pivot) {
                            drawRoundRect(
                                color = neon,
                                topLeft = bodyTopLeft,
                                size = bodySize,
                                cornerRadius = bodyCorner
                            )
                            drawRoundRect(
                                color = Color(0xFF181A18),
                                topLeft = gripTopLeft,
                                size = gripSize,
                                cornerRadius = gripCorner
                            )
                            drawPath(collarPath, Color(0xFF2B2E2B))
                            drawPath(tipPath, neon)
                        }
                    }
                }
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(neon)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = title,
                    fontFamily = FontFamily.Serif,
                    fontSize = 25.sp,
                    color = Color(0xFF121412)
                )
            }
            Text(
                text = "catatan harian\ndan jejak fokus",
                fontFamily = FontFamily.Serif,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                color = Color(0xFF121412)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = 12.5.sp,
                color = Color(0xFF262926)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
        ) {
            HorizontalDivider(thickness = 1.dp, color = Color(0xFFD4D6D2))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = owner,
                fontFamily = FontFamily.Serif,
                fontSize = 13.5.sp,
                color = Color(0xFF121412)
            )
        }
    }
}

@Composable
private fun MustardCoverBody(title: String, subtitle: String, owner: String, badgeText: String) {
    val subWords = subtitle.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val scriptWord = if (subWords.size >= 2) subWords.first() else "catatan"
    val boldSecond = if (subWords.size >= 2) subWords.drop(1).joinToString(" ") else (subWords.firstOrNull() ?: "Pribadi")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Text(
            text = "CATATAN HARIAN · KRONIK",
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.8.sp,
            color = Color(0xFF3D2C00),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .padding(bottom = 14.dp)
        ) {
            // Minimal corner doodles completely clear of typography
            Spacer(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(width = 62.dp, height = 98.dp)
                    .drawWithCache {
                        val ink = Color(0xFF18191B)
                        val ringRadius = 12.dp.toPx()
                        val ringCenter = Offset(size.width * 0.52f, 18.dp.toPx())
                        val ringStroke = Stroke(width = 2.dp.toPx())
                        val dotRadius = 2.dp.toPx()
                        val dotCenter = Offset(size.width * 0.56f, 16.dp.toPx())
                        val lineStrokeWidth = 1.8.dp.toPx()
                        val line1Start = Offset(size.width * 0.68f, 82.dp.toPx())
                        val line1End = Offset(size.width * 0.88f, 76.dp.toPx())
                        val line2Start = Offset(size.width * 0.72f, 90.dp.toPx())
                        val line2End = Offset(size.width * 0.94f, 90.dp.toPx())
                        onDrawBehind {
                            drawCircle(ink, radius = ringRadius, center = ringCenter, style = ringStroke)
                            drawCircle(ink, radius = dotRadius, center = dotCenter)
                            drawLine(ink, line1Start, line1End, strokeWidth = lineStrokeWidth, cap = StrokeCap.Round)
                            drawLine(ink, line2Start, line2End, strokeWidth = lineStrokeWidth, cap = StrokeCap.Round)
                        }
                    }
            )

            Column(modifier = Modifier.fillMaxWidth(0.84f)) {
                Text(
                    text = title.uppercase(),
                    fontSize = 31.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 32.sp,
                    letterSpacing = (-0.8).sp,
                    color = Color(0xFF18191B)
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = scriptWord,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF18191B),
                        modifier = Modifier.padding(end = 5.dp, bottom = 3.dp)
                    )
                    Text(
                        text = boldSecond.uppercase(),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 31.sp,
                        letterSpacing = (-0.8).sp,
                        color = Color(0xFF18191B)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .rotate(-4f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF0F6E64))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp,
                        color = Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "$subtitle & kebiasaan harian".uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 15.sp,
                color = Color(0xFF0B544C)
            )
            HorizontalDivider(thickness = 1.2.dp, color = Color(0x4018191B))
            Text(
                text = "JURNAL MILIK ${owner.uppercase()}",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = Color(0xFF18191B)
            )
        }
    }
}

@Composable
private fun HorizonCoverBody(title: String, owner: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val topY = h * 0.56f
                    fun px(x: Float) = w * (x / 260f)
                    fun py(y: Float) = topY + (h - topY) * (y / 170f)
                    val yellow = Color(0xFFF2DC24)

                    val headCenter = Offset(px(118f), py(41f))
                    val headR = px(3.4f)
                    val bodyPath = Path().apply {
                        moveTo(px(113f), py(56f)); lineTo(px(115f), py(46f)); lineTo(px(122f), py(46f)); lineTo(px(124f), py(56f))
                        lineTo(px(122f), py(68f)); lineTo(px(119f), py(68f)); lineTo(px(118f), py(59f)); lineTo(px(116f), py(68f)); lineTo(px(113f), py(68f)); close()
                    }
                    val packPath = Path().apply {
                        moveTo(px(111f), py(48f)); lineTo(px(114f), py(47f)); lineTo(px(114f), py(55f)); lineTo(px(111f), py(54f)); close()
                    }
                    val poleStart = Offset(px(127f), py(39f))
                    val poleEnd = Offset(px(125f), py(68f))
                    val peakPath = Path().apply {
                        moveTo(0f, py(104f))
                        lineTo(px(18f), py(90f)); lineTo(px(30f), py(96f)); lineTo(px(48f), py(78f))
                        lineTo(px(66f), py(84f)); lineTo(px(88f), py(68f)); lineTo(px(108f), py(65f))
                        lineTo(px(134f), py(54f)); lineTo(px(156f), py(60f)); lineTo(px(176f), py(56f))
                        lineTo(px(198f), py(74f)); lineTo(px(220f), py(78f)); lineTo(px(240f), py(94f))
                        lineTo(w, py(106f)); lineTo(w, h); lineTo(0f, h); close()
                    }
                    val snowColor = Color(0xFFF7F6F2)

                    onDrawBehind {
                        // Yellow explorer planted behind snow crest
                        drawCircle(yellow, radius = headR, center = headCenter)
                        drawPath(bodyPath, yellow)
                        drawPath(packPath, yellow)
                        drawLine(yellow, poleStart, poleEnd, strokeWidth = 2.2f, cap = StrokeCap.Round)

                        // Jagged white snow peak
                        drawPath(peakPath, snowColor)
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "CATATAN HARIAN & REFLEKSI",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = Color(0xFFEEF57A),
                textAlign = TextAlign.Center
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 36.dp)
            ) {
                Text(
                    text = "...${title.uppercase()}",
                    fontFamily = FontFamily.Serif,
                    fontSize = 25.sp,
                    letterSpacing = 1.2.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "II",
                    fontFamily = FontFamily.Serif,
                    fontSize = 21.sp,
                    letterSpacing = 2.sp,
                    color = Color(0xFFF4F8FF)
                )
            }
            Text(
                text = owner.uppercase(),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.5.sp,
                color = Color(0xFF194378)
            )
        }
    }
}

@Composable
private fun DuneCoverBody(title: String, subtitle: String, owner: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    fun px(x: Float) = w * (x / 260f)
                    fun py(y: Float) = h * (y / 390f)
                    val dark = Color(0xFF222426)
                    val orange = Color(0xFFDC540F)

                    val birdPaths = listOf(Triple(116f, 44f, 4f), Triple(62f, 140f, 4.5f), Triple(214f, 152f, 4.5f)).map { (bx, by, bw) ->
                        Path().apply {
                            moveTo(px(bx), py(by))
                            quadraticTo(px(bx + bw), py(by + 5f), px(bx + bw * 2f), py(by))
                            quadraticTo(px(bx + bw), py(by + 2f), px(bx), py(by))
                            close()
                        }
                    }
                    val sunCenter = Offset(px(176f), py(96f))
                    val sunR = px(24f)
                    val orangeSlopePath = Path().apply {
                        moveTo(0f, py(294f))
                        cubicTo(px(36f), py(246f), px(78f), py(184f), px(114f), py(164f))
                        cubicTo(px(126f), py(158f), px(142f), py(164f), px(168f), py(180f))
                        lineTo(px(168f), py(355f))
                        lineTo(0f, py(355f))
                        close()
                    }
                    val headCenter = Offset(px(62f), py(291f))
                    val headR = px(3.2f)
                    val packPath = Path().apply {
                        moveTo(px(56f), py(297f)); lineTo(px(60f), py(296f)); lineTo(px(60f), py(308f)); lineTo(px(55f), py(308f)); close()
                    }
                    val travelerPath = Path().apply {
                        moveTo(px(59f), py(296f)); lineTo(px(65f), py(296f)); lineTo(px(67f), py(311f)); lineTo(px(65f), py(332f))
                        lineTo(px(61f), py(332f)); lineTo(px(61f), py(313f)); lineTo(px(57f), py(332f)); lineTo(px(53f), py(332f)); lineTo(px(58f), py(311f)); close()
                    }
                    val darkDunePath = Path().apply {
                        moveTo(0f, py(334f))
                        cubicTo(px(34f), py(328f), px(84f), py(326f), px(108f), py(320f))
                        cubicTo(px(114f), py(274f), px(102f), py(196f), px(114f), py(164f))
                        cubicTo(px(128f), py(156f), px(150f), py(164f), px(186f), py(184f))
                        cubicTo(px(216f), py(202f), px(238f), py(216f), w, py(224f))
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }

                    onDrawBehind {
                        // Birds
                        birdPaths.forEach { drawPath(it, dark) }

                        // Terracotta sun
                        drawCircle(orange, radius = sunR, center = sunCenter)

                        // Sunlit orange slope overlapping behind dark foreground dune (no seam gap)
                        drawPath(orangeSlopePath, orange)

                        // Traveler silhouette planted on dune ridge
                        drawCircle(dark, radius = headR, center = headCenter)
                        drawPath(packPath, dark)
                        drawPath(travelerPath, dark)

                        // Dark foreground dune
                        drawPath(darkDunePath, dark)
                    }
                }
        )

        Text(
            text = owner.uppercase(),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.8.sp,
            color = Color(0xFF222426),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth(0.66f)
                .padding(end = 14.dp, bottom = 34.dp)
        ) {
            Text(
                text = title.uppercase(),
                fontSize = 16.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.2.sp,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle.uppercase(),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.6.sp,
                color = Color(0xFFE4E2DC),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun KronikCoverStarRow(color: Color, starSize: Dp, spacing: Dp) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) {
            Spacer(
                modifier = Modifier
                    .size(starSize)
                    .drawWithCache {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val rx = size.width / 2f
                        val ry = size.height / 2f
                        val pinch = 0.22f
                        val p = Path().apply {
                            moveTo(cx, 0f)
                            quadraticTo(cx + rx * pinch, cy - ry * pinch, size.width, cy)
                            quadraticTo(cx + rx * pinch, cy + ry * pinch, cx, size.height)
                            quadraticTo(cx - rx * pinch, cy + ry * pinch, 0f, cy)
                            quadraticTo(cx - rx * pinch, cy - ry * pinch, cx, 0f)
                            close()
                        }
                        onDrawBehind {
                            drawPath(p, color = color)
                        }
                    }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KronikCoverPickerSheet(
    config: KronikCoverConfig,
    onUpdateConfig: (KronikCoverConfig) -> Unit,
    onDismiss: () -> Unit,
    defaultOwnerName: String = KronikCoverConfig.DEFAULT_OWNER
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1A1614),
        contentColor = Color(0xFFF5EFE6)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "PILIH COVER & KERTAS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp,
                        color = Color(0xFFD6C5AE)
                    )
                    Text(
                        text = config.theme.displayName,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = Color(0xFFF7EFE2)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x1FFFFFFF))
                        .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(8.dp))
                        .clickable {
                            onUpdateConfig(
                                config.copy(
                                    title = KronikCoverConfig.DEFAULT_TITLE,
                                    subtitle = KronikCoverConfig.DEFAULT_SUBTITLE,
                                    owner = defaultOwnerName.ifBlank { KronikCoverConfig.DEFAULT_OWNER }
                                )
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text("Reset Teks", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF5EFE6))
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(KronikBookTheme.entries, key = { it.id }) { theme ->
                    val isSelected = theme == config.theme
                    Column(
                        modifier = Modifier
                            .width(78.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Color(0x29FFFFFF) else Color(0x0FFFFFFF))
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) theme.studioAccent else Color(0x24FFFFFF),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onUpdateConfig(config.copy(theme = theme)) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 52.dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 7.dp, bottomEnd = 7.dp))
                                .background(Brush.verticalGradient(listOf(theme.swatchTop, theme.swatchBottom)))
                                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 7.dp, bottomEnd = 7.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 6.dp, vertical = 7.dp)
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(theme.swatchMark)
                            )
                        }
                        Text(
                            text = theme.displayName,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = Color(0xFFF5EFE6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Color(0x1FFFFFFF))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CoverFieldInput(
                    label = "Judul Cover",
                    value = config.title,
                    placeholder = KronikCoverConfig.DEFAULT_TITLE,
                    onValueChange = { onUpdateConfig(config.copy(title = it.take(24))) },
                    modifier = Modifier.weight(1f)
                )
                CoverFieldInput(
                    label = "Nama Pemilik",
                    value = config.owner,
                    placeholder = KronikCoverConfig.DEFAULT_OWNER,
                    onValueChange = { onUpdateConfig(config.copy(owner = it.take(24))) },
                    modifier = Modifier.weight(1f)
                )
            }
            CoverFieldInput(
                label = "Subjudul Cover",
                value = config.subtitle,
                placeholder = KronikCoverConfig.DEFAULT_SUBTITLE,
                onValueChange = { onUpdateConfig(config.copy(subtitle = it.take(40))) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CoverFieldInput(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFD6C5AE)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x2E000000))
                .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            if (value.isEmpty()) {
                Text(placeholder, fontSize = 13.sp, color = Color(0x66F5EFE6))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.5.sp, color = Color(0xFFF7EFE2)),
                cursorBrush = SolidColor(Color(0xFFE5B963)),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
