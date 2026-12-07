/*
 * Copyright (C) 2026 Sanjay Bhatnagar
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should obtain a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package naarad.client.tabhost

import android.app.Application
import android.net.wifi.WifiManager
import android.net.wifi.WifiManager.WifiLock
import android.os.PowerManager
import android.os.PowerManager.WakeLock
import android.util.DisplayMetrics
import android.view.WindowManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import naarad.client.tabhost.data.NaaradSocketRepository
import naarad.client.tabhost.data.SettingsRepository
import naarad.client.tabhost.ui.SettingsViewModel

class NaaradApp : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var socketRepository: NaaradSocketRepository
        private set

    lateinit var viewModelFactory: ViewModelProvider.Factory
        private set

    var onSwipeStateChanged: ((Boolean) -> Unit)? = null

    var swipeState: Boolean = true
        set(value) {
            field = value
            onSwipeStateChanged?.invoke(value)
        }
    @JvmField
    var densityDpi: Float = 0f
    @JvmField
    var myWakeLock: WakeLock? = null
    @JvmField
    var myWifiLock: WifiLock? = null
    var myWifiManager: WifiManager? = null
    @JvmField
    var metrics: DisplayMetrics? = null

    fun setWifiState(turnON: Boolean) {
        myWifiManager = getSystemService(WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        myWifiManager?.isWifiEnabled = turnON
    }

    fun makeLocks() {
        val wakeLockPM = getSystemService(POWER_SERVICE) as? PowerManager
        val wifiMgr = (getSystemService(WIFI_SERVICE) as? WifiManager).also { myWifiManager = it }

        myWakeLock = wakeLockPM?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aNaarad3:MyWakelockTag")
        @Suppress("DEPRECATION")
        myWifiLock = wifiMgr?.createWifiLock(WifiManager.WIFI_MODE_FULL, "MyWifiLockTag")
        Log.d("NApp::makeLocks", "Making wakelock")
    }

    override fun onCreate() {
        super.onCreate()

        NaaradUtils.initPreferences(applicationContext)
        settingsRepository = SettingsRepository(applicationContext)
        socketRepository = NaaradSocketRepository(settingsRepository, applicationScope)

        viewModelFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(naarad.client.tabhost.ui.MainViewModel::class.java) -> {
                        naarad.client.tabhost.ui.MainViewModel(settingsRepository, socketRepository) as T
                    }
                    modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                        SettingsViewModel(settingsRepository) as T
                    }
                    modelClass.isAssignableFrom(ControlViewModel::class.java) -> {
                        ControlViewModel(settingsRepository, socketRepository) as T
                    }
                    modelClass.isAssignableFrom(naarad.client.tabhost.ui.PlotViewModel::class.java) -> {
                        naarad.client.tabhost.ui.PlotViewModel(settingsRepository, socketRepository) as T
                    }
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }

        val mgr = getSystemService(WINDOW_SERVICE) as? WindowManager
        val displayMetrics = DisplayMetrics()
        metrics = displayMetrics
        @Suppress("DEPRECATION")
        mgr?.defaultDisplay?.getMetrics(displayMetrics)

        densityDpi = resources.displayMetrics.density

        this.swipeState = true
        makeLocks()
    }

    fun dpToPixel(dp: Int): Int {
        return (dp * densityDpi).toInt()
    }
}
