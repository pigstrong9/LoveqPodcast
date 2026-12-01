# LoveqPodcast HeroUI 重设计 — 设计规格

- 日期：2026-12-01
- 分支：`design/heroui-redesign`（基线 main @ `2a86a0b`）
- 状态：视觉定稿（A 方案 · 冷灰调性），待实现评审与 writing-plans
- 原型：`design/heroui-prototype.html`（单文件，无外部依赖）
- 对比页：`design/heroui-ab-compare.html`

> **术语说明**：本文的 "HeroUI" 指**视觉设计语言**（圆角、层次阴影、segmented/switch 等控件形态、token 化配色），不是 HeroUI React 组件库（前身 NextUI）。原型为手写 HTML/CSS/JS 单文件，未引入任何 HeroUI 或第三方组件库；目标是 Android 端，最终落地使用 Jetpack Compose + Material3，同样不使用 HeroUI 控件。分支与文件名中的 "heroui" 仅为风格标识。

## 1. 设计决策

### 1.1 A/B 结论

针对浅色主题三个中性 token 做过 A/B 对比：

| 方案 | 画布 | 侧栏/次级面 | 主文字 | 结论 |
|---|---|---|---|---|
| A（采用）| `#f4f5f7` | `#f8f9fb` | `#18181b` | Tailwind zinc 冷灰，中性克制，卡片层级分明 |
| B（弃用）| `#F6F3F7` | `#EAE4EC` | `#241E28` | 偏暖紫，画布与侧栏差值过小，三栏层级偏弱 |

**定稿 A**：全局统一冷灰（zinc）调性。品牌红 `#e50012` 仍是唯一强调色；深色播放面板固定、不跟随系统主题，但同样使用 zinc 中性阶梯，不引入紫调。

### 1.2 冷灰化修正（本次落地）

原型初版在深色部分残留紫调，本次统一为 zinc：

| Token | 修正前 | 修正后 |
|---|---|---|
| `--player` | `#17151a` | `#18181b` |
| `--player-2` | `#24212a` | `#27272a` |
| `--player-3` | `#312c38` | `#3f3f46` |
| `--player-muted` | `#b7b0c0` | `#a1a1aa` |
| dark `--bg` | `#101013` | `#09090b` |
| dark `--surface` | `#19191e` | `#18181b` |
| dark `--surface-2` | `#202027` | `#27272a` |
| dark `--surface-3` | `#292930` | `#3f3f46` |
| dark `--text` | `#f4f4f5` | `#fafafa` |
| dark `--border` | `#2d2d35` | `#27272a` |
| dark `--border-strong` | `#3f3f46` | `#52525b` |
| 手机边框 | `#1b1b1f` | `#18181b` |
| 封面角标底 | `rgba(15,14,18,.62)` | `rgba(24,24,27,.62)` |

## 2. 设计令牌（定稿）

### 2.1 浅色主题 `:root`

```
强调色  --primary #e50012 / --primary-hover #b70d14 / --primary-soft #fdecea / --primary-border #f0b6b2
基底    --bg #f4f5f7 / --surface #ffffff / --surface-2 #f8f9fb / --surface-3 #eef0f4
文字    --text #18181b / --text-2 #3f3f46 / --muted #71717a / --faint #a1a1aa
描边    --border #e4e4e7 / --border-strong #d4d4d8
成功    --success #16794a / --success-soft #e8f7ef
舞台    --stage #e9eaee / --stage-dot rgba(24,24,27,.09)
```

### 2.2 深色主题 `body[data-theme="dark"]`

```
强调色  --primary #ff2335 / --primary-hover #ff5563 / --primary-soft #34171b / --primary-border #7f2b33
基底    --bg #09090b / --surface #18181b / --surface-2 #27272a / --surface-3 #3f3f46
文字    --text #fafafa / --text-2 #d4d4d8 / --muted #a1a1aa / --faint #71717a
描边    --border #27272a / --border-strong #52525b
成功    --success #4ade80 / --success-soft #14291d
舞台    --stage #09090b / --stage-dot rgba(255,255,255,.08)
```

### 2.3 播放器（固定深色，不跟随主题）

```
--player #18181b / --player-2 #27272a / --player-3 #3f3f46
--player-text #ffffff / --player-muted #a1a1aa / --player-border rgba(255,255,255,.1)
```

### 2.4 圆角与动效

```
--radius-sm 10px / --radius-md 14px / --radius-lg 20px / --radius-xl 28px
--ease cubic-bezier(.2,.8,.2,1)
```

## 3. 布局与组件

### 3.1 车机横屏（`data-device="car"`）

- 画布 `min(1440px, 100vw-48px) × min(810px, 100vh-150px)`，最小高 620，圆角 24。
- 三栏：232px 分类边栏 + 节目列表（弹性）+ 380px 深色播放面板。
- 边栏：品牌（`loveq_logo.png`）、栏目导航、工具入口、缓存卡片（127.6 MB / 2 GB）。
- 列表：继续收听卡、年份 chip、节目卡（序号/标题/日期/进度/操作）。
- 播放面板：封面（`hosts_cover.png`）、标题、seek、±30s、播放/暂停、倍速、播放设置。

### 3.2 手机竖屏（`data-device="phone"`）

- 画布 390 × min(844px, 100vh-150px)，最小高 640，8px 边框 `#18181b`，圆角 42。
- 单栏：状态栏（19:46 / 信号 / Wi-Fi / 电量）+ 品牌头 + 栏目 chips + 列表。
- mini player：底部浮层（封面 / 标题 / 进度 / 播放），点击展开全屏播放器。
- 全屏播放器：覆盖层 `.player-view.view`，封面 + 标题 + seek + 控制 + 动作区。

### 3.3 四个页面

| 页面 | 标识 | 要点 |
|---|---|---|
| 首页 | `home` | 分类切换、选集、继续收听、年份归档 |
| 播放 | `player` | 车机为侧栏面板；手机为全屏覆盖层；进度/±30s/倍速/睡眠定时 |
| 搜索与历史 | `search` | 实时标题/日期过滤、历史筛选（全部/在听/听完） |
| 设置 | `settings` | 主题、隐藏状态栏、区分《哇！小事情》、启动续播、检查新集、默认倍速、缓存、自动下载、账号、更新、关于 |

## 4. 交互契约

- 设备切换：`data-device` = car / phone。
- 页面切换：`data-page` = home / player / search / settings；`.view.active` 控制显隐。
- 主题切换：切换 `data-theme`，同步 `theme-icon`（moon/sun）与设置页 `theme-value`。
- 栏目切换：车机 `.category-nav` / 手机 `.category-chips`，更新 `page-title` + `page-meta`（由 `categoryMeta()` 生成，避免串页）。
- 选集：`selectEpisode(id)` 同步 `now-title` / `mini-title` / `hero-title` 与进度显示。
- 播放：`togglePlay()` 模拟进度；`seekBy(±30)`；`cycleSpeed()` 倍速循环。
- 搜索：`#search-input` 输入即过滤；历史 chip 切换 `aria-pressed`。
- 设置开关：`.switch[data-action="switch"]` 切换 `aria-checked` + toast。

## 4.5 Compose 控件对齐（2026-12-01 落地）

不引入任何第三方 UI 库，用 Material3 + 自定义 `LoveqPalette` token 实现原型 A 方案的控件形态。

### Token 扩展

`LoveqPalette` 新增三个字段，对应原型 `--border` / `--border-strong` / `--surface-3`：

| 字段 | 浅色 | 深色 |
|---|---|---|
| `border` | `#E4E4E7` | `#27272A` |
| `borderStrong` | `#D4D4D8` | `#52525B` |
| `surface3` | `#EEF0F4` | `#3F3F46` |

### 四类控件改动

| 控件 | 文件 | 对齐内容 |
|---|---|---|
| Segmented / chips | `CategoryNav.kt`、`SearchPanel.kt` | 分类胶囊：选中红底白字，未选中白底 + 1px `border` + muted 字，圆角 999；历史 FilterChip：选中 `RedWash` + `Red` 字，未选中白底 + muted 字，圆角 999；保留 44dp 触控热区 |
| 卡片 | `EpisodeList.kt` | 节目卡圆角 16→15dp；选中 1px `Red` 边框 + `RedWash` 底，未选中 1px `border` 描边；继续收听卡圆角 18→20dp |
| 开关 | `PlaybackSettingsSheet.kt`、`AppDialogs.kt` | PillSwitch 尺寸 34×20→42×24，thumb 16→18dp，圆角 999；M3 Switch 指定 `checkedTrackColor=Red`、`uncheckedTrackColor=BorderStrong`、thumb 白 |
| 进度条 | `EpisodeList.kt`、`SearchPanel.kt`、`UpdateSection.kt`、`PlaybackSettingsSheet.kt` | 高度统一 4dp、圆角 999；轨道 `Surface3`（浅色）/ `PlayerTrack`（深色面板）；填充 `Red` 或白（继续收听卡） |

### 细对齐补充（文本按钮 / 搜索框 / 空状态）

| 控件 | 文件 | 对齐内容 |
|---|---|---|
| 搜索框 | `SearchPanel.kt` | `OutlinedTextField` 圆角 16→14dp；白底 + 1px `border` 描边；聚焦时 indicator 为 `Red`、cursor `Red`、leading icon `Muted`、placeholder `Faint`、输入 `Ink` |
| 空状态 | `SearchPanel.kt` | `EmptyHint` 从裸文本改为白底卡片 + 1px `BorderStrong` 描边 + 16dp 圆角 + 48/32 padding + `Muted` 字 |
| 危险按钮 | `AppDialogs.kt` | 两处"清理缓存" TextButton 从裸红字改为 `danger-button`：10dp 圆角、`RedWash` 底、1px `RedEdge` 描边、`Red` 字；disabled 态 `Faint` 字 |

普通文本按钮（"回到顶部" / "取消" / "关闭" / 更新操作）保持 M3 TextButton + `Red`/`Muted` 字，与原型轻量文本按钮一致。

### 验证

`JAVA_HOME=C:/Users/pigstrong/.jdks/jbr-21.0.11 ./gradlew compileDebugKotlin --offline` → EXIT:0（两轮：四类控件 + 细对齐补充），无残留暖紫硬编码。

## 4.6 原型布局完整复刻（2026-12-01 追加）

用户审阅反馈"与原型差异太大"，追加结构性复刻（此前仅 token 微调）。

| 模块 | 文件 | 复刻内容 |
|---|---|---|
| 侧栏 | `CategoryNav.kt`、`AppScreen.kt` | 分类区与工具区之间加 1px 分隔线；缓存从纯文字改为卡片（标题 + 数值 + 5dp 进度条）；`Sidebar` 新增 `cacheFraction` 参数 |
| 主标题区 | `EpisodeList.kt` | 车机宽屏加大标题：品牌 logo +「一些事一些情」+「FM97.4 · 2003 至今」+ 分类大标题 +「2459 期 · 新到旧」；年份行改为「按日期归档」避免期数重复 |
| 继续收听卡 | `EpisodeList.kt` | EQ 动画条改为 hosts_cover 封面方图（58dp / 14dp 圆角），保留红底、标题、进度、白色圆形播放按钮 |
| 节目卡 | `EpisodeList.kt` | 加两位序号 01/02（车机）；右侧统一圆形播放按钮：当前播放红底圆角方按钮（播放中显示 EQ），普通卡灰底播放图标，进度条与已听态保留 |
| 播放面板 | `PlayerPanel.kt` | 封面加左下角胶囊角标「一些事一些情」（黑 62% 底 + 白 16% 描边）；播放按钮 82→76dp |

验证：`compileDebugKotlin` / `testDebugUnitTest` / `assembleRelease` EXIT:0；release APK 安装平板后截图确认，布局与原型高度一致。

**安装坑**：`connect.py --device tablet --shell "install -r <Windows路径>"` 会在设备 shell 里找不到路径而静默失败（`lastUpdateTime` 不更新）。必须用本机 adb：`adb -s <serial> install -r <Windows路径>`。

## 4.7 设置页分组卡片复刻（2026-12-01 二轮审阅）

用户二轮反馈"主要是设置界面差异"。对照原型 `.settings-group` 结构，重构 `AppDialogs.kt` 设置首页：

- 新增 `SettingsGroup`：每组一个白底卡片（1px `Border` 描边 + 16dp 圆角），组标题在卡片内顶部，行间 1px 分隔线。
- 新增 `SettingRow`：左侧 34dp 方形图标（`Surface3` 底 + `Muted` 图标）+ 标题 + 描述 + 右侧控件。
- `SwitchRow` 加 `icon` 参数，复用 `SettingRow` 外壳；主题选择从 segmented 改为右侧「浅色 ›」TextButton（点击循环 SYSTEM→LIGHT→DARK）。
- 保留项目特有项「跳过空白时长」（原型无此设置），放在播放组内。

验证：编译 EXIT:0，release 构建 EXIT:0，平板真机截图确认浅色/深色设置页均与原型分组卡片结构一致；构建后已执行 `gradlew --stop`，无 java daemon 残留。

## 5. 素材与依赖

- 无外部 JS/CSS 依赖，未使用 HeroUI 或任何第三方 UI 控件库；图标为内联 SVG sprite（`<symbol>` + `<use>`），控件形态为手写 CSS 仿 HeroUI 风格。
- 封面相对路径：`../app/src/main/res/drawable-nodpi/hosts_cover.png`。
- Logo 相对路径：`../app/src/main/res/drawable/loveq_logo.png`。
- 预览需从项目根启动本地服务（相对路径依赖），例如 `python -m http.server 4173`。

## 6. 验证记录

- 浏览器实测：设备/主题/四页面切换正常；搜索「每周」=3 条；栏目「每周一车」=36 期；选集后 mini/now 标题同步；控制台 0 error / 0 warning。
- 本次修正后：全局颜色扫描无紫调残留；html/cover/logo 均返回 200。
- 截图受当前环境显示面限制未出图，改以本地服务 DOM/资源校验为准。

## 7. 后续待办

1. 用户视觉审阅（本文档 + 原型对比页）。
2. writing-plans：把设计语言拆解为 Compose 实现计划（主题 token、`AppScreen`/`CategoryNav`/`EpisodeList`/`PlayerPanel` 等）。
3. Compose 落地（同分支），不引入新依赖，沿用 Material3 + 现有主题结构。
4. 自检：编译（需 `JAVA_HOME=C:/Users/pigstrong/.jdks/jbr-21.0.11`）、单测、关键路径走查。
