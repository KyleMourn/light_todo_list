# 流体云（Live Updates）上岛实测结论 — CPH2747 / ColorOS 16

设备：OnePlus CPH2747，`ro.build.version.sdk_full=36.0`（Android 16 GA），ColorOS 16。
测量时间：2026-11-30 21:55 – 23:57。应用：`com.lighttodo.app`（轻待办），提醒通知 id 形如 `116003600`。

## 一句话结论

在这台机器上，让提醒通知「上岛」的唯一开关是 extras 里的 **`android.requestPromotedOngoing=true`**；
网上流传的「Android 16 GA 只认 `android.colorized`」在 ColorOS 16 上**不成立**——下发 `colorized=true` 会让提升标记整条消失。

## 实验 1：两种 extras 的对照（同一台机器，同一应用）

| | 下发 requestPromotedOngoing | 下发 colorized=true |
|---|---|---|
| `NotificationRecord` flags | `ONGOING_EVENT\|PROMOTED_ONGOING` | 只剩 `ONGOING_EVENT` |
| SystemUI `LiveAlertModel` | 有条目（`sourceType: SOURCE_NOTIFICATION`、`liveDuration: true`、`capsuleTimeOut: 300000`、`entranceType: ENTRY_STATUS_BAR` / `ENTRY_NOTIFICATION`） | 查无此条（只剩 `com.oplus.battery` 的 SOURCE_SEEDLING 条目） |
| 状态栏胶囊 | 稳定存在（蓝圆 ✓ + 标题） | 完全不出现 |

- colorized 版证据：`artifacts/shot/mosaic_c1.png`（23:54 到点后 t+2/6/12/25/45/90/150/240 秒共 8 帧），
  其中 t+25 起 `dumpsys notification` 里能看到 `android.colorized=Boolean (true)`，但状态栏中央始终只有充电功率胶囊。
- requestPromotedOngoing 版证据：`artifacts/shot/mosaic_bars.png`、`mosaic_chg.png`、`mosaic_w8.png`
  （23:16 / 23:17 / 23:36–23:45 连续 25 帧），胶囊在每一帧都在，文字在横向滚动。
- 反直觉点：`Build.VERSION.SDK_INT` 在某厂商 ROM 上并不等于「提升模型的版本」。本机 framework.jar 里就有
  `setRequestPromotedOngoing` 方法，反射探测返回 true —— **方法存在性不能当作模型判据**。

## 实验 2：胶囊槽位不冲突

`dumpsys battery unplug` / `reset` 前后各截一帧（`artifacts/shot/mosaic_chg.png`，23:16–23:17）：
拔电时充电功率胶囊消失，**我们的胶囊原位不动**；恢复充电后两者并存。
→ 状态栏中央不是「先到先得」的独占槽位，充电胶囊不会把我们的胶囊挤掉。
（之前看到的「充电时我们的胶囊不见了」是因果倒置：真正的原因是当时下发的是 colorized。）

## 实验 3：胶囊文字——短文本 vs 长标题

- 长标题：系统把文字做成**横向滚动跑马灯**，单帧截图只能看到滚动动画的某一相位（「题用来测试」/「会被裁掉的问」/「是一条非常长」），
  看起来像乱码，其实是同一句话在滚动；滚动期间胶囊会间歇性看不见。
- 短文本：`shortCriticalText(title)` 裁到 7 字加「…」（`dumpsys notification` 里可见 `android.shortCriticalText=String (这是一条非常长…)`），
  胶囊在 9 分钟 / 25 帧连续采样里每帧都在、文字稳定（`artifacts/shot/mosaic_w8.png`）。
→ 长标题滚动是「看不见」的主要来源之一，短文本能让胶囊更稳定可见。

## 复现命令

```bash
# 触发一次到点提醒并密集采样状态栏（改 prefs -> run-as 推入 -> am start 重排闹钟 -> 到点采样）
python tools/chip_probe.py --install 45 c1        # 采样 t+2..t+240 秒
python tools/chip_probe2.py 45 d1 7               # 7 分钟内每 20 秒一帧，中途切换充电状态
python tools/mk_mosaic.py artifacts/shot/out.png artifacts/shot/<tag>_*_bar.png   # 拼图
```

## 陷阱清单（下次别踩）

1. **重排闹钟不能用 `am broadcast`**：`ReminderReceiver` 是 `exported=false`，从 shell（uid 2000）发的广播会在
   enqueue 阶段被 ActivityManager 以 `not exported from uid` 丢掉，而 `am` 仍然打印 `Broadcast completed: result=0`。
   用 `am start -n com.lighttodo.app/.MainActivity`，并断言 `dumpsys alarm` 里的 `origWhen` 等于目标时刻。
2. `dumpsys notification` 的 `StatusBarNotification` 行上**没有** `when=`，判新旧要用通知 id 集合与 baseline 对比。
3. `showPrimaryOngoingActivityChip` 一直是 `false` 却真有胶囊 → 判胶囊只能靠裁状态栏截图。
4. `dumpsys activity service com.android.systemui` 的输出是**按 section 重复**的，取某个字段要取最后一次匹配。

## 实验 4：最终版（只下发 requestPromotedOngoing）与充电状态对照

装最终版 APK（sha256 `f12e6d395e82…`，5828981 bytes，已删掉 colorized 分支）后，00:25:02 触发一次提醒，
00:25–00:31 每 20 秒一帧共 18 帧（`artifacts/shot/mosaic_d1.png`，完整日志 `artifacts/shot/d1_log.txt`），
期间在第 78 秒 `dumpsys battery unplug`、第 184 秒 `dumpsys battery reset`、第 302 秒再次 unplug：

- 18 帧里每一帧 `flags=ONGOING_EVENT|PROMOTED_ONGOING`、`live=yes`；
- 触发后从第 1 帧起胶囊一直可见，**拔电与恢复充电都不影响**（00:26 充电中在、00:28 拔电后在、00:30 再次拔电后仍在）。
- 触发前的那一帧（00:24）只有充电功率胶囊，没有我们的胶囊 —— 与「只有提升标记才上岛」一致。

## 仍然未知

- 「36.1 / Android 17 上是什么模型」没有设备可测，本机只有 36.0；按本机结论一律下发 `requestPromotedOngoing` 即可。
- 早期一次短文本运行（23:25:46 起，前 3 分钟 6 帧）没看到胶囊，而 9 分钟后开始的 25 帧又全都在；
  同一版本同一 extras，原因未查明（疑似系统在该时间段内没把胶囊排上，而非 extras 问题）。
- `capsuleTimeOut: 300000`（5 分钟）并非硬上限：23:25:46 发的通知，胶囊到 23:45:17 仍可见（≥19 分钟）。
