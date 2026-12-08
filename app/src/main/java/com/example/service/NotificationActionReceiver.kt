package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.LibiamaApplication
import com.example.data.model.AudioSituation
import com.example.data.model.ReceptionEpisodeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
  companion object {
    const val ACTION_MARK_ATTENDED = "com.example.action.NOTIF_MARK_ATTENDED"
    const val ACTION_REPLY_WAIT = "com.example.action.NOTIF_REPLY_WAIT"
    const val ACTION_REPLY_COMING = "com.example.action.NOTIF_REPLY_COMING"
    const val ACTION_ACCEPT_CALL = "com.example.action.NOTIF_ACCEPT_CALL"
    const val ACTION_REJECT_CALL = "com.example.action.NOTIF_REJECT_CALL"
  }

  override fun onReceive(context: Context, intent: Intent) {
    val app = context.applicationContext as? LibiamaApplication ?: return
    val coordinator = app.coordinator
    val episodeId = intent.getStringExtra(NotificationHelper.EXTRA_EPISODE_ID).orEmpty()
    val callId = intent.getStringExtra(NotificationHelper.EXTRA_CALL_ID).orEmpty()
    val notifDbId = intent.getLongExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1L)

    val pending = goAsync()
    CoroutineScope(Dispatchers.Main.immediate).launch {
      try {
        if (notifDbId > 0L) {
          coordinator.repository.markNotificationHandled(notifDbId)
        }
        when (intent.action) {
          ACTION_MARK_ATTENDED -> {
            if (episodeId.isNotBlank()) coordinator.receptionMachine.markEpisodeAttended(episodeId)
          }
          ACTION_REPLY_WAIT -> {
            if (episodeId.isNotBlank()) {
              coordinator.receptionMachine.respondWithSituation(
                episodeId,
                AudioSituation.ESPERA_RESPUESTA,
                ReceptionEpisodeState.WAITING_FOR_RESIDENT
              )
            }
          }
          ACTION_REPLY_COMING -> {
            if (episodeId.isNotBlank()) {
              coordinator.receptionMachine.respondWithSituation(
                episodeId,
                AudioSituation.FAMILIAR_NOTIFICADO,
                ReceptionEpisodeState.WAITING_FOR_RESIDENT
              )
            }
          }
          ACTION_ACCEPT_CALL -> {
            val port = coordinator.prefs.getOnce().udpAudioPort
            coordinator.callManager.acceptIncomingCall(coordinator.coordinatorScope, port)
            if (callId.isNotBlank()) NotificationHelper.cancelCallNotification(context, callId)
          }
          ACTION_REJECT_CALL -> {
            coordinator.callManager.rejectIncomingCall(coordinator.coordinatorScope)
            if (callId.isNotBlank()) NotificationHelper.cancelCallNotification(context, callId)
          }
        }
      } finally {
        pending.finish()
      }
    }
  }
}
