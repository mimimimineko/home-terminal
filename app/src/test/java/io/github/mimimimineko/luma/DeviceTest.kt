package io.github.mimimimineko.luma

import android.content.Intent
import android.net.NetworkCapabilities
import android.os.BatteryManager
import io.github.mimimimineko.luma.device.Battery
import io.github.mimimimineko.luma.device.DeviceWatch
import io.github.mimimimineko.luma.device.NetworkKind
import io.github.mimimimineko.luma.device.NetworkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class DeviceTest {
    @Test
    fun aDeviceWithoutABatteryShowsNone() {
        val intent = Intent().putExtra(BatteryManager.EXTRA_LEVEL, 0).putExtra(BatteryManager.EXTRA_SCALE, 100)
        assertNull(DeviceWatch.batteryOf(intent.putExtra(BatteryManager.EXTRA_PRESENT, false)))
        assertNull(DeviceWatch.batteryOf(Intent()))
    }

    @Test
    fun theBatteryIsLowOnlyWhileUnplugged() {
        assertTrue(Battery(20, plugged = false).low)
        assertFalse(Battery(20, plugged = true).low)
        assertFalse(Battery(21, plugged = false).low)
    }

    @Test
    fun wifiWithoutTheInternetIsTrouble() {
        val c = ShadowNetworkCapabilities.newInstance()
        shadowOf(c).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        // VPN を通していても、下の通信の種類を出す。
        shadowOf(c).addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        assertEquals(NetworkState(NetworkKind.WIFI, online = false), DeviceWatch.networkOf(c))
        assertTrue(DeviceWatch.networkOf(c).trouble)
        shadowOf(c).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        assertFalse(DeviceWatch.networkOf(c).trouble)
    }

    @Test
    fun theSignalHasFiveLevels() = assertEquals(listOf(0, 1, 2, 3, 4), listOf(-95, -80, -70, -60, -40).map(NetworkState::levelOf))
}
