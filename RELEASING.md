# 发布流程

面向 LSPosed 官方模块仓库（`modules.lsposed.org`）的发布清单。

---

## 1. 版本号

- `versionName`：人类可读，如 `1.0`、`1.1`。
- `versionCode`：单调递增，每次发版 +1。
- 改 `app/build.gradle` 里的 `versionCode` / `versionName`，`module.prop` 不需要版本号。

## 2. 本地构建

准备签名文件（**不入库**）。密钥放在仓库外的独立目录，仓库根目录只放指针：

```
C:/Users/user0/Documents/Let-Me-Touch-signing/let-me-touch-release.jks

keystore.properties
    storeFile=C:/Users/user0/Documents/Let-Me-Touch-signing/let-me-touch-release.jks
    storePassword=******
    keyAlias=letmetouch
    keyPassword=******
```

- 密钥参数：PKCS12、RSA 4096、`SHA384withRSA`、有效期 10000 天（至 2054-04-20）。
- 证书 SHA-256：`03:7C:59:77:41:47:69:44:9A:3B:9E:9F:67:8B:06:98:D7:D4:45:D0:A1:29:E4:2A:3E:96:35:0A:89:F2:F5:86`
- **务必备份 `.jks` 与 `keystore.properties`**：换签名后已安装用户无法覆盖升级，只能卸载重装。
- `keystore.properties` 与 `*.jks` 都已 gitignore，绝不入库。

```bash
./gradlew.bat clean :app:assembleRelease :app:lintRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`（有 `keystore.properties` 时自动签名，否则是 `app-release-unsigned.apk`）。

自检：

```bash
apksigner verify --print-certs --verbose app/build/outputs/apk/release/app-release.apk
# 期望：Verifies / Verified using v2 scheme: true / Signer #1 certificate DN: CN=H1DDENADM1N

unzip -l app/build/outputs/apk/release/app-release.apk | grep META-INF/xposed
# 期望三行：module.prop / java_init.list / scope.list
```

## 3. GitHub Release

1. 确认 `README.md` / `README_en.md` 的版本号、截图、验证矩阵都是最新的。
2. 打 tag（与 `versionName` 一致）并推送：
   ```bash
   git tag -a v1.0 -m "Let-Me-Touch 1.0"
   git push origin v1.0
   ```
3. 创建 Release，上传 APK，Release notes 里写清楚：
   - 支持的 Android 版本 / LSPosed API 版本；
   - 行为变更；
   - **安全提示**（本模块会关闭防点击劫持保护）。
4. 源码仓库 Release 同时上传模块 APK 与 ObscureTester APK（tester 仅在此分发）；模块仓库 Release 只上传模块 APK。

## 4. Xposed-Modules-Repo 镜像

官方列表的数据源是 `Xposed-Modules-Repo/<module_id>` 仓库，由 Release 自动生成。

1. 在 `Xposed-Modules-Repo` 下创建同名仓库（模块 ID 即 applicationId：`io.github.h1ddenadm1n.letmetouch`）。
2. 按官方模板填写 `README.md`（描述、作者、源码地址）与 `SUMMARY`。
3. 等 GitHub Action 抓取 Release 资产。

## 5. 提交收录

1. 打开 https://modules.lsposed.org/submission/ 。
2. 填写 package name 与描述，提交（会在 `Xposed-Modules-Repo/submission` 开 issue）。
3. 可选加速：若使用 `io.github.<用户名>.*` 且拥有对应域名，在根域加 TXT 记录
   `lsposed-modules-repo-verification=<github_username>`。
4. 等待收录验证。

## 6. 发布前检查清单

- [ ] `assembleRelease` 与 `lintRelease` 均通过
- [ ] APK 内 `META-INF/xposed/` 三个文件齐全，`scope.list` 为空
- [ ] R8 后 `com.letmetouch.ModuleMain` 仍存在（`dexdump | grep ModuleMain`）
- [ ] `module.prop`：`minApiVersion=102`、`targetApiVersion=102`、`staticScope=false`
- [ ] 默认 `enabled=false`、白名单为空
- [ ] README 安全警告仍在首屏
- [ ] 按 README 验证矩阵在真机跑过一遍
- [ ] `tester/` 仅打进源码仓库 Release，未打进模块仓库 Release 资产
