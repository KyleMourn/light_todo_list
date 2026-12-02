package com.lighttodo.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.lighttodo.app.R
import kotlin.math.abs
import kotlin.math.max

/**
 * iOS 底部 sheet：从底部升起、顶部圆角、背后压一层随位移变淡的遮罩，向下拖动可关闭。
 *
 * 为什么不用 Dialog + 布局拼：下拉关闭需要「跟手位移 + 松手按速度判定」，
 * 用窗口自带的弹出动画做不到跟手；这里让 Dialog 占满整屏（背景透明），
 * 自己画遮罩和圆角面板，面板 translationY 直接跟着手指走。
 *
 * 与弹层的分工（spec §4）：
 * - 选择类（时间滚轮、颜色、列表选择）用本 sheet，允许拖拽关闭；
 * - 确认类（改名、删除确认）仍是居中 alert，只有缩放淡入淡出。
 */
class IosSheet private constructor(context: Context) : Dialog(context, R.style.SheetDialog) {

    private lateinit var root: FrameLayout
    private lateinit var scrim: View
    private lateinit var panel: LinearLayout
    private lateinit var handleTouch: View

    private var entered = false
    private var velocity: VelocityTracker? = null
    private var dragging = false
    private var startY = 0f
    private var minHeight = 0

    /** 关闭回调（在动画结束后触发，可用于恢复焦点）。 */
    var onDismissed: (() -> Unit)? = null

    companion object {
        /**
         * 在 [activity] 上弹出一个 sheet，[content] 会被放进圆角面板里（宽度铺满）。
         * 调用方负责 content 内部的内边距，面板只提供背景、圆角、把手与遮罩。
         */
        fun show(activity: Activity, content: View): IosSheet {
            val sheet = IosSheet(activity)
            sheet.setContentViewInternal(content)
            sheet.show()
            return sheet
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 面板高度未知，先按屏幕高度给一个下限，拖动时用面板实际高度计算遮罩
        minHeight = context.resources.displayMetrics.heightPixels / 4
        root = FrameLayout(context)
        scrim = View(context).apply {
            setBackgroundColor(ContextCompat.getColor(context, R.color.scrim))
            alpha = 0f
            setOnClickListener { dismissAnimated() }
        }
        root.addView(
            scrim,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet)
            clipToPadding = false
        }
        val panelParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        root.addView(panel, panelParams)

        // 面板底部要让开手势条：dialog 窗口在 targetSdk 35+ 也是 edge-to-edge
        val baseBottom = context.resources.getDimensionPixelSize(R.dimen.space_8)
        panel.setPadding(0, 0, 0, baseBottom)
        ViewCompat.setOnApplyWindowInsetsListener(panel) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(bottom = baseBottom + bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        // 顶部把手：36x5 的灰色圆角条，外面套一个 24dp 高的触摸区（手指不容易点中 5dp）
        val handleBar = View(context).apply {
            setBackgroundResource(R.drawable.bg_sheet_handle)
        }
        val handleArea = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                resources.getDimensionPixelSize(R.dimen.space_24)
            )
            addView(
                handleBar,
                FrameLayout.LayoutParams(
                    resources.getDimensionPixelSize(R.dimen.space_36),
                    resources.getDimensionPixelSize(R.dimen.space_4),
                    Gravity.CENTER
                )
            )
        }
        panel.addView(handleArea)
        handleTouch = handleArea
        setContentView(root)
    }

    private fun setContentViewInternal(content: View) {
        if (::panel.isInitialized) {
            panel.addView(
                content,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        } else {
            pendingContent = content
        }
    }

    private var pendingContent: View? = null

    override fun onStart() {
        super.onStart()
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setGravity(Gravity.BOTTOM)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            // 遮罩自己画，窗口的 dim 必须关掉，否则会和自绘遮罩叠加成两层黑
            setDimAmount(0f)
        }
        pendingContent?.let { content ->
            panel.addView(
                content,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            pendingContent = null
        }
        installDrag()
        if (!entered) {
            entered = true
            playEnter()
        }
    }

    /** 升起动画：遮罩淡入 + 面板从屏幕下方弹上来。 */
    private fun playEnter() {
        panel.post {
            if (!IosMotion.animationsEnabled(context)) {
                scrim.alpha = 1f
                panel.translationY = 0f
                return@post
            }
            val start = max(panel.height.toFloat(), minHeight.toFloat())
            panel.translationY = start
            scrim.animate().alpha(1f).setDuration(IosMotion.duration(context, 220L))
                .setInterpolator(IosMotion.EASE).start()
            IosMotion.animate(context, start, 0f, IosMotion.SHEET_SPRING) { value ->
                panel.translationY = value
            }
        }
    }

    /** 拖动把手关闭：面板跟手，遮罩按位移比例变淡。 */
    private fun installDrag() {
        handleTouch.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = true
                    startY = event.rawY
                    velocity?.recycle()
                    velocity = VelocityTracker.obtain().apply { addMovement(event) }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!dragging) return@setOnTouchListener false
                    velocity?.addMovement(event)
                    val dy = max(0f, event.rawY - startY)
                    panel.translationY = dy
                    val span = max(panel.height.toFloat(), minHeight.toFloat())
                    scrim.alpha = (1f - dy / span).coerceIn(0f, 1f)
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dragging) return@setOnTouchListener false
                    dragging = false
                    val speed = velocity?.let {
                        it.computeCurrentVelocity(1000)
                        it.yVelocity
                    } ?: 0f
                    velocity?.recycle()
                    velocity = null
                    val span = max(panel.height.toFloat(), minHeight.toFloat())
                    // 拖过 1/4 或往下甩得够快（800dp/s）就关
                    val shouldClose = panel.translationY > span / 4f ||
                        speed > 800f * context.resources.displayMetrics.density
                    if (shouldClose) dismissAnimated() else springBack()
                    true
                }

                else -> true
            }
        }
    }

    private fun springBack() {
        val from = panel.translationY
        val fromAlpha = scrim.alpha
        IosMotion.animate(context, from, 0f, IosMotion.SHEET_SPRING) { value ->
            panel.translationY = value
            scrim.alpha = fromAlpha + (1f - fromAlpha) * (1f - value / max(from, 1f)).coerceIn(0f, 1f)
        }
    }

    /** 真正关闭窗口。object 表达式里拿不到 super，只好包一层。 */
    private fun dismissNow() {
        super.dismiss()
    }

    /** 收起动画；关闭动作必须等动画结束再 dismiss，否则面板会直接消失。 */
    fun dismissAnimated() {
        if (!isShowing) return
        val span = max(panel.height.toFloat(), minHeight.toFloat())
        val from = panel.translationY
        if (!IosMotion.animationsEnabled(context)) {
            super.dismiss()
            return
        }
        val animator = android.animation.ValueAnimator.ofFloat(from, span).apply {
            duration = IosMotion.duration(context, 220L)
            interpolator = IosMotion.EASE_IN_OUT
            addUpdateListener {
                val value = it.animatedValue as Float
                panel.translationY = value
                scrim.alpha = (1f - value / span).coerceIn(0f, 1f)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    dismissNow()
                    onDismissed?.invoke()
                }
            })
            start()
        }
        if (!IosMotion.animationsEnabled(context)) animator.end()
    }

    override fun dismiss() {
        dismissAnimated()
    }

    override fun onBackPressed() {
        dismissAnimated()
    }

    /** 拖动中不能误触发「点遮罩关闭」 */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        return if (abs(event.y - startY) > 0f && dragging) true else super.onTouchEvent(event)
    }
}
