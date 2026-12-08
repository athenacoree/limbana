package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

data class TelephonyDispatchResult(
  val success: Boolean,
  val modeUsed: String,
  val message: String
)

class TelephonySmsController(private val context: Context) {
  fun hasSimReady(): Boolean {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return false
    return tm.simState == TelephonyManager.SIM_STATE_READY
  }

  fun hasSendSmsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

  fun hasCallPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

  fun sendSmsOrFallback(phoneNumber: String, body: String): TelephonyDispatchResult {
    val cleanNumber = phoneNumber.trim()
    if (cleanNumber.isBlank()) {
      return TelephonyDispatchResult(false, "VALIDACION", "Número telefónico vacío.")
    }
    if (hasSendSmsPermission()) {
      return try {
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          context.getSystemService(SmsManager::class.java)
        } else {
          @Suppress("DEPRECATION")
          SmsManager.getDefault()
        }
        val parts = smsManager.divideMessage(body)
        if (parts.size > 1) {
          smsManager.sendMultipartTextMessage(cleanNumber, null, parts, null, null)
        } else {
          smsManager.sendTextMessage(cleanNumber, null, body, null, null)
        }
        TelephonyDispatchResult(true, "SIM_DIRECTA", "SMS enviado por SIM a $cleanNumber")
      } catch (e: Exception) {
        openSmsComposerFallback(cleanNumber, body, e.localizedMessage)
      }
    }
    return openSmsComposerFallback(cleanNumber, body, null)
  }

  private fun openSmsComposerFallback(cleanNumber: String, body: String, errorNote: String?): TelephonyDispatchResult {
    return runCatching {
      val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleanNumber")).apply {
        putExtra("sms_body", body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      val prefix = if (errorNote != null) "SIM no disponible ($errorNote); " else "Sin permiso SEND_SMS; "
      TelephonyDispatchResult(true, "MARCADOR_SMS", "${prefix}abriendo app de mensajes para $cleanNumber")
    }.getOrElse {
      TelephonyDispatchResult(false, "SIN_APP_SMS", "No hay aplicación de SMS disponible en este dispositivo.")
    }
  }

  fun callPhoneOrDial(phoneNumber: String): TelephonyDispatchResult {
    val cleanNumber = phoneNumber.trim()
    if (cleanNumber.isBlank()) {
      return TelephonyDispatchResult(false, "VALIDACION", "Número telefónico vacío.")
    }
    val action = if (hasCallPermission()) Intent.ACTION_CALL else Intent.ACTION_DIAL
    return runCatching {
      val intent = Intent(action, Uri.parse("tel:${Uri.encode(cleanNumber)}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      val mode = if (action == Intent.ACTION_CALL) "LLAMADA_SIM" else "MARCADOR"
      val desc = if (action == Intent.ACTION_CALL) "Llamando por SIM a $cleanNumber" else "Abriendo marcador para $cleanNumber"
      TelephonyDispatchResult(true, mode, desc)
    }.getOrElse {
      TelephonyDispatchResult(false, "SIN_TELEFONIA", "Este equipo no admite llamadas telefónicas.")
    }
  }
}
