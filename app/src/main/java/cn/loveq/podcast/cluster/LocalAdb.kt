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
 * 握手流程（2026-12-06 在 DiLink 4 上实测过两轮，踩了两个坑）：
 * 1. 第一次 AUTH 只发**签名**；签名被拒说明车机还不认识这把钥匙。
 * 2. 第二次 AUTH 发**公钥**，车机弹「允许调试」框。**发完公钥必须断开重连** ——
 *    实测 adbd 不会在同一个连接上补发 CNXN，死等只会超时（真 adb 也是重连后才通）。
 * 3. 重连后签名就能过，直接拿到 CNXN。
 */
internal class LocalAdb(
    /** 只依赖「怎么拿到钥匙」，不关心钥匙存在哪 —— 便于测试替换成指定钥匙 */
    private val keyProvider: () -> AdbKeys.Keys,
    private val host: String = "127.0.0.1",
    private val port: Int = 5555,
    private val connectTimeoutMs: Int = 3_000
) {

    sealed class Failure(message: String) : Exception(message) {
        class Unreachable(detail: String) : Failure("连不上车机 ADB：$detail")
        class Handshake(detail: String) : Failure("ADB 握手失败：$detail")
        class Unauthorized : Failure("车机未授权本应用调试：请在车机上点「允许」，再点「重试」")
    }

    /** 一次连接尝试的结果。 */
    private sealed interface Attempt {
        class Done(val output: String) : Attempt
        class Failed(val failure: Failure) : Attempt

        /** 已把公钥交给车机，等用户点「允许」；需要断开重连再试。 */
        data object Prompted : Attempt
    }

    /**
     * 跑一条命令并返回全部输出。
     *
     * @param readTimeoutMs 单次连接里等输出的时间
     * @param authTimeoutMs 等用户在**车机屏幕上**点「允许」的总时间（这个动作只能人来点）
     * @param allowPrompt 未授权时是否递公钥（会在车机上弹授权框）。后台自动写入必须传 false
     */
    fun shell(
        command: String,
        readTimeoutMs: Int = 15_000,
        authTimeoutMs: Int = 60_000,
        allowPrompt: Boolean = true
    ): String {
        // 生成/读取密钥可能抛任何东西（缺算法、Provider 异常、老系统缺常量……），
        // 这里必须收成 Failure：裸抛到调用方的线程上会直接崩掉整个进程。
        val keySet = try {
            keyProvider()
        } catch (e: Throwable) {
            throw Failure.Handshake("生成本机密钥失败：${e.javaClass.simpleName}")
        }

        val deadline = System.currentTimeMillis() + authTimeoutMs
        var prompted = false
        while (true) {
            val attempt = try {
                connect(keySet, command, readTimeoutMs, prompt = allowPrompt && !prompted)
            } catch (e: Failure) {
                throw e
            } catch (e: IOException) {
                throw Failure.Handshake(e.message ?: e.javaClass.simpleName)
            }

            when (attempt) {
                is Attempt.Done -> return attempt.output
                // 已经交过公钥：车机可能还没把钥匙写进 adb_keys，也可能一时没回话。
                // 只要还在等待窗口内就继续试，别在第一次被拒/超时时就把用户顶回去。
                is Attempt.Failed ->
                    if (prompted && allowPrompt) {
                        if (System.currentTimeMillis() < deadline) {
                            runCatching { Thread.sleep(AUTH_RETRY_DELAY_MS) }
                        } else {
                            throw Failure.Handshake("等待车机授权超时（请在车机上点「允许」）")
                        }
                    } else {
                        throw attempt.failure
                    }
                Attempt.Prompted -> {
                    if (!allowPrompt) throw Failure.Unauthorized()
                    prompted = true
                    if (System.currentTimeMillis() >= deadline) {
                        throw Failure.Handshake("等待车机授权超时（请在车机上点「允许」）")
                    }
                    // 给车机侧写入 adb_keys 与用户点「允许」留出时间，然后重连
                    runCatching { Thread.sleep(AUTH_RETRY_DELAY_MS) }
                }
            }
        }
    }

    private fun connect(
        keySet: AdbKeys.Keys,
        command: String,
        readTimeoutMs: Int,
        prompt: Boolean
    ): Attempt {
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
            var remoteId = -1
            val collected = ByteArrayOutputStream()

            send(output, AdbFrames.CMD_CNXN, AdbFrames.VERSION, AdbFrames.MAX_DATA,
                AdbFrames.hostConnectPayload().toByteArray())

            while (true) {
                val frame = try {
                    read(input)
                } catch (e: SocketTimeoutException) {
                    // 单次连接读超时不直接判死：已交过公钥时，外层会在授权窗口内重连重试。
                    // 没交过公钥时 prompted=false，外层仍会立刻抛出这句可读错误。
                    return Attempt.Failed(Failure.Handshake("车机没有回话"))
                } catch (e: EOFException) {
                    throw Failure.Handshake("车机断开了连接")
                }

                when (frame.command) {
                    AdbFrames.CMD_CNXN ->
                        send(output, AdbFrames.CMD_OPEN, localId, 0,
                            AdbFrames.shellDestination(command).toByteArray())

                    AdbFrames.CMD_AUTH -> when (frame.arg0) {
                        AdbFrames.AUTH_TOKEN -> when {
                            !sentSignature -> {
                                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_SIGNATURE, 0,
                                    keySet.sign(frame.payload))
                                sentSignature = true
                            }
                            // 签名被拒 = 车机还不认识这把钥匙
                            !prompt -> return Attempt.Failed(Failure.Unauthorized())
                            else -> {
                                val payload = keySet.publicKeyText().toByteArray() + 0.toByte()
                                send(output, AdbFrames.CMD_AUTH, AdbFrames.AUTH_RSA_PUBLIC, 0, payload)
                                // 关键：交接完就撤，不要在同一连接上等 CNXN（实测等不到）
                                return Attempt.Prompted
                            }
                        }
                        else -> throw Failure.Handshake("未知的认证方式 ${frame.arg0}")
                    }

                    AdbFrames.CMD_OKAY ->
                        if (frame.arg1 == localId) remoteId = frame.arg0

                    AdbFrames.CMD_WRTE -> {
                        collected.write(frame.payload)
                        val remote = if (remoteId >= 0) remoteId else frame.arg0
                        send(output, AdbFrames.CMD_OKAY, localId, remote, ByteArray(0))
                    }

                    AdbFrames.CMD_CLSE -> return Attempt.Done(String(collected.toByteArray()))

                    else -> Unit   // 其它命令与本功能无关，跳过
                }
            }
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
        const val AUTH_RETRY_DELAY_MS = 1_500L
    }
}
