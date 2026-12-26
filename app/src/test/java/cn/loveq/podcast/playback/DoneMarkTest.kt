package cn.loveq.podcast.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 队列最后一集（最新一集）听完后的标记保护。
 *
 * 连播队列是「旧 → 新」排的，最新一集在队尾，播完不会切集；
 * 若开启跳过空白，收尾发生在 duration - N 分钟，而播放器停在那里不动。
 * 这里守住两条：收尾时位置必须对齐到结尾，进度轮询不得把已写下的 done 覆盖回 false。
 */
class DoneMarkTest {

    private val minute = 60_000L

    @Test
    fun `队尾最新一集收尾——需要对齐到结尾再暂停`() {
        assertTrue(shouldAlignToEndOnFinish(pause = false, index = 0, queueSize = 1))
        assertTrue(shouldAlignToEndOnFinish(pause = false, index = 4, queueSize = 5))
    }

    @Test
    fun `中间集自然播完——切下一集，不对齐结尾`() {
        assertFalse(shouldAlignToEndOnFinish(pause = false, index = 0, queueSize = 5))
        assertFalse(shouldAlignToEndOnFinish(pause = false, index = 3, queueSize = 5))
    }

    @Test
    fun `睡眠定时到本集结束——即使还有下一集也停在结尾`() {
        assertTrue(shouldAlignToEndOnFinish(pause = true, index = 0, queueSize = 5))
        assertTrue(shouldAlignToEndOnFinish(pause = true, index = 4, queueSize = 5))
    }

    @Test
    fun `已听完且位置贴近结尾——轮询保住 done`() {
        val duration = 60 * minute
        val epsilon = 30_000L
        assertTrue(shouldPreserveDoneOnSave(true, duration, duration, epsilon))
        assertTrue(shouldPreserveDoneOnSave(true, duration - epsilon, duration, epsilon))
        assertTrue(shouldPreserveDoneOnSave(true, duration + minute, duration, epsilon))
    }

    @Test
    fun `未听完或时长未知——不做保护`() {
        val duration = 60 * minute
        val epsilon = 30_000L
        assertFalse(shouldPreserveDoneOnSave(false, duration, duration, epsilon))
        assertFalse(shouldPreserveDoneOnSave(true, duration, 0L, epsilon))
        assertFalse(shouldPreserveDoneOnSave(true, duration, -1L, epsilon))
    }

    @Test
    fun `重播已听完的这一集并停在中途——允许把 done 重置`() {
        val duration = 60 * minute
        val epsilon = 30_000L
        assertFalse(shouldPreserveDoneOnSave(true, 10 * minute, duration, epsilon))
        assertFalse(shouldPreserveDoneOnSave(true, duration - 3 * minute, duration, epsilon))
    }
}
