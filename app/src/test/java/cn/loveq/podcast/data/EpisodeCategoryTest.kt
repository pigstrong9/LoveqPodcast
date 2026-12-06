package cn.loveq.podcast.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「这一期该去哪个分类的列表里找」。
 *
 * 之前这里是硬编码的：除了《哇！小事情》特判，**其余一律当粤语节目**
 * （`Category.ALL.first()`）。于是续播一期《每周一车》时，列表会切到粤语节目，
 * 再按日期去那里找，自然找不到 —— 用户看到的就是「打开还是粤语节目列表」。
 *
 * 现在优先用播放时记下的分类；没记下（例如从搜索/历史进来）才回落到旧规则。
 */
class EpisodeCategoryTest {

    @Test
    fun `按播放时记下的分类定位`() {
        assertEquals(
            5,
            categoryForEpisode(recordedCategoryId = 5, isWow = false, separateWow = false).id
        )
        assertEquals(
            4,
            categoryForEpisode(recordedCategoryId = 4, isWow = false, separateWow = false).id
        )
    }

    @Test
    fun `没有记录时回落到粤语节目`() {
        assertEquals(
            Category.CANTONESE_ID,
            categoryForEpisode(recordedCategoryId = 0, isWow = false, separateWow = false).id
        )
    }

    @Test
    fun `分离哇小事情时哇就归到哇分类`() {
        assertEquals(
            Category.WOW_ID,
            categoryForEpisode(recordedCategoryId = 0, isWow = true, separateWow = true).id
        )
        // 即使记录的是粤语节目，分离后它也不在粤语列表里了
        assertEquals(
            Category.WOW_ID,
            categoryForEpisode(recordedCategoryId = Category.CANTONESE_ID, isWow = true, separateWow = true).id
        )
    }

    @Test
    fun `没分离哇小事情时按记录走`() {
        // 关掉分离后，哇节目就混在粤语节目里
        assertEquals(
            Category.CANTONESE_ID,
            categoryForEpisode(recordedCategoryId = Category.CANTONESE_ID, isWow = true, separateWow = false).id
        )
    }

    @Test
    fun `记录的是已隐藏的哇分类时回落到粤语`() {
        // 曾经开着分离播放过哇节目；后来关掉分离，哇分类不再可见
        assertEquals(
            Category.CANTONESE_ID,
            categoryForEpisode(recordedCategoryId = Category.WOW_ID, isWow = true, separateWow = false).id
        )
    }

    @Test
    fun `记录全部节目时回落到粤语而不是停在全部`() {
        // 「全部节目」不是一个能用来定位的分类
        assertEquals(
            Category.CANTONESE_ID,
            categoryForEpisode(recordedCategoryId = 0, isWow = false, separateWow = false).id
        )
    }
}
