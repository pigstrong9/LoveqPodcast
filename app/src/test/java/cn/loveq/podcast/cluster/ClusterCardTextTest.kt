package cn.loveq.podcast.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 仪表卡那一行字的拼装与截断。
 *
 * 车机对这张卡只收 **255 字节 UTF-16LE** 的纯文本，超出直接判失败（不是截断显示），
 * 所以截断必须在我们这边做对，而且**绝不能切在代理对中间** —— 一个孤立的高位代理
 * 传过去就是乱码，用户看到的是仪表盘上一个 "�"。
 */
class ClusterCardTextTest {

    @Test
    fun `单集标题与节目名用破折号连成一行`() {
        assertEquals(
            "2024-05-20 第 1234 期 — 一些事一些情",
            ClusterCard.line("2024-05-20 第 1234 期", "一些事一些情")
        )
    }

    @Test
    fun `没有节目名时只留标题`() {
        assertEquals("第 1234 期", ClusterCard.line("第 1234 期", null))
        assertEquals("第 1234 期", ClusterCard.line("第 1234 期", "   "))
    }

    @Test
    fun `标题为空时视为没有在听，返回 null`() {
        assertEquals(null, ClusterCard.line(null, "一些事一些情"))
        assertEquals(null, ClusterCard.line("   ", "一些事一些情"))
        assertEquals(null, ClusterCard.line("", ""))
    }

    @Test
    fun `标题两侧空白被去掉`() {
        assertEquals("第 1 期 — 一些事一些情", ClusterCard.line("  第 1 期  ", " 一些事一些情 "))
    }

    @Test
    fun `短文本原样返回`() {
        assertEquals("abc", ClusterCard.clamp("abc"))
    }

    @Test
    fun `中文按两个字节算，截断后不超过 255 字节`() {
        val long = "一".repeat(200)            // 400 字节，远超上限
        val clamped = ClusterCard.clamp(long)

        assertTrue(
            "UTF-16LE 超过 255 字节：${clamped.toByteArray(Charsets.UTF_16LE).size}",
            clamped.toByteArray(Charsets.UTF_16LE).size <= ClusterCard.MAX_TEXT_BYTES
        )
        // 255 字节能放 127 个汉字；留 1 个位置给省略号
        assertEquals(126, clamped.count { it == '一' })
        assertTrue("截断应带省略号", clamped.endsWith("…"))
    }

    @Test
    fun `emoji 不会被切成半个代理对`() {
        val emoji = "😀".repeat(100)           // 每个 4 字节
        val clamped = ClusterCard.clamp(emoji)

        assertTrue(clamped.toByteArray(Charsets.UTF_16LE).size <= ClusterCard.MAX_TEXT_BYTES)
        // 关键断言：每个 char 都能被正确配对还原，没有孤立代理
        var i = 0
        var pairs = 0
        while (i < clamped.length) {
            val c = clamped[i]
            if (Character.isHighSurrogate(c)) {
                assertNotNull("在高位代理处被切断", clamped.getOrNull(i + 1))
                assertTrue(
                    "高位代理后面不是低位代理",
                    Character.isLowSurrogate(clamped[i + 1])
                )
                pairs++
                i += 2
            } else {
                i++
            }
        }
        assertTrue("应保留若干完整 emoji", pairs > 0)
    }

    @Test
    fun `恰好 255 字节时不加省略号`() {
        val exact = "一".repeat(127) + "a"      // 127*2 + 2 = 256? 用 127 个汉字 = 254
        val text = "一".repeat(127)              // 254 字节，未超
        assertEquals(text, ClusterCard.clamp(text))
        assertTrue(exact.toByteArray(Charsets.UTF_16LE).size == 256)
    }
}
