# ObscureTester

Let-Me-Touch 的**专用验证载体**：制造一个满足 `WINDOW_IS_OBSCURED` 判定条件的全屏悬浮窗，用来复现「点哪都没反应」，并作为回归测试基准。

> 这是本地验证工具。**验证 APK 随源码仓库 Release 分发，不上架、不进 LSPosed 模块仓库。**

---

## 它做什么

只做一件事：开一个 `MATCH_PARENT` + `FLAG_NOT_TOUCHABLE` + `TYPE_APPLICATION_OVERLAY` 的窗口。

| 遮挡判定条件 | 本 APK 如何满足 |
| --- | --- |
| 窗口可见 | `alpha > 0`，默认 0.8 |
| 来自不同 UID | 与目标 App 包名不同，天然满足 |
| 非 trusted 窗口 | 普通三方应用窗口 |
| 覆盖触摸点 | 全屏（也可切上半屏 / 下半屏） |
| 不拦截触摸 | `FLAG_NOT_TOUCHABLE`，事件穿透到下层 |

关键点：`FLAG_NOT_TOUCHABLE` 与 `WINDOW_IS_OBSCURED` 是两套独立机制 —— 悬浮窗不接收触摸，**不代表**下层窗口不被标记遮挡。这就是要验证的核心现象。

## 控制面板

| 控件 | 作用 | 默认 |
| --- | --- | --- |
| 悬浮窗权限状态 + 授权按钮 | 跳转 `ACTION_MANAGE_OVERLAY_PERMISSION` | 未授权 |
| 开启 / 关闭悬浮窗 | 启动 / 停止前台服务 | 关闭 |
| Alpha 滑块（0.05–1.0） | `LayoutParams.alpha` | 0.8 |
| 覆盖范围 | 全屏 / 上半屏 / 下半屏 | 全屏 |
| 颜色 | 红 / 绿 / 蓝 / 黄（不透明色，透明度只由 alpha 控制） | 红 |
| 打开 GitHub / 系统设置 | 一键切换对照目标 | — |
| 状态文本 | 当前窗口参数、alpha、覆盖范围 | — |

> **alpha > 0.8 时系统会直接阻断触摸**（`maximumObscuringOpacityForTouch`）。此时「点不动」与模块无关，面板会给出提示。

## 使用

```bash
./gradlew.bat :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell appops set io.github.h1ddenadm1n.obscuretester SYSTEM_ALERT_WINDOW allow
```

然后按 `../README.md` 的验证矩阵操作。

日志：

```bash
adb logcat -s ObscureTester
```

## 构建参数

| 项 | 值 |
| --- | --- |
| applicationId | `io.github.h1ddenadm1n.obscuretester` |
| minSdk / targetSdk / compileSdk | 26 / 36 / 37 |
| 签名 | debug 签名，**不要**与其他工程共用 |
| 混淆 | 关闭，便于 logcat 排查 |

只申请 `SYSTEM_ALERT_WINDOW`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS` 四项权限，**无网络权限**。

包可见性用 `<queries>` 精确声明 `com.github.android` 与 `com.android.settings`，因此不需要 `QUERY_ALL_PACKAGES`。
