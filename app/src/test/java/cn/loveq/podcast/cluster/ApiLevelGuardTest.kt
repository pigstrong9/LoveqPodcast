package cn.loveq.podcast.cluster

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 守住「只在高版本 Android 才有的 JDK API」。
 *
 * 2026-12-06 实车事故：`AdbKeys` 里用了 `BigInteger.TWO` 求 R² mod n。
 * 那个常量是 **Java 9 / Android API 31** 才加的，而 DiLink 4 是 **Android 10（API 29）**，
 * 于是抛出 `NoSuchFieldError`，把 `head-unit-card` 线程带走、整个进程崩掉 —— 用户看到的就是
 * 打开仪表盘开关后一直闪退。
 *
 * **单测为什么没抓到**：JVM 单测跑在 JDK 17 上，那里 `TWO` 是存在的。这类「编译能过、
 * 本机能过、真机崩」的问题只能在源码层面拦。项目 minSdk 是 24，凡是晚于它的
 * **字段/方法**都得先查一遍 API level。
 */
class ApiLevelGuardTest {

    /** 关键字 → 它真正可用的最低 API（说明用，不参与判断） */
    private val forbidden = listOf(
        "BigInteger.TWO" to "Android API 31 / Java 9",
        "java.util.Base64." to "Android API 26",
        "java.nio.file.Paths" to "Android API 26",
        "List.of(" to "Android API 30 / Java 9",
        "Map.of(" to "Android API 30 / Java 9",
        "Set.of(" to "Android API 30 / Java 9",
        "String.join(" to "Android API 26 / Java 8"
    )

    @Test
    fun `主源码不使用高版本才有的 JDK API`() {
        val sourceRoot = File("src/main/java")
        assertTrue("找不到源码目录：${sourceRoot.absolutePath}", sourceRoot.isDirectory)

        val hits = mutableListOf<String>()
        sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { index, raw ->
                    val line = raw.trim()
                    // 注释里提到这些名字是允许的（本文件就在讲这个坑）
                    if (line.startsWith("//") || line.startsWith("*") || line.startsWith("/*")) return@forEachIndexed
                    forbidden.forEach { (token, api) ->
                        if (line.contains(token)) {
                            hits += "${file.path}:${index + 1} 用了 $token（需要 $api）"
                        }
                    }
                }
            }

        assertTrue(
            "以下位置用了比 minSdk 24 更高的 API：\n" + hits.joinToString("\n"),
            hits.isEmpty()
        )
    }
}
