package cn.loveq.podcast.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 解析工具类打印回来的结果。
 *
 * **不能拿退出码当成功**：`app_process` 起得来、类也加载了，但车机那边的写入可能被拒
 * （权限、参数越界、设备号不对），此时进程照样退 0。DiPlay 在这里踩过坑，做法是
 * 逐行校验它打印的 `source=` / `state=` / `text=` 三行是否齐全且为成功码。
 *
 * 另一个坑：DiLink 4 实车返回过 `-2147482648` 这个厂商码，**它也算成功**。
 */
class ClusterCardResultTest {

    @Test
    fun `三行全 0 是成功`() {
        val out = "source=0\nstate=0\ntext=0\n"
        assertEquals(ClusterCard.Result.Accepted, ClusterCardResult.parse(out, withText = true))
    }

    @Test
    fun `厂商码也算成功`() {
        val out = "source=${ClusterCardResult.VENDOR_ALT_OK}\n" +
            "state=${ClusterCardResult.VENDOR_ALT_OK}\n" +
            "text=${ClusterCardResult.VENDOR_ALT_OK}\n"
        assertEquals(ClusterCard.Result.Accepted, ClusterCardResult.parse(out, withText = true))
    }

    @Test
    fun `清卡只写状态，不要求 text 行`() {
        val out = "state=0\n"
        assertEquals(ClusterCard.Result.Accepted, ClusterCardResult.parse(out, withText = false))
    }

    @Test
    fun `缺行判失败`() {
        val out = "source=0\nstate=0\n"
        val result = ClusterCardResult.parse(out, withText = true)
        assertTrue("应判失败：$result", result is ClusterCard.Result.Rejected)
    }

    @Test
    fun `文本过长判失败`() {
        val out = "source=0\nstate=0\ntext=ERR too long\n"
        val result = ClusterCardResult.parse(out, withText = true)
        assertTrue(result is ClusterCard.Result.Rejected)
        assertTrue((result as ClusterCard.Result.Rejected).reason.contains("too long"))
    }

    @Test
    fun `异常类名会被带进原因里，便于排查`() {
        val out = "write=ERR java.lang.ClassNotFoundException: android.hardware.bydauto.instrument.BYDAutoInstrumentDevice\n"
        val result = ClusterCardResult.parse(out, withText = true)
        assertTrue(result is ClusterCard.Result.Rejected)
        assertTrue(
            "原因里应保留异常类名（不含包路径）",
            (result as ClusterCard.Result.Rejected).reason.contains("ClassNotFoundException")
        )
    }

    @Test
    fun `没有输出判失败`() {
        val result = ClusterCardResult.parse(null, withText = true)
        assertTrue(result is ClusterCard.Result.Rejected)
        assertEquals("没有回执", (result as ClusterCard.Result.Rejected).reason)
    }

    @Test
    fun `空输出判失败`() {
        assertTrue(ClusterCardResult.parse("   \n", withText = true) is ClusterCard.Result.Rejected)
    }

    @Test
    fun `非数字结果判失败`() {
        val out = "source=ok\nstate=ok\ntext=ok\n"
        assertTrue(ClusterCardResult.parse(out, withText = true) is ClusterCard.Result.Rejected)
    }
}
