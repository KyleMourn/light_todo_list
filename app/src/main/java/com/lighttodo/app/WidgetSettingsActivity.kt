package com.lighttodo.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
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
import android.view.ViewTreeObserver
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import com.lighttodo.app.ui.applyIosAnimation
import com.lighttodo.app.ui.IosSlider
import com.lighttodo.app.ui.Nav
import com.lighttodo.app.ui.IosMotion
import com.lighttodo.app.ui.IosSwitch
import com.lighttodo.app.ui.Insets
import com.lighttodo.app.ui.SettingsIconView
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.data.sortForDisplay
import com.lighttodo.app.reminder.AlarmTone
import com.lighttodo.app.reminder.ReminderTone
import com.lighttodo.app.util.AppLog
import android.os.Build
import com.lighttodo.app.widget.AlarmMark
import com.lighttodo.app.widget.CardMetrics
import com.lighttodo.app.widget.CardStyle
import com.lighttodo.app.widget.CircleMark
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
    /** 「卡片背景色」那一段（分隔线 + 色块行）的容器；跟随壁纸取色时整段收起，见 [updateCardColorFold]。 */
    private var cardColorFold: LinearLayout? = null
    /** 折叠 / 展开动画；中途再拨开关时先取消它，从当前高度反向走。 */
    private var cardColorFoldAnimator: ValueAnimator? = null

    private val applyHandler = Handler(Looper.getMainLooper())
    private val applyLater = Runnable { autoApply() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // targetSdk 36 起系统把手势返回交给 OnBackInvoked，不再回调 onBackPressed，
        // 于是二级页按返回会把整个外观页一起关掉。这里接过来，交给页内返回栈。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { goBack() }
        }
        widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            pageBuilder = { showInstanceList() }
            showInstanceList()
        } else {
            config = WidgetConfigStore.load(this, widgetId)
            pageBuilder = { showEditor() }
            showEditor()
        }
        // 左边缘跟手返回：外观页是多级页内导航，手势要回到上一级而不是直接关掉页面
        // 手势返回：页面已经被手指整页拖出屏幕，重建出来的上一级不能再滑入一次（见 goBack 注释）
        com.lighttodo.app.ui.IosBackGesture.attach(this) { goBack(fromGesture = true) }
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

    override fun onDestroy() {
        // 底衬截图是整屏位图（一张约 14MB）。这里只断开引用，不 recycle：
        // onDestroy 时窗口可能还挂在 WindowManager 上，万一再画一帧就会踩到已回收的位图。
        pageBackdrops.clear()
        super.onDestroy()
    }

    // ---------- 页内导航 ----------

    /** 每个已压栈页面的滚动位置，与 pageHistory 一一对应。 */
    private val pageScrollY = ArrayDeque<Int>()

    /** 当前页面的滚动容器：恢复位置时滚的就是它（setPage 每次都换新的）。 */
    private var pageScroll: ScrollView? = null

    /**
     * 每一级「上一页」的截图，与 pageHistory 一一对应（栈底 = 根页面的截图）。
     *
     * 页内导航是整页重建的，被盖住的那一页在 setPage 里就被换掉了，跟手拖动时窗口下面的
     * 并不是上一级页面（而是半透明窗口外层的卡片详情）。要让拖开时看到上一页，只能在离开
     * 那一刻把上一页画进一张位图，作为拖动的底衬；返回上一级时这张图也就没用了，顺手回收。
     */
    private val pageBackdrops = ArrayDeque<Bitmap>()

    /**
     * 下一次 setPage 的入场方向：true = 从右进来（进入二级页），false = 从左回来（返回上一级）。
     *
     * 页内导航是整页重建（setPage 换一个新的 ScrollView），拿不到上一页的视图来做「上一页左移」，
     * 所以只用新页自身的一小段横向位移表达方向，见 setPage 的注释。
     */
    private var nextPageFromRight = true

    /**
     * 下一次 setPage 不做入场位移（只用在「跟手返回」上）。
     *
     * 手势返回时页面已经被整页拖出屏幕，拖动过程中露出的就是上一页的截图；如果重建好的上一级
     * 再从左往右滑 6% 屏宽补一段动画，观感是「页面滑走后上一页先歪一下再回正」，也就是用户
     * 说的「划到快结束会抽搐一下」。这里让它直接落在原位。
     */
    private var suppressPageAnim = false

    /** 进入二级页，把当前页面压栈（连同它的滚动位置）。 */
    private fun navigate(builder: () -> Unit) {
        pageScrollY.addLast(pageScroll?.scrollY ?: 0)
        pageHistory.addLast(pageBuilder)
        pageBuilder = builder
        builder()
    }

    /**
     * 返回上一页；已在栈底则关闭 Activity。
     *
     * 二级页返回时 pageBuilder() 会整页重建（预览卡片、每一行都按最新配置重算），
     * 新的 ScrollView 的 scrollY 自然是 0。这里把压栈时记下的位置放回去，
     * 否则从「文字颜色」等二级页退回外观页会跳回顶部。
     */
    /**
     * @param fromGesture 由左边缘跟手返回触发时为 true：页面已随手指拖走，重建的上一级直接落位，
     *                    不再做 6% 的入场位移（否则收尾那一下会「抽搐」）。
     */
    private fun goBack(fromGesture: Boolean = false) {
        autoApply()
        if (pageHistory.isEmpty()) {
            finish()
        } else {
            pageBuilder = pageHistory.removeLast()
            // 返回上一级：新页从左边一点点滑入（方向相反，才有「退回去」的动势）
            nextPageFromRight = false
            suppressPageAnim = fromGesture
            pageBuilder()
            restoreScroll(if (pageScrollY.isEmpty()) 0 else pageScrollY.removeLast())
        }
    }

    /**
     * 把滚动位置放回当前页。
     *
     * 必须等到预绘制阶段再滚：setContentView 之后这一帧还没量内容高度，
     * 直接 scrollTo 会被 ScrollView 按「内容高 = 0」钳成 0；onPreDraw 时布局已算完，
     * 滚动范围才是对的。只监听一次，滚完立刻摘掉。
     */
    private fun restoreScroll(y: Int) {
        if (y <= 0) return
        val scroll = pageScroll ?: return
        scroll.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val observer = scroll.viewTreeObserver
                if (observer.isAlive) observer.removeOnPreDrawListener(this)
                scroll.scrollTo(0, y)
                return true
            }
        })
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
            // 上下 11dp（spec §4「行上下 padding 11dp」），与 baseRow 同口径（row_padding_v）。
            // 这行没有 minimumHeight 兜底（是「标题 + 摘要」两行文本），高度就是内容 + 内边距之和，
            setPadding(
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v),
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v)
            )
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
        IosMotion.pressable(row)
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
        // 只有「来源」放在这一页，具体色值都在各自的二级页里：壁纸取色与背景透明度曾经也是两行，
        // 但它们是同一个底色链路上的开关（先决定跟不跟壁纸，不跟才用色板，透明度最后盖上去），
        // 平铺成三行时用户看不出谁压过谁，还会遇到「选了色板却没变」（因为跟壁纸开着）这种像坏了的状态。
        root.addView(sectionTitle(getString(R.string.section_color)))
        val colorCard = group(root)
        switchRow(colorCard, R.color.icon_blue, SettingsIconView.FOLLOW_SYSTEM, R.string.row_follow_system, config.useSystemColors) { enabled ->
            // 打开「跟随系统」后用户自定义的三个色值仍然留着，关掉开关就能原样回来。
            // 关掉时顺手把壁纸取色也关掉：壁纸色是掺在令牌底色上的最后一层（见 WidgetPalette.resolve），
            // 没有令牌底色它就没有落点。留着开关只会让「卡片背景」页停在「灰着却是开、色块行还收着」
            // 的死状态 —— 那一页既看不到色块也没法选色，要退出得先打开系统深浅色再关壁纸。
            applyConfig(
                if (enabled) config.copy(useSystemColors = true)
                else config.copy(useSystemColors = false, useWallpaperColor = false)
            )
        }
        divider(colorCard)
        colorRow(colorCard, R.color.icon_orange, SettingsIconView.TEXT_COLOR, R.string.row_text_color, { previewColors.text }, false,
            { config.copy(textColor = it, useSystemColors = false) })
        divider(colorCard)
        colorRow(colorCard, R.color.icon_green, SettingsIconView.DONE_COLOR, R.string.row_done_color, { previewColors.done }, true,
            { config.copy(doneTextColor = it, useSystemColors = false) })
        divider(colorCard)
        // 色点显示的是「当前最终生效的底色」：跟随壁纸时它是掺过壁纸主色、且过了对比度兜底之后的颜色，
        // 与 config.backgroundColor 里存的原始值并不相同（见 WidgetPalette.resolve）。
        colorNavRow(colorCard, R.color.icon_purple, SettingsIconView.BACKGROUND, R.string.row_card_color,
            { previewColors.background }) {
            commitNow()
            navigate { showCardBackgroundPage() }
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
            // 大数值用中等字重而不是 BOLD：与导航标题、小节标题同一档（spec §1），
            // 中文用 BOLD 会糊、西文数字也会比 iOS 的 semibold 重一档。
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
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
            setPadding(
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v),
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v)
            )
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

    // ---------- 二级页：卡片背景 ----------

    /**
     * 「卡片背景」二级页：跟随壁纸开关 + 色板 + 背景透明度。
     *
     * 三者是同一条链路上的先后关系，放进同一页才讲得清：
     * 1. 跟不跟壁纸（跟了就用壁纸主色掺进令牌底色，见 WidgetPalette）；
     * 2. 不跟壁纸时，色板选的就是底色本身；选了色板即视为「自定义配色」，会关掉「跟随系统深浅色」
     *    （与外观页上那三行颜色一直以来的行为一致）；
     * 3. 透明度最后盖在结果上，两种来源都适用。
     *
     * 跟随壁纸的启用条件写死在「跟随系统深浅色」上：底色令牌只在那套模式下存在，
     * 跟随系统关掉时底色直接取 config.backgroundColor，壁纸色根本不会参与，
     * 所以这里置灰 + 一行说明，而不是留一个按了没反应的开关。
     *
     * 两处联动（都是「用户刚宣布了什么」的直接后果，不做隐式猜测）：
     * - 开关亮着 = 底色由壁纸决定，此时「卡片背景色」点了也没效果，于是连同上方的分隔线一起
     *   向上收起，把位置让给下面的行；关掉再对称展开。
     * - 在本页选色 = 明确要自己定底色，所以同一次 copy 里把壁纸取色和跟随系统深浅色一起关掉，
     *   否则会停在「选了色但底色仍是壁纸色」这种自相矛盾的状态。已选的背景色不清空，
     *   等壁纸开关关掉后立刻就是刚选的那个色。
     */
    private fun showCardBackgroundPage() {
        // 旧配置可能停在「系统深浅色关 + 壁纸取色开」：壁纸色这时没有落点，属于死状态（开关灰着却是开、
        // 色块行还收着）。进页先归一化，让页面永远只有「系统色 + 壁纸」或「自定义色」两种自洽形态。
        if (!config.useSystemColors && config.useWallpaperColor) {
            config = config.copy(useWallpaperColor = false)
            autoApply()
        }
        val root = pageRoot()
        root.addView(navBar(getString(R.string.row_card_color)) { goBack() })
        root.addView(hint(getString(R.string.row_follow_wallpaper_hint)))
        val host = group(root)
        val followSystem = config.useSystemColors
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            switchRow(
                host, R.color.icon_teal, SettingsIconView.BACKGROUND,
                R.string.row_follow_wallpaper, config.useWallpaperColor, followSystem
            ) { enabled ->
                applyConfig(config.copy(useWallpaperColor = enabled))
                updateCardColorFold(!enabled, animate = true)
            }
            if (!followSystem) {
                divider(host)
                hintRow(host, getString(R.string.row_follow_wallpaper_disabled))
            }
        } else {
            // 壁纸取色依赖 WallpaperManager.getWallpaperColors（API 31+），低版本直接不显示这个开关。
            hintRow(host, getString(R.string.row_wallpaper_color_hint))
        }

        // 色块行和它上方的分隔线装进同一个容器：折叠时两者一起走，否则会剩一条悬空的细线。
        val colorFold = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        divider(colorFold)
        colorRow(
            colorFold, R.color.icon_purple, SettingsIconView.BACKGROUND, R.string.row_card_background,
            { config.backgroundColor }, true,
            {
                // 选色就等于宣布自己定底色：同一次 copy 里把壁纸取色和跟随系统深浅色一起关掉，
                // 否则会停在「选了色但底色仍是壁纸色」这种自相矛盾的状态。已选颜色不动，关壁纸后立刻生效。
                config.copy(backgroundColor = it, useSystemColors = false, useWallpaperColor = false)
            }
        )
        host.addView(colorFold)
        cardColorFold = colorFold

        divider(host)
        valueRow(
            host, R.color.icon_teal, SettingsIconView.OPACITY, R.string.row_opacity, "opacity",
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

        // 进页面直接落到终态：已经在跟壁纸的话这段本该收起，不能每次打开都先闪一下再收。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updateCardColorFold(!config.useWallpaperColor, animate = false)
        }
        setPage(root)
    }

    /**
     * 收起 / 展开「卡片背景色」那一段（含上方分隔线）。
     *
     * 为什么高度和透明度一起动：只动高度，行里文字在高度接近 0 时会被压成一条横线；只动透明度，
     * 行位不动，看起来像幽灵。两条一起走，下面的透明度行跟着上移 / 下移，才像抽屉拉开收起。
     */
    private fun updateCardColorFold(visible: Boolean, animate: Boolean) {
        val fold = cardColorFold ?: return
        cardColorFoldAnimator?.cancel()
        val target = if (visible) cardColorFoldHeight() else 0
        // 动画跑到一半时当前高度写在 layoutParams 上，优先取它，才能做到「拨到一半再拨回来」立刻反向。
        val current = fold.layoutParams.height.takeIf { it > 0 } ?: fold.height
        val ms = IosMotion.duration(this, IosMotion.ROW_MS)
        // 系统动画关掉（ms = 0）或本来就在终态：直接落位，不留半截高度。
        if (!animate || ms <= 0 || current == target) {
            applyFoldState(fold, visible, target)
            return
        }
        if (visible) fold.visibility = View.VISIBLE
        fold.layoutParams.height = current
        fold.requestLayout()
        val startAlpha = fold.alpha
        cardColorFoldAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms.toLong()
            interpolator = IosMotion.EASE
            addUpdateListener { animator ->
                val t = animator.animatedValue as Float
                fold.layoutParams.height = (current + (target - current) * t).toInt()
                fold.requestLayout()
                fold.alpha = startAlpha + ((if (visible) 1f else 0f) - startAlpha) * t
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    cardColorFoldAnimator = null
                    applyFoldState(fold, visible, target)
                }
            })
            start()
        }
    }

    /** 落终态：高度、透明度、可见性一次写齐，避免动画被取消后卡在中间状态。 */
    private fun applyFoldState(fold: LinearLayout, visible: Boolean, target: Int) {
        fold.layoutParams.height = target
        fold.requestLayout()
        fold.alpha = 1f
        fold.visibility = if (visible) View.VISIBLE else View.GONE
    }

    /**
     * 折叠段展开后的完整高度：用当前可用宽度把容器（分隔线 + 色块行）量一次。
     *
     * 为什么不取 fold.height：收起时它是 0，展开动画就没有终点；layoutParams 那时又可能是
     * WRAP_CONTENT（-2），也不能直接当高度用。测量不改布局，只在需要时算一遍。
     */
    private fun cardColorFoldHeight(): Int {
        val fold = cardColorFold ?: return 0
        val width = fold.width.takeIf { it > 0 } ?: (resources.displayMetrics.widthPixels - dp(32))
        fold.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return fold.measuredHeight.takeIf { it > 0 } ?: (dp(56) + 1)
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
            // 上下 11dp（spec §4，row_padding_v），与 baseRow 同口径。这行有 minimumHeight 56dp 兜底：
            // 单行文本 + 22dp 内边距远不到 56dp，所以视觉行高不变，改的只是内容更高时（放大字号）
            // 那部分内边距。
            setPadding(
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v),
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v)
            )
            background = getDrawable(if (selected) R.drawable.bg_row_selected else R.drawable.bg_check_row)
            isClickable = true
        }
        val tv = labelPx(title, sp(R.dimen.text_body), R.color.text_primary)
        if (selected) tv.setTextColor(getColor(R.color.brand))
        row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (selected) row.addView(labelPx("✓", sp(R.dimen.text_body), R.color.brand))
        row.setOnClickListener { onClick() }
        IosMotion.pressable(row)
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
            // 弹层标题与导航标题同一档：17sp + sans-serif-medium（不用 BOLD，理由见 navBar）
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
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
            // 主按钮同样是中等字重：iOS 弹层里「取消/确认」与标题只差颜色，不加粗
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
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
        // 预览卡片与 App 内分组卡片同一个圆角令牌（radius_card = 10dp）
        cornerRadius = dimen(R.dimen.radius_card).toFloat()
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
     * 列表行基类：左右 card_padding_h，上下 row_padding_v（11dp，spec §4）。
     *
     * 为什么单行行高看起来不会变：minimumHeight 56dp 仍然管着高度
     * （11+11=22dp 内边距 + 单行文本远不到 34dp），只有内容更高的行才会真正吃到这 3dp。
     */
    private fun baseRow(parent: LinearLayout): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dimen(R.dimen.list_row_min_height)
            setPadding(
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v),
                dimen(R.dimen.card_padding_h), dimen(R.dimen.row_padding_v)
            )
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
        IosMotion.pressable(row)
    }

    /** 「名称 + 开关」行：整行只有开关可点（和 iOS 一致）。 */
    private fun switchRow(
        parent: LinearLayout,
        colorRes: Int,
        kind: Int,
        titleRes: Int,
        initial: Boolean,
        enabled: Boolean = true,
        onChange: (Boolean) -> Unit
    ) {
        val row = baseRow(parent)
        rowIcon(row, colorRes, kind)
        rowTitle(row, getString(titleRes))
        val sw = IosSwitch(this).apply {
            // 依赖没满足时置灰而不是隐藏：iOS 的禁用开关同样留在原位（灰轨道 + 灰滑块），
            // 藏起来会让人以为这个功能不存在。降透明度是为了让「灰轨道」也看得出来是禁用态。
            isEnabled = enabled
            if (!enabled) alpha = 0.4f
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
        IosMotion.pressable(row)
    }

    /**
     * 「名称 + 生效色点 + ›」行：色点由 [argbProvider] 实时给出「最终生效的颜色」，点击进自定义二级页。
     *
     * 与 [colorRow] 的差别只有一点：colorRow 的色点给调色板看（要显示 config 里存的原始值，
     * 否则选中项对不上），这里给用户看（跟随壁纸时必须显示掺色后的真实底色）。
     */
    private fun colorNavRow(
        parent: LinearLayout,
        colorRes: Int,
        kind: Int,
        titleRes: Int,
        argbProvider: () -> Int,
        onClick: () -> Unit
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
        row.setOnClickListener { onClick() }
        IosMotion.pressable(row)
    }

    /**
     * 卡内说明行：只在开关置灰时出现，解释为什么不能动。
     * 左缩进对齐上方那一行的标题（卡内 16 + 图标 24 + 间距 12 = 52dp），
     * 让它读起来像是那一行的补充，而不是新的一条设置。
     */
    private fun hintRow(parent: LinearLayout, text: String) {
        parent.addView(
            labelPx(text, sp(R.dimen.text_footnote), R.color.text_secondary).apply {
                setPadding(
                    dimen(R.dimen.card_padding_h) + dimen(R.dimen.icon_size) + dimen(R.dimen.space_12),
                    0, dimen(R.dimen.card_padding_h), dimen(R.dimen.space_12)
                )
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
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
            IosMotion.pressable(this)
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

    /** iOS 导航栏：左「‹」+ 居中中等字重标题（17sp = text_headline，与其它页顶栏同一档）。 */
    private fun navBar(title: String, onBack: (() -> Unit)?): FrameLayout {
        val bar = FrameLayout(this)
        bar.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dimen(R.dimen.bar_height)
        )
        if (onBack != null) {
            val back = labelPx(getString(R.string.action_back), sp(R.dimen.text_headline), R.color.brand).apply {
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
        val titleView = labelPx(title, sp(R.dimen.text_headline), R.color.text_primary).apply {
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
        /*
         * 换页之前先给「正要被盖住的那一页」留一张截图做拖动底衬：进入下一级时压栈，
         * 返回上一级时出栈（那一级自己就是新页面了，它的上一级的图还在栈里）。
         * 首帧（pageScroll 还是 null）没有上一页可截，跳过。
         */
        if (nextPageFromRight && pageHistory.isNotEmpty() && pageScroll != null) {
            captureBackdrop()?.let { pageBackdrops.addLast(it) }
        } else if (!nextPageFromRight && pageBackdrops.isNotEmpty()) {
            // 只出栈、不 recycle：底衬 ImageView 可能这一刻还引用着这张图，
            // 回收后再画一帧就会抛「Canvas: trying to use a recycled bitmap」；
            // 引用断开后交给 GC 回收即可（API 26+ 位图内存在 native heap，GC 会释放）。
            pageBackdrops.removeLast()
        }
        pageAnimators.forEach { it.cancel() }
        pageAnimators.clear()        // 折叠动画也要停：它改的是旧页面里的行，换页后继续跑只会把上一页的高度改坏。
        cardColorFoldAnimator?.cancel()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(root, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        setContentView(scroll)
        pageScroll = scroll
        Insets.applyVertical(root)
        /*
         * 页内转场：整页横向滑入 6% 屏宽 + 180ms。
         *
         * 这里刻意不再做 alpha 0 → 1：setPage 是「先扔掉旧页、再装新页」，淡入意味着中间必然
         * 有一帧整屏只剩底色，返回时看起来就是「闪一下」（真机抓帧：新页透明度约 0.15 的鬼影帧）。
         * 只动位置、不动透明度，屏幕上始终有画好的内容，观感才接近 iOS 的「上一页原位待着，
         * 上层页滑走」。方向由 nextPageFromRight 决定：进入二级页从右、返回从左。
         */
        val dx = if (suppressPageAnim) 0f else
            resources.displayMetrics.widthPixels * 0.06f * (if (nextPageFromRight) 1f else -1f)
        val animate = suppressPageAnim.not()
        suppressPageAnim = false
        nextPageFromRight = true
        root.translationX = dx
        if (animate) {
            ObjectAnimator.ofFloat(root, View.TRANSLATION_X, dx, 0f).apply {
                duration = PAGE_ANIM_MS
                interpolator = PAGE_EASE
                start()
                pageAnimators += this
            }
        }
        /*
         * 底衬：页内还有上一级时贴上一页的截图，拖动露出的就是上一页本身（iOS 的观感）；
         * 截图没拿到（理论上只有极端内存情况）就退回纯页面底色，宁可是底色，也不能露出
         * 半透明窗口外层的卡片详情——松手再跳回页内上一级会闪一下。栈底时清空底衬，
         * 这时露出外层真正的上一页才是对的。
         */
        val backdrop = pageBackdrops.lastOrNull()
        if (backdrop != null) {
            com.lighttodo.app.ui.IosBackGesture.setBackdrop(this, backdrop)
        } else {
            com.lighttodo.app.ui.IosBackGesture.setOpaqueBehind(this, pageHistory.isNotEmpty())
        }
    }

    /**
     * 把当前窗口画成一张位图（含状态栏 / 底部手势区，统一先铺页面底色）。
     *
     * 画 decorView 而不是内容视图：页面内容自带系统栏内边距，直接截内容会错位；
     * 窗口主题是半透明的，decor 自身没有底色，所以先 drawColor 铺一层 bg_page。
     */
    private fun captureBackdrop(): Bitmap? {
        val decor = window?.decorView ?: return null
        val width = decor.width
        val height = decor.height
        if (width <= 0 || height <= 0) return null
        /*
         * 截图时把内容临时摆回原位：上一步的 180ms 滑入可能还没跑完（translationX 最多 6% 屏宽），
         * 带偏移截下来的图会在拖动时整体偏一截。画完立刻还原，不影响正在进行的动画。
         */
        val content = findViewById<View>(android.R.id.content)
        val shift = content?.translationX ?: 0f
        content?.translationX = 0f
        return try {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(getColor(R.color.bg_page))
            decor.draw(canvas)
            bitmap
        } catch (error: Throwable) {
            // 截图只是观感优化，失败就退到底色兜底，不能让换页崩掉
            AppLog.w("LightTodoSettings", "captureBackdrop failed: ${error.message}")
            null
        } finally {
            content?.translationX = shift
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
            cornerRadius = dimen(R.dimen.radius_large).toFloat()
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

    /**
     * 一栏能排行的高度（px)：与桌面卡片同一份口径 —— CardMetrics 量卡片尺寸与标题行，
     * CardBoundary 扣掉固定开销。预览不再自己抄一遍「8dp + 字号×1.1」的估算，
     * 于是「预览里看得见的行数」和「桌面上看得见的行数」由同一行代码决定。
     *
     * 返回的是「行带」而不是容器高度：previewRowHeightPx 里已经含了一行的上下内边距，
     * 累加行高时拿容器高度会多算一圈，预览就会比桌面多显一行。
     */
    private fun previewBandPx(): Int {
        val (width, height) = previewMeasureSizePx()
        // 双栏预览画的是「半张卡宽」的那一栏，与卡片侧的左栏语义相同。
        val column = if (config.dual) 0 else CardStyle.PREVIEW_CLASSIC
        return CardMetrics.measureSize(this, config, column, width, height)?.rowBandPx ?: 0
    }

    /**
     * 列表容器的高度（px）：桌面卡片 setViewLayoutHeight 下发的就是它，恒由卡片尺寸决定，
     * 与「铺了几行、勾没勾选」无关。
     */
    private fun previewContainerPx(): Int {
        val pad = previewPad(if (config.dual) 0 else CardStyle.PREVIEW_CLASSIC)
        return previewBandPx() + dp(pad.rowsTop)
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
    private fun previewRowHeightPx(): Int {
        // 行高 = max(文字盒子, 圆圈) + 行距滑块。圆圈换成自绘位图后，小字号时它会比文字高
        // （直径下限 12dp），口径必须跟着取大值，否则预览会比桌面多放一行。
        val textRow = previewLineHeightPx() + dimen(R.dimen.space_2) * 2
        val circleRow = previewCircleDiameterPx()
        return textRow.coerceAtLeast(circleRow) + dp(config.rowSpacingDp / 2) * 2
    }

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
            .fitRows(previewBandPx(), List(CardStyle.PREVIEW_MAX_ROWS) { rowPx })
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
        return ((previewBandPx() - rowPadPx).coerceAtLeast(linePx) / linePx)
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

    /**
     * 空状态那一行：与桌面 setEmptyView 挂上去的 TextView 逐项对齐。
     *
     * 经典卡片（widget_card.xml / widget_card_notitle.xml 的 empty_text）：文案
     * 「暂无待办，点这里添加」、内边距 8/2/8、颜色 = 文字色；**字号取布局默认值**（WidgetRenderer
     * 对这份没有下发 setTextViewTextSize），所以这里也不设字号 —— 设成 config.fontSizeSp
     * 反而和桌面不一样。includeFontPadding 同样保持默认（桌面那份没有关）。
     * 双栏卡片（widget_dual.xml 的 empty_left / empty_right）：文案「点这里添加」、
     * 内边距 10/6/6、颜色 = 已完成色（不是文字色）、字号由 WidgetRenderer 下发为 DIP。
     */
    private fun previewEmpty(column: Int): TextView {
        val classic = column == CardStyle.PREVIEW_CLASSIC
        return TextView(this).apply {
            setText(if (classic) R.string.widget_empty else R.string.widget_empty_add)
            setTextColor(if (classic) previewColors.text else previewColors.done)
            if (classic) {
                setPadding(
                    dp(CardStyle.EMPTY_START_PADDING_DP),
                    dp(CardStyle.EMPTY_TOP_PADDING_DP),
                    dp(CardStyle.EMPTY_END_PADDING_DP),
                    0
                )
            } else {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, config.fontSizeSp.toFloat())
                setPadding(
                    dp(CardStyle.DUAL_EMPTY_START_PADDING_DP),
                    dp(CardStyle.DUAL_EMPTY_TOP_PADDING_DP),
                    dp(CardStyle.DUAL_EMPTY_END_PADDING_DP),
                    0
                )
            }
            // 与 labelDp 同一处理：桌面那边（RemoteViews 在 Launcher 进程里 inflate）不把 CJK
            // 回退字体的行距算进行高，开着会让预览这行字比桌面低几像素。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                isFallbackLineSpacing = false
            }
        }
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
        // 空状态：桌面用 setEmptyView 把空状态挂到列表上（经典 empty_text、双栏 empty_left /
        // empty_right），列表为空时卡片上就只有这一行字。预览没有 ListView，这里照它的
        // 文案、颜色、字号、内边距画同一行；不补任何占位行 —— 预览里多一条，桌面上就少一条。
        if (rows.isEmpty()) {
            col.addView(
                previewEmpty(column),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            return col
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
        // 行带决定铺几行，容器高度恒等于卡片侧下发的值：两者分开，勾选/增删都不会让容器变。
        val bandPx = previewBandPx()
        val containerPx = previewContainerPx()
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
            if (shown > 0 && used + h > bandPx) break
            used += h
            shown++
            list.addView(view)
        }
        AppLog.i(
            "LightTodoPreview",
            "col=$column title=${if (config.showTitle || config.dual) 1 else 0} W=${previewCardSizePx()} " +
                "rowW=${rowWidthPx} band=${bandPx} container=${containerPx} used=${used} shown=${shown}/${rows.size} " +
                "lineH=${previewLineHeightPx()} maxLines=${maxTitleLines} rowSpacing=${config.rowSpacingDp}"
        )
        // 容器高度恒等于卡片侧 setViewLayoutHeight 下发的值，与「铺了几行」无关：
        // 桌面上装不下的整条交给列表滚动，预览的高度也必须恒定 —— 旧实现按内容算，
        // 预览高度会随勾选跳动，正是桌面上「勾选完成后容器缩一截」那个缺陷的镜像。
        list.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            containerPx.coerceAtLeast(0)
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
        // 圆圈与卡片同一份绘制代码（CircleMark），不再用 ○ / ● 字形：字形墨迹会超出度量框，
        // 预览里看着正常，桌面那边行高钉死后底弧就被切掉。位图尺寸写进 LayoutParams，
        // 行高按它算（previewRowHeightPx），与桌面量出来的行高同一口径。
        val circlePx = previewCircleDiameterPx()
        val circleEndPx = dp(CardStyle.CIRCLE_PADDING_END_DP)
        addView(
            android.widget.ImageView(this@WidgetSettingsActivity).apply {
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                setImageBitmap(
                    CircleMark.bitmap(
                        circlePx,
                        CircleMark.strokePx(resources.displayMetrics.density),
                        color,
                        row.done,
                        resources.displayMetrics.densityDpi
                    )
                )
                setPadding(0, 0, circleEndPx, 0)
            },
            // 视图宽度 = 圆环直径 + 右间距：padding 会吃掉可绘制区域，若宽度只给 diameter，
            // FIT_CENTER 会把圆环缩成直径 − 6dp，和卡片上的圈对不上。
            LinearLayout.LayoutParams(circlePx + circleEndPx, circlePx)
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
        // 行尾铃铛：与详情页、桌面卡片同一套颜色判定（蓝/红/灰），只画图标不写时间。
        // 与 TodoWidgetService.alarmFits 同一判据：宽度不够就整条不画。
        if (row.tone != AlarmTone.NONE && previewAlarmFits(column)) {
            val toneColor = when (row.tone) {
                AlarmTone.SOON -> previewColors.overdue
                AlarmTone.PAST -> previewColors.done
                else -> previewColors.brand
            }
            val dm = resources.displayMetrics
            val iconPx = AlarmMark.sizePx(config.fontSizeSp.toFloat(), dm.density)
            addView(
                ImageView(this@WidgetSettingsActivity).apply {
                    setImageBitmap(AlarmMark.bitmap(this@WidgetSettingsActivity, iconPx, toneColor, dm.densityDpi))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    // 与 widget_row.xml 的 alarm 一致：paddingStart 4dp、paddingTop 2dp
                    setPadding(dp(CardStyle.ALARM_PADDING_START_DP), dimen(R.dimen.space_2), 0, 0)
                }
            )
        }
    }

    /**
     * 预览这一列要不要画行尾铃铛 —— 与 TodoWidgetService.alarmFits 同一个判据：
     * 图标宽度 + 左内边距之外，还必须给正文留出行宽的 55%，否则这一列整条铃铛都不显示。
     *
     * 判据里用到的每一项都与卡片侧一一对应（行宽、圆圈宽、圆圈右间距、图标边长、左内边距），
     * 不自造系数；否则预览与桌面在「放不放得下」上会给出不同答案。
     */
    private fun previewAlarmFits(column: Int): Boolean {
        val rowWidthPx = previewRowWidthPx(column)
        // 与卡片同一把尺子：圆圈直径与铃铛边长都取自绘位图的像素尺寸。
        val circlePx = previewCircleDiameterPx()
        // 与 TodoWidgetService.fitViewport 的 labelWidth 同一算法（减去圆圈与圆圈右间距）
        val labelWidthPx = (rowWidthPx - circlePx - dp(CardStyle.CIRCLE_PADDING_END_DP)).coerceAtLeast(dp(24))
        val iconPx = AlarmMark.sizePx(config.fontSizeSp.toFloat(), resources.displayMetrics.density)
        val width = iconPx + dp(CardStyle.ALARM_PADDING_START_DP)
        return labelWidthPx - width >= (labelWidthPx * 0.45f).toInt()
    }

    /**
     * 预览数据：与桌面卡片同一个数据源、同一套过滤与排序，所以「显示已完成 / 已完成沉底 /
     * 排序 / 双栏归属」在预览里看到的和桌面上完全一致。
     *
     * 卡片没有待办时返回空表：这时桌面上是 setEmptyView 挂出来的那句空状态，预览由
     * [previewEmpty] 照着画一份。这里不再退回内置样例行 —— 那会让预览凭空多出几条桌面上
     * 根本不存在的待办，和「预览等于桌面」直接冲突。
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
        return sorted.take(previewMaxRows()).map { item ->
            // 颜色判定与卡片详情页同一个函数：预览看到的铃铛颜色就是桌面上的颜色。
            PreviewRow(item.title, item.done, ReminderTone.of(item.reminder, item.done))
        }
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

    /** 圆圈直径（px）：与卡片侧 CircleMark.diameterPx 同一个公式，预览与桌面不会分叉。 */
    private fun previewCircleDiameterPx(): Int =
        CircleMark.diameterPx(config.fontSizeSp.toFloat(), resources.displayMetrics.density)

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

    /** 预览行：标题 + 是否完成 + 行尾铃铛三态（NONE = 无提醒或已完成）。 */
    private data class PreviewRow(
        val title: String,
        val done: Boolean,
        val tone: AlarmTone
    )

    companion object {
        const val EXTRA_WIDGET_ID = "widget_id"

        // 预览档位、行数上限、可用高度系数与兜底卡片尺寸都由 CardStyle 统一：
        // 桌面真实渲染（WidgetRenderer）、卡片内测量（TodoWidgetService）与应用内预览三处共用同一份数值，
        // 原先分散在这里的 PREVIEW_* / DEFAULT_PREVIEW_* 常量已删除。

        /** 页内导航转场的时长与缓动，统一在 [IosMotion]。 */
        private const val PAGE_ANIM_MS = IosMotion.PAGE_MS

        private val PAGE_EASE = IosMotion.EASE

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


