package com.lighttodo.app

import android.app.Application
import com.lighttodo.app.widget.UiModeObserver

/**
 * 进程入口，目前只负责注册「系统深浅色变化 → 刷新所有卡片」。
 *
 * 放在这里而不是 Activity：桌面卡片要在 App 没打开时也能跟着系统换色，
 * 而其他组件（provider / service）的生命周期都是按需唤起、用完即走，撑不起常驻监听。
 */
class LightTodoApp : Application() {

    override fun onCreate() {
        super.onCreate()
        UiModeObserver.register(this)
    }
}
