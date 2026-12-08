package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.LibiamaApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

    val pending = goAsync()
    val app = context.applicationContext as? LibiamaApplication
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val settings = app?.coordinator?.prefs?.getOnce()
        if (settings?.autoStartOnBoot == true) {
          LibiamaHubService.start(context)
          app.coordinator.repository.logEvent(
            com.example.data.model.EventCategory.SISTEMA,
            com.example.data.model.EventSeverity.INFO,
            "Reinicio completado",
            "Centro LIBIAMA restaurado automáticamente tras reinicio del equipo."
          )
        }
      } catch (_: Exception) {
      } finally {
        pending.finish()
      }
    }
  }
}
