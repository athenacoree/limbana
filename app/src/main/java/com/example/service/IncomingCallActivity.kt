package com.example.service

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.LibiamaApplication
import com.example.data.model.AudioSituation
import com.example.data.model.InternalCallState
import com.example.data.model.ThemeMode
import com.example.ui.theme.LibiamaTheme

class IncomingCallActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    } else {
      @Suppress("DEPRECATION")
      window.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
          WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
          WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
      )
    }
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    enableEdgeToEdge()

    val app = applicationContext as LibiamaApplication
    val coordinator = app.coordinator

    setContent {
      LibiamaTheme(themeMode = ThemeMode.DARK) {
        val activeCall by coordinator.callManager.activeCall.collectAsState()
        val isMuted by coordinator.callManager.isMuted.collectAsState()
        val isSpeakerOn by coordinator.callManager.isSpeakerOn.collectAsState()
        val wave by coordinator.callManager.liveWaveLevel.collectAsState()
        val settings by coordinator.prefs.settingsFlow.collectAsState(initial = null)

        LaunchedEffect(activeCall) {
          val st = activeCall?.state
          if (activeCall == null ||
            st == InternalCallState.FINALIZADA ||
            st == InternalCallState.RECHAZADA ||
            st == InternalCallState.SIN_RESPUESTA
          ) {
            if (activeCall == null) finish()
          }
        }

        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color(0xFF0A1224), Color(0xFF10253E), Color(0xFF0A1426))
              )
            )
            .safeDrawingPadding()
            .padding(24.dp)
        ) {
          val call = activeCall
          if (call == null) {
            Column(
              modifier = Modifier.align(Alignment.Center),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Text("Llamada LIBIAMA finalizada", style = MaterialTheme.typography.titleLarge, color = Color.White)
              Spacer(Modifier.height(12.dp))
              Button(onClick = { finish() }) { Text("Cerrar") }
            }
          } else {
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.SpaceBetween,
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                  color = Color.White.copy(alpha = 0.12f),
                  shape = RoundedCornerShape(50.dp)
                ) {
                  Text(
                    text = "LIBIAMA • ${call.state.label}",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = Color(0xFF6CF2D5),
                    style = MaterialTheme.typography.labelLarge
                  )
                }
                Spacer(Modifier.height(28.dp))
                Box(
                  modifier = Modifier
                    .size((88 + (wave * 24)).dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1FD6B3).copy(alpha = 0.20f)),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "Audio de llamada interna",
                    tint = Color(0xFF6CF2D5),
                    modifier = Modifier.size(44.dp)
                  )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                  text = call.visitorName,
                  style = MaterialTheme.typography.headlineMedium,
                  fontWeight = FontWeight.Bold,
                  color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                  text = "Para ${call.requestedResidentName} • ${call.remoteDeviceName}",
                  style = MaterialTheme.typography.bodyLarge,
                  color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                  text = call.reason,
                  style = MaterialTheme.typography.bodyMedium,
                  color = Color(0xFFAEC7E6)
                )
                if (call.state == InternalCallState.CONECTADA) {
                  Spacer(Modifier.height(10.dp))
                  val min = call.elapsedSeconds / 60
                  val sec = call.elapsedSeconds % 60
                  Text(
                    text = "%02d:%02d • UDP AES-GCM activo".format(min, sec),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF6CF2D5)
                  )
                }
              }

              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  FilledTonalButton(
                    onClick = { coordinator.callManager.toggleMute() },
                    modifier = Modifier.weight(1f).testTag("incoming_call_mute_btn")
                  ) {
                    Icon(if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isMuted) "Silenciado" else "Micrófono")
                  }
                  FilledTonalButton(
                    onClick = { coordinator.callManager.toggleSpeaker() },
                    modifier = Modifier.weight(1f).testTag("incoming_call_speaker_btn")
                  ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSpeakerOn) "Altavoz" else "Auricular")
                  }
                }

                if (call.episodeId.isNotBlank()) {
                  FilledTonalButton(
                    onClick = {
                      coordinator.respondQuicklyToEpisode(call.episodeId, AudioSituation.ESPERA_RESPUESTA)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("incoming_call_quick_wait_btn")
                  ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Enviar audio: \"Espere un momento\"")
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  if (call.isIncoming && call.state == InternalCallState.LLAMANDO) {
                    Button(
                      onClick = {
                        coordinator.callManager.rejectIncomingCall(coordinator.coordinatorScope)
                        NotificationHelper.cancelCallNotification(this@IncomingCallActivity, call.callId)
                        finish()
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD9435A)),
                      modifier = Modifier.weight(1f).height(56.dp).testTag("incoming_call_reject_btn")
                    ) {
                      Icon(Icons.Rounded.CallEnd, contentDescription = null)
                      Spacer(Modifier.width(6.dp))
                      Text("Rechazar")
                    }
                    Button(
                      onClick = {
                        val port = settings?.udpAudioPort ?: 48922
                        coordinator.callManager.acceptIncomingCall(coordinator.coordinatorScope, port)
                        NotificationHelper.cancelCallNotification(this@IncomingCallActivity, call.callId)
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1CA97C)),
                      modifier = Modifier.weight(1f).height(56.dp).testTag("incoming_call_accept_btn")
                    ) {
                      Icon(Icons.Rounded.Call, contentDescription = null)
                      Spacer(Modifier.width(6.dp))
                      Text("Contestar")
                    }
                  } else {
                    Button(
                      onClick = {
                        coordinator.callManager.endCall(coordinator.coordinatorScope)
                        NotificationHelper.cancelCallNotification(this@IncomingCallActivity, call.callId)
                        finish()
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD9435A)),
                      modifier = Modifier.fillMaxWidth().height(56.dp).testTag("incoming_call_hangup_btn")
                    ) {
                      Icon(Icons.Rounded.CallEnd, contentDescription = null)
                      Spacer(Modifier.width(8.dp))
                      Text("Finalizar llamada")
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
