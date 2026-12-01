package cn.loveq.podcast.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryFilterTest {

    @Test
    fun `关闭开关时栏目保持原样并且不含哇小事情`() {
        assertEquals(
            listOf("粤语节目", "每周一车", "得闲小叙", "Hugo's Story Time", "节目精华", "节目版头", "国语节目", "全部节目"),
            Category.visible(separateWow = false).map { it.name }
        )
    }

    @Test
    fun `开启开关时哇小事情插在粤语节目后面`() {
        assertEquals(
            listOf("粤语节目", "哇！小事情", "每周一车", "得闲小叙", "Hugo's Story Time", "节目精华", "节目版头", "国语节目", "全部节目"),
            Category.visible(separateWow = true).map { it.name }
        )
    }

    @Test
    fun `粤语节目在开关开启时移出哇小事情并保持顺序`() {
        val episodes = listOf(
            Episode(3, "2026.11.29", "《哇！小事情》Vol.3 肉麻报警！各位BB猪集合！"),
            Episode(2, "2026.11.25", "当爱已成往事，领证已成习惯"),
            Episode(1, "2026.11.22", "《哇！小事情》Vol.2 教我做事？收爹味啦你！")
        )

        assertEquals(
            listOf(2L),
            episodes.filterForCategory(Category.CANTONESE_ID, separateWow = true).map { it.id }
        )
    }

    @Test
    fun `粤语节目在开关关闭时保留哇小事情`() {
        val episodes = listOf(
            Episode(2, "2026.11.25", "当爱已成往事，领证已成习惯"),
            Episode(1, "2026.11.22", "《哇！小事情》Vol.2 教我做事？收爹味啦你！")
        )

        assertEquals(
            listOf(2L, 1L),
            episodes.filterForCategory(Category.CANTONESE_ID, separateWow = false).map { it.id }
        )
    }

    @Test
    fun `哇小事情栏目只保留标题包含哇小事情的节目`() {
        val episodes = listOf(
            Episode(3, "2026.11.29", "《哇！小事情》Vol.3 肉麻报警！各位BB猪集合！"),
            Episode(2, "2026.11.25", "当爱已成往事，领证已成习惯"),
            Episode(1, "2026.11.15", "《哇！小事情》Vol.1 校园多恋事，讲出来一起社死")
        )

        assertEquals(
            listOf(3L, 1L),
            episodes.filterForCategory(Category.WOW_ID, separateWow = true).map { it.id }
        )
    }

    @Test
    fun `识别哇小事情标题`() {
        assertTrue(Episode(1, "2026.11.15", "《哇！小事情》Vol.1 校园多恋事").isWow())
        assertFalse(Episode(2, "2026.11.25", "当爱已成往事，领证已成习惯").isWow())
    }

    @Test
    fun `只有标题开头标注哇小事情才算栏目节目`() {
        assertTrue(Episode(1, "2026.11.15", "  《哇！小事情》Vol.1 校园多恋事").isWow())
        assertFalse(Episode(2, "2026.11.25", "阿智聊《哇！小事情》的幕后故事").isWow())
    }

    @Test
    fun `其他栏目不受开关影响`() {
        val episodes = listOf(
            Episode(3, "2026.11.29", "《哇！小事情》Vol.3 肉麻报警！各位BB猪集合！"),
            Episode(2, "2026.11.25", "当爱已成往事，领证已成习惯")
        )

        assertEquals(
            listOf(3L, 2L),
            episodes.filterForCategory(0, separateWow = true).map { it.id }
        )
        assertEquals(
            listOf(3L, 2L),
            episodes.filterForCategory(5, separateWow = true).map { it.id }
        )
    }
}
