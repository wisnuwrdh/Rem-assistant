package com.ecosystemku.assistant.widgets

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import com.ecosystemku.assistant.R

data class RemWidgetColors(
    val isLight: Boolean,
    val cardBgRes: Int,
    val btnBgRes: Int,
    val primaryBtnBgRes: Int,
    val circleIdleRes: Int,
    val circleActiveRes: Int,
    val clockTopBgRes: Int,
    val clockBottomBgRes: Int,
    val dayFullBgRes: Int,
    val dayPartialBgRes: Int,
    val dayNoneBgRes: Int,
    val pillBgRes: Int,
    val progressRes: Int,
    val progressDoneRes: Int,
    val checkOnRes: Int,
    val checkOffRes: Int,
    val textPrimary: Int,
    val textMuted: Int,
    val accentText: Int,
    val primaryBtnInk: Int,
    val dividerColor: Int,
    val dayFullInk: Int,
    val dayPartialInk: Int,
    val dayNoneInk: Int
)

object RemWidgetTheme {

    fun resolve(context: Context): RemWidgetColors {
        val prefs = context.applicationContext.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
        val mode = prefs.getString("asisten_theme_mode", "dark") ?: "dark"
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isLight = when (mode) {
            "light" -> true
            "system" -> nightMask != Configuration.UI_MODE_NIGHT_YES
            else -> false
        }
        return if (isLight) LIGHT else DARK
    }

    private val DARK = RemWidgetColors(
        isLight = false,
        cardBgRes = R.drawable.bg_widget_card_dark,
        btnBgRes = R.drawable.bg_widget_btn_dark,
        primaryBtnBgRes = R.drawable.bg_widget_btn_primary_dark,
        circleIdleRes = R.drawable.bg_widget_circle_dark,
        circleActiveRes = R.drawable.bg_widget_circle_active_dark,
        clockTopBgRes = R.drawable.bg_widget_clock_top_dark,
        clockBottomBgRes = R.drawable.bg_widget_clock_bottom_dark,
        dayFullBgRes = R.drawable.bg_widget_day_full_dark,
        dayPartialBgRes = R.drawable.bg_widget_day_partial_dark,
        dayNoneBgRes = R.drawable.bg_widget_day_none_dark,
        pillBgRes = R.drawable.bg_widget_pill_dark,
        progressRes = R.drawable.progress_widget_dark,
        progressDoneRes = R.drawable.progress_widget_done_dark,
        checkOnRes = R.drawable.ic_widget_check_on_dark,
        checkOffRes = R.drawable.ic_widget_check_off_dark,
        textPrimary = Color.parseColor("#F0EFE9"),
        textMuted = Color.parseColor("#A8A7A1"),
        accentText = Color.parseColor("#6AA8FF"),
        primaryBtnInk = Color.parseColor("#0B1628"),
        dividerColor = Color.parseColor("#3B3A36"),
        dayFullInk = Color.parseColor("#0B1628"),
        dayPartialInk = Color.parseColor("#EBF3FF"),
        dayNoneInk = Color.parseColor("#A8A7A1")
    )

    private val LIGHT = RemWidgetColors(
        isLight = true,
        cardBgRes = R.drawable.bg_widget_card_light,
        btnBgRes = R.drawable.bg_widget_btn_light,
        primaryBtnBgRes = R.drawable.bg_widget_btn_primary_light,
        circleIdleRes = R.drawable.bg_widget_circle_light,
        circleActiveRes = R.drawable.bg_widget_circle_active_light,
        clockTopBgRes = R.drawable.bg_widget_clock_top_light,
        clockBottomBgRes = R.drawable.bg_widget_clock_bottom_light,
        dayFullBgRes = R.drawable.bg_widget_day_full_light,
        dayPartialBgRes = R.drawable.bg_widget_day_partial_light,
        dayNoneBgRes = R.drawable.bg_widget_day_none_light,
        pillBgRes = R.drawable.bg_widget_pill_light,
        progressRes = R.drawable.progress_widget_light,
        progressDoneRes = R.drawable.progress_widget_done_light,
        checkOnRes = R.drawable.ic_widget_check_on_light,
        checkOffRes = R.drawable.ic_widget_check_off_light,
        textPrimary = Color.parseColor("#151922"),
        textMuted = Color.parseColor("#525B6B"),
        accentText = Color.parseColor("#2659C4"),
        primaryBtnInk = Color.parseColor("#FFFFFF"),
        dividerColor = Color.parseColor("#CBD3DF"),
        dayFullInk = Color.parseColor("#FFFFFF"),
        dayPartialInk = Color.parseColor("#162C4E"),
        dayNoneInk = Color.parseColor("#525B6B")
    )
}
