package cn.loveq.podcast.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拼那条 shell 命令。
 *
 * 这条命令要经 `sh -c` 执行，所以：路径必须带引号（`/data/app/~~随机/base.apk` 里虽无空格，
 * 但不能赌）、文本走 base64（否则引号/换行/中文全要转义）、被跳过的参数用 `-`。
 */
class ClusterCardCommandTest {

    @Test
    fun `正常写入包含三部分参数`() {
        val cmd = ClusterCardCommand.build(
            apkPath = "/data/app/~~AbC==/cn.loveq.podcast-1/base.apk",
            write = ClusterCard.Write("第 1 期 — 一些事一些情", ClusterCard.State.Playing)
        )

        assertTrue("要走 app_process", cmd.contains("app_process /system/bin"))
        assertTrue("要带上工具类", cmd.contains(ClusterCardCommand.TOOL_CLASS))
        assertTrue("CLASSPATH 要指向自身 apk", cmd.startsWith("CLASSPATH='/data/app/~~AbC==/cn.loveq.podcast-1/base.apk'"))
        assertTrue("要带媒体源", cmd.contains(" 11 "))
        assertEquals(
            "参数：source state base64",
            3,
            cmd.substringAfter(ClusterCardCommand.TOOL_CLASS).trim().split(" ").size
        )
    }

    @Test
    fun `文本走 base64，中文不会破坏命令`() {
        val text = "第 1 期 — 一些事一些情"
        val cmd = ClusterCardCommand.build("/a/base.apk", ClusterCard.Write(text, ClusterCard.State.Playing))
        val arg = cmd.substringAfter(ClusterCardCommand.TOOL_CLASS).trim().split(" ").last()

        assertEquals(
            text,
            String(java.util.Base64.getDecoder().decode(arg), Charsets.UTF_8)
        )
        assertTrue("命令里不该出现中文原文", !cmd.contains("一些事一些情"))
    }

    @Test
    fun `暂停状态写 2`() {
        val cmd = ClusterCardCommand.build("/a/base.apk", ClusterCard.Write("x", ClusterCard.State.Paused))
        assertEquals("2", cmd.substringAfter(ClusterCardCommand.TOOL_CLASS).trim().split(" ")[1])
    }

    @Test
    fun `清卡只带状态，前两个参数用短横跳过`() {
        val cmd = ClusterCardCommand.build("/a/base.apk", ClusterCard.Write(ClusterCard.BLANK_TEXT, ClusterCard.State.Stopped))
        val args = cmd.substringAfter(ClusterCardCommand.TOOL_CLASS).trim().split(" ")
        assertEquals("-", args[0])
        assertEquals("3", args[1])
        assertEquals("-", args[2])
    }

    @Test
    fun `路径里有空格也能安全执行`() {
        val cmd = ClusterCardCommand.build("/data/app/a b/base.apk", ClusterCard.Write("x", ClusterCard.State.Playing))
        assertTrue(cmd.startsWith("CLASSPATH='/data/app/a b/base.apk'"))
    }

    @Test
    fun `路径里的单引号被正确转义`() {
        val cmd = ClusterCardCommand.build("/data/it's/base.apk", ClusterCard.Write("x", ClusterCard.State.Playing))
        // 标准写法：'…'\''…'
        assertTrue(cmd.startsWith("""CLASSPATH='/data/it'\''s/base.apk'"""))
    }
}
