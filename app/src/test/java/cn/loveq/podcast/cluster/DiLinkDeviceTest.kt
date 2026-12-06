package cn.loveq.podcast.cluster

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「这台设备是不是比亚迪 DiLink 车机」。
 *
 * 决定的是设置页里**要不要显示**仪表盘同步那个开关 —— 手机上显示它只会误导人：
 * 打开会去连 127.0.0.1:5555，然后报一句「连不上车机 ADB」。
 *
 * 主信号取自 DiPlay 的实车做法：**系统应用 `com.byd.carsettings`**
 * （`CarHotspotSetup.isBydHeadUnit`：`getApplicationInfo(...).flags and FLAG_SYSTEM != 0`）。
 * 再叠两个兜底信号，免得某些固件缺那个包就整个功能消失。
 */
class DiLinkDeviceTest {

    private fun facts(
        bydSettingsApp: Boolean = false,
        bydSdk: Boolean = false,
        manufacturer: String = "",
        brand: String = "",
        model: String = ""
    ) = DiLinkDevice.Facts(
        hasBydSettingsApp = bydSettingsApp,
        hasBydSdk = bydSdk,
        manufacturer = manufacturer,
        brand = brand,
        model = model
    )

    @Test
    fun `有比亚迪系统设置应用就是车机`() {
        assertTrue(DiLinkDevice.isDiLink(facts(bydSettingsApp = true)))
    }

    @Test
    fun `能加载到比亚迪车机 SDK 也算`() {
        assertTrue(DiLinkDevice.isDiLink(facts(bydSdk = true, manufacturer = "BYD")))
    }

    @Test
    fun `厂商字段写着 BYD 也算`() {
        assertTrue(DiLinkDevice.isDiLink(facts(manufacturer = "BYD")))
        assertTrue(DiLinkDevice.isDiLink(facts(brand = "byd")))
        assertTrue(DiLinkDevice.isDiLink(facts(manufacturer = "BYD Auto")))
    }

    @Test
    fun `型号里带 DiLink 也算`() {
        assertTrue(DiLinkDevice.isDiLink(facts(model = "DiLink 4.0")))
        assertTrue(DiLinkDevice.isDiLink(facts(model = "dilink")))
    }

    @Test
    fun `手机不显示`() {
        assertFalse(
            DiLinkDevice.isDiLink(
                facts(manufacturer = "Xiaomi", brand = "Xiaomi", model = "23127PN0CC")
            )
        )
    }

    @Test
    fun `平板不显示`() {
        assertFalse(
            DiLinkDevice.isDiLink(
                facts(manufacturer = "Lenovo", brand = "Lenovo", model = "TB710FU")
            )
        )
    }

    @Test
    fun `什么都读不到时不显示（宁可不显示，也不要给手机用户一个必然失败的开关）`() {
        assertFalse(DiLinkDevice.isDiLink(facts()))
    }

    @Test
    fun `大小写与空白不影响判定`() {
        assertTrue(DiLinkDevice.isDiLink(facts(manufacturer = "  byd  ")))
        assertTrue(DiLinkDevice.isDiLink(facts(model = " DILINK 5.0 ")))
    }
}
