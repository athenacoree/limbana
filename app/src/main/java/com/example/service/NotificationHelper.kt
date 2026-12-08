package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.InternalNotificationEntity
import com.example.data.model.DeliveryState
import com.example.data.model.NotificationOrigin
import com.example.data.model.NotificationPriority
import com.example.data.repository.LibiamaRepository
import java.util.UUID

data class NotificationChannelHealth(
  val channelId: String,
  val label: String,
  val enabledInSystem: Boolean
)

object NotificationHelper {
  const val CHANNEL_HUB = "libiama_canal_centro"
  const val CHANNEL_CALLS = "libiama_canal_llamadas"
  const val CHANNEL_VISITS = "libiama_canal_visitas"
  const val CHANNEL_MAILBOX = "libiama_canal_buzon"
  const val CHANNEL_REMINDERS = "libiama_canal_recordatorios"
  const val CHANNEL_SYSTEM = "libiama_canal_sistema"

  const val HUB_NOTIFICATION_ID = 1001
  const val CALL_NOTIFICATION_BASE_ID = 3000

  const val EXTRA_TARGET_ROUTE = "libiama_target_route"
  const val EXTRA_EPISODE_ID = "libiama_episode_id"
  const val EXTRA_CALL_ID = "libiama_call_id"
  const val EXTRA_NOTIFICATION_ID = "libiama_notification_id"

  fun createChannels(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channels = listOf(
        NotificationChannel(
          CHANNEL_HUB,
          "Canal Centro (Servicio activo)",
          NotificationManager.IMPORTANCE_LOW
        ).apply {
          description = "Mantiene activo el centro LIBIAMA para recepción continua y red local."
        },
        NotificationChannel(
          CHANNEL_CALLS,
          "Canal Llamadas Internas",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "Llamadas internas urgentes entre puerta y dispositivos familiares."
          enableVibration(true)
          lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        },
        NotificationChannel(
          CHANNEL_VISITS,
          "Canal Visitas y Entregas",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "Avisos en tiempo real cuando llega una visita o entrega."
          enableVibration(true)
        },
        NotificationChannel(
          CHANNEL_MAILBOX,
          "Canal Buzón y Mensajes",
          NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
          description = "Recados escritos o grabados con autorización."
        },
        NotificationChannel(
          CHANNEL_REMINDERS,
          "Canal Recordatorios",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "Recordatorios programados en el hogar."
        },
        NotificationChannel(
          CHANNEL_SYSTEM,
          "Canal Sistema, Red y Diagnóstico",
          NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
          description = "Alertas de conexión, memoria, SMS y batería."
        }
      )
      nm.createNotificationChannels(channels)
    }
  }

  fun channelForOrigin(origin: NotificationOrigin): String = when (origin) {
    NotificationOrigin.LLAMADA -> CHANNEL_CALLS
    NotificationOrigin.RECEPCION -> CHANNEL_VISITS
    NotificationOrigin.AUTOMATIZACION -> CHANNEL_REMINDERS
    NotificationOrigin.SMS, NotificationOrigin.WIFI, NotificationOrigin.BLUETOOTH, NotificationOrigin.SISTEMA -> CHANNEL_SYSTEM
  }

  fun inspectChannelsHealth(context: Context): List<NotificationChannelHealth> {
    createChannels(context)
    val nmCompat = NotificationManagerCompat.from(context)
    val globalEnabled = nmCompat.areNotificationsEnabled()
    val defs = listOf(
      CHANNEL_HUB to "Canal Centro",
      CHANNEL_CALLS to "Llamadas Internas",
      CHANNEL_VISITS to "Visitas y Entregas",
      CHANNEL_MAILBOX to "Buzón de Visitas",
      CHANNEL_REMINDERS to "Recordatorios",
      CHANNEL_SYSTEM to "Sistema y Red"
    )
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return defs.map { (id, label) -> NotificationChannelHealth(id, label, globalEnabled) }
    }
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return defs.map { (id, label) ->
      val ch = nm.getNotificationChannel(id)
      val ok = globalEnabled && (ch == null || ch.importance != NotificationManager.IMPORTANCE_NONE)
      NotificationChannelHealth(id, label, ok)
    }
  }

  fun canPostSystemNotification(context: Context, channelId: String): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
      if (!granted) return false
    }
    val nmCompat = NotificationManagerCompat.from(context)
    if (!nmCompat.areNotificationsEnabled()) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val ch = nm.getNotificationChannel(channelId)
      if (ch != null && ch.importance == NotificationManager.IMPORTANCE_NONE) return false
    }
    return true
  }

  fun buildHubServiceNotification(context: Context, subtitle: String): Notification {
    createChannels(context)
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pi = PendingIntent.getActivity(
      context,
      100,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    return NotificationCompat.Builder(context, CHANNEL_HUB)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("LIBIAMA — Centro Activo")
      .setContentText(subtitle)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(pi)
      .build()
  }

  /**
   * Unified notification dispatcher:
   * 1. ALWAYS inserts into persistent Room InternalNotificationEntity tray (survives denied permission, muted channels & reboot).
   * 2. Posts Android notification with stable ID, deep link, lockscreen privacy redaction, and quick actions if permitted.
   */
  suspend fun dispatchUnified(
    context: Context,
    repository: LibiamaRepository,
    origin: NotificationOrigin,
    priority: NotificationPriority,
    title: String,
    body: String,
    sensitiveBody: String = body,
    targetResidentId: Long? = null,
    targetDeviceName: String = "",
    episodeId: String = "",
    callId: String = "",
    targetRoute: String = "actividad",
    channelOverride: String? = null,
    hideDetailsOnLockscreen: Boolean = true
  ): InternalNotificationEntity {
    createChannels(context)
    val channelId = channelOverride ?: channelForOrigin(origin)
    val uuid = UUID.randomUUID().toString().take(16)
    val canPost = canPostSystemNotification(context, channelId)

    val entity = InternalNotificationEntity(
      eventUuid = uuid,
      origin = origin,
      priority = priority,
      title = title,
      body = body,
      sensitiveBody = sensitiveBody,
      targetResidentId = targetResidentId,
      targetDeviceName = targetDeviceName,
      episodeId = episodeId,
      callId = callId,
      deliveryState = if (canPost) DeliveryState.MOSTRADO_ANDROID else DeliveryState.CREADO,
      androidBlockedOrMuted = !canPost
    )
    val insertedId = repository.insertInternalNotification(entity)
    val saved = entity.copy(id = insertedId)

    if (canPost) {
      val stableId = stableNotificationId(episodeId, callId, uuid)
      val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_TARGET_ROUTE, targetRoute)
        putExtra(EXTRA_EPISODE_ID, episodeId)
        putExtra(EXTRA_CALL_ID, callId)
        putExtra(EXTRA_NOTIFICATION_ID, insertedId)
      }
      val openPi = PendingIntent.getActivity(
        context,
        stableId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

      val publicFallback = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("LIBIAMA — Aviso del hogar")
        .setContentText("Desbloquea el dispositivo para ver los detalles.")
        .build()

      val androidPriority = when (priority) {
        NotificationPriority.URGENTE -> NotificationCompat.PRIORITY_MAX
        NotificationPriority.ALTA -> NotificationCompat.PRIORITY_HIGH
        NotificationPriority.NORMAL -> NotificationCompat.PRIORITY_DEFAULT
        NotificationPriority.BAJA -> NotificationCompat.PRIORITY_LOW
      }

      val builder = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(if (hideDetailsOnLockscreen) body else sensitiveBody)
        .setStyle(NotificationCompat.BigTextStyle().bigText(sensitiveBody))
        .setPriority(androidPriority)
        .setAutoCancel(true)
        .setOnlyAlertOnce(episodeId.isNotBlank())
        .setContentIntent(openPi)
        .setVisibility(if (hideDetailsOnLockscreen) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
        .setPublicVersion(publicFallback)

      if (episodeId.isNotBlank()) {
        val attendedPi = actionBroadcastPendingIntent(
          context,
          stableId + 1,
          NotificationActionReceiver.ACTION_MARK_ATTENDED,
          episodeId,
          callId,
          insertedId
        )
        val waitPi = actionBroadcastPendingIntent(
          context,
          stableId + 2,
          NotificationActionReceiver.ACTION_REPLY_WAIT,
          episodeId,
          callId,
          insertedId
        )
        builder.addAction(0, "Atendido", attendedPi)
        builder.addAction(0, "Espera", waitPi)
      }

      NotificationManagerCompat.from(context).notify(stableId, builder.build())
    }
    return saved
  }

  fun postIncomingCallNotification(
    context: Context,
    callId: String,
    visitorName: String,
    requestedResidentName: String,
    reason: String,
    episodeId: String,
    hideDetailsOnLockscreen: Boolean
  ) {
    createChannels(context)
    if (!canPostSystemNotification(context, CHANNEL_CALLS)) return

    val notifId = CALL_NOTIFICATION_BASE_ID + (callId.hashCode() and 0x0FFF)
    val callUiIntent = Intent(context, IncomingCallActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(EXTRA_CALL_ID, callId)
      putExtra(EXTRA_EPISODE_ID, episodeId)
    }
    val fullScreenPi = PendingIntent.getActivity(
      context,
      notifId,
      callUiIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val acceptPi = actionBroadcastPendingIntent(
      context,
      notifId + 1,
      NotificationActionReceiver.ACTION_ACCEPT_CALL,
      episodeId,
      callId,
      -1L
    )
    val rejectPi = actionBroadcastPendingIntent(
      context,
      notifId + 2,
      NotificationActionReceiver.ACTION_REJECT_CALL,
      episodeId,
      callId,
      -1L
    )

    val callerTitle = if (hideDetailsOnLockscreen) {
      "LIBIAMA — Llamada interna"
    } else {
      "$visitorName -> $requestedResidentName"
    }
    val callerPerson = Person.Builder()
      .setName(callerTitle)
      .setImportant(true)
      .build()

    val canUseFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.canUseFullScreenIntent()
    } else true

    val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(callerTitle)
      .setContentText(if (hideDetailsOnLockscreen) "Toca para responder llamada del centro" else reason)
      .setCategory(NotificationCompat.CATEGORY_CALL)
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setOngoing(true)
      .setAutoCancel(false)
      .setVisibility(if (hideDetailsOnLockscreen) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
      .setStyle(NotificationCompat.CallStyle.forIncomingCall(callerPerson, rejectPi, acceptPi))
      .setContentIntent(fullScreenPi)

    if (canUseFullScreen) {
      builder.setFullScreenIntent(fullScreenPi, true)
    }

    NotificationManagerCompat.from(context).notify(notifId, builder.build())
  }

  fun cancelCallNotification(context: Context, callId: String) {
    val notifId = CALL_NOTIFICATION_BASE_ID + (callId.hashCode() and 0x0FFF)
    NotificationManagerCompat.from(context).cancel(notifId)
  }

  fun postAlert(context: Context, title: String, body: String) {
    createChannels(context)
    if (!canPostSystemNotification(context, CHANNEL_SYSTEM)) return
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val pi = PendingIntent.getActivity(
      context,
      202,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(pi)
      .build()
    NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % 9000).toInt() + 5000, notification)
  }

  private fun actionBroadcastPendingIntent(
    context: Context,
    requestCode: Int,
    action: String,
    episodeId: String,
    callId: String,
    notificationDbId: Long
  ): PendingIntent {
    val intent = Intent(context, NotificationActionReceiver::class.java).apply {
      this.action = action
      putExtra(EXTRA_EPISODE_ID, episodeId)
      putExtra(EXTRA_CALL_ID, callId)
      putExtra(EXTRA_NOTIFICATION_ID, notificationDbId)
    }
    return PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun stableNotificationId(episodeId: String, callId: String, fallbackUuid: String): Int {
    val key = when {
      callId.isNotBlank() -> "call_$callId"
      episodeId.isNotBlank() -> "ep_$episodeId"
      else -> fallbackUuid
    }
    return 2000 + (key.hashCode() and 0x7FFF)
  }
}
