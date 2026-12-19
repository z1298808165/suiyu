# 岁予 · 工程架构

　　面向贡献者的**实际落地**说明。产品目标、交互草案与验收口径见 [architecture.html](architecture.html)
（2026-12-17 设计评审稿，属目标稿）；两者不一致时以本文件与源码为准，差异集中列在最后一节。

## 模块与依赖

　　单应用、单进程、四个 Gradle 模块，没有依赖注入框架与网络层抽象（`Suiyu` 直接持有 `SuiyuStore`，
`SuiyuActivity` 通过 `AndroidViewModel` 持有 `Journal`）。

```
:app (com.suiyu)
 ├── :storage (com.suiyu.storage) ──api──▶ :domain (com.suiyu.domain)
 └── :designsystem (com.suiyu.design)
```

| 模块 | 职责 | 关键文件 | 依赖 |
| --- | --- | --- | --- |
| `:domain` | 纯 Kotlin：事件模型与校验、计数、公农历换算、重复规则、提醒计划、节日 / 节气 | `Event.kt`、`Calendar.kt`、`EventClock.kt`、`Festivals.kt` | `cn.6tail:lunar 1.7.9`、`kotlinx-serialization-json 1.13.0` |
| `:storage` | Room 仓库（JSON 文档行）、`.suiyu` 加密归档、WebDAV 客户端 | `Store.kt`、`Archive.kt`、`Remote.kt` | `:domain`、Room 2.8.5 + KSP、OkHttp 4.12.0 |
| `:designsystem` | MIUIX 封装、主题与配色、玻璃底栏、流彩背景、滚轮控件、对比度工具 | `SuiyuTheme.kt`、`Glass.kt`、`GlassDock.kt`、`CombinedBackdrop.kt`、`FlowBackground.kt`、`WheelPicker.kt`、`Contrast.kt` | Compose 1.13.0、`miuix-* 0.9.5-rc06` |
| `:app` | Manifest、单 Activity、Compose 路由与页面、ViewModel、提醒 / 专注调度、桌面小部件、备份 Worker 与页面、SAF 目的地 | `MainActivity.kt`、`Suiyu.kt`、`Overview.kt`、`Editor.kt`、`Widgets.kt`、`WidgetRender.kt`、`WidgetSettings.kt`、`BackupJobs.kt`、`BackupPage.kt`、`Refresh.kt`、`Focus.kt` 等 | `:storage`、`:designsystem`（`kotlinx.serialization` 随 `:domain` 传递） |

- 版本与 SDK 版本统一在 [`gradle/libs.versions.toml`](../gradle/libs.versions.toml)：Kotlin 2.5.0、AGP 9.5.3、
  Gradle 9.9.1、`compileSdk 37`（minor 2）、`minSdk 35`、`targetSdk 37`；应用版本来自
  `gradle.properties` 的 `suiyu.versionName`（默认 `0.1.0`），`versionCode` 按 `主 * 10000 + 次 * 100 + 修订`
  自动换算，发布 workflow 会用标签 `vX.Y.Z` 覆盖这两个值。
- `:app` 构建类型：`debug`（`.debug` 后缀）、`qa`（`.qa`，`testBuildType`，跑单元 / 仪器测试）、
  `benchmark`（`.benchmark`，debug 签名）、`release`（正式发布；设置 `SUIYU_KEYSTORE_PATH` 等环境变量时用
  release 密钥签名，未设置时为未签名包，GitHub Actions 发布时自动注入这些环境变量）。
- 格式：Spotless 8.12.0 + ktfmt（Google 风格，2 空格缩进），`./gradlew spotlessApply` 自动格式化、
  `./gradlew spotlessCheck` 只检查；目标覆盖四个模块的 `src/**/*.kt` 与各 `*.gradle.kts`。
- 权限：`INTERNET`、`ACCESS_LOCAL_NETWORK`、`POST_NOTIFICATIONS`、`SCHEDULE_EXACT_ALARM`、`RECEIVE_BOOT_COMPLETED`。
  `Release` 与 `debug` 使用同一份 Manifest，无测试专用组件。

## 启动与数据流

```
main() → Suiyu : Application
           └─ store by lazy { SuiyuStore(this) }        // Room 单例
SuiyuActivity.onCreate（MainActivity / WidgetConfigureActivity）
  ├─ installSplashScreen() + 冷启动最少停留 1040 ms（MainActivity）
  ├─ Journal(AndroidViewModel)：init = store.purge() + synchronize(app)
  ├─ collect data: Snapshot?  // 初始为 null，首帧读库前不渲染页面
  ├─ enableEdgeToEdge + 状态栏 / 导航栏图标深浅
  └─ ThemeSwitchTransition → SuiyuTheme → CompositionLocalProvider(LocalPalette, LocalDensity(scale))
       └─ Box.semantics(testTagsAsResourceId = true)
            ├─ 首次启动（SharedPreferences "welcome" 未标记 / 无 widget 配置）→ Welcome
            └─ Router(NavDisplay + rememberNavBackStack<Route>)
```

- `Journal.data = store.changes.flowOn(Default).stateIn(viewModelScope, WhileSubscribed(5000), null)`。
- 写入统一走 `Journal.change(done, block)`：`saving.compareAndSet(false, true)` 单飞行；在 IO 上执行
  `block(app.store)`；成功后调用 `done()`，再异步执行 `refreshSideEffects()`（即 `synchronize`），不阻塞下一次保存；
  失败消息写入 `Journal.messages`（`MutableSharedFlow`，`SuiyuActivity` 收集后 Toast）；`saving` 驱动保存按钮可用态。
- 写入失败但数据已提交时，状态提示「数据已保存，提醒或桌面更新失败，请重新打开应用」。
- 导航：`Route` 为 `@Serializable sealed interface`（`Home`、`New`、`Edit`、`Detail`、`Settings`、`Appearance`、
  `Archive`、`Trash`、`Widgets`、`Backup`、`Calculator`、`Focus`、`About`、`Guide`、`Licenses`），只传 ID
  或编辑对象；`NavDisplay` 使用 `MiuixDefault` 过渡与滑动返回方向控制（`prefs.swipeBack`）。
- 入口状态：`intent.getStringExtra("event")` → `Route.Detail(id)`；`action == com.suiyu.OPEN_FOCUS` → `Route.Focus`；
  `WidgetConfigureActivity`（`APPWIDGET_CONFIGURE` 或 `suiyu://<package>/widget/edit?miuiWidgetId=<id>`）→ `Route.Widgets`。
- 时间：`Router` 在 `LifecycleResumeEffect` 重取 `now`，并按各事件时区 + 系统时区的下一个零点 `delay` 后刷新，
  跨日自动重算；`LiveCount.ClockHost` 只在 `RESUMED` 时按整秒 tick（离开窗口的卡片不跟随刷新），负责倒计时 / 累计时长显示。
- 后台计算（搜索过滤、周历、农历、节日、下三次预览、分享文案等）通过 `produceState + Dispatchers.Default` 执行。

## 领域模型与日期引擎

### `Event` 字段

| 分组 | 字段 |
| --- | --- |
| 标识 / 文本 | `id`（UUID）、`title`（1–80 字）、`notes`（≤ 4000 字）、`tags`（≤ 20 个，每个 ≤ 32 字） |
| 类型 / 日期 | `kind`（`ANNIVERSARY` / `BIRTHDAY` / `COUNTDOWN` / `PROGRESS`）、`date`、`end`（仅时间进度，必填）、`lunar`、`unknownYear`、`onlyLeap`、`lunarYearEnd`、`shortRule`、`skip : Set<String>` |
| 规则 | `repeat`（`ONCE` / `DAY` / `WEEK` / `MONTH` / `YEAR`）、`interval`（1–999）、`weekdays`（1–7）、`until` |
| 计数 | `inclusive`（第 1 天）、`down`（倒数方向；模板里生日与倒计时默认 `true`）、`time`（可空，`HH:mm`）、`zone`（可空 = 随设备；农历模式默认 `Asia/Shanghai`） |
| 里程碑 / 提醒 | `milestone`（1–99999）、`reminders : Set<Int>`（0–365）、`remindTime`（默认 `09:00`）、`exact`、`remindMilestone` |
| 外观 | `art`（0–20，21 套内置绘制）、`photo`（SHA-256 或 null）、`solidColor`、`layout`（6 种 `CardLayout`）、`pinned`、`rank` |
| 状态 | `state`（`ACTIVE` / `ARCHIVED` / `TRASH`）、`deletedAt`、`revision` |

　　`Event.validate()` 约束：起止年份 1901–2100、`interval` 与 `tags` / `notes` 上限、`unknownYear` 只允许生日且年重复、
`PROGRESS` 只能一次且 `end >= start`、`weekdays` 只能用于周重复、`lunarYearEnd` 只能农历年重复、
`remindMilestone` 需要 `milestone != null` 且非空 `reminders`、`time` / `zone` / `remindTime` 可解析。

### 计算口径

| 函数 | 口径 |
| --- | --- |
| `Event.summary(today)` | 正数 / 倒数的主、次数字与 `next`、`progress`。`inclusive` 输出「第 N 天」；`unknownYear` 只显示剩余与「生日」；`PROGRESS` 输出百分比与「第 X 天 · 共 Y 天」 |
| `Event.next(from)` | 从原始锚点与步长推导 ≥ `from` 的下一次；跳过 `skip`、超过 `until` 返回 null；周重复按周一分块，多选星期按序命中；月末 / 农历小月按 `shortRule`（取月末 / 跳过 / 次月初一）；农历年重复按 `LunarDay.inYear` 处理同名闰月与回退 |
| `Event.upcoming(from, limit = 3)` | 连续调用 `next` 返回未来三次 |
| `Event.clock(now, reversed)` / `EventClock` | 统一时钟模型：`origin = atDate(start)`、`goal = 发生日 / 进度结束次日零点`；未开始或 `unknownYear` 强制倒数，否则 `down xor reversed`；`label(now)`、`parts(now)`、`remaining(now)` 与 `nextRefresh(now)`（剩余 ≤ 24 h / 1 h / 1 m 的边界） |
| `clockParts(from, to)` | 按月 → 日 → 时分秒拆分，锚点月与日对齐（闰日、月末截断不漂移） |
| `Event.planReminders(now)` | 仅 `ACTIVE` 且 `reminders` 非空；每条提前天数给一个普通提醒，开启 `remindMilestone` 时另给 `mark.<n>`；仅保留 `> now` 的项 |
| `LocalDate.chinese()` / `LunarDay` | 公历→农历与反向；`lunarMonths(year)` 提供含闰月的月列表 |
| `weekOverview(today, active)` | 未来 7 天每日事项数（进度按覆盖区间计入，重复事项同日只计一次）与参与事项数 |
| `festivalMark()` / `nextFestival(maxDays)` | 当日优先节气，其次农历节日，再次公历节日；`Festivals.kt` 只保留精简后的节日名单（避免通用历法库的纪念日占满日历格子） |

　　节日 / 节假日数据：

- `:domain` 的 `Festivals.kt` 基于 lunar-java 的节气与节日生成当天标注。
- `:app` 的 `Holidays.kt` 读取 `app/src/main/assets/holidays/holiday-2024.json … holiday-2027.json`
  （holiday-cn 结构：`days: [{ name, date, isOffDay }]`），首次读取后进程内缓存；`cellLabel` 输出假期首日简称、
  续假日「休」、调休「班」；`upcoming` 给出最近一段休假区间与倒计时。
- 文件随 APK 离线打包，不做联网更新。

## 存储

### Room（`storage/src/main/kotlin/com/suiyu/storage/Store.kt`）

- 数据库 `suiyu.db`，版本 1，`SuiyuDatabase`；唯一实体 `records(id TEXT PRIMARY KEY, type TEXT, body TEXT)`，`body` 为 JSON 文本。
- 解码规则：`type = "event"` → `Event`；`type = "focus"` → `FocusLog`；`id = "settings"` → `Preferences`；
  合并为 `Snapshot`（`format = 1`，`backup = BackupPreferences()`）。
- DAO `Records`：`watch()`（Flow，按 id 排序）、`all()`、`find()`、`put()`（upsert）、`delete()`、`clear()`、
  `deleteFocus(key, expected)`（`WHERE type='focus' AND id=:key AND body=:expected`，防止删除已被修改的记录）。
- 写入：
  - `save(event)`：`validate()` → 读出旧记录做乐观锁（旧 `revision` 必须等于传入值，否则「事项已变更，请重新打开」）→
    写入 `revision + 1`。
  - `reorder(entries)`：按列表顺序逐个 `save(rank = index)`（同一事务）。
  - `settings(prefs)`、`log(FocusLog)`；`deleteFocus(log)` 检查影响行数必须为 1。
  - `purge()`：删除 `TRASH` 且 `deletedAt` 早于 30 天前的事项（启动时调用）。
  - `replace(expected, incoming)`：事务内校验 `incoming`、比对当前快照与 `expected`（不一致报「还原期间数据有更新，请重新预览」）、
    `clear()` 后整体写入事件、专注记录与 `settings`。
- 照片：`SuiyuStore.media = filesDir/photos/`。`Artwork.importPhoto` 用 `ImageDecoder` 软件解码、按长边 1440 采样，
  JPEG 质量 86 压缩，要求 ≤ 6,000,000 字节；以文件 SHA-256 命名存入（内容寻址，已存在则复用）。
  归档只携带被事件引用的图片；`Event.photo` 必须匹配 `[a-f0-9]{64}`。

### `.suiyu` 归档（`storage/src/main/kotlin/com/suiyu/storage/Archive.kt`）

```
偏移 0..7     "SUIYU001" 魔数（归档格式标识）
偏移 8..23    PBKDF2 盐（16 字节，SecureRandom）
偏移 24..35   AES-GCM IV（12 字节，SecureRandom）
偏移 36..     AES-256-GCM 密文（128 位标签，AAD = 头 36 字节）
```

- 密钥派生：`PBKDF2WithHmacSHA256`，600,000 次迭代，256 位；口令至少 8 位。
- 明文是 ZIP：第一项 `data.json`（`Snapshot` 的 JSON：`events`、`sessions`、`prefs`、`backup`，其中 `backup` 为必填的 `BackupPreferences`），随后为每张被引用照片的条目，
  条目名 = 图片 SHA-256，内容逐一校验摘要。
- 上限：整个归档 `MAX_BYTES = 24 MiB`；单张照片 ≤ 6 MiB；ZIP 明文加 36 字节头与 16 字节认证标签后仍需 ≤ 24 MiB（`pack` 检查 `buffer.size() + 52 <= MAX_BYTES`）。
- `inspect(bytes, password)`：校验大小与魔数 → 解密 → 校验 ZIP 首项 → 解码并 `Snapshot.validate()`
  （`format == 1`、事件 ≤ 20000、专注记录 ≤ 100000、事件 / 专注 ID 全局唯一、专注秒数 1–86400 等）→
  照片条目必须恰好等于引用集合且摘要匹配 → 返回 `ImportPlan(snapshot, photos)`。
- `ImportPlan.install(dir)`：逐张再次校验摘要，写临时文件后 `renameTo`，内容相同的已有文件跳过。

### 备份配置与 WebDAV（`storage/.../Remote.kt` + `app/.../BackupJobs.kt`）

- `Destination` 接口：`list()`、`put(name, bytes)`、`get(name)`、`delete(name)`、`check()`。
- 文件命名：`suiyu-<owner>-<13 位毫秒时间戳>-<文件 SHA-256>.suiyu`；owner 为 32 位十六进制随机串（首次备份生成并保存）；
  探测文件 `suiyu-probe-<hex>.tmp`。`isBackup` 用严格正则校验，`Dav` 拒绝任何非备份 / 非探测文件名，防目录穿越。
- `Destination.publish(owner, bytes, keep, owned, record)`：
  1. 时间戳 `max(now, 已记账最大时间戳 + 1)`，拼出唯一文件名；
  2. `put`（`Dav` 对 `PUT` 附加 `If-None-Match: *`）；
  3. 立即读回 `get(name)` 并用 `checkedFile` 校验文件名包含的摘要；
  4. 回调 `record(name)` 把新名称写入本机账本；
  5. 清理阶段（失败只返回 `pending = true`）：列出当前 owner 的对象，降序排序，新对象必须在首位；逐个读回校验将保留的副本，
     再读回校验后删除超出 `keep` 的旧对象。
- `Dav`：只接受 HTTPS 且 URL 不得含用户名、密码、查询串、片段；Basic Auth（UTF-8）；OkHttp 禁用重定向（含 SSL 重定向），
  90 秒调用超时。`list()` 用 `PROPFIND Depth: 1` 解析 `<d:href>`，拒绝 `DOCTYPE` / `ENTITY` 并禁用外部实体，
  以解码后的 `pathSegments` 与目录比较（兼容坚果云返回小写百分号编码）。`put` 遇 404 / 409 自动 `createDirectory`
  后重试；`createDirectory` 逐级 `MKCOL`，忽略 405 / 301 / 403；`check()` 先列目录，再写入 / 删除探测文件，404 / 409 时先建目录重试。
  非 2xx 统一抛 `DavException(status, operation, url, detail)`。
- 应用侧：`Folder : Destination` 用 SAF `DocumentFile.fromTreeUri` 实现；`normalizedDavUrl` 补齐尾斜杠，并把
  `https://dav.jianguoyun.com/dav/`（或根地址）自动归一到 `https://dav.jianguoyun.com/dav/岁予/`；
  `describeBackupError` 把 401 / 403 / 404 / 405 / 409 / 413 / 423 / 507 与网络异常翻译成中文提示。
- 本机配置：`SharedPreferences("backup")` 中
  - `plan`、`draft`：`BackupConfig` JSON，经 Android Keystore 内的 AES-GCM 密钥加密后 Base64 保存（`KEY_NAME` 为固定别名）；
  - `owner`、`last`、`lastSuccess`（明文状态）、`owned.<sha256(ledgerKey)>`（每个位置最近 200 个自有文件名）。
  - `BackupConfig` 字段：`localEnabled / folder`、`webdavEnabled / server / user / credential`、
    `keep`（1–100）、`days`（1–365）、`charging`、`unmetered`、`password`（≥ 8 位）。
- 自动备份：`schedule(c, plan)`（`backupLock` 串行）在无计划时取消唯一任务 `suiyu.backup` 并删除 `plan`；否则校验参数、
  对每个目的地 `check()`，再以 `PeriodicWorkRequest`（周期 `days` 天、初始延迟 `days` 天、约束：充电与（启用 WebDAV 且仅非计费时）
  `UNMETERED` / `CONNECTED`）`CANCEL_AND_REENQUEUE` 入队。`BackupWorker` 调用 `backup()`；`IOException` 重试至多 3 次，
  失败写 `last = "最近自动备份失败：…"`。
- `backup(c, manual)`：把 `backupPreferences(...)` 写入 `Snapshot.backup` 一起打包（本地目录、WebDAV 地址 / 用户名 / 应用密码、
  自动备份是否启用、周期、保留数、非计费约束）；对每个目的地分别 `publish`；只有一个成功也算完成并给出合并状态，
  全部失败则抛首个异常；`last` 记录每次结果，`lastSuccess` 只记录全部成功的一次。
- `applyImport(c, expected, plan, password)`：先把**当前**数据（含当前备份设置）打包为临时文件，`inspect` 自检并等于当前快照后，
  `renameTo(noBackupFilesDir/previous.suiyu)` 作为安全副本 → `plan.install(media)` → `store.replace(expected, plan.snapshot)` →
  清空 `SharedPreferences("schedule")` → 把归档内的 `backup` 写回草稿，并在 `autoBackup` 开启且有可用目的地时重新排程
  （新设备缺目录授权导致排程失败时退回关闭计划，否则关闭计划）。备份页的「撤回上次还原」使用该安全副本。

## 调度与刷新（`app/.../Refresh.kt`、`Focus.kt`、`Suiyu.kt`）

- `RefreshReceiver` 接收：自定义动作 `com.suiyu.REFRESH`，以及 `BOOT_COMPLETED`、`DATE_CHANGED`、`TIME_SET`、
  `TIMEZONE_CHANGED`、`MY_PACKAGE_REPLACED`、`SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`；
  `refresh(context)` 通过 `goAsync()` 在 IO 协程中调用 `synchronize(context)`。
- `synchronize(c)`（`Mutex` 串行）：
  1. 读取 `Snapshot` 的 `ACTIVE` 事项；清空并重建 `SharedPreferences("schedule")`；
  2. 用键 `<eventId>.<revision>.<before|mark.before>` 保存已排程的触发时刻：若今天的本地零点至现在之间应触发，
     调用 `deliver`（同一事项同一天用 tag `"<eventId>.<today>"` 与通知 id `eventId.hashCode()` 去重）；
  3. `planReminders(now)` 重新排程：普通提醒与跨日刷新共用请求码 1（非精确 `setAndAllowWhileIdle`），
     `exact` 事项单独走请求码 2（有权限时 `setExactAndAllowWhileIdle`，`SecurityException` 退回普通）；
  4. 有桌面小部件时：`ensureWidgetWork` + `renderWidgets`，把返回的 `nextRefresh`（最后 24 小时的分段倒计时边界）设为请求码 3 的闹钟
     （`RTC`；有准点权限用 `setExact`，否则 `set`，不唤醒睡眠设备）；无小部件时取消该闹钟。
- `deliver`：无 `POST_NOTIFICATIONS` 权限、通知被关闭或渠道重要性为 0 时直接返回；渠道 `anniversaries`（「重要日子」）；
  隐私模式下标题为「重要日子提醒」、正文「轻触查看」；否则标题为事项标题，正文为 `clock.label(now) · summary.other`
  或里程碑「第 N 天 · 日期」；`VISIBILITY_PRIVATE`、`onlyAlertOnce`、自动取消，点击打开 `MainActivity` 对应详情。
- 专注：`SharedPreferences("focus")` 记录 `title`、`minutes`、`since`（`elapsedRealtime`）、`boot`（`BOOT_COUNT`）、
  `interrupted`、`used`（毫秒）。`reconcileFocus` 发现 `since` 跨开机或大于当前 `elapsedRealtime` 时清零 `since` 并标记中断；
  否则用 `ELAPSED_REALTIME_WAKEUP` 闹钟（`FocusReceiver`，请求码 31）在结束时发「专注时间到」通知并清除 `since`；
  `FocusPage` 每秒刷新由 `SystemClock.elapsedRealtime()` 推导，结束时写入 `FocusLog(date = LocalDate.now(), seconds = used / 1000)`。
- 界面侧：`Router` 的零点计时器与 `ReminderInfo`（按 `planReminders` 的下一次触发时间自动刷新）。
- 桌面兜底：`WidgetCheck` 为 1 小时周期 `WorkManager` 任务（唯一任务名 `day-widget-check`，`KEEP`），
  仅在存在组件实例时调用 `synchronize`。

## 桌面小部件（`Widgets.kt`、`WidgetRender.kt`、`WidgetSettings.kt`）

- 7 个 `AppWidgetProvider`，均继承 `DayWidget`（`open class`）；`WidgetSize` 枚举：

| 枚举 | 格（列×行） | Provider 类 |
| --- | --- | --- |
| `SMALL` | 1×1 | `DayWidget11` |
| `TALL` | 1×2 | `DayWidget12` |
| `SHORT` | 2×1 | `DayWidget21` |
| `SQUARE` | 2×2 | `DayWidget`（基类本身） |
| `STRIP` | 4×1 | `DayWidget41` |
| `WIDE` | 4×2 | `DayWidget42` |
| `LARGE` | 4×3 | `DayWidget43` |

- 实例配置：`SharedPreferences("widgets")` 的 `spec.<appWidgetId>` 存 `WidgetSpec` JSON（`event`（`group` 或事项 ID）、
  `title`、`layout`、`paper`、`ink`、`photo`、`image`、`rendered`、`radius`、`opacity`、`blurPercent`、`toggle`、
  `reversed`、`sunset`、`customInk`）。`onDeleted` 清理绑定；
  `onRestored` 按新旧 ID 顺序复制配置；`pendingWidgets` 用于识别系统回调未给出 ID 时新增的未配置实例。
- 接收器动作：`com.suiyu.widget.ADDED`（系统固定回调，带一次性 `identifier` 与 `spec`，若期间已被手动配置则忽略）、
  `com.suiyu.widget.FLIP`（点击切换正数 / 倒数，需 `toggle` 开启且事项可双向）。
- 固定流程：`requestWidget` 构造一次性 `PendingIntent`（`FLAG_ONE_SHOT or FLAG_MUTABLE` + 随机 `identifier`）并调用
  `requestPinAppWidget`，支持时附预览图；不支持时关闭回调并返回 null。小米桌面由 `publishEditLink` 写入
  `suiyu://<package>/widget/edit?miuiWidgetId=<id>`（`miuiEditUri`），对应 `WidgetConfigureActivity` 与编辑器页。
- 渲染（`renderWidgets` / `widgetViews`）：
  - 取 `AppWidgetManager` 报告的宽高（无尺寸选项时用 `OPTION_APPWIDGET_MIN_WIDTH` / `MAX_HEIGHT`，限制在 40–1024 px），
    读取 `spec`，选择事项：`group` 取按最近发生日排序的前 5 项，否则匹配 `spec.event`；
  - 按 `width / fontScale` 与 `height / fontScale` 判定 `tiny`、`slim`、`group`，组合最多 5 行（受高度约束）；
    单事项使用 `Event.layout.forWidth()`，过窄时 `SPLIT` / `REVERSE` 回落为 `CENTER`；
  - 背景：`panel()` 在不超过 1536 px 的尺度上绘制位图（内置插画在 `panel()` 内按当前尺寸用 `motif()` / `celebration()` 重绘，
    并按 `blurRadius` 做三遍箱式模糊近似高斯；照片在开启模糊时使用 `WidgetSettings` 预生成的模糊缓存，否则用原图）；
    `RemoteViews` 设置 `setViewOutlinePreferredRadius` 圆角与 `setImageAlpha` 不透明度；
  - 文案：标题与日期在极小 / 窄条下自动隐藏或缩短，计数文案按可用宽度缩小字号；`spec.reversed` 在支持的事项上翻转正 / 倒数；
    最后 24 小时且非进度事项的倒数用 `Chronometer`（`setChronometerCountDown(true)`）；其余为静态文本；
  - 布局：`R.layout.day_widget` 与内容一致的 `day_widget_v2.xml` 作为布局 ID 轮换手段，用于在样式调整后让桌面重建已有实例视图。
- `WidgetSettings`：应用内逐尺寸预览由独立宿主测量 `RemoteViews` 生成圆角快照（`renderWidgetShot`，避免在 Compose 列表里嵌
  `AndroidView`）；提供事项选择、标题开关、点击切换开关、背景模糊（`Adjust` 0–100%）、圆角（0–40 dp）、不透明度（0–100%）、
  文字颜色（`TintPicker`）、添加到桌面、立即刷新与准点闹钟授权入口；`BlurPhoto` 在应用窗口内用 MIUIX 纹理模糊生成照片模糊图。
- 刷新触发：新增 / 编辑 / 删除 / 换图 / 调尺寸 / 时区变化 / 重启 / 系统时间变化 / 包替换 / 恢复成功后经 `synchronize`
  或 `onUpdate`、`onAppWidgetOptionsChanged` 重绘；每小时 `WidgetCheck` 巡检。

## 主题与界面

- `SuiyuTheme(mode, dynamic, accent, style, spec2025)`：
  - 非动态（默认，`brand = true`）：`ThemeController(MonetLight / MonetDark, keyColor = #F27F83, TonalSpot, Spec2021)`
    生成暖中性底色，再固定 `primary = #F27F83`、奶油白系页面（`BrandCream = #FFF9F5` 掺 5% 珊瑚）等品牌色，卡片提亮为纯白 / 暖深色；
  - 动态（用户开启）：`ThemeController(MonetSystem / MonetLight / MonetDark, keyColor = 所选强调色或 system_accent1_500,
    paletteStyle = style, colorSpec = Spec2025 仅现代风格)`，页面用 `surface`、卡片用 `surfaceContainer` 分层；
  - 颜色通过 `animateColorAsState(260ms)` 过渡；`hint` 在对比度不足 4.5:1 时回退到 `onSurface`；
    输出 `Palette(page, card, text, hint, accent, tint, ink, dark, outline, primary, secondary, brand)`。
- `ThemeSwitchTransition` + `ThemeRevealState`（`ThemeReveal.kt`）：切换前用 `PixelCopy` 抓取旧窗口帧，仅当外观导致**实际明暗**
  变化时播放：右上角扩散的透明圆（`BlendMode.Clear`）抹去旧画面 + 边界外扩散的水波环，760 ms。
- 密度缩放：`LocalDensity(density * prefs.scale.coerceIn(80, 110) / 100f, fontScale)`。
- 组件：`GlassDock`（经典贴边 / Original 悬浮 / Glass 悬浮三种底栏）、`FlowBackground`（流彩背景，品牌与深浅色各自预设）、
  `CombinedBackdrop`（顶栏 / 底栏多层采样）、`WheelPicker`（基于 `NumberPicker` 的磁吸滚轮）、`Contrast.kt`（WCAG
  相对亮度与对比度计算、按钮前景色选择）；`testTagsAsResourceId = true` 供 UI 测试按资源 ID 定位。
- 闪屏：`Theme.Suiyu.Splash` + `ic_launcher_splash` AVD（总长约 1000 ms），`MainActivity` 冷启动最短停留 1040 ms。

## 测试

| 位置 | 类型 | 覆盖 |
| --- | --- | --- |
| `domain/src/test` | JVM 单测 | `CalendarTest`（公农历 / 重复 / 闰月 / 除夕 / 月末）、`EventClockTest`（时分秒 / 时区 / 进度）、`FestivalsTest` |
| `storage/src/test` | JVM 单测 | `BackupTest`（归档往返 / 口令 / 损坏包）、`DavTest`（MockWebServer：认证 / 列表 / 建目录 / 清理）、`RetentionTest` |
| `designsystem/src/test` | JVM 单测 | `ContrastTest`（品牌与主题关键配色对比度） |
| `app/src/test` | JVM 单测 | `WidgetPolicyTest`（小部件尺寸 / 策略） |
| `app/src/androidTest` | 仪器测试 | `SuiyuTest`（Compose 交互：概览、编辑器、主题、备份草稿、专注记录、小部件渲染等）、`SplashAnimationTest`（闪屏 1 秒时间线采样截图） |

```powershell
./gradlew :domain:testDebugUnitTest :storage:testDebugUnitTest :designsystem:testDebugUnitTest
./gradlew :app:testQaUnitTest
./gradlew :app:connectedQaAndroidTest
```

## 与设计评审稿（architecture.html）的差异

- **模块**：设计稿规划的 12 个细粒度模块（`application`、`data:local`、`feature:*` 等）与 Hilt 未采用；实现为四个模块，
  页面集中在 `:app` 的平铺包内。
- **加密**：设计稿提议 Argon2id；实现使用 JDK / Android 自带的 PBKDF2-HMAC-SHA256（600,000 次）+ AES-256-GCM，避免 native 依赖。
- **还原**：设计稿描写的 24 小时撤回，实现为一份覆盖式安全副本 `previous.suiyu` 的「撤回上次还原」，未设时限；还原为整体替换，无合并模式。
- **备份范围**：实际归档包含全部事项（含归档与回收站）与备份设置；没有单独的回收站排除选项或导出前排除清单。
- **专注**：只有固定时长倒计时、沙漏动画、近 30 天统计与记录列表；二期的项目计时、番茄钟循环、跨午夜统计未实现。
- **日历**：未实现 ICS 导入 / 导出；仅提供「添加到系统日历」（`Intent.ACTION_INSERT`，由系统日历确认）。
- **桌面**：7 种尺寸已实现；布局轮换用于强制重建已有实例视图；设计稿里「位图超预算自动退化到纯文本布局」与 Android 17 预算计数未单独实现，当前以 1536 px 面板上限与低内存采样控制。
- **测试与 QA**：无设计稿设想的电脑端 CLI / 本地 HTTP 测试契约与 `qa:bridge`；测试为 JVM 单测 + Compose 仪器测试两条线。
- **窗口形态**：大屏侧栏 / 双栏、折叠屏铰链避让未单独实现，当前以手机竖屏与字号缩放为主。
- **更新检查**：未实现联网检查更新，应用除用户配置的 WebDAV 备份外不发起网络请求。
