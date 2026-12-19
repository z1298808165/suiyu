## 这个 PR 做了什么

<!-- 一句话说明意图；涉及界面 / 桌面小部件 / 提醒的改动请附截图或录屏。 -->

## 验证

- [ ] `./gradlew spotlessCheck` 通过
- [ ] `./gradlew :domain:testDebugUnitTest :storage:testDebugUnitTest :designsystem:testDebugUnitTest` 通过
- [ ] `./gradlew :app:testQaUnitTest` 通过
- [ ] `./gradlew :app:assembleDebug` 与 `./gradlew :app:assembleQa` 通过
- [ ] 涉及界面 / 桌面小部件 / 提醒的改动：附设备或模拟器证据（截图 / logcat / `adb shell dumpsys alarm` / `tools/check_contrast.py`）

## 契约同步

- [ ] 结构、数据流或存储改动已同步 `docs/ARCHITECTURE.md`
- [ ] `Event` / `Snapshot` / `.suiyu` 归档 / 数据库改动已补单测并同步 `docs/ARCHITECTURE.md`
- [ ] 新增或升级依赖已同步 `gradle/libs.versions.toml` 与 `LICENSE` 的第三方组件清单
- [ ] 新增权限或影响隐私的行为已同步根目录 `README.md`

## 备注

<!-- 未验证的边界、需要别人跟进的地方。 -->
