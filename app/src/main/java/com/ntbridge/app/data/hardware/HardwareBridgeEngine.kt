package com.ntbridge.app.data.hardware

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.InputDevice
import android.view.WindowManager
import com.ntbridge.app.core.NativeBridge
import com.ntbridge.app.data.model.HardwareSnapshot
import org.json.JSONObject

/**
 * Hardware Bridge Engine — collects ONLY real hardware measurements from Android APIs
 * and the native C++20 HardwareProbe (JNI). Never fabricates device specs.
 */
class HardwareBridgeEngine(private val context: Context) {

    fun collectSnapshot(): HardwareSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val statFs = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
        val freeStorage = statFs?.availableBytes ?: Environment.getDataDirectory().usableSpace
        val totalStorage = statFs?.totalBytes ?: Environment.getDataDirectory().totalSpace

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val dm = context.resources.displayMetrics
        @Suppress("DEPRECATION")
        val refreshRate = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                wm?.defaultDisplay?.refreshRate ?: 60f
            } else {
                wm?.defaultDisplay?.refreshRate ?: 60f
            }
        }.getOrDefault(60f)

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.map { "${audioTypeName(it.type)}${if (it.productName.isNotBlank()) " (${it.productName})" else ""}" }
            ?.distinct()
            .orEmpty()

        val cameraCount = runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            cm?.cameraIdList?.size ?: 0
        }.getOrDefault(0)

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensors = sensorManager?.getSensorList(Sensor.TYPE_ALL)
            ?.map { it.name }
            ?.distinct()
            ?.take(24)
            .orEmpty()

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wifiConnected = cm?.getNetworkCapabilities(cm.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val stylus = InputDevice.getDeviceIds().any { id ->
            val dev = InputDevice.getDevice(id)
            dev != null && (dev.sources and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS
        }

        val nativeJson = NativeBridge.probeHardwareJson()?.let { runCatching { JSONObject(it) }.getOrNull() }
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE
        val isPad6 = Build.MODEL.contains("23043RP34", ignoreCase = true) ||
            Build.DEVICE.equals("pipa", ignoreCase = true) ||
            Build.MODEL.contains("Xiaomi Pad 6", ignoreCase = true)

        val pm = context.packageManager
        return HardwareSnapshot(
            deviceModel = Build.MODEL ?: "Unknown",
            manufacturer = Build.MANUFACTURER ?: "Unknown",
            socModel = socModel ?: Build.HARDWARE ?: "Unknown",
            isXiaomiPad6Profile = isPad6,
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            cpuArch = nativeJson?.optString("cpuArch")?.ifBlank { null }
                ?: (Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"),
            cpuHardwareName = nativeJson?.optString("cpuHardware").orEmpty().ifBlank { Build.HARDWARE },
            cpuCores = nativeJson?.optInt("cpuCores", 0)?.takeIf { it > 0 }
                ?: Runtime.getRuntime().availableProcessors(),
            isArm64 = nativeJson?.optBoolean("isArm64", Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"))
                ?: Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"),
            hasNeon = nativeJson?.optBoolean("hasNeon", false) ?: false,
            hasFp16 = nativeJson?.optBoolean("hasFp16", false) ?: false,
            hasAes = nativeJson?.optBoolean("hasAes", false) ?: false,
            hasLse = nativeJson?.optBoolean("hasLse", false) ?: false,
            gpuName = nativeJson?.optString("vkGpuName").orEmpty().ifBlank { "Tiada peranti Vulkan dilaporkan" },
            vulkanLoaderAvailable = nativeJson?.optBoolean("vkLoader", false) ?: false,
            vulkanInstanceCreated = nativeJson?.optBoolean("vkInstance", false) ?: false,
            vulkanVersion = nativeJson?.optString("vkVersion").orEmpty().ifBlank { "Unavailable" },
            vulkanExtensionsCount = nativeJson?.optInt("vkExtensions", 0) ?: 0,
            vulkanStatus = nativeJson?.optString("vkStatus").orEmpty().ifBlank { "Native probe not loaded" },
            graphicsNotes = nativeJson?.optString("gfxNotes").orEmpty(),
            totalRamBytes = memInfo.totalMem.takeIf { it > 0 } ?: (nativeJson?.optLong("totalRamBytes", 0L) ?: 0L),
            availableRamBytes = memInfo.availMem.takeIf { it > 0 } ?: (nativeJson?.optLong("availableRamBytes", 0L) ?: 0L),
            freeStorageBytes = freeStorage,
            totalStorageBytes = totalStorage,
            displayResolution = "${dm.widthPixels} × ${dm.heightPixels}",
            displayRefreshRateHz = refreshRate,
            displayDensityDpi = dm.densityDpi,
            audioOutputDevices = outputs,
            hasAudioInputPermission = pm.checkPermission(Manifest.permission.RECORD_AUDIO, context.packageName) == PackageManager.PERMISSION_GRANTED,
            cameraCount = cameraCount,
            hasCameraPermission = pm.checkPermission(Manifest.permission.CAMERA, context.packageName) == PackageManager.PERMISSION_GRANTED,
            sensorNames = sensors,
            wifiConnected = wifiConnected,
            bluetoothSupported = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH),
            usbHostSupported = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST),
            stylusSupported = stylus,
            kvmPresent = nativeJson?.optBoolean("kvmPresent", false) ?: false,
            kvmAccessibleWithoutRoot = nativeJson?.optBoolean("kvmAccessible", false) ?: false,
            kvmStatus = nativeJson?.optString("kvmStatus").orEmpty().ifBlank { "Tidak dapat diakses tanpa root" },
        )
    }

    private fun audioTypeName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Audio"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio"
        else -> "Audio Out"
    }
}
