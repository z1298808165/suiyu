# 参与贡献

　　感谢你愿意帮岁予变得更好。本文件只讲「怎么把改动跑起来、怎么提交」；结构、存储格式与实现口径见
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)，产品目标与验收思路见
[docs/architecture.html](docs/architecture.html)。

## 环境要求

| 项 | 版本 |
| --- | --- |
| JDK | 21（`app/build.gradle.kts` 的 `JVM_21`） |
| Android SDK | Platform 37.2（`compileSdk 37` minor 2）、build-tools 36 / 37 |
| Gradle | 用仓库自带 wrapper（9.9.1），不要用系统装的 |
| 真机 / 模拟器（可选） | Android 15+（`minSdk 35`） |

## 首次准备

```powershell
# 1) 指向本机 SDK（不要提交这个文件）
#    local.properties: sdk.dir=<你的 Android SDK 路径>

# 2) 自检（首次会从 google() / Maven Central 拉依赖，需要网络）
./gradlew spotlessCheck :app:assembleDebug
```

## 常用命令

```powershell
./gradlew spotlessApply                   # 提交前自动格式化（ktfmt / Google 风格）
./gradlew spotlessCheck                   # 只检查格式
./gradlew :app:assembleDebug              # Debug 包 → app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleQa                 # QA 包（com.suiyu.qa，testBuildType 为 qa）
./gradlew :app:assembleBenchmark          # 性能对比包（com.suiyu.benchmark）
./gradlew :app:assembleRelease            # Release 包（未配置签名环境变量时产出未签名 APK）

./gradlew :app:testQaUnitTest             # app 层 JVM 单测
./gradlew :domain:testDebugUnitTest :storage:testDebugUnitTest :designsystem:testDebugUnitTest
./gradlew :app:connectedQaAndroidTest     # 已连接设备上的 Compose 交互 / 闪屏测试
```

- `app` 模块的 `testBuildType = "qa"`，所以应用层单测任务是 `testQaUnitTest`；其余三个库模块是 `testDebugUnitTest`。
- 对比度走查：`python tools/check_contrast.py`，需要设备已安装并打开 `com.suiyu.debug`，本机有 `adb`、Pillow 与 numpy。
- 品牌图标重新生成：`python tools/make_brand_assets.py <母稿.png>`（会同时更新 `docs/icon/` 与 `app/src/main/res/` 下的图标资源）。

## 改什么、别改什么

- **可以提**：历法与重复规则修正、桌面小部件尺寸 / 宿主适配、无障碍文案与对比度修复、文档纠错、界面细节与原创插画打磨、更多测试
- **先讨论**：新增 Gradle 依赖（要同时改 [gradle/libs.versions.toml](gradle/libs.versions.toml) 与 [LICENSE](LICENSE) 的第三方组件清单）、新增权限、修改 `Event` / `Snapshot` / `.suiyu` 归档或 `BackupPreferences` 字段、改变备份文件命名或 WebDAV 规则
- **不要提**：`local.properties`、`build/` 产物、签名密钥与任何口令、动态版本依赖、来源或授权不明的图片 / 字体 / 节日数据、账号体系或埋点 / 联网统计

　　新增插画时只追加新的 `art` 编号，不要重排已有编号：已保存的记录与桌面实例按编号引用背景。

　　修改持久化字段时同步补单测并更新 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 提交前自检清单

1. `./gradlew spotlessCheck` 通过（格式不对先跑 `./gradlew spotlessApply`）
2. 相关模块单测通过（见上方命令）
3. `./gradlew :app:assembleDebug` 与 `./gradlew :app:assembleQa` 通过
4. 涉及页面、桌面小部件或提醒的改动，附一次模拟器 / 真机证据（截图、logcat、`adb shell dumpsys alarm` 或 `tools/check_contrast.py` 输出）
5. 结构、数据流、存储格式类改动同步了 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
6. 提交信息用 `<type>: <一句话>`，type 取 `feat` / `fix` / `docs` / `style` / `refactor` / `test` / `chore`

## 发布流程（维护者）

　　发布由 GitHub Actions 自动完成：推送 `vX.Y.Z` 标签会触发 [`.github/workflows/release.yml`](.github/workflows/release.yml)。

1. 在 `CHANGELOG.md` 顶部新增 `## [X.Y.Z] - YYYY-MM-DD` 章节，用简短的中文列出面向用户的变更。
2. 确认 `gradle.properties` 的 `suiyu.versionName` 与本次版本一致（本地构建默认版本）。
3. 推送 `main` 后创建并推送标签：`git tag vX.Y.Z && git push origin vX.Y.Z`。
4. Workflow 依次执行 `spotlessCheck`、四个模块单测与 `:app:assembleRelease`，用仓库 Secrets 中的密钥签名，校验包名、版本与签名后，把 `suiyu-vX.Y.Z.apk`、`SHA256SUMS.txt` 与更新日志发布到 Releases 页面。

- 签名 Secret：`SUIYU_KEYSTORE_BASE64`（PKCS#12 密钥库的 Base64）、`SUIYU_KEYSTORE_PASSWORD`、`SUIYU_KEY_ALIAS`、`SUIYU_KEY_PASSWORD`。
- `versionCode` 由标签自动换算为 `主 * 10000 + 次 * 100 + 修订`，无需手动修改。
- 本地签名构建：设置同名环境变量并让 `SUIYU_KEYSTORE_PATH` 指向密钥库文件，再运行 `./gradlew :app:assembleRelease`；未提供这些变量时产出未签名包。
- 正式签名与调试签名不同：已安装 debug 包的设备覆盖安装 release 包会因签名不一致失败，需先卸载或统一签名策略。

## 协议

　　本项目以 **GPL-3.0-or-later** 发布（见 [LICENSE](LICENSE) 与 [COPYING](COPYING)）。
提交 PR 即表示你同意以同一协议授权你的贡献，并确认你有权这样做。
