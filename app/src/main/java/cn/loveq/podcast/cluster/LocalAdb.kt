package cn.loveq.podcast.cluster

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Random

/**
 * 极简 ADB 客户端：只为了在车机本机跑一条 shell 命令。
 *
 * 为什么不用现成库：`dev.mobile:dadb` 依赖 `java.util.Base64`（API 26+）、
 * 要求 adbd 支持 `shell,v2`，并且会把「连接串里没有 features」当作致命错误；
 * 车机的 adbd 是 AOSP 的，但这些假设没必要全押上 —— 这里只实现真正用到的那几步。
 *
 * 之所以必须走本机 ADB：比亚迪的 `BYDAutoInstrumentDevice` 会在**调用方**侧校验
 * BYD 权限，普通 App 一律被拒，而 autoservice 接受 shell 用户。
 *
 * 报文格式见 AOSP `adb/protocol.txt`：24 字节头（六个小端 32 位）+ 负载。
 */
internal class LocalAdb(
    private val keys: AdbKeys,
    private val host: String = "127.0.0.1",
    private val port: Int = 5555,
    private val connectTimeoutMs: Int = 3_000
) {

    sealed class Failure(message: String) : Exception(message) {
        class Unreachable(detail: String) : Failure("连不上车机 ADB：$detail")
        class Handshake(detail: String) : Failure("ADB 握手失败：$detail")
        class Unauthorized : Failure("车机未授权本应用调试：请在车机上点「允许」，再点「重试」")
    }

    /**
     * 跑一条命令并返回全部输出。
     *
     * @param readTimeoutMs 等输出的时间
     * @param authTimeoutMs 等用户在**车机屏幕上**点「允许」的时间（这个动作只能人来点）
     * @param allowPrompt 未授权时是否递公钥（会在车机上弹授权框）。后台自动写入必须传 false ——
     *   否则用户正听着节目，车机屏幕突然弹一个调试授权框，很莫名
     */
    fun shell(
        command: String,
        readTimeoutMs: Int = 15_000,
        authTimeoutMs: Int = 60_000,
        allowPrompt: Boolean = true
    ): String {
        val keySet = keys.keys()
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, port), connectTimeoutMs)
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw Failure.Unreachable(e.message ?: e.javaClass.simpleName)
        }

        try {
            socket.soTimeout = readTimeoutMs
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = BufferedOutputStream(socket.getOutputStream())

            val localId = Random().nextInt()
            var sentSignature = false
            var sentPublicKey = false
            var remoteId = -1
            val collected = ByteArrayOutputStream()

            send(output, AdbFrames.CMD_CNXN, AdbFrames.VERSION, AdbFrames.MAX_DATA,
                AdbFrames.hostConnectPayload().toByteArray())

            while (true) {
                val frame = try {
                    read(input)
                } catch (e: SocketTimeoutException) {
                    throw Failure.Handshake(
                        if (sentPublicKey) "等待车机授权超时（请在车机上点「允许」）" else "车机没有回话"
                    )
                } catch (e: EOFException) {
                    throw Failure.Handshake("车机断开了连接")
                }

                when (frame.command) {
                    AdbFrames.CMD_CNXN ->
                        send(output, AdbFrames.CMD_OPEN, localId, 0,
                            AdbFrames.shellDestination(command).toByteArray())

                    AdbFrames.CMD_AUTH -> when (frame.arg0) {
                        AdbFrames.AUTH_TOKEN -> when {
                            // 第一次：用私钥签 token，已授权过的车机直接放行
                            !sentSignature -> {
                                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_SIGNATURE, 0,
                                    keySet.sign(frame.payload))
                                sentSignature = true
                            }
                            // 第二次：车机不认识这把钥匙 → 递公钥，车机弹授权框
                            !sentPublicKey -> {
                                if (!allowPrompt) throw Failure.Unauthorized()
                                val payload = keySet.publicKeyText().toByteArray() + 0.toByte()
                                socket.soTimeout = authTimeoutMs
                                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_RSA_PUBLIC, 0, payload)
                                sentPublicKey = true
                            }
                            else -> throw Failure.Unauthorized()
                        }
                        else -> throw Failure.Handshake("未知的认证方式 ${frame.arg0}")
                    }

                    AdbFrames.CMD_OKAY ->
                        if (frame.arg1 == localId) remoteId = frame.arg0

                    AdbFrames.CMD_WRTE -> {
                        collected.write(frame.payload)
                        // 每收到一段就回执，否则车机会停在那里等流控
                        val remote = if (remoteId >= 0) remoteId else frame.arg0
                        send(output, AdbFrames.CMD_OKAY, localId, remote, ByteArray(0))
                    }

                    AdbFrames.CMD_CLSE -> return String(collected.toByteArray())

                    else -> Unit   // 其它命令（如设备属性）与本功能无关，跳过
                }
            }
        } catch (e: Failure) {
            throw e
        } catch (e: IOException) {
            throw Failure.Handshake(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun send(output: OutputStream, command: Int, arg0: Int, arg1: Int, payload: ByteArray) {
        output.write(AdbFrames.frame(command, arg0, arg1, payload))
        output.flush()
    }

    private fun read(input: DataInputStream): AdbFrames.Frame {
        val header = ByteArray(HEADER_SIZE)
        input.readFully(header)
        val length = java.nio.ByteBuffer.wrap(header)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .getInt(12)
        if (length < 0 || length > MAX_PAYLOAD) throw Failure.Handshake("报文长度异常：$length")
        val payload = ByteArray(length)
        input.readFully(payload)
        return AdbFrames.parse(header, payload) ?: throw Failure.Handshake("报文 magic 不匹配")
    }

    private companion object {
        const val HEADER_SIZE = 24
        const val MAX_PAYLOAD = 1 shl 20
    }
}
