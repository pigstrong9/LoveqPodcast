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
 * 对着一个「假 adbd」跑完整握手，而不是只测工具函数。
 *
 * 这一层是整个功能里**最没法在车上试错**的部分：报文格式、认证顺序、流控回执，
 * 任何一处错了，用户看到的只是一句「连不上」，很难反推。
 * 所以这里用一个本地 ServerSocket 按 AOSP `adb/protocol.txt` 应答，把客户端行为钉死：
 * 认证顺序、OPEN 目标串、WRTE 回执、CLSE 收尾，全部可验证。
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
        val adb = LocalAdb(AdbKeys(temp.newFolder("k")), port = server.port)

        assertEquals("uid=2000(shell) gid=2000(shell)", adb.shell("echo hi"))
    }

    @Test
    fun `多段输出会拼起来`() {
        server.chunks = listOf("uid=2000", "(shell) ", "context=u:r:shell:s0")
        val adb = LocalAdb(AdbKeys(temp.newFolder("k")), port = server.port)

        assertEquals("uid=2000(shell) context=u:r:shell:s0", adb.shell("id"))
    }

    @Test
    fun `未授权时先发公钥，等用户点允许`() {
        server.requireAuth = true
        server.onShell = { "ok" }
        val adb = LocalAdb(AdbKeys(temp.newFolder("k")), port = server.port)

        assertEquals("ok", adb.shell("id"))
        assertTrue("应该发过公钥，否则车机不会弹授权框", server.sawPublicKey)
        assertTrue("公钥应以 NUL 结尾", server.publicKeyEndsWithNul)
        assertTrue("弹窗里要显示用户名", server.publicKeyText.endsWith(" loveq@headunit"))
    }

    @Test
    fun `连着三次要 token 就判未授权`() {
        server.authLoopForever = true
        val adb = LocalAdb(AdbKeys(temp.newFolder("k")), port = server.port)

        try {
            adb.shell("id")
            fail("应该抛未授权")
        } catch (e: LocalAdb.Failure.Unauthorized) {
            // 预期
        }
    }

    @Test
    fun `端口不通给出连不上的明确错误`() {
        val dead = ServerSocket(0).use { it.localPort }   // 立刻释放，端口没人监听
        val adb = LocalAdb(AdbKeys(temp.newFolder("k")), port = dead)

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
        val adb = LocalAdb(AdbKeys(temp.newFolder("k")), port = server.port)

        try {
            adb.shell("id")
            fail("应该抛异常")
        } catch (e: LocalAdb.Failure) {
            // 预期：具体是哪一类不重要，关键是快速失败而不是挂住
        }
    }

    @Test
    fun `后台写入不会在车机上弹授权框`() {
        server.requireAuth = true
        server.onShell = { "ok" }
        val adb = LocalAdb(AdbKeys(temp.newFolder("k")), port = server.port)

        try {
            adb.shell("id", allowPrompt = false)
            fail("未授权又不许弹框，应该直接失败")
        } catch (e: LocalAdb.Failure.Unauthorized) {
            assertTrue(
                "自动播放时突然弹授权框会把用户吓一跳",
                !server.sawPublicKey
            )
        }
    }

    /** 按 AOSP adb 协议应答的最小 adbd。 */
    private class FakeAdbd {

        private val socket = ServerSocket(0)
        val port: Int get() = socket.localPort

        var onShell: (String) -> String = { "ok" }
        var chunks: List<String> = emptyList()
        var requireAuth = false
        var authLoopForever = false
        var dropAfterConnect = false

        var sawPublicKey = false
        var publicKeyEndsWithNul = false
        var publicKeyText = ""

        private var client: Socket? = null

        init {
            thread(isDaemon = true) {
                runCatching {
                    client = socket.accept().also { serve(it) }
                }
            }
        }

        private fun serve(socket: Socket) {
            val input = DataInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            if (dropAfterConnect) return

            // 先收客户端的 CNXN
            readFrame(input)
            // 真实 adbd 要求认证时会主动发 AUTH(TOKEN)，已授权时直接回 CNXN
            if (requireAuth || authLoopForever) {
                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_TOKEN, 0, TOKEN)
            } else {
                send(output, AdbFrames.CMD_CNXN, AdbFrames.VERSION, AdbFrames.MAX_DATA,
                    "device::features=cmd\u0000".toByteArray())
            }

            while (true) {
                val frame = readFrame(input) ?: return
                when (frame.command) {
                    AdbFrames.CMD_AUTH -> when (frame.arg0) {
                        // 客户端签名了；车机不认识这把钥匙 → 再要一次 token，逼它交公钥
                        AdbFrames.AUTH_SIGNATURE -> {
                            if (requireAuth || authLoopForever) {
                                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_TOKEN, 0, TOKEN)
                            } else {
                                send(output, AdbFrames.CMD_CNXN, AdbFrames.VERSION,
                                    AdbFrames.MAX_DATA, "device::features=cmd\u0000".toByteArray())
                            }
                        }
                        // 客户端交了公钥：正常情况下用户在车机上点「允许」
                        AdbFrames.AUTH_RSA_PUBLIC -> {
                            sawPublicKey = true
                            publicKeyEndsWithNul = frame.payload.isNotEmpty() &&
                                frame.payload.last() == 0.toByte()
                            publicKeyText = String(frame.payload, 0, (frame.payload.size - 1).coerceAtLeast(0))
                            if (authLoopForever) {
                                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_TOKEN, 0, TOKEN)
                            } else {
                                send(output, AdbFrames.CMD_CNXN, AdbFrames.VERSION,
                                    AdbFrames.MAX_DATA, "device::features=cmd\u0000".toByteArray())
                            }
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
                            readFrame(input)          // 等客户端回 OKAY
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
