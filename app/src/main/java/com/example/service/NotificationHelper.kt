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
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
  const val CHANNEL_HUB = "libiama_hub_channel"
  const val CHANNEL_ALERTS = "libiama_alerts_channel"
  const val HUB_NOTIFICATION_ID = 1001

  fun createChannels(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val hubChannel = NotificationChannel(
        CHANNEL_HUB,
        context.getString(R.string.hub_notification_channel_name),
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = context.getString(R.string.hub_notification_channel_desc)
      }
      val alertsChannel = NotificationChannel(
        CHANNEL_ALERTS,
        context.getString(R.string.alerts_notification_channel_name),
        NotificationManager.IMPORTANCE_HIGH
      ).apply {
        description = context.getString(R.string.alerts_notification_channel_desc)
      }
      nm.createNotificationChannel(hubChannel)
      nm.createNotificationChannel(alertsChannel)
    }
  }

  fun buildHubServiceNotification(context: Context, subtitle: String): Notification {
    createChannels(context)
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val pi = PendingIntent.getActivity(
      context,
      0,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    return NotificationCompat.Builder(context, CHANNEL_HUB)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("LIBIAMA — Centro Activo")
      .setContentText(subtitle)
      .setOngoing(true)
      .setContentIntent(pi)
      .build()
  }

  fun postAlert(context: Context, title: String, body: String) {
    createChannels(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        return
      }
    }
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val pi = PendingIntent.getActivity(
      context,
      1,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(pi)
      .build()
    NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % 10000).toInt() + 2000, notification)
  }
}
