@file:OptIn(ExperimentalMaterial3Api::class)
package com.example

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.MyApplicationTheme
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var isPreviewSensorWanted = false
    private var isPreviewSensorRegistered = false
    private var isResumed = false
    private var lastUiSensorUpdateMs = 0L

    // State holder for the shake visualizer only (isolated reads avoid recomposing full dashboard)
    private val sensorX = mutableFloatStateOf(0f)

    private var ringerReceiver: BroadcastReceiver? = null

    private fun setPreviewSensorEnabled(enabled: Boolean) {
        isPreviewSensorWanted = enabled
        syncPreviewSensorRegistration()
    }

    private fun syncPreviewSensorRegistration() {
        val shouldRegister = isResumed && isPreviewSensorWanted
        if (shouldRegister && !isPreviewSensorRegistered) {
            accelerometer?.let {
                // Batched 100ms preview sampling so opening the dashboard doesn't spike battery
                sensorManager?.registerListener(this, it, 80_000, 100_000)
                isPreviewSensorRegistered = true
            }
        } else if (!shouldRegister && isPreviewSensorRegistered) {
            sensorManager?.unregisterListener(this)
            isPreviewSensorRegistered = false
            sensorX.floatValue = 0f
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        setContent {
            MyApplicationTheme {
                val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = "VV Pixel",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Pixel Companion Utility",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            scrollBehavior = scrollBehavior,
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        DashboardScreen(
                            modifier = Modifier.widthIn(max = 640.dp),
                            sensorXProvider = { sensorX.floatValue },
                            onShakeVisualizerActiveChanged = { enabled ->
                                setPreviewSensorEnabled(enabled)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        syncPreviewSensorRegistration()

        if (ringerReceiver == null) {
            ringerReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    context?.let { RingerToggleWidget.updateAllWidgetsAndTile(it) }
                }
            }
            val filter = IntentFilter(android.media.AudioManager.RINGER_MODE_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(ringerReceiver, filter, RECEIVER_EXPORTED)
            } else {
                registerReceiver(ringerReceiver, filter)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        isResumed = false
        syncPreviewSensorRegistration()

        ringerReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
            ringerReceiver = null
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastUiSensorUpdateMs < 80L) return
        lastUiSensorUpdateMs = now
        sensorX.floatValue = event.values[0]
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return VVPixelAccessibilityService.isServiceEnabledInSystem(context)
}

private fun previewLockVibration(context: Context, intensity: Float) {
    try {
        val duration = (10 + (intensity * 40)).toLong()
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.let {
            if (it.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amplitude = (50 + (intensity * 205)).toInt().coerceIn(1, 255)
                    try {
                        it.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                    } catch (_: Exception) {
                    }
                } else {
                    @Suppress("DEPRECATION")
                    try {
                        it.vibrate(duration)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    } catch (e: Exception) {
        android.util.Log.e("MainActivity", "Error in previewLockVibration", e)
    }
}

@Composable
fun DashboardSectionHeader(
    title: String,
    badgeText: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    sensorX: Float = 0f,
    sensorY: Float = 0f,
    sensorZ: Float = 0f,
    sensorXProvider: (() -> Float)? = null,
    onShakeVisualizerActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Permission States
    var hasWriteSettings by remember { mutableStateOf(Settings.System.canWrite(context)) }
    var hasDndPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                notificationManager?.isNotificationPolicyAccessGranted == true
            } else {
                true
            }
        )
    }

    val sharedPrefs = remember(context) { context.getSharedPreferences("com.example.vvpixel.SETTINGS", Context.MODE_PRIVATE) }

    // Hotspot Clients states
    val coroutineScope = rememberCoroutineScope()
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var isScanningHotspot by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableStateOf(0f) }
    var detectedClients by remember { mutableStateOf<List<HotspotClient>>(emptyList()) }
    var hasScannedInitially by remember { mutableStateOf(false) }
    var detectedInterfaces by remember { mutableStateOf(getActiveNetworkInterfaces()) }
    var selectedInterface by remember { mutableStateOf(detectedInterfaces.firstOrNull()) }

    fun refreshNetworkInterfaces(): HotspotNetworkInterface? {
        val fresh = getActiveNetworkInterfaces()
        detectedInterfaces = fresh
        val current = selectedInterface
        val resolved = when {
            fresh.isEmpty() -> null
            current == null -> fresh.first()
            !current.isHotspot && fresh.any { it.isHotspot } -> fresh.first { it.isHotspot }
            fresh.any { it.name == current.name && it.subnetPrefix == current.subnetPrefix } ->
                fresh.first { it.name == current.name && it.subnetPrefix == current.subnetPrefix }
            else -> fresh.first()
        }
        selectedInterface = resolved
        return resolved
    }

    var isLockVibrationEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("lock_vibration_enabled", true)) }
    var lockVibrationIntensity by remember { mutableFloatStateOf(sharedPrefs.getFloat("lock_vibration_intensity", 0.5f)) }
    var lastVibratePreviewTime by remember { mutableLongStateOf(0L) }
    var isShakeTorchEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("shake_torch_enabled", false)) }
    var isMasterFeaturesEnabled by remember { mutableStateOf(AccessibilityMasterState.isEnabled(context)) }
    var autoDisableOnAppsEnabled by remember { mutableStateOf(AccessibilityMasterState.isAutoDisableOnAppsEnabled(context)) }
    var autoDisablePackages by remember { mutableStateOf(AccessibilityMasterState.getAutoDisablePackages(context)) }
    var showAppPickerBottomSheet by remember { mutableStateOf(false) }
    var networkModePref by remember { mutableStateOf(NetworkToggleManager.getSavedMode(context)) }

    var isAccessibilityRunning by remember {
        mutableStateOf(VVPixelAccessibilityService.isServiceRunning || isAccessibilityServiceEnabled(context))
    }

    // Only activate the in-app accelerometer preview when Shake to Torch is enabled
    LaunchedEffect(isShakeTorchEnabled) {
        onShakeVisualizerActiveChanged(isShakeTorchEnabled)
    }

    LaunchedEffect(Unit) {
        if (sharedPrefs.getBoolean("shake_torch_enabled", false)) {
            ShakeTorchService.startService(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            scanJob?.cancel()
            onShakeVisualizerActiveChanged(false)
        }
    }

    // Listen for live SharedPreferences updates (e.g., 5G/LTE toggle completion)
    DisposableEffect(sharedPrefs) {
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == NetworkToggleManager.KEY_NETWORK_MODE) {
                networkModePref = NetworkToggleManager.getSavedMode(context)
            }
        }
        sharedPrefs.registerOnSharedPreferenceChangeListener(prefListener)
        onDispose {
            sharedPrefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        }
    }

    // Refresh states when returning to dashboard
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasWriteSettings = Settings.System.canWrite(context)
                isAccessibilityRunning = VVPixelAccessibilityService.isServiceRunning || isAccessibilityServiceEnabled(context)
                networkModePref = NetworkToggleManager.getSavedMode(context)

                val torchPref = sharedPrefs.getBoolean("shake_torch_enabled", false)
                isShakeTorchEnabled = torchPref
                if (torchPref && !ShakeTorchService.isServiceRunning) {
                    ShakeTorchService.startService(context)
                }

                isMasterFeaturesEnabled = AccessibilityMasterState.isEnabled(context)
                autoDisableOnAppsEnabled = AccessibilityMasterState.isAutoDisableOnAppsEnabled(context)
                autoDisablePackages = AccessibilityMasterState.getAutoDisablePackages(context)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                    hasDndPermission = nm?.isNotificationPolicyAccessGranted == true
                } else {
                    hasDndPermission = true
                }

                refreshNetworkInterfaces()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun requestPinWidget(providerClass: Class<*>, widgetName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val myProvider = ComponentName(context, providerClass)
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                val successIntent = Intent(context, providerClass)
                val successCallback = PendingIntent.getBroadcast(
                    context,
                    101,
                    successIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                appWidgetManager.requestPinAppWidget(myProvider, null, successCallback)
                Toast.makeText(context, "Requested homescreen placement for $widgetName!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Automatic pin not supported. Long-press home screen to add $widgetName manually.", Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(context, "Please add the widget from your homescreen manually.", Toast.LENGTH_LONG).show()
        }
    }

    val isA11yActive = isAccessibilityRunning && isMasterFeaturesEnabled
    val grantedPermissionsCount = listOf(isAccessibilityRunning, hasWriteSettings, hasDndPermission).count { it }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // ================= HERO LIVE STATUS OVERVIEW =================
        HeroStatusBanner(
            isAccessibilityActive = isA11yActive,
            isShakeEnabled = isShakeTorchEnabled,
            networkLabel = networkModePref.label,
            grantedPermissions = grantedPermissionsCount,
            totalPermissions = 3
        )

        // ================= SECTION 1: ACCESSIBILITY =================
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardSectionHeader(
                title = "Accessibility",
                badgeText = if (isA11yActive) "Active" else "Paused"
            )

            PixelEnhancerCard(
                title = "VV Pixel Features",
                subtitle = if (isA11yActive) {
                    "Active • Quick pause/kill-switch"
                } else if (!isAccessibilityRunning) {
                    "Disabled in System Settings • Tap to enable"
                } else {
                    "Paused • All features functionally inert"
                },
                icon = if (isA11yActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                highlightIcon = isA11yActive,
                rightElement = {
                    Switch(
                        checked = isA11yActive,
                        onCheckedChange = { checked ->
                            isMasterFeaturesEnabled = checked
                            AccessibilityMasterState.setEnabled(context, checked)
                            if (!checked) {
                                VVPixelAccessibilityService.disableCurrentService(context)
                                isAccessibilityRunning = VVPixelAccessibilityService.isServiceRunning || isAccessibilityServiceEnabled(context)
                            } else {
                                if (!isAccessibilityServiceEnabled(context)) {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            }
                            AccessibilityMasterTileService.requestRefresh(context)
                        },
                        modifier = Modifier.testTag("master_accessibility_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            )

            // Auto-Disable on Target Banking / Sensitive Apps Card
            Card(
                onClick = { showAppPickerBottomSheet = true },
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_disable_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Auto-Disable Apps",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto disable accessibility",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pause service when protected apps open",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Switch(
                            checked = autoDisableOnAppsEnabled,
                            onCheckedChange = { checked ->
                                autoDisableOnAppsEnabled = checked
                                AccessibilityMasterState.setAutoDisableOnAppsEnabled(context, checked)
                            },
                            modifier = Modifier.testTag("auto_disable_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }

                    FilledTonalButton(
                        onClick = { showAppPickerBottomSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("manage_target_apps_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Manage Target apps [${autoDisablePackages.size}]",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // ================= SECTION 2: GESTURES =================
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardSectionHeader(
                title = "Gestures",
                badgeText = if (isShakeTorchEnabled) "Batched Sensor" else null
            )

            PixelEnhancerCard(
                title = "Shake to Torch",
                subtitle = if (isShakeTorchEnabled) "Active • Sidewise shake while awake" else "Disabled • Shake to toggle flashlight",
                icon = Icons.Default.Lightbulb,
                highlightIcon = isShakeTorchEnabled,
                rightElement = {
                    Switch(
                        checked = isShakeTorchEnabled,
                        onCheckedChange = { enable ->
                            isShakeTorchEnabled = enable
                            sharedPrefs.edit().putBoolean("shake_torch_enabled", enable).apply()
                            if (enable) {
                                ShakeTorchService.startService(context)
                            } else {
                                ShakeTorchService.stopService(context)
                            }
                        },
                        modifier = Modifier.testTag("shake_to_torch_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            )

            AnimatedVisibility(
                visible = isShakeTorchEnabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ShakeForceVisualizerCard(
                    sharedPrefs = sharedPrefs,
                    sensorXProvider = { sensorXProvider?.invoke() ?: sensorX }
                )
            }
        }

        // ================= SECTION 3: HOTSPOT CLIENTS =================
        HotspotClientMonitorSection(
            detectedInterfaces = detectedInterfaces,
            selectedInterface = selectedInterface,
            onSelectInterface = { iface ->
                selectedInterface = iface
                detectedClients = emptyList()
                hasScannedInitially = false
            },
            isScanning = isScanningHotspot,
            scanProgress = scanProgress,
            hasScannedInitially = hasScannedInitially,
            detectedClients = detectedClients,
            onStartScan = {
                val targetIface = refreshNetworkInterfaces()
                if (targetIface == null) {
                    Toast.makeText(
                        context,
                        "No active hotspot or Wi-Fi network detected. Turn on Hotspot first.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    scanJob?.cancel()
                    isScanningHotspot = true
                    scanProgress = 0f
                    scanJob = coroutineScope.launch {
                        try {
                            val results = scanHotspotSubnet(
                                context = context,
                                targetInterface = targetIface,
                                onProgress = { current, total ->
                                    scanProgress = current.toFloat() / total.coerceAtLeast(1)
                                },
                                sharedPrefs = sharedPrefs
                            )
                            detectedClients = results
                            hasScannedInitially = true
                        } catch (_: CancellationException) {
                            // User stopped scan
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            isScanningHotspot = false
                            scanJob = null
                        }
                    }
                }
            },
            onStopScan = {
                scanJob?.cancel()
                scanJob = null
                isScanningHotspot = false
            },
            sharedPrefs = sharedPrefs,
            onClientsUpdated = { updated ->
                detectedClients = updated
            }
        )

        // ================= SECTION 4: WIDGETS =================
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardSectionHeader(
                title = "Widgets",
                badgeText = "Home Screen"
            )

            // Double Tap to Lock Card
            PixelEnhancerCard(
                title = "Double-Tap to Lock",
                subtitle = "Transparent tap area to lock screen",
                icon = Icons.Default.Lock,
                rightElement = {
                    AddWidgetButton(
                        testTag = "add_double_tap_widget_button",
                        onClick = { requestPinWidget(DoubleTapLockWidget::class.java, "Double-Tap to Lock") }
                    )
                }
            )

            // Lock Widget 1x1
            PixelEnhancerCard(
                title = "Lock Widget",
                subtitle = "One-tap homescreen lock button",
                icon = Icons.Default.Lock,
                rightElement = {
                    AddWidgetButton(
                        testTag = "add_lock_widget_button",
                        onClick = { requestPinWidget(LockWidget2x1::class.java, "Lock Device") }
                    )
                }
            )

            // Subtle Vibration Lock with Slider
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Subtle Vibration Lock",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Haptic pulse when lock or switcher triggers fire",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isLockVibrationEnabled,
                            onCheckedChange = { enable ->
                                isLockVibrationEnabled = enable
                                sharedPrefs.edit().putBoolean("lock_vibration_enabled", enable).apply()
                                if (enable) {
                                    previewLockVibration(context, lockVibrationIntensity)
                                }
                            },
                            modifier = Modifier.testTag("vibration_lock_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }

                    AnimatedVisibility(visible = isLockVibrationEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp, start = 4.dp, end = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Vibration Intensity",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = when {
                                            lockVibrationIntensity < 0.35f -> "Mild"
                                            lockVibrationIntensity < 0.7f -> "Medium"
                                            else -> "Strong"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Slider(
                                value = lockVibrationIntensity,
                                onValueChange = { newValue ->
                                    lockVibrationIntensity = newValue
                                    sharedPrefs.edit().putFloat("lock_vibration_intensity", newValue).apply()
                                    val now = SystemClock.uptimeMillis()
                                    if (now - lastVibratePreviewTime >= 100L) {
                                        lastVibratePreviewTime = now
                                        previewLockVibration(context, newValue)
                                    }
                                },
                                onValueChangeFinished = {
                                    previewLockVibration(context, lockVibrationIntensity)
                                },
                                valueRange = 0.1f..1.0f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vibration_intensity_slider")
                            )
                        }
                    }
                }
            }

            // Calculator Widget
            PixelEnhancerCard(
                title = "Calculator Widget",
                subtitle = "Persistent homescreen pocket calculator",
                iconPainter = painterResource(id = R.drawable.ic_calculator),
                rightElement = {
                    AddWidgetButton(
                        testTag = "add_calculator_widget_button",
                        onClick = { requestPinWidget(CalculatorWidget::class.java, "Pocket Calculator") }
                    )
                }
            )

            // Ringer Mode Widget
            PixelEnhancerCard(
                title = "Ringer Mode Widget",
                subtitle = "One-tap Sound, Vibrate & Mute switcher",
                iconPainter = painterResource(id = R.drawable.ic_unmute),
                rightElement = {
                    AddWidgetButton(
                        testTag = "add_ringer_mode_widget_button",
                        onClick = { requestPinWidget(RingerToggleWidget::class.java, "Ringer Mode Widget") }
                    )
                }
            )

            // 5G / LTE Network Switch Widget & Pinned Shortcut Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (networkModePref == NetworkToggleManager.NetworkMode.FIVE_G) {
                                        R.drawable.ic_network_5g
                                    } else {
                                        R.drawable.ic_network_lte
                                    }
                                ),
                                contentDescription = "5G or LTE Network Mode",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "5G / LTE Network Switch",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Active data SIM • 1x1 live icon (${networkModePref.label})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = networkModePref.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val intent = NetworkToggleManager.prepareToggleAndBuildLaunchIntent(
                                    context,
                                    NetworkToggleManager.TargetMode.AUTO_TOGGLE
                                )
                                context.startActivity(intent)
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("network_toggle_now_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (networkModePref == NetworkToggleManager.NetworkMode.FIVE_G) {
                                    "Switch to LTE"
                                } else {
                                    "Switch to 5G"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalButton(
                            onClick = { NetworkToggleManager.pinHomeShortcut(context) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pin_network_shortcut_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Shortcut", style = MaterialTheme.typography.labelLarge)
                        }

                        FilledTonalButton(
                            onClick = { requestPinWidget(NetworkModeWidget::class.java, "1x1 5G/LTE Toggle") },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_network_widget_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("1x1 Widget", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // ================= SUB-SECTION: MINIMALIST CLOCK PLAYGROUND =================
            ClockPlaygroundCard(
                onPinClock = { clazz, name -> requestPinWidget(clazz, name) }
            )
        }

        // ================= SECTION 5: QUICK SETTINGS TILES (ABOVE CORE PERMISSIONS) =================
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardSectionHeader(
                title = "Quick Settings Tiles",
                badgeText = "6 Tiles"
            )

            // 2-Column Material You Expressive QS Tile Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickSettingsTileCard(
                    title = "VV Features tile",
                    subtitle = "Quick toggle to kill the accessibility",
                    iconPainter = painterResource(id = R.drawable.ic_a11y_tile),
                    isHighlighted = isA11yActive,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                QuickSettingsTileCard(
                    title = "Ringer Mode Tile",
                    subtitle = "Cycle Sound, Vibrate & Silent",
                    iconPainter = painterResource(id = R.drawable.ic_unmute),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickSettingsTileCard(
                    title = "Adaptive Brightness",
                    subtitle = "Toggle auto screen brightness",
                    iconPainter = painterResource(id = R.drawable.ic_brightness_auto),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                QuickSettingsTileCard(
                    title = "Volume QS Tile",
                    subtitle = "Quick media & ring volume slider",
                    iconPainter = painterResource(id = R.drawable.ic_volume_equalizer),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickSettingsTileCard(
                    title = "Caffeinate Tile",
                    subtitle = "Keep screen awake",
                    iconPainter = painterResource(id = R.drawable.ic_coffee),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                QuickSettingsTileCard(
                    title = "5G / LTE Tile",
                    subtitle = "Switch active SIM (${networkModePref.label})",
                    iconPainter = painterResource(
                        id = if (networkModePref == NetworkToggleManager.NetworkMode.FIVE_G) {
                            R.drawable.ic_network_5g
                        } else {
                            R.drawable.ic_network_lte
                        }
                    ),
                    isHighlighted = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // ================= SECTION 6: CORE SETUP PERMISSIONS =================
        var showPermissionsCenter by remember { mutableStateOf(false) }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("core_permissions_card"),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showPermissionsCenter = !showPermissionsCenter }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Core Setup Permissions",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Core Setup Permissions",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$grantedPermissionsCount of 3 system permissions ready",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { showPermissionsCenter = !showPermissionsCenter },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("expand_permissions_button")
                    ) {
                        Icon(
                            imageVector = if (showPermissionsCenter) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Expand Permissions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AnimatedVisibility(visible = showPermissionsCenter) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        PermissionItem(
                            title = "Accessibility Service",
                            description = "Enables lock widgets, double-tap lock, auto-pause, and 5G/LTE switching.",
                            isGranted = isAccessibilityRunning,
                            onRequestGrant = {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }
                        )

                        PermissionItem(
                            title = "System Settings Writer",
                            description = "Required for Adaptive Brightness and Caffeinate screen timeout.",
                            isGranted = hasWriteSettings,
                            onRequestGrant = {
                                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }
                        )

                        PermissionItem(
                            title = "Mute Mode (DND) Access",
                            description = "Required to switch the device into silent mute mode.",
                            isGranted = hasDndPermission,
                            onRequestGrant = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                } else {
                                    Toast.makeText(context, "Mute mode is fully supported.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }

        // Author subtle watermark
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp, top = 4.dp, bottom = 12.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = " - V_Vighnesh😉",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            )
        }

        if (showAppPickerBottomSheet) {
            AppPickerBottomSheet(
                initialSelectedPackages = autoDisablePackages,
                onDismiss = { showAppPickerBottomSheet = false },
                onSaveSelection = { updatedSet ->
                    autoDisablePackages = updatedSet
                    AccessibilityMasterState.setAutoDisablePackages(context, updatedSet)
                }
            )
        }
    }
}

@Composable
private fun HeroStatusBanner(
    isAccessibilityActive: Boolean,
    isShakeEnabled: Boolean,
    networkLabel: String,
    grantedPermissions: Int,
    totalPermissions: Int
) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        )
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(gradient)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                shape = RoundedCornerShape(26.dp)
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "System Pulse",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "$grantedPermissions/$totalPermissions Setup",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    label = "Assist",
                    value = if (isAccessibilityActive) "On" else "Off",
                    isActive = isAccessibilityActive,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    label = "Torch",
                    value = if (isShakeEnabled) "Ready" else "Off",
                    isActive = isShakeEnabled,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    label = "Radio",
                    value = networkLabel,
                    isActive = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    value: String,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        )
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ShakeForceVisualizerCard(
    sharedPrefs: SharedPreferences,
    sensorXProvider: () -> Float
) {
    var shakeThreshold by remember { mutableFloatStateOf(sharedPrefs.getFloat("shake_torch_threshold", 12.0f)) }
    val currentX = sensorXProvider()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Live Lateral Force Vector",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                val widthPercentage = (abs(currentX) / 20.0f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(widthPercentage)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (abs(currentX) > shakeThreshold) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondary
                        )
                )
            }

            Text(
                text = "Sensitivity Threshold: ${String.format("%.1f m/s²", shakeThreshold)}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Slider(
                value = shakeThreshold,
                onValueChange = { newValue ->
                    shakeThreshold = newValue
                    sharedPrefs.edit().putFloat("shake_torch_threshold", newValue).apply()
                },
                valueRange = 8.0f..22.0f,
                steps = 14
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Current: ${String.format("%.2f m/s²", currentX)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Trigger: ${String.format("%.1f m/s²", shakeThreshold)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ClockPlaygroundCard(
    onPinClock: (Class<*>, String) -> Unit
) {
    val context = LocalContext.current
    var forceDarkPreview by remember { mutableStateOf(true) }
    val dynamicAlarmText = remember { mutableStateOf("Sleep Well") }
    val minuteTimestamp = rememberMinuteTimestamp()

    LaunchedEffect(Unit) {
        dynamicAlarmText.value = AlarmFetcher.getEarliestAlarm(context, "Sleep Well")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Minimalist Clock Widgets",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Adaptive doodle & glass home clocks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = { forceDarkPreview = !forceDarkPreview },
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Icon(
                        imageVector = if (forceDarkPreview) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = "Toggle Preview Theme",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (forceDarkPreview) "Dark" else "Light",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            ClockPreviewItemRow(
                title = "1. Cozy Sleepy Face",
                onAdd = { onPinClock(DoodleFaceClockWidget::class.java, "Cozy Face Clock") }
            ) {
                CozyFacePreview(alarmTime = dynamicAlarmText.value, forceDark = forceDarkPreview, timestampMs = minuteTimestamp)
            }

            ClockPreviewItemRow(
                title = "2. Cute Blob Peek-a-boo",
                onAdd = { onPinClock(BlobMonsterClockWidget::class.java, "Blob Monster Clock") }
            ) {
                BlobMonsterPreview(alarmTime = dynamicAlarmText.value, forceDark = forceDarkPreview, timestampMs = minuteTimestamp)
            }

            ClockPreviewItemRow(
                title = "3. Nothing LED Dot Grid",
                onAdd = { onPinClock(NothingPixelClockWidget::class.java, "Nothing LED Clock") }
            ) {
                NothingPixelPreview(alarmTime = dynamicAlarmText.value, forceDark = forceDarkPreview, timestampMs = minuteTimestamp)
            }

            ClockPreviewItemRow(
                title = "4. iOS Liquid Glass",
                onAdd = { onPinClock(LiquidGlassClockWidget::class.java, "iOS Liquid Glass Clock") }
            ) {
                LiquidGlassPreview(alarmTime = dynamicAlarmText.value, forceDark = forceDarkPreview, timestampMs = minuteTimestamp)
            }
        }
    }
}

@Composable
private fun ClockPreviewItemRow(
    title: String,
    onAdd: () -> Unit,
    previewContent: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            FilledTonalButton(
                onClick = onAdd,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 34.dp)
            ) {
                Text("Add", style = MaterialTheme.typography.labelMedium)
            }
        }
        previewContent()
    }
}

@Composable
private fun AddWidgetButton(
    testTag: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag(testTag)
    ) {
        Text("Add", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun PixelEnhancerCard(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    highlightIcon: Boolean = false,
    rightElement: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (highlightIcon) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                val tintColor = if (highlightIcon) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
                if (iconPainter != null) {
                    Icon(
                        painter = iconPainter,
                        contentDescription = null,
                        tint = tintColor,
                        modifier = Modifier.size(22.dp)
                    )
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tintColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            rightElement()
        }
    }
}

@Composable
private fun QuickSettingsTileCard(
    title: String,
    subtitle: String,
    iconPainter: Painter,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false
) {
    Card(
        modifier = modifier.heightIn(min = 112.dp),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isHighlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighlighted) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isHighlighted) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.secondaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = iconPainter,
                    contentDescription = title,
                    tint = if (isHighlighted) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PermissionItem(
    title: String,
    description: String,
    isGranted: Boolean,
    actionLabel: String = "Grant",
    onRequestGrant: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isGranted) Icons.Default.Check else Icons.Default.Warning,
                    contentDescription = if (isGranted) "Granted" else "Required",
                    tint = if (isGranted) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Button(
            onClick = onRequestGrant,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isGranted) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                contentColor = if (isGranted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.heightIn(min = 40.dp)
        ) {
            Text(if (isGranted) "Granted" else actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}
