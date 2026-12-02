package com.lighttodo.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import com.lighttodo.app.R

/**
 * 桌面卡片行尾的铃铛图标。
 *
 * 为什么不直接用 ImageView + tint：AppWidget 的 RemoteViews 只能塞 Bitmap（setImageViewBitmap），
 * 拿不到 View 实例去 setImageTintList；所以这里用 ic_alarm_on 描边矢量按目标色现场画成位图，
 * 跟 [CircleMark] 一样缓存，避免每次刷新都重新栅格化。
 *
 * 颜色不在这里判定：调用方先用 ReminderTone.of(...) 得到蓝/红/灰，再把颜色传进来 ——
 * 桌面卡片与应用内详情页的铃铛必须同源，否则同一件事在两处显示成两种颜色。
 */
object AlarmMark {

    /** key = 边长|颜色|densityDpi；同一次刷新里很多行共用同一张图。 */
    private val cache = HashMap<String, Bitmap>()

    /**
     * 铃铛边长（px）：跟着卡片字号走，取「字号 - 2」但不少于 10dp，与大号字卡片的比例一致。
     *
     * 用 sp 数值乘 density 而不是直接 dp：卡片字号本身就是用户可调的，「字号越大图标越大」才不脱节。
     */
    fun sizePx(fontSizeSp: Float, density: Float): Int {
        val sizeDp = (fontSizeSp - CardStyle.ALARM_ICON_DELTA).coerceAtLeast(CardStyle.ALARM_ICON_MIN_DP.toFloat())
        return (sizeDp * density + 0.5f).toInt().coerceAtLeast(8)
    }

    /** 画一张指定边长、指定颜色的铃铛；相同参数命中缓存。densityDpi 一并入 key，跨密度切换不会拿错图。 */
    fun bitmap(context: Context, sizePx: Int, color: Int, densityDpi: Int): Bitmap {
        val key = sizePx.toString() + "|" + color + "|" + densityDpi
        cache[key]?.let { return it }
        // 缓存上限按「几种颜色 × 一两种字号」估算，超了整体丢弃重来，避免悄悄吃掉内存。
        if (cache.size > 16) cache.clear()
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        bitmap.density = densityDpi
        val drawable: Drawable = context.getDrawable(R.drawable.ic_alarm_on) ?: return bitmap
        val tinted = drawable.mutate()
        tinted.setTint(color)
        tinted.setBounds(0, 0, sizePx, sizePx)
        tinted.draw(Canvas(bitmap))
        cache[key] = bitmap
        return bitmap
    }
}
