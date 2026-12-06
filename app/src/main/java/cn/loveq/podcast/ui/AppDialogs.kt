@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package cn.loveq.podcast.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsInputComposite
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.loveq.podcast.cluster.HeadUnitCard
import cn.loveq.podcast.data.Category
import cn.loveq.podcast.data.DownloadManager
import cn.loveq.podcast.data.ThemeMode
import cn.loveq.podcast.data.UpdateStatus
import cn.loveq.podcast.playback.MediaCache
import cn.loveq.podcast.playback.SkipBlankDefaults
import cn.loveq.podcast.ui.theme.AppColors
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
private fun DialogHost(
    onDismiss: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    dismissText: String? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        // 弹窗是独立窗口，主窗口那套状态栏避让传不进来。设置里把「隐藏状态栏」
        // 关掉的一瞬间，状态栏就会直接压在标题和开关上，而 AlertDialog 默认
        // 不响应外部点击、没有遮罩可以救场，只能自己让开。
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
            .widthIn(max = 460.dp),
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = AppColors.Ink,
                fontWeight = FontWeight.Bold
            )
        },
        text = text,
        shape = RoundedCornerShape(24.dp),
        containerColor = AppColors.Card,
        titleContentColor = AppColors.Ink,
        textContentColor = AppColors.Body,
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmText, color = AppColors.Red, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = dismissText?.let {
            { TextButton(onClick = onDismiss) { Text(it, color = AppColors.Muted) } }
        }
    )
}

/**
 * 年份 + 月份选择。
 *
 * 顶栏的日历按钮去掉后，入口变成列表里的年份胶囊，所以这里必须让人看清
 * 当前选的是哪一年；月份点一下就生效并关闭 —— 车机上少一步确认就少一次分心。
 */
@Composable
internal fun DateFilterDialog(
    initialYear: Int,
    onDismiss: () -> Unit,
    onPick: (year: Int, month: Int) -> Unit
) {
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val years = (currentYear downTo 2003).toList()
    var year by rememberSaveable { mutableIntStateOf(initialYear) }
    val yearRow = rememberLazyListState()
    // 打开就得看见当前选中的年份（可能是用户翻到 2016 年时点进来的），
    // 已经在视野里就别动，免得点选时整排年份跟着弹
    LaunchedEffect(year) {
        val i = years.indexOf(year)
        if (i >= 0 && yearRow.layoutInfo.visibleItemsInfo.none { it.index == i }) {
            yearRow.scrollToItem(i)
        }
    }

    DialogHost(
        onDismiss = onDismiss,
        title = "跳转到日期",
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    // 手机竖屏高度有限，月份铺开有四行，超高时得能滚
                    .verticalScroll(rememberScrollState())
            ) {
                Text("年份", style = MaterialTheme.typography.titleSmall, color = AppColors.Muted)
                Spacer(Modifier.height(8.dp))
                // 年份只占一行：23 个年份要是全部平铺，弹窗比屏幕还高，
                // 月份会被挤出屏幕外根本点不到
                LazyRow(
                    state = yearRow,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(years, key = { it }) { y ->
                        DateChip(label = "$y", selected = y == year, onClick = { year = y })
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("月份", style = MaterialTheme.typography.titleSmall, color = AppColors.Muted)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DateChip(label = "全年", selected = false, onClick = { onPick(year, 0) })
                    (1..12).forEach { m ->
                        DateChip(label = "$m 月", selected = false, onClick = { onPick(year, m) })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "选好后列表只保留那一段时间，标题右边的「回到顶部」随时退回完整列表。",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Muted
                )
            }
        },
        confirmText = "关闭",
        onConfirm = onDismiss,
        dismissText = null
    )
}

@Composable
private fun DateChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        ),
        color = if (selected) Color.White else AppColors.Body,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AppColors.Red else AppColors.Canvas)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    )
}

@Composable
internal fun SettingsDialog(
    /** 当前登录的官网账号；null = 未登录（日常使用不需要） */
    account: String?,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    cacheBytes: Long?,
    cacheCapBytes: Long,
    downloads: List<DownloadManager.Entry>,
    immersive: Boolean,
    onImmersiveChange: (Boolean) -> Unit,
    autoResume: Boolean,
    onAutoResumeChange: (Boolean) -> Unit,
    checkNewOnLaunch: Boolean,
    onCheckNewOnLaunchChange: (Boolean) -> Unit,
    /** 车机仪表盘显示「正在播放」：只有识别到 DiLink 车机才显示这一节 */
    headUnitCardAvailable: Boolean,
    headUnitCardEnabled: Boolean,
    headUnitCardStatus: HeadUnitCard.Status,
    onHeadUnitCardChange: (Boolean) -> Unit,
    /** 车机重启后授权失效时的补救入口 */
    onHeadUnitCardRetry: () -> Unit,
    /** 启动时自动缓存「当前期 → 最新」之间未缓存的节目 */
    autoDownload: Boolean,
    onAutoDownloadChange: (Boolean) -> Unit,
    /** 自动下载针对的分类 id */
    autoDownloadCategoryId: Int,
    onAutoDownloadCategoryChange: (Int) -> Unit,
    separateWow: Boolean,
    onSeparateWowChange: (Boolean) -> Unit,
    /** 跳过空白的片头/片尾时长（2–5 分钟）；开关本身在播放设置面板里 */
    skipBlankMinutes: Int,
    onSkipBlankMinutes: (Int) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    updateStatus: UpdateStatus,
    currentVersion: String,
    onCheckUpdate: () -> Unit,
    onDownloadAndInstall: () -> Unit,
    onInstallPending: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onRequestUnknownSources: () -> android.content.Intent?,
    onOpenDownloads: () -> android.content.Intent,
    onRemove: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onClearUnfinished: () -> Unit,
    onCleared: () -> Unit,
    onClearEpisodeCache: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var clearing by remember { mutableStateOf(false) }
    // 首页 + 三个二级页。沿用原来「关于」的整页切换：不另开窗口，
    // 返回键先回设置首页，在首页才关闭设置
    // 车机旋转会重建 Activity，二级页状态必须能恢复，否则转个屏就被踢回首页
    var page by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    // 上限由调用方传入：首次 get() 时按可用空间算定，拿不到时退回硬上限 2GB
    val cacheCap = formatSize(cacheCapBytes)
    val cacheLabel = (cacheBytes?.let { formatSize(it) } ?: "统计中…") + " / $cacheCap"
    // 未完成 = 排队中 / 下载中 / 失败；已下完的整集不动
    val unfinished = downloads.count { it.state != DownloadManager.State.DONE }
    // 滚动状态放在 AnimatedContent 内部按页独立：切页时新页自然从顶部开始，
    // 也避免切换动画期间新旧两页共用一条 scroll state 互相干扰。

    BackHandler(onBack = {
        if (page == SettingsPage.HOME) onDismiss() else page = SettingsPage.HOME
    })

    val title = when (page) {
        SettingsPage.HOME -> "设置"
        SettingsPage.DOWNLOADS -> "下载与缓存"
        SettingsPage.UPDATE -> "更新"
        SettingsPage.ABOUT -> "关于"
    }

    // 全屏设置页（小宇宙式）：不再是居中小弹窗，内容一屏摊开、自己滚动。
    // 作为普通覆盖层渲染在应用窗口里（不走 Dialog），天然铺满全屏，
    // 也绕开了 MIUI 对弹窗窗口「内容尺寸+居中」的摆放怪癖
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 顶栏：二级页多一颗「返回」，标题跟着当前页变
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (page != SettingsPage.HOME) {
                    TextButton(onClick = { page = SettingsPage.HOME }) {
                        Text("‹ 返回", color = AppColors.Red, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Spacer(Modifier.width(52.dp))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = AppColors.Ink,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismiss) {
                    Text("关闭", color = AppColors.Red, fontWeight = FontWeight.Bold)
                }
            }
            // 注意：AnimatedContent 必须放在滚动容器外面。
            // 之前把 .verticalScroll 套在它上面，滚动容器给子元素无限高约束，
            // 切换时新旧两页内容错位叠在一起（"关于"入口顶到最上面、播放组被裁切）。
            // 现在由 AnimatedContent 占满固定高度做切换，滚动交给每页自己的 Column。
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState != SettingsPage.HOME
                    val offset = { width: Int -> width / 12 }
                    (if (forward) slideInHorizontally(tween(240), offset)
                    else slideInHorizontally(tween(240)) { -offset(it) }) + fadeIn(tween(200)) togetherWith
                        (if (forward) slideOutHorizontally(tween(220)) { -offset(it) }
                        else slideOutHorizontally(tween(220), offset)) + fadeOut(tween(160))
                },
                label = "settingsPage",
                modifier = Modifier
                    .weight(1f)
                    // 车机三栏很宽：内容限宽居中，行不会被拉成通栏
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
            ) { targetPage ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                ) {
                when (targetPage) {
                SettingsPage.HOME -> {
                    // ---- 账号 ----
                    Text(
                        "账号",
                        style = MaterialTheme.typography.titleSmall,
                        color = AppColors.Muted
                    )
                    Spacer(Modifier.height(10.dp))
                    if (account != null) {
                        Text(
                            "已登录：$account",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppColors.Ink
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "登录态只用于官网要求登录的音频，平时浏览与收听不需要登录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Muted
                        )
                        TextButton(onClick = onLogout) {
                            Text("退出登录", color = AppColors.Muted)
                        }
                    } else {
                        Text(
                            "未登录",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppColors.Ink
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "平时无需登录，官网要求登录时会自动弹框；也可以在这里提前登录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Muted
                        )
                        TextButton(onClick = onLogin) {
                            Text("登录 LoveQ 账号", color = AppColors.Red, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(22.dp))

                    // ---- 外观与显示 ----
                    SettingsGroup("外观与显示") {
                        SettingRow(
                            icon = Icons.Filled.BrightnessAuto,
                            title = "主题",
                            subtitle = "跟随系统、固定浅色或深色。"
                        ) {
                            val label = when (themeMode) {
                                ThemeMode.SYSTEM -> "跟随系统"
                                ThemeMode.LIGHT -> "浅色"
                                ThemeMode.DARK -> "深色"
                            }
                            TextButton(onClick = {
                                val next = when (themeMode) {
                                    ThemeMode.SYSTEM -> ThemeMode.LIGHT
                                    ThemeMode.LIGHT -> ThemeMode.DARK
                                    ThemeMode.DARK -> ThemeMode.SYSTEM
                                }
                                onThemeModeChange(next)
                            }) {
                                Text("$label ›", color = AppColors.Red, fontWeight = FontWeight.Bold)
                            }
                        }
                        SwitchRow(
                            title = "隐藏顶部状态栏",
                            subtitle = "车机建议开启，手机建议关闭。",
                            checked = immersive,
                            onChange = onImmersiveChange,
                            icon = Icons.Filled.VisibilityOff
                        )
                        SwitchRow(
                            title = "区分《哇！小事情》",
                            subtitle = "开启后新增独立栏目，并从粤语节目列表隐藏。",
                            checked = separateWow,
                            onChange = onSeparateWowChange,
                            icon = Icons.Filled.Language
                        )
                    }

                    // ---- 播放 ----
                    SettingsGroup("播放") {
                        SwitchRow(
                            title = "启动自动续播",
                            subtitle = "打开应用自动接着上次那期播放。",
                            checked = autoResume,
                            onChange = onAutoResumeChange,
                            icon = Icons.Filled.PlayArrow
                        )
                        SwitchRow(
                            title = "启动时自动检查新集",
                            subtitle = "打开应用时检查当前栏目，有新集自动插入。",
                            checked = checkNewOnLaunch,
                            onChange = onCheckNewOnLaunchChange,
                            icon = Icons.Filled.Download
                        )
                        // 跳过时长：原型无此项，但项目功能需要（开关在播放面板）
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text("跳过空白时长", style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "每期跳过片头/片尾各 N 分钟；开关在播放设置面板。",
                                style = MaterialTheme.typography.labelMedium,
                                color = AppColors.Muted
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                (SkipBlankDefaults.MIN_MINUTES..SkipBlankDefaults.MAX_MINUTES).forEach { minutes ->
                                    ThemeModeChip(
                                        label = "$minutes 分钟",
                                        selected = skipBlankMinutes == minutes,
                                        onClick = { onSkipBlankMinutes(minutes) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // ---- 车机仪表盘（仅在比亚迪 DiLink 车机上出现）----
                    if (headUnitCardAvailable) SettingsGroup("车机仪表盘") {
                        SwitchRow(
                            title = "同步到仪表盘",
                            subtitle = "打开后把正在播放的节目同步到车机仪表盘；打开时会在车机上申请一次调试授权。",
                            checked = headUnitCardEnabled,
                            onChange = onHeadUnitCardChange,
                            icon = Icons.Filled.SettingsInputComposite
                        )
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                "状态：${headUnitCardStatus.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (headUnitCardStatus.warn) AppColors.Red else AppColors.Muted
                            )
                            // 只有出问题时才露出补救按钮，正常情况下界面上就一行状态
                            if (headUnitCardStatus.warn) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "需要车机开启「网络 ADB」。重启车机后若失效，点下面重试即可。",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AppColors.Muted
                                )
                                TextButton(
                                    onClick = onHeadUnitCardRetry,
                                    enabled = headUnitCardEnabled
                                ) {
                                    Text("重新授权", color = AppColors.Red, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // ---- 二级入口 ----
                    Text(
                        "更多设置",
                        style = MaterialTheme.typography.titleSmall,
                        color = AppColors.Muted
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsEntryRow(
                        title = "下载与缓存",
                        subtitle = "$cacheLabel · 离线 ${downloads.size} 期" +
                            (if (autoDownload) " · 自动下载已开" else ""),
                        onClick = { page = SettingsPage.DOWNLOADS }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsEntryRow(
                        title = "更新",
                        subtitle = if (updateStatus is UpdateStatus.Available) {
                            "发现新版本"
                        } else {
                            "检查新版本 / 查看当前版本"
                        },
                        dot = updateStatus is UpdateStatus.Available,
                        onClick = { page = SettingsPage.UPDATE }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsEntryRow(
                        title = "关于",
                        subtitle = "非官方声明与联系方式",
                        onClick = { page = SettingsPage.ABOUT }
                    )
                    Spacer(Modifier.height(24.dp))
                }
                SettingsPage.DOWNLOADS -> {
                    // ---- 缓存 ----
                    Text(
                        "收听缓存",
                        style = MaterialTheme.typography.titleSmall,
                        color = AppColors.Muted
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "节目缓存：" + (cacheBytes?.let { formatSize(it) } ?: "统计中…") + " / $cacheCap",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppColors.Ink
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "重听、续播不耗流量；超限自动清理最久未听的。",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Muted
                    )

                    Spacer(Modifier.height(18.dp))
                    SwitchRow(
                        title = "启动自动下载",
                        subtitle = "每次启动从上次收听的那期开始，缓存所选分类中更新的未缓存节目（最多 5 期）。",
                        checked = autoDownload,
                        onChange = onAutoDownloadChange
                    )
                    if (autoDownload) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "自动下载分类",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppColors.Ink
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "只在正在收听的节目属于所选分类时才下载。粤语节目用本地索引，其余分类需联网定位。",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Muted
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Category.DOWNLOADABLE.forEach { category ->
                                ThemeModeChip(
                                    label = category.name,
                                    selected = category.id == autoDownloadCategoryId,
                                    onClick = { onAutoDownloadCategoryChange(category.id) }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))

                    if (downloads.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "离线缓存 ${downloads.size} 期 · 听完自动删除",
                            style = MaterialTheme.typography.titleSmall,
                            color = AppColors.Ink
                        )
                        if (unfinished > 0) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = onClearUnfinished) {
                                Text(
                                    "一键清理未完成（$unfinished）",
                                    color = AppColors.Red,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        downloads.forEach { entry ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        entry.episode.title.ifBlank { entry.episode.date },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AppColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        entry.episode.date,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppColors.Muted
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    when (entry.state) {
                                        DownloadManager.State.DONE -> formatSize(entry.bytes)
                                        DownloadManager.State.DOWNLOADING ->
                                            "${(entry.progress * 100).roundToInt()}%"
                                        DownloadManager.State.QUEUED -> "排队中"
                                        DownloadManager.State.FAILED -> "失败"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (entry.state == DownloadManager.State.FAILED) {
                                        AppColors.RedDeep
                                    } else {
                                        AppColors.Muted
                                    }
                                )
                                // 失败不会自己重来：条目还占着列表，
                                // 重新长按「缓存」又会被当成已存在而跳过，只能在这里重试
                                if (entry.state == DownloadManager.State.FAILED) {
                                    TextButton(onClick = { onRetry(entry.episode.id) }) {
                                        Text("重试", color = AppColors.RedDeep)
                                    }
                                }
                                TextButton(onClick = { onRemove(entry.episode.id) }) {
                                    Text("删除", color = AppColors.Muted)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 清理是本页唯一的破坏性操作，不能放在对话框右下角那个
                        // 「主按钮」位置：拨完开关顺手点右下角就会把缓存清空
                        // A 方案 danger-button：primary-soft 底 + primary-border 描边 + 10dp 圆角
                        val canClear = !clearing && (cacheBytes ?: 0L) > 0
                        TextButton(
                            onClick = {
                                clearing = true
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        MediaCache.clear(context)
                                    }
                                    clearing = false
                                    onCleared()
                                }
                            },
                            enabled = canClear,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = AppColors.RedWash,
                                contentColor = AppColors.Red,
                                disabledContainerColor = AppColors.RedWash,
                                disabledContentColor = AppColors.Faint
                            ),
                            modifier = Modifier.border(
                                1.dp,
                                AppColors.RedEdge,
                                RoundedCornerShape(10.dp)
                            )
                        ) {
                            Text(
                                if (clearing) "清理中…" else "清理收听缓存",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (clearing) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "浏览过的历史月份本地留存，重选不联网。",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Muted
                    )
                    TextButton(
                        onClick = onClearEpisodeCache,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = AppColors.RedWash,
                            contentColor = AppColors.Red
                        ),
                        modifier = Modifier.border(
                            1.dp,
                            AppColors.RedEdge,
                            RoundedCornerShape(10.dp)
                        )
                    ) {
                        Text(
                            "清理节目列表缓存",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                SettingsPage.UPDATE -> {
                    UpdateSection(
                        status = updateStatus,
                        currentVersion = currentVersion,
                        onCheck = onCheckUpdate,
                        onDownloadAndInstall = onDownloadAndInstall,
                        onInstallPending = onInstallPending,
                        onOpenReleasePage = onOpenReleasePage,
                        onRequestUnknownSources = onRequestUnknownSources,
                        onOpenDownloads = onOpenDownloads
                    )
                }
                SettingsPage.ABOUT -> {
                    AboutContent()
                }
                }
                Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** 设置页的层级：首页 + 三个二级页 */
private enum class SettingsPage { HOME, DOWNLOADS, UPDATE, ABOUT }

/** 设置首页的二级入口：标题 + 当前状态摘要，整行可点（车机上比小箭头好按） */
@Composable
private fun SettingsEntryRow(
    title: String,
    subtitle: String,
    dot: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = AppColors.Ink)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        }
        Spacer(Modifier.width(10.dp))
        if (dot) UpdateDot()
        Text("›", style = MaterialTheme.typography.titleLarge, color = AppColors.Muted)
    }
}

/**
 * 关于：非官方声明 + 版权归属 + 维权联系入口。
 *
 * 这段文字是有实际用处的（法律上的"去混淆"——讲清楚和官方没有任何隶属关系），
 * 所以必须让用户在 App 里就看得见。只写在 README 里，对装了 APK 的人等于没声明。
 */
@Composable
private fun AboutContent() {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }

    Column(Modifier.fillMaxWidth()) {
        Text(
            if (version.isBlank()) "LoveqPodcast" else "LoveqPodcast  v$version",
            style = MaterialTheme.typography.titleMedium,
            color = AppColors.Ink,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "《一些事一些情》第三方播客客户端",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.Muted
        )

        Spacer(Modifier.height(18.dp))

        // 可选中有两个原因：里面的仓库地址要能长按复制（车机上没法手打），
        // 也免得日后有人截图时说"看不清写的是什么"
        SelectionContainer {
            Column {
                Text(
                    "本应用是非官方第三方客户端，与 LoveQ 官网及《一些事一些情》节目方" +
                        "无任何隶属关系。节目内容版权归原作者所有。本应用不存储、不分发" +
                        "任何音频，仅代为访问官网公开链接。非商业用途。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Body
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "如权利人认为不妥，可在项目仓库提 Issue 联系" +
                        "（github.com/pigstrong9/LoveqPodcast/issues），" +
                        "我将立即停止分发并下架。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Body
                )
            }
        }
    }
}

/** 外观三档选择：胶囊样式与日期选择一致；modifier 传入 weight(1f) 可做等宽分布 */
@Composable
private fun ThemeModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Text(
        label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) Color.White else AppColors.Body,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AppColors.Red else AppColors.Canvas)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

/**
 * A 方案 settings-group：每组一个卡片（白底 + 1px 描边 + 圆角 + 阴影），
 * 组内行间 1px 分隔线，组标题在卡片内顶部。
 */
@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 18.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Card)
            .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
    ) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = AppColors.Muted,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
        )
        content()
    }
}

/** A 方案 setting-row：左侧方形图标 + 标题 + 描述，右侧控件 */
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .border(1.dp, AppColors.Border, RoundedCornerShape(0.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AppColors.Surface3),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = AppColors.Muted, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = AppColors.Muted)
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

/** 设置页的开关行：左边标题 + 说明，右边开关 */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: ImageVector? = null
) {
    if (icon != null) {
        SettingRow(icon = icon, title = title, subtitle = subtitle) {
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AppColors.Red,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = AppColors.BorderStrong,
                    // 默认 outline 在关闭态是一圈粗灰描边，去掉后用纯色胶囊
                    checkedBorderColor = Color.Transparent,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    } else {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = AppColors.Ink)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
            Spacer(Modifier.width(14.dp))
            // A 方案 switch：选中 primary，未选中 borderStrong
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AppColors.Red,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = AppColors.BorderStrong,
                    // 默认 outline 在关闭态是一圈粗灰描边，去掉后用纯色胶囊
                    checkedBorderColor = Color.Transparent,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    }
}
