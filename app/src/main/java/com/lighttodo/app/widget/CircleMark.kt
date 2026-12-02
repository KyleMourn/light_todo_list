package com.lighttodo.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * 行首的圆圈：纯 Canvas 自绘，不再用「○ / ●」字体字形。
 *
 * 为什么不用字形：这两个字符来自符号字体，墨迹会落到 TextView 的度量框之外（关掉
 * includeFontPadding 后更明显）。而卡片的行高是按「量出来的盒子」钉死的
 * （见 TodoWidgetService.fitViewport / rowHeights），单行条目的行高正好由圆圈决定，
 * 于是底弧被行框切掉 4~5px，另一台手机上就成了截图里那个缺口。
 *
 * 自绘位图的墨迹 = 位图边界：行高怎么钉、字体怎么回退都不会再裁，桌面卡片、外观页预览、
 * 系统选择器静态预览三处看到的也是同一个形状（静态预览用等价的 shape/vector 资源）。
 *
 * 尺寸沿用卡片原有的两把尺子：直径 = 字号 + [CardStyle.CIRCLE_SIZE_EXTRA]（下限
 * [CardStyle.CIRCLE_MIN_SIZE]），描边 = [CardStyle.CIRCLE_STROKE_DP]。
 */
object CircleMark {

    /** 已画好的位图缓存：同一张卡片反复刷新时不必重画（一张 24px 的图才 2KB）。 */
    private val cache = HashMap<String, Bitmap>()

    /** 直径（px）：与 WidgetSettingsActivity.previewCircleDiameterPx 共用同一公式。 */
    fun diameterPx(fontSizeSp: Float, density: Float): Int {
        val sizeDp = (fontSizeSp + CardStyle.CIRCLE_SIZE_EXTRA)
            .coerceAtLeast(CardStyle.CIRCLE_MIN_SIZE)
        return (sizeDp * density + 0.5f).toInt().coerceAtLeast(4)
    }

    /** 描边宽度（px）：1.2dp（见 CardStyle.CIRCLE_STROKE_DP），四舍五入后至少 1px。 */
    fun strokePx(density: Float): Int =
        (CardStyle.CIRCLE_STROKE_DP * density + 0.5f).toInt().coerceAtLeast(1)

    /**
     * 画一个圆圈并返回位图。
     *
     * @param diameter 位图边长（px），也是圆环外径 —— 墨迹正好贴着位图边界，画布外不再有像素。
     * @param stroke 圆环描边宽度（px），未完成态用。
     * @param color 圆环/实心圆的颜色：未完成用文字色，已完成用「已完成」灰。
     * @param done 已完成 = 实心圆 + 白色对勾（与应用内 bg_ring_done 同一个造型）。
     * @param densityDpi 位图密度。必须显式写入：Bitmap.createBitmap 默认按 160dpi 记，
     *   BitmapDrawable 会按目标密度再放大一遍（本机 1.35 倍），圈就比预算宽出去一截。
     */
    fun bitmap(diameter: Int, stroke: Int, color: Int, done: Boolean, densityDpi: Int): Bitmap {
        val size = diameter.coerceAtLeast(4)
        val key = size.toString() + "|" + stroke + "|" + color + "|" + done + "|" + densityDpi
        cache[key]?.let { return it }
        if (cache.size > 32) cache.clear()

        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.density = densityDpi
        val canvas = Canvas(bitmap)
        val half = stroke / 2f
        // 描边整体画在边界之内：外缘正好落在位图边上，圆环不会被位图本身切掉。
        val oval = RectF(half, half, size - half, size - half)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (done) {
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawOval(oval, paint)
            drawCheck(canvas, size)
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke.toFloat()
            paint.color = color
            canvas.drawOval(oval, paint)
        }
        cache[key] = bitmap
        return bitmap
    }

    /** 白色对勾：比例取自应用内 bg_ring_done（20x20 视口里的 6.2,10.4 / 8.8,13 / 13.8,7.4）。 */
    private fun drawCheck(canvas: Canvas, size: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFFFFFFFF.toInt()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (size * 0.09f).coerceAtLeast(1.5f)
        }
        val path = Path().apply {
            moveTo(size * 0.31f, size * 0.52f)
            lineTo(size * 0.44f, size * 0.65f)
            lineTo(size * 0.69f, size * 0.37f)
        }
        canvas.drawPath(path, paint)
    }
}
