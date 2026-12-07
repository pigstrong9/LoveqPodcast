package cn.loveq.podcast.cluster

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataInputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * 对着一个「假 adbd」跑完整握手。
 *
 * 这一层最没法在车上试错：报文格式、认证顺序、**提交公钥后必须重连**，
 * 任何一处错了用户只看到一句「连不上」。所以这里按 AOSP `adb/protocol.txt` 应答，
 * 并且像真 adbd 一样**跨连接记住已授权的钥匙**。
 */
class LocalAdbTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var server: FakeAdbd

    @Before
    fun setUp() {
        server = FakeAdbd()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `正常一轮 shell 拿到输出`() {
        server.onShell = { destination ->
            assertEquals("shell:echo hi\u0000", destination)
            "uid=2000(shell) gid=2000(shell)"
        }
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = server.port)

        assertEquals("uid=2000(shell) gid=2000(shell)", adb.shell("echo hi"))
    }

    @Test
    fun `多段输出会拼起来`() {
        server.chunks = listOf("uid=2000", "(shell) ", "context=u:r:shell:s0")
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = server.port)

        assertEquals("uid=2000(shell) context=u:r:shell:s0", adb.shell("id"))
    }

    @Test
    fun `未授权时先交公钥，重连后签名才通过`() {
        server.requireAuth = true
        server.onShell = { "ok" }
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = server.port)

        assertEquals("ok", adb.shell("id"))
        assertTrue("应该交过公钥，否则车机不会弹授权框", server.sawPublicKey)
        assertTrue("公钥应以 NUL 结尾", server.publicKeyEndsWithNul)
        assertTrue("弹窗里要显示用户名", server.publicKeyText.endsWith(" loveq@headunit"))
        assertEquals("授权后必须重连，不能在同一连接上死等 CNXN", 2, server.connections)
    }

    @Test
    fun `后台写入不弹授权框，直接失败`() {
        server.requireAuth = true
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = server.port)

        try {
            adb.shell("id", allowPrompt = false)
            fail("未授权又不许弹框，应该直接失败")
        } catch (e: LocalAdb.Failure.Unauthorized) {
            assertTrue("自动播放时突然弹授权框会把用户吓一跳", !server.sawPublicKey)
        }
    }

    @Test
    fun `等授权超过时限就报超时`() {
        server.requireAuth = true
        server.neverAuthorize = true          // 用户一直不点「允许」
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = server.port)

        try {
            adb.shell("id", authTimeoutMs = 300)
            fail("应该超时失败")
        } catch (e: LocalAdb.Failure) {
            assertTrue("应报等待授权超时：${e.message}", e.message!!.contains("授权"))
        }
    }

    @Test
    fun `交完公钥后一次读超时会继续重试而不是直接失败`() {
        server.requireAuth = true
        server.onShell = { "ok" }
        server.stallAfterPublicKeyMs = 200
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = server.port)

        assertEquals(
            "超时后应在授权窗口内重连重试",
            "ok",
            adb.shell("id", readTimeoutMs = 50, authTimeoutMs = 10_000)
        )
        assertEquals("第一次交公钥、第二次超时、第三次成功", 3, server.connections)
    }

    @Test
    fun `端口不通给出连不上的明确错误`() {
        val dead = ServerSocket(0).use { it.localPort }
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = dead)

        try {
            adb.shell("id")
            fail("应该抛 Unreachable")
        } catch (e: LocalAdb.Failure.Unreachable) {
            assertTrue(e.message!!.contains("连不上"))
        }
    }

    @Test
    fun `对端一开口就断开时不会卡死`() {
        server.dropAfterConnect = true
        val adb = LocalAdb(keyProviderOf(temp.newFolder("k")), port = server.port)

        try {
            adb.shell("id")
            fail("应该抛异常")
        } catch (e: LocalAdb.Failure) {
            // 预期：具体哪一类不重要，关键是快速失败而不是挂住
        }
    }

    private fun keyProviderOf(dir: java.io.File): () -> AdbKeys.Keys {
        val keys = AdbKeys(dir)
        return { keys.keys() }
    }

    /** 按 AOSP adb 协议应答的最小 adbd，跨连接记住已授权的钥匙。 */
    private class FakeAdbd {

        private val socket = ServerSocket(0)
        val port: Int get() = socket.localPort

        var onShell: (String) -> String = { "ok" }
        var chunks: List<String> = emptyList()
        var requireAuth = false
        var neverAuthorize = false
        var dropAfterConnect = false

        /** 测试用：交完公钥后让下一次连接先卡住这么久，模拟车机慢半拍 */
        @Volatile
        var stallAfterPublicKeyMs = 0L

        @Volatile
        private var stallNextConnectionMs = 0L

        @Volatile
        var sawPublicKey = false
        @Volatile
        var publicKeyEndsWithNul = false
        @Volatile
        var publicKeyText = ""
        @Volatile
        var connections = 0

        /** 真 adbd 把已授权的钥匙记在库里，下一次连接的签名就能过 */
        @Volatile
        private var authorized = false

        private var client: Socket? = null

        init {
            thread(isDaemon = true) {
                runCatching {
                    while (true) {
                        val s = socket.accept()
                        client = s
                        connections++
                        val stallMs = stallNextConnectionMs
                        stallNextConnectionMs = 0
                        runCatching { serve(s, stallMs) }
                        runCatching { s.close() }
                    }
                }
            }
        }

        private fun serve(socket: Socket, stallMs: Long) {
            val input = DataInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            if (dropAfterConnect) return
            if (stallMs > 0) Thread.sleep(stallMs)

            readFrame(input) ?: return

            if (!requireAuth) {
                send(output, AdbFrames.CMD_CNXN, AdbFrames.VERSION, AdbFrames.MAX_DATA,
                    "device::features=cmd\u0000".toByteArray())
            } else {
                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_TOKEN, 0, TOKEN)
            }

            while (true) {
                val frame = readFrame(input) ?: return
                when (frame.command) {
                    AdbFrames.CMD_AUTH -> when (frame.arg0) {
                        AdbFrames.AUTH_SIGNATURE ->
                            if (!requireAuth || authorized) {
                                send(output, AdbFrames.CMD_CNXN, AdbFrames.VERSION,
                                    AdbFrames.MAX_DATA, "device::features=cmd\u0000".toByteArray())
                            } else {
                                // 不认识这把钥匙 → 再要一次 token
                                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_TOKEN, 0, TOKEN)
                            }
                        AdbFrames.AUTH_RSA_PUBLIC -> {
                            sawPublicKey = true
                            publicKeyEndsWithNul = frame.payload.isNotEmpty() &&
                                frame.payload.last() == 0.toByte()
                            publicKeyText = String(frame.payload, 0, (frame.payload.size - 1).coerceAtLeast(0))
                            if (!neverAuthorize) authorized = true
                            // 交完公钥客户端会断开；这里不再补发 CNXN（真 adbd 也不发）
                            if (stallAfterPublicKeyMs > 0) {
                                stallNextConnectionMs = stallAfterPublicKeyMs
                                stallAfterPublicKeyMs = 0
                            }
                            return
                        }
                    }
                    AdbFrames.CMD_OPEN -> {
                        val destination = String(frame.payload, 0, frame.payload.size)
                        val localId = frame.arg0
                        val remoteId = 5
                        send(output, AdbFrames.CMD_OKAY, remoteId, localId, ByteArray(0))

                        val parts = if (chunks.isEmpty()) listOf(onShell(destination)) else chunks
                        for (part in parts) {
                            send(output, AdbFrames.CMD_WRTE, remoteId, localId, part.toByteArray())
                            readFrame(input)
                        }
                        send(output, AdbFrames.CMD_CLSE, remoteId, localId, ByteArray(0))
                        return
                    }
                }
            }
        }

        private fun send(output: OutputStream, command: Int, arg0: Int, arg1: Int, payload: ByteArray) {
            output.write(AdbFrames.frame(command, arg0, arg1, payload))
            output.flush()
        }

        private fun readFrame(input: DataInputStream): AdbFrames.Frame? {
            val header = ByteArray(24)
            runCatching { input.readFully(header) }.onFailure { return null }
            val length = java.nio.ByteBuffer.wrap(header)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(12)
            if (length < 0 || length > 1 shl 20) return null
            val payload = ByteArray(length)
            runCatching { input.readFully(payload) }.onFailure { return null }
            return AdbFrames.parse(header, payload)
        }

        fun close() {
            runCatching { client?.close() }
            runCatching { socket.close() }
        }

        private companion object {
            val TOKEN = ByteArray(20) { (it * 7).toByte() }
        }
    }
}
