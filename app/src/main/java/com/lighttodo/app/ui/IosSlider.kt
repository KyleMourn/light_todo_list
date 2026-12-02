package com.lighttodo.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.lighttodo.app.R

/**
 * iOS 风格滑杆（完全自绘）：4dp 细轨道 + 已填充的蓝色段 + 28dp 白色圆形滑块。
 *
 * 系统 SeekBar 的轨道会被拉伸到控件高度，无法稳定得到 iOS 那种「细轨 + 大圆点」，
 * 所以这里自己画。步长按整数取值，触摸区高 44dp（HIG 最小可点区）。
 *
 * 动效：按下/松开时滑块有 1.08 倍的缩放过渡；点按轨道时滑块用 120ms 缓动滑到手指位置，
 * 拖动过程中则严格跟手（不做动画，否则会「拖不动」）。
 */
class IosSlider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var minValue: Int = 0
    var maxValue: Int = 100
    var step: Int = 1

    var value: Int = 0
        private set

    /** 拖动过程中持续回调。 */
    var onChange: ((Int) -> Unit)? = null

    /** 松手时回调一次（用于落盘 / 刷新小组件）。 */
    var onCommit: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val trackH = 4f * density
    private val thumbR = 14f * density

    private val trackColor = ContextCompat.getColor(context, R.color.fill_tertiary)
    private val fillColor = ContextCompat.getColor(context, R.color.brand)

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x1F000000
    }
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val rect = RectF()
    private var dragging = false

    /** 滑块的显示进度（0..1）：拖动时跟手，点按时由动画驱动。 */
    private var frac = 0f

    /** 0 = 常态，1 = 按下；按下时滑块放大一圈。 */
    private var press = 0f
    private var pressAnimator: ValueAnimator? = null
    private var slideAnimator: ValueAnimator? = null

    init {
        isClickable = true
    }

    fun setValue(v: Int, notify: Boolean = false) {
        slideAnimator?.cancel()
        value = snap(v)
        frac = fractionOf(value)
        invalidate()
        if (notify) onChange?.invoke(value)
    }

    private fun snap(v: Int): Int {
        val clamped = v.coerceIn(minValue, maxValue)
        if (step <= 1) return clamped
        val steps = Math.round((clamped - minValue).toFloat() / step)
        return (minValue + steps * step).coerceIn(minValue, maxValue)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(200, widthMeasureSpec),
            resolveSize((thumbR * 2f + 16f * density).toInt(), heightMeasureSpec)
        )
    }

    /** 滑块圆心可移动的横向范围。 */
    private fun travel(): Float = (width - thumbR * 2f).coerceAtLeast(1f)

    // 弹簧会短暂越界，圆心要夹在轨道内，避免滑块被画到控件的 padding 外
    private fun centerX(): Float = thumbR + travel() * frac.coerceIn(0f, 1f)

    private fun fractionOf(v: Int): Float {
        val span = (maxValue - minValue).coerceAtLeast(1)
        return ((v - minValue).toFloat() / span).coerceIn(0f, 1f)
    }

    /** 视觉上把滑块从当前位置缓动到目标值；value 立即生效，回调不受影响。 */
    private fun animateSlideTo(target: Int) {
        val to = fractionOf(snap(target))
        if (kotlin.math.abs(to - frac) < 0.0005f) return
        slideAnimator?.cancel()
        slideAnimator = ValueAnimator.ofFloat(frac, to).apply {
            // 点按轨道时滑块弹到位：用弹簧而不是缓动，收尾会有一点点回弹，
            // 和 iOS 滑块「啪」地贴到目标的手感一致（DecelerateInterpolator 起手太冲，不像 iOS）。
            duration = IosMotion.duration(context, SLIDE_MS)
            interpolator = SLIDE_SPRING
            addUpdateListener {
                frac = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /** 按压反馈：按下 90ms 放大，松开 120ms 收回。 */
    private fun animatePress(target: Float) {
        pressAnimator?.cancel()
        pressAnimator = ValueAnimator.ofFloat(press, target).apply {
            duration = if (target > press) 90L else 120L
            interpolator = EASE
            addUpdateListener {
                press = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val cy = height / 2f
        val left = thumbR
        val right = width - thumbR
        rect.set(left, cy - trackH / 2f, right, cy + trackH / 2f)
        val radius = trackH / 2f
        track.color = trackColor
        canvas.drawRoundRect(rect, radius, radius, track)
        // 已填充段：从左边到滑块圆心
        val cx = centerX()
        if (cx > left) {
            rect.set(left, cy - trackH / 2f, cx, cy + trackH / 2f)
            track.color = fillColor
            canvas.drawRoundRect(rect, radius, radius, track)
        }
        // 按下时滑块放大 8%：与 iOS 开关同一套触觉反馈
        val r = thumbR * (1f + 0.08f * press)
        canvas.drawCircle(cx, cy + density, r + density * 0.5f, thumbShadow)
        canvas.drawCircle(cx, cy, r, thumb)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                animatePress(1f)
                parent?.requestDisallowInterceptTouchEvent(true)
                // 点按轨道：滑块缓动滑过去（先算值，动画只负责观感）
                val target = valueAt(event.x)
                setTrackedValue(target, snapVisual = false)
                animateSlideTo(target)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    // 拖动跟手：取消未完成的滑动动画
                    slideAnimator?.cancel()
                    setTrackedValue(valueAt(event.x))
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    animatePress(0f)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    onCommit?.invoke(value)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** 手指位置换算成落点值（已按步长吸附）。 */
    private fun valueAt(x: Float): Int {
        val fraction = ((x - thumbR) / travel()).coerceIn(0f, 1f)
        return snap(minValue + Math.round(fraction * (maxValue - minValue)))
    }

    /**
     * 记录一次拖动/点按的结果：值变化才回调。
     * snapVisual = false 时不立刻更新显示进度，交给 animateSlideTo 做过渡。
     */
    private fun setTrackedValue(snapped: Int, snapVisual: Boolean = true) {
        if (snapped == value) return
        value = snapped
        if (snapVisual) {
            slideAnimator?.cancel()
            frac = fractionOf(snapped)
        }
        invalidate()
        onChange?.invoke(value)
    }

    private companion object {
        /** 时长与缓动统一在 [IosMotion]。 */
        const val SLIDE_MS = IosMotion.SLIDE_MS

        val EASE = IosMotion.EASE

        /** 点按归位用弹簧（阻尼 0.75，收尾有轻微回弹）。 */
        val SLIDE_SPRING = IosMotion.SLIDE_SPRING
    }
}