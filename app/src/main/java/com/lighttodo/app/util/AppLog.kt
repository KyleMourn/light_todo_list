package com.lighttodo.app.util

import android.util.Log
import com.lighttodo.app.BuildConfig

/**
 * 全项目唯一的日志出口：每一行日志都先过 BuildConfig.DEBUG 这道门。
 *
 * 为什么要门控：release 包的 logcat 不私密，任何拿到设备的人（或一条 adb 命令）都能读，
 * 而卡片/提醒里打的这些行带着用户待办的标题与 id。debug 构建才应该输出它们。
 *
 * 为什么用 BuildConfig.DEBUG 而不是运行时读 ApplicationInfo.FLAG_DEBUGGABLE：
 * BuildConfig.DEBUG 是编译期常量，R8 在 release 里会把整个 if 连同实参求值一起删掉
 * （字符串拼接也不会留下），调用点零开销；运行时标志做不到。
 *
 * 用法与系统日志 API 完全一致：调用点只换对象，tag 与消息文本原样不动。
 */
object AppLog {

    fun d(tag: String, msg: String) {
        if (BuildConfig.DEBUG) Log.d(tag, msg)
    }

    fun i(tag: String, msg: String) {
        if (BuildConfig.DEBUG) Log.i(tag, msg)
    }

    fun w(tag: String, msg: String) {
        if (BuildConfig.DEBUG) Log.w(tag, msg)
    }

    /** 带异常的重载：原来 `Log.w(TAG, msg, it)` 的调用点直接换成 AppLog.w 即可。 */
    fun w(tag: String, msg: String, tr: Throwable) {
        if (BuildConfig.DEBUG) Log.w(tag, msg, tr)
    }

    fun e(tag: String, msg: String) {
        if (BuildConfig.DEBUG) Log.e(tag, msg)
    }

    fun e(tag: String, msg: String, tr: Throwable) {
        if (BuildConfig.DEBUG) Log.e(tag, msg, tr)
    }
}
