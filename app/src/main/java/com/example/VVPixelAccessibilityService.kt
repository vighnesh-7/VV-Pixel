package com.example

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo

class VVPixelAccessibilityService : AccessibilityService() {

    private var isRegistered = false
    private var lastHomeClickTime = 0L
    private lateinit var prefs: SharedPreferences

    // In-memory cached preferences to eliminate disk/SharedPreferences hits on every event
    @Volatile
    private var cachedMasterEnabled = true
    @Volatile
    private var cachedAutoDisableEnabled = true
    @Volatile
    private var cachedAutoDisablePackages: Set<String> = emptySet()
    @Volatile
    private var cachedDoubleTapEnabled = true
    @Volatile
    private var cachedVibrationEnabled = true
    @Volatile
    private var cachedVibrationIntensity = 0.5f
    @Volatile
    private var isNetworkAutomationMode = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val disarmServiceInfoRunnable = Runnable {
        applyServiceEventProfile(networkAutomationActive = false)
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        refreshCachedPrefs()
        if (!isNetworkAutomationMode) {
            applyServiceEventProfile(networkAutomationActive = false)
        }
    }

    private fun refreshCachedPrefs() {
        cachedMasterEnabled = AccessibilityMasterState.isEnabled(this)
        cachedAutoDisableEnabled = AccessibilityMasterState.isAutoDisableOnAppsEnabled(this)
        cachedAutoDisablePackages = AccessibilityMasterState.getAutoDisablePackages(this)
        cachedDoubleTapEnabled = prefs.getBoolean("double_tap_to_lock_enabled", true)
        cachedVibrationEnabled = prefs.getBoolean("lock_vibration_enabled", true)
        cachedVibrationIntensity = prefs.getFloat("lock_vibration_intensity", 0.5f)
    }

    /**
     * Dynamically tightens AccessibilityServiceInfo eventTypes and packageNames so Android
     * only wakes this service when genuinely needed (zero TYPE_WINDOW_CONTENT_CHANGED while idle).
     */
    private fun applyServiceEventProfile(networkAutomationActive: Boolean) {
        isNetworkAutomationMode = networkAutomationActive
        val info = serviceInfo ?: AccessibilityServiceInfo()

        if (networkAutomationActive) {
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            info.packageNames = SETTINGS_PACKAGES
            info.notificationTimeout = 50L
            info.flags = AccessibilityServiceInfo.DEFAULT
        } else {
            var idleEvents = 0
            if (cachedMasterEnabled && cachedAutoDisableEnabled && cachedAutoDisablePackages.isNotEmpty()) {
                idleEvents = idleEvents or AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            }
            if (cachedMasterEnabled && cachedDoubleTapEnabled) {
                idleEvents = idleEvents or AccessibilityEvent.TYPE_VIEW_CLICKED
            }
            info.eventTypes = idleEvents
            info.packageNames = null
            info.notificationTimeout = 100L
            info.flags = AccessibilityServiceInfo.DEFAULT
        }
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC

        try {
            serviceInfo = info
        } catch (e: Exception) {
            Log.w(TAG, "Unable to dynamically update AccessibilityServiceInfo", e)
        }
    }

    fun setNetworkAutomationMode(active: Boolean) {
        mainHandler.post {
            mainHandler.removeCallbacks(disarmServiceInfoRunnable)
            applyServiceEventProfile(networkAutomationActive = active)
            if (active) {
                mainHandler.postDelayed(disarmServiceInfoRunnable, 8_500L)
            }
        }
    }

    private fun triggerFeedback() {
        try {
            if (!cachedVibrationEnabled) return
            val intensity = cachedVibrationIntensity
            val duration = (10 + (intensity * 40)).toLong()
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.let {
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
        } catch (e: Exception) {
            Log.e(TAG, "Error triggering lock vibration feedback", e)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!cachedMasterEnabled) return
            if (intent?.action == ACTION_LOCK) {
                triggerFeedback()
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
        }
    }

    private val ringerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!cachedMasterEnabled) return
            context?.let {
                RingerToggleWidget.updateAllWidgetsAndTile(it)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "VV Pixel Accessibility Service Connected.")
        instance = this
        isServiceRunning = true

        prefs = getSharedPreferences("com.example.vvpixel.SETTINGS", Context.MODE_PRIVATE)
        refreshCachedPrefs()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        applyServiceEventProfile(networkAutomationActive = NetworkToggleManager.getActiveSessionSnapshot() != null)

        val filter = IntentFilter(ACTION_LOCK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        isRegistered = true

        val ringerFilter = IntentFilter(android.media.AudioManager.RINGER_MODE_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(ringerReceiver, ringerFilter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(ringerReceiver, ringerFilter)
        }

        AccessibilityMasterTileService.requestRefresh(this)
        ShakeTorchService.startServiceIfEnabled(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!cachedMasterEnabled) return
        val evt = event ?: return
        val eventType = evt.eventType

        // 0. Armed 5G / LTE Network Preference Automation
        val networkSession = NetworkToggleManager.getActiveSessionSnapshot()
        if (networkSession != null &&
            (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        ) {
            val eventPkg = evt.packageName?.toString() ?: ""
            if (isSettingsPackage(eventPkg)) {
                NetworkToggleManager.markEnteredSettings()
                handleNetworkToggleAutomation(networkSession)
                return
            } else if (networkSession.enteredSettings &&
                eventPkg.isNotBlank() &&
                !eventPkg.contains("systemui") &&
                eventPkg != this.packageName
            ) {
                NetworkToggleManager.disarmSession()
            }
        }

        // 1. Auto-disable trigger for selected sensitive/banking apps
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && cachedAutoDisableEnabled) {
            val targets = cachedAutoDisablePackages
            if (targets.isNotEmpty()) {
                val packageName = evt.packageName?.toString() ?: return
                if (packageName.isNotBlank() &&
                    packageName != this.packageName &&
                    targets.contains(packageName)
                ) {
                    Log.d(TAG, "Selected target app opened: $packageName -> Triggering auto disableSelf()")
                    disableCurrentService(this)
                    return
                }
            }
        }

        // 2. Double tap home/launcher area to lock screen
        if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && cachedDoubleTapEnabled) {
            val pkg = evt.packageName?.toString() ?: return
            if (pkg.contains("launcher") || pkg.contains("nexuslauncher")) {
                val className = evt.className?.toString() ?: ""
                if (className.contains("Workspace") || className.contains("CellLayout") ||
                    className.contains("DragLayer") || className.contains("Launcher") ||
                    className.contains("NoClickThroughLayout")
                ) {
                    val currentTime = SystemClock.elapsedRealtime()
                    val diff = currentTime - lastHomeClickTime
                    if (diff in 80..400) {
                        triggerFeedback()
                        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                    }
                    lastHomeClickTime = currentTime
                }
            }
        }
    }

    private fun isSettingsPackage(pkg: String): Boolean {
        return pkg == "com.android.settings" ||
            pkg == "com.google.android.settings" ||
            pkg == "com.android.phone"
    }

    private fun handleNetworkToggleAutomation(session: NetworkToggleManager.SessionSnapshot) {
        val root = rootInActiveWindow ?: return
        val now = SystemClock.elapsedRealtime()

        val dialogOptions = findNetworkDialogOptions(root)
        if (dialogOptions.fiveGNode != null && dialogOptions.lteNode != null) {
            NetworkToggleManager.advanceToDialogStep()
            performDialogSelection(dialogOptions, session.targetMode)
            return
        }

        if (session.step == NetworkToggleManager.AutomationStep.WAIT_SETTINGS_LIST) {
            if (now - session.lastClickAtElapsed < 400L) return

            val prefRowNode = findPreferredNetworkRow(root)
            if (prefRowNode != null) {
                val clickable = findClickableAncestor(prefRowNode) ?: prefRowNode
                val clicked = clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (clicked) {
                    NetworkToggleManager.advanceToDialogStep()
                }
                return
            }

            if (session.scrollAttempts < 6 && (now - session.lastScrollAtElapsed) >= 350L) {
                val scrollable = findScrollableNode(root)
                if (scrollable != null) {
                    scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    NetworkToggleManager.recordScrollAttempt()
                }
            }
        }
    }

    private data class NetworkOptionNode(
        val clickableNode: AccessibilityNodeInfo,
        val isChecked: Boolean
    )

    private data class NetworkDialogOptions(
        val fiveGNode: NetworkOptionNode?,
        val lteNode: NetworkOptionNode?
    )

    private fun performDialogSelection(
        options: NetworkDialogOptions,
        targetMode: NetworkToggleManager.TargetMode
    ) {
        val fiveG = options.fiveGNode ?: return
        val lte = options.lteNode ?: return

        val chosenMode: NetworkToggleManager.NetworkMode
        val nodeToClick: AccessibilityNodeInfo

        when (targetMode) {
            NetworkToggleManager.TargetMode.FORCE_5G -> {
                chosenMode = NetworkToggleManager.NetworkMode.FIVE_G
                nodeToClick = fiveG.clickableNode
            }
            NetworkToggleManager.TargetMode.FORCE_LTE -> {
                chosenMode = NetworkToggleManager.NetworkMode.LTE
                nodeToClick = lte.clickableNode
            }
            NetworkToggleManager.TargetMode.AUTO_TOGGLE -> {
                if (fiveG.isChecked) {
                    chosenMode = NetworkToggleManager.NetworkMode.LTE
                    nodeToClick = lte.clickableNode
                } else if (lte.isChecked) {
                    chosenMode = NetworkToggleManager.NetworkMode.FIVE_G
                    nodeToClick = fiveG.clickableNode
                } else {
                    val saved = NetworkToggleManager.getSavedMode(this)
                    if (saved == NetworkToggleManager.NetworkMode.FIVE_G) {
                        chosenMode = NetworkToggleManager.NetworkMode.LTE
                        nodeToClick = lte.clickableNode
                    } else {
                        chosenMode = NetworkToggleManager.NetworkMode.FIVE_G
                        nodeToClick = fiveG.clickableNode
                    }
                }
            }
        }

        NetworkToggleManager.disarmSession()
        val clicked = nodeToClick.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        if (clicked) {
            NetworkToggleManager.confirmModeAndSyncUi(this, chosenMode)
            scheduleSafeReturnBack()
        }
    }

    private fun scheduleSafeReturnBack() {
        mainHandler.postDelayed({
            try {
                val activeRoot = rootInActiveWindow
                val pkg = activeRoot?.packageName?.toString() ?: ""
                if (!isSettingsPackage(pkg)) return@postDelayed

                val stillInDialog = activeRoot != null &&
                    findNetworkDialogOptions(activeRoot).let { it.fiveGNode != null && it.lteNode != null }

                performGlobalAction(GLOBAL_ACTION_BACK)
                if (stillInDialog) {
                    mainHandler.postDelayed({
                        val afterPkg = rootInActiveWindow?.packageName?.toString() ?: ""
                        if (isSettingsPackage(afterPkg)) {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                        }
                    }, 280L)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error navigating back after network switch", e)
            }
        }, 420L)
    }

    private fun findPreferredNetworkRow(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val allNodes = collectNodes(root)
        for (node in allNodes) {
            val text = node.text?.toString()?.trim() ?: continue
            if (text.equals("Preferred network type", ignoreCase = true) ||
                text.contains("Preferred network type", ignoreCase = true) ||
                text.equals("Preferred network", ignoreCase = true)
            ) {
                return node
            }
        }
        return null
    }

    private fun findNetworkDialogOptions(root: AccessibilityNodeInfo): NetworkDialogOptions {
        val allNodes = collectNodes(root)
        var fiveG: NetworkOptionNode? = null
        var lte: NetworkOptionNode? = null

        for (node in allNodes) {
            val rawText = node.text?.toString()?.trim() ?: continue
            if (rawText.isEmpty() || rawText.length > 48) continue
            val lower = rawText.lowercase()
            if (lower.contains("preferred")) continue

            val is5g = lower == "5g" ||
                lower.startsWith("5g ") ||
                lower.startsWith("5g(") ||
                lower.contains("5g (recommended)") ||
                (lower.contains("5g") && !lower.contains("turn off"))

            val isLte = !is5g && (
                lower == "lte" ||
                    lower.startsWith("lte ") ||
                    lower.startsWith("lte(") ||
                    lower.startsWith("lte/") ||
                    lower == "4g" ||
                    lower.startsWith("4g ") ||
                    lower.contains("4g (recommended)") ||
                    lower.contains("lte (recommended)")
                )

            if (is5g && fiveG == null) {
                val clickable = findClickableAncestor(node) ?: node
                val checked = isRowChecked(node, clickable)
                fiveG = NetworkOptionNode(clickable, checked)
            } else if (isLte && lte == null) {
                val clickable = findClickableAncestor(node) ?: node
                val checked = isRowChecked(node, clickable)
                lte = NetworkOptionNode(clickable, checked)
            }
        }
        return NetworkDialogOptions(fiveG, lte)
    }

    private fun isRowChecked(
        labelNode: AccessibilityNodeInfo,
        rowContainer: AccessibilityNodeInfo
    ): Boolean {
        @Suppress("DEPRECATION")
        if (labelNode.isChecked || rowContainer.isChecked) return true
        val rowChildren = collectNodes(rowContainer)
        @Suppress("DEPRECATION")
        return rowChildren.any { it.isChecked }
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun findScrollableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val allNodes = collectNodes(root)
        return allNodes.firstOrNull { it.isScrollable }
    }

    private fun collectNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>(64)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && result.size < 300) {
            val node = queue.removeFirst()
            result.add(node)
            val count = node.childCount
            for (i in 0 until count) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
            }
        }
        return result
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "VV Pixel Accessibility Service Destroyed.")
        mainHandler.removeCallbacksAndMessages(null)
        NetworkToggleManager.disarmSession()
        if (::prefs.isInitialized) {
            try {
                prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
            } catch (_: Exception) {
            }
        }
        instance = null
        if (isRegistered) {
            try { unregisterReceiver(receiver) } catch (_: Exception) {}
            try { unregisterReceiver(ringerReceiver) } catch (_: Exception) {}
            isRegistered = false
        }
        isServiceRunning = false
        AccessibilityMasterTileService.requestRefresh(this)
    }

    companion object {
        private const val TAG = "VVPixelAccessService"
        const val ACTION_LOCK = "com.example.vvpixel.ACTION_LOCK"
        private val SETTINGS_PACKAGES = arrayOf(
            "com.android.settings",
            "com.google.android.settings",
            "com.android.phone"
        )

        @Volatile
        var isServiceRunning = false

        @Volatile
        var instance: VVPixelAccessibilityService? = null

        fun setNetworkAutomationActive(active: Boolean) {
            instance?.setNetworkAutomationMode(active)
        }

        fun disableCurrentService(context: Context): Boolean {
            val currentInstance = instance
            if (currentInstance != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    currentInstance.disableSelf()
                    isServiceRunning = false
                    instance = null
                    AccessibilityMasterTileService.requestRefresh(context)
                    return true
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to call disableSelf()", e)
                }
            }
            return false
        }

        fun isServiceEnabledInSystem(context: Context): Boolean {
            if (isServiceRunning && instance != null) return true

            try {
                val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
                val runningServices = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                if (runningServices != null) {
                    for (info in runningServices) {
                        val serviceInfo = info.resolveInfo?.serviceInfo
                        if (serviceInfo != null && serviceInfo.packageName == context.packageName &&
                            (serviceInfo.name == VVPixelAccessibilityService::class.java.name || serviceInfo.name.endsWith("VVPixelAccessibilityService"))
                        ) {
                            return true
                        }
                    }
                }

                val expectedComponentName = ComponentName(context, VVPixelAccessibilityService::class.java).flattenToString()
                val expectedShortName = "${context.packageName}/.${VVPixelAccessibilityService::class.java.simpleName}"
                val expectedFullName = "${context.packageName}/${VVPixelAccessibilityService::class.java.name}"

                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: ""

                val colonSplitter = TextUtils.SimpleStringSplitter(':')
                colonSplitter.setString(enabledServices)
                while (colonSplitter.hasNext()) {
                    val componentNameString = colonSplitter.next()
                    if (componentNameString.equals(expectedComponentName, ignoreCase = true) ||
                        componentNameString.equals(expectedShortName, ignoreCase = true) ||
                        componentNameString.equals(expectedFullName, ignoreCase = true)
                    ) {
                        return true
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error checking accessibility status", e)
            }

            return false
        }
    }
}
