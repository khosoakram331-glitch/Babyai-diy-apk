package com.example.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.tts.TextToSpeech

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

enum class SettingsShortcut(val label: String, val action: String) {
    WIFI("Wi-Fi", Settings.ACTION_WIFI_SETTINGS),
    BLUETOOTH("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS),
    SOUND("Sound", Settings.ACTION_SOUND_SETTINGS),
    DISPLAY("Display", Settings.ACTION_DISPLAY_SETTINGS),
    BATTERY("Battery", Settings.ACTION_BATTERY_SAVER_SETTINGS),
    APPS("Apps", Settings.ACTION_APPLICATION_SETTINGS),
    TTS("Voice & TTS", "com.android.settings.TTS_SETTINGS"),
    NOTIFICATIONS("Notification Access", Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
    GENERAL("Device Settings", Settings.ACTION_SETTINGS)
}

class DeviceActionsHelper(private val context: Context) {

    private var torchEnabled = false

    fun getLaunchableApps(): List<InstalledAppInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, 0)
        }
        return resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(context.packageManager).toString().trim()
                    .ifBlank { return@mapNotNull null }
                InstalledAppInfo(label = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun launchApp(packageName: String): Result<String> {
        return runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: throw IllegalStateException("App cannot be launched on this device.")
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            packageName
        }
    }

    fun findAppByQuery(query: String): InstalledAppInfo? {
        val clean = query.trim().lowercase()
        if (clean.isBlank()) return null
        val apps = getLaunchableApps()
        return apps.firstOrNull { it.label.lowercase() == clean }
            ?: apps.firstOrNull { it.label.lowercase().contains(clean) }
            ?: apps.firstOrNull { clean.contains(it.label.lowercase()) && it.label.length >= 3 }
    }

    fun openSettings(shortcut: SettingsShortcut): Result<String> {
        return runCatching {
            val intent = Intent(shortcut.action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            shortcut.label
        }.recoverCatching {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            "Device Settings"
        }
    }

    fun openTtsInstallData(): Result<Unit> {
        return runCatching {
            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openWebSearch(query: String): Result<Unit> {
        val clean = query.trim().ifBlank { return Result.failure(IllegalArgumentException("Empty search query")) }
        return runCatching {
            val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(android.app.SearchManager.QUERY, clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.recoverCatching {
            val uri = android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(clean))
            val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
        }
    }

    fun setAlarm(hour: Int, minute: Int, message: String): Result<Unit> {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "Baby AI Alarm" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun setTimer(seconds: Int, message: String): Result<Unit> {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "Baby AI Timer" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun adjustMediaVolume(direction: Int): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "Audio manager unavailable."
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI
        )
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val pct = (current * 100) / max
        return "Media volume is now $pct%."
    }

    fun toggleFlashlight(enable: Boolean? = null): Result<Boolean> {
        return runCatching {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: throw IllegalStateException("Camera service unavailable.")
            val torchCameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: throw IllegalStateException("No flashlight hardware found on this device.")
            val target = enable ?: !torchEnabled
            cameraManager.setTorchMode(torchCameraId, target)
            torchEnabled = target
            target
        }
    }
}
