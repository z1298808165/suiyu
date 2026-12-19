<h1 align="center">
  <img src="docs/icon/suiyu-512.png" width="96" alt="岁予图标"><br>
  岁予
</h1>
<p align="center">
  <strong>岁月予你，温柔以待</strong><br>
  本地优先的 Android 纪念日 / 生日 / 倒计时 / 时间进度应用
</p>

* * *

　　岁予（Suiyu）是一个完全本地运行的 Android 纪念日应用：同一个日子，同时回答「已经走过多久」与「下一次还有多久」。公历与农历、正数与倒数、重复规则、里程碑、提醒、月历、桌面小部件、专注计时、日期计算、加密备份与 WebDAV 都在应用内完成，不需要账号，也不依赖服务器。

　　界面使用 Kotlin + Jetpack Compose + MIUIX 构建，数据保存在本机 Room 数据库。只有你主动启用 WebDAV 备份时，加密归档才会发送到自己配置的目的地。

> 　　**记录留在本机。** 应用没有账号、广告、埋点或联网统计，默认离线可用，未配置备份时不主动访问网络。备份口令不会上传、也不会被保存为明文，遗忘后无法找回，请自行妥善保管。

## ✨ 功能特性

- **📅 四个模板** —— 纪念日、生日、倒计时、时间进度共用一套编辑器：名称、日期（公历 / 农历）、正数 / 倒数、重复、备注、标签、提醒、背景与排版都在一页完成。
- **🔄 双向计数** —— 同一条记录同时保留「已过 N 天」（可切换为「第 N 天」）与「还有 N 天」；详情页点主数字可临时翻看另一方向，完整日期、下次日期、周岁 / 周年一并展示。
- **🌙 公历与农历** —— 1901–2100 年双向换算（lunar-java 离线历表）。农历生日默认按 `Asia/Shanghai` 计算，可显式改为随设备时区；支持闰月生日「仅在同名闰月庆祝」、当年无同名闰月时回落到普通月、农历年末（除夕）、隐藏出生年份与年龄。
- **🔁 重复与例外** —— 一次、每 N 天、每 N 周（指定星期多选）、每 N 个公历月、每 N 年；截止日、跳过下一次与恢复、当月没有对应日期时的三种规则（取月末 / 跳过 / 次月初一）；编辑器实时预览下三次发生日。
- **🏅 里程碑** —— 任意设置第 1–99999 天中的一天作为里程碑，可显示日期，也可与提醒使用同一时间提前通知。
- **🔔 提醒** —— 提前 0–365 天多选、自定义提醒时刻（默认 09:00）、里程碑提醒、可选「精确到时分」的准点闹钟；隐私模式隐藏通知标题；开机、跨日、修改时间 / 时区、授权变化与重新打开应用时自动对账，同一次提醒只触发一次。
- **🗓 月历与节日** —— 公农历月历网格，年月拨盘直达任意年月；每格显示农历、节气或节日，并标注离线中国法定节假日与调休（「休」/「班」，内置 2024–2027）；选中日期即可查看当日事项或一键新建。
- **🔍 概览与搜索** —— 按置顶 / 今天 / 未来 30 天 / 长期记录自动分组；标题、备注与标签搜索；标签筛选（任一标签 / 同时满足）；手动排序（上移）；左滑删除带确认；归档与 30 天回收站。
- **🎨 卡片外观** —— 6 种排版（左右分栏、左侧日记、居中大字、右下留白、计数在左、数字海报）、21 套原创矢量插画、纯色背景与相册照片；概览、详情、分享图片与桌面小部件共用同一套外观。
- **⏳ 专注计时** —— 5 / 15 / 25 / 45 / 60 分钟倒计时与自绘沙漏动画；开始 / 暂停 / 继续 / 结束并记录；结束通知；按开机时钟计时，修改系统时间不会影响本次计时；设备重启后标记中断；近 30 天柱状图、累计时长与分页历史，可逐条删除。
- **🖼 桌面小部件** —— 7 种尺寸（1×1、1×2、2×1、2×2、4×1、4×2、4×3）；单事项或最近 5 项组合；标题开关、点击切换正数 / 倒数开关；最后 24 小时由系统 Chronometer 实时倒计时；圆角 0–40 dp、背景不透明度、背景模糊；内置插画按尺寸实时重绘；应用内逐尺寸预览，可立即刷新并请求固定到桌面。
- **📤 分享与系统日历** —— 分享卡片 PNG 图片（只包含卡片，不含备注、标签、置顶与提醒状态）或纯文字；可将下一次日程交给系统日历应用确认插入。
- **🧮 日期计算** —— 两个日期相隔天数与「某天加减 N 天」，可切换是否包含起始日。
- **💾 备份与还原** —— 口令加密的 `.suiyu` 归档（口令至少 8 位）；本地目录（SAF）与 WebDAV（HTTPS，含坚果云）可同时启用；自动备份每 1 / 3 / 5 / 7 天、保留 1–100 份、可选仅非计费网络；上传后读回校验，校验通过才清理旧版本；还原前预检并保留本机安全副本，可「撤回上次还原」。
- **🎛 主题与外观** —— 跟随系统 / 浅色 / 深色；默认品牌配色（暖珊瑚粉 `#F27F83` + 奶油白 `#FFF9F5`），动态取色默认关闭；开启后可选择 8 种强调色与 11 种色彩风格；界面缩放 80%–110%；模糊顶栏（模糊 / 渐进模糊）与三种底栏（经典贴边 / Original 悬浮 / Glass 悬浮）；紧凑列表、等宽数字；预测性返回、横移返回与页面切换手势；明暗切换带水波纹揭示过渡。
- **🪟 品牌与引导** —— 三页首次引导、关于页、内置开源许可全文查看、1 秒闪屏动画（日历、爱心、环绕曲线与星光）。

## 🧭 同一条记录，两个方向

| | 正数 | 倒数 |
| --- | --- | --- |
| 主数字 | 已过 N 天（可切换「第 N 天」） | 还有 N 天 |
| 副数字 | 还有 N 天 / 下次日期 | 已过 N 天 / 下次日期 |
| 默认用于 | 纪念日 | 生日、倒计时 |
| 怎么切换 | 编辑器「计数与重复 → 正数 / 倒数」，或在详情页点主数字临时翻看另一方向 | 同左 |
| 明天以后 | 每天加 1 | 每天减 1 |

　　自定义「今天是第几天」由「从第 1 天算起」开关控制；设置为第 N 天里程碑后，可以在详情页看到对应公历日期。时间进度模板不使用正数 / 倒数，只显示区间百分比与「第 X 天 · 共 Y 天」。

## 📥 构建与安装

　　**支持的版本：Android 15 ~ 17**

　　**环境要求：已安装 Android SDK，无需 Root、无需 LSPosed。**

| 项 | 要求 |
| --- | --- |
| 系统 | Android 15+（`minSdk 35`、`targetSdk 37`、`compileSdk 37.2`） |
| 构建 | JDK 21、Android SDK Platform 37.2、build-tools 36 / 37、Gradle wrapper 9.9.1 |
| 运行时权限 | 通知（提醒与专注结束）、闹钟和提醒（可选，准点提醒）、自启动 / 后台运行（视系统，用于桌面与提醒刷新） |
| 联网 | 仅 WebDAV 备份使用；局域网 NAS 在 Android 17 上按需申请 `ACCESS_LOCAL_NETWORK` |

```powershell
# 在仓库根目录构建 Debug 包
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

adb install -r app/build/outputs/apk/debug/app-debug.apk
```

| 构建变体 | applicationId | 用途 |
| --- | --- | --- |
| `debug` | `com.suiyu.debug` | 日常开发 |
| `qa` | `com.suiyu.qa` | 单元测试与 Compose 交互测试（`testBuildType = "qa"`） |
| `benchmark` | `com.suiyu.benchmark` | 性能对比（使用 debug 签名） |
| `release` | `com.suiyu` | 正式发布；推送 `v*` 标签时由 GitHub Actions 自动签名构建并发布到 Releases |

> 　　安装包可在 [GitHub Releases](https://github.com/z1298808165/suiyu/releases) 下载；所有构建命令、测试入口与发布流程见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 🚀 快速上手

```
概览 → 右下角 ＋          选择模板：纪念日 / 生日 / 倒计时 / 时间进度
编辑器                     名称 → 日期（点日期展开日历，可切换公历 / 农历）→ 计数与重复
                           → 提醒与时区 → 标签与备注 → 卡片与桌面 → 保存
概览卡片                   左滑可删除；右上角排序按钮在日期排序与手动排序间切换
详情（点击卡片）           点主数字翻看另一方向；右上角 ⋯：置顶 / 分享 / 放到桌面 /
                           添加到系统日历 / 归档 / 删除
日历 Tab                   左右滑动翻月，点年月标题打开拨盘；点日期查看当日事项
设置 → 日期计算            相隔天数 / 推算日期
设置 → 专注计时            选时长 → 开始专注 → 暂停 / 继续 / 结束并记录
设置 → 备份与还原          填写口令 → 选择本地目录和 / 或 WebDAV → 立即备份；
                           自动备份设周期与保留份数后保存计划
设置 → 主题与外观          外观模式 / 动态取色 / 界面缩放 / 模糊与底栏 / 手势
```

　　保存后提醒与桌面小部件会自动刷新；桌面小部件还会在跨日边界、时间 / 时区变化、开机、应用更新等系统回调时校正，并每小时巡检一次。

## 📖 详细文档

| 文件 | 内容 |
| --- | --- |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 环境准备、常用命令、可改与需先讨论的范围、提交前自检 |
| [docs/README.md](docs/README.md) | 文档索引与推荐阅读顺序 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 实际工程结构：模块边界、数据流、存储格式、调度与桌面渲染 |
| [docs/architecture.html](docs/architecture.html) | 产品与架构设计评审稿（2026-12-17，目标稿；与实现不一致处以 ARCHITECTURE.md 为准） |
| [CHANGELOG.md](CHANGELOG.md) | 版本变更记录 |
| [LICENSE](LICENSE) / [COPYING](COPYING) | 协议声明与第三方组件清单 / GPL-3.0 正文 |

### 日期与农历

- 所有页面、桌面、提醒、分享与测试共用同一套纯 Kotlin 领域层（`:domain`）。公历日期范围 1901-01-01 至 2100-12-31；公农历映射由 lunar-java 离线完成。
- 公历全天按设备本地日期（或事件指定时区）解释，农历默认按 `Asia/Shanghai` 的历日定义；农历模式下编辑器默认把时区设为 `Asia/Shanghai`，也可关闭「按北京时间计算」改为跟随设备时区。
- 生日默认按年重复与倒数，纪念日默认正数，倒计时默认一次，时间进度需要结束日期；生日开启「隐藏出生年份与年龄」后只显示倒计时与生日，不推断年龄。
- 时间进度按自然日计算（包含结束当天），进度限制在 0–100%，结束日次日零点完成；区间内显示「第 X 天 · 共 Y 天」。

| 场景 | 规则 |
| --- | --- |
| 月末 / 2 月 29 日 | 每次从原始锚点推算，短月截断后下次仍回到原日（1 月 31 日 → 2 月末 → 3 月 31 日）；可选「取月末 / 跳过 / 次月初一」 |
| 农历闰月生日 | 优先命中同名闰月；当年无同名闰月时回落到普通月；可开启「仅在同名闰月庆祝」 |
| 农历小月三十 | 当年该月只有廿九时按所选规则处理：取廿九或跳过 |
| 除夕 | 使用「每年除夕（农历年末）」规则，按农历年末计算，不固定腊月三十 |
| 跳过本次 | 按具体日期记录在 `skip` 中，只跳过该次，可在详情页一键恢复全部已跳过日期 |

### 重复规则

- 规则：`一次`、`每 N 天`（1–999）、`每 N 周`（可选星期，周一为一周起点）、`每 N 个公历月`、`每 N` 年；可再设截止日与跳过。
- 只有每年重复的农历事项才按农历月日计算：可开「每年除夕（农历年末）」，起点是闰月时可开「仅在同名闰月庆祝」；当年没有对应日期时可选「取月末 / 跳过」。
- 编辑器每次修改日期或规则都会重新计算并显示「下三次」；详情页列出接下来的日子并支持逐次跳过。
- 普通农历月生日只取普通月；闰月生日优先同名闰月，否则回普通月。调整规则不会改动原始日期。

### 提醒与刷新

- 每条事项可设多个提前天数（0–365，0 表示当天），统一使用一个提醒时刻（默认 09:00，可选时分）；里程碑提醒可设置为「也按相同时间提醒」。
- 默认提醒使用 `AlarmManager.setAndAllowWhileIdle`；单项开启「精确到时分」后，在已授予「闹钟和提醒」权限时使用 `setExactAndAllowWhileIdle`，权限缺失自动退回普通提醒，不影响保存。
- 提醒只按下一次触发点排程，触发后重算下一批；同一事项、同一修订、同一触发点只投递一次。应用被强制停止后不会触发，重新打开应用后恢复。
- 通知渠道「重要日子」默认重要性、`VISIBILITY_PRIVATE`；开启「通知隐藏标题」后，通知标题固定为「重要日子提醒」，内容只提示「轻触查看」。
- 跨日刷新与普通提醒共用一个闹钟，准点提醒单独一个，互不阻塞；桌面组件的刷新边界用第三个闹钟，不唤醒睡眠中的设备。

### 桌面小部件

| 尺寸 | 名称 / 适合内容 |
| --- | --- |
| 1×1 | 一个主数字与短标题（空间过小时自动缩写文案） |
| 1×2 | 竖向卡片 |
| 2×1 | 横向窄条 |
| 2×2 | 单事项标准卡片 |
| 4×1 | 横向长条 |
| 4×2 | 宽版卡片（可左右分栏） |
| 4×3 | 多事项组合，最多 5 行（按最近发生日排序） |

- 每个实例单独保存配置：关联事项（单事项或「我的日子」组合）、是否显示标题、是否允许点击切换正数 / 倒数、背景模糊、圆角、不透明度、文字颜色与反转状态。
- 默认按事项的排版与背景渲染：内置插画按当前尺寸实时绘制并按百分比模糊（不依赖缓存图），相册照片在设置页预先烘焙模糊图（未开模糊时用原图）；概览、详情、小部件和分享共用同一套 `EventBackground` / `EventFace`。
- 最后 24 小时的倒计时使用系统 `Chronometer`（倒计时模式）在桌面端逐秒跳动；其余时间只在跨日 / 时间变化 / 每小时巡检等边界更新，因此不保证后台逐秒刷新，也不承诺零点必达。
- 点按组件会打开岁予：单事项点击直达详情；支持双向计数的事项在开启「点击切换正数和倒数」后，点按会在正数 / 倒数间切换。
- 在支持的桌面上可通过 `requestPinAppWidget` 直接请求固定；不支持时按提示从系统「小部件」列表手动添加。小米桌面会附带 `suiyu://<package>/widget/edit?miuiWidgetId=<id>` 编辑链接（长按编辑由桌面决定）。
- 应用内「立即刷新」会重绘全部实例；删除、编辑、换图、调尺寸、时区变化与恢复后也会触发按需刷新；布局资源 `day_widget.xml` / `day_widget_v2.xml` 内容一致，用于通过布局 ID 变化让桌面重建已有实例。

### 备份文件与还原

　　`.suiyu` 归档布局：

```
偏移 0..7      魔数 "SUIYU001"（归档格式标识）
偏移 8..23     PBKDF2 盐（16 字节随机）
偏移 24..35    AES-GCM IV（12 字节随机）
偏移 36..      AES-256-GCM 密文（AAD = 前 36 字节头部）
```

- 密钥派生：PBKDF2WithHmacSHA256，600,000 次迭代，256 位；加密：AES/GCM/NoPadding，128 位认证标签。口令至少 8 位。
- 密文解密后是一个 ZIP：`data.json`（`Snapshot`：事项、专注记录、外观偏好、备份设置）加上每张被引用照片的条目（条目名 = 图片 SHA-256，内容逐一校验摘要）。
- 上限：单份归档不超过 24 MiB；单张照片不超过 6 MB（导入时统一转 JPEG 86、长边不超过 1440 px、按内容寻址存入 `files/photos/`，备份时只带被引用的图片）。
- 备份内容：全部事项（包含归档与回收站）、专注记录、外观偏好、备份设置（本地目录、WebDAV 地址 / 用户名 / 应用密码、自动备份计划）；不含设备授权、Keystore 与运行日志。
- 文件名：`suiyu-<owner>-<13 位毫秒时间戳>-<文件 SHA-256>.suiyu`；探测文件 `suiyu-probe-<hex>.tmp`。每次写入前用 `If-None-Match: *` 防止覆盖已有对象。
- 发布流程（`Destination.publish`）：上传 → 立即读回并校验文件名与摘要 → 记账 → 逐个读回校验将要保留的副本，再校验并删除超出保留份数的旧版本。清理失败只显示「备份成功，旧版本待清理」，不影响新副本有效。
- WebDAV：只接受 HTTPS、不跟随重定向；目录不存在（404 / 409）时自动逐级 `MKCOL`，坚果云根地址 `https://dav.jianguoyun.com/dav/` 会自动落到 `/dav/岁予/`；对 401 / 403 / 404 / 405 / 409 / 413 / 423 / 507 给出可操作的中文提示。坚果云请填写邮箱作用户名与「第三方应用密码」。
- 自动备份：周期 1 / 3 / 5 / 7 天，可选保留 1–100 份；启用 WebDAV 时可要求仅非计费网络；关闭自动备份会停止计划并清除本机保存的连接与口令，已有备份文件保留。
- 还原：先在本机解密并预检（格式、版本、数量上限、重复 ID、照片完整性）→ 展示将替换的事项、专注记录与图片数量 → 确认后先把当前数据打包为加密安全副本 `noBackupFilesDir/previous.suiyu` → 事务内整体替换（不做合并），并按归档恢复备份设置与自动计划（新设备缺少目录授权时自动退回关闭计划）。提供「撤回上次还原」。
- 本机保存的 WebDAV 连接信息、自动备份计划与备份草稿通过 Android Keystore 的 AES-GCM 加密后存入私有 `SharedPreferences`。

### 主题与外观

- 默认品牌主题：主色暖珊瑚粉 `#F27F83`，辅色奶油白 `#FFF9F5`（浅色页面为奶油白掺 5% 珊瑚的暖调，卡片提亮为白）；主按钮与强调文字使用深暖墨色 / 加深珊瑚色以保证 ≥ 4.5:1；动态取色默认关闭。
- 开启「动态取色」后可选强调色（岁予、湖青、海蓝、丁香、玫瑰、日落、松绿、跟随系统）、色彩风格（跟随系统、均衡、柔和、鲜艳、表现力、彩虹、果色、单色、忠实、内容、CMF）与色彩标准（2021 / 2025，部分风格还支持 CMF 2026 规则）。
- 布局与显示：界面缩放 80%–110%（可通过滑杆或输入框设置）、模糊效果开关、顶栏「模糊 / 渐进模糊」、底栏「经典贴边 / Original 悬浮 / Glass 悬浮」、紧凑列表、等宽数字。
- 手势：预测性返回、横移返回手势、页面切换手势可分别开关；概览与日历 Tab 支持左右滑动切换，日历网格内滑动用于翻月。
- 明暗切换时若「实际明暗」发生变化，会录制旧窗口画面并播放从右上角扩散的水波纹揭示过渡；只是同一明暗下的偏好变化不会播放。

### 技术栈

- Kotlin 2.5.0 / AGP 9.5.3 / Gradle 9.9.1（wrapper 固定），`compileSdk 37`（minor 2）、`minSdk 35`、`targetSdk 37`，`versionName 0.1.0`（`versionCode` 按语义化版本自动换算，`0.1.0` 对应 `100`）
- 版本目录 [`gradle/libs.versions.toml`](gradle/libs.versions.toml) 统一管理依赖与 SDK 版本
- UI：Jetpack Compose 1.13.0 + MIUIX 0.9.5-rc06（`miuix-ui-android`、`miuix-icons-symbol-android`、`miuix-preference-android`、`miuix-glass-android`、`miuix-blur-android`、`miuix-nav-android`）
- 日期与农历：`cn.6tail:lunar` 1.7.9（公农历映射、节气与节日）+ `java.time`
- 存储：Room 2.8.5（`suiyu.db`，单表 `records`，JSON 体）；照片在 `files/photos/` 按 SHA-256 内容寻址
- 备份：PBKDF2 + AES-256-GCM + Zip（JDK/Android 标准库）；WebDAV 用 OkHttp 4.12.0；本地目录用 `androidx.documentfile` 1.1.0；周期任务用 WorkManager 2.12.0
- 启动：`androidx.core:core-splashscreen` 1.0.1 + AnimatedVectorDrawable 闪屏
- 格式：Spotless 8.12.0 + ktfmt（Google 风格，2 空格缩进）
- 测试：JUnit 4.13.2；`androidx.test` 1.7.0 + Compose UI Test 1.13.0（`qa` 构建类型）

### 目录结构

```
app/src/main/kotlin/com/suiyu
├── MainActivity.kt / Suiyu.kt        单 Activity、类型化 Compose 路由、Journal ViewModel
├── Overview.kt / Postcard.kt         概览、搜索、详情、月历、湖景日期卡
├── Editor.kt / DayPicker.kt          四模板编辑器、日期计算器、公农历日期选择与年月拨盘
├── Elements.kt / ThemeSettings.kt    通用组件、主题与外观设置页
├── Widgets.kt / WidgetRender.kt / WidgetSettings.kt   7 尺寸桌面小部件、RemoteViews 渲染、设置页
├── BackupPage.kt / BackupJobs.kt     备份页面、WebDAV / SAF 目的地、自动备份 Worker
├── Focus.kt / Hourglass.kt           专注计时、结束通知与沙漏动画
├── Artwork.kt / Celebration.kt       21 套原创矢量插画与节庆绘制
├── CardShare.kt / CalendarInsert.kt  图片 / 文字分享、系统日历
├── Refresh.kt / Holidays.kt / LiveCount.kt / ThemeReveal.kt / Welcome.kt / ...
app/src/test, app/src/androidTest      小部件策略单测、Compose 交互测试、闪屏动画采样测试
domain/src/main/kotlin/com/suiyu/domain      纯 Kotlin 领域层：Event、Calendar、EventClock、Festivals
storage/src/main/kotlin/com/suiyu/storage    Room 仓库、.suiyu 归档、WebDAV
designsystem/src/main/kotlin/com/suiyu/design  MIUIX 主题封装、玻璃底栏、流彩背景、滚轮控件、对比度
docs/                                 设计评审稿（architecture.html）、架构说明、图标母版
tools/                                品牌图生成、真机对比度检查
gradle/                               wrapper + libs.versions.toml（版本目录）
.github/                              PR 模板
```

### 开发与协作

| 文件 | 内容 |
| --- | --- |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 环境准备、常用命令、可改与需先讨论的范围、提交前自检、协议 |
| [docs/README.md](docs/README.md) | 文档索引与推荐阅读顺序 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 模块边界、数据流、存储格式、提醒 / 桌面 / 备份实现 |
| [docs/architecture.html](docs/architecture.html) | 产品与架构设计评审稿（目标稿 2026-12-17） |
| [CHANGELOG.md](CHANGELOG.md) | 版本变更记录 |

```powershell
./gradlew spotlessApply                     # ktfmt 自动格式化
./gradlew spotlessCheck                     # 格式检查
./gradlew :app:assembleDebug                 # Debug 包
./gradlew :app:assembleQa                    # QA 包（com.suiyu.qa）
./gradlew :app:testQaUnitTest                # app 层 JVM 单测
./gradlew :domain:testDebugUnitTest :storage:testDebugUnitTest :designsystem:testDebugUnitTest
./gradlew :app:connectedQaAndroidTest        # 连接设备 / 模拟器上的 Compose 交互测试
```

## 🧪 测试

- **JVM 单元测试**分布在四个模块：`domain`（`CalendarTest`、`EventClockTest`、`FestivalsTest`）、`storage`（`BackupTest`、`DavTest`、`RetentionTest`）、`designsystem`（`ContrastTest`）、`app`（`WidgetPolicyTest`）。
- **仪器测试**位于 `app/src/androidTest`：`SuiyuTest` 用 Compose 测试驱动真实页面（概览、编辑器、主题、备份、专注、小部件流程等）；`SplashAnimationTest` 对 1 秒闪屏时间线做截图采样。运行前需已连接 `qa` 变体设备并授予所需权限：

```powershell
./gradlew :app:connectedQaAndroidTest
# 或在已安装 QA 包的设备上只跑某一条
adb shell am instrument -w -e class com.suiyu.SuiyuTest#widgetRendering \
  com.suiyu.qa.test/androidx.test.runner.AndroidJUnitRunner
```

- 全部测试与视觉 / 对比度检查命令见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 🧰 配套工具

| 工具 | 作用 |
| --- | --- |
| `tools/make_brand_assets.py` | 从母稿 logo 生成全部品牌图标资源（背景 `#F27F83`、奶油白前景），输出 `docs/icon/suiyu-1024.png`、`suiyu-512.png` 与 `app/src/main/res/` 内的应用图标 |
| `tools/check_contrast.py` | 在打开岁予首页的设备上通过 adb 截图采样，校验主要文字 / 控件对比度 ≥ 4.5:1（依赖 Pillow、numpy） |

## ⚠️ 已知限制

- **仅支持 Android 15 及以上**（`minSdk 35`），没有为更低版本做兼容；界面仅提供简体中文。
- **无账号与多端同步**：没有登录、云同步或冲突合并；换机依靠导出文件或 WebDAV 备份，还原是**整体替换**。若备份中不含 WebDAV 凭据，或新设备尚未授权目录，自动备份计划会退回关闭，需要重新配置。
- **备份口令无法找回**：口令不随归档上传、也不会被保存为明文（自动备份计划需要的口令仅以加密形式留在本机），遗忘或丢失后无法解密旧备份；「撤回上次还原」同样需要当时的口令并依赖本机安全副本。
- **日期范围限定 1901–2100**：超出范围的日期无法选择或计算；农历换算完全依赖离线历表。
- **提醒受系统约束**：精确准点依赖「闹钟和提醒」权限，未授权时自动退回非精确提醒；强制停止应用后不会触发，重新打开后恢复；跨天与还原不会补发历史通知。
- **桌面小部件刷新非实时**：只有最后 24 小时由系统 Chronometer 逐秒显示；其余时间靠跨日边界、系统回调与每小时巡检，休眠或省电模式下可能延迟；1×1 等极小尺寸会省略日期并缩写文案；不支持固定请求的桌面需要手动从小部件列表添加。
- **节假日数据是离线的**：内置 2024–2027 年中国法定节假日与调休，之后年份不再显示「休 / 班」标注，更新数据需要重新发版。
- **备份上限**：单份归档 24 MiB、单张照片 6 MB；照片导入时会转 JPEG 并限制长边 1440 px。大相册可能超出备份大小限制。
- **WebDAV 限制**：只支持 HTTPS，不跟随重定向；坚果云需使用「第三方应用密码」；部分服务商限制单文件大小、请求频率或第三方客户端，失败原因会在备份页显示。
- **专注计时**：只有固定时长倒计时（5 / 15 / 25 / 45 / 60 分钟），不支持自定义时长、正计时或循环；设备重启会中断当次计时（已暂停的时长仍保留）。

## 🙏 致谢

- [MIUIX](https://github.com/compose-miuix-ui/miuix)：界面组件库与玻璃材质
- [lunar-java](https://github.com/6tail/lunar-java)：公历农历换算、节气与节日
- [holiday-cn](https://github.com/NateScarlet/holiday-cn)：中国法定节假日与调休数据
- [AndroidX / Jetpack Compose](https://developer.android.com/jetpack)、[Room](https://developer.android.com/jetpack/androidx/releases/room)、[WorkManager](https://developer.android.com/topic/libraries/architecture/workmanager)
- [OkHttp](https://square.github.io/okhttp/)
- [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines)、[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)
- 产品与交互设计评审稿：[docs/architecture.html](docs/architecture.html)

## 📄 开源协议

　　本项目以 **`GPL-3.0-or-later`**（GNU General Public License v3.0 或更高版本）发布：

| 文件 | 内容 |
| --- | --- |
| [LICENSE](LICENSE) | 协议声明 + 第三方组件清单（`SPDX-License-Identifier: GPL-3.0-or-later`） |
| [COPYING](COPYING) | GPL-3.0 正文，逐字未改 |

　　你可以自由使用、复制、研究、修改与分发本项目；**分发修改版或二进制构建时必须按 `GPL-3.0-or-later` 提供对应源码并保留同等协议义务**。第三方组件仍各自遵循其上游协议，详见 [LICENSE](LICENSE)。

> 　　**无专有组件**：本仓库不包含闭源或专有二进制依赖，打包出的 APK 整体落在 GPL-3.0-or-later 范围内。应用内「关于 → 开源许可」展示的三份第三方许可原文（`app/src/main/assets/miuix-license.txt`、`lunar-license.txt`、`holiday-license.txt`）随包分发。

> 　　**上游归属**：公农历换算依赖 [lunar-java](https://github.com/6tail/lunar-java)（MIT），节假日数据来自 [holiday-cn](https://github.com/NateScarlet/holiday-cn)（MIT），界面组件依赖 [Miuix](https://github.com/compose-miuix-ui/miuix)（Apache-2.0）。这些组件的版权与协议声明保留在 [LICENSE](LICENSE) 与 `app/src/main/assets/` 中。

　　项目名称「岁予」、应用图标与维护者身份不随本协议授予商标权；公开 fork 与二次分发请明确标注「修改版 / 非官方」。

　　应用不含联网追踪；除你主动启用的 WebDAV 备份外，不向任何服务器发送数据。
