package app.muse.audio

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** battery: проценты или null, если колонка их не сообщает. */
data class Speaker(val name: String, val battery: Int?) {
    val isJbl get() = name.contains("jbl", ignoreCase = true)
}

/** Следит, какая Bluetooth-колонка подключена. Работает с любой моделью: смотрим только на имя. */
class SpeakerWatcher(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val state = MutableStateFlow<Speaker?>(null)
    val speaker: StateFlow<Speaker?> = state

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = refresh()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = refresh()
    }
    private val battery = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = refresh()
    }

    fun start() {
        audio.registerAudioDeviceCallback(devices, null)
        ContextCompat.registerReceiver(context, battery, IntentFilter(BATTERY_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        refresh()
    }

    fun stop() {
        audio.unregisterAudioDeviceCallback(devices)
        context.unregisterReceiver(battery)
    }

    fun refresh() {
        val name = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type in BLUETOOTH }?.productName?.toString()
        state.value = name?.let { Speaker(it, batteryOf(it)) }
    }

    /** Открытого способа узнать заряд нет, поэтому через скрытый метод; не сработал, просто не показываем. */
    @SuppressLint("MissingPermission")
    private fun batteryOf(name: String): Int? = runCatching {
        val device = context.getSystemService(BluetoothManager::class.java).adapter.bondedDevices
            .firstOrNull { it.name == name || it.alias() == name }
        (BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as Int).takeIf { it in 0..100 }
    }.getOrNull()

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.alias(): String? =
        if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { alias }.getOrNull() else null

    private companion object {
        const val BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        // Константы BLE из Android 12: на старых версиях таких устройств просто не бывает
        val BLUETOOTH = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE_HEADSET */, 27 /* BLE_SPEAKER */)
    }
}
