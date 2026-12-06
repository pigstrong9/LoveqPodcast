package cn.loveq.podcast.cluster

import android.content.Context
import android.os.Looper

/**
 * 在**车机的 adb shell 进程里**运行的工具类，负责把「正在播放」写进原厂仪表卡。
 *
 * 入口是 `app_process`，CLASSPATH 指向本应用自己的 APK：
 * ```
 * CLASSPATH=<base.apk> app_process /system/bin cn.loveq.podcast.cluster.BydClusterSongTool 11 1 <base64>
 * ```
 * 参数：媒体源 / 播放状态 / base64(UTF-8 文本)，任一项传 `-` 表示跳过。
 *
 * 为什么要绕这么一圈（而不是在 App 进程里直接调）：比亚迪的
 * `BYDAutoInstrumentDevice.getInstance()` 会在**调用方**侧检查 `BYDAUTO_INSTRUMENT_*` 权限，
 * 普通应用拿不到；autoservice 服务端则接受 shell 用户。所以只能以 shell 身份反射调用。
 *
 * 打印格式固定为 `name=result`，由 App 侧 [ClusterCardResult] 逐行校验 ——
 * 进程退 0 不代表写入成功。
 *
 * ⚠️ 这个类被 R8 按类名保留（见 proguard-rules.pro），**不要改名或放进 internal 包**
 * —— 改名后车机上会直接 ClassNotFoundException。
 */
object BydClusterSongTool {

    /** 仪表设备号（原厂媒体控制器用的就是它）。 */
    private const val DEVICE = 1007

    /** 媒体源：0x33F00030。 */
    private const val SOURCE_FEATURE = 0x33F00030

    /** 播放状态：1 播放 / 2 暂停 / 3 停止。 */
    private const val STATE_FEATURE = 0x43E0000A

    /** 歌名文本（UTF-16LE，≤255 字节）。 */
    private const val TEXT_FEATURE = 0x43FB1008

    private const val SKIP = "-"

    private const val DEVICE_CLASS = "android.hardware.bydauto.instrument.BYDAutoInstrumentDevice"

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            write(args)
        } catch (error: Throwable) {
            // 只打类名与简短消息：车机日志里不需要整段堆栈，App 侧也只要一个可读的原因
            println("write=ERR ${describe(error)}")
        } finally {
            // ActivityThread.systemMain() 会留下线程，不主动退进程这条命令就不返回
            System.exit(0)
        }
    }

    private fun write(args: Array<String>) {
        // 反射调用需要一个 Context，而 shell 进程里没有 Activity：按 AOSP 的常规做法拿 system context
        runCatching { Looper.prepareMainLooper() }
        val activityThread = Class.forName("android.app.ActivityThread")
        val main = activityThread.getMethod("systemMain").invoke(null)
        val context = activityThread.getMethod("getSystemContext").invoke(main) as Context

        val deviceClass = Class.forName(DEVICE_CLASS)
        val device = instantiate(deviceClass, context)

        val int = Int::class.javaPrimitiveType!!
        val setMediaState = deviceClass.getMethod("setMediaState", int, int, int)
        val setMediaInfo = deviceClass.getMethod("setMediaInfo", int, int, ByteArray::class.java)

        args.getOrNull(0)?.takeIf { it != SKIP }?.let { raw ->
            println("source=" + setMediaState.invoke(device, DEVICE, SOURCE_FEATURE, raw.toInt()))
        }
        args.getOrNull(1)?.takeIf { it != SKIP }?.let { raw ->
            println("state=" + setMediaState.invoke(device, DEVICE, STATE_FEATURE, raw.toInt()))
        }
        args.getOrNull(2)?.takeIf { it != SKIP }?.let { encoded ->
            val text = String(Base64Codec.decode(encoded), Charsets.UTF_8)
                .toByteArray(Charsets.UTF_16LE)
            if (text.size > ClusterCard.MAX_TEXT_BYTES) {
                println("text=ERR too long")
            } else {
                println("text=" + setMediaInfo.invoke(device, DEVICE, TEXT_FEATURE, text))
            }
        }
    }

    /**
     * `getInstance` 自己会做权限检查并抛异常（在 shell 身份下才会通过）；
     * 万一它被挡，就照它内部的构造方式直接 new 一个 —— 服务端认可 shell，调用仍会成功。
     */
    private fun instantiate(deviceClass: Class<*>, context: Context): Any =
        runCatching { deviceClass.getMethod("getInstance", Context::class.java).invoke(null, context) }
            .getOrElse {
                deviceClass.getDeclaredConstructor(Context::class.java)
                    .apply { isAccessible = true }
                    .newInstance(context)
            }

    private fun describe(error: Throwable): String {
        val cause = error.cause ?: error
        val message = cause.message?.take(120)
        return cause.javaClass.name + (message?.let { ": $it" } ?: "")
    }
}
