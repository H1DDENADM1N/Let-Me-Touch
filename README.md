# Let-Me-Touch

[简体中文](README.md) | [English](README_en.md)

**按 App 精确放行「被遮挡」的触摸事件** —— 一个 LSPosed 模块，用来绕过 `FLAG_WINDOW_IS_OBSCURED` 造成的点击失效。

> ⚠️ **这是关闭安全防护的模块。** 它会让所选 App 无法识别点击是否来自恶意悬浮窗。请只对你信任的 App 开启，详见 [安全与风险](#安全与风险)。

| 下载 / 发布 | 链接 |
| --- | --- |
| LSPosed 模块页 | https://modules.lsposed.org/module/io.github.h1ddenadm1n.letmetouch |
| 全部版本 / Releases | https://github.com/Xposed-Modules-Repo/io.github.h1ddenadm1n.letmetouch/releases |
| 源码 | https://github.com/H1DDENADM1N/Let-Me-Touch |

---

## 目录

- [它解决什么问题](#它解决什么问题)
- [工作原理](#工作原理)
- [安装与使用](#安装与使用)
- [两种放行模式](#两种放行模式)
- [验证矩阵](#验证矩阵)
- [日志](#日志)
- [构建](#构建)
- [项目结构](#项目结构)
- [安全与风险](#安全与风险)
- [已知限制](#已知限制)
- [许可](#许可)

---

## 它解决什么问题

Android 从 API 11 起给 `View` 提供了 `filterTouchesWhenObscured`：当触摸点上方存在**另一个 UID 的可见窗口**时，系统会给 `MotionEvent` 打上 `FLAG_WINDOW_IS_OBSCURED`，而开启该保护的 App 会直接丢弃这个事件。

对用户来说，表现就是一句话：

> 屏幕上有悬浮窗（歌词、翻译、录屏控件、悬浮球……）时，某个 App **点哪都没反应**，关掉悬浮窗立刻恢复。

这不是系统丢事件，也不是悬浮窗抢了触摸 —— 是 App 自己把事件扔了。Let-Me-Touch 在**你勾选的那些 App 进程内**让这个过滤决策失效。

| 条件 | 结果 |
| --- | --- |
| 悬浮窗开启 + App 未勾选 | 点不动（保持原样） |
| 悬浮窗开启 + App 已勾选 + 模块开启 | 正常点击 |
| 悬浮窗关闭 | 正常点击（与模块无关） |

---

## 工作原理

### 事件链

```mermaid
flowchart TD
    A[用户触摸屏幕] --> B{触摸点上方有其他 UID 的可见窗口?}
    B -- 否 --> C[事件干净送达, 点击生效]
    B -- 是 --> D[InputDispatcher 给 MotionEvent 打 FLAG_WINDOW_IS_OBSCURED]
    D --> E[View.dispatchTouchEvent 调用 onFilterTouchEventForSecurity]
    E --> F{目标 View 开启了 filterTouchesWhenObscured?}
    F -- 否 --> C
    F -- 是 --> G[返回 false, 事件被丢弃, 界面无反应]
```

真正做判断的是 **App 进程内**的 `View.onFilterTouchEventForSecurity()`：

```java
public boolean onFilterTouchEventForSecurity(MotionEvent event) {
    if ((mViewFlags & FILTER_TOUCHES_WHEN_OBSCURED) != 0
            && (event.getFlags() & MotionEvent.FLAG_WINDOW_IS_OBSCURED) != 0) {
        return false; // 丢弃事件
    }
    return true;
}
```

所以模块不需要碰 `system_server`，也不需要改系统标志 —— 只要在这个方法上让返回值变成 `true`。

### 两个标志不能混淆

| 标志 | 归属 | 含义 | 谁能改 |
| --- | --- | --- | --- |
| `WINDOW_IS_OBSCURED` | Window / TouchState | 窗口被上层窗口覆盖（遮挡判定） | `InputDispatcher`，模块**不碰** |
| `FLAG_WINDOW_IS_OBSCURED` | `MotionEvent` | 事件穿过了被遮挡区域 | 由 `View` 的过滤逻辑消费 |

`FLAG_NOT_TOUCHABLE` 只影响「谁接收触摸」，**不参与遮挡判定**。悬浮窗即使完全不接收触摸，仍会让下层窗口被标记为被遮挡 —— 这正是本模块存在的前提。

### 为什么调 alpha 没用

`InputManager.maximumObscuringOpacityForTouch`（AOSP 默认 0.8）决定系统是否**阻断**穿过悬浮窗的触摸；而 `WINDOW_IS_OBSCURED` 的置位与 alpha 无关 —— 只要窗口可见、跨 UID、非 trusted、覆盖触点就置位。所以把悬浮窗调得更透，只会让「点不动」变成「连事件都到不了」，问题依旧。

> 顺带一提：`WINDOW_IS_PARTIALLY_OBSCURED` 不会被这个过滤拦截，这也是很多 App 改用「紧凑悬浮窗」就能修好的原因。

---

## 安装与使用

**环境要求**：LSPosed（libxposed API 102）、Android 8.1+（minSdk 27）。

1. 安装 APK，在 LSPosed 中**启用模块**。
2. 打开 Let-Me-Touch，先读一遍首屏的安全警告。
3. 打开「启用模块」总开关（默认关闭）。
4. 在应用列表里勾选需要放行的 App。
5. 点「同步已选应用到 LSPosed 作用域」，在 LSPosed 弹窗中确认。
6. **重启被勾选的目标 App**（新勾选的应用需要重新走一次 `onPackageReady` 才会注入）。

之后：

- 改总开关、增删白名单、切换模式 —— **约 2 秒内生效**，不用重启目标 App。
- 作用域变更（第一次把某个 App 加进 LSPosed 作用域）—— **必须重启该 App**。

---

## 两种放行模式

| 模式 | Hook 点 | 效果 | 建议 |
| --- | --- | --- | --- |
| **Precise**（默认） | `View.onFilterTouchEventForSecurity(MotionEvent)` → `true` | 只让框架的过滤决策失效，`MotionEvent` 的标志保持真实 | 日常使用 |
| **Compat**（实验性） | `MotionEvent.getFlags()` → 抹掉 `FLAG_WINDOW_IS_OBSCURED` 和 `FLAG_WINDOW_IS_PARTIALLY_OBSCURED` (Android 10+) | 连 App 自己读 flags 的二次判断也一并绕过 | 仅当 Precise 无效时排查用 |

- Precise 的侵入性最低：App 内部若还有自己的安全检查（读 `getFlags()`），仍然能看到真实值。
- Compat 影响面更大：进程内所有 `getFlags()` 调用都受影响，可能导致 App 的其他安全逻辑误判。所以默认不启用，UI 里明确标注「实验性」。
- 两个 Hook 都会在启动时安装，每次调用时按当前模式二选一，所以**切换模式不需要重启**。

还有一个方案是 Hook `View.setFilterTouchesWhenObscured(boolean)` 强制 `false`。**没有采用**：XML 里的 `android:filterTouchesWhenObscured` 走的是 `setFlags()`，这个 Hook 覆盖不全。

---

## 验证矩阵

配套的验证载体是 [`tester/`](tester/)（ObscureTester），它只做一件事：制造一个满足遮挡判定条件的全屏悬浮窗。**验证 APK 只在源码仓库 Release 分发，不进 LSPosed 模块仓库。**

### 基线复现（不装模块）

1. 安装 ObscureTester，授予悬浮窗权限。
2. 点「开启悬浮窗」（`MATCH_PARENT` + `TYPE_APPLICATION_OVERLAY` + `FLAG_NOT_TOUCHABLE` + `alpha=0.8`）。
3. 打开 GitHub，点任意条目 → 预期**无反应**。
4. 打开系统设置，点任意条目 → 预期**正常**（对照：设置没有开启该保护）。
5. `adb shell dumpsys input` 中确认 GitHub 窗口的 TouchState 带 `WINDOW_IS_OBSCURED`。

### 模块验证

| # | 场景 | 预期 |
| --- | --- | --- |
| 1 | 悬浮窗开 + 勾选 GitHub + 模块开 | 能点击 |
| 2 | 同上，关闭模块总开关 | 恢复「点哪都没反应」 |
| 3 | 同上，把 GitHub 移出白名单 | 恢复「点哪都没反应」 |
| 4 | 系统设置（未勾选）在悬浮窗下点击 | 行为不变，正常跳转 |
| 4b | 拖动 alpha 滑块（≤0.8）重复 1–4 | 行为一致，证明与 alpha 无关 |
| 5 | 勾选 GitHub 后不重启 App | 提示需重启，Hook 未生效 |
| 6 | 重启手机 | Hook 仍生效，配置保留 |
| 7 | 切换 Precise / Compat 各跑一遍场景 1 | 两者都能点；Compat 无崩溃 |
| 8 | 长按、滑动列表、快速连点 | 无卡顿、无重复点击、无 ANR |
| 9 | 目标 App 卸载 / 重装 | 配置残留不导致异常 |
| 10 | `adb logcat -s LMT` | 有放行计数；关掉详细日志后无刷屏 |

> alpha > 0.8 时，系统会直接阻断穿过悬浮窗的触摸（`maximumObscuringOpacityForTouch`），此时「点不动」与模块无关。ObscureTester 会在滑块越过 0.8 时给出提示。

附加静态验证：`dumpsys input` 里 TouchState **仍然是** `WINDOW_IS_OBSCURED` —— 模块只改 App 内的决策，不改系统标志。

---

## 日志

```bash
adb logcat -s LMT
```

| 日志 | 含义 |
| --- | --- |
| `loaded in <process>, system_server=false` | 模块在进程中被加载 |
| `skip <pkg> (module off or app not selected)` | 在作用域内但未勾选/未开启，未注入 |
| `hooks installed for <pkg> (filter=true, flags=true), mode=precise` | Hook 安装成功 |
| `precise bypass action=1 count=42` | 放行了第 42 个被遮挡事件（需开详细日志） |
| `View#onFilterTouchEventForSecurity unavailable` | 目标 ROM 的方法签名异常，Precise 不可用 |

`count` 只在开启「详细日志」时输出，关闭后不会刷屏。

---

## 构建

```bash
./gradlew.bat :app:assembleRelease :app:lintRelease      # 模块
cd tester && ./gradlew.bat :app:assembleDebug            # 验证 APK
```

| 项 | 值 |
| --- | --- |
| applicationId | `io.github.h1ddenadm1n.letmetouch` |
| namespace | `com.letmetouch` |
| minSdk / targetSdk / compileSdk | 27 / 36 / 37 |
| JDK / AGP / Gradle | 17+ / 9.5.3 / 9.6.0 |
| libxposed | `api:102.0.0`（compileOnly）+ `service:102.0.0`（打包） |

Release 走 R8（`minifyEnabled` + `shrinkResources`），`proguard-rules.pro` 里 keep 了 `com.letmetouch.ModuleMain` 与 libxposed 入口。

签名：把 `keystore.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`）放在仓库根目录，`assembleRelease` 会自动签名；该文件与 `*.jks` 已 gitignore，**绝不入库**。没有该文件时产出的是 `app-release-unsigned.apk`。

---

## 项目结构

```
Let-Me-Touch/
├── app/src/main/java/com/letmetouch/
│   ├── ModuleMain.java          # libxposed 入口：onModuleLoaded / onPackageReady
│   ├── TouchHooks.java          # 核心：安装 Precise / Compat 两套 Hook + 配置看门狗
│   ├── HookConfig.java          # 目标进程内的配置快照（volatile，2s 刷新）
│   ├── ModuleConfig.java        # 键常量、默认值、本地读写
│   ├── ConfigPublisher.java     # XposedService 绑定、远端偏好、requestScope
│   ├── RemoteConfigStore.java   # 远端 properties 文件读写
│   ├── Reflect.java             # 反射工具
│   ├── AppInfo.java             # 应用列表项
│   └── MainActivity.java        # 配置界面
├── app/src/main/resources/META-INF/xposed/
│   ├── module.prop              # minApiVersion=102, staticScope=false
│   ├── java_init.list           # com.letmetouch.ModuleMain
│   └── scope.list               # 空：动态作用域
└── tester/                      # ObscureTester 验证 APK（独立 gradle 工程）
```

配置项（`PREFS = let_me_touch`，远端文件 `let_me_touch.properties`）：

| 键 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `enabled` | boolean | `false` | 总开关 |
| `mode` | int | `0` | 0 = Precise，1 = Compat |
| `packages` | Set&lt;String&gt; | 空 | 目标包名白名单 |
| `verbose_log` | boolean | `false` | 每次放行都打日志 |

---

## 安全与风险

1. **这个模块的作用就是关掉一层安全防护。** `filterTouchesWhenObscured` 是防点击劫持（tapjacking）的最后一道 App 侧防线。绕过它意味着：恶意悬浮窗覆盖你的界面时，目标 App 无法辨别点击真伪，可能被诱导完成授权、转账、删除。
2. 每个勾选的 App 都由你自己负责。模块**默认关闭、白名单为空**。
3. 不建议对银行、支付、密码管理器类 App 开启。
4. Compat 模式影响面更大，可能导致目标 App 的其他安全逻辑误判，标为实验性。
5. 模块**不收集、不上传任何数据，没有网络权限**，配置只存在本机。
6. 上游修复优先：如果问题来自某个 App 的全屏悬浮窗，先建议它收紧窗口（改成紧凑尺寸就不会触发 `WINDOW_IS_OBSCURED`），本模块只是兼容层。

---

## 已知限制

- **新勾选的 App 必须重启**：Hook 在 `onPackageReady` 时安装，进程已在运行就不会重新注入。UI 里有提示。
- **只覆盖 Java 层**：`MotionEvent` 的标志在 native 层读不到 Hook 后的值，若 App 在 native 里判断，Compat 模式无效。
- **自定义 `onFilterTouchEventForSecurity` 的子类**：Hook 的是 `View` 基类实现，子类自己的逻辑仍会先执行（通常最终会调 `super`）。
- **一个 App 一个进程组**：多进程 App 的每个进程各自安装 Hook，`logcat` 会看到多条 `hooks installed`。
- 模块不修改系统状态，所以 `dumpsys input` 里的标志不会变化 —— 这是设计如此，不是 Bug。

---

## 许可

Apache License 2.0，见 [LICENSE](LICENSE)、[NOTICE](NOTICE)。
