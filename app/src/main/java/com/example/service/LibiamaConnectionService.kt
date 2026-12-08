package com.example.service

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.annotation.RequiresApi
import java.util.concurrent.ConcurrentHashMap

interface LibiamaTelecomListener {
  fun onTelecomAnswer(callId: String)
  fun onTelecomReject(callId: String)
  fun onTelecomDisconnect(callId: String)
}

object LibiamaTelecomBridge {
  private const val ACCOUNT_ID = "libiama_local_calls"
  private var listener: LibiamaTelecomListener? = null
  private val activeConnections = ConcurrentHashMap<String, Connection>()

  fun setListener(l: LibiamaTelecomListener?) {
    listener = l
  }

  fun accountHandle(context: Context): PhoneAccountHandle =
    PhoneAccountHandle(ComponentName(context, LibiamaConnectionService::class.java), ACCOUNT_ID)

  fun ensurePhoneAccountRegistered(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    return runCatching {
      val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
      val handle = accountHandle(context)
      val account = PhoneAccount.builder(handle, "LIBIAMA Llamadas Locales")
        .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
        .addSupportedUriScheme("libiama")
        .build()
      tm.registerPhoneAccount(account)
      true
    }.getOrDefault(false)
  }

  fun reportIncomingCallToTelecom(
    context: Context,
    callId: String,
    callerLabel: String
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    if (!ensurePhoneAccountRegistered(context)) return false
    return runCatching {
      val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
      val extras = Bundle().apply {
        putString("libiama_call_id", callId)
        putString("libiama_caller_label", callerLabel)
        putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri.fromParts("libiama", callId, null))
      }
      tm.addNewIncomingCall(accountHandle(context), extras)
      true
    }.getOrDefault(false)
  }

  fun reportOutgoingCallToTelecom(
    context: Context,
    callId: String,
    calleeLabel: String
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    if (!ensurePhoneAccountRegistered(context)) return false
    return runCatching {
      val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
      val extras = Bundle().apply {
        putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle(context))
        val outBundle = Bundle().apply {
          putString("libiama_call_id", callId)
          putString("libiama_caller_label", calleeLabel)
        }
        putBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, outBundle)
      }
      tm.placeCall(Uri.fromParts("libiama", callId, null), extras)
      true
    }.getOrDefault(false)
  }

  fun markTelecomActive(callId: String) {
    activeConnections[callId]?.setActive()
  }

  fun markTelecomDisconnected(callId: String, localHangup: Boolean) {
    val conn = activeConnections.remove(callId) ?: return
    val cause = DisconnectCause(if (localHangup) DisconnectCause.LOCAL else DisconnectCause.REMOTE)
    conn.setDisconnected(cause)
    conn.destroy()
  }

  internal fun registerConnection(callId: String, connection: Connection) {
    activeConnections[callId] = connection
  }

  internal fun notifyAnswered(callId: String) {
    listener?.onTelecomAnswer(callId)
  }

  internal fun notifyRejected(callId: String) {
    activeConnections.remove(callId)
    listener?.onTelecomReject(callId)
  }

  internal fun notifyDisconnected(callId: String) {
    activeConnections.remove(callId)
    listener?.onTelecomDisconnect(callId)
  }
}

@RequiresApi(Build.VERSION_CODES.O)
class LibiamaConnectionService : ConnectionService() {

  override fun onCreateIncomingConnection(
    connectionManagerPhoneAccount: PhoneAccountHandle?,
    request: ConnectionRequest?
  ): Connection {
    val callId = request?.extras?.getString("libiama_call_id") ?: "call_${System.currentTimeMillis()}"
    val label = request?.extras?.getString("libiama_caller_label") ?: "LIBIAMA Recepción"
    val conn = LibiamaSelfManagedConnection(callId, label, isIncoming = true)
    conn.setRinging()
    LibiamaTelecomBridge.registerConnection(callId, conn)
    return conn
  }

  override fun onCreateOutgoingConnection(
    connectionManagerPhoneAccount: PhoneAccountHandle?,
    request: ConnectionRequest?
  ): Connection {
    val callId = request?.extras?.getString("libiama_call_id") ?: "call_${System.currentTimeMillis()}"
    val label = request?.extras?.getString("libiama_caller_label") ?: "Dispositivo LIBIAMA"
    val conn = LibiamaSelfManagedConnection(callId, label, isIncoming = false)
    conn.setDialing()
    LibiamaTelecomBridge.registerConnection(callId, conn)
    return conn
  }

  override fun onCreateIncomingConnectionFailed(
    connectionManagerPhoneAccount: PhoneAccountHandle?,
    request: ConnectionRequest?
  ) {
    super.onCreateIncomingConnectionFailed(connectionManagerPhoneAccount, request)
  }

  @RequiresApi(Build.VERSION_CODES.O)
  private class LibiamaSelfManagedConnection(
    private val callId: String,
    callerLabel: String,
    private val isIncoming: Boolean
  ) : Connection() {
    init {
      connectionProperties = PROPERTY_SELF_MANAGED
      audioModeIsVoip = true
      setCallerDisplayName(callerLabel, TelecomManager.PRESENTATION_ALLOWED)
      setAddress(Uri.fromParts("libiama", callId, null), TelecomManager.PRESENTATION_ALLOWED)
    }

    override fun onShowIncomingCallUi() {
      // Handled via NotificationHelper.postIncomingCallNotification + IncomingCallActivity
    }

    override fun onAnswer() {
      setActive()
      LibiamaTelecomBridge.notifyAnswered(callId)
    }

    override fun onReject() {
      setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
      destroy()
      LibiamaTelecomBridge.notifyRejected(callId)
    }

    override fun onDisconnect() {
      setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
      destroy()
      LibiamaTelecomBridge.notifyDisconnected(callId)
    }

    override fun onAbort() {
      setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
      destroy()
      LibiamaTelecomBridge.notifyDisconnected(callId)
    }
  }
}
