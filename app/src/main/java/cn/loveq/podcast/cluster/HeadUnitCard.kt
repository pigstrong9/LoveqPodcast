package cn.loveq.podcast.cluster

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.Executors

/**
 * 「在车机仪表盘显示正在播放」的总开关与执行器。
 *
 * 整条链路：播放状态 → [ClusterCard] 算出该写什么 → 去重/限流 → 本机 ADB 跑
 * `app_process` → 反射 BYD 隐藏 SDK → 原厂仪表卡。
 *
 * 设计上的两个取舍：
 * 1. **默认关闭**，且要用户手动「授权」一次。它需要车机开启网络 ADB，属于非常规能力，
 *    不能悄悄生效。
 * 2. **后台写入绝不弹授权框**（[LocalAdb.shell] 的 `allowPrompt=false`）。只有用户点按钮时
 *    才可能弹。否则用户正听着节目，车机屏幕莫名弹出一个调试授权框。
 */
class HeadUnitCard(private val context: Context) {

    /** 设置页显示的一行状态。[warn] 为 true 时用警示色。 */
    data class Status(val label: String, val warn: Boolean = false)

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled

    private val _status = MutableStateFlow(
        if (_enabled.value) Status("等待播放…") else Status("已关闭")
    )
    val status: StateFlow<Status> = _status

    private val keys by lazy { AdbKeys(File(context.noBackupFilesDir, "adb-keys")) }
    private val adb by lazy { LocalAdb(keyProvider = { keys.keys() }) }

    /** 单线程：一次只跑一个 app_process，避免连播时几条命令撞在一起 */
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        // 兜住所有异常：这个线程上的任何漏网 Throwable 都会带走整个进程
        // （2026-12-06 实车：AdbKeys 里的 NoSuchFieldError 就是隔着 catch 崩的）
        Thread({
            try {
                runnable.run()
            } catch (e: Throwable) {
                android.util.Log.e(TAG, "head-unit-card 线程异常（已拦住，不崩进程）", e)
            }
        }, "head-unit-card").apply { isDaemon = true }
    }

    /** 最近一次收到的播放状态。即使开关关着也记下来 —— 用户在播放中途打开开关时要立刻同步 */
    @Volatile
    private var lastTrack: Track? = null

    private data class Track(val title: String?, val date: String?, val playing: Boolean)

    /** 仪表上现在是哪一行字；用来去重（内容没变就不重复写） */
    @Volatile
    private var shown: ClusterCard.Write? = null

    @Volatile
    private var shownAt = 0L

    /**
     * 连发的写入序号：换集时状态会连推几次（先 paused 再 playing），
     * 每次都是一个 app_process 冷启动（车机上 1–3 秒），连写两次就是翻倍等待。
     * 这里只让**最后一次**真正落下去。
     */
    @Volatile
    private var writeSeq = 0

    /**
     * 打开开关 = 「申请授权 + 立刻同步」一步到位，用户不用再点第二个按钮。
     *
     * 授权这一步可能让车机弹出「允许调试」框，所以放在后台线程长等（90 秒）。
     * 已经在播的话，授权成功后马上把当前这期写上去，用户放节目就能看到。
     */
    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        _enabled.value = on
        shown = null
        shownAt = 0
        if (on) {
            _status.value = Status("正在申请车机调试授权…")
            worker.execute { authorizeThenSync() }
        } else {
            _status.value = Status("已关闭")
            // 关掉开关就把仪表上那行字清掉，否则会一直留在那里
            worker.execute {
                write(ClusterCard.Write(ClusterCard.BLANK_TEXT, ClusterCard.State.Stopped), allowPrompt = false)
            }
        }
    }

    /** 播放状态变化时调用；内容没变会被去重掉。 */
    fun publish(title: String?, date: String?, playing: Boolean) {
        lastTrack = Track(title, date, playing)
        if (!_enabled.value) return
        val next = ClusterCard.next(title, date, playing) ?: return
        val now = SystemClock.elapsedRealtime()
        if (!ClusterCard.shouldWrite(shown, shownAt, next, now)) return
        shown = next
        shownAt = now

        val seq = ++writeSeq
        worker.execute {
            // 合并这一小段时间内的连发：更新的一次会顶掉这次
            runCatching { Thread.sleep(WRITE_DEBOUNCE_MS) }
            if (seq != writeSeq) return@execute
            write(next, allowPrompt = false)
        }
    }

    /** 状态变成「未授权」时给用户的补救入口（车机重启后就会走到这里）。 */
    fun retryAuthorize() {
        if (!_enabled.value) return
        _status.value = Status("正在申请车机调试授权…")
        worker.execute { authorizeThenSync() }
    }

    /** 允许车机弹授权框、长等用户去点；成功后立刻同步当前这期。 */
    private fun authorizeThenSync() {
        val out = try {
            android.util.Log.i(TAG, "adb: 连接 127.0.0.1:5555 并执行 id")
            adb.shell("id", readTimeoutMs = 12_000, authTimeoutMs = 90_000).trim()
                .also { android.util.Log.i(TAG, "adb: id 返回 ${it.take(80)}") }
        } catch (e: LocalAdb.Failure) {
            android.util.Log.w(TAG, "adb 失败：${e.message}")
            _status.value = Status(e.message ?: "授权失败", warn = true)
            return
        } catch (e: Throwable) {
            // 兜底：任何没预料到的异常都要变成一条可读状态，
            // 否则状态会永远停在「正在申请车机调试授权…」（2026-12-06 实车遇到过）
            android.util.Log.e(TAG, "授权流程异常", e)
            _status.value = Status("内部错误：${e.javaClass.simpleName}", warn = true)
            return
        }
        // 拿到 shell 回执就说明已授权。**不把 uid=2000 当门槛** —— 真正能不能写由写入结果说了算，
        // 万一某版 DiLink 的 shell 不是 2000，硬卡这条会把功能误判成不可用。
        if (out.isEmpty()) {
            _status.value = Status("车机没有返回 shell 输出，请重试", warn = true)
            return
        }

        // 还没开始听：授权成功就先停在这里，等播放时再写
        val track = lastTrack ?: run {
            _status.value = Status("已授权，播放节目即显示")
            return
        }
        val next = ClusterCard.nextIfPlaying(track.title, track.date, track.playing)
        if (next == null) {
            _status.value = Status("已授权，播放节目即显示")
            return
        }
        shown = next
        shownAt = SystemClock.elapsedRealtime()
        write(next, allowPrompt = false)
    }

    /** 服务停止/队列清空时调用，把仪表上那行字收掉。 */
    fun clear() {
        if (!_enabled.value) return
        shown = null
        shownAt = 0
        worker.execute {
            write(ClusterCard.Write(ClusterCard.BLANK_TEXT, ClusterCard.State.Stopped), allowPrompt = false)
        }
    }

    private fun write(write: ClusterCard.Write, allowPrompt: Boolean) {
        val command = ClusterCardCommand.build(apkPath(), write)
        android.util.Log.i(TAG, "write: ${if (write.isClearing) "清卡" else "text=${write.text.take(40)}"} state=${write.state.raw}")
        _status.value = Status("正在写入仪表…")
        val result = try {
            val output = adb.shell(command, allowPrompt = allowPrompt)
            ClusterCardResult.parse(output, withText = !write.isClearing)
        } catch (e: LocalAdb.Failure) {
            ClusterCard.Result.Rejected(e.message ?: "ADB 失败")
        } catch (e: Throwable) {
            // 任何没预料到的异常都只降级成一条状态，绝不让它冒到线程外
            ClusterCard.Result.Rejected("内部错误：${e.javaClass.simpleName}")
        }

        android.util.Log.i(TAG, "write 结果：$result")
        when (result) {
            is ClusterCard.Result.Accepted ->
                _status.value = Status(
                    if (write.isClearing) "已清空仪表" else "已显示：${write.text.take(30)}"
                )
            is ClusterCard.Result.Rejected -> {
                // 这次没写成功，放开去重，下次播放状态变化时再试
                shown = null
                _status.value = Status("写入失败：${result.reason}", warn = true)
            }
        }
    }

    /**
     * app_process 的 CLASSPATH 必须指向装着 [BydClusterSongTool] 的那份 dex 所在的包。
     * 分卷安装时 `sourceDir` 就是 base.apk，工具类在 base 里，正确。
     */
    private fun apkPath(): String = context.applicationInfo.sourceDir

    private companion object {
        const val TAG = "LoveqCluster"

        /** 换集时把连发的几次状态合成一次写入（车机上一次写入要 1–3 秒） */
        const val WRITE_DEBOUNCE_MS = 600L
        const val PREFS = "head_unit_card"
        const val KEY_ENABLED = "enabled"
    }
}
