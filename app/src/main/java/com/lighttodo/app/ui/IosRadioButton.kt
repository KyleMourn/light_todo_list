package com.lighttodo.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.Gravity
import android.widget.RadioButton
import androidx.core.content.ContextCompat
import com.lighttodo.app.R

/**
 * iOS 风格单选行：左边一枚自绘圆点 + 右边文字，整行可点。
 *
 * 为什么继承 RadioButton 而不是普通 View：RadioGroup 内部是按
 * 「checkedView instanceof RadioButton」判断后再调 setChecked 的，
 * 只有继承 RadioButton 的控件才能继续用 check(id) / checkedRadioButtonId 这套系统 API。
 * 这里把系统的单选图形关掉（buttonDrawable = null），改成自己画 iOS 的圆点。
 *
 * 尺寸：外圈直径 20dp（与待办圆环同尺寸）、1.5dp 描边；选中时内圆 200ms 弹出，
 * 缓动曲线取 iOS 默认的 cubic-bezier(0.25, 0.1, 0.25, 1)。
 */
class IosRadioButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : RadioButton(context, attrs) {

    private val density = resources.displayMetrics.density
    private val dotR = 10f * density
    private val innerPad = 3.5f * density
    private val gutter = 12f * density
    private val startPad = 2f * density

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val ringColor = ContextCompat.getColor(context, R.color.text_tertiary)
    private val dotColor = ContextCompat.getColor(context, R.color.brand)

    /** 0 = 未选中，1 = 选中；只用于内圆缩放动画。 */
    private var frac = 0f
    private var animator: ValueAnimator? = null

    init {
        // 关掉系统单选图形，圆点由 onDraw 自己画；文字左侧留出圆点 + 间距
        buttonDrawable = null
        gravity = Gravity.CENTER_VERTICAL
        setPadding((startPad + dotR * 2f + gutter).toInt(), paddingTop, paddingRight, paddingBottom)
    }

    override fun setChecked(checked: Boolean) {
        if (isChecked == checked) {
            super.setChecked(checked)
            return
        }
        super.setChecked(checked)
        animateTo(checked)
    }

    private fun animateTo(checked: Boolean) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(frac, if (checked) 1f else 0f).apply {
            // 内圆用弹簧弹出，落点有一点点过冲再收回（iOS 单选打点的手感）
            duration = IosMotion.duration(context, ANIM_MS)
            interpolator = TOGGLE_SPRING
            addUpdateListener {
                frac = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        // 圆点画在文字左侧预留区里，垂直居中于整行
        val cx = paddingLeft - gutter - dotR
        val cy = height / 2f
        ring.color = ringColor
        canvas.drawCircle(cx, cy, dotR - ring.strokeWidth / 2f, ring)
        if (frac > 0f) {
            dot.color = dotColor
            // 弹簧过冲不能让内圆顶出外圈：半径按夹紧后的 0..1 计算
            canvas.drawCircle(cx, cy, (dotR - innerPad) * frac.coerceIn(0f, 1f), dot)
        }
        super.onDraw(canvas)
    }

    private companion object {
        /** 时长与缓动统一在 [IosMotion]（单选与开关同为 200ms）。 */
        const val ANIM_MS = IosMotion.TOGGLE_MS

        /** 选中/取消共用开关弹簧，两个控件手感一致。 */
        val TOGGLE_SPRING = IosMotion.TOGGLE_SPRING
    }
}
