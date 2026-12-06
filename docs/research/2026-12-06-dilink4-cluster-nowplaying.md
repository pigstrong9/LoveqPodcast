# DiLink 4.0 仪表盘显示「正在播放」— 可行性研究

调研日期：2026-12-06
一手资料：[DiPlay](https://github.com/shihabal3amri/DiPlay)（开源，DiLink 车机 CarPlay 投屏工具，v0.2.x，含实车验证记录）
本仓库现状：`PlaybackService` 已用 Media3 `MediaSessionService`，元数据完整（`title` = 单集标题、`artist` = 节目名、`albumTitle` = 日期、`artworkUri` = 封面），见 `app/src/main/java/cn/loveq/podcast/playback/PlaybackService.kt:353-359`。

---

## 0. 结论速览

比亚迪没有给第三方 App 开「往仪表盘推播放信息」的公开接口。可行路线只有三条，按代价排序：

| | 路线 | 特权要求 | 仪表上看到什么 | 实车证据 |
|---|---|---|---|---|
| **A** | 在仪表投影 Display 上画自己的 `Presentation` | 无（但需用户手动开原厂「仪表投屏」） | 你自绘的卡片（封面 + 标题） | DiLink 3 实测；**DiLink 4 未确认** |
| **B** | 写原厂仪表「音乐卡」的元数据 | 需一次性授权网络 ADB（uid 2000） | **原厂仪表自带的音乐卡**（一行文字） | DiLink 4 Seal 实测（奉献者报告） |
| **C** | 厂商合作（像 QQ 音乐、网易云那样） | 商务接入 | 完整原生体验 | 官方新闻稿，第三方不可用 |

**推荐 B 为主线**：它复用原厂仪表 UI，不需要抢显示、不会盖住车速/警示灯、不依赖原厂投屏模式，代码量最小（约 400 行，含 ADB 客户端）。代价是要求用户在车机上开网络 ADB 并点一次授权，且**车机重启后失效**。

**A 作为可选增强**（能画封面，但前提苛刻，见 §2.1）。

---

## 1. 车机侧的关键事实（DiPlay 实测所得）

### 1.1 仪表屏在 Android 里的身份

- 名字 **`fission_bg_xdjaVirtualSurface`**，逻辑 1920×720，实测活动区 1920×624；属主 `com.xdja.containerservice`（uid 1000）。同尺寸别名 `fission_magicsentry` / `sission_magicsentry`（不同控制器固件）。证据：`common/src/main/java/com/shilapi/xcertplay/DiLink4ClusterDisplay.kt:7-19`
- 判定必须**名字 + 尺寸双精确匹配**，禁止按宽高比猜（`DiLink4ClusterDisplay.kt:14-24`）。
- displayId **不写死**，每次现查：`dumpsys display` 里须同时命中名字、`real 1920 x 720`、`owner com.xdja.containerservice (uid 1000)`、`displayId > 0`，且候选唯一（`common/src/main/java/com/shilapi/xcertplay/AdbClusterRouter.kt:73-81`）。
- 部分固件给 View 报 `displayId 0`（假象），要转去 `dumpsys activity activities` 按 display 段核对任务落点（`docs/DILINK4_CLUSTER.md:20-21`）。

### 1.2 这块屏**只在原厂投屏激活时才存在**

> "BYD exposes the cluster's projection area as public presentation displays owned by [com.xdja.containerservice] … the cluster only shows this display while its projection mode is on, **which DiPlay cannot switch**."
> — `common/src/main/java/com/shilapi/xcertplay/ClusterMapPresentation.kt:37-40`

开关由原厂 `AutoContainer` binder 控制（`service call AutoContainer 2 i32 1000 i32 <16|17|18|39|35>`），注释写明「App 需要 BYD 签名，adb shell 才可以」（`shared/src/main/java/com/shilapi/xcertplay/hud/BydAmapAdapter.kt:17-21,42-62,80-85`）。**第三方 App 打不开它，只能请车主手动开。**

### 1.3 原厂仪表自己有一块「音乐卡」

这是路线 B 的基础：比亚迪的 `BYDAutoInstrumentDevice` 支持写媒体源 / 播放状态 / 歌名，原厂仪表据此渲染那张音乐卡。DiPlay 正是用它把 CarPlay 的歌显示到 DiLink 4 的仪表上。

---

## 2. 三条路线详解

### 2.1 路线 A：在仪表投影面上 `Presentation` 自绘

**做法**：`DisplayManager.getDisplays(DISPLAY_CATEGORY_PRESENTATION)` 里找到那块 1920×720 的 display → `Presentation(context, display)` → 根布局里放自绘卡片 View。

- 该 display 带 `FLAG_PRESENTATION`、非 private，普通 App 能画（DiLink 3 实测："an ordinary app launched there appeared in the cluster's projection area"，`docs/BYD_NAVIGATION.md:44`）。**不需要任何权限声明。**
- DiPlay 的卡片实现在 `common/src/main/java/com/shilapi/xcertplay/ClusterMusicView.kt`（232 行 `onDraw`，零 CarPlay 依赖）+ `ClusterArtworkBackground.kt`（157 行，交叉淡入）+ `ClusterMusicState.kt`（43 行，主线程发布/订阅）。尺寸全部相对 `side` 计算，100% 时 1280×480→144px、1920×720→216px，与速度表同高（`ClusterMusicView.kt:227-230`）。
- 显示策略：换曲后 8 秒（临时）/ 常驻；字幕与封面独立过期；400ms 交叉淡入（`ClusterMusicView.kt:71-104,221-225`）。

**致命前提**：那块 display 只在原厂投屏开着时存在。而原厂投屏通常意味着仪表正被**导航地图**占用 —— 你的播客卡片要去和导航抢那块区域。用户为了看播客名而开导航投屏，体验很怪。

**DiLink 4 上是否有实车证据**：没有。DiPlay 文档明确 DiLink 4 的公共 Presentation 路线「代码支持但未见实车确认」，相关 issue 标为 pending in-car acceptance（`docs/VALIDATION.md:108`）。

### 2.2 路线 B：写原厂仪表音乐卡（推荐）

**做法**：以 adb shell 身份 `app_process` 运行打进自己 APK 的一个工具类，反射调用比亚迪的隐藏 SDK。

```bash
CLASSPATH=<你的 base.apk> app_process /system/bin cn.loveq.podcast.cluster.BydClusterSongTool <source> <state> <base64文本>
```

反射序列（`shared/src/main/java/com/shilapi/xcertplay/hud/BydClusterSong.kt:477-498`）：

```kotlin
ActivityThread.systemMain() → getSystemContext()
Class.forName("android.hardware.bydauto.instrument.BYDAutoInstrumentDevice")
  .getInstance(context)            // 被 BYD 权限拦截时回退到 private 构造器
setMediaState(1007, 0x33F00030, source)             // 媒体源
setMediaState(1007, 0x43E0000A, state)              // 1 播放 / 2 暂停 / 3 停止
setMediaInfo (1007, 0x43FB1008, text.toByteArray(UTF_16LE))  // 歌名，≤255 字节
```

- **为什么必须走 shell**：`BYDAutoInstrumentDevice.getInstance` 会在**调用方**侧检查 `BYDAUTO_INSTRUMENT_COMMON` 权限，普通 App 被挡；autoservice 服务端本身接受 shell 用户（`BydClusterSong.kt:96-101,483-489`）。
- **媒体源取值**：DiPlay 用 `11`（"其他"），这样原厂仪表把卡片归到「其他」音源，不冒用 CarPlay/酷我（`BydClusterSong.kt:104`）。
- **文本格式**：`"标题 — 艺术家"`，按 255 字节 UTF-16LE 截断（约 127 个汉字），且要处理代理对被截断的情况（`BydClusterSong.kt:77-92`）。
- **清卡片**：写空文本 + `state=3`（`BydClusterSong.kt:113-114,350-353`）。
- **成功判定**：不能只看退出码。DiPlay 校验 stdout 里 `source=/state=/text=` 三条结果行齐全、且值为 `0` 或实测到的厂商码 `-2147482648`（`BydClusterSong.kt:411-450`）。
- **节流**：仅在换曲/播放状态变化时写，`onChange` 模式 5 秒去抖、提示音符 3 秒（`BydClusterSong.kt:110-111`）。

**ADB 通道**（`shared/.../adb/LocalAdb.kt`、`AdbKeys.kt`）：

- 连 `127.0.0.1:5555`，纯 ADB 协议；不支持 TLS 无线调试（收到 `STLS` 即 `UNSUPPORTED`，`LocalAdb.kt:207`）。
- RSA 2048 密钥首次使用时生成，存 `noBackupFilesDir/adb`；adbd 发 `AUTH TOKEN`，App 用 SHA-1 DigestInfo 签名（`AdbKeys.kt:24-57`）。
- 只在用户点「检查 ADB 访问」时弹授权框（`mayAsk=true`），后台命令永不触发弹窗，失败退避 30 秒（`BydAdbAccess.kt:22-28`、`BydAdbShell.kt:30-52`）。
- 用户侧操作：车机开发者选项开「网络 ADB」；**没有该选项的固件需用电脑 `adb tcpip 5555`，且每次车机重启都要重做**（`common/src/main/res/values/strings.xml:546`）。DiPlay 自己从不打开 ADB。

**优点**：原厂 UI、原厂位置、不遮车速/警示、无需管布局安全区、不支持封面但足够。**代价**：uid 2000 通道 + 重启失效。

### 2.3 路线 C：厂商合作

腾势 Z9 GT 上线 QQ 音乐时官方说法是「DiLink 智能座舱与 QQ 音乐深度融合，播放状态实时同步至仪表盘」（[IT之家/新浪转载](https://t.cj.sina.com.cn/articles/view/1826017320/6cd6d02802001cdpq)）。这属于商务接入，个人项目拿不到。

---

## 3. 落到 LoveqPodcast 的改造清单

现有素材已经够：`PlaybackService.kt:353-359` 的 `MediaMetadata` 里 `title` / `artist` / `albumTitle` 齐全。

**路线 B 需要新增（约 400 行）**：

| 文件 | 职责 |
|---|---|
| `cluster/BydClusterSongTool.kt` | `object` + `@JvmStatic main`，反射 BYD SDK 写 device 1007。**必须在 ProGuard 里 keep 类名与 main**（app_process 按名字反射） |
| `cluster/BydClusterSong.kt` | 节流、状态缓存、结果校验、文本截断 |
| `cluster/LocalAdb.kt` + `AdbKeys.kt` | ADB 协议客户端 + RSA 认证（可从 DiPlay 移植，注意保留其输入校验） |
| `playback/ClusterBridge.kt` | `Player.Listener.onMediaMetadataChanged` / `onIsPlayingChanged` → 组装 `"单集标题 — 一些事一些情"` → 发布 |

**要点**：

1. **不要做通用 shell 执行器**。只封装三条固定命令（source/state/text），参数做白名单校验（包名正则、整型范围、文本长度），把攻击面压到最小 —— DiPlay 的 `AdbClusterRouter.kt:106-112` 就是范例。
2. **APK 路径**：`app_process` 的 `CLASSPATH` 取 `applicationInfo.sourceDir`（split APK 时要确保是 base）。
3. **截断**：中文 UTF-16LE 每字 2 字节，255 字节 ≈ 127 字；但仪表卡片实际显示宽度远小于此，建议业务层先截到 ~30 字并加省略号，避免截断落在 emoji/代理对中间。
4. **元数据映射**：`title` = 单集标题（如「2024-05-20 第 1234 期」），`artist` = 「一些事一些情」。若希望仪表只显示一段，可只传 title。
5. **停止时机**：`onStop` / 服务销毁 / 用户关闭功能时写空文本 + `state=3`，否则仪表会留一条过期歌名。
6. **功能开关**：默认关闭，设置页写清「需要开启网络 ADB」，未授权时静默降级（只影响仪表，不影响播放）。

**路线 A 的额外工作**（若做）：移植 `ClusterMusicView` / `ClusterArtworkBackground` / `ClusterMusicState` 三个文件（共 432 行，零 CarPlay 依赖），把数据源从 CarPlay 元数据换成你自己的 `Track`；封面从 `artworkData` 解码 → 信箱式补正方形 → 缩到 ≤384px，在 IO 线程做。估算 < 150 行胶水代码。但**前提是用户开了原厂投屏**，且 DiLink 4 上未验证。

---

## 4. 风险与坑（实测记录）

| 坑 | 说明 | 出处 |
|---|---|---|
| 固件差异 | 同一块屏在不同控制器固件下有 3 个别名；尺寸也可能是 1280×480 | `DiLink4ClusterDisplay.kt:11-24` |
| 显示 id 不稳 | 不能假定 display 1；冷启动后需原厂投屏一次才存在 | `docs/DILINK4_CLUSTER.md:16-19` |
| 文本硬上限 | 255 字节 UTF-16LE，超出直接判失败 | `BydClusterSong.kt:77-78,496` |
| 成功码特殊 | 厂商返回 `-2147482648` 也算成功 | `BydClusterSong.kt:413-415` |
| 抢焦点 | DiLink 4 仪表窗口会抢焦点；起太早会让中控先按小尺寸连、之后又重连 | `ClusterLaunchGate.kt:3-7` |
| 透明/不聚焦 | 路线 A 必须透明 + `FLAG_NOT_FOCUSABLE` + 清 `FLAG_DIM_BEHIND`，否则盖住工厂仪表 | `AdbClusterActivity.kt:34-37` |
| OEM 覆盖层 | 即使画上去，某些固件的原厂覆盖层/裁切仍可能盖住卡片 | `docs/CLUSTER_MUSIC_CARD.md:15-17` |
| 重启失效 | 网络 ADB 授权随车机重启失效；部分 UI 7.0 固件开关保持"开"但 5555 无人监听 | `docs/RELEASE-NOTES-0.2.22.md:30` |

**安全**：一旦封装 ADB 通道，你的 App 对车机就有 uid 2000 能力。即使你自己只调三条命令，用户装的是一个**具备 shell 能力的 APK**。建议在 README/设置页明示，并且不提供任何形式的命令透传入口。

---

## 5. 建议的实车验证顺序

不必先写代码，用 adb 手工验证一遍最省事：

1. 车机上开「网络 ADB」，电脑 `adb connect <车机IP>:5555`（或 `adb connect 127.0.0.1:5555` 在车机本机 shell 内）。
2. 先确认 SDK 类存在：
   ```bash
   adb shell "cmd package list packages | grep -i bydauto"
   adb shell "dumpsys package android.hardware.bydauto.instrument | head"
   ```
3. 手工跑一次写入（把 APK 推到车机 `/data/local/tmp/` 或直接用已安装 App 的 base.apk）：
   ```bash
   adb shell "CLASSPATH=/data/app/~~xxx/cn.loveq.podcast-xxx/base.apk app_process /system/bin cn.loveq.podcast.cluster.BydClusterSongTool 11 1 $(echo -n '测试 — 一些事一些情' | base64)"
   ```
   看仪表音乐卡是否出现该文本、source=11 是否被接受。
4. 再验证 `state=2`（暂停）与空文本 + `state=3`（清除）的表现。
5. 最后接 MediaSession：确认换集时卡片刷新、暂停/恢复状态正确、杀进程后不留残影。

---

## 6. 参考

- DiPlay 仓库：<https://github.com/shihabal3amri/DiPlay>
  - `docs/DILINK4_CLUSTER.md`、`docs/CLUSTER_MUSIC_CARD.md`、`docs/CLUSTER_PLAYER.md`、`docs/BYD_NAVIGATION.md`、`docs/PLATFORM21_CLUSTER.md`
  - `shared/src/main/java/com/shilapi/xcertplay/hud/BydClusterSong.kt`（原厂音乐卡写入，本文核心依据）
  - `common/src/main/java/com/shilapi/xcertplay/ClusterMusicView.kt` / `ClusterArtworkBackground.kt` / `DiLink4ClusterDisplay.kt`
- 前身实现（Direct `am start-activity --display`）：<https://github.com/Hanxu4131/BYD-CarPlay>
- 车机逆向笔记（仪表是独立 Qt/QML 系统）：<https://github.com/wheregoes/byd-dolphin-hacking>
- 相邻社区项目：`lingshou`（DiLink 4 仪表卡片）、`迪伴`（3.0/4.0 仪表显示歌名）、`BYDMate`
- OEM 合作案例：<https://t.cj.sina.com.cn/articles/view/1826017320/6cd6d02802001cdpq>
