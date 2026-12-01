package cn.loveq.podcast.data

import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeUpdatePolicyTest {

    @Test
    fun `新集按官网顺序插入且不重复`() {
        val current = listOf(
            Episode(2, "2026.11.25", "第二期"),
            Episode(1, "2026.11.22", "第一期")
        )
        val latest = listOf(
            Episode(3, "2026.11.29", "第三期"),
            Episode(2, "2026.11.25", "第二期"),
            Episode(1, "2026.11.22", "第一期")
        )

        assertEquals(
            listOf(3L, 2L, 1L),
            current.prependNewEpisodes(latest).map { it.id }
        )
    }

    @Test
    fun `没有新集时保持原列表`() {
        val current = listOf(
            Episode(2, "2026.11.25", "第二期"),
            Episode(1, "2026.11.22", "第一期")
        )
        val latest = listOf(
            Episode(2, "2026.11.25", "第二期"),
            Episode(1, "2026.11.22", "第一期")
        )

        assertEquals(
            listOf(2L, 1L),
            current.prependNewEpisodes(latest).map { it.id }
        )
    }

    @Test
    fun `粤语列表不会因启动检查重新插入哇小事情`() {
        val current = listOf(Episode(2, "2026.11.25", "普通粤语节目"))
        val latest = listOf(
            Episode(3, "2026.11.29", "《哇！小事情》Vol.3"),
            Episode(2, "2026.11.25", "普通粤语节目")
        )

        assertEquals(
            listOf(2L),
            current.prependNewEpisodes(
                latest,
                categoryId = Category.CANTONESE_ID,
                separateWow = true
            ).map { it.id }
        )
    }

    @Test
    fun `日期筛选只插入匹配时间段的新集`() {
        val current = listOf(Episode(1, "2026.10.25", "十月旧集"))
        val latest = listOf(
            Episode(4, "2026.11.29", "十一月新集"),
            Episode(3, "2026.10.30", "十月新集"),
            Episode(1, "2026.10.25", "十月旧集")
        )

        assertEquals(
            listOf(3L, 1L),
            current.prependNewEpisodes(latest, filterYear = 2026, filterMonth = 10).map { it.id }
        )
    }
}
