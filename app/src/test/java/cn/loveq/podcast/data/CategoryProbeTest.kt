package cn.loveq.podcast.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 旧记录没有分类信息时，去哪些分类里反查「这一期属于哪儿」。
 *
 * 排除两类：
 * - **全部节目**（id 0）：什么都包含，一试就中，记下来等于没记
 * - **哇！小事情**（id -1）：虚拟分类，没有独立的官网页面可翻
 */
class CategoryProbeTest {

    @Test
    fun `不试全部节目与哇分类`() {
        val ids = categoriesToProbe(separateWow = true).map { it.id }
        assertEquals(false, ids.contains(0))
        assertEquals(false, ids.contains(Category.WOW_ID))
    }

    @Test
    fun `真正的分类都在列表里，且保持展示顺序`() {
        val ids = categoriesToProbe(separateWow = true).map { it.id }
        assertEquals(listOf(1, 5, 4, 35, 3, 38, 2), ids)
    }

    @Test
    fun `关掉分离时也不会试哇分类`() {
        val ids = categoriesToProbe(separateWow = false).map { it.id }
        assertEquals(listOf(1, 5, 4, 35, 3, 38, 2, 0).filter { it != 0 }, ids)
    }
}
