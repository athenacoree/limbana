package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.LibiamaApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsBroadcastReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
    val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
    if (messages.isNullOrEmpty()) return

    val grouped = mutableMapOf<String, StringBuilder>()
    for (sms in messages) {
      val sender = sms.displayOriginatingAddress ?: "Desconocido"
      val body = sms.messageBody ?: ""
      grouped.getOrPut(sender) { StringBuilder() }.append(body)
    }

    val pendingResult = goAsync()
    val app = context.applicationContext as? LibiamaApplication
    CoroutineScope(Dispatchers.IO).launch {
      try {
        grouped.forEach { (sender, sb) ->
          app?.coordinator?.processIncomingSms(sender, sb.toString(), isManualTest = false)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
