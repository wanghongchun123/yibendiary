package com.yibendiary.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * 双层同心圆环：外层白圈 + 内层红圈（今天被选中时的标记样式）。
 * 外圈白色圆环宽度 = 3dp（与"今天未选中"的白圈一致），内圈红色圆环更细（2dp），
 * 红圈紧贴白圈内缘镶嵌，数字居中显示为白色。
 */
class RedWhiteRingDrawable : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }

    private val rect = RectF()

    private val red = Color.parseColor("#E53935")
    private val white = Color.WHITE

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty) return
        val density = 1f // 占位，实际用 bounds 无法拿 density，改用比例近似
        // 注：Drawable 里拿不到 Context 的 density，这里用像素比例模拟 3dp:2dp 的粗细关系
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val d = kotlin.math.min(w, h)

        // 外层白圈：宽度约为短边的 3/28（对应 28dp 格子里的 3dp）
        val whiteStroke = d * (3f / 28f)
        // 内层红圈：更细，约为短边的 2/28（对应 2dp）
        val redStroke = d * (2f / 28f)

        // 外圈白圈贴外缘
        paint.strokeWidth = whiteStroke
        paint.color = white
        val outerInset = whiteStroke / 2f
        rect.set(bounds.left + outerInset, bounds.top + outerInset, bounds.right - outerInset, bounds.bottom - outerInset)
        canvas.drawArc(rect, 0f, 360f, false, paint)

        // 红圈紧贴白圈内缘镶嵌：外沿贴着白圈内沿
        paint.strokeWidth = redStroke
        paint.color = red
        val innerInset = whiteStroke + redStroke / 2f
        rect.set(bounds.left + innerInset, bounds.top + innerInset, bounds.right - innerInset, bounds.bottom - innerInset)
        canvas.drawArc(rect, 0f, 360f, false, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}
