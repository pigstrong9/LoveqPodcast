<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="84" height="84" alt="LoveqPodcast" />

# 一些事一些情 · 播客播放器

**听节目这件事，不该被一堆用不上的功能挡住。**

官方 App 里商城、推送、任务一应俱全，真正每天用的只有「听节目」。<br/>
LoveqPodcast 把这一件事单独做出来：2300+ 期节目直达，记住进度、后台播、能搜索，**专为比亚迪 DiLink 车机适配**，手机上同样好用。

无账号也能浏览，无商城、无推送、无广告、不收集数据。只解析官网公开页面，不逆向官方 App。

<p>
  <a href="https://github.com/pigstrong9/LoveqPodcast/releases/latest">
    <img src="https://img.shields.io/github/v/release/pigstrong9/LoveqPodcast?label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC&amp;color=e11d48&amp;style=flat-square" alt="Latest Release" />
  </a>
  <a href="https://github.com/pigstrong9/LoveqPodcast/releases">
    <img src="https://img.shields.io/github/downloads/pigstrong9/LoveqPodcast/total?label=%E6%80%BB%E4%B8%8B%E8%BD%BD&amp;color=10b981&amp;style=flat-square" alt="Downloads" />
  </a>
  <img src="https://img.shields.io/badge/%E5%B9%B3%E5%8F%B0-DiLink%204.0%20%7C%20Android%207%2B-334155?style=flat-square" alt="Platform" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-6366f1?style=flat-square" alt="MIT License" />
  </a>
</p>

<p>
  <a href="#下载安装">下载安装</a> ·
  <a href="#功能">功能一览</a> ·
  <a href="#车机适配dilink-40">车机适配</a> ·
  <a href="#仪表盘同步实验">仪表盘同步</a> ·
  <a href="#常见问题">常见问题</a>
</p>

<br/>

<img src="screenshots/04-split-screen.jpg" width="100%" alt="横屏三栏：分类边栏 ｜ 节目列表 ｜ 播放面板" />

</div>

---

> ⚠️ **非官方声明**
>
> 本应用是非官方第三方客户端，与 LoveQ 官网及《一些事一些情》节目方无任何隶属关系。节目内容版权归原作者所有。本应用不存储、不分发任何音频，仅代为访问官网公开链接。非商业用途。如权利人认为不妥，可在[项目仓库提 Issue](https://github.com/pigstrong9/LoveqPodcast/issues) 联系，我将立即停止分发并下架。

---

## 功能

- **2003 年至今全部节目**：直接读官网 `program.html` 的分类列表，下拉刷新、按年份跳转；2300+ 期都在。
- **记忆播放进度**：每 5 秒落盘一次，换集、杀进程、车机重启都不丢；听完自动标记。
- **后台播放 + 通知栏控制**：Media3 的 `MediaSessionService`，锁屏、方向盘按键、系统媒体控件都能暂停与拖进度；导航播报时自动让路。
- **启动接着上次听**：打开应用直接续播上次那期（可在设置里关）；列表也会定位到那一期所属的分类与位置，不用再去翻。
- **全库搜索**：输入标题或日期即时匹配 2300+ 期；首次启动后台建索引，之后只做增量刷新。
- **筛选连续浏览**：选定某月后上下滑动自动续接相邻月份；历史月份本地缓存，重复跳转不再联网。
- **收听缓存**：听过的片段自动存本地（上限 2 GB，LRU 淘汰），重听、回退 30 秒不耗流量；边栏常驻显示占用，可一键清理。
- **倍速与跳过空白**：0.75× ~ 3.0× 全局记忆；片头/片尾各可选跳过 2–5 分钟。
- **收听历史**：按时间倒序，可筛「在听 / 听完」。
- **应用内升级**：检查 GitHub 新版本 → 下载 → 校验哈希与签名与版本号 → 交给系统安装器。

<table>
  <tr>
    <td width="50%"><img src="screenshots/03-episode-list.jpg" alt="节目列表" /><br/><sub><b>节目列表</b>：年份胶囊 + 继续收听卡片常驻顶部</sub></td>
    <td width="50%"><img src="screenshots/02-player-fullscreen.jpg" alt="全屏播放" /><br/><sub><b>全屏播放</b>：方形主持人封面 + 30s 快退快进 + 倍速分段</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="screenshots/01-player-settings.jpg" alt="播放设置" /><br/><sub><b>播放设置</b>：倍速、跳过空白、音量增强、睡眠定时</sub></td>
    <td width="50%"><img src="screenshots/04-split-screen.jpg" alt="横屏分屏" /><br/><sub><b>横屏三栏</b>：DiLink 上分类、列表、播放一步触达</sub></td>
  </tr>
</table>

---

## 下载安装

1. 打开 [Releases](https://github.com/pigstrong9/LoveqPodcast/releases/latest) 下载最新 `LoveqPodcast-vX.Y.Z.apk`。
2. 传到手机或车机安装（车机需在设置里允许「安装未知来源应用」）。
3. 已装旧版可直接覆盖安装：**进度、离线缓存、收听历史都会保留**（签名一致才能覆盖，官方 Release 的包都是同一张证书）。

> 车机装不上？DiLink 4 的「安装未知应用」页面可能不存在，应用内升级走的是兼容路径；也可用浏览器下载后手动安装。

### 关于车机的「网络 ADB」

只有**仪表盘同步**这一个实验功能需要它（见下节），其余功能完全不需要开 ADB。

---

## 车机适配（DiLink 4.0）

- **横屏三栏**：≥880dp 时渲染为「左侧分类边栏 ｜ 节目列表 ｜ 右侧深色播放面板」，顶栏与 Tab 全部收进边栏，列表顶到头，播放/倍速/续播一步触达。
- **系统分屏**：`resizeableActivity` + 自适应断点，DiLink 左右分屏取半幅时自动回退单栏（logo 行 + 胶囊分类 + 底部迷你播放条）；旋转/分屏不重载界面。
- **日夜模式跟随**：DiLink 的日夜切换不一定同步到 Android 的 `uiMode`，会优先读车机 Secure 设置；读不到再回退系统值。
- **车机可读**：字号整体放大一档，触控目标 ≥ 44dp，播放键 82dp，进度条热区 30dp。
- **低版本兼容**：`minSdk 24`（Android 7+），覆盖 DiLink 4.0（Android 10）及更早车机；无 Google 服务依赖，装 APK 即用。

---

## 仪表盘同步（实验）

把正在播放的那期节目推送到**比亚迪仪表盘的原厂音乐卡**上，显示成 `《每周一车》发错群的尴尬经历 — 2026.10.12`。

- 设置 →「车机仪表盘」→「同步到仪表盘」。**只在识别到比亚迪 DiLink 车机时才出现**（手机上不显示）。
- 打开时会在车机上弹一次「允许调试」，点允许即可；之后换集、暂停会自动同步。
- 实现方式：车机本机 `127.0.0.1:5555` ADB → `app_process` 反射 `BYDAutoInstrumentDevice` 写设备 1007 的媒体源/状态/文本（UTF-16LE ≤255 字节）。
- 前置条件：车机需开启「网络 ADB」。**车机重启后授权失效**，需要再点一次「重新授权」；个别固件没有该开关，那就用不了。
- 仪表卡只接受一行文本，**没有封面**；超过 255 字节会截断（不会切坏 emoji）。

设计与实车实测依据、踩坑记录见 [`docs/research/2026-12-06-dilink4-cluster-nowplaying.md`](docs/research/2026-12-06-dilink4-cluster-nowplaying.md)。

---

## 隐私与安全

- **只访问官网公开页面**：列表读 `program.html`，播放地址从 `program_download-<id>.html` 解析官方签名直链（有时效，过期自动重取）。不逆向官方 App，不复制其接口签名算法。
- **不收集、不上传**：无统计、无埋点、无账号体系。播放进度、缓存、设置全部只存在本机。
- **登录可选**：平时浏览不需要登录；官网要求登录时可在应用内登录，**密码只提交给官网，不保存**。
- **礼貌抓取**：全局请求闸门（≤2 请求/秒）、抓取间隔 1.5 秒、被 405 后按 30min→6h 阶梯冷却并落盘跨重启 —— 被拒就退让，不绕过。

---

## 常见问题

**Q：为什么不做「下载/导出音频」？**
A：节目音频由官网及其 CDN 分发，本应用只代为播放，不做转存与二次分发。

**Q：车机上文字太小 / 点不准？**
A：车机分支已整体放大字号与触控区域。如果仍不够，去设置里看是否处于分屏（半幅）模式 —— 分屏会回退单栏布局。

**Q：仪表盘打开了但状态一直停在「正在申请授权」？**
A：先确认车机开发者选项里的「网络 ADB」已开启；然后点状态行下方出现的「重新授权」，在车机弹窗上点允许。若仍失败，设置页那行状态会写明卡在哪一步（连不上 / 未授权 / 写入失败原因）。

**Q：应用内升级提示「校验失败」？**
A：三种可能：下到的包不完整（镜像截断）、签名与已装包不一致、或版本号没有严格增大。建议直接去 Releases 手动下载覆盖安装。

---

## 目录结构

```
app/src/main/java/cn/loveq/podcast/
├── data/       # 官网解析、索引、限流、下载、更新、进度存储
├── playback/   # Media3 播放服务、队列、缓存、音量增强、睡眠定时
├── cluster/    # 车机仪表盘同步（ADB 客户端、app_process 工具、卡片文本）
└── ui/         # Compose 界面：列表、播放面板、搜索、设置、历史
app/src/test/   # JVM 单测（解析、限流、进度、ADB 协议、API 级别护栏）
docs/           # 研究与发布说明
```

---

## 从源码构建

```bash
# 单元测试（不碰模拟器/真机）
./gradlew :app:testDebugUnitTest --console=plain

# 正式包（R8 压缩 + 资源裁剪）
./gradlew :app:assembleRelease --console=plain
# 产物：app/build/outputs/apk/release/app-release.apk
```

签名读项目根目录的 `keystore.properties`（不入库，模板见 `keystore.properties.example`）。

发版由 GitHub Actions 完成：推 `v<versionName>` 的 tag 即自动跑单测、用正式密钥签名打包、建 Release 挂 APK。详见 [`docs/RELEASING.md`](docs/RELEASING.md)。

---

## 许可与声明

### 开源许可

本项目原创代码以 **MIT 许可证**发布，详见 [LICENSE](LICENSE)：可自由使用、修改、分发、商用，只需保留版权声明。

> **注意**：MIT 只覆盖**代码本身**。「一些事一些情」名称、节目音频、主持人封面/logo 等内容的版权归原作者及官网所有，不在本许可证范围内。

### 非官方与使用声明

- **非官方项目**：LoveqPodcast 是个人开源工具，与 LoveQ 官网及《一些事一些情》节目方无任何隶属、授权或合作关系。文中提及的「LoveQ」「一些事一些情」等名称与标识归各自所有者所有，仅作兼容性说明。
- **合规使用**：请仅访问官网公开页面，并自行确认符合当地法规与网站条款。本软件按「现状」提供，不承担因使用引起的任何损失。
- **关于抓取**：本项目不绕过官网的任何访问限制。若收到权利人或官网的异议，会立即停止分发并下架。
