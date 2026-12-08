package com.example.data.preferences

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioOutputRoute
import com.example.data.model.AudioSelectionMode
import com.example.data.model.DeviceRole
import com.example.data.model.HomeMode
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.libiamaDataStore by preferencesDataStore(name = "libiama_prod_prefs")

data class HubSettings(
  val deviceRole: DeviceRole = DeviceRole.HUB_J4,
  val nodeName: String = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
  val themeMode: ThemeMode = ThemeMode.DARK,
  val homeMode: HomeMode = HomeMode.EN_CASA,
  val knockMonitoringEnabled: Boolean = true,
  val knockSensitivity: Float = 0.65f,
  val knockCooldownSeconds: Int = 6,
  val voiceRecognitionEnabled: Boolean = true,
  val asrLanguageTag: String = "es",
  val lightweightAsrFallbackEnabled: Boolean = true,
  val experimentalSpeakerIdEnabled: Boolean = false,
  val receptionListenTimeoutSeconds: Int = 45,
  val maxClarificationRetries: Int = 2,
  val smsAutoParseEnabled: Boolean = true,
  val smsRequireToken: Boolean = true,
  val lockScreenPrivacyHideDetails: Boolean = true,
  val audioOutputRoute: AudioOutputRoute = AudioOutputRoute.PHONE_SPEAKER,
  val audioSelectionMode: AudioSelectionMode = AudioSelectionMode.RANDOM,
  val localPort: Int = 48921,
  val udpAudioPort: Int = 48922,
  val homeAuthToken: String = "",
  val autoStartOnBoot: Boolean = true,
  val lowPowerOptimization: Boolean = false,
  val bundledAssetsInitialized: Boolean = false
)

class HubPreferencesRepository(private val context: Context) {
  private object Keys {
    val DEVICE_ROLE = stringPreferencesKey("device_role")
    val NODE_NAME = stringPreferencesKey("node_name")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val HOME_MODE = stringPreferencesKey("home_mode")
    val KNOCK_MONITORING = booleanPreferencesKey("knock_monitoring")
    val KNOCK_SENSITIVITY = floatPreferencesKey("knock_sensitivity")
    val KNOCK_COOLDOWN_SEC = intPreferencesKey("knock_cooldown_sec")
    val VOICE_RECOGNITION = booleanPreferencesKey("voice_recognition")
    val ASR_LANGUAGE_TAG = stringPreferencesKey("asr_language_tag")
    val LIGHTWEIGHT_ASR_FALLBACK = booleanPreferencesKey("lightweight_asr_fallback")
    val EXPERIMENTAL_SPEAKER_ID = booleanPreferencesKey("experimental_speaker_id")
    val LISTEN_TIMEOUT_SEC = intPreferencesKey("listen_timeout_sec")
    val MAX_RETRIES = intPreferencesKey("max_retries")
    val SMS_AUTO_PARSE = booleanPreferencesKey("sms_auto_parse")
    val SMS_REQUIRE_TOKEN = booleanPreferencesKey("sms_require_token")
    val LOCKSCREEN_PRIVACY = booleanPreferencesKey("lockscreen_privacy")
    val AUDIO_OUTPUT_ROUTE = stringPreferencesKey("audio_output_route")
    val AUDIO_SELECTION_MODE = stringPreferencesKey("audio_selection_mode")
    val LOCAL_PORT = intPreferencesKey("local_port")
    val UDP_AUDIO_PORT = intPreferencesKey("udp_audio_port")
    val HOME_AUTH_TOKEN = stringPreferencesKey("home_auth_token")
    val AUTO_START_BOOT = booleanPreferencesKey("auto_start_boot")
    val LOW_POWER_OPT = booleanPreferencesKey("low_power_opt")
    val BUNDLED_INIT = booleanPreferencesKey("bundled_init")
  }

  private val defaultNodeName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

  val settingsFlow: Flow<HubSettings> = context.libiamaDataStore.data.map { prefs ->
    HubSettings(
      deviceRole = prefs[Keys.DEVICE_ROLE]?.let { runCatching { DeviceRole.valueOf(it) }.getOrNull() } ?: DeviceRole.HUB_J4,
      nodeName = prefs[Keys.NODE_NAME] ?: defaultNodeName,
      themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
      homeMode = prefs[Keys.HOME_MODE]?.let { runCatching { HomeMode.valueOf(it) }.getOrNull() } ?: HomeMode.EN_CASA,
      knockMonitoringEnabled = prefs[Keys.KNOCK_MONITORING] ?: true,
      knockSensitivity = prefs[Keys.KNOCK_SENSITIVITY] ?: 0.65f,
      knockCooldownSeconds = prefs[Keys.KNOCK_COOLDOWN_SEC] ?: 6,
      voiceRecognitionEnabled = prefs[Keys.VOICE_RECOGNITION] ?: true,
      asrLanguageTag = prefs[Keys.ASR_LANGUAGE_TAG] ?: "es",
      lightweightAsrFallbackEnabled = prefs[Keys.LIGHTWEIGHT_ASR_FALLBACK] ?: true,
      experimentalSpeakerIdEnabled = prefs[Keys.EXPERIMENTAL_SPEAKER_ID] ?: false,
      receptionListenTimeoutSeconds = prefs[Keys.LISTEN_TIMEOUT_SEC] ?: 45,
      maxClarificationRetries = prefs[Keys.MAX_RETRIES] ?: 2,
      smsAutoParseEnabled = prefs[Keys.SMS_AUTO_PARSE] ?: true,
      smsRequireToken = prefs[Keys.SMS_REQUIRE_TOKEN] ?: true,
      lockScreenPrivacyHideDetails = prefs[Keys.LOCKSCREEN_PRIVACY] ?: true,
      audioOutputRoute = prefs[Keys.AUDIO_OUTPUT_ROUTE]?.let { runCatching { AudioOutputRoute.valueOf(it) }.getOrNull() } ?: AudioOutputRoute.PHONE_SPEAKER,
      audioSelectionMode = prefs[Keys.AUDIO_SELECTION_MODE]?.let { runCatching { AudioSelectionMode.valueOf(it) }.getOrNull() } ?: AudioSelectionMode.RANDOM,
      localPort = prefs[Keys.LOCAL_PORT] ?: 48921,
      udpAudioPort = prefs[Keys.UDP_AUDIO_PORT] ?: 48922,
      homeAuthToken = prefs[Keys.HOME_AUTH_TOKEN] ?: "",
      autoStartOnBoot = prefs[Keys.AUTO_START_BOOT] ?: true,
      lowPowerOptimization = prefs[Keys.LOW_POWER_OPT] ?: false,
      bundledAssetsInitialized = prefs[Keys.BUNDLED_INIT] ?: false
    )
  }

  suspend fun getOnce(): HubSettings = settingsFlow.first()

  suspend fun ensureAuthToken(): String {
    val current = getOnce().homeAuthToken
    if (current.isNotBlank()) return current
    val digits = (100000 + SecureRandom().nextInt(900000)).toString()
    context.libiamaDataStore.edit { it[Keys.HOME_AUTH_TOKEN] = digits }
    return digits
  }

  suspend fun setHomeAuthToken(token: String) {
    val clean = token.trim()
    if (clean.length >= 4) context.libiamaDataStore.edit { it[Keys.HOME_AUTH_TOKEN] = clean }
  }

  suspend fun setDeviceRole(role: DeviceRole) {
    context.libiamaDataStore.edit { it[Keys.DEVICE_ROLE] = role.name }
  }

  suspend fun setNodeName(name: String) {
    context.libiamaDataStore.edit { it[Keys.NODE_NAME] = name.trim().ifEmpty { defaultNodeName } }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.libiamaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setHomeMode(mode: HomeMode) {
    context.libiamaDataStore.edit { it[Keys.HOME_MODE] = mode.name }
  }

  suspend fun setKnockMonitoring(enabled: Boolean) {
    context.libiamaDataStore.edit { it[Keys.KNOCK_MONITORING] = enabled }
  }

  suspend fun setKnockSensitivity(sensitivity: Float) {
    context.libiamaDataStore.edit { it[Keys.KNOCK_SENSITIVITY] = sensitivity.coerceIn(0.15f, 1.0f) }
  }

  suspend fun setKnockCooldownSeconds(seconds: Int) {
    context.libiamaDataStore.edit { it[Keys.KNOCK_COOLDOWN_SEC] = seconds.coerceIn(3, 20) }
  }

  suspend fun setAsrLanguageTag(tag: String) {
    context.libiamaDataStore.edit { it[Keys.ASR_LANGUAGE_TAG] = tag.trim().ifEmpty { "es" } }
  }

  suspend fun setLightweightAsrFallback(enabled: Boolean) {
    context.libiamaDataStore.edit { it[Keys.LIGHTWEIGHT_ASR_FALLBACK] = enabled }
  }

  suspend fun setExperimentalSpeakerId(enabled: Boolean) {
    context.libiamaDataStore.edit { it[Keys.EXPERIMENTAL_SPEAKER_ID] = enabled }
  }

  suspend fun setSmsAutoParse(enabled: Boolean) {
    context.libiamaDataStore.edit { it[Keys.SMS_AUTO_PARSE] = enabled }
  }

  suspend fun setSmsRequireToken(enabled: Boolean) {
    context.libiamaDataStore.edit { it[Keys.SMS_REQUIRE_TOKEN] = enabled }
  }

  suspend fun setLockScreenPrivacyHideDetails(hide: Boolean) {
    context.libiamaDataStore.edit { it[Keys.LOCKSCREEN_PRIVACY] = hide }
  }

  suspend fun setAudioOutputRoute(route: AudioOutputRoute) {
    context.libiamaDataStore.edit { it[Keys.AUDIO_OUTPUT_ROUTE] = route.name }
  }

  suspend fun setAudioSelectionMode(mode: AudioSelectionMode) {
    context.libiamaDataStore.edit { it[Keys.AUDIO_SELECTION_MODE] = mode.name }
  }

  suspend fun setAutoStartOnBoot(enabled: Boolean) {
    context.libiamaDataStore.edit { it[Keys.AUTO_START_BOOT] = enabled }
  }

  suspend fun setLowPowerOptimization(enabled: Boolean) {
    context.libiamaDataStore.edit { it[Keys.LOW_POWER_OPT] = enabled }
  }

  suspend fun markBundledAssetsInitialized() {
    context.libiamaDataStore.edit { it[Keys.BUNDLED_INIT] = true }
  }
}
