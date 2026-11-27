package com.yibendiary.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

/**
 * 全局设置（SharedPreferences 持久化）。
 * 自定义背景 = 全局背景色，定义一次应用到所有页面（主页/编辑页/详情页/列表卡片）。
 */
object AppPrefs {

    private const val PREFS_NAME = "app_settings"
    private const val KEY_BG_COLOR = "global_bg_color"
    private const val KEY_FONT_SIZE = "global_font_size"
    private const val KEY_LAST_YEAR = "last_edit_year"
    private const val KEY_LAST_MONTH = "last_edit_month"
    private const val KEY_LAST_DAY = "last_edit_day"
    private const val KEY_SHOW_WORD_COUNT = "show_word_count"

    // 隐藏日记密码（4 位，默认 1234）
    const val HIDDEN_PASSWORD = "1234"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBgColor(ctx: Context): Int =
        prefs(ctx).getInt(KEY_BG_COLOR, Color.parseColor("#F8F8F8"))

    fun setBgColor(ctx: Context, color: Int) {
        prefs(ctx).edit().putInt(KEY_BG_COLOR, color).apply()
    }

    // 全局正文字号（sp），默认 16
    fun getFontSize(ctx: Context): Float =
        prefs(ctx).getFloat(KEY_FONT_SIZE, 16f)

    fun setFontSize(ctx: Context, sizeSp: Float) {
        prefs(ctx).edit().putFloat(KEY_FONT_SIZE, sizeSp).apply()
    }

    // 记录"上次编辑的年月日"，用于编辑页返回时首页定位到该日期
    fun setLastEditDate(ctx: Context, year: Int, month: Int, day: Int) {
        prefs(ctx).edit()
            .putInt(KEY_LAST_YEAR, year)
            .putInt(KEY_LAST_MONTH, month)
            .putInt(KEY_LAST_DAY, day)
            .apply()
    }

    fun getLastEditDate(ctx: Context): Triple<Int, Int, Int>? {
        val p = prefs(ctx)
        val y = p.getInt(KEY_LAST_YEAR, -1)
        val m = p.getInt(KEY_LAST_MONTH, -1)
        val d = p.getInt(KEY_LAST_DAY, -1)
        return if (y > 0 && m > 0 && d > 0) Triple(y, m, d) else null
    }

    fun clearLastEditDate(ctx: Context) {
        prefs(ctx).edit()
            .remove(KEY_LAST_YEAR)
            .remove(KEY_LAST_MONTH)
            .remove(KEY_LAST_DAY)
            .apply()
    }

    // 是否显示字数统计（编辑页，全局开关，默认显示）
    fun isShowWordCount(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_SHOW_WORD_COUNT, true)

    fun setShowWordCount(ctx: Context, show: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_SHOW_WORD_COUNT, show).commit()
    }

    /** 判断颜色是否偏浅（亮度 > 160 视为浅色背景，需用深色文字） */
    fun isLightColor(color: Int): Boolean {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val brightness = (r * 299 + g * 587 + b * 114) / 1000
        return brightness > 160
    }
}
