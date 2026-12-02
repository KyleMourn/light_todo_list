package com.lighttodo.app.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * iOS 动效的唯一来源（docs/apple-ui-spec.md §5）。
 *
 * 为什么集中在这里：上一轮 IosSwitch / IosRadioButton / IosSlider / 页面转场各自写死毫秒数，
 * 缓动曲线抄了四份，改一处就对不齐。现在只有这里能出现时长与曲线，XML 里只能出现
 * 「Activity 转场」那四支动画（XML 动画时长无法在代码里改），两边的对应关系写在 spec 的表格里。
 *
 * 曲线只有两条（spec 硬性规定）：
 * - [EASE] = cubic-bezier(0.25, 0.1, 0.25, 1)，≈ iOS 的 ease，用于位移、淡入淡出；
 * - [EASE_IN_OUT] = cubic-bezier(0.42, 0, 0.58, 1)，用于「同一条线上的两头一起动」。
 *
 * 弹簧是解析解而不是 DynamicAnimation：项目零第三方依赖（约束），而 iOS 的弹簧本质上就是
 * 一个欠阻尼谐振子，[IosSpring] 用闭式解直接算，不需要物理引擎逐帧积分，也不会因掉帧变慢。
 *
 * 无障碍：系统「动画时长缩放」设为 0 时（开发者选项 / 省电模式），[animationsEnabled] 返回 false，
 * 所有动效直接落到终态，不做任何过渡。
 */
object IosMotion {

    /** iOS 默认缓动 ≈ ease。 */
    val EASE: TimeInterpolator = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)

    /** 两端同时运动的缓动。 */
    val EASE_IN_OUT: TimeInterpolator = PathInterpolator(0.42f, 0f, 0.58f, 1f)

    // ===== 时长（毫秒）=====

    /** 开关 / 单选打点：iOS UISwitch 的实际观感时长。 */
    const val TOGGLE_MS = 200L

    /** 点按滑杆轨道时的归位。 */
    const val SLIDE_MS = 120L

    /** 页内元素（分段控件指示块、导航标题过渡）。 */
    const val PAGE_MS = 180L

    /** 滚轮吸附。 */
    const val WHEEL_MS = 200L

    /** 列表行增删（RecyclerView 与首页卡片共用）。 */
    const val ROW_MS = 220L

    /** 底部 sheet 升起 / 收起。 */
    const val SHEET_MS = 320L

    // ===== 弹簧预设 =====
    // damping = 阻尼比：1 为临界阻尼（不过冲），越小回弹越明显。
    // TOGGLE 取 0.72（约 4% 过冲，iOS 开关几乎看不出过冲但收尾有力）；
    // SLIDE 取 0.75；WHEEL 取 0.9（滚轮只能轻微回弹，过冲会让数字越过一格）；
    // SHEET / ROW 取 0.9，弹层与行过渡不宜甩动。

    val TOGGLE_SPRING = IosSpring(0.72f, TOGGLE_MS)
    val SLIDE_SPRING = IosSpring(0.75f, 240L)
    val WHEEL_SPRING = IosSpring(0.9f, WHEEL_MS)
    val SHEET_SPRING = IosSpring(0.9f, SHEET_MS)
    val ROW_SPRING = IosSpring(0.9f, ROW_MS)

    /**
     * 系统动画时长缩放是否为 0。读 Settings.Global 而不是看 ValueAnimator.getDurationScale：
     * 后者在 API 33 前拿不到稳定的全局值，而开发者选项/省电模式都会改 Global 这一项。
     */
    fun animationsEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    }.getOrDefault(true)

    /** 允许动效时返回原时长，否则返回 0（动画会直接结束在终态）。 */
    fun duration(context: Context, ms: Long): Long = if (animationsEnabled(context)) ms else 0L

    /** 用弹簧把浮点值从 [from] 推到 [to]；关闭动效时直接给终值。 */
    fun animate(
        context: Context,
        from: Float,
        to: Float,
        spring: IosSpring,
        onUpdate: (Float) -> Unit
    ) {
        if (!animationsEnabled(context)) {
            onUpdate(to)
            return
        }
        ValueAnimator.ofFloat(from, to).apply {
            duration = spring.durationMs
            interpolator = spring
            addUpdateListener { onUpdate(it.animatedValue as Float) }
            start()
        }
    }

    /**
     * 给可点视图加「按下缩小」反馈（iOS 的 cell 高亮是整块压深 + 轻微收缩）。
     * 只动 scale，不动背景色：卡片的按压底色仍由 bg_*_ripple 负责。
     */
    fun pressable(view: View, scale: Float = 0.96f) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate()
                    .scaleX(scale).scaleY(scale)
                    .setDuration(90L)
                    .setInterpolator(EASE)
                    .start()

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(TOGGLE_MS)
                    .setInterpolator(TOGGLE_SPRING)
                    .start()
            }
            // 返回 false：点击仍交给 View 自己的 onClick，缩放只是视觉层
            false
        }
    }

    /**
     * 动态加进 LinearLayout 的行做「淡入 + 轻微上移」。
     * index 用于错开相邻行的起点（最多 180ms），避免整屏同时出现。
     */
    fun reveal(view: View, index: Int = 0) {
        val context = view.context
        if (!animationsEnabled(context)) {
            view.alpha = 1f
            view.translationY = 0f
            return
        }
        val dy = 12f * context.resources.displayMetrics.density
        view.alpha = 0f
        view.translationY = dy
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay((index * 30L).coerceAtMost(180L))
            .setDuration(ROW_MS)
            .setInterpolator(EASE)
            .start()
    }
}

/**
 * 欠阻尼弹簧的闭式解，实现 [TimeInterpolator]。
 *
 * 位移（归一化到 1）：
 *   x(t) = 1 - e^(-ζωt) * (cos(ωd t) + ζω/ωd * sin(ωd t))
 * 其中 ω = 4/(ζT) 让包络在 t=T 时衰减到 2%，ωd = ω√(1-ζ²)。
 * 末尾除以 x(T)，保证 getInterpolation(1f) 恰好等于 1，不会在动画结束瞬间跳一下。
 *
 * @param damping 阻尼比，0.05～0.98（1 会退化成正弦为 0 的临界阻尼）
 * @param durationMs 稳定时间（毫秒），也是 ValueAnimator 的 duration
 */
class IosSpring(val damping: Float, val durationMs: Long) : TimeInterpolator {

    private val zeta = damping.coerceIn(0.05f, 0.98f)
    private val seconds = (durationMs.coerceAtLeast(1L)) / 1000f
    private val omega = 4f / (zeta * seconds)
    private val omegaD = omega * sqrt(1f - zeta * zeta)
    private val end = raw(1f)

    override fun getInterpolation(input: Float): Float = when {
        input <= 0f -> 0f
        input >= 1f -> 1f
        else -> raw(input) / end
    }

    private fun raw(t: Float): Float {
        val s = t * seconds
        return 1f - exp(-zeta * omega * s) *
            (cos(omegaD * s) + zeta * omega / omegaD * sin(omegaD * s))
    }
}
