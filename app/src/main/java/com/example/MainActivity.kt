package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Doorbell
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.ThemeMode
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ConfirmationToastPill
import com.example.ui.components.GelAmbientBackground
import com.example.ui.components.GelPanel
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AudiosScreen
import com.example.ui.screens.AutomationsScreen
import com.example.ui.screens.CommunicationScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InternalCallOverlay
import com.example.ui.screens.PersonasScreen
import com.example.ui.screens.ReceptionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LibiamaTheme
import com.example.ui.theme.LocalLibiamaColors

const val ROUTE_HOME = "home"
const val ROUTE_RECEPTION = "reception"
const val ROUTE_COMMS = "communication"
const val ROUTE_PERSONAS = "personas"
const val ROUTE_AUDIOS = "audios"
const val ROUTE_AUTOMATIONS = "automations"
const val ROUTE_DEVICES = "devices"
const val ROUTE_ACTIVITY = "activity"
const val ROUTE_SETTINGS = "settings"

private data class LibiamaModuleSpec(
  val route: String,
  val title: String,
  val subtitle: String,
  val icon: ImageVector,
  val isPrimaryDock: Boolean = false
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val vm: LibiamaViewModel = viewModel()
      val settings by vm.settings.collectAsStateWithLifecycle()
      LibiamaTheme(themeMode = settings.themeMode) {
        LibiamaAppShell(viewModel = vm)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibiamaAppShell(viewModel: LibiamaViewModel) {
  val ext = LocalLibiamaColors.current
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val currentRoute = currentDestination?.route ?: ROUTE_HOME

  val visitorMessages by viewModel.visitorMessages.collectAsStateWithLifecycle()
  val uiConfirmation by viewModel.uiConfirmation.collectAsStateWithLifecycle()
  val bannerAlert by viewModel.bannerAlert.collectAsStateWithLifecycle()
  val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
  val isCallMuted by viewModel.isCallMuted.collectAsStateWithLifecycle()
  val isCallSpeaker by viewModel.isCallSpeaker.collectAsStateWithLifecycle()
  val callWaveLevel by viewModel.callWaveLevel.collectAsStateWithLifecycle()

  var showModulesSheet by remember { mutableStateOf(false) }

  val allModules = remember {
    listOf(
      LibiamaModuleSpec(ROUTE_HOME, "Inicio", "Estado general del hogar", Icons.Rounded.Home, isPrimaryDock = true),
      LibiamaModuleSpec(ROUTE_RECEPTION, "Recepción", "Portero y buzón de visitas", Icons.Rounded.Doorbell, isPrimaryDock = true),
      LibiamaModuleSpec(ROUTE_COMMS, "Llamadas", "Comunicación interna y notas", Icons.Rounded.Call, isPrimaryDock = true),
      LibiamaModuleSpec(ROUTE_PERSONAS, "Personas", "Familiares, horarios y voz", Icons.Rounded.Group, isPrimaryDock = true),
      LibiamaModuleSpec(ROUTE_AUDIOS, "Audios", "Biblioteca grabada sin voz sintética", Icons.Rounded.GraphicEq),
      LibiamaModuleSpec(ROUTE_AUTOMATIONS, "Reglas", "Automatizaciones del hogar", Icons.Rounded.AutoAwesome),
      LibiamaModuleSpec(ROUTE_DEVICES, "Dispositivos", "Teléfonos Wi-Fi y Bluetooth", Icons.Rounded.Devices),
      LibiamaModuleSpec(ROUTE_ACTIVITY, "Actividad", "Historial y recordatorios", Icons.Rounded.History),
      LibiamaModuleSpec(ROUTE_SETTINGS, "Ajustes", "Seguridad, SMS y sistema", Icons.Rounded.Settings)
    )
  }

  val dockModules = remember(allModules) { allModules.filter { it.isPrimaryDock } }
  val activeSpec = remember(currentRoute, allModules) {
    allModules.firstOrNull { it.route == currentRoute } ?: allModules.first()
  }
  val unreadVisitors = visitorMessages.count { !it.isRead }

  fun navigateToModule(route: String) {
    showModulesSheet = false
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  val blurModifier = if (viewModel.capabilities.supportsHardwareBlur && showModulesSheet) {
    Modifier.blur(12.dp)
  } else {
    Modifier
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpanded = maxWidth >= 600.dp

    GelAmbientBackground()

    Box(modifier = Modifier.fillMaxSize().then(blurModifier)) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
          TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            navigationIcon = {
              if (!activeSpec.isPrimaryDock && !isExpanded) {
                IconButton(
                  onClick = { navController.popBackStack() },
                  modifier = Modifier.testTag("nav_back_btn")
                ) {
                  Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                }
              }
            },
            title = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(ext.gradientStart, ext.gradientEnd))),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = "L",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (ext.isDark) Color(0xFF041A28) else Color.White
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = if (currentRoute == ROUTE_HOME) "LIBIAMA" else activeSpec.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                  )
                  Text(
                    text = activeSpec.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            },
            actions = {
              IconButton(
                onClick = {
                  val next = if (ext.isDark) ThemeMode.LIGHT else ThemeMode.DARK
                  viewModel.setThemeMode(next)
                },
                modifier = Modifier.testTag("toggle_theme_btn")
              ) {
                Icon(
                  imageVector = if (ext.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                  contentDescription = "Cambiar tema"
                )
              }
              IconButton(
                onClick = { showModulesSheet = true },
                modifier = Modifier.testTag("open_modules_sheet_btn")
              ) {
                Icon(Icons.Rounded.Apps, contentDescription = "Todos los módulos")
              }
            }
          )
        }
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        ) {
          if (isExpanded) {
            NavigationRail(
              modifier = Modifier.fillMaxHeight(),
              containerColor = ext.gelSurface.copy(alpha = 0.72f)
            ) {
              allModules.forEach { mod ->
                val selected = currentDestination?.hierarchy?.any { it.route == mod.route } == true
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateToModule(mod.route) },
                  modifier = Modifier.testTag("rail_${mod.route}"),
                  icon = {
                    if (mod.route == ROUTE_RECEPTION && unreadVisitors > 0) {
                      BadgedBox(badge = { Badge { Text("$unreadVisitors") } }) {
                        Icon(mod.icon, contentDescription = mod.title)
                      }
                    } else {
                      Icon(mod.icon, contentDescription = mod.title)
                    }
                  },
                  label = { Text(mod.title, maxLines = 1) }
                )
              }
            }
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            AnimatedVisibility(visible = !bannerAlert.isNullOrBlank()) {
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .widthIn(max = 880.dp)
                  .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(18.dp),
                color = ext.gelSurfaceElevated,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(bannerAlert.orEmpty(), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                  IconButton(onClick = { viewModel.clearBannerAlert() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar alerta", modifier = Modifier.size(16.dp))
                  }
                }
              }
            }

            NavHost(
              navController = navController,
              startDestination = ROUTE_HOME,
              modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
            ) {
              composable(ROUTE_HOME) {
                HomeScreen(viewModel = viewModel, onNavigate = { navigateToModule(it) })
              }
              composable(ROUTE_RECEPTION) {
                ReceptionScreen(viewModel = viewModel)
              }
              composable(ROUTE_COMMS) {
                CommunicationScreen(viewModel = viewModel)
              }
              composable(ROUTE_PERSONAS) {
                PersonasScreen(viewModel = viewModel)
              }
              composable(ROUTE_AUDIOS) {
                AudiosScreen(viewModel = viewModel)
              }
              composable(ROUTE_AUTOMATIONS) {
                AutomationsScreen(viewModel = viewModel)
              }
              composable(ROUTE_DEVICES) {
                DevicesScreen(viewModel = viewModel)
              }
              composable(ROUTE_ACTIVITY) {
                ActivityScreen(viewModel = viewModel)
              }
              composable(ROUTE_SETTINGS) {
                SettingsScreen(viewModel = viewModel)
              }
            }
          }
        }
      }

      // Floating Frosted Gel Dock ("Pleca Flotante") on Compact screens
      if (!isExpanded) {
        Surface(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .fillMaxWidth()
            .widthIn(max = 560.dp),
          shape = RoundedCornerShape(28.dp),
          color = ext.gelSurfaceElevated,
          shadowElevation = 14.dp,
          border = BorderStroke(
            1.dp,
            Brush.verticalGradient(listOf(ext.gelBorderTop, ext.gelBorderBottom))
          )
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
          ) {
            dockModules.forEach { mod ->
              val selected = currentRoute == mod.route
              FloatingDockTab(
                label = mod.title,
                icon = mod.icon,
                selected = selected,
                badgeCount = if (mod.route == ROUTE_RECEPTION) unreadVisitors else 0,
                onClick = { navigateToModule(mod.route) },
                modifier = Modifier.weight(1f).testTag("nav_${mod.route}")
              )
            }
            FloatingDockTab(
              label = "Módulos",
              icon = Icons.Rounded.Apps,
              selected = !activeSpec.isPrimaryDock || showModulesSheet,
              badgeCount = 0,
              onClick = { showModulesSheet = true },
              modifier = Modifier.weight(1f).testTag("nav_modules")
            )
          }
        }
      }

      // Floating Visual Confirmation Pill
      ConfirmationToastPill(
        message = uiConfirmation,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 68.dp, start = 20.dp, end = 20.dp)
      )
    }

    // Blurred-backdrop Floating Module Launcher Sheet for all 9 Modules
    if (showModulesSheet) {
      val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      ModalBottomSheet(
        onDismissRequest = { showModulesSheet = false },
        sheetState = sheetState,
        containerColor = ext.gelSurfaceElevated,
        scrimColor = Color.Black.copy(alpha = 0.52f)
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 26.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Módulos de LIBIAMA", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          Text("Selecciona cualquier área del sistema del hogar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = 3,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            allModules.forEach { mod ->
              val isCurrent = currentRoute == mod.route
              GelPanel(
                onClick = { navigateToModule(mod.route) },
                accentColor = if (isCurrent) MaterialTheme.colorScheme.primary else null,
                modifier = Modifier.weight(1f).testTag("sheet_mod_${mod.route}")
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .clip(CircleShape)
                      .background(
                        if (isCurrent) Brush.linearGradient(listOf(ext.gradientStart, ext.gradientEnd))
                        else Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(0.14f), MaterialTheme.colorScheme.secondary.copy(0.14f)))
                      ),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      mod.icon,
                      contentDescription = mod.title,
                      tint = if (isCurrent && ext.isDark) Color(0xFF041A28) else if (isCurrent) Color.White else MaterialTheme.colorScheme.primary
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(mod.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
      }
    }

    // Full-screen Internal LIBIAMA Call Overlay
    AnimatedVisibility(
      visible = activeCall != null,
      enter = fadeIn(),
      exit = fadeOut()
    ) {
      activeCall?.let { call ->
        InternalCallOverlay(
          call = call,
          isMuted = isCallMuted,
          isSpeaker = isCallSpeaker,
          waveLevel = callWaveLevel,
          viewModel = viewModel
        )
      }
    }
  }
}

@Composable
private fun FloatingDockTab(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  badgeCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val ext = LocalLibiamaColors.current
  Column(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(20.dp))
      .then(
        if (selected) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = if (ext.isDark) 0.22f else 0.14f))
        else Modifier
      )
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    if (badgeCount > 0) {
      BadgedBox(badge = { Badge { Text("$badgeCount") } }) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp)
        )
      }
    } else {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp)
      )
    }
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}
