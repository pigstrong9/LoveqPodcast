package cn.loveq.podcast.data

import android.content.Context
import android.content.SharedPreferences
import cn.loveq.podcast.playback.SkipBlankDefaults
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * 上次浏览的列表位置：分类 + 年月筛选。
 * year 为 0 表示当时没有筛选（列表停在最新一期）。
 */
data class ListPosition(val categoryId: Int, val year: Int, val month: Int)

/** 外观模式：跟随系统 / 始终浅色 / 始终深色 */
enum class ThemeMode(val storageValue: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2);

    companion object {
        fun fromStorage(value: Int): ThemeMode =
            values().firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

/**
 * 播放进度与设置，全部存本地 SharedPreferences，无任何账号体系。
 * 进度按节目 id 记录：positionMs / durationMs / done / 标题 / 日期。
 */
class ProgressStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("loveq_progress", Context.MODE_PRIVATE)

    /**
     * 车机是直接断电的，apply() 只保证内存立即可见、落盘交给系统后台线程，
     * 熄火时最近几次进度可能压根没写到闪存上。
     * 所以所有写都走这个单线程队列 + commit()：串行保证后写的不会先落盘，
     * commit() 保证函数返回时数据已经真正写下去。
     */
    private val writes = Executors.newSingleThreadExecutor()

    /**
     * 时长单独在内存里留一份：落盘改成异步后，prefs 的内存表要等队列任务跑完才更新，
     * 直接从 prefs 读会读到滞后值（「听完标记」紧跟在一次 save 之后，最容易踩到）。
     */
    private val durations = HashMap<Long, Long>()

    private val _progressMap = MutableStateFlow<Map<Long, Progress>>(emptyMap())
    val progressMap: StateFlow<Map<Long, Progress>> = _progressMap

    private val _lastId = MutableStateFlow<Long?>(null)
    val lastId: StateFlow<Long?> = _lastId

    /**
     * 是否隐藏顶部状态栏（沉浸式）。
     *
     * 车机顶栏占着一条、又要全屏观感，所以默认隐藏（与历史行为一致）；
     * 手机/平板上要看到时间和通知图标，可以在设置里关掉。
     * 用 StateFlow 暴露：Activity 订阅它即时切换，不必重启界面。
     */
    private val _immersive = MutableStateFlow(prefs.getBoolean(KEY_IMMERSIVE, true))
    val immersive: StateFlow<Boolean> = _immersive

    fun setImmersive(hidden: Boolean) {
        _immersive.value = hidden
        persist(prefs.edit().putBoolean(KEY_IMMERSIVE, hidden))
    }

    /**
     * 启动时自动接着上次收听的那期继续播放。
     *
     * 默认关：这是「一打开应用就出声」的行为，车机上每次点火都会占用音响，
     * 得用户明确点头。判断逻辑见 [shouldAutoResume]。
     */
    /**
     * 启动自动续播，**默认开**（2026-12 用户要求「默认播放上次播放的节目」）。
     *
     * 这里用的是「键不存在才用新默认值」：老用户如果明确关过这个开关，键里是 false，
     * 不会被这次改默认值重新打开 —— 改默认不该覆盖用户的显式选择。
     */
    private val _autoResume = MutableStateFlow(prefs.getBoolean(KEY_AUTO_RESUME, AUTO_RESUME_DEFAULT))
    val autoResume: StateFlow<Boolean> = _autoResume

    fun setAutoResume(on: Boolean) {
        _autoResume.value = on
        persist(prefs.edit().putBoolean(KEY_AUTO_RESUME, on))
    }

    private val _checkNewOnLaunch = MutableStateFlow(prefs.getBoolean(KEY_CHECK_NEW_ON_LAUNCH, true))
    val checkNewOnLaunch: StateFlow<Boolean> = _checkNewOnLaunch

    fun setCheckNewOnLaunch(on: Boolean) {
        _checkNewOnLaunch.value = on
        persist(prefs.edit().putBoolean(KEY_CHECK_NEW_ON_LAUNCH, on))
    }

    private val _separateWow = MutableStateFlow(prefs.getBoolean(KEY_SEPARATE_WOW, false))
    val separateWow: StateFlow<Boolean> = _separateWow

    fun setSeparateWow(on: Boolean) {
        _separateWow.value = on
        persist(prefs.edit().putBoolean(KEY_SEPARATE_WOW, on))
    }

    /**
     * 启动时自动缓存「当前那期 → 最新」之间未缓存的节目。
     *
     * 默认关：一次可能排进 5 期（约 650MB），车机是按流量/存储过日子的，
     * 必须由用户明确打开。具体下载哪些由 AutoDownloadCoordinator 决定。
     */
    private val _autoDownload = MutableStateFlow(prefs.getBoolean(KEY_AUTO_DOWNLOAD, false))
    val autoDownload: StateFlow<Boolean> = _autoDownload

    fun setAutoDownload(on: Boolean) {
        _autoDownload.value = on
        persist(prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD, on))
    }

    /** 自动下载针对的分类 id，默认粤语节目（唯一有全库本地索引的分类） */
    private val _autoDownloadCategory = MutableStateFlow(
        prefs.getInt(KEY_AUTO_DOWNLOAD_CATEGORY, Category.CANTONESE_ID)
    )
    val autoDownloadCategory: StateFlow<Int> = _autoDownloadCategory

    fun setAutoDownloadCategory(categoryId: Int) {
        _autoDownloadCategory.value = categoryId
        persist(prefs.edit().putInt(KEY_AUTO_DOWNLOAD_CATEGORY, categoryId))
    }

    /**
     * 跳过空白（片头/片尾各跳 N 分钟）。
     *
     * 默认关：跳首尾会切掉内容，必须用户明确打开。时长在设置页可调（2–5 分钟），
     * 底部播放设置面板只负责开关。
     */
    private val _skipBlank = MutableStateFlow(prefs.getBoolean(KEY_SKIP_BLANK, false))
    val skipBlank: StateFlow<Boolean> = _skipBlank

    fun setSkipBlank(on: Boolean) {
        _skipBlank.value = on
        persist(prefs.edit().putBoolean(KEY_SKIP_BLANK, on))
    }

    private val _skipBlankMinutes = MutableStateFlow(
        prefs.getInt(KEY_SKIP_BLANK_MINUTES, SkipBlankDefaults.MINUTES)
            .coerceIn(SkipBlankDefaults.MIN_MINUTES, SkipBlankDefaults.MAX_MINUTES)
    )
    val skipBlankMinutes: StateFlow<Int> = _skipBlankMinutes

    fun setSkipBlankMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(
            SkipBlankDefaults.MIN_MINUTES,
            SkipBlankDefaults.MAX_MINUTES
        )
        _skipBlankMinutes.value = clamped
        persist(prefs.edit().putInt(KEY_SKIP_BLANK_MINUTES, clamped))
    }

    /** 人声增强（高通 + 人声频段提亮 + 软限幅），默认关 */
    private val _vocalBoost = MutableStateFlow(prefs.getBoolean(KEY_VOCAL_BOOST, false))
    val vocalBoost: StateFlow<Boolean> = _vocalBoost

    fun setVocalBoost(on: Boolean) {
        _vocalBoost.value = on
        persist(prefs.edit().putBoolean(KEY_VOCAL_BOOST, on))
    }

    /**
     * 外观模式，默认跟随系统。
     *
     * 车机常年深色、手机可能白天浅色，所以给了「始终浅色/始终深色」两个手动档；
     * 用 StateFlow 暴露，切换后界面立刻重组，不必重启。
     */
    private val _themeMode = MutableStateFlow(
        ThemeMode.fromStorage(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.storageValue))
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        persist(prefs.edit().putInt(KEY_THEME_MODE, mode.storageValue))
    }

    init {
        reload()
    }

    @Synchronized
    private fun reload() {
        val map = mutableMapOf<Long, Progress>()
        var lastId: Long? = null
        for ((key, value) in prefs.all) {
            when {
                key.startsWith(KEY_POS) -> {
                    val id = key.removePrefix(KEY_POS).toLongOrNull() ?: continue
                    val pos = (value as? Long) ?: 0L
                    val dur = prefs.getLong(KEY_DUR + id, 0L)
                    val done = prefs.getBoolean(KEY_DONE + id, false)
                    val meta = prefs.getString(KEY_META + id, null)
                    val metaJson = meta?.let { runCatching { JSONObject(it) }.getOrNull() }
                    map[id] = Progress(
                        id = id,
                        positionMs = pos,
                        durationMs = dur,
                        done = done,
                        title = metaJson?.optString("title") ?: "",
                        date = metaJson?.optString("date") ?: "",
                        updatedAt = prefs.getLong(KEY_TIME + id, 0L),
                        categoryId = prefs.getInt(KEY_CAT + id, 0)
                    )
                }
                key == KEY_LAST -> lastId = (value as? Long)
                key.startsWith(KEY_DUR) -> {
                    val id = key.removePrefix(KEY_DUR).toLongOrNull() ?: continue
                    val dur = (value as? Long) ?: 0L
                    if (dur > 0) durations[id] = dur
                }
            }
        }
        _progressMap.value = map
        _lastId.value = lastId
    }

    @Synchronized
    fun save(id: Long, positionMs: Long, durationMs: Long, title: String, date: String) {
        val pos = positionMs.coerceAtLeast(0)
        val dur = if (durationMs > 0) durationMs
        else durations[id] ?: prefs.getLong(KEY_DUR + id, 0L)
        if (dur > 0) durations[id] = dur
        val done = dur > 0 && pos >= dur - DONE_EPSILON
        val now = System.currentTimeMillis()
        persist(
            prefs.edit()
                .putLong(KEY_POS + id, pos)
                .putLong(KEY_DUR + id, dur)
                .putBoolean(KEY_DONE + id, done)
                .putLong(KEY_TIME + id, now)
                .putString(KEY_META + id, JSONObject().put("title", title).put("date", date).toString())
                .putLong(KEY_LAST, id)
        )
        _progressMap.value = _progressMap.value +
            (id to Progress(id, pos, dur, done, title, date, now, categoryIdOf(id)))
        _lastId.value = id
        pruneIfNeeded()
    }

    @Synchronized
    fun markDone(id: Long, title: String, date: String) {
        val dur = durations[id] ?: prefs.getLong(KEY_DUR + id, 0L)
        if (dur > 0) durations[id] = dur
        val now = System.currentTimeMillis()
        persist(
            prefs.edit()
                .putLong(KEY_POS + id, dur)
                .putLong(KEY_DUR + id, dur)
                .putBoolean(KEY_DONE + id, true)
                .putLong(KEY_TIME + id, now)
                .putString(KEY_META + id, JSONObject().put("title", title).put("date", date).toString())
                .putLong(KEY_LAST, id)
        )
        _progressMap.value = _progressMap.value +
            (id to Progress(id, dur, dur, true, title, date, now, categoryIdOf(id)))
        _lastId.value = id
        pruneIfNeeded()
    }

    /**
     * 历史裁剪：只留「在听」+ 最近 [MAX_DONE_ENTRIES] 条「听完」。
     *
     * 车机连开几年，每年一百多期，done_/time_/meta_ 这些 key 会越攒越多，
     * 每次启动 reload 和排序都越来越慢。听完的记录留最近几百条足够翻回看，
     * 「在听」（未听完）的一律保留，[ProgressStore.lastId] 指向的那期也绝不删。
     */
    @Synchronized
    private fun pruneIfNeeded() {
        val map = _progressMap.value
        // 快路径：总量还没到上限就不用扫
        if (map.size <= MAX_DONE_ENTRIES) return
        val victims = progressIdsToPrune(map.values, MAX_DONE_ENTRIES, _lastId.value)
        if (victims.isEmpty()) return
        val editor = prefs.edit()
        victims.forEach { id ->
            editor.remove(KEY_POS + id)
                .remove(KEY_DUR + id)
                .remove(KEY_DONE + id)
                .remove(KEY_META + id)
                .remove(KEY_TIME + id)
                .remove(KEY_CAT + id)
            durations.remove(id)
        }
        persist(editor)
        _progressMap.value = map.filterKeys { it !in victims }
    }

    /** 交给单线程队列落盘：既保证顺序，也保证真正写进闪存 */
    private fun persist(editor: SharedPreferences.Editor) {
        writes.execute { editor.commit() }
    }

    fun get(id: Long): Progress? = _progressMap.value[id]

    private fun categoryIdOf(id: Long): Int = _progressMap.value[id]?.categoryId ?: 0

    /**
     * 记下「这一期是从哪个分类的列表里播的」。
     *
     * 续播/看历史时靠它把列表切回正确分类。传 0（不知道，例如从搜索进来）直接忽略 ——
     * 不要用「不知道」覆盖掉之前已经记对的值。
     */
    @Synchronized
    fun recordCategory(id: Long, categoryId: Int) {
        if (categoryId == 0) return
        if (categoryIdOf(id) == categoryId) return
        persist(prefs.edit().putInt(KEY_CAT + id, categoryId))
        _progressMap.value = _progressMap.value.mapValues { (key, value) ->
            if (key == id) value.copy(categoryId = categoryId) else value
        }
    }

    var speed: Float
        get() = prefs.getFloat(KEY_SPEED, 1.0f)
        set(value) = persist(prefs.edit().putFloat(KEY_SPEED, value))

    /** 软件音量增强档位，100 表示不增强 */
    var boostPercent: Int
        get() = prefs.getInt(KEY_BOOST, 100)
        set(value) = persist(prefs.edit().putInt(KEY_BOOST, value))

    /** 上次浏览的列表位置，下次启动时据此把列表定位回原处 */
    fun listPosition(): ListPosition = ListPosition(
        categoryId = prefs.getInt(KEY_LIST_CATEGORY, 0),
        year = prefs.getInt(KEY_LIST_YEAR, 0),
        month = prefs.getInt(KEY_LIST_MONTH, 0)
    )

    fun setListPosition(categoryId: Int, year: Int, month: Int) {
        persist(
            prefs.edit()
                .putInt(KEY_LIST_CATEGORY, categoryId)
                .putInt(KEY_LIST_YEAR, year)
                .putInt(KEY_LIST_MONTH, month)
        )
    }

    private companion object {
        const val KEY_POS = "pos_"
        const val KEY_DUR = "dur_"
        const val KEY_DONE = "done_"
        const val KEY_META = "meta_"
        const val KEY_TIME = "time_"
        const val KEY_CAT = "cat_"
        const val KEY_LAST = "last_id"
        const val KEY_SPEED = "speed"
        const val KEY_BOOST = "boost"
        const val KEY_IMMERSIVE = "immersive"
        const val KEY_AUTO_RESUME = "auto_resume"

        /** 没设置过时的默认值：启动就接着上次那期播 */
        const val AUTO_RESUME_DEFAULT = true
        const val KEY_CHECK_NEW_ON_LAUNCH = "check_new_on_launch"
        const val KEY_AUTO_DOWNLOAD = "auto_download"
        const val KEY_AUTO_DOWNLOAD_CATEGORY = "auto_download_category"
        const val KEY_SEPARATE_WOW = "separate_wow"
        const val KEY_SKIP_BLANK = "skip_blank"
        const val KEY_SKIP_BLANK_MINUTES = "skip_blank_minutes"
        const val KEY_VOCAL_BOOST = "vocal_boost"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_LIST_CATEGORY = "list_category"
        const val KEY_LIST_YEAR = "list_year"
        const val KEY_LIST_MONTH = "list_month"
        const val DONE_EPSILON = 30_000L

        /**
         * 历史里最多保留多少条「听完」的记录。超出的按 updatedAt 从旧到新裁掉。
         * 「在听」不受此上限约束。
         */
        const val MAX_DONE_ENTRIES = 300
    }
}

/**
 * 计算需要从进度表里裁掉的 id。
 *
 * 规则：保留全部「在听」、最近 [maxDone] 条「听完」，以及 [keepId]（当前正在收听的那一期，
 * 绝不裁掉，否则「继续收听」会指向一个不存在的进度）。纯函数，便于 JVM 单测。
 */
internal fun progressIdsToPrune(
    progresses: Collection<Progress>,
    maxDone: Int,
    keepId: Long?
): Set<Long> {
    val done = progresses.filter { it.done }
    if (done.size <= maxDone) return emptySet()
    val keep = done.sortedByDescending { it.updatedAt }.take(maxDone).mapTo(HashSet()) { it.id }
    if (keepId != null) keep.add(keepId)
    return done.filter { it.id !in keep }.mapTo(HashSet()) { it.id }
}

/**
 * 启动自动续播该不该发生。
 *
 * 「还能不能接着听」只有 [canResume] 一处定义，列表顶部那颗「继续播放」和这里
 * 引的是同一条 —— 界面不提供的事，自动也不做。
 * 听完的一期不续：服务对「听完」是从 **0** 重新播（见
 * PlaybackService.startAtSavedPosition），于是每次点火都会把上一期从头再放一遍，
 * 听着就是「它自己乱放」。
 *
 * 纯函数，便于 JVM 单测。
 */
internal fun shouldAutoResume(enabled: Boolean, progress: Progress?): Boolean =
    enabled && progress?.canResume == true
