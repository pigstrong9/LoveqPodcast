package cn.loveq.podcast.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 启动时要不要把列表滚到「上次听的那一期」。
 *
 * 只在**没有**年月筛选、且那期确实属于当前显示的分类时才滚。
 * 否则用户上次听的是《每周一车》、这次打开停在粤语节目，一滚就会把分类又切走 ——
 * 把刚修好的定位又打回原形。
 */
class LastPlayedJumpTest {

    @Test
    fun `同一分类就滚到那期`() {
        assertTrue(
            shouldJumpToLastPlayed(
                savedYear = 0,
                lastPlayedCategoryId = 5,
                currentCategoryId = 5
            )
        )
    }

    @Test
    fun `分类不同就不滚`() {
        assertFalse(
            shouldJumpToLastPlayed(
                savedYear = 0,
                lastPlayedCategoryId = 5,
                currentCategoryId = Category.CANTONESE_ID
            )
        )
    }

    @Test
    fun `有年月筛选时让筛选位置优先`() {
        assertFalse(
            shouldJumpToLastPlayed(
                savedYear = 2019,
                lastPlayedCategoryId = 5,
                currentCategoryId = 5
            )
        )
    }

    @Test
    fun `不知道分类时不滚`() {
        assertFalse(
            shouldJumpToLastPlayed(
                savedYear = 0,
                lastPlayedCategoryId = 0,
                currentCategoryId = 0
            )
        )
    }
}
