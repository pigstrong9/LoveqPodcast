package cn.loveq.podcast.cluster

/**
 * 仪表盘音乐卡：向车机原厂仪表推送「正在播放」的那一行字。
 *
 * 比亚迪没有给第三方 App 开这类接口，能走的只有原厂自己的 `BYDAutoInstrumentDevice`
 * （见 `BydClusterSongTool`），而它要求调用方是 shell 用户 —— 所以整条链路是
 * 「本机 ADB → app_process → 反射 BYD 隐藏 SDK」。
 *
 * 这个文件只放**纯逻辑**（不碰 Android API），好在 JVM 单测里锁死行为。
 */
internal object ClusterCard {

    /** 原厂仪表给「其他音源」留的编号。用 11 才不会冒用酷我/CarPlay 的图标与文案。 */
    const val SOURCE_OTHERS = 11

    /** 车机对这张卡只收 255 字节 UTF-16LE 文本，超出即失败（不是截断显示）。 */
    const val MAX_TEXT_BYTES = 255

    /**
     * 两次「换内容」之间的最小间隔。写成 1.2 秒而不是 5 秒：
     * 车机上每次写入本来就要 1–3 秒，5 秒的闸门会让「换集」明显发钝
     * （用户实测：换下一集要等好几秒仪表才变）。突发连发由 600ms 合并窗口兜住。
     */
    const val MIN_GAP_MS = 1_200L

    /** 清卡用：一个空格 + stopped，原厂卡会留一行空白而不是残留上一集的名字。 */
    const val BLANK_TEXT = " "

    private const val SEPARATOR = " — "

    enum class State(val raw: Int) { Playing(1), Paused(2), Stopped(3) }

    data class Write(val text: String, val state: State) {

        /** 清卡：原厂卡上那行字要清掉。 */
        val isClearing: Boolean get() = text.isBlank()
    }

    sealed interface Result {
        data object Accepted : Result
        data class Rejected(val reason: String) : Result
    }

    /**
     * 卡片上那行字：「单集标题 — 2026.10.12」；标题为空表示没有在听。
     *
     * 中间放**日期**而不是节目名：节目名是固定的（一些事一些情），日期才能区分每期。
     */
    fun line(title: String?, subtitle: String?): String? {
        val name = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val extra = subtitle?.trim()?.takeIf { it.isNotEmpty() }
        return if (extra == null) name else "$name$SEPARATOR$extra"
    }

    /** 按 [maxBytes] 截断，且绝不切在代理对中间；截断时补省略号。 */
    fun clamp(text: String, maxBytes: Int = MAX_TEXT_BYTES): String {
        if (text.toByteArray(Charsets.UTF_16LE).size <= maxBytes) return text

        val ellipsis = "…"
        val budget = maxBytes - ellipsis.toByteArray(Charsets.UTF_16LE).size
        val kept = StringBuilder()
        var used = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                // 完整的代理对（emoji 等）算 4 字节，装不下就整体舍弃，绝不切成半个
                Character.isHighSurrogate(c) -> {
                    val low = text.getOrNull(i + 1)
                    if (low == null || !Character.isLowSurrogate(low)) {
                        i++          // 本来就是孤立高位代理，丢掉
                        continue
                    }
                    if (used + 4 > budget) break
                    kept.append(c).append(low)
                    used += 4
                    i += 2
                }
                // 孤立低位代理：丢掉
                Character.isLowSurrogate(c) -> i++
                else -> {
                    if (used + 2 > budget) break
                    kept.append(c)
                    used += 2
                    i++
                }
            }
        }
        return kept.append(ellipsis).toString()
    }

    /** 该写什么；[playing] 只影响状态，不影响是否有内容。 */
    fun next(title: String?, subtitle: String?, playing: Boolean): Write? {
        val text = line(title, subtitle) ?: return Write(BLANK_TEXT, State.Stopped)
        return Write(text, if (playing) State.Playing else State.Paused)
    }

    /**
     * 同 [next]，但「没有节目」时返回 null 而不是清卡。
     *
     * 用在「刚打开开关、授权成功」这一刻：用户可能还没开始听，此时往仪表上写一行空白
     * 没有意义，留个空白卡还容易让人以为坏了。
     */
    fun nextIfPlaying(title: String?, subtitle: String?, playing: Boolean): Write? =
        next(title, subtitle, playing)?.takeIf { it.state != State.Stopped }

    /**
     * 内容没变不写；间隔不足也不写。**但「空白 ↔ 有内容」的切换例外**。
     *
     * 两个实车问题都出在这条规则上（2026-12-07）：
     * · 启动瞬间队列还没恢复，会先推一次空内容；若真写下去，紧接着的真实标题就会被
     *   5 秒最小间隔挡掉 —— 仪表上只剩一个音符、没有节目名，要等换集才补上。
     *   所以「本来就没有内容」时干脆不写。
     * · 反过来，从空白补成真实标题、或内容消失要清空，都必须立刻生效，
     *   不能让最小间隔把它们按下去。
     */
    fun shouldWrite(previous: Write?, previousAtMs: Long, next: Write?, nowMs: Long): Boolean {
        if (next == null) return false
        if (next == previous) return false
        // 没有可清的内容：不写（省一次 app_process，也避免把真实标题挡在最小间隔外）
        if (next.isClearing && previous == null) return false
        // 跨越「空白 ↔ 有内容」的切换：立刻写，不受最小间隔限制
        if (previous == null || previous.isClearing != next.isClearing) return true
        // 同一条内容只是播放/暂停变了：用户正盯着它，也必须立刻写
        if (previous.text == next.text && previous.state != next.state) return true
        return nowMs - previousAtMs >= MIN_GAP_MS
    }
}

/** 解析工具类打印的 `source=` / `state=` / `text=` 结果行。 */
internal object ClusterCardResult {

    /** DiLink 4 实车返回过这个厂商码，它也算成功。 */
    const val VENDOR_ALT_OK = -2147482648L

    fun parse(output: String?, withText: Boolean): ClusterCard.Result {
        val text = output?.trim().orEmpty()
        if (text.isEmpty()) return ClusterCard.Result.Rejected(NO_REPLY)

        val values = mutableMapOf<String, String>()
        var failure: String? = null
        for (raw in text.lineSequence()) {
            val row = raw.trim()
            if ('=' !in row) continue
            val name = row.substringBefore('=').trim()
            val value = row.substringAfter('=').trim()
            // 工具类抛异常时打的是 write=ERR <类名>，不是数值结果
            if (value.startsWith("ERR")) failure = failure ?: cleanError(value) else values[name] = value
        }
        failure?.let { return ClusterCard.Result.Rejected(it) }

        val expected = if (withText) listOf("source", "state", "text") else listOf("state")
        for (key in expected) {
            val value = values[key] ?: return ClusterCard.Result.Rejected("缺少 $key")
            val code = value.toLongOrNull() ?: return ClusterCard.Result.Rejected("$key 不是数字：$value")
            if (code != 0L && code != VENDOR_ALT_OK) return ClusterCard.Result.Rejected("$key=$code")
        }
        return ClusterCard.Result.Accepted
    }

    const val NO_REPLY = "没有回执"

    /**
     * "ERR java.lang.ClassNotFoundException: xxx" → "ERR ClassNotFoundException"：留类名，不留消息正文；
     * "ERR too long" 这类自然语言原样保留 —— 它是车机自己的判词，删了就没法排查。
     */
    private fun cleanError(value: String): String {
        val head = value.removePrefix("ERR").trim().substringBefore(':').trim()
        if (head.isEmpty()) return "ERR"
        if ('.' !in head) return "ERR ${head.take(40)}"
        val simple = head.substringAfterLast('.')
            .filter { it.isLetterOrDigit() || it == '_' || it == '$' }
        return if (simple.isEmpty()) "ERR" else "ERR $simple"
    }
}

/** 拼 shell 命令。 */
internal object ClusterCardCommand {

    /** 必须与 `BydClusterSongTool` 的真实类名一致 —— 它靠类名被 app_process 反射加载。 */
    const val TOOL_CLASS = "cn.loveq.podcast.cluster.BydClusterSongTool"

    fun build(apkPath: String, write: ClusterCard.Write): String {
        val source = if (write.isClearing) SKIP else ClusterCard.SOURCE_OTHERS.toString()
        val state = write.state.raw.toString()
        val text = if (write.isClearing) {
            SKIP
        } else {
            // 不能用 java.util.Base64（API 26+）：本项目 minSdk 24
            Base64Codec.encode(ClusterCard.clamp(write.text).toByteArray(Charsets.UTF_8))
        }
        return "CLASSPATH=${quote(apkPath)} app_process /system/bin $TOOL_CLASS $source $state $text"
    }

    /** 清卡时不碰媒体源与文本，只用 `-` 跳过（工具类约定）。 */
    private const val SKIP = "-"

    /**
     * 命令会经 `sh -c` 执行，单引号内除单引号本身外都是字面量；
     * 单引号用 `'\''` 闭合-转义-重开。
     */
    private fun quote(path: String): String = "'" + path.replace("'", "'\\''") + "'"
}

/** ADB 报文格式（AOSP `adb/protocol.txt`）。 */
internal object AdbFrames {

    const val CMD_CNXN = 0x4e584e43
    const val CMD_AUTH = 0x48545541
    const val CMD_OPEN = 0x4e45504f
    const val CMD_OKAY = 0x59414b4f
    const val CMD_WRTE = 0x45545257
    const val CMD_CLSE = 0x45534c43

    const val AUTH_TOKEN = 1
    const val AUTH_SIGNATURE = 2
    const val AUTH_RSA_PUBLIC = 3

    const val VERSION = 0x01000000
    const val MAX_DATA = 4096

    private const val HEADER_SIZE = 24

    data class Frame(val command: Int, val arg0: Int, val arg1: Int, val payload: ByteArray)

    /** 报文头。校验和字段在这里留 0；要真正发出去用 [frame]。 */
    fun header(command: Int, arg0: Int, arg1: Int, payloadLength: Int): ByteArray =
        header(command, arg0, arg1, payloadLength, checksum = 0)

    fun checksum(payload: ByteArray): Int {
        var sum = 0
        for (byte in payload) sum += byte.toInt() and 0xFF
        return sum
    }

    /** 完整报文：头 + 负载，校验和按负载算好。 */
    fun frame(command: Int, arg0: Int, arg1: Int, payload: ByteArray): ByteArray {
        val head = header(command, arg0, arg1, payload.size, checksum(payload))
        return head + payload
    }

    /** 解析一帧；magic 或长度对不上就返回 null（宁可当坏包丢掉，也不要错位读下去）。 */
    fun parse(header: ByteArray, payload: ByteArray): Frame? {
        if (header.size != HEADER_SIZE) return null
        val buf = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val command = buf.int
        val arg0 = buf.int
        val arg1 = buf.int
        val length = buf.int
        buf.int                                    // 校验和：新版 ADB 两端都不校验，跳过
        val magic = buf.int
        if (magic != command.inv()) return null
        if (length != payload.size) return null
        return Frame(command, arg0, arg1, payload)
    }

    fun shellDestination(command: String): String = "shell:$command\u0000"

    fun hostConnectPayload(): String = "host::\u0000"

    private fun header(command: Int, arg0: Int, arg1: Int, payloadLength: Int, checksum: Int): ByteArray =
        java.nio.ByteBuffer.allocate(HEADER_SIZE)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .putInt(command)
            .putInt(arg0)
            .putInt(arg1)
            .putInt(payloadLength)
            .putInt(checksum)
            .putInt(command.inv())
            .array()
}
