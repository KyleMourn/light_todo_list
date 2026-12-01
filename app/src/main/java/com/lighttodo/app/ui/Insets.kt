package com.lighttodo.app.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * 系统栏内边距统一处理。
 *
 * 项目里的 Activity 都是 ComponentActivity（非 AppCompat），没有现成的 fitsSystemWindows 行为，
 * 所以由这里在布局原有的 padding 之上「追加」系统栏 inset：既不钻到状态栏/挖孔下面，也不被手势条压住。
 * 只追加一次，原始 padding 在设置监听时读取，因此布局里的数值仍然是设计令牌。
 * 所有监听器都返回 [WindowInsetsCompat.CONSUMED]：内边距已在这里补齐，父容器不必再处理同一批 inset。
 */
object Insets {

    /** 上下都追加（整页滚动容器用它，配合 ScrollView 的 clipToPadding=false）。 */
    fun applyVertical(view: View) {
        val baseTop = view.paddingTop
        val baseBottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = baseTop + bars.top, bottom = baseBottom + bars.bottom)
            // 消费掉：避免父层再按同一批系统栏 inset 追加一次间距
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** 只追加顶部（有独立底栏的页面用它）。 */
    fun applyTop(view: View) {
        val baseTop = view.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            v.updatePadding(top = baseTop + insets.getInsets(WindowInsetsCompat.Type.systemBars()).top)
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(view)
    }

    /**
     * 上下都追加，且底部同时考虑输入法。
     *
     * 有输入框的页面用它：键盘弹出时窗口若被 adjustResize 压缩，ime 这条 inset 相对窗口是 0，
     * 不会重复叠加；若运行在 edge-to-edge（targetSdk 35+ 在 Android 15 上强制生效）导致窗口
     * 不再压缩，ime 就是键盘高度，正好把内容顶上去，输入框不会被盖住。
     */
    fun applyVerticalWithIme(view: View) {
        val baseTop = view.paddingTop
        val baseBottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.updatePadding(
                top = baseTop + bars.top,
                bottom = baseBottom + maxOf(bars.bottom, ime.bottom)
            )
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** 只追加底部（列表最后一行不被手势条挡住）。 */
    fun applyBottom(view: View) {
        val baseBottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            v.updatePadding(bottom = baseBottom + insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom)
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(view)
    }
}
