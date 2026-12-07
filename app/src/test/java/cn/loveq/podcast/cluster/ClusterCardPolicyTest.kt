package cn.loveq.podcast.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 什么时候该往仪表写一次。
 *
 * 车机那条命令是 `app_process` 起一个 JVM，**几百毫秒起步**，绝不能每个播放进度回调都写一次。
 * 只有「内容变了」才写（标题变了 / 播放状态变了），且两次写之间留最小间隔
 * —— 连播时一集结束立刻下一集，两次写贴太近会被车机丢掉。
 */
class ClusterCardPolicyTest {

    @Test
    fun `播放中写入播放状态`() {
        val next = ClusterCard.next("第 1 期", "一些事一些情", playing = true)
        assertEquals("第 1 期 — 一些事一些情", next?.text)
        assertEquals(ClusterCard.State.Playing, next?.state)
    }

    @Test
    fun `暂停写入暂停状态但保留标题`() {
        val next = ClusterCard.next("第 1 期", "一些事一些情", playing = false)
        assertEquals("第 1 期 — 一些事一些情", next?.text)
        assertEquals(ClusterCard.State.Paused, next?.state)
    }

    @Test
    fun `没有在听时给出清卡写入`() {
        val cleared = ClusterCard.next(null, "一些事一些情", playing = false)
        assertEquals(ClusterCard.State.Stopped, cleared?.state)
        assertEquals(ClusterCard.BLANK_TEXT, cleared?.text)
    }

    @Test
    fun `第一次总是要写`() {
        val next = ClusterCard.next("第 1 期", "一些事一些情", playing = true)
        assertTrue(ClusterCard.shouldWrite(null, 0L, next, nowMs = 0L))
    }

    @Test
    fun `内容没变就不再写`() {
        val first = ClusterCard.next("第 1 期", "一些事一些情", playing = true)!!
        val again = ClusterCard.next("第 1 期", "一些事一些情", playing = true)!!
        assertFalse(
            "同样的内容重复写会把车机刷屏",
            ClusterCard.shouldWrite(first, 0L, again, nowMs = 60_000L)
        )
    }

    @Test
    fun `换集会写`() {
        val first = ClusterCard.next("第 1 期", "一些事一些情", playing = true)!!
        val second = ClusterCard.next("第 2 期", "一些事一些情", playing = true)!!
        assertTrue(ClusterCard.shouldWrite(first, 0L, second, nowMs = 60_000L))
    }

    @Test
    fun `播放状态变化会写`() {
        val playing = ClusterCard.next("第 1 期", "一些事一些情", playing = true)!!
        val paused = ClusterCard.next("第 1 期", "一些事一些情", playing = false)!!
        assertTrue(ClusterCard.shouldWrite(playing, 0L, paused, nowMs = 60_000L))
    }

    @Test
    fun `间隔不足时不写，留给下一拍`() {
        val first = ClusterCard.next("第 1 期", "一些事一些情", playing = true)!!
        val second = ClusterCard.next("第 2 期", "一些事一些情", playing = true)!!
        assertFalse(
            "刚写过不到最小间隔，这次让掉",
            ClusterCard.shouldWrite(first, 0L, second, nowMs = ClusterCard.MIN_GAP_MS - 1)
        )
        assertTrue(
            "过了最小间隔就该写",
            ClusterCard.shouldWrite(first, 0L, second, nowMs = ClusterCard.MIN_GAP_MS)
        )
    }

    @Test
    fun `清卡同样遵守去重`() {
        val cleared = ClusterCard.next(null, null, playing = false)!!
        assertFalse(ClusterCard.shouldWrite(cleared, 0L, cleared, nowMs = 60_000L))
    }

    @Test
    fun `刚授权完没有节目在播就不要写清卡`() {
        // 用户打开开关时可能还没开始听：这时不该往仪表上写一行空白
        assertEquals(null, ClusterCard.nextIfPlaying(null, null, playing = false))
        assertEquals(null, ClusterCard.nextIfPlaying("   ", "一些事一些情", playing = false))
    }

    @Test
    fun `刚授权完正在播就立刻同步一次`() {
        val write = ClusterCard.nextIfPlaying("第 1 期", "一些事一些情", playing = true)
        assertEquals("第 1 期 — 一些事一些情", write?.text)
        assertEquals(ClusterCard.State.Playing, write?.state)
    }

    @Test
    fun `暂停着打开开关也会同步（显示暂停态）`() {
        val write = ClusterCard.nextIfPlaying("第 1 期", "一些事一些情", playing = false)
        assertEquals(ClusterCard.State.Paused, write?.state)
    }

    @Test
    fun `仪表上本来就没有内容时，不要写清卡`() {
        // 启动瞬间队列还没恢复，会先推一次 empty；这时写清卡就白占一次 app_process，
        // 而紧接着真实标题会被最小间隔挡掉 → 仪表盘上只剩一个音符（2026-12-07 实车）
        val cleared = ClusterCard.next(null, null, playing = false)!!
        assertTrue(cleared.isClearing)
        assertFalse(
            "本来就没内容，没什么可清的",
            ClusterCard.shouldWrite(previous = null, previousAtMs = 0L, next = cleared, nowMs = 0L)
        )
    }

    @Test
    fun `空白补上真实标题时不受最小间隔限制`() {
        val cleared = ClusterCard.next(null, null, playing = false)!!
        val title = ClusterCard.next("第 1 期", "2026.10.12", playing = true)!!

        assertTrue(
            "从空白补成真实标题必须立刻写，不能等 5 秒",
            ClusterCard.shouldWrite(cleared, 0L, title, nowMs = 100L)
        )
    }

    @Test
    fun `有内容时要清卡也不受最小间隔限制`() {
        val title = ClusterCard.next("第 1 期", "2026.10.12", playing = true)!!
        val cleared = ClusterCard.next(null, null, playing = false)!!

        assertTrue(
            "内容消失要马上清掉，否则仪表一直挂着上一集的名字",
            ClusterCard.shouldWrite(title, 0L, cleared, nowMs = 100L)
        )
    }

    @Test
    fun `同标题只是播放状态变了，立刻写`() {
        val playing = ClusterCard.next("第 1 期", "2026.10.12", playing = true)!!
        val paused = ClusterCard.next("第 1 期", "2026.10.12", playing = false)!!

        assertTrue(
            "按暂停/继续时仪表要马上跟上，不能等最小间隔",
            ClusterCard.shouldWrite(playing, 0L, paused, nowMs = 100L)
        )
    }
}
