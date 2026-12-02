package com.lighttodo.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.OverScroller
import androidx.core.content.ContextCompat
import com.lighttodo.app.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * iOS UIDatePicker 里的一列滚轮（整列自绘）。
 *
 * 为什么不用系统的 NumberPicker：它是平的列表，选中靠两条分隔线，滚动没有 3D 弯折，
 * 也没有边缘淡出和逐行吸附触感——这三点正是 iOS 滚轮的辨识度所在，所以在 Canvas 上重画。
 *
 * 三个关键手法：
 * 1. 每行按「离中心的距离」做 rotateX，行像一个圆柱面一样向后弯（Camera + Matrix）。
 * 2. 越靠边越透明，坡顶/坡底的行淡到几乎看不见，不会在容器边沿被硬切一刀。
 * 3. 松手后先让 OverScroller 跑惯性，再吸到最近一行，并逐行触发 CLOCK_TICK 触感。
 */
class WheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private companion object {
        /** 行高 32dp：必须等于 @dimen/wheel_row_height（高亮带高度），两边的视觉中线才齐平。 */
        const val ROW_HEIGHT_DP = 32f

        /** 每偏离中心一行倾斜 14°：iOS 的滚轮只有轻微弯折；22° 会把相邻行压出忽大忽小的行距。 */
        const val DEGREE_PER_ROW = 14f

        /** 拉到两端后的阻尼系数：0.32 表示再拉 100px 只走 32px，即 iOS 的橡皮筋。 */
        const val OVERSCROLL_RUBBER = 0.32f

        /** 低于这个速度就不算一甩，直接吸附，避免轻点一下手指抖出惯性。 */
        const val MIN_FLING_VELOCITY = 220f

        /** 可见行数：弹层按 5 行 × 32dp 固定成 160dp（@dimen/wheel_picker_height），
         * 这里只在 wrap_content 时用于量高。 */
        const val VISIBLE_ROWS = 5
    }

    /** 每行的文字；长度即行数。 */
    var labels: List<String> = emptyList()
        private set

    /** 当前选中行的下标（与 NumberPicker.value 同义）。 */
    var value: Int = 0
        private set

    /** 跨过一行就回调一次：和 NumberPicker.OnValueChangeListener 一样只在变化时触发。 */
    var onValueChanged: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val rowHeight = ROW_HEIGHT_DP * density

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        // iOS UIDatePicker 的滚轮字号比标题小一档：22sp 的数字把 32dp 的行撑满，行距就没了余量
        textSize = resources.getDimension(R.dimen.wheel_text)
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        color = ContextCompat.getColor(context, R.color.text_primary)
        // SF Pro 的数字是等宽的：滚动时数字不会随字形宽窄左右跳，这是 iOS 滚轮很细微但很关键的一点
        fontFeatureSettings = "tnum"
    }

    private val camera = Camera()
    private val matrix = Matrix()

    /** 滚动偏移：等于 value * rowHeight 时该行正好落在中线上。 */
    private var offset = 0f

    private var lastTouchY = 0f
    private var velocityTracker: VelocityTracker? = null
    private var flingScroller: OverScroller? = null
    private var settleAnimator: ValueAnimator? = null

    init {
        // Android Camera 默认站在 z=-8 的「72dpi 假设」位置：高密度屏上透视过猛，
        // 越靠边的行被压得越扁，观感就是行距忽大忽小。按屏幕密度把相机退到 -8*density。
        camera.setLocation(0f, 0f, -8f * density)
        isClickable = true
        // 点按不改变选中值，但也不能把事件漏给外层，否则弹层外的点击会被误判
        isFocusable = true
    }

    /** 换一列文字（例如 2 月只有 28 天）：选中下标按新长度收敛，不要越界。 */
    fun setLabels(list: List<String>) {
        abortMotion()
        labels = list
        value = value.coerceIn(0, maxValue())
        offset = value * rowHeight
        invalidate()
    }

    /** 直接跳到某一行（弹层打开时把当前值摆到中间）。 */
    fun setValue(index: Int) {
        abortMotion()
        value = index.coerceIn(0, maxValue())
        offset = value * rowHeight
        invalidate()
    }

    private fun maxValue(): Int = (labels.size - 1).coerceAtLeast(0)

    private fun maxOffset(): Float = maxValue() * rowHeight

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            (rowHeight * VISIBLE_ROWS).roundToInt()
        } else {
            MeasureSpec.getSize(heightMeasureSpec)
        }
        val width = when (MeasureSpec.getMode(widthMeasureSpec)) {
            // 父级给的是权重宽（EXACTLY）或上限（AT_MOST），直接用，文字居中即可
            MeasureSpec.EXACTLY, MeasureSpec.AT_MOST -> MeasureSpec.getSize(widthMeasureSpec)
            else -> {
                var widest = 0f
                labels.forEach { widest = maxOf(widest, textPaint.measureText(it)) }
                (widest + rowHeight).roundToInt()
            }
        }
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        if (labels.isEmpty()) return
        val cx = width / 2f
        val cy = height / 2f
        // 只画可能落进可视区的那几行；远处的行被压成一条线，画了也看不见
        val first = (((offset - cy) / rowHeight).toInt() - 1).coerceAtLeast(0)
        val last = (((offset + cy) / rowHeight).toInt() + 1).coerceAtMost(maxValue())
        for (i in first..last) {
            val dy = i * rowHeight - offset
            if (abs(dy) > cy + rowHeight) continue
            drawRow(canvas, labels[i], cx, cy + dy, dy, cy)
        }
    }

    /**
     * 画一行：绕这一行自己的中心做 rotateX，再按离中心的距离减透明度。
     * dy 是这一行中心相对滚轮中线的偏移（上负下正）。
     */
    private fun drawRow(canvas: Canvas, text: String, centerX: Float, centerY: Float, dy: Float, cy: Float) {
        // 上面一行（dy<0）往后倒，下面一行往前倾，合起来才是圆柱面而不是一面斜板
        val angle = -dy / rowHeight * DEGREE_PER_ROW
        if (abs(angle) >= 90f) return
        camera.save()
        camera.rotateX(angle)
        camera.getMatrix(matrix)
        camera.restore()
        // 先平移到原点再旋转、再平移回去：让旋转轴穿过这一行的中间
        matrix.preTranslate(-centerX, -centerY)
        matrix.postTranslate(centerX, centerY)

        // 越靠边越淡：最外侧只剩 0.15。iOS 滚轮在可视区边缘几乎看不见，
        // 只留 0.2 的话坡顶/坡底会变成两条灰线贴在容器上下沿。
        val fade = 1f - (abs(dy) / cy).coerceIn(0f, 1f) * 0.85f
        textPaint.alpha = (fade * 255f).roundToInt().coerceIn(0, 255)

        canvas.save()
        canvas.concat(matrix)
        val baseline = centerY - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(text, centerX, baseline, textPaint)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (labels.size <= 1) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                abortMotion()
                // 滚轮要吃掉竖向拖动，不然外层 ScrollView 会先把它当成页面滚动
                parent?.requestDisallowInterceptTouchEvent(true)
                lastTouchY = event.y
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dy = lastTouchY - event.y
                lastTouchY = event.y
                applyOffset(offset + dy, rubber = true)
            }

            MotionEvent.ACTION_UP -> {
                val tracker = velocityTracker.also { velocityTracker = null }
                val velocity = if (tracker != null) {
                    tracker.addMovement(event)
                    tracker.computeCurrentVelocity(1000)
                    tracker.yVelocity
                } else {
                    0f
                }
                tracker?.recycle()
                if (abs(velocity) >= MIN_FLING_VELOCITY) fling(-velocity) else settle()
            }

            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                settle()
            }
        }
        return true
    }

    /** 把新的偏移钳进 [0, max]；越界部分乘阻尼，松手后由 settle() 弹回去。 */
    private fun applyOffset(raw: Float, rubber: Boolean) {
        val max = maxOffset()
        offset = when {
            raw < 0f -> if (rubber) raw * OVERSCROLL_RUBBER else 0f
            raw > max -> if (rubber) max + (raw - max) * OVERSCROLL_RUBBER else max
            else -> raw
        }
        syncValue()
        invalidate()
    }

    /** 偏移变化后更新选中下标，跨行时给一次轻触感（iOS 滚轮每过一行都会「嗒」一下）。 */
    private fun syncValue() {
        val picked = (offset / rowHeight).roundToInt().coerceIn(0, maxValue())
        if (picked == value) return
        value = picked
        if (isHapticFeedbackEnabled) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onValueChanged?.invoke(picked)
    }

    private fun fling(velocity: Float) {
        val scroller = OverScroller(context)
        flingScroller = scroller
        // 甩得太猛会让滚轮跳过头，6000px/s 已经够翻完整列
        val capped = velocity.coerceIn(-6000f, 6000f)
        // 参数顺序是 (startX, startY, velX, velY, minX, maxX, minY, maxY)：
        // 纵向范围要落在 minY=0 / maxY=maxOffset，写成 maxX 会让 y 被钳进 [0,0]，
        // 一甩就整列弹回第一行。
        scroller.fling(
            0, offset.roundToInt(), 0, capped.roundToInt(),
            0, 0, 0, maxOffset().roundToInt()
        )
        postOnAnimation(flingTick)
    }

    private val flingTick = object : Runnable {
        override fun run() {
            val scroller = flingScroller ?: return
            if (scroller.computeScrollOffset()) {
                applyOffset(scroller.currY.toFloat(), rubber = false)
                postOnAnimation(this)
            } else {
                flingScroller = null
                settle()
            }
        }
    }

    /**
     * 吸附到最近一行：用全局 [IosMotion.WHEEL_SPRING]（阻尼 0.9）。
     * 阻尼不能太小——过冲会让数字越过一格再弹回来，看起来像选错值。
     */
    private fun settle() {
        val target = (offset / rowHeight).roundToInt().coerceIn(0, maxValue()) * rowHeight
        if (abs(target - offset) < 0.5f) {
            applyOffset(target, rubber = false)
            return
        }
        settleAnimator?.cancel()
        settleAnimator = ValueAnimator.ofFloat(offset, target).apply {
            duration = IosMotion.duration(context, IosMotion.WHEEL_MS)
            interpolator = IosMotion.WHEEL_SPRING
            addUpdateListener { applyOffset(it.animatedValue as Float, rubber = false) }
            start()
        }
    }

    private fun abortMotion() {
        removeCallbacks(flingTick)
        flingScroller?.abortAnimation()
        flingScroller = null
        settleAnimator?.cancel()
        settleAnimator = null
    }

    override fun onDetachedFromWindow() {
        abortMotion()
        velocityTracker?.recycle()
        velocityTracker = null
        super.onDetachedFromWindow()
    }
}
