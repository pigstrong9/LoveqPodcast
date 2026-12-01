package cn.loveq.podcast.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设计稿色板：zinc 冷灰 + 品牌红 + 固定深色播放面板（2026-12-01 A 方案定稿）。
 *
 * 与 design/heroui-prototype.html 的 :root / body[data-theme="dark"] / --player 三组 token 一一对应：
 * 浅色用 zinc-100/50/900，深色用 zinc-950/900/800，播放面板不随主题切换。
 * 界面一律通过 [AppColors] 取色，不要在组件里写死颜色，否则切到深色会留下一块亮色。
 */
@Immutable
data class LoveqPalette(
    val canvas: Color,
    val sidebar: Color,
    val card: Color,
    val ink: Color,
    val body: Color,
    val muted: Color,
    val faint: Color,
    val border: Color,
    val borderStrong: Color,
    val surface3: Color,
    val red: Color,
    val redDeep: Color,
    val redMist: Color,
    val redWash: Color,
    val redEdge: Color,
    val rail: Color,
    val player: Color,
    val playerRaised: Color,
    val playerControl: Color,
    val playerTrack: Color,
    val playerTitle: Color,
    val playerSub: Color,
    val playerMeta: Color,
    val playerOption: Color
)

private val LightPalette = LoveqPalette(
    canvas = Color(0xFFF4F5F7),
    sidebar = Color(0xFFF8F9FB),
    card = Color(0xFFFFFFFF),
    ink = Color(0xFF18181B),
    body = Color(0xFF3F3F46),
    muted = Color(0xFF71717A),
    faint = Color(0xFFA1A1AA),
    border = Color(0xFFE4E4E7),
    borderStrong = Color(0xFFD4D4D8),
    surface3 = Color(0xFFEEF0F4),
    red = Color(0xFFE50012),
    redDeep = Color(0xFFB70D14),
    redMist = Color(0xFFFDECEA),
    redWash = Color(0xFFFDECEA),
    redEdge = Color(0xFFF0B6B2),
    rail = Color(0xFFE4E4E7),
    player = Color(0xFF18181B),
    playerRaised = Color(0xFF27272A),
    playerControl = Color(0xFF3F3F46),
    playerTrack = Color(0xFF52525B),
    playerTitle = Color(0xFFFFFFFF),
    playerSub = Color(0xFFA1A1AA),
    playerMeta = Color(0xFF71717A),
    playerOption = Color(0xFFD4D4D8)
)

/**
 * 深色不是简单反相：画布压到接近黑，卡片比画布亮一档保持层次；
 * 品牌红略微提亮以保证深色底上的可读性，红底上的白字对比度仍然够用。
 */
private val DarkPalette = LoveqPalette(
    canvas = Color(0xFF09090B),
    sidebar = Color(0xFF27272A),
    card = Color(0xFF18181B),
    ink = Color(0xFFFAFAFA),
    body = Color(0xFFD4D4D8),
    muted = Color(0xFFA1A1AA),
    faint = Color(0xFF71717A),
    border = Color(0xFF27272A),
    borderStrong = Color(0xFF52525B),
    surface3 = Color(0xFF3F3F46),
    red = Color(0xFFFF2335),
    redDeep = Color(0xFFFF5563),
    redMist = Color(0xFF34171B),
    redWash = Color(0xFF34171B),
    redEdge = Color(0xFF7F2B33),
    rail = Color(0xFF3F3F46),
    player = Color(0xFF18181B),
    playerRaised = Color(0xFF27272A),
    playerControl = Color(0xFF3F3F46),
    playerTrack = Color(0xFF52525B),
    playerTitle = Color(0xFFFFFFFF),
    playerSub = Color(0xFFA1A1AA),
    playerMeta = Color(0xFF71717A),
    playerOption = Color(0xFFD4D4D8)
)

private val LocalLoveqPalette = staticCompositionLocalOf { LightPalette }

/** 界面统一取色入口；读取当前浅色/深色色板，切换主题时随重组自动更新 */
object AppColors {
    val Canvas: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.canvas

    val Sidebar: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.sidebar

    val Card: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.card

    val Ink: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.ink

    val Body: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.body

    val Muted: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.muted

    val Faint: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.faint

    val Border: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.border

    val BorderStrong: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.borderStrong

    val Surface3: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.surface3

    val Red: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.red

    val RedDeep: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.redDeep

    val RedMist: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.redMist

    val RedWash: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.redWash

    val RedEdge: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.redEdge

    val Rail: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.rail

    val Player: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.player

    val PlayerRaised: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.playerRaised

    val PlayerControl: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.playerControl

    val PlayerTrack: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.playerTrack

    val PlayerTitle: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.playerTitle

    val PlayerSub: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.playerSub

    val PlayerMeta: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.playerMeta

    val PlayerOption: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalLoveqPalette.current.playerOption
}

private val LightColors = lightColorScheme(
    primary = LightPalette.red,
    onPrimary = Color.White,
    primaryContainer = LightPalette.redMist,
    onPrimaryContainer = LightPalette.redDeep,
    secondary = LightPalette.ink,
    onSecondary = Color.White,
    background = LightPalette.canvas,
    onBackground = LightPalette.ink,
    surface = LightPalette.card,
    onSurface = LightPalette.ink,
    surfaceVariant = LightPalette.sidebar,
    onSurfaceVariant = LightPalette.muted,
    surfaceContainer = LightPalette.card,
    surfaceContainerHigh = LightPalette.sidebar,
    surfaceContainerHighest = LightPalette.canvas,
    outline = LightPalette.muted,
    outlineVariant = LightPalette.rail,
    error = LightPalette.redDeep,
    scrim = LightPalette.ink
)

private val DarkColors = darkColorScheme(
    primary = DarkPalette.red,
    onPrimary = Color.White,
    primaryContainer = DarkPalette.redMist,
    onPrimaryContainer = DarkPalette.redDeep,
    secondary = DarkPalette.ink,
    onSecondary = DarkPalette.canvas,
    background = DarkPalette.canvas,
    onBackground = DarkPalette.ink,
    surface = DarkPalette.card,
    onSurface = DarkPalette.ink,
    surfaceVariant = DarkPalette.sidebar,
    onSurfaceVariant = DarkPalette.muted,
    surfaceContainer = DarkPalette.card,
    surfaceContainerHigh = DarkPalette.sidebar,
    surfaceContainerHighest = DarkPalette.canvas,
    outline = DarkPalette.muted,
    outlineVariant = DarkPalette.rail,
    error = DarkPalette.redDeep,
    scrim = Color.Black
)

// 车机场景：字号整体放大一档，保证驾驶时一瞥可读
private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LoveqTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    CompositionLocalProvider(LocalLoveqPalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

/** 窗口底色：冷启动和 Activity 重建时，Compose 首帧之前也不能闪成反色 */
fun loveqWindowBackground(dark: Boolean): Color =
    if (dark) DarkPalette.canvas else LightPalette.canvas

/**
 * 播放层底色：分屏时窗口顶部会露出状态栏那一条窗口底色，
 * 播放层打开时把它也换成这个色，才能和播放卡片连成一整块。
 */
fun loveqPlayerColor(dark: Boolean): Color =
    if (dark) DarkPalette.player else LightPalette.player
