package com.lighttodo.app.widget

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import com.lighttodo.app.R
import com.lighttodo.app.util.AppLog

/**
 * 一张卡片最终使用的五个颜色。
 *
 * overdue 除了「提醒作废且未完成」的行尾摘要（见 ReminderSchedule.isExpired），还用于
 * 「15 分钟内就要响」的行尾铃铛；brand 则是普通待设置的铃铛 —— 两者都不参与标题/圆圈着色，
 * 标题变红会把整张卡读成报警牌。
 */
data class WidgetColors(val background: Int, val text: Int, val done: Int, val overdue: Int, val brand: Int)

/**
 * 卡片取色的唯一入口：用户自定义 → 令牌色（随系统深浅色）→ 可选的壁纸底色。
 *
 * 为什么单独成文件：桌面渲染（WidgetRenderer）、列表项（TodoWidgetService）与 App 内预览
 * 三处都要取色，各写一遍必然会漂——之前小组件固定深色、App 里却是浅色就是这么来的。
 *
 * 优先级：用户在设置页显式选过色（useSystemColors = false）时一切以用户为准；
 * 否则走 values / values-night 的令牌；最后才叠加可选的壁纸色。
 * 卡片背景透明度（backgroundColor 的 alpha）在两种来源之上统一生效，见 [withAlpha]。
 */
object WidgetPalette {

    private const val TAG = "LightTodoPalette"

    /**
     * 壁纸主色掺进底色的比例。
     *
     * 0.18 是「能看出壁纸色、但白底不会变脏、黑底不会发灰」的上限值；再高就要连文字色一起
     * 重算，否则对比度掉到读不清（见 [contrastOk] 的兜底）。
     */
    private const val WALLPAPER_TINT_RATIO = 0.18f

    /** 文字与底色的相对亮度差下限；低于它宁可不掺壁纸色，也不能让卡片读不清。 */
    private const val MIN_LUMINANCE_GAP = 0.30

    fun resolve(context: Context, config: WidgetConfig): WidgetColors {
        if (!config.useSystemColors) {
            // 用户自定义配色时逾期色仍用令牌红：红色是语义色，跟着卡片配色走就没有「红」的意思了。
            return WidgetColors(
                config.backgroundColor,
                config.textColor,
                config.doneTextColor,
                context.getColor(R.color.text_danger),
                context.getColor(R.color.brand)
            )
        }
        val text = context.getColor(R.color.text_primary)
        val done = context.getColor(R.color.text_secondary)
        val tokenBackground = context.getColor(R.color.card_bg)
        val tinted = if (config.useWallpaperColor) wallpaperTint(context, tokenBackground) else null
        val base = if (tinted != null && contrastOk(tinted, text)) tinted else tokenBackground
        // 透明度盖在最终底色上：掺过壁纸色的底色同样适用，否则跟随系统 / 壁纸时拉透明度毫无反应。
        return WidgetColors(
            withAlpha(base, config.backgroundColor), text, done, context.getColor(R.color.text_danger),
            context.getColor(R.color.brand)
        )
    }

    /**
     * 把用户选的背景色里的 alpha 搬到底色上，RGB 仍取底色。
     *
     * 为什么只搬 alpha：底色的 RGB 有自己的来源（令牌色或壁纸掺色），而「背景透明度」是用户
     * 唯一能控制的不透明度，只有 alpha 该被搬过去。完全不透明时直接返回，省掉一次位运算。
     */
    private fun withAlpha(base: Int, override: Int): Int {
        val alpha = Color.alpha(override)
        return if (alpha == 255) base else Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
    }

    /** 取壁纸主色与底色混合；取不到（API 低、壁纸色为空、ROM 不给）就返回 null 走回落。 */
    private fun wallpaperTint(context: Context, base: Int): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching {
            val colors = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?: return null
            val primary = colors.primaryColor.toArgb()
            blend(base, primary, WALLPAPER_TINT_RATIO)
        }.onFailure { AppLog.w(TAG, "读取壁纸颜色失败，回落令牌底色：" + it.message) }.getOrNull()
    }

    /** 把 tint 按 ratio 混进 base；alpha 一起混，避免半透明底色被抬成不透明。 */
    private fun blend(base: Int, tint: Int, ratio: Float): Int {
        fun mix(from: Int, to: Int) = (from + (to - from) * ratio).toInt().coerceIn(0, 255)
        return Color.argb(
            mix(Color.alpha(base), Color.alpha(tint)),
            mix(Color.red(base), Color.red(tint)),
            mix(Color.green(base), Color.green(tint)),
            mix(Color.blue(base), Color.blue(tint))
        )
    }

    private fun contrastOk(background: Int, text: Int): Boolean =
        kotlin.math.abs(luminance(background) - luminance(text)) >= MIN_LUMINANCE_GAP

    /** WCAG 相对亮度；用来做「掺了壁纸色之后还读得清吗」的判断。 */
    private fun luminance(color: Int): Double {
        fun channel(value: Int): Double {
            val c = value / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color)) + 0.0722 * channel(Color.blue(color))
    }
}
