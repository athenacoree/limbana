package com.example.service

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

data class LocalMeshPacket(
  val type: String, // PING, ALERT, COMMAND, CHAT, INTERCOM_AUDIO, AUDIO_CLIP_SHARE, ACK_ALERT, CALL_INVITE, CALL_RINGING, CALL_ACCEPT, CALL_REJECT, CALL_END, CALL_REBIND, CALL_PLAY_AUDIO
  val senderName: String,
  val senderModel: String = "",
  val androidVersion: String = "",
  val ramMb: Int = 0,
  val senderIp: String,
  val senderPort: Int,
  val udpAudioPort: Int = 48922,
  val isHub: Boolean,
  val title: String,
  val body: String,
  val callId: String = "",
  val callNonce: String = "",
  val episodeId: String = "",
  val messageUuid: String = "",
  val visitorName: String = "",
  val requestedResidentName: String = "",
  val reason: String = "",
  val situationName: String = "",
  val batteryPercent: Int = -1,
  val isCharging: Boolean = false,
  val supportsVoskOffline: Boolean = false,
  val audioBase64: String? = null,
  val nonce: String = "",
  val signature: String = "",
  val authenticated: Boolean = false,
  val timestampMillis: Long = System.currentTimeMillis()
)

class LocalWifiMeshManager(
  private val context: Context,
  private val security: SecurityAuthManager
) {
  companion object {
    const val SERVICE_TYPE = "_libiama._tcp."
  }

  private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
  private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
  private var multicastLock: WifiManager.MulticastLock? = null

  private val _isServerRunning = MutableStateFlow(false)
  val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

  private val _isScanning = MutableStateFlow(false)
  val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

  private val _localIp = MutableStateFlow("127.0.0.1")
  val localIp: StateFlow<String> = _localIp.asStateFlow()

  private val _boundPort = MutableStateFlow(48921)
  val boundPort: StateFlow<Int> = _boundPort.asStateFlow()

  private val _incomingPackets = MutableSharedFlow<LocalMeshPacket>(extraBufferCapacity = 64)
  val incomingPackets: SharedFlow<LocalMeshPacket> = _incomingPackets.asSharedFlow()

  private val _rejectedPackets = MutableSharedFlow<String>(extraBufferCapacity = 16)
  val rejectedPackets: SharedFlow<String> = _rejectedPackets.asSharedFlow()

  private val _discoveredPeers = MutableSharedFlow<LocalMeshPacket>(extraBufferCapacity = 16)
  val discoveredPeers: SharedFlow<LocalMeshPacket> = _discoveredPeers.asSharedFlow()

  private var serverSocket: ServerSocket? = null
  private var serverJob: Job? = null
  private var regListener: NsdManager.RegistrationListener? = null
  private var discListener: NsdManager.DiscoveryListener? = null

  @Volatile private var currentNodeName: String = Build.MODEL
  @Volatile private var currentIsHub: Boolean = true
  @Volatile private var currentHomeToken: String = ""
  @Volatile private var currentUdpPort: Int = 48922
  @Volatile private var cachedRamMb: Int = 0
  @Volatile private var cachedSupportsVosk: Boolean = false

  fun updateIdentity(
    nodeName: String,
    isHub: Boolean,
    homeToken: String,
    udpAudioPort: Int,
    ramMb: Int,
    supportsVosk: Boolean = false
  ) {
    currentNodeName = nodeName
    currentIsHub = isHub
    currentHomeToken = homeToken
    currentUdpPort = udpAudioPort
    cachedRamMb = ramMb
    cachedSupportsVosk = supportsVosk
  }

  fun refreshLocalIp(): String {
    val ip = runCatching {
      NetworkInterface.getNetworkInterfaces()?.toList()
        ?.flatMap { it.inetAddresses.toList() }
        ?.firstOrNull { addr -> !addr.isLoopbackAddress && addr is Inet4Address }
        ?.hostAddress
    }.getOrNull() ?: "127.0.0.1"
    _localIp.value = ip
    return ip
  }

  fun hasWifiLanIp(): Boolean {
    val ip = refreshLocalIp()
    return ip.isNotBlank() && ip != "127.0.0.1"
  }

  fun startMesh(
    scope: CoroutineScope,
    nodeName: String,
    isHub: Boolean,
    preferredPort: Int,
    homeToken: String,
    udpPort: Int,
    ramMb: Int,
    supportsVosk: Boolean = false
  ) {
    updateIdentity(nodeName, isHub, homeToken, udpPort, ramMb, supportsVosk)
    refreshLocalIp()
    if (_isServerRunning.value) return

    serverJob = scope.launch(Dispatchers.IO) {
      try {
        val srv = runCatching { ServerSocket(preferredPort) }.getOrElse { ServerSocket(0) }
        serverSocket = srv
        _boundPort.value = srv.localPort
        _isServerRunning.value = true

        registerNsdService(nodeName, srv.localPort, isHub)
        startNsdDiscovery()

        while (isActive && !srv.isClosed) {
          val client = runCatching { srv.accept() }.getOrNull() ?: break
          launch { handleIncomingClient(client) }
        }
      } catch (_: Exception) {
        _isServerRunning.value = false
      }
    }
  }

  private fun handleIncomingClient(socket: Socket) {
    socket.use { s ->
      runCatching {
        s.soTimeout = 7000
        val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
        val line = reader.readLine() ?: return
        val json = JSONObject(line)
        val type = json.optString("type", "ALERT")
        val senderName = json.optString("senderName", "Nodo")
        val title = json.optString("title", "")
        val body = json.optString("body", "")
        val nonce = json.optString("nonce", "")
        val signature = json.optString("signature", "")
        val ts = json.optLong("timestampMillis", 0L)
        val callId = json.optString("callId", "")

        val signable = "$type|$senderName|$title|$body|$callId|$nonce|$ts"
        val authOk = security.verifyLanPacket(currentHomeToken, signable, signature, nonce, ts)
        if (!authOk && type != "PING") {
          _rejectedPackets.tryEmit("Paquete LAN rechazado (firma o nonce inválido) de $senderName")
          return
        }

        val packet = LocalMeshPacket(
          type = type,
          senderName = senderName,
          senderModel = json.optString("senderModel", ""),
          androidVersion = json.optString("androidVersion", ""),
          ramMb = json.optInt("ramMb", 0),
          senderIp = s.inetAddress?.hostAddress ?: json.optString("senderIp", ""),
          senderPort = json.optInt("senderPort", 48921),
          udpAudioPort = json.optInt("udpAudioPort", 48922),
          isHub = json.optBoolean("isHub", false),
          title = title,
          body = body,
          callId = callId,
          callNonce = json.optString("callNonce", ""),
          episodeId = json.optString("episodeId", ""),
          messageUuid = json.optString("messageUuid", ""),
          visitorName = json.optString("visitorName", ""),
          requestedResidentName = json.optString("requestedResidentName", ""),
          reason = json.optString("reason", ""),
          situationName = json.optString("situationName", ""),
          batteryPercent = json.optInt("batteryPercent", -1),
          isCharging = json.optBoolean("isCharging", false),
          supportsVoskOffline = json.optBoolean("supportsVoskOffline", false),
          audioBase64 = json.optString("audioBase64", "").ifBlank { null },
          nonce = nonce,
          signature = signature,
          authenticated = authOk,
          timestampMillis = ts
        )
        _incomingPackets.tryEmit(packet)
      }
    }
  }

  private fun registerNsdService(nodeName: String, port: Int, isHub: Boolean) {
    val mgr = nsdManager ?: return
    unregisterNsd()
    runCatching {
      val cleanName = "LIBIAMA-${nodeName.take(22)}-${if (isHub) "HUB" else "NODE"}"
      val info = NsdServiceInfo().apply {
        serviceName = cleanName
        serviceType = SERVICE_TYPE
        setPort(port)
      }
      val listener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
      }
      regListener = listener
      mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }
  }

  fun startNsdDiscovery() {
    val mgr = nsdManager ?: return
    stopNsdDiscovery()
    runCatching {
      multicastLock = wifiManager?.createMulticastLock("libiama_nsd_lock")?.apply {
        setReferenceCounted(true)
        acquire()
      }
      val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) { _isScanning.value = true }
        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
          if (!serviceInfo.serviceType.contains("_libiama")) return
          if (serviceInfo.serviceName.contains(currentNodeName.take(18))) return
          @Suppress("DEPRECATION")
          mgr.resolveService(serviceInfo, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceResolved(resolved: NsdServiceInfo) {
              @Suppress("DEPRECATION")
              val host = resolved.host?.hostAddress ?: return
              val port = resolved.port
              if (host == _localIp.value && port == _boundPort.value) return
              _discoveredPeers.tryEmit(
                LocalMeshPacket(
                  type = "PING",
                  senderName = resolved.serviceName.removePrefix("LIBIAMA-"),
                  senderIp = host,
                  senderPort = port,
                  isHub = resolved.serviceName.endsWith("-HUB"),
                  title = "Descubierto en red local",
                  body = "$host:$port"
                )
              )
            }
          })
        }
        override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
        override fun onDiscoveryStopped(serviceType: String) { _isScanning.value = false }
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { _isScanning.value = false }
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { _isScanning.value = false }
      }
      discListener = listener
      mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
    }
  }

  suspend fun sendPacket(
    targetIp: String,
    targetPort: Int,
    type: String,
    title: String,
    body: String,
    callId: String = "",
    callNonce: String = "",
    episodeId: String = "",
    messageUuid: String = "",
    visitorName: String = "",
    requestedResidentName: String = "",
    reason: String = "",
    situationName: String = "",
    audioFilePath: String? = null
  ): Boolean {
    if (targetIp.isBlank() || targetPort <= 0) return false
    return withContext(Dispatchers.IO) {
      runCatching {
        val audioB64 = audioFilePath?.let { path ->
          val file = File(path)
          if (file.exists() && file.length() in 1..2_500_000L) {
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
          } else null
        }
        val (batPct, charging) = DeviceCapabilityProfiler.readBatteryState(context)
        val nonce = security.generateNonce()
        val ts = System.currentTimeMillis()
        val signable = "$type|$currentNodeName|$title|$body|$callId|$nonce|$ts"
        val signature = security.signPayload(currentHomeToken, signable)

        val json = JSONObject().apply {
          put("type", type)
          put("senderName", currentNodeName)
          put("senderModel", "${Build.MANUFACTURER} ${Build.MODEL}")
          put("androidVersion", Build.VERSION.RELEASE ?: "")
          put("ramMb", cachedRamMb)
          put("senderIp", _localIp.value)
          put("senderPort", _boundPort.value)
          put("udpAudioPort", currentUdpPort)
          put("isHub", currentIsHub)
          put("batteryPercent", batPct)
          put("isCharging", charging)
          put("supportsVoskOffline", cachedSupportsVosk)
          put("title", title)
          put("body", body)
          if (callId.isNotBlank()) put("callId", callId)
          if (callNonce.isNotBlank()) put("callNonce", callNonce)
          if (episodeId.isNotBlank()) put("episodeId", episodeId)
          if (messageUuid.isNotBlank()) put("messageUuid", messageUuid)
          if (visitorName.isNotBlank()) put("visitorName", visitorName)
          if (requestedResidentName.isNotBlank()) put("requestedResidentName", requestedResidentName)
          if (reason.isNotBlank()) put("reason", reason)
          if (situationName.isNotBlank()) put("situationName", situationName)
          if (audioB64 != null) put("audioBase64", audioB64)
          put("nonce", nonce)
          put("signature", signature)
          put("timestampMillis", ts)
        }
        Socket().use { socket ->
          socket.connect(InetSocketAddress(targetIp, targetPort), 2500)
          val writer = PrintWriter(socket.getOutputStream(), true, Charsets.UTF_8)
          writer.println(json.toString())
          writer.flush()
        }
        true
      }.getOrDefault(false)
    }
  }

  private fun stopNsdDiscovery() {
    runCatching { discListener?.let { nsdManager?.stopServiceDiscovery(it) } }
    discListener = null
    _isScanning.value = false
    runCatching { if (multicastLock?.isHeld == true) multicastLock?.release() }
    multicastLock = null
  }

  private fun unregisterNsd() {
    runCatching { regListener?.let { nsdManager?.unregisterService(it) } }
    regListener = null
  }

  fun stopMesh() {
    stopNsdDiscovery()
    unregisterNsd()
    _isServerRunning.value = false
    runCatching { serverSocket?.close() }
    serverSocket = null
    serverJob?.cancel()
    serverJob = null
  }
}
