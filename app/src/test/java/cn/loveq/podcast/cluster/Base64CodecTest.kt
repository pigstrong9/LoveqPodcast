package cn.loveq.podcast.cluster

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 自己写的 base64。
 *
 * 为什么不用现成的：`java.util.Base64` 要 API 26（本项目 minSdk 24），
 * `android.util.Base64` 在 JVM 单测里是空桩。两边都够不着，只能自己写十行。
 * 编码错了车机收到乱码，解码错了仪表盘上就是错字，所以两个方向都测。
 */
class Base64CodecTest {

    @Test
    fun `编码与标准结果一致`() {
        assertEquals("", Base64Codec.encode(ByteArray(0)))
        assertEquals("YQ==", Base64Codec.encode("a".toByteArray()))
        assertEquals("YWI=", Base64Codec.encode("ab".toByteArray()))
        assertEquals("YWJj", Base64Codec.encode("abc".toByteArray()))
    }

    @Test
    fun `中文编码后能被标准库解回`() {
        val text = "第 1 期 — 一些事一些情"
        val bytes = text.toByteArray(Charsets.UTF_8)
        assertEquals(text, String(java.util.Base64.getDecoder().decode(Base64Codec.encode(bytes)), Charsets.UTF_8))
    }

    @Test
    fun `解码还原原文`() {
        val bytes = "abc".toByteArray() + byteArrayOf(0, 1, 2, 3)
        assertArrayEquals(bytes, Base64Codec.decode(Base64Codec.encode(bytes)))
    }

    @Test
    fun `解码标准库产生的串`() {
        val text = "一些事一些情"
        assertArrayEquals(
            text.toByteArray(Charsets.UTF_8),
            Base64Codec.decode(java.util.Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8)))
        )
    }

    @Test
    fun `忽略尾部补位符与换行`() {
        assertEquals("a", String(Base64Codec.decode("YQ==\n"), Charsets.UTF_8))
        assertEquals("ab", String(Base64Codec.decode("YWI="), Charsets.UTF_8))
    }

    @Test
    fun `空串解码为空数组`() {
        assertArrayEquals(ByteArray(0), Base64Codec.decode(""))
    }
}
