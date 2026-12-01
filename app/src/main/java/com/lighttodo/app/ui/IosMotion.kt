package com.lighttodo.app.ui

import android.view.animation.Interpolator
import android.view.animation.PathInterpolator

/**
 * iOS 动效的单一来源：缓动曲线 + 控件内瞬时反馈的时长。
 *
 * 为什么要有这个文件：docs/apple-ui-spec.md §5 要求「动效节奏只认 animMs 一个来源」，
 * 但实现里 IosSwitch / IosRadioButton / IosSlider / 页面转场各自写死了毫秒，缓动曲线也抄了四份
 * （只读复查 task-17 回执第 8 条）。四份改一份，动效节奏就会慢慢散掉。
 *
 * 边界（已同步写进 spec §5）：这里管的是控件内部的即时反馈与页内转场；
 * res/anim 下的 activity 转场时长只能留在 XML（动画资源引用不到 Kotlin 常量），
 * 两边的对应关系记在 spec 的表格里，改动时一起改。
 */
object IosMotion {

    /** iOS 默认缓动 cubic-bezier(0.25, 0.1, 0.25, 1)，即 CSS 的 ease。 */
    val EASE: Interpolator = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)

    /** 开关切换 / 单选打点：与 iOS 的 0.2s 一致。 */
    const val TOGGLE_MS = 200L

    /** 点按滑块轨道后归位：比开关短，拖尾感更轻。 */
    const val SLIDE_MS = 120L

    /** 页内导航（外观页与提醒设置之间）转场。 */
    const val PAGE_MS = 180L
}
