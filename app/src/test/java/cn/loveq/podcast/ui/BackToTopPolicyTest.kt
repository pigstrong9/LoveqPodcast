package cn.loveq.podcast.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackToTopPolicyTest {

    @Test
    fun `最近十期不显示回到顶部`() {
        for (index in 0 until 10) {
            assertFalse(shouldShowBackToTop(filtering = false, firstVisibleItemIndex = index))
        }
    }

    @Test
    fun `滑到更早节目后显示回到顶部`() {
        assertTrue(shouldShowBackToTop(filtering = false, firstVisibleItemIndex = 10))
        assertTrue(shouldShowBackToTop(filtering = false, firstVisibleItemIndex = 40))
    }

    @Test
    fun `日期筛选态始终显示回到顶部用于退出筛选`() {
        assertTrue(shouldShowBackToTop(filtering = true, firstVisibleItemIndex = 0))
    }
}
