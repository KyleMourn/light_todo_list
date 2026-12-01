package com.lighttodo.app

import android.animation.Animator
import android.animation.ObjectAnimator
import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.lighttodo.app.ui.applyIosAnimation
import com.lighttodo.app.ui.IosSlider
import com.lighttodo.app.ui.Nav
import com.lighttodo.app.ui.IosMotion
import com.lighttodo.app.ui.IosSwitch
import com.lighttodo.app.ui.Insets
import com.lighttodo.app.ui.SettingsIconView
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.data.sortForDisplay
import com.lighttodo.app.reminder.ReminderSchedule
import com.lighttodo.app.util.AppLog
import android.os.Build
import com.lighttodo.app.widget.CardStyle
import com.lighttodo.app.widget.DualWidgetReceiver
import com.lighttodo.app.widget.TodoWidgetReceiver
import com.lighttodo.app.widget.WidgetConfig
import com.lighttodo.app.widget.WidgetConfigStore
import com.lighttodo.app.widget.WidgetColors
import com.lighttodo.app.widget.WidgetPalette
import com.lighttodo.app.widget.WidgetUpdater

/**
 * 小组件外观设置，完全按 iOS「设置」App 的交互与视觉重写：
 *
 * - 页面 = 导航栏 + 若干分组；分组 = 小节标题 + 一张圆角卡；卡片里一行一项。
 * - 行内只放「名称 + 当前值 + ›」，点进去才是二级页（滑杆 / 色彩列表 / 单选），
 *   不再把 SeekBar 和色板直接铺在根页面上。
 * - 开关 / 滑杆 / 行首彩色图标 / 对勾全部自绘（IosSwitch、IosSlider、SettingsIconView），
 *   不受厂商系统控件外观影响。
 * - 页内用 pageHistory 维护返回栈：二级页的「‹」是回上一页，而不是关掉整个 Activity。
 *
 * 改动即时生效：任何一处修改都 debounce 260ms 落盘并刷新桌面卡片。
 */
class WidgetSettingsActivity : Activity() {

    private var widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var config: WidgetConfig

    /** 预览卡片宿主（仅外观页有值）。 */
    private var previewCard: LinearLayout? = null

    /**
     * 预览外框尺寸缓存：一次设置会话里只取一份。
     *
     * 之所以要缓存：桌面写回卡片高度后，AppWidgetManager 报的 options 会跟着变，
     * 如果每次 refreshPreview 都重问一遍，就会出现「这一帧按 A 尺寸排版、下一帧按 B 尺寸排版」，
     * 可用高度与行数随之改变，肉眼看到的就是切开关时卡片高度跳一下。
     * 只缓存真正来自 options 的值（provider 回退值不锁），离开页面时清空。
     */
    private var previewCellDpCache: Pair<Int, Int>? = null

    /** 行右侧「当前值」文本，key 用于返回页面后就地刷新。 */
    private val valueRows = LinkedHashMap<String, Pair<TextView, () -> String>>()
    /** 行右侧颜色圆点，返回页面后按最新配置重画。 */
    private val swatchViews = ArrayList<Pair<View, () -> Int>>()

    /** 页内返回栈：栈底是外观页。 */
    private var pageBuilder: () -> Unit = {}
    private val pageHistory = ArrayDeque<() -> Unit>()

    /** 当前页面正在跑的入场动画：换页时先取消，避免动画继续改已经不在屏幕上的旧页面。 */
    private val pageAnimators = mutableListOf<Animator>()

    private val applyHandler = Handler(Looper.getMainLooper())
    private val applyLater = Runnable { autoApply() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            pageBuilder = { showInstanceList() }
            showInstanceList()
        } else {
            config = WidgetConfigStore.load(this, widgetId)
            pageBuilder = { showEditor() }
            showEditor()
        }
    }

    override fun onResume() {
        super.onResume()
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        if (!this::config.isInitialized) return
        // 二级页改完配置返回时，这里把外观页上的「当前值」重新读一遍
        config = WidgetConfigStore.load(this, widgetId)
        refreshValues()
        refreshPreview()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        goBack()
    }

    // ---------- 页内导航 ----------

    /** 进入二级页，把当前页面压栈。 */
    private fun navigate(builder: () -> Unit) {
        pageHistory.addLast(pageBuilder)
        pageBuilder = builder
        builder()
    }

    /** 返回上一页；已在栈底则关闭 Activity。 */
    private fun goBack() {
        autoApply()
        if (pageHistory.isEmpty()) {
            finish()
        } else {
            pageBuilder = pageHistory.removeLast()
            pageBuilder()
        }
    }

    // ---------- 实例列表 ----------

    private fun showInstanceList() {
        val root = pageRoot()
        root.addView(navBar(getString(R.string.settings_instances_title), null))
        root.addView(hint(getString(R.string.settings_instances_hint)))

        // 经典与双栏是两个 Provider，两边的实例都要列出来，
        // 否则从桌面双栏卡片进来的设置页会看不到自己的那张卡（L7）。
        val manager = AppWidgetManager.getInstance(this)
        val classic = manager.getAppWidgetIds(ComponentName(this, TodoWidgetReceiver::class.java))
        val dual = manager.getAppWidgetIds(ComponentName(this, DualWidgetReceiver::class.java))
        val ids = (classic.toList() + dual.toList()).distinct().sorted()
        if (ids.isEmpty()) {
            root.addView(hint(getString(R.string.home_empty)))
        } else {
            val host = group(root)
            ids.forEachIndexed { index, id ->
                // 只在行与行之间画线：此前每行前都画，首行上方于是多出一条悬在卡片顶部的线，
                // 末行下方也不该有（spec §2：卡内最后一行下方不画线）。写法与颜色列表、排序页一致。
                if (index > 0) divider(host, dimen(R.dimen.card_padding_h))
                host.addView(instanceRow(id))
            }
        }
        setPage(root)
    }

    /** 「小组件 #id」两行式行：标题 + 摘要 + ›。 */
    private fun instanceRow(id: Int): View {
        val cfg = WidgetConfigStore.load(this, id)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // 上下 11dp（spec §4「行上下 padding 11dp」）。没有 11dp 的 spacing token，
            // 用本类 dpf(Float) 就地换算，与 baseRow 完全同口径。
            // 这行没有 minimumHeight 兜底（是「标题 + 摘要」两行文本），高度就是内容 + 内边距之和，
            // 所以 10dp → 11dp 会实打实让每行高 2dp。
            setPadding(dimen(R.dimen.card_padding_h), dpf(11f), dimen(R.dimen.card_padding_h), dpf(11f))
            background = getDrawable(R.drawable.bg_row_ripple)
            isClickable = true
        }
        val lines = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lines.addView(labelPx(getString(R.string.settings_instance_name, id), sp(R.dimen.text_body), R.color.text_primary))
        val titleState = if (cfg.showTitle) getString(R.string.settings_title_shown) else getString(R.string.settings_title_hidden)
        lines.addView(
            labelPx(getString(R.string.settings_instance_summary, cfg.fontSizeSp, cfg.rowSpacingDp, titleState), sp(R.dimen.text_footnote), R.color.text_secondary)
        )
        row.addView(lines, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(chevron())
        row.setOnClickListener { openEditor(id) }
        return row
    }

    private fun openEditor(id: Int) {
        // 二级页与页内切换共用同一套 push（主题 Anim.Push），避免这里裸 startActivity
        // 退回系统默认动画、与列表页点卡片的观感对不上。
        Nav.push(
            this,
            Intent(this, WidgetSettingsActivity::class.java).putExtra(EXTRA_WIDGET_ID, id)
        )
    }

    // ---------- 外观页 ----------

    private fun showEditor() {
        valueRows.clear()
        swatchViews.clear()
        previewCard = null
        // 每次进入外观页都重新取一次单元格尺寸：缓存的目的是「本页内不再变」，不是跨页复用。
        previewCellDpCache = null

        val root = pageRoot()
        root.addView(navBar(getString(R.string.action_widget_settings)) { goBack() })
        root.addView(hint(getString(R.string.settings_subtitle, displayName())))

        // ===== 预览 =====
        root.addView(sectionTitle(getString(R.string.section_preview)))
        // 预览外框 = 这张卡片在桌面上的排版尺寸（见 previewCardSizePx）。桌面按同一尺寸排
        // RemoteViews，预览用同一尺寸，行数、换行位置、内边距才会和桌面上那张卡一致。
        // 卡片本体铺满整个外框，自己不再决定高度（原来 WRAP_CONTENT 会被内容撑成任意高）。
        val (previewW, previewH) = previewCardSizePx()
        val previewFrame = FrameLayout(this)
        previewFrame.addView(buildPreviewCard(), FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        // 宽度用单元格宽度，高度交给内容：桌面上的卡片也是「按单元格宽排版、高度收到内容底部」
        // （实测卡片 510px 高，而单元格 672px，多出来的部分不在卡片底板里）。预览若撑满 672px，
        // 卡片底部就会多出一块桌面没有的空白。
        root.addView(previewFrame, LinearLayout.LayoutParams(previewW, previewH).apply {
            bottomMargin = dimen(R.dimen.space_8)
        })

        // ===== 文字 =====
        root.addView(sectionTitle(getString(R.string.section_text)))
        val textCard = group(root)
        valueRow(
            textCard, R.color.icon_blue, SettingsIconView.TEXT_SIZE, R.string.row_font_size, "font",
            { getString(R.string.value_sp, config.fontSizeSp) }
        ) {
            commitNow()
            navigate {
                showNumberEditor(
                    R.string.row_font_size, config.fontSizeSp,
                    WidgetConfig.MIN_FONT_SP, WidgetConfig.MAX_FONT_SP, 1,
                    getString(R.string.value_sp, WidgetConfig.MIN_FONT_SP),
                    getString(R.string.value_sp, WidgetConfig.MAX_FONT_SP),
                    { getString(R.string.value_sp, it) },
                    { config.copy(fontSizeSp = it) }
                )
            }
        }
        divider(textCard)
        valueRow(
            textCard, R.color.icon_orange, SettingsIconView.SPACING, R.string.row_row_spacing, "spacing",
            { getString(R.string.value_dp, config.rowSpacingDp) }
        ) {
            commitNow()
            navigate {
                showNumberEditor(
                    R.string.row_row_spacing, config.rowSpacingDp,
                    WidgetConfig.MIN_ROW_SPACING, WidgetConfig.MAX_ROW_SPACING, 1,
                    getString(R.string.value_dp, WidgetConfig.MIN_ROW_SPACING),
                    getString(R.string.value_dp, WidgetConfig.MAX_ROW_SPACING),
                    { getString(R.string.value_dp, it) },
                    { config.copy(rowSpacingDp = it) }
                )
            }
        }
        divider(textCard)
        switchRow(textCard, R.color.icon_purple, SettingsIconView.BOLD, R.string.row_bold, config.bold) {
            applyConfig(config.copy(bold = it))
        }
        divider(textCard)
        switchRow(textCard, R.color.icon_teal, SettingsIconView.TITLE, R.string.row_show_title, config.showTitle) {
            applyConfig(config.copy(showTitle = it))
        }

        // ===== 内容 =====
        root.addView(sectionTitle(getString(R.string.section_content)))
        val contentCard = group(root)
        switchRow(contentCard, R.color.icon_green, SettingsIconView.SHOW_DONE, R.string.row_show_done, config.showDone) {
            applyConfig(config.copy(showDone = it))
        }
        divider(contentCard)
        switchRow(contentCard, R.color.icon_blue, SettingsIconView.SINK_DONE, R.string.row_sink_done, config.sinkDone) {
            applyConfig(config.copy(sinkDone = it))
        }
        divider(contentCard)
        valueRow(
            contentCard, R.color.icon_orange, SettingsIconView.SORT, R.string.row_sort, "sort",
            {
                if (config.sortMode == WidgetConfig.SORT_OLDEST_FIRST) getString(R.string.sort_oldest)
                else getString(R.string.sort_newest)
            }
        ) { navigate { showSortPage() } }

        // ===== 颜色 =====
        root.addView(sectionTitle(getString(R.string.section_color)))
        val colorCard = group(root)
        switchRow(colorCard, R.color.icon_blue, SettingsIconView.TEXT_COLOR, R.string.row_follow_system, config.useSystemColors) {
            // 打开「跟随系统」后用户自定义的三个色值仍然留着，关掉开关就能原样回来。
            applyConfig(config.copy(useSystemColors = it))
        }
        divider(colorCard)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            switchRow(
                colorCard, R.color.icon_teal, SettingsIconView.BACKGROUND,
                R.string.row_wallpaper_color, config.useWallpaperColor
            ) { applyConfig(config.copy(useWallpaperColor = it)) }
        } else {
            // 壁纸取色依赖 WallpaperManager.getWallpaperColors（API 31+）。
            // 低版本不给假开关：显示一行说明，点了也没反应比开着却没效果更不容易误导。
            valueRow(
                colorCard, R.color.icon_teal, SettingsIconView.BACKGROUND,
                R.string.row_wallpaper_color, "wallpaper",
                { getString(R.string.row_wallpaper_color_hint) },
                {}
            )
        }
        divider(colorCard)
        colorRow(colorCard, R.color.icon_blue, SettingsIconView.TEXT_COLOR, R.string.row_text_color, { previewColors.text }, false,
            { config.copy(textColor = it, useSystemColors = false) })
        divider(colorCard)
        colorRow(colorCard, R.color.icon_green, SettingsIconView.DONE_COLOR, R.string.row_done_color, { previewColors.done }, true,
            { config.copy(doneTextColor = it, useSystemColors = false) })
        divider(colorCard)
        colorRow(colorCard, R.color.icon_purple, SettingsIconView.BACKGROUND, R.string.row_card_color, { previewColors.background }, true,
            { config.copy(backgroundColor = it, useSystemColors = false) })
        divider(colorCard)
        valueRow(
            colorCard, R.color.icon_teal, SettingsIconView.OPACITY, R.string.row_opacity, "opacity",
            { getString(R.string.value_percent, transparencyPercent(config.backgroundColor)) }
        ) {
            commitNow()
            navigate {
                showNumberEditor(
                    R.string.row_opacity, transparencyPercent(config.backgroundColor), 0, 100, 5,
                    getString(R.string.value_percent, 0),
                    getString(R.string.value_percent, 100),
                    { getString(R.string.value_percent, it) },
                    { config.copy(backgroundColor = withOpacity(config.backgroundColor, 100 - it)) }
                )
            }
        }

        // ===== 动画 =====
        root.addView(sectionTitle(getString(R.string.section_anim)))
        val animCard = group(root)
        valueRow(
            animCard, R.color.icon_red, SettingsIconView.TIMER, R.string.row_anim, "anim",
            { animText(config.animMs) }
        ) {
            commitNow()
            navigate {
                showNumberEditor(
                    R.string.row_anim, config.animMs,
                    WidgetConfig.MIN_ANIM_MS, WidgetConfig.MAX_ANIM_MS, 10,
                    animText(WidgetConfig.MIN_ANIM_MS),
                    animText(WidgetConfig.MAX_ANIM_MS),
                    { animText(it) },
                    { config.copy(animMs = it) }
                )
            }
        }

        // ===== 恢复默认 =====
        // iOS 的空分组表头也占一行；用空串而不是 " "，12sp 下不会再多出半个空格的行高
        root.addView(sectionTitle(""))
        val resetCard = group(root)
        resetCard.addView(actionRow(getString(R.string.row_reset)) {
            config = WidgetConfig()
            autoApply()
            Toast.makeText(this, getString(R.string.reset_done), Toast.LENGTH_SHORT).show()
            showEditor()
        })

        setPage(root)
        refreshValues()
        refreshPreview()
    }

    // ---------- 二级页：数值滑杆 ----------

    /**
     * iOS 式数值页：上方一个大号当前值，中间一根细滑杆，底部左右是量程端点。
     * [update] 负责把新值写回配置，[format] 负责显示文案。
     */
    private fun showNumberEditor(
        titleRes: Int,
        current: Int,
        min: Int,
        max: Int,
        step: Int,
        startLabel: String,
        endLabel: String,
        format: (Int) -> String,
        update: (Int) -> WidgetConfig
    ) {
        val root = pageRoot()
        root.addView(navBar(getString(titleRes)) { goBack() })

        val valueView = TextView(this).apply {
            text = format(current)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(R.dimen.text_title1))
            setTextColor(getColor(R.color.text_primary))
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
        }
        val slider = IosSlider(this).apply {
            this.minValue = min
            this.maxValue = max
            this.step = step
            setValue(current)
            onChange = { value ->
                valueView.text = format(value)
                slideConfig = update(value)
            }
            onCommit = { autoApply() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBackground()
            setPadding(dimen(R.dimen.card_padding_h), dimen(R.dimen.space_16), dimen(R.dimen.card_padding_h), dimen(R.dimen.space_16))
        }
        card.addView(valueView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        card.addView(slider, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dimen(R.dimen.space_12) })

        val ends = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ends.addView(labelPx(startLabel, sp(R.dimen.text_footnote), R.color.text_secondary), LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ))
        ends.addView(labelPx(endLabel, sp(R.dimen.text_footnote), R.color.text_secondary))
        card.addView(ends, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dimen(R.dimen.space_4) })

        root.addView(card, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        setPage(root)
    }

    /** 滑杆页面里正在编辑的配置副本；松手时才真正落盘。 */
    private var slideConfig: WidgetConfig? = null

    // ---------- 二级页：颜色列表 ----------

    private fun showColorList(titleRes: Int, current: Int, allowTransparent: Boolean, update: (Int) -> WidgetConfig) {
        val root = pageRoot()
        root.addView(navBar(getString(titleRes)) { goBack() })
        val host = group(root)
        var first = true
        PALETTE.forEach { entry ->
            val argb = entry.first
            if (!allowTransparent && Color.alpha(argb) == 0) return@forEach
            if (!first) divider(host)
            first = false
            host.addView(
                colorChoiceRow(argb, getString(entry.second), argb == current) { applyColor(update(argb)) }
            )
        }
        divider(host)
        host.addView(
            colorChoiceRow(current, getString(R.string.color_custom), false, hex(current)) {
                showCustomColorDialog(current) { picked -> applyColor(update(picked)) }
            }
        )
        setPage(root)
    }

    private fun colorChoiceRow(argb: Int, title: String, selected: Boolean, trailing: String? = null, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // 上下 11dp（spec §4），与 baseRow 同口径。同样没有 minimumHeight：
            // 这行的高度由 24dp 色点（最高的子元素）加内边距决定，所以 10dp → 11dp 会让每行高 2dp，
            // 整张调色板（PALETTE 逐项一行）跟着高一点，这是预期的收紧。
            setPadding(dimen(R.dimen.card_padding_h), dpf(11f), dimen(R.dimen.card_padding_h), dpf(11f))
            background = getDrawable(if (selected) R.drawable.bg_row_selected else R.drawable.bg_check_row)
            isClickable = true
        }
        row.addView(dot(argb), LinearLayout.LayoutParams(dp(24), dp(24)).apply {
            rightMargin = dimen(R.dimen.space_12)
        })
        val labelView = labelPx(title, sp(R.dimen.text_body), R.color.text_primary)
        if (selected) labelView.setTextColor(getColor(R.color.brand))
        row.addView(labelView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) {
            row.addView(labelPx(trailing, sp(R.dimen.text_body), R.color.text_secondary))
        } else if (selected) {
            row.addView(labelPx("✓", sp(R.dimen.text_body), R.color.brand))
        }
        row.setOnClickListener { onClick() }
        return row
    }

    private fun applyColor(updated: WidgetConfig) {
        config = updated
        autoApply()
        goBack()
    }

    // ---------- 二级页：排序单选 ----------

    private fun showSortPage() {
        val root = pageRoot()
        root.addView(navBar(getString(R.string.row_sort)) { goBack() })
        val host = group(root)
        host.addView(
            checkRow(getString(R.string.sort_newest), config.sortMode == WidgetConfig.SORT_NEWEST_FIRST) {
                config = config.copy(sortMode = WidgetConfig.SORT_NEWEST_FIRST)
                autoApply()
                goBack()
            }
        )
        divider(host, dimen(R.dimen.card_padding_h))
        host.addView(
            checkRow(getString(R.string.sort_oldest), config.sortMode == WidgetConfig.SORT_OLDEST_FIRST) {
                config = config.copy(sortMode = WidgetConfig.SORT_OLDEST_FIRST)
                autoApply()
                goBack()
            }
        )
        setPage(root)
    }

    /** 单选行：选中时整行淡蓝底 + 蓝字 + 对勾。 */
    private fun checkRow(title: String, selected: Boolean, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dimen(R.dimen.list_row_min_height)
            // 上下 11dp（spec §4），与 baseRow 同口径。这行有 minimumHeight 56dp 兜底：
            // 单行文本 + 22dp 内边距远不到 56dp，所以视觉行高不变，改的只是内容更高时（放大字号）
            // 那部分内边距。
            setPadding(dimen(R.dimen.card_padding_h), dpf(11f), dimen(R.dimen.card_padding_h), dpf(11f))
            background = getDrawable(if (selected) R.drawable.bg_row_selected else R.drawable.bg_check_row)
            isClickable = true
        }
        val tv = labelPx(title, sp(R.dimen.text_body), R.color.text_primary)
        if (selected) tv.setTextColor(getColor(R.color.brand))
        row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (selected) row.addView(labelPx("✓", sp(R.dimen.text_body), R.color.brand))
        row.setOnClickListener { onClick() }
        return row
    }

    // ---------- 自定义颜色弹窗 ----------

    private fun showCustomColorDialog(initial: Int, onPicked: (Int) -> Unit) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(R.drawable.bg_dialog)
            setPadding(dimen(R.dimen.card_padding_h), dimen(R.dimen.space_16), dimen(R.dimen.card_padding_h), dimen(R.dimen.space_8))
        }
        content.addView(labelPx(getString(R.string.color_custom), sp(R.dimen.text_headline), R.color.text_primary).apply {
            setTypeface(typeface, Typeface.BOLD)
        })
        content.addView(labelPx(getString(R.string.color_custom_hint), sp(R.dimen.text_footnote), R.color.text_secondary).apply {
            setPadding(0, dimen(R.dimen.space_4), 0, dimen(R.dimen.space_12))
        })
        val input = EditText(this).apply {
            setText(hex(initial))
            setSelection(text.length)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(R.dimen.text_body))
            setTextColor(getColor(R.color.text_primary))
            background = getDrawable(R.drawable.bg_input)
            setPadding(dimen(R.dimen.space_12), dimen(R.dimen.space_8), dimen(R.dimen.space_12), dimen(R.dimen.space_8))
            isSingleLine = true
        }
        content.addView(input, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dimen(R.dimen.space_8), 0, 0)
        }
        val cancel = labelPx(getString(R.string.action_cancel), sp(R.dimen.text_body), R.color.brand).apply {
            gravity = Gravity.CENTER
            background = getDrawable(R.drawable.bg_control_plain)
            minimumWidth = dimen(R.dimen.bar_height)
            minimumHeight = dimen(R.dimen.bar_height)
            isClickable = true
        }
        val confirm = labelPx(getString(R.string.dialog_ok), sp(R.dimen.text_body), R.color.brand).apply {
            gravity = Gravity.CENTER
            background = getDrawable(R.drawable.bg_control_plain)
            minimumWidth = dimen(R.dimen.bar_height)
            minimumHeight = dimen(R.dimen.bar_height)
            setTypeface(typeface, Typeface.BOLD)
            isClickable = true
        }
        buttons.addView(cancel)
        buttons.addView(confirm)
        content.addView(buttons)

        val dialog = AlertDialog.Builder(this).setView(content).create()
        // 自定义颜色弹层同样套 iOS 的缩放淡入动画
        dialog.applyIosAnimation()
        dialog.show()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(dimen(R.dimen.dialog_min_width), ViewGroup.LayoutParams.WRAP_CONTENT)
        cancel.setOnClickListener { dialog.dismiss() }
        confirm.setOnClickListener {
            val picked = parseHex(input.text.toString())
            if (picked == null) {
                Toast.makeText(this, getString(R.string.color_custom_hint), Toast.LENGTH_SHORT).show()
            } else {
                dialog.dismiss()
                onPicked(picked)
            }
        }
    }

    // ---------- 行构件 ----------

    /**
     * 分组卡片的底：圆角 10dp、单色填充、不描边也不加阴影（spec §1「不加阴影」、§4「圆角 10dp」）。
     * 三个用卡的地方（分组卡片 / 数值页卡片 / 颜色列表）共用，免得有的页 10dp、有的页还是 16dp。
     */
    private fun cardBackground(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        // radius_sm 恰好是 10dp，引用令牌，不在代码里写裸数字
        cornerRadius = dimen(R.dimen.radius_sm).toFloat()
        setColor(cardFillColor())
    }

    /**
     * 卡片填充色从 bg_card.xml 读（浅色 #FFFFFF / 深色 #1C1C1E 两套令牌），
     * 不在代码里写死白色 —— 否则深色模式下圆角卡片会变成一块白板。
     * getDrawable 每次都返回新实例，读它的颜色不会影响原来那份 drawable。
     */
    private fun cardFillColor(): Int =
        (getDrawable(R.drawable.bg_card) as? GradientDrawable)?.color?.defaultColor
            ?: getColor(R.color.card_bg)

    /**
     * 分组卡片：iOS inset grouped —— 圆角 10dp、左右各 16dp 外边距、不加阴影（spec §1/§4）。
     *
     * 卡片底不再用 bg_card.xml：那份是 16dp 圆角、靠页面底色分隔、贴边铺满，是「大圆角贴边卡片」
     * 而不是 inset grouped。左右 16dp 外边距由 pageRoot 统一给（页面左右留白 = 16dp，
     * 卡片 MATCH_PARENT 正好落在 16dp 处），卡内再各 16dp 内边距，行文字因此落在 32dp，
     * 与小节标题的左边缘对齐。
     * 卡片内最后一行下方不画线：分隔线一律插在行与行之间（见 divider）。
     */
    private fun group(parent: LinearLayout): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBackground()
            clipToOutline = true
        }
        parent.addView(card, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return card
    }

    /**
     * 列表行基类：左右 card_padding_h，上下 11dp（spec §4「行上下 padding 11dp」）。
     *
     * 为什么就地写字面量而不是加 token：项目里没有 11dp 的 spacing token，
     * 而 spec §6 硬约束禁止动 dimens.xml，所以用本类已有的 dpf(Float) 换算。
     * 为什么单行行高看起来不会变：minimumHeight 56dp 仍然管着高度
     * （11+11=22dp 内边距 + 单行文本远不到 34dp），只有内容更高的行才会真正吃到这 3dp。
     */
    private fun baseRow(parent: LinearLayout): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dimen(R.dimen.list_row_min_height)
            setPadding(dimen(R.dimen.card_padding_h), dpf(11f), dimen(R.dimen.card_padding_h), dpf(11f))
        }
        parent.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return row
    }

    /** 「名称 + 当前值 + ›」行：点进去是二级页。 */
    private fun valueRow(
        parent: LinearLayout,
        colorRes: Int,
        kind: Int,
        titleRes: Int,
        key: String,
        provider: () -> String,
        onClick: () -> Unit
    ) {
        val row = baseRow(parent)
        rowIcon(row, colorRes, kind)
        rowTitle(row, getString(titleRes))
        val value = labelPx(provider(), sp(R.dimen.text_body), R.color.text_secondary)
        row.addView(value, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = dimen(R.dimen.space_8) })
        row.addView(chevron())
        valueRows[key] = value to provider
        row.background = getDrawable(R.drawable.bg_row_ripple)
        row.isClickable = true
        row.setOnClickListener { onClick() }
    }

    /** 「名称 + 开关」行：整行只有开关可点（和 iOS 一致）。 */
    private fun switchRow(
        parent: LinearLayout,
        colorRes: Int,
        kind: Int,
        titleRes: Int,
        initial: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val row = baseRow(parent)
        rowIcon(row, colorRes, kind)
        rowTitle(row, getString(titleRes))
        val sw = IosSwitch(this).apply {
            setChecked(initial)
            onCheckedChange = onChange
        }
        row.addView(sw, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = dimen(R.dimen.space_12) })
    }

    /** 「名称 + 色点 + ›」行：点进去是色彩列表。 */
    private fun colorRow(
        parent: LinearLayout,
        colorRes: Int,
        kind: Int,
        titleRes: Int,
        argbProvider: () -> Int,
        allowTransparent: Boolean,
        update: (Int) -> WidgetConfig
    ) {
        val row = baseRow(parent)
        rowIcon(row, colorRes, kind)
        rowTitle(row, getString(titleRes))
        val swatch = dot(argbProvider())
        row.addView(swatch, LinearLayout.LayoutParams(dp(24), dp(24)).apply {
            leftMargin = dimen(R.dimen.space_8)
        })
        row.addView(chevron())
        swatchViews.add(swatch to argbProvider)
        row.background = getDrawable(R.drawable.bg_row_ripple)
        row.isClickable = true
        row.setOnClickListener {
            navigate { showColorList(titleRes, argbProvider(), allowTransparent, update) }
        }
    }

    /** 红色居中操作行（恢复默认）。 */
    private fun actionRow(title: String, onClick: () -> Unit): View {
        val row = TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(R.dimen.text_body))
            setTextColor(getColor(R.color.text_danger))
            gravity = Gravity.CENTER
            minimumHeight = dimen(R.dimen.list_row_min_height)
            background = getDrawable(R.drawable.bg_row_ripple)
            isClickable = true
            setOnClickListener { onClick() }
        }
        return row
    }

    private fun rowIcon(row: LinearLayout, colorRes: Int, kind: Int) {
        val icon = SettingsIconView(this).apply {
            this.kind = kind
            tint = getColor(colorRes)
        }
        row.addView(icon, LinearLayout.LayoutParams(
            dimen(R.dimen.icon_size), dimen(R.dimen.icon_size)
        ).apply { rightMargin = dimen(R.dimen.space_12) })
    }

    private fun rowTitle(row: LinearLayout, text: String): TextView {
        val tv = labelPx(text, sp(R.dimen.text_body), R.color.text_primary)
        row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return tv
    }

    private fun chevron(): TextView = labelPx("›", sp(R.dimen.text_body), R.color.text_tertiary).apply {
        setPadding(dimen(R.dimen.space_6), 0, 0, 0)
    }

    /**
     * 行分隔线（hairline）：厚度 1px，不再是 1dp —— 3x 屏上 1dp = 3px，
     * 比 iOS 的 1/3pt 粗三倍，是「不像 iOS」的主要来源（spec §2）。
     * 左缩进与卡内文字对齐：默认按「行首有 24dp 图标 + 12dp 间距」算（卡内 16 + 24 + 12 = 52dp）；
     * 行首没有图标的列表（实例列表、排序单选）显式传 card_padding_h(16dp)，颜色列表的色点
     * 与图标同宽，走默认值即可。
     * 约定：只在「行与行之间」调用 —— 卡片内最后一行下方不画线，分组之间也不画线（spec §2）。
     */
    private fun divider(parent: LinearLayout, inset: Int = -1) {
        val line = View(this).apply { setBackgroundColor(getColor(R.color.divider)) }
        val start = if (inset >= 0) inset else dimen(R.dimen.card_padding_h) + dimen(R.dimen.icon_size) + dimen(R.dimen.space_12)
        parent.addView(line, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 1
        ).apply { marginStart = start })
    }

    /**
     * 小节标题（group header）：12sp + 字距 0.06 + 中等字重 + text_secondary（spec §1）。
     *
     * iOS 的 grouped 表头是 13pt 全大写 + 字距；中文没有大小写，用 12sp + 字距表达同一层级。
     * 原来用 13sp、无字距、无字重差异，比卡内 17sp 正文弱得没有层级，看起来像说明文字。
     * 左边缘 32dp = 页面 16dp + 卡内 16dp，正好落在卡片内文字的左边缘上（spec §1）。
     */
    private fun sectionTitle(text: String): TextView = labelPx(text, sp(R.dimen.text_caption), R.color.text_secondary).apply {
        letterSpacing = 0.06f
        // 中等字重用字体族表达：sans-serif-medium 在 API 26+ 一定存在，比 BOLD 轻、比 NORMAL 重，
        // 正是 iOS 表头那一档（spec §1 也提醒了「500 不可得时别用 BOLD」，BOLD 会过重）。
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        // 左 16dp：页面左右留白已是 16dp（卡片外边距），标题再加 16dp 才落在 32dp，
        // 与卡片内文字的左边缘（16 + 16）严格对齐（spec §1）。
        // 上 28dp：与首页分组标题（activity_main.xml 里 section 的 marginTop=space_28）取同一个值，
        // 全 App 只保留一套「上一组卡片 → 下一组标题」的间距。此前这里用 space_32，比首页多 4dp，
        // 两个页面来回切时标题落点会差 4dp。下 8dp 贴近卡片，与首页 marginBottom=space_8 同源。
        setPadding(
            dimen(R.dimen.card_padding_h), dimen(R.dimen.space_28),
            dimen(R.dimen.card_padding_h), dimen(R.dimen.space_8)
        )
    }

    /** 页面顶部的说明文案。 */
    private fun hint(text: String): TextView = labelPx(text, sp(R.dimen.text_footnote), R.color.text_secondary).apply {
        setPadding(0, dimen(R.dimen.space_4), 0, dimen(R.dimen.space_12))
    }

    /** iOS 导航栏：左「‹」+ 居中中等字重标题（text_title2 22sp，spec §3）。 */
    private fun navBar(title: String, onBack: (() -> Unit)?): FrameLayout {
        val bar = FrameLayout(this)
        bar.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dimen(R.dimen.bar_height)
        )
        if (onBack != null) {
            val back = labelPx(getString(R.string.action_back), sp(R.dimen.text_title2), R.color.brand).apply {
                background = getDrawable(R.drawable.bg_control_plain)
                contentDescription = getString(R.string.action_back)
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { onBack() }
            }
            bar.addView(back, FrameLayout.LayoutParams(
                dimen(R.dimen.bar_height), dimen(R.dimen.bar_height)
            ))
        }
        val titleView = labelPx(title, sp(R.dimen.text_title2), R.color.text_primary).apply {
            gravity = Gravity.CENTER
            // 中等字重用字体族表达，不用 Typeface.BOLD：BOLD 在中文下笔画会糊成一块，
            // 且比 iOS 导航标题重一档（spec §1 同款提醒）。sans-serif-medium 与下方 sectionTitle
            // 同档，全 App 只保留一种「中等字重」写法。
            setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        bar.addView(titleView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        return bar
    }

    /**
     * 页面根容器：底色 + iOS 左右留白 + 底部安全余量。
     *
     * 左右留白用 16dp（= card_padding_h）而不是 page_padding_h(20dp)：spec §1 要求分组卡片
     * 「左右各 16dp 外边距」，卡片是 MATCH_PARENT，页面留白就是卡片外边距；这样卡内文字落在
     * 16 + 16 = 32dp，与小节标题的左边缘严格对齐（spec §1「即 16dp + 16dp = 32dp 起」）。
     */
    private fun pageRoot(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(getColor(R.color.bg_page))
        setPadding(
            dimen(R.dimen.card_padding_h), dimen(R.dimen.space_8),
            dimen(R.dimen.card_padding_h), dimen(R.dimen.page_padding_bottom)
        )
    }

    private fun setPage(root: LinearLayout) {
        pageAnimators.forEach { it.cancel() }
        pageAnimators.clear()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(root, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        setContentView(scroll)
        Insets.applyVertical(root)
        // 页内导航的转场：新页从下方 6dp 淡入，180ms 收尾。
        // 二级页的「‹」返回时同样是这一套，所以进出观感一致（替代原来的硬切）。
        root.alpha = 0f
        root.translationY = dimen(R.dimen.space_6).toFloat()
        listOf(
            ObjectAnimator.ofFloat(root, View.ALPHA, 0f, 1f),
            ObjectAnimator.ofFloat(root, View.TRANSLATION_Y, root.translationY, 0f)
        ).forEach { anim ->
            anim.duration = PAGE_ANIM_MS
            anim.interpolator = PAGE_EASE
            anim.start()
            pageAnimators += anim
        }
    }

    // ---------- 预览 ----------

    /**
     * 预览底板：只负责圆角与底色，内边距全部由各栏自己带。
     * 真实卡片的标题行 / 列表行内边距都写在 WidgetRenderer 里，底板本身没有任何 padding，
     * 这里保持一致，预览的版式才会和桌面那张卡片严丝合缝。
     *
     * 这里刻意不设 height：高度由外框（showEditor 里的 previewFrame）决定，
     * 而卡片内部的高度由每条行的实测高决定（见 previewColumn 结尾）。两处都不靠「后来才补」，
     * 所以首帧就把 header 与行块画在最终位置。
     */
    private fun buildPreviewCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.TOP
        setPadding(0, 0, 0, 0)
        previewCard = this
    }

    /**
     * 预览取色：与桌面渲染共用 WidgetPalette，避免「预览深色、桌面浅色」。
     *
     * 做成属性而不是每处各调一次：refreshPreview 会重建整棵树，逐处 resolve 会反复读壁纸色，
     * 壁纸在此期间变化就可能出现同一张预览里两种底色。
     */
    private val previewColors: WidgetColors
        get() = WidgetPalette.resolve(this, config)

    /** 按当前配置重画预览：底色、标题、字号、行距、粗细、颜色、中缝全部按真实卡片来。 */
    private fun refreshPreview() {
        val host = previewCard ?: return
        // 重建的是「内容」而不是「尺寸」：外框尺寸已被 previewCardSizePx 固定（见那里的缓存），
        // 每一帧都按当前配置把标题与行完整画出来，所以首帧 header/行块就在最终位置，
        // 不存在「先没有、后补上」。切开关只改内容，卡片高度不会在两帧之间来回改。
        host.removeAllViews()
        host.background = GradientDrawable().apply {
            cornerRadius = dimen(R.dimen.radius_lg).toFloat()
            setColor(previewColors.background)
        }
        val leftTitle = if (config.dual) config.leftTitle else config.cardName.ifBlank { getString(R.string.card_title, widgetId) }
        host.addView(
            previewColumn(previewRows(0), leftTitle, if (config.dual) 0 else CardStyle.PREVIEW_CLASSIC),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (config.dual) {
            // 中缝：与 WidgetRenderer.buildDual 同宽同色（1dp，文字色 20% 不透明度），两侧不加额外间距
            val line = View(this).apply {
                setBackgroundColor(CardStyle.dividerColor(previewColors.text))
            }
            host.addView(
                line,
                LinearLayout.LayoutParams(dp(CardStyle.DUAL_DIVIDER_WIDTH_DP), ViewGroup.LayoutParams.MATCH_PARENT)
            )
            host.addView(
                previewColumn(previewRows(1), config.rightTitle, 1),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
    }

    /**
     * 预览卡片的像素尺寸 = 这张卡片在桌面上的排版尺寸。
     *
     * 桌面拿到的是「单元格」尺寸（options 的 min/max），再按这个尺寸排 RemoteViews；预览用同一
     * 尺寸，换行位置、能放几行、各段内边距才会和桌面上那张卡一致。原来预览是 WRAP_CONTENT，
     * 高度由内容决定，于是「预览里 3 行」和「桌面上实际几行」永远对不上。
     * 拿不到 options（部分桌面不报，或卡片刚添加）时退回 provider 声明的单元格尺寸。
     */
    private fun previewCardSizePx(): Pair<Int, Int> {
        val (width, height) = previewCellPx()
        // 预览独有的夹紧：桌面卡片不下发宽度，预览必须给外框一个能放进页面的尺寸。
        // 只夹「外框显示尺寸」；「用于测量」的宽高走 previewMeasureSizePx()，不受夹紧影响
        // （task-17 A-4：夹紧原先作用在唯一返回值上，窄屏时折行宽度与可用高度都被改掉）。
        // 减的是页面真实左右留白 card_padding_h(16dp)，与 pageRoot() 的 setPadding 同一份
        // （spec §1 的「分组卡片左右各 16dp」）。原来这里用 page_padding_h(20dp)，
        // 夹紧上限比页面可用宽度少 8dp，预览外框在最宽一档会被无谓压窄。
        val availW = resources.displayMetrics.widthPixels - dimen(R.dimen.card_padding_h) * 2
        return width.coerceIn(dimen(R.dimen.space_32) * 3, availW) to
            height.coerceAtLeast(dimen(R.dimen.space_32) * 2)
    }

    /**
     * 用于测量的卡片尺寸（px）：与 [previewCardSizePx] 同一个来源，但不做页面夹紧。
     *
     * 外框可以为了放进页面而夹紧，测量不行 —— 测量必须用桌面上报的真值，否则预览算出来的
     * 行数与折行位置就和桌面上那张卡对不上。
     */
    private fun previewMeasureSizePx(): Pair<Int, Int> = previewCellPx()

    /** 桌面上报的单元格尺寸（px）；一次设置会话内锁定，见 [previewCellDpCache]。 */
    private fun previewCellPx(): Pair<Int, Int> {
        val density = resources.displayMetrics.density
        val (wDp, hDp) = previewCellDp()
        return (wDp * density).toInt() to (hDp * density).toInt()
    }

    /**
     * 桌面上报的单元格尺寸（dp）：MIN 优先、为 0 才退 MAX，两者都缺再退 provider 声明值。
     * 取值顺序必须与卡片 TodoWidgetService.fitViewport 完全一致；取 MAX 会把预算算大，
     * 预览于是比桌面多显示一行、长标题的折行位置也不一样。
     */
    private fun previewCellDp(): Pair<Int, Int> {
        // 一次设置会话里只认第一份真值：options 会随卡片写回的高度变化，
        // 每帧重问一遍会让预览的可用高度/行数在两次刷新之间改来改去（切开关时卡片高度跳一下）。
        previewCellDpCache?.let { return it }
        val manager = AppWidgetManager.getInstance(this)
        val options = manager.getAppWidgetOptions(widgetId)
        var wDp = firstPositive(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        )
        var hDp = firstPositive(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        )
        // 这两个值是否真的来自桌面（而不是下面那段 provider 回退）。
        // 只有真值才写进缓存：这样一次设置会话里尺寸不再变；options 还没上报时先按回退值显示，
        // 下一次刷新拿到真值后再锁定。
        val fromOptions = wDp > 0 && hDp > 0
        if (wDp <= 0 || hDp <= 0) {
            val info = runCatching { manager.getAppWidgetInfo(widgetId) }.getOrNull()
            if (wDp <= 0) wDp = info?.minWidth ?: CardStyle.DEFAULT_PREVIEW_WIDTH_DP
            if (hDp <= 0) hDp = info?.minHeight ?: CardStyle.DEFAULT_PREVIEW_HEIGHT_DP
        }
        // 诊断：桌面向 App 报的单元格尺寸（dp）。预览外框与卡片排版都取自它，
        // 若它与桌面上那张卡的实际外框对不上，就是 launcher 报的值本身不一致。
        AppLog.i(
            "LightTodoPreview",
            "cellDp=" + wDp + "x" + hDp + " raw=" + options.toString()
        )
        val dp = wDp to hDp
        if (fromOptions) previewCellDpCache = dp
        return dp
    }

    /** 取第一个 >0 的值：与卡片侧 TodoWidgetService.firstPositive 同一口径（MIN 优先）。 */
    private fun firstPositive(first: Int, second: Int): Int = if (first > 0) first else second

    /** 预览里列表区的可用高度（px）：与 TodoWidgetService.fitViewport 同一套减项与安全系数。 */
    private fun previewListAreaPx(): Int {
        val (_, height) = previewMeasureSizePx()
        // 顶部标题行的估算与 TodoWidgetService.fitViewport 逐字一致（8dp + 字号×1.1）。
        // 字号必须乘 density 而不是 scaledDensity：卡片那边就是「fontSizeSp × density」
        // （TodoWidgetService.kt:278），它的 TextPaint 同样只随 density 变。
        // 乘 scaledDensity 的话，系统字号缩放 ≠ 1.0 时这里的 header 会按 fontScale 偏大，
        // 可用高度随之偏小，「与卡片逐字一致」这句话就不成立了。
        val textPx = config.fontSizeSp * resources.displayMetrics.density
        val headerPx = dimen(R.dimen.space_8) + (textPx * 1.1f).toInt()
        // 列表自身上下内边距（与 fitViewport 的 listPadV = 2dp + 4dp 同源）+ 底部 4dp 余量。
        val listPadPx = dimen(R.dimen.space_2) + dimen(R.dimen.space_4)
        // 桌面给的 options 高度是「单元格」尺寸，比卡片里列表区的真实高度大（本机实测比值 0.764），
        // 卡片侧乘 0.76 修正；预览用同一尺寸排版，只有乘同样的系数，
        // 「预览里看得见的行数」才等于「桌面上看得见的行数」。
        // 不再乘 0.76：那个系数是「拿 MAX_HEIGHT（格子外框）当卡片高度」时的补偿，卡片侧
        // 已经改用 MIN_HEIGHT 并去掉它；预览用的是同一份 options 尺寸，跟着去掉，
        // 「预览里看得见的行数」才继续等于「桌面上看得见的行数」。
        val usable = height - headerPx - listPadPx - dimen(R.dimen.space_4)
        return usable.coerceAtLeast(0)
    }

    /** 一行文字的高度（px）：用卡片同一套字号量真实控件，别拿字号乘系数去猜。 */
    private fun previewLineHeightPx(): Int {
        val probe = labelDp("汉", config.fontSizeSp.toFloat(), previewColors.text)
        probe.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return probe.measuredHeight.coerceAtLeast(1)
    }

    /**
     * 一整行的最小高度（px）：一行文字 + label 上下各 2dp + 行距滑块。
     *
     * 行距项与 TodoWidgetService.fitViewport 的 rowPadV 写成同一条表达式：
     * 「先按整数 dp 取一半、再乘 2」。偶数 S 两种写法像素相同；奇数 S 时按浮点算一半会多出 1px
     * （例如 S=1：卡片侧是 dp(0)*2 = 0，预览若用 dpf(1.0) 就是 1px），
     * 行高与行数就会和桌面不一致。
     */
    private fun previewRowHeightPx(): Int =
        previewLineHeightPx() + dimen(R.dimen.space_2) * 2 +
            dp(config.rowSpacingDp / 2) * 2

    /**
     * 预览每栏显示几行：按卡片真实高度算，桌面能放下几行这里就是几行。
     *
     * 判据取自 [CardStyle.fitRows]，与桌面侧共用一个循环；上限仍是 [CardStyle.PREVIEW_MAX_ROWS]。
     * `fit == 0`（连第一行都塞不下）时这里**故意保留 1 行**：桌面此刻照样把这一行画出来、
     * 只是被列表底部裁掉一截，预览若画空栏，看起来就像「这条待办在桌面上不存在」（task-17 回执第 5 条）。
     */
    private fun previewMaxRows(): Int {
        val rowPx = previewRowHeightPx().coerceAtLeast(1)
        val fit = CardStyle
            .fitRows(previewListAreaPx(), List(CardStyle.PREVIEW_MAX_ROWS) { rowPx })
            .first
        return fit.coerceAtLeast(1)
    }

    /**
     * 单行标题最多折几行：与 TodoWidgetService 的 labelMaxLines 逐字同算法 ——
     * 用「字体度量」算单行高（ceil(descent - ascent)，不含中文字体的附加行距），
     * 可用高度先减行内边距再除以它，上限 CardStyle.MAX_LABEL_LINES。
     * previewColumn 只按它设 maxLines 并测一遍：卡片侧也没有「收紧 maxLines」这一步。
     */
    private fun previewLabelMaxLines(): Int {
        val probe = labelDp("汉", config.fontSizeSp.toFloat(), previewColors.text)
        val fm = probe.paint.fontMetrics
        val linePx = kotlin.math.ceil((fm.descent - fm.ascent).toDouble()).toInt().coerceAtLeast(1)
        // 同 previewRowHeightPx：按整数 dp 取一半再乘 2，奇数 S 才与卡片 rowPadV 逐像素相同。
        val rowPadPx = dp(config.rowSpacingDp / 2) * 2 + dimen(R.dimen.space_2) * 2
        return ((previewListAreaPx() - rowPadPx).coerceAtLeast(linePx) / linePx)
            .coerceIn(1, CardStyle.PREVIEW_MAX_LABEL_LINES)
    }

    /**
     * 一栏：结构与内边距按 WidgetRenderer 的真实渲染来。
     * column 传 CardStyle.PREVIEW_CLASSIC 用经典卡片的数值，0 / 1 用双栏左右栏的数值。
     *
     * 内边距（dp）逐项对应 WidgetRenderer 的 setViewPadding(start, top, end, bottom=0)：
     *   经典    title_row (14,2,6)      rows (4,0,2)
     *   双栏左  left_title_row (10,8,2) rows_left (8,2,2)
     *   双栏右  right_title_row (6,8,8) rows_right (6,2,8)
     * 这些数值由 CardStyle 统一，与桌面真实渲染共用同一份，不再各自抄一遍；
     * 列表的 top 由 setViewPadding 下发（经典 0、双栏 2），和布局 XML 里的值不同。
     */
    private fun previewPad(column: Int): CardStyle.ColumnPad = CardStyle.pad(column)

    /**
     * 一行可用的宽度（px）——与 TodoWidgetService.fitViewport 的 listWidth - listPadH 同一算法。
     *
     * 注意这里给的是「整行」的宽度：真实渲染里行宽由列表决定，标签再吃掉圆圈与内边距。
     * 若拿标签宽度当行宽去 measure，标签会被再扣一次圆圈宽度，长标题凭空多折两行，
     * 于是预览比桌面少放一条待办（实测左栏就是这样从 2 行掉到 1 行的）。
     */
    private fun previewRowWidthPx(column: Int): Int {
        val (width, _) = previewMeasureSizePx()
        // 双栏卡片中间那条 1dp 中缝占宽，与 WidgetRenderer.buildDual 一致
        val listWidth = if (config.dual) (width - dp(1)) / 2 else width
        val pad = previewPad(column)
        val listPadH = dp(pad.rowsStart) + dp(pad.rowsEnd)
        return (listWidth - listPadH).coerceAtLeast(dp(40))
    }

    private fun previewColumn(rows: List<PreviewRow>, titleText: String, column: Int): LinearLayout {
        val pad = previewPad(column)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // 无标题只在经典卡片上生效：真实渲染里经典卡片会换成 widget_card_notitle，
        // 顶部留一条 8dp 点击带；双栏卡片始终显示栏标题，预览必须跟着一致。
        if (!config.showTitle && column == CardStyle.PREVIEW_CLASSIC) {
            col.setPadding(0, dp(8), 0, 0)
        }
        if (config.showTitle || config.dual) {
            // 标题行与真实布局同构：标题占满剩余宽度（长了从尾部省略），行尾是「新建」加号。
            // 经典卡片用全角「＋」、行尾不留白；双栏卡片用半角「+」加粗、两侧各 6dp（见 WidgetRenderer）。
            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(pad.titleStart), dp(pad.titleTop), dp(pad.titleEnd), 0)
            }
            titleRow.addView(
                labelDp(titleText, config.fontSizeSp.toFloat(), previewColors.text).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    if (config.bold) setTypeface(typeface, Typeface.BOLD)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            val classic = column == CardStyle.PREVIEW_CLASSIC
            titleRow.addView(
                labelDp(if (classic) "＋" else "+", config.fontSizeSp.toFloat(), previewColors.text).apply {
                    setPadding(
                        dp(CardStyle.CIRCLE_PADDING_END_DP),
                        0,
                        if (classic) 0 else dp(CardStyle.CIRCLE_PADDING_END_DP),
                        0
                    )
                    if (!classic) setTypeface(typeface, Typeface.BOLD)
                }
            )
            col.addView(titleRow)
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(pad.rowsStart), dp(pad.rowsTop), dp(pad.rowsEnd), 0)
        }
        // 逐条累加「量出来的行高」，超出列表区可用高度就停 —— 与桌面 fitViewport 的
        // 「只铺完整行」同一算法。按行数上限截断做不到这件事：长标题折行后一条能顶三条，
        // 同样的行数在桌面上会溢出被卡片底边切开。
        val rowWidthPx = previewRowWidthPx(column)
        val maxLabelLines = previewLabelMaxLines()
        val areaPx = previewListAreaPx()
        val widthSpec = View.MeasureSpec.makeMeasureSpec(rowWidthPx, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        // 只测一遍：折行上限取 previewLabelMaxLines（与卡片 labelMaxLines 同一算法），
        // 不再做卡片侧那种「把最高一条压进 areaPx」的收紧循环 —— 卡片本身没有这一步，
        // 收紧会改 maxLines、进而改行高与行数，反而比桌面少放一行。
        // 装不下的整条丢掉（只铺完整行）交给下面的累加循环，与卡片一致。
        val maxTitleLines = maxLabelLines
        val views = rows.map { previewRow(it, maxTitleLines, column) }
        views.forEach { it.measure(widthSpec, heightSpec) }
        var used = 0
        var shown = 0
        for (view in views) {
            val h = view.measuredHeight
            if (shown > 0 && used + h > areaPx) break
            used += h
            shown++
            list.addView(view)
        }
        AppLog.i(
            "LightTodoPreview",
            "col=$column title=${if (config.showTitle || config.dual) 1 else 0} W=${previewCardSizePx()} " +
                "rowW=${rowWidthPx} area=${areaPx} used=${used} shown=${shown}/${rows.size} " +
                "lineH=${previewLineHeightPx()} maxLines=${maxTitleLines} rowSpacing=${config.rowSpacingDp}"
        )
        // 列表高度 = 桌面写回卡片的那个值，与 TodoWidgetService.kt:392-393（applyViewportHeight）
        // 的分支一一对应：
        //   还有内容被挤掉（fit < 总数）→ used + 列表 top padding（卡片正好收在被铺满的行底）；
        //   全部放得下            → available（0.76 的安全余量留在底部，最后一行不会被切到）。
        // 少了后半句，预览的卡片会矮掉一截，长标题的最后一行会被底边裁掉半行。
        // 上面的累加循环用同一条判据「used + 该行高 > areaPx 就停（但至少铺一条）」，与卡片一致。
        val fitsAll = shown > 0 && shown == rows.size
        list.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            if (fitsAll) areaPx else dp(pad.rowsTop) + used
        )
        col.addView(list)
        return col
    }

    /**
     * 一行：文字圆圈（○ / ●）+ 标题 + 可选提醒摘要，与 TodoWidgetService.getViewAt 同一套规则。
     * [column] 只用于判断摘要这一列放不放得下（见 previewAlarmFits）。
     */
    private fun previewRow(row: PreviewRow, maxTitleLines: Int, column: Int): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        // widget_row.xml 里 row 是 android:gravity="top"（多行标题时圆圈/摘要贴第一行）
        gravity = Gravity.TOP
        // 竖直内边距拆成两处，与真实渲染完全一致：
        //   row   —— getViewAt 的 setViewPadding(row, 0, S/2, 0, S/2)，行距滑块就加在这里；
        //   label —— widget_row.xml 自带的上下各 2dp（RemoteViews 不去改它，但会参与测量）。
        // 预览原来把 4dp + S/2 全塞在 row 上，每行比桌面高 4dp，能放的行数就跟着少。
        // 与 previewRowHeightPx / 卡片 rowPadV 同源：按整数 dp 取一半再乘 2（奇数 S 才不差 1px）。
        val vPad = dp(config.rowSpacingDp / 2) * 2
        setPadding(0, vPad, 0, vPad)
        val color = if (row.done) previewColors.done else previewColors.text
        addView(
            labelDp(
                if (row.done) "●" else "○",
                (config.fontSizeSp + CardStyle.CIRCLE_SIZE_EXTRA).coerceAtLeast(CardStyle.CIRCLE_MIN_SIZE),
                color
            ).apply {
                setPadding(0, 0, dp(CardStyle.CIRCLE_PADDING_END_DP), 0)
            }
        )
        addView(
            labelDp(row.title, config.fontSizeSp.toFloat(), color).apply {
                if (config.bold) setTypeface(typeface, Typeface.BOLD)
                // widget_row.xml 的 label 在 XML 里写死了 letterSpacing="-0.02"
                // （setLetterSpacing 不是 @RemotableViewMethod，卡片侧改不了，只能写在 XML）。
                // 预览这里必须给同一个值，否则折行宽度不同 → 行数不同，预览与桌面又对不上。
                letterSpacing = CardStyle.ROW_LETTER_SPACING
                // 上下各 2dp 来自 widget_row.xml 的 label（RemoteViews 不改它，但参与测量）。
                setPadding(0, dimen(R.dimen.space_2), 0, dimen(R.dimen.space_2))
                // 与桌面真实卡片一致：长标题自动换行，折几行按卡片可用高度算（配 maxLines + 省略号）。
                // 预览若固定 3 行，会让人误以为桌面上也只显示 3 行。
                maxLines = maxTitleLines
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        // 与 TodoWidgetService.alarmFits 同一判据：宽度不够就整条不画。
        // 原来是无条件画，经典卡片与窄的双栏单栏上预览会比桌面上多一段提醒文字。
        row.alarm?.takeIf { previewAlarmFits(it, column) }?.let { summary ->
            addView(
                labelDp(
                    summary,
                    (config.fontSizeSp - CardStyle.ALARM_SIZE_DELTA).coerceAtLeast(CardStyle.ALARM_MIN_SIZE).toFloat(),
                    // 与 TodoWidgetService 一致：提醒作废且未完成才标红
                    if (row.overdue) previewColors.overdue else previewColors.done
                ).apply {
                    // 与 widget_row.xml 的 alarm 一致：paddingStart 4dp、paddingTop 2dp
                    setPadding(dp(CardStyle.ALARM_PADDING_START_DP), dimen(R.dimen.space_2), 0, 0)
                }
            )
        }
    }

    /**
     * 预览这一列要不要画行尾提醒摘要 —— 与 TodoWidgetService.alarmFits 同一个判据：
     * 摘要宽度 + 左内边距之外，还必须给正文留出行宽的 55%，否则这一列整条摘要都不显示。
     *
     * 判据里用到的每一项都与卡片侧一一对应（行宽、圆圈宽、圆圈右间距、摘要字号、左内边距），
     * 不自造系数；否则预览与桌面在「放不放得下」上会给出不同答案。
     */
    private fun previewAlarmFits(summary: String, column: Int): Boolean {
        if (summary.isEmpty()) return false
        val rowWidthPx = previewRowWidthPx(column)
        val circlePx = dpf(
            (config.fontSizeSp + CardStyle.CIRCLE_SIZE_EXTRA).coerceAtLeast(CardStyle.CIRCLE_MIN_SIZE)
        )
        // 与 TodoWidgetService.fitViewport 的 labelWidth 同一算法（减去圆圈与圆圈右间距）
        val labelWidthPx = (rowWidthPx - circlePx - dp(CardStyle.CIRCLE_PADDING_END_DP)).coerceAtLeast(dp(24))
        val paint = android.text.TextPaint().apply {
            isAntiAlias = true
            // 卡片上的字都用 DIP 测量，不能用 scaledDensity，否则系统字号放大时判据会偏移
            textSize = (config.fontSizeSp - CardStyle.ALARM_SIZE_DELTA)
                .coerceAtLeast(CardStyle.ALARM_MIN_SIZE) * resources.displayMetrics.density
            typeface = if (config.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val width = paint.measureText(summary).toInt() + dp(CardStyle.ALARM_PADDING_START_DP)
        return labelWidthPx - width >= (labelWidthPx * 0.45f).toInt()
    }

    /**
     * 预览数据：优先取这张卡片的真实待办 —— 与桌面卡片同一个数据源、同一套过滤与排序，
     * 所以「显示已完成 / 已完成沉底 / 排序 / 双栏归属」在预览里看到的和桌面上完全一致。
     * 卡片还没有待办时退回内置样例，只为撑出版式（文字内容与真实数据无关）。
     */
    private fun previewRows(column: Int): List<PreviewRow> {
        val all = TodoRepository.get(this).snapshot(widgetId)
        val inColumn = if (config.dual) all.filter { it.column == column } else all
        val visible = if (config.showDone) inColumn else inColumn.filter { !it.done }
        val sorted = sortForDisplay(
            visible,
            config.sortMode == WidgetConfig.SORT_NEWEST_FIRST,
            config.sinkDone
        )
        if (sorted.isNotEmpty()) {
            val now = System.currentTimeMillis()
            return sorted.take(previewMaxRows()).map { item ->
                val reminder = item.reminder?.takeIf { it.enabled && !item.done }
                PreviewRow(
                    item.title,
                    item.done,
                    reminder?.let { ReminderSchedule.summary(it, now) },
                    reminder != null && ReminderSchedule.isExpired(reminder, now)
                )
            }
        }
        return if (column == 1) SAMPLE_RIGHT else SAMPLE_LEFT
    }

    /** 卡片上的文字用 DIP：不随系统字号缩放（RemoteViews 就是这么算的），预览必须一致。 */
    private fun labelDp(text: String, sizeDp: Float, color: Int): TextView = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp)
        setTextColor(color)
        includeFontPadding = false
        // 卡片里的中文/○ 走系统 CJK 回退字体，API 28+ 的 TextView 默认会把回退字体的行距
        // 也算进行高，于是同一个 13dp 的标题在预览里比桌面上那张卡高 6px（行距再往下推 13px）。
        // RemoteViews 在桌面侧没有这个行为，预览必须关掉才能与真实卡片同高。
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            isFallbackLineSpacing = false
        }
    }

    private fun dpf(value: Float): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    // ---------- 配置与落盘 ----------

    /** 任何改动：立刻更新配置、刷新预览与「当前值」，260ms 后落盘。 */
    private fun applyConfig(updated: WidgetConfig) {
        config = updated
        refreshValues()
        refreshPreview()
        scheduleApply()
    }

    private fun refreshValues() {
        valueRows.values.forEach { (view, provider) -> view.text = provider() }
        swatchViews.forEach { (view, provider) -> applyDotBackground(view, provider()) }
    }

    private fun scheduleApply() {
        applyHandler.removeCallbacks(applyLater)
        applyHandler.postDelayed(applyLater, 260L)
    }

    /** 立刻落盘（离开页面 / 打开二级页前调用，避免 debounce 丢失）。 */
    private fun commitNow() {
        applyHandler.removeCallbacks(applyLater)
        autoApply()
    }

    private fun autoApply() {
        // 滑杆页面把新值放在 slideConfig；所有落盘路径（滑杆松手、返回、debounce）都先把它并回 config。
        slideConfig?.let { config = it }
        slideConfig = null
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        if (!this::config.isInitialized) return
        WidgetConfigStore.save(this, widgetId, config)
        WidgetUpdater.update(this, widgetId)
    }

    private fun displayName(): String =
        config.cardName.ifBlank { getString(R.string.card_title, widgetId) }

    // ---------- 小工具 ----------

    private fun labelPx(text: String, px: Float, colorRes: Int): TextView = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
        setTextColor(getColor(colorRes))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun dimen(id: Int): Int = resources.getDimensionPixelSize(id)

    /** 字阶令牌是 sp，这里换算成 px 给 setTextSize(COMPLEX_UNIT_PX)。 */
    private fun sp(id: Int): Float = resources.getDimension(id)

    private fun hex(argb: Int): String = String.format("#%08X", argb)

    private fun parseHex(raw: String): Int? {
        val s = raw.trim().removePrefix("#")
        if (s.length != 6 && s.length != 8) return null
        val value = s.toLongOrNull(16) ?: return null
        return if (s.length == 6) (0xFF000000L or value).toInt() else value.toInt()
    }

    private fun alphaPercent(argb: Int): Int = Color.alpha(argb) * 100 / 255

    private fun transparencyPercent(argb: Int): Int = 100 - alphaPercent(argb)

    /** 按不透明度百分比（0=全透明，100=不透明）改写颜色，保留 RGB。 */
    private fun withOpacity(argb: Int, percent: Int): Int {
        val alpha = (percent.coerceIn(0, 100) * 255 / 100) and 0xFF
        return (argb and 0x00FFFFFF) or (alpha shl 24)
    }

    private fun animText(ms: Int): String =
        if (ms == 0) getString(R.string.value_off) else ms.toString() + " ms"

    /** 颜色圆点：全透明画空心圈，其余画实心圈 + 细描边。 */
    private fun dot(argb: Int): View = View(this).apply { applyDotBackground(this, argb) }

    private fun applyDotBackground(view: View, argb: Int) {
        view.background = if (Color.alpha(argb) == 0) {
            getDrawable(R.drawable.bg_color_dot_outline)
        } else {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(argb)
                setStroke(dp(1), getColor(R.color.divider))
            }
        }
    }

    /** 预览行：标题 + 是否完成 + 提醒摘要（null = 无提醒）。 */
    private data class PreviewRow(
        val title: String,
        val done: Boolean,
        val alarm: String?,
        val overdue: Boolean = false
    )

    companion object {
        const val EXTRA_WIDGET_ID = "widget_id"

        // 预览档位、行数上限、可用高度系数与兜底卡片尺寸都由 CardStyle 统一：
        // 桌面真实渲染（WidgetRenderer）、卡片内测量（TodoWidgetService）与应用内预览三处共用同一份数值，
        // 原先分散在这里的 PREVIEW_* / DEFAULT_PREVIEW_* 常量已删除。

        /** 页内导航转场的时长与缓动，统一在 [IosMotion]。 */
        private const val PAGE_ANIM_MS = IosMotion.PAGE_MS

        private val PAGE_EASE = IosMotion.EASE

        /** 样例提醒摘要：只看版式，不表示真的有提醒。 */
        private const val SAMPLE_ALARM = "明天 09:00"

        /** 卡片还没有待办时的样例行，只用来撑出版式。 */
        private val SAMPLE_LEFT = listOf(
            PreviewRow("买牛奶", false, null),
            PreviewRow("给妈妈打电话", false, null),
            PreviewRow("交房租", true, null)
        )

        private val SAMPLE_RIGHT = listOf(
            PreviewRow("写周报", false, SAMPLE_ALARM),
            PreviewRow("预约体检", false, null),
            PreviewRow("取快递", true, null)
        )

        /** 色彩列表：15 个常用值 + 自定义入口。颜色是小组件卡片上的实际取色，不走深浅色令牌。 */
        private val PALETTE: List<Pair<Int, Int>> = listOf(
            0x00000000 to R.string.color_label_transparent,
            0x80FFFFFF.toInt() to R.string.color_label_translucent,
            Color.WHITE to R.string.color_label_white,
            0xFFE6E6EC.toInt() to R.string.color_label_light_gray,
            0xFF9C9CA8.toInt() to R.string.color_label_gray,
            0xFF23232A.toInt() to R.string.color_label_dark_gray,
            Color.BLACK to R.string.color_label_black,
            0xFFFF3B30.toInt() to R.string.color_label_red,
            0xFFFF9500.toInt() to R.string.color_label_orange,
            0xFFFFCC00.toInt() to R.string.color_label_yellow,
            0xFF34C759.toInt() to R.string.color_label_green,
            0xFF5AC8FA.toInt() to R.string.color_label_cyan,
            0xFF0A84FF.toInt() to R.string.color_label_blue,
            0xFFAF52DE.toInt() to R.string.color_label_purple,
            0xFFFF2D55.toInt() to R.string.color_label_pink
        )
    }
}


