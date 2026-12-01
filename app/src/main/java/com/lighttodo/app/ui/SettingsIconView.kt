package com.lighttodo.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * 设置行的行首彩色图标（自绘）。
 *
 * 复刻 iOS「设置」根页面：一个 28dp 圆角方块 + 白色字形。
 * 这里不用 vector 资源，是为了让字形 / 几何图形集中在一处，改色只传一个 tint。
 */
class SettingsIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        const val TEXT_SIZE = 0
        const val SPACING = 1
        const val BOLD = 2
        const val TEXT_COLOR = 3
        const val DONE_COLOR = 4
        const val TITLE = 5
        const val SHOW_DONE = 6
        const val SINK_DONE = 7
        const val SORT = 8
        const val BACKGROUND = 9
        const val OPACITY = 10
        const val TIMER = 11
    }

    var kind: Int = TEXT_SIZE
        set(value) { field = value; invalidate() }

    var tint: Int = Color.BLUE
        set(value) { field = value; invalidate() }

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }
    private val path = Path()
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        val radius = s * 0.25f
        body.color = tint
        rect.set(0f, 0f, s, s)
        canvas.drawRoundRect(rect, radius, radius, body)

        // 以下坐标都在 24x24 的网格里设计，再按实际边长缩放
        canvas.save()
        canvas.translate((width - s) / 2f, (height - s) / 2f)
        canvas.scale(s / 24f, s / 24f)
        stroke.strokeWidth = 2.2f
        when (kind) {
            TEXT_SIZE -> {
                glyph.textSize = 16f
                canvas.drawText("A", 1.4f, 17.2f, glyph)
                glyph.textSize = 10.5f
                canvas.drawText("a", 12.4f, 17.2f, glyph)
            }
            BOLD -> {
                glyph.textSize = 16.5f
                canvas.drawText("B", 5.8f, 17.6f, glyph)
            }
            TEXT_COLOR -> {
                path.reset()
                path.addCircle(12f, 15.2f, 5.6f, Path.Direction.CW)
                canvas.drawPath(path, body)
                path.reset()
                path.moveTo(12f, 2.8f)
                path.lineTo(6.5f, 15.2f)
                path.lineTo(17.5f, 15.2f)
                path.close()
                canvas.drawPath(path, body)
            }
            SPACING -> {
                body.color = Color.WHITE
                rect.set(3f, 3.4f, 21f, 5.8f)
                canvas.drawRoundRect(rect, 1.2f, 1.2f, body)
                rect.set(3f, 18.2f, 21f, 20.6f)
                canvas.drawRoundRect(rect, 1.2f, 1.2f, body)
                rect.set(11f, 7.4f, 13f, 16.6f)
                canvas.drawRoundRect(rect, 1f, 1f, body)
                path.reset()
                path.moveTo(12f, 6.2f)
                path.lineTo(15.2f, 9.6f)
                path.lineTo(8.8f, 9.6f)
                path.close()
                path.moveTo(12f, 17.8f)
                path.lineTo(15.2f, 14.4f)
                path.lineTo(8.8f, 14.4f)
                path.close()
                canvas.drawPath(path, body)
            }
            DONE_COLOR, SHOW_DONE -> {
                path.reset()
                path.moveTo(4.6f, 12.6f)
                path.lineTo(9.8f, 17.8f)
                path.lineTo(19.4f, 6.2f)
                canvas.drawPath(path, stroke)
            }
            TITLE -> {
                stroke.strokeWidth = 2f
                rect.set(3.2f, 5f, 20.8f, 19f)
                canvas.drawRoundRect(rect, 2.6f, 2.6f, stroke)
                body.color = Color.WHITE
                rect.set(3.2f, 5f, 20.8f, 9.4f)
                canvas.drawRoundRect(rect, 2.6f, 2.6f, body)
            }
            SINK_DONE -> {
                body.color = Color.WHITE
                rect.set(11f, 3f, 13f, 12.4f)
                canvas.drawRoundRect(rect, 1f, 1f, body)
                path.reset()
                path.moveTo(12f, 18.4f)
                path.lineTo(6.6f, 11.6f)
                path.lineTo(17.4f, 11.6f)
                path.close()
                canvas.drawPath(path, body)
                rect.set(3f, 20.2f, 21f, 22.4f)
                canvas.drawRoundRect(rect, 1.1f, 1.1f, body)
            }
            SORT -> {
                body.color = Color.WHITE
                path.reset()
                path.moveTo(7f, 3.4f)
                path.lineTo(11.2f, 9.6f)
                path.lineTo(8.5f, 9.6f)
                path.lineTo(8.5f, 20.6f)
                path.lineTo(5.5f, 20.6f)
                path.lineTo(5.5f, 9.6f)
                path.lineTo(2.8f, 9.6f)
                path.close()
                path.moveTo(17f, 20.6f)
                path.lineTo(12.8f, 14.4f)
                path.lineTo(15.5f, 14.4f)
                path.lineTo(15.5f, 3.4f)
                path.lineTo(18.5f, 3.4f)
                path.lineTo(18.5f, 14.4f)
                path.lineTo(21.2f, 14.4f)
                path.close()
                canvas.drawPath(path, body)
            }
            BACKGROUND -> {
                stroke.strokeWidth = 2f
                rect.set(3.2f, 4.6f, 20.8f, 19.4f)
                canvas.drawRoundRect(rect, 3f, 3f, stroke)
                body.color = Color.WHITE
                rect.set(6.6f, 8.6f, 17.4f, 15.4f)
                canvas.drawRoundRect(rect, 1.6f, 1.6f, body)
            }
            OPACITY -> {
                stroke.strokeWidth = 2.2f
                rect.set(3.6f, 3.6f, 20.4f, 20.4f)
                canvas.drawArc(rect, 90f, 180f, true, body)
                canvas.drawArc(rect, -90f, 180f, true, stroke)
            }
            TIMER -> {
                stroke.strokeWidth = 2.2f
                rect.set(3.6f, 3.6f, 20.4f, 20.4f)
                canvas.drawArc(rect, 0f, 360f, false, stroke)
                path.reset()
                path.moveTo(12f, 11.4f)
                path.lineTo(12f, 7.2f)
                path.moveTo(12f, 11.4f)
                path.lineTo(15.8f, 13.6f)
                canvas.drawPath(path, stroke)
            }
        }
        canvas.restore()
    }
}
