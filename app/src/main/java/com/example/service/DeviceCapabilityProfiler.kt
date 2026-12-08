package com.example.service

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.speech.SpeechRecognizer
import android.telephony.TelephonyManager

data class DeviceCapabilities(
  val manufacturer: String,
  val model: String,
  val androidVersion: String,
  val sdkInt: Int,
  val totalRamMb: Int,
  val isLowRamProfile: Boolean,
  val hasMicrophone: Boolean,
  val hasTelephony: Boolean,
  val isSimReady: Boolean,
  val hasBluetooth: Boolean,
  val hasOfflineSpeechApi: Boolean,
  val supportsHardwareBlur: Boolean,
  val compatibilitySummary: String
)

object DeviceCapabilityProfiler {
  fun inspect(context: Context): DeviceCapabilities {
    val pm = context.packageManager
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(512)
    val isLowRam = totalRamMb <= 2300 || (am?.isLowRamDevice == true)

    val hasMic = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    val hasTel = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val simReady = tm?.simState == TelephonyManager.SIM_STATE_READY
    val hasBt = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
    val hasSpeech = SpeechRecognizer.isRecognitionAvailable(context)
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isLowRam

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
      isLowRamProfile = isLowRam,
      hasMicrophone = hasMic,
      hasTelephony = hasTel,
      isSimReady = simReady,
      hasBluetooth = hasBt,
      hasOfflineSpeechApi = hasSpeech,
      supportsHardwareBlur = supportsBlur,
      compatibilitySummary = profileTag
    )
  }
}
