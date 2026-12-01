package com.lighttodo.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import com.lighttodo.app.R

/**
 * Activity 转场与弹层动画的统一入口。
 *
 * 系统默认的页面切换是「上下淡入淡出」，与 iOS 导航栈的「右进左出」差别很大；
 * 这里给每条 startActivity 套上同一组动画（资源见 res/anim，样式见 styles.xml 的 Anim.Push）。
 * 弹层同理，统一 0.94 → 1 的缩放淡入。
 */
object Nav {

    /**
     * 压栈转场：新页从右侧推入、旧页左移 30% 淡出。
     *
     * 这里刻意不再用 ActivityOptionsCompat.makeCustomAnimation：那是「旧式自定义动画」，
     * 与主题里的 windowAnimationStyle 是两套互斥的机制，混用会让系统返回键走不上 close 动画
     * （返回时变成默认的上下淡出）。动画统一由 AppTheme 的 windowAnimationStyle=Anim.Push
     * 提供，这样系统返回键也走 Anim.Push 的 close 动画（slide_in_left / slide_out_right），
     * 进入与返回的手感才一致。
     */
    fun push(context: Context, intent: Intent) {
        val activity = context as? Activity
        if (activity == null) {
            // 非 Activity context（如 Application）无法承载转场动画，退回普通启动。
            context.startActivity(intent)
            return
        }
        activity.startActivity(intent)
    }
}

/** 给任意弹层套上应用内统一的动画（0.94 → 1 缩放淡入 / 140ms 快速淡出）。 */
fun Dialog.applyIosAnimation() {
    window?.setWindowAnimations(R.style.Anim_Dialog)
}
