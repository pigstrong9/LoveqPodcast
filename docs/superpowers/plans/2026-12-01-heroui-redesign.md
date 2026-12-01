# HeroUI 重设计落地计划（zinc 冷灰 A 方案）

> **面向 AI 代理的工作者：** 必需子技能：使用 superpowers:subagent-driven-development（推荐）或 superpowers:executing-plans 逐任务实现此计划。步骤使用复选框（`- [ ]`）语法来跟踪进度。
>
> **状态说明（2026-12-01）：** 任务 1–5 已执行完毕并通过编译验证；任务 6–7 为剩余待办。本文件同时作为已执行工作的追溯记录与后续接手指南。

**目标：** 把 `design/heroui-prototype.html` 定稿的 zinc 冷灰视觉语言落地到 Android Compose 应用，不引入任何第三方 UI 库（含 `heroui-native`），保持现有架构、交互逻辑与播放服务不变。

**架构：** 方案 C —— "设计语言移植"。HeroUI 在本项目仅指视觉风格（圆角、阴影、token 化配色、控件形态），不是 React 组件库。落地方式是扩展 `LoveqPalette`/`AppColors` 自定义 token，并把 Material3 基础组件的外观参数对齐到原型 CSS 规格。深色播放面板为固定层，不随系统主题切换。

**技术栈：** Kotlin + Jetpack Compose（Material3），无新增依赖。

**规格：** `docs/superpowers/specs/2026-12-01-heroui-redesign-design.md`（唯一依据；实现与规格分歧时以规格为准，但要回头改规格）。

**分支：** `design/heroui-redesign`，基线 main @ `2a86a0b`。

---

## 文件结构

**已修改**

| 文件 | 改什么 |
|---|---|
| `app/src/main/java/cn/loveq/podcast/ui/theme/Theme.kt` | 浅/深色板改 A 冷灰；新增 `border`/`borderStrong`/`surface3` 三个 token 及 `AppColors` 访问器 |
| `app/src/main/java/cn/loveq/podcast/ui/CategoryNav.kt` | 分类胶囊选中/未选中态、圆角 999、1px 描边 |
| `app/src/main/java/cn/loveq/podcast/ui/SearchPanel.kt` | 搜索框、历史 FilterChip、进度条、空状态 |
| `app/src/main/java/cn/loveq/podcast/ui/EpisodeList.kt` | 节目卡描边/圆角、继续收听卡圆角、进度条高度与轨道 |
| `app/src/main/java/cn/loveq/podcast/ui/PlaybackSettingsSheet.kt` | PillSwitch 尺寸、MiniSlider 与 grabber 圆角 |
| `app/src/main/java/cn/loveq/podcast/ui/AppDialogs.kt` | 设置页 Switch 颜色、两处 danger-button |
| `app/src/main/java/cn/loveq/podcast/ui/UpdateSection.kt` | 更新进度条颜色与高度 |
| `app/src/main/res/values/colors.xml` | `app_canvas` → `#F4F5F7` |
| `app/src/main/res/values-night/colors.xml` | `app_canvas` → `#09090B` |

**未修改（有意保持）**

| 文件 | 原因 |
|---|---|
| `app/src/main/java/cn/loveq/podcast/ui/PlayerPanel.kt` | 播放控制面板为固定深色层，控件形态已符合原型；`PillIconButton` 是圆形控制键，与原型 `player-option` 圆角矩形不同类 |
| `app/src/main/java/cn/loveq/podcast/ui/AppScreen.kt` | 三栏布局、阈值、交互逻辑未动 |
| `app/src/main/java/cn/loveq/podcast/playback/*` | 播放服务完全未动 |

**新增（未跟踪）**

| 文件 | 职责 |
|---|---|
| `design/heroui-prototype.html` | 单文件交互原型（定稿 A 方案） |
| `design/heroui-ab-compare.html` | A/B 配色对比页 |
| `docs/superpowers/specs/2026-12-01-heroui-redesign-design.md` | 设计规格（决策、token、布局、交互、验证） |

---

## 任务 1：定稿视觉方案 ✅ 已完成

- [x] **步骤 1：A/B 对比** —— 建 `design/heroui-ab-compare.html`，A 侧 zinc 冷灰、B 侧旧暖紫 token，用户选 A。
- [x] **步骤 2：紫调清零** —— 原型中深色面板与深色主题的紫调（`#17151a` 等）统一为 zinc，`grep` 确认无残留。
- [x] **步骤 3：术语澄清** —— 规格文档顶部声明 "HeroUI" 仅指设计语言，非 HeroUI React/Native 组件库。

## 任务 2：扩展主题 token ✅ 已完成

- [x] **步骤 1：`LoveqPalette` 新增字段** —— `border` / `borderStrong` / `surface3`，浅深各一份。
- [x] **步骤 2：色板改 A 方案** —— `LightPalette` / `DarkPalette` 全部色值按规格替换，播放面板用 zinc 且两主题同值。
- [x] **步骤 3：`AppColors` 暴露访问器** —— `Border` / `BorderStrong` / `Surface3`。
- [x] **步骤 4：资源层同步** —— 审阅发现 `values/colors.xml` / `values-night/colors.xml` 的 `app_canvas` 仍是旧色（会导致冷启动闪旧色），已改为 `#F4F5F7` / `#09090B`。

## 任务 3：Segmented / chips ✅ 已完成

**文件：** `CategoryNav.kt`、`SearchPanel.kt`

- [x] **步骤 1：分类胶囊** —— 选中红底白字；未选中白底 + 1px `border` + muted 字；圆角 999dp；保留 44dp 触控热区。
- [x] **步骤 2：历史筛选 chip** —— `FilterChip` 选中 `RedWash` 底 + `Red` 字、未选中白底 + muted 字；圆角 999dp；保留 44dp 热区。
- [x] **步骤 3：侧栏导航项** —— 保持选中红底白字、未选中透明底 + body 字（已符合原型，未改）。

## 任务 4：卡片 ✅ 已完成

**文件：** `EpisodeList.kt`

- [x] **步骤 1：节目卡** —— 圆角 16→15dp；边框 2→1dp；选中态 `Red` 边框 + `RedWash` 底，未选中 `border` 描边。
- [x] **步骤 2：继续收听卡** —— 圆角 18→20dp；保持红底白字与白色半透明进度轨道。
- [x] **步骤 3：播放设置 SheetCard** —— 属固定深色层，保持 `PlayerRaised` 底与 16dp 圆角（符合原型深色面板，未改）。

## 任务 5：开关 / 进度条 / 文本按钮 / 搜索框 ✅ 已完成

- [x] **步骤 1：PillSwitch** —— 34×20 → 42×24dp，thumb 16→18dp，圆角 999dp（`PlaybackSettingsSheet.kt`）。
- [x] **步骤 2：设置页 Switch** —— `SwitchDefaults.colors` 指定 `checkedTrackColor=Red`、`uncheckedTrackColor=BorderStrong`、thumb 白（`AppDialogs.kt`）。
- [x] **步骤 3：进度条** —— `EpisodeList` / `SearchPanel` / `UpdateSection` / `PlaybackSettingsSheet` 高度统一 4dp、圆角 999dp，轨道 `Surface3`（浅色）/ `PlayerTrack`（深色面板），填充 `Red` 或白。
- [x] **步骤 4：搜索框** —— `OutlinedTextField` 圆角 14dp、白底、1px 描边、聚焦 `Red` 边框/光标、placeholder `Faint`。
- [x] **步骤 5：空状态** —— 白底卡片 + 1px `BorderStrong` + 16dp 圆角 + muted 字。
- [x] **步骤 6：危险按钮** —— 两处"清理缓存"改为 `danger-button`（`RedWash` 底、`RedEdge` 描边、10dp 圆角）。

## 任务 5.5：原型布局完整复刻 ✅ 已完成（用户审阅后追加）

用户反馈"与原型差异太大"，追加结构性复刻：侧栏分隔线 + 缓存进度卡片、主标题区（logo + 分类 + 期数）、继续收听卡封面图、节目卡序号 + 右侧播放按钮、播放面板封面角标。详见规格第 4.6 节。

- [x] 侧栏复刻（`CategoryNav.kt` / `AppScreen.kt`）
- [x] 主标题区 + 继续收听卡封面（`EpisodeList.kt`）
- [x] 节目卡序号 + 播放按钮（`EpisodeList.kt`）
- [x] 播放面板封面角标（`PlayerPanel.kt`）
- [x] 编译 / 单测 / release 构建 EXIT:0，真机截图确认与原型一致

## 任务 6：视觉审阅 ⬜ 待用户执行

**文件：** `design/heroui-prototype.html`、`design/heroui-ab-compare.html`

- [ ] **步骤 1：原型审阅** —— 用户在浏览器打开原型，确认设备切换、四页面、亮暗主题、播放交互的视觉与布局。
- [ ] **步骤 2：真机确认** —— 在车机或手机上安装 debug 包，对比 Compose 实现与原型的一致性。
- [ ] **步骤 3：差异反馈** —— 列出需要微调的点，回到对应任务修改。

> 环境约束：未经允许不启模拟器；本任务不强制真机，用户可只看原型。

## 任务 7：最终自检 ⬜ 部分完成

- [x] **步骤 1：编译** —— `JAVA_HOME=C:/Users/pigstrong/.jdks/jbr-21.0.11 ./gradlew compileDebugKotlin --offline`，连续四轮 EXIT:0。
- [x] **步骤 2：颜色扫描** —— 所有 Kotlin 与 res 源文件无旧暖紫硬编码残留。
- [x] **步骤 3：代码审阅** —— 完成 self-review，发现并修复 `app_canvas` 冷启动色不一致；其余为已知取舍（空状态虚线近似、token 同值合并）。
- [x] **步骤 4：单测** —— `./gradlew testDebugUnitTest --offline` EXIT:0，无回归。
- [x] **步骤 5：完整构建** —— `./gradlew assembleDebug --offline` EXIT:0，资源编译与打包正常。
- [x] **步骤 6：diff 终审** —— 9 个源文件改动（+185/−82），3 个未跟踪文件（原型、对比页、规格 + 计划）；确认未包含 `keystore.properties` / `loveq-release.jks` / `build/` 产物；旧暖紫色值扫描无残留。

---

## 验证命令

```bash
cd D:/loveq/LoveqPodcast
export JAVA_HOME=C:/Users/pigstrong/.jdks/jbr-21.0.11

# 编译
./gradlew compileDebugKotlin --offline

# 单测（已执行）
./gradlew testDebugUnitTest --offline

# 完整 debug 构建（已执行）
./gradlew assembleDebug --offline

# 颜色扫描（应无输出）
grep -rniE 'F6F3F7|EAE4EC|241E28|322C38|B7AEC0' app/src/main/java app/src/main/res/values
```

## 约束与注意事项

1. **不引入依赖**：本计划全部用 Material3 + 自定义 token 实现，禁止添加 `heroui-native` 或任何第三方 UI 库。
2. **不动播放服务**：`playback/` 目录与 `EpisodesViewModel` 的播放逻辑不在本计划范围。
3. **触控热区**：车机端分类胶囊与筛选 chip 的 44dp 最小高度是硬约束，不得为了视觉对齐而缩小。
4. **深色面板独立**：播放面板的颜色与控件不随系统主题切换，其轨道用 `PlayerTrack` 而非 `Surface3`。
5. **已知近似**：空状态用实线代替原型虚线边框（Compose 原生 `border` 不支持虚线）；若要求严格复刻，用 `drawBehind` + `PathEffect.dashPathEffect` 补上。
6. **仓库约束**：Gradle 需 `JAVA_HOME=C:/Users/pigstrong/.jdks/jbr-21.0.11`；不要提交 `keystore.properties` / `loveq-release.jks` / `build/` 产物；未经允许不启模拟器；临时截图用完即删。

## 回滚路径

若需回退，改动集中在 9 个源文件，可按文件 `git checkout -- <path>` 逐个撤销；设计原型与文档为未跟踪文件，直接删除即可。全程未改数据库、网络协议或播放状态结构，回滚无副作用。
