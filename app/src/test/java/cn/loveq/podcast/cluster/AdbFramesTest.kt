package cn.loveq.podcast.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * ADB 报文的二进制格式（AOSP `adb/protocol.txt`）。
 *
 * 这层没有一点容错空间：头是 **6 个 32 位小端**（命令 / arg0 / arg1 / 长度 / 校验和 / magic），
 * magic 必须是命令按位取反，校验和是负载的**无符号**字节和。错一个字节，车机那边就是
 * 「连上了但永远不回话」，而我们没有实车可调 —— 所以先在单测里锁死格式。
 */
class AdbFramesTest {

    @Test
    fun `报文头是 24 字节的六个小端整数`() {
        val header = AdbFrames.header(AdbFrames.CMD_CNXN, 0x01000000, 4096, 0)

        assertEquals(24, header.size)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(AdbFrames.CMD_CNXN, buf.int)
        assertEquals(0x01000000, buf.int)
        assertEquals(4096, buf.int)
        assertEquals(0, buf.int)   // 负载长度
        assertEquals(0, buf.int)   // 校验和
        assertEquals(AdbFrames.CMD_CNXN.inv(), buf.int)  // magic = 命令取反
    }

    @Test
    fun `校验和按无符号字节累加`() {
        // 0xFF 若按有符号算会变成 -1；这里必须是 255
        assertEquals(255, AdbFrames.checksum(byteArrayOf(0xFF.toByte())))
        assertEquals(300, AdbFrames.checksum(byteArrayOf(0xFF.toByte(), 45)))
        assertEquals(0, AdbFrames.checksum(ByteArray(0)))
    }

    @Test
    fun `能解析回来的报文带上负载`() {
        val payload = "OKAY".toByteArray()
        val header = AdbFrames.header(AdbFrames.CMD_WRTE, 7, 9, payload.size)
        val frame = AdbFrames.parse(header, payload)

        assertEquals(AdbFrames.CMD_WRTE, frame?.command)
        assertEquals(7, frame?.arg0)
        assertEquals(9, frame?.arg1)
        assertEquals("OKAY", String(frame!!.payload))
    }

    @Test
    fun `magic 不对的报文直接丢弃`() {
        val header = AdbFrames.header(AdbFrames.CMD_CNXN, 0, 0, 0)
        header[20] = (header[20] + 1).toByte()   // 破坏 magic 最低字节
        assertNull(AdbFrames.parse(header, ByteArray(0)))
    }

    @Test
    fun `长度与负载不符的报文直接丢弃`() {
        val header = AdbFrames.header(AdbFrames.CMD_WRTE, 0, 0, 10)
        assertNull(AdbFrames.parse(header, ByteArray(3)))
    }

    @Test
    fun `完整报文把校验和算进头里`() {
        val payload = "abc".toByteArray()          // 97+98+99 = 294
        val frame = AdbFrames.frame(AdbFrames.CMD_OPEN, 3, 0, payload)

        assertEquals(24 + payload.size, frame.size)
        val buf = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        buf.int                                     // command
        buf.int                                     // arg0
        buf.int                                     // arg1
        assertEquals(payload.size, buf.int)
        assertEquals(294, buf.int)                  // 校验和
        assertEquals(AdbFrames.CMD_OPEN.inv(), buf.int)
    }

    @Test
    fun `shell 服务的目标串以 NUL 结尾`() {
        val destination = AdbFrames.shellDestination("echo hi")
        assertEquals("shell:echo hi\u0000", destination)
        assertTrue(destination.endsWith("\u0000"))
    }

    @Test
    fun `连接串声明主机身份并以 NUL 结尾`() {
        assertEquals("host::\u0000", AdbFrames.hostConnectPayload())
    }
}
