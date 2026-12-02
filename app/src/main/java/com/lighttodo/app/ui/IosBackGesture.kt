package com.lighttodo.app.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.abs

/**
 * iOS 左边缘「跟手返回」。
 *
 * 做法：在窗口最上层贴一条 16dp 宽的透明触摸条（正好落在页面 16dp 外边距里，
 * 不盖住任何卡片和按钮），按下后整页跟着手指右移；松手时按位移或速度决定「返回」还是「弹回」。
 *
 * 为什么贴一条窄条而不是拦截整个窗口：页面里的 ScrollView / WheelView / 拖拽排序都要吃
 * 竖向和长按手势，全局拦截的代价太高；16dp 宽条只认「从边缘起手的横向拖动」，
 * 竖向移动在判定阶段就被放弃（decided = false → 不作反应），不会把手势吞掉。
 *
 * 系统手势导航的冲突：Android 10+ 的左边缘是系统返回手势区，系统会先吃掉触摸。
 * 这里用 setSystemGestureExclusionRects 在左边缘「中部 200dp 高」申请例外
 * （系统只允许每边 200dp，不能整条申请），中部是拇指最常起滑的位置。
 *
 * 返回时不再播主题的 Anim.Push（overridePendingTransition(0,0)），因为页面已经被拖走了，
 * 再播一次右侧退出会看到两次位移。
 */
object IosBackGesture {

    /** 拖动超过屏宽这个比例就判定为返回（iOS 的 interactivePop 也是 0.3 左右）。 */
    private const val DISMISS_FRACTION = 0.32f

    /** 手势速度门限（dp/s），够快就无需拖到 30%。 */
    private const val FLING_DP = 700f

    /** 底衬的 tag：按 tag 找，不额外持有 Activity，避免静态表把 Activity 泄漏出去。 */
    private const val BACKDROP_TAG = "ios_backdrop"

    /**
     * 挂到 Activity 上。必须在 setContentView 之后调用。
     *
     * @param onBack 自定义返回动作（例如外观设置页的页内返回）；为 null 时直接 finish()。
     *               返回后页面的位移会在 260ms 后复位，页内返回不会留下半张截图。
     */
    fun attach(activity: Activity, onBack: (() -> Unit)? = null) {
        val decor = activity.window?.decorView as? ViewGroup ?: return
        val content = decor.findViewById<View>(android.R.id.content) ?: return

        /*
         * 页面现在是半透明窗口（res/values/themes.xml 的 AppTheme.Page），拖动页面时露出来的是
         * 下一层窗口里真正的上一页。但外观设置页是「一个 Activity 装多级页面」：页内返回时下面
         * 并没有上一级页面，露出来的却是卡片详情，等松手再跳回页内上一级就会闪一下。
         * 底衬有两种状态：页内还有上一级时贴一张「上一页」的截图（setBackdrop），拖开就能看到
         * 上一页本身；截图拿不到时退回纯页面底色（setOpaqueBehind）。都用 ImageView，
         * 图片按窗口尺寸铺满（截图本身就是按窗口大小画的，FIT_XY 不会变形）。
         */
        val backdrop = ImageView(activity).apply {
            tag = BACKDROP_TAG
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_XY
            setBackgroundColor(activity.getColor(com.lighttodo.app.R.color.bg_page))
            visibility = View.GONE
        }
        decor.addView(backdrop, 0)

        val density = activity.resources.displayMetrics.density
        val edge = (16f * density).toInt().coerceAtLeast(1)
        val screenW = activity.resources.displayMetrics.widthPixels.toFloat()
        val slop = ViewConfiguration.get(activity).scaledTouchSlop

        val strip = View(activity).apply {
            layoutParams = FrameLayout.LayoutParams(edge, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START)
            setBackgroundColor(Color.TRANSPARENT)
        }
        // 200dp 高的例外区，居中；超出部分系统不认，也就不用申请
        val band = (100f * density).toInt()
        val screenH = activity.resources.displayMetrics.heightPixels
        strip.systemGestureExclusionRects =
            listOf(Rect(0, screenH / 2 - band, edge, screenH / 2 + band))

        var startX = 0f
        var startY = 0f
        var tracking = false
        var decided = false
        var horizontal = false
        var tracker: VelocityTracker? = null

        fun dragTo(x: Float) {
            content.translationX = x.coerceIn(0f, screenW)
            // 抬起一层高度，让被拖动的页面在露出的背景上投一条阴影（iOS 的叠层观感）
            content.elevation = 8f * density
        }

        fun settleBack() {
            val spring = IosSpring(0.9f, 260L)
            IosMotion.animate(
                context = activity,
                from = content.translationX,
                to = 0f,
                spring = spring
            ) { value ->
                // 弹簧阻尼 0.9 理论上会有极小过冲；钳到 0 以上，避免收尾时页面往左抖一下
                content.translationX = value.coerceAtLeast(0f)
                if (value <= 0.5f) content.elevation = 0f
            }
        }

        /** 页面已经（或即将）整页滑走之后的收尾：换页、关页都只走这一处。 */
        fun settleAtEnd() {
            if (onBack != null) {
                onBack.invoke()
                if (activity.isFinishing) {
                    /*
                     * 页内返回走到最底一级时会 finish()（外观设置页就是这样）：这条路径
                     * 以前只复位了位移、没关主题转场，于是页面先被手指拖出屏幕，窗口又
                     * 从 0 再播一次 slide_out_right —— 观感就是「滑走又滑回来再滑走」，
                     * 用户说的「动画有两次」。这里和下面那条路径一样关掉转场。
                     */
                    activity.overridePendingTransition(0, 0)
                } else {
                    // 页内返回：把位移复位，下一帧用户看到的已经是新页面
                    content.translationX = 0f
                    content.elevation = 0f
                }
            } else {
                activity.finish()
                // 页面已经被手指拖走，不能再播主题里的右侧退出
                activity.overridePendingTransition(0, 0)
            }
        }

        fun complete() {
            val from = content.translationX
            // 已经整页拖出屏幕时不再补一段「原地不动」的收尾动画：那 240ms 里画面完全静止，
            // 松手后像是卡一下再「啪」地换成上一页，也是「划到快结束抽搐一下」的观感来源之一。
            if (from >= screenW - 1f) {
                settleAtEnd()
                return
            }
            val animator = android.animation.ValueAnimator.ofFloat(from, screenW).apply {
                duration = IosMotion.duration(activity, 240L)
                interpolator = IosMotion.EASE_IN_OUT
                addUpdateListener { content.translationX = it.animatedValue as Float }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        settleAtEnd()
                    }
                })
                start()
            }
            if (!IosMotion.animationsEnabled(activity)) animator.end()
        }

        strip.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    tracking = true
                    decided = false
                    horizontal = false
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().apply { addMovement(event) }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!tracking) return@setOnTouchListener false
                    tracker?.addMovement(event)
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (!decided) {
                        if (abs(dx) > slop && abs(dx) > abs(dy)) {
                            decided = true
                            horizontal = true
                        } else if (abs(dy) > slop && abs(dy) > abs(dx)) {
                            // 竖向起手：这是滚动或长按，不是返回；本手势到此为止
                            decided = true
                            horizontal = false
                        }
                    }
                    if (horizontal) dragTo(dx)
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!tracking) return@setOnTouchListener false
                    tracking = false
                    val velocity = tracker?.let {
                        it.computeCurrentVelocity(1000)
                        it.xVelocity
                    } ?: 0f
                    tracker?.recycle()
                    tracker = null
                    if (horizontal) {
                        val passed = content.translationX > screenW * DISMISS_FRACTION
                        val flung = velocity > FLING_DP * density
                        if (passed || flung) complete() else settleBack()
                    }
                    true
                }

                else -> true
            }
        }

        decor.addView(strip)
    }

    /**
     * 开关底衬：页内还有上一级时显示成页面底色，拖动露出的就是底色（与「返回上一级」一致）；
     * 在页内栈底时隐藏，露出下面真正的上一页。外观设置页在截不到上一页时用它兜底。
     */
    fun setOpaqueBehind(activity: Activity, opaque: Boolean) {
        val view = activity.window?.decorView?.findViewWithTag<ImageView>(BACKDROP_TAG) ?: return
        view.setImageDrawable(null)
        view.visibility = if (opaque) View.VISIBLE else View.GONE
    }

    /**
     * 把底衬换成「上一页」的截图：页内导航拖开时看到的必须是上一页本身，而不是一块纯底色。
     * 截图由调用方按窗口尺寸生成（WidgetSettingsActivity.captureBackdrop），这里只负责显示。
     */
    fun setBackdrop(activity: Activity, bitmap: Bitmap) {
        val view = activity.window?.decorView?.findViewWithTag<ImageView>(BACKDROP_TAG) ?: return
        view.setImageBitmap(bitmap)
        view.visibility = View.VISIBLE
    }
}
