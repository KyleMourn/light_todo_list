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
 * iOS 风格开关（完全自绘）。
 *
 * 为什么不用系统 Switch：本项目 Activity 都是 ComponentActivity，系统 Switch 的外观
 * 随厂商 / 版本变化很大，无法稳定复刻 iOS 的「52x31 轨道 + 28 圆形滑块 + 绿开灰关」。
 *
 * 尺寸：轨道 52x31dp，滑块直径 28dp；打开时滑块右移。
 *
 * 时长/缓动按 iOS 取值：切换 200ms（UISwitch 开合的实际观感时长），缓动即 iOS 默认的
 * cubic-bezier(0.25, 0.1, 0.25, 1)（≈ ease），快起慢收，不会像线性那样显生硬；
 * 按压反馈按下 90ms 放大、松开 120ms 收回（松开稍慢，手感更「弹」）。
 */
class IosSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var isChecked: Boolean = false
        private set

    /** 用户操作导致的切换（不包含代码调用 setChecked）。 */
    var onCheckedChange: ((Boolean) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val trackW = 52f * density
    private val trackH = 31f * density
    private val thumbR = 14f * density

    private val trackColorOn = ContextCompat.getColor(context, R.color.success)
    private val trackColorOff = ContextCompat.getColor(context, R.color.switch_track_off)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x1F000000
    }
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val trackRect = RectF()

    /** 0 = 关，1 = 开；用于过渡动画。 */
    private var fraction = 0f
    private var animator: ValueAnimator? = null

    /** 0 = 常态，1 = 按下；按下时滑块放大一圈，给出触觉反馈。 */
    private var press = 0f
    private var pressAnimator: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
    }

    /** 代码设置状态（不回调）。 */
    fun setChecked(checked: Boolean) {
        animator?.cancel()
        isChecked = checked
        fraction = if (checked) 1f else 0f
        invalidate()
    }

    private fun animateTo(target: Boolean) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(fraction, if (target) 1f else 0f).apply {
            // 弹簧解析解：滑块先冲到位再轻微回落（过冲约 4%），比纯缓动更接近 UISwitch 的收尾；
            // 系统动画缩放为 0 时 duration 直接是 0，落在终态。
            duration = IosMotion.duration(context, TOGGLE_MS)
            interpolator = TOGGLE_SPRING
            addUpdateListener {
                fraction = it.animatedValue as Float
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

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(trackW.toInt(), widthMeasureSpec),
            resolveSize(trackH.toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        trackRect.set(0f, (h - trackH) / 2f, w, (h + trackH) / 2f)
        val radius = trackRegRadius()
        // 弹簧会短暂越过 1 / 低于 0：颜色和位置都必须夹回 0..1，
        // 否则 track 会朝未定义色插值、滑块会被画到轨道外面。
        val shown = fraction.coerceIn(0f, 1f)
        // 轨道：关 → 灰，开 → 系统绿，按 fraction 插值
        fill.color = blend(trackColorOff, trackColorOn, shown)
        canvas.drawRoundRect(trackRect, radius, radius, fill)
        // 滑块：始终是一枚白色圆，阴影用软件层绘制；按下时半径放大 8%
        val r = thumbR * (1f + 0.08f * press)
        val cx = thumbR + shown * (w - thumbR * 2f)
        val cy = h / 2f
        canvas.drawCircle(cx, cy + density, r + density * 0.5f, thumbShadow)
        canvas.drawCircle(cx, cy, r, thumb)
    }

    private fun trackRegRadius(): Float = trackRect.height() / 2f

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (isEnabled) animatePress(1f)
                return true
            }
            MotionEvent.ACTION_UP -> {
                animatePress(0f)
                if (isEnabled) {
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                animatePress(0f)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /**
     * 无障碍激活入口（TalkBack 的「双击」、外接键盘回车）最终都会走到这里。
     * 复用手势的 toggle()，否则开关只发声不翻转（L8）。
     */
    override fun performClick(): Boolean {
        super.performClick()
        if (isEnabled) toggle()
        return true
    }

    /** 切换一次状态并回调（手势与无障碍共用）。 */
    private fun toggle() {
        isChecked = !isChecked
        animateTo(isChecked)
        onCheckedChange?.invoke(isChecked)
    }

    private companion object {
        /** 时长与缓动统一在 [IosMotion]；保留短名只为让调用点不写长前缀。 */
        const val TOGGLE_MS = IosMotion.TOGGLE_MS

        val EASE = IosMotion.EASE

        /** 切换用弹簧：末段略有过冲，和 UISwitch 一致。 */
        val TOGGLE_SPRING = IosMotion.TOGGLE_SPRING
    }

    /** 两个 ARGB 颜色按 t（0..1）线性插值。 */
    private fun blend(from: Int, to: Int, t: Float): Int {
        val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t).toInt()
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * t).toInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * t).toInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).toInt()
        return Color.argb(a, r, g, b)
    }
}