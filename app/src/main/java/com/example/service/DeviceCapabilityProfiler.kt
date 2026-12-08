package com.example.service

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.speech.SpeechRecognizer
import android.telephony.TelephonyManager
import androidx.core.app.NotificationManagerCompat
import java.io.File

data class DeviceCapabilities(
  val manufacturer: String,
  val model: String,
  val androidVersion: String,
  val sdkInt: Int,
  val totalRamMb: Int,
  val availableRamMb: Int,
  val isLowRamProfile: Boolean,
  val hasMicrophone: Boolean,
  val hasTelephony: Boolean,
  val isSimReady: Boolean,
  val hasBluetooth: Boolean,
  val hasSystemSpeechService: Boolean,
  val hasAndroid12OnDeviceSpeech: Boolean,
  val hasEmbeddedVoskModel: Boolean,
  val supportsHardwareBlur: Boolean,
  val canUseFullScreenCalls: Boolean,
  val areNotificationsEnabled: Boolean,
  val batteryPercent: Int,
  val isCharging: Boolean,
  val compatibilitySummary: String
)

object DeviceCapabilityProfiler {
  const val VOSK_MIN_FREE_RAM_MB = 380L
  const val VOSK_MODEL_DIR_NAME = "vosk-model-es"

  fun getVoskModelDir(context: Context): File = File(context.filesDir, VOSK_MODEL_DIR_NAME)

  fun isVoskModelValidOnDisk(context: Context): Boolean {
    val dir = getVoskModelDir(context)
    if (!dir.exists() || !dir.isDirectory) return false
    val hasConf = File(dir, "conf").isDirectory
    val hasAm = File(dir, "am").isDirectory
    val hasGraph = File(dir, "graph").isDirectory
    return hasConf && hasAm && hasGraph
  }

  fun readAvailableRamMb(context: Context): Pair<Int, Boolean> {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val availMb = (memInfo.availMem / (1024L * 1024L)).toInt()
    val lowFlag = memInfo.lowMemory
    return availMb to lowFlag
  }

  fun canLoadVoskSafely(context: Context): Pair<Boolean, String> {
    if (!isVoskModelValidOnDisk(context)) {
      return false to "Modelo español Vosk aún no instalado en almacenamiento local"
    }
    val (availMb, lowMemFlag) = readAvailableRamMb(context)
    if (lowMemFlag || availMb < VOSK_MIN_FREE_RAM_MB) {
      return false to "RAM libre insuficiente ($availMb MB < ${VOSK_MIN_FREE_RAM_MB} MB); activado modo ligero"
    }
    return true to "Modelo Vosk listo bajo demanda ($availMb MB libres)"
  }

  fun readBatteryState(context: Context): Pair<Int, Boolean> {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val cap = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    val statusIntent = runCatching {
      context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = if (cap in 0..100) cap else {
      val lvl = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
      val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
      if (lvl >= 0 && scale > 0) (lvl * 100) / scale else -1
    }
    val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    return level to charging
  }

  fun inspect(context: Context): DeviceCapabilities {
    val pm = context.packageManager
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(512)
    val availableRamMb = (memInfo.availMem / (1024L * 1024L)).toInt()
    val isLowRam = totalRamMb <= 2300 || (am?.isLowRamDevice == true)

    val hasMic = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    val hasTel = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val simReady = tm?.simState == TelephonyManager.SIM_STATE_READY
    val hasBt = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
    val hasSystemSpeech = SpeechRecognizer.isRecognitionAvailable(context)
    val hasOnDeviceSpeech = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
    } else false
    val hasVosk = isVoskModelValidOnDisk(context)

    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isLowRam
    val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.canUseFullScreenIntent() ?: true
    } else true

    val notifEnabled = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
    val (batteryPct, charging) = readBatteryState(context)

    val modelLower = "${Build.MANUFACTURER} ${Build.MODEL}".lowercase()
    val profileTag = when {
      modelLower.contains("j4") -> "Perfil optimizado Galaxy J4 (Centro principal)"
      modelLower.contains("redmi a2") -> "Perfil ligero Redmi A2 (Acompañante)"
      modelLower.contains("redmi 10a") -> "Perfil equilibrado Redmi 10A (Acompañante)"
      isLowRam -> "Perfil memoria optimizada (${totalRamMb} MB RAM)"
      else -> "Perfil estándar (${totalRamMb} MB RAM)"
    }

    return DeviceCapabilities(
      manufacturer = Build.MANUFACTURER,
      model = Build.MODEL,
      androidVersion = Build.VERSION.RELEASE ?: "?",
      sdkInt = Build.VERSION.SDK_INT,
      totalRamMb = totalRamMb,
      availableRamMb = availableRamMb,
      isLowRamProfile = isLowRam,
      hasMicrophone = hasMic,
      hasTelephony = hasTel,
      isSimReady = simReady,
      hasBluetooth = hasBt,
      hasSystemSpeechService = hasSystemSpeech,
      hasAndroid12OnDeviceSpeech = hasOnDeviceSpeech,
      hasEmbeddedVoskModel = hasVosk,
      supportsHardwareBlur = supportsBlur,
      canUseFullScreenCalls = canFullScreen,
      areNotificationsEnabled = notifEnabled,
      batteryPercent = batteryPct,
      isCharging = charging,
      compatibilitySummary = profileTag
    )
  }
}
