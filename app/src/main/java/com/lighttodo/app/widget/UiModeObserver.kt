package com.lighttodo.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.lighttodo.app.util.AppLog

/**
 * 系统切深浅色后刷新所有卡片。
 *
 * 为什么必须运行时注册：`ACTION_CONFIGURATION_CHANGED` 从 API 26 起不再发给 manifest 静态注册的
 * 接收器；而 `AppWidgetProvider.onUpdate` 在切深浅色时也不保证被系统调用。没有这段，
 * 卡片会一直停在旧配色，直到用户手动改一次配置或重开桌面。
 *
 * 为什么注册在 Application 而不是 provider 里：provider 的生命周期只有一次 onUpdate，
 * 注册了就没人注销，进程里会越堆越多。Application.onCreate 只跑一次，代价是一个空接收器。
 */
object UiModeObserver {

    private const val TAG = "LightTodoUiMode"

    /** Application 在极少数情况下会被重建（如 crash 后重启进程），用它避免重复注册。 */
    private var registered = false

    fun register(context: Context) {
        if (registered) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // 只做一件事：让所有实例按当前配置重绘一次。渲染侧每次都重新取色，无需额外状态。
                runCatching { WidgetUpdater.updateAll(context) }
                    .onFailure { AppLog.w(TAG, "深浅色切换后刷新卡片失败：" + it.message) }
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // API 33+ 必须显式声明导出性；这里只收系统广播，不导出。
                context.registerReceiver(receiver, IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED), Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED))
            }
            registered = true
        }.onFailure {
            // 注册失败不是致命错：卡片仍会在下次数据变化 / 重开 App 时换色。
            AppLog.w(TAG, "注册深浅色广播失败，卡片需重开 App 才会换色：" + it.message)
        }
    }
}
