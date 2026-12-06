package cn.loveq.podcast.data

/** 官网节目分类，顺序即 Tab 展示顺序 */
data class Category(
    val id: Int,
    val name: String
) {
    companion object {
        const val CANTONESE_ID = 1
        const val WOW_ID = -1

        val ALL = listOf(
            Category(1, "粤语节目"),
            Category(5, "每周一车"),
            Category(4, "得闲小叙"),
            Category(35, "Hugo's Story Time"),
            Category(3, "节目精华"),
            Category(38, "节目版头"),
            Category(2, "国语节目"),
            Category(0, "全部节目")
        )

        /**
         * 启动自动下载可选的节目类型。「全部节目」不是一种节目类型，而且自动下载
         * 要判断「当前那期属不属于所选分类」，选全部会让这条判断永远成立，故排除。
         */
        val DOWNLOADABLE: List<Category> = ALL.filter { it.id != 0 }

        val WOW = Category(WOW_ID, "哇！小事情")

        fun visible(separateWow: Boolean): List<Category> =
            if (separateWow) listOf(ALL.first()) + WOW + ALL.drop(1) else ALL
    }
}

private const val WOW_TITLE = "《哇！小事情》"

fun Episode.isWow(): Boolean = title.trimStart().startsWith(WOW_TITLE)

fun List<Episode>.filterForCategory(categoryId: Int, separateWow: Boolean): List<Episode> = when {
    categoryId == Category.WOW_ID -> filter { it.isWow() }
    categoryId == Category.CANTONESE_ID && separateWow -> filterNot { it.isWow() }
    else -> this
}

/**
 * 「这一期该去哪个分类的列表里找」。
 *
 * [recordedCategoryId] 是播放时记下的分类（`Progress.categoryId`），0 表示不知道
 * —— 例如从搜索或历史进来，没有列表上下文。
 *
 * 之前的实现是硬编码「除了哇，一律当粤语节目」，于是续播一期《每周一车》会把列表切到
 * 粤语节目、再按日期到那里找，永远找不到。**优先信记录，再回落旧规则。**
 */
/**
 * 启动时要不要把列表滚到「上次听的那一期」。
 *
 * 三个条件缺一不可：没有年月筛选（有筛选时那份浏览位置优先）、
 * 那期的分类是已知的、且它正好是当前显示的分类 —— 否则一滚就会把刚恢复的分类又切走。
 */
fun shouldJumpToLastPlayed(savedYear: Int, lastPlayedCategoryId: Int, currentCategoryId: Int): Boolean {
    if (savedYear != 0) return false
    if (lastPlayedCategoryId == 0) return false
    return lastPlayedCategoryId == currentCategoryId
}

/** 反查「这一期属于哪个分类」时要逐个试的分类（排除「全部节目」和虚拟的哇分类）。 */
fun categoriesToProbe(separateWow: Boolean): List<Category> =
    Category.visible(separateWow).filter { it.id != 0 && it.id != Category.WOW_ID }

fun categoryForEpisode(recordedCategoryId: Int, isWow: Boolean, separateWow: Boolean): Category {
    // 分离时哇节目只存在于哇分类，记录里是什么都不重要
    if (separateWow && isWow) return Category.WOW
    // 「全部节目」和「未知」都不是可以用来定位的分类，回落到粤语节目
    if (recordedCategoryId != 0 && recordedCategoryId != Category.WOW_ID) {
        Category.visible(separateWow).firstOrNull { it.id == recordedCategoryId }?.let { return it }
    }
    return Category.ALL.first()
}

fun List<Episode>.prependNewEpisodes(
    latest: List<Episode>,
    filterYear: Int = 0,
    filterMonth: Int = 0,
    categoryId: Int? = null,
    separateWow: Boolean = false
): List<Episode> {
    val existingIds = mapTo(HashSet(size * 2)) { it.id }
    val eligibleLatest = if (categoryId != null) {
        latest.filterForCategory(categoryId, separateWow)
    } else {
        latest
    }
    val fresh = eligibleLatest.filter { episode ->
        episode.id !in existingIds &&
            (filterYear == 0 || if (filterMonth == 0) {
                episode.year == filterYear
            } else {
                episode.yearMonth == filterYear * 100 + filterMonth
            })
    }.distinctBy { it.id }
    return if (fresh.isEmpty()) this else fresh + this
}

data class Episode(
    val id: Long,
    val date: String,
    val title: String
) {
    /**
     * 日期形如 2026.10.12。
     *
     * year / month / yearMonth 在列表年份分组、日期筛选、跳年份二分里被高频读取，
     * 构造时一次算好，避免每次访问都去切字符串（尤其 month 早先用 split('.')，
     * 每次都会新建一个 List）。解析不出来的字段给 0，比较时自然排到最旧一侧。
     */
    val year: Int
    val month: Int

    /** 年*100+月：同月内的排序与筛选键（列表整体是新→旧排布） */
    val yearMonth: Int

    init {
        val firstDot = date.indexOf('.')
        year = (if (firstDot >= 0) date.substring(0, firstDot) else date).toIntOrNull() ?: 0
        month = if (firstDot < 0) {
            0
        } else {
            val rest = date.substring(firstDot + 1)
            val secondDot = rest.indexOf('.')
            (if (secondDot >= 0) rest.substring(0, secondDot) else rest).toIntOrNull() ?: 0
        }
        yearMonth = year * 100 + month
    }
}

data class PageResult(
    val episodes: List<Episode>,
    val totalPages: Int
)

data class EpisodeAudio(
    val url: String,
    val title: String?
)

data class Progress(
    val id: Long,
    val positionMs: Long,
    val durationMs: Long,
    val done: Boolean,
    val title: String,
    val date: String,
    val updatedAt: Long,
    /**
     * 这一期是从哪个分类的列表里播的（`Category.id`）；0 表示不知道
     * （从搜索/历史进来没有列表上下文）。
     *
     * 用来在续播时把列表切到正确的分类 —— 否则《每周一车》的节目会被拿去粤语节目里找。
     */
    val categoryId: Int = 0
)

/**
 * 这一期还能接着听吗 —— 「听完」这条规则的唯一出处。
 *
 * 听完的一期有两层影响，必须统一：服务对听完的一期是从 **0** 重新播
 * （见 PlaybackService.startAtSavedPosition），所以听完的既不该在列表顶部给
 * 「继续播放」，也不该被启动自动续播接上。界面不提供的事，自动也不做。
 *
 * 因此列表（EpisodeList）和闸门（[shouldAutoResume]）都引这里，别各写各的 `!done`。
 */
internal val Progress.canResume: Boolean get() = !done
