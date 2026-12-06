package cn.loveq.podcast

import android.app.Application
import cn.loveq.podcast.data.AutoDownloadCoordinator
import cn.loveq.podcast.cluster.DiLinkDevice
import cn.loveq.podcast.cluster.HeadUnitCard
import cn.loveq.podcast.data.ApkInstaller
import cn.loveq.podcast.data.CarNightMode
import cn.loveq.podcast.data.DownloadManager
import cn.loveq.podcast.data.EpisodeCacheStore
import cn.loveq.podcast.data.EpisodeIndexStore
import cn.loveq.podcast.data.FixtureReleaseSource
import cn.loveq.podcast.data.GithubReleases
import cn.loveq.podcast.data.LoveqRepository
import cn.loveq.podcast.data.LoveqSession
import cn.loveq.podcast.data.PrefsSourceMemory
import cn.loveq.podcast.data.ProgressStore
import cn.loveq.podcast.data.RateLimitGuard
import cn.loveq.podcast.data.ReleaseSource
import cn.loveq.podcast.data.UpdateCenter
import cn.loveq.podcast.playback.QueueStore
import cn.loveq.podcast.playback.VocalBoost
import cn.loveq.podcast.playback.VolumeBoost

class LoveqApp : Application() {

    lateinit var rateLimitGuard: RateLimitGuard
        private set
    lateinit var session: LoveqSession
        private set
    lateinit var repository: LoveqRepository
        private set
    lateinit var progressStore: ProgressStore
        private set
    lateinit var carNightMode: CarNightMode
        private set
    lateinit var indexStore: EpisodeIndexStore
        private set
    lateinit var episodeCache: EpisodeCacheStore
        private set
    lateinit var queueStore: QueueStore
        private set
    lateinit var downloads: DownloadManager
        private set
    lateinit var autoDownload: AutoDownloadCoordinator
        private set
    internal lateinit var updates: UpdateCenter
        private set

    /** 车机仪表盘「正在播放」：默认关闭，需用户在设置里开启并授权一次网络 ADB */
    val headUnitCard: HeadUnitCard by lazy { HeadUnitCard(this) }

    /** 是不是比亚迪 DiLink 车机：决定设置页里显不显示仪表盘那一节（手机上不显示） */
    val isDiLinkHeadUnit: Boolean by lazy { DiLinkDevice.isDiLink(this) }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // 限流守卫要先于 repository/indexStore 建好：三者共用同一份冷却状态，
        // 保证「被官网拒过」这件事在整个进程里只记一次、也只等一次
        rateLimitGuard = RateLimitGuard(this)
        session = LoveqSession(this)
        repository = LoveqRepository(rateLimitGuard, session)
        progressStore = ProgressStore(this)
        carNightMode = CarNightMode(this)
        indexStore = EpisodeIndexStore(this, rateLimitGuard)
        episodeCache = EpisodeCacheStore(this)
        queueStore = QueueStore(this)
        downloads = DownloadManager(this, repository, rateLimitGuard)
        autoDownload = AutoDownloadCoordinator(progressStore, indexStore, repository, downloads)

        // 夹具构建整个换掉 ReleaseSource，而不是给 GithubReleases 塞一个假基址：
        // 这样真实现里没有一行测试代码，release 里 R8 把这条分支连夹具类一起删掉
        // 「上次哪个源成功了」的两处（元数据 / 资产）共用同一份 prefs 访问
        val sourceMemory = PrefsSourceMemory(this)
        val releaseSource: ReleaseSource =
            if (BuildConfig.UPDATE_USE_FIXTURE) FixtureReleaseSource(this)
            else GithubReleases(sourceMemory)

        updates = UpdateCenter(
            context = this,
            source = releaseSource,
            installer = ApkInstaller(this),
            memory = sourceMemory
        )

        VolumeBoost.apply(progressStore.boostPercent)
        VocalBoost.apply(progressStore.vocalBoost.value)
    }
}
