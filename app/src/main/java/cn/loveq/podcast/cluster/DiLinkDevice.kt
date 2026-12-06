package cn.loveq.podcast.cluster

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build

/**
 * 「这台设备是不是比亚迪 DiLink 车机」—— 决定设置页里**要不要显示**仪表盘同步那个开关。
 *
 * 手机上显示它只会误导：打开会去连 `127.0.0.1:5555`，然后报「连不上车机 ADB」。
 *
 * 主信号来自 DiPlay 的实车做法（`CarHotspotSetup.isBydHeadUnit`）：
 * 系统应用 `com.byd.carsettings` 存在且带 `FLAG_SYSTEM` 位。
 * 再叠两个兜底信号，免得某个固件恰好缺那个包、整个功能就从界面上消失。
 */
internal object DiLinkDevice {

    /** 比亚迪车机的系统设置应用（DiPlay 在真车上就是用这个判断的）。 */
    private const val BYD_SETTINGS_PACKAGE = "com.byd.carsettings"

    /** 比亚迪车机 SDK 里的类；能加载到就说明是比亚迪车机。 */
    private const val BYD_INSTRUMENT_CLASS = "android.hardware.bydauto.instrument.BYDAutoInstrumentDevice"

    data class Facts(
        val hasBydSettingsApp: Boolean,
        val hasBydSdk: Boolean,
        val manufacturer: String,
        val brand: String,
        val model: String
    )

    /** 纯判定，好单测：任何一个 BYD 信号成立就算车机。 */
    fun isDiLink(facts: Facts): Boolean {
        if (facts.hasBydSettingsApp || facts.hasBydSdk) return true
        val names = "${facts.manufacturer} ${facts.brand} ${facts.model}".lowercase()
        return names.contains("byd") || names.contains("dilink")
    }

    fun isDiLink(context: Context): Boolean = isDiLink(collect(context))

    private fun collect(context: Context): Facts {
        val app = context.applicationContext
        return Facts(
            hasBydSettingsApp = isSystemApp(app, BYD_SETTINGS_PACKAGE),
            hasBydSdk = runCatching { Class.forName(BYD_INSTRUMENT_CLASS) }.isSuccess,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            // 有些固件只有 device/product 里带线索，一起并进来
            model = listOf(Build.MODEL, Build.DEVICE, Build.PRODUCT)
                .filterNotNull().joinToString(" ")
        )
    }

    private fun isSystemApp(context: Context, packageName: String): Boolean = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
    }.getOrDefault(false)
}
