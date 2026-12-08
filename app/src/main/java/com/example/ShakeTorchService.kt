package com.example

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat

class ShakeTorchService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private lateinit var cameraManager: CameraManager
    private var cameraId: String? = null
    private lateinit var prefs: SharedPreferences

    // Dedicated low-priority background thread for sensor callbacks (keeps Main thread idle)
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    // Cached preferences to avoid SharedPreferences lookups on every accelerometer sample
    @Volatile
    private var cachedShakeThreshold = 12.0f

    @Volatile
    private var cachedShakeEnabled = true

    // Torch State
    @Volatile
    private var isTorchOn = false

    // Registration flag to prevent duplicate sensor registrations
    @Volatile
    private var isSensorRegistered = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
        when (key) {
            "shake_torch_threshold" -> cachedShakeThreshold = sp.getFloat("shake_torch_threshold", 12.0f)
            "shake_torch_enabled" -> {
                cachedShakeEnabled = sp.getBoolean("shake_torch_enabled", false)
                if (!cachedShakeEnabled) {
                    stopSelf()
                }
            }
        }
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> registerSensor()
                Intent.ACTION_SCREEN_OFF -> unregisterSensor()
            }
        }
    }

    private val ringerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            context?.let {
                RingerToggleWidget.updateAllWidgetsAndTile(it)
            }
        }
    }

    private fun registerSensor() {
        if (isSensorRegistered) return
        val sensor = accelerometer ?: return
        val handler = sensorHandler
        // Hardware FIFO batching: 20Hz sampling with 100ms batch latency reduces AP wakeups significantly
        val registered = if (handler != null) {
            sensorManager.registerListener(this, sensor, SENSOR_SAMPLING_PERIOD_US, SENSOR_MAX_LATENCY_US, handler)
        } else {
            sensorManager.registerListener(this, sensor, SENSOR_SAMPLING_PERIOD_US, SENSOR_MAX_LATENCY_US)
        }
        isSensorRegistered = registered
        Log.d(TAG, "Batched background shake listener registered=$registered")
    }

    private fun unregisterSensor() {
        if (isSensorRegistered) {
            sensorManager.unregisterListener(this)
            isSensorRegistered = false
            shakeState = 0
            Log.d(TAG, "Shake listener unregistered (Screen OFF)")
        }
    }

    // Shake State Machine for Lateral Oscillation (sidewise Right -> Left -> Right)
    private val WINDOW_SIZE = 450L
    private val COOLDOWN_TIME = 1000L

    private var shakeState = 0
    private var lastStateTime = 0L
    private var lastTriggerTime = 0L

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            super.onTorchModeChanged(id, enabled)
            if (id == cameraId) {
                isTorchOn = enabled
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "ShakeTorchService Created")

        prefs = getSharedPreferences("com.example.vvpixel.SETTINGS", Context.MODE_PRIVATE)
        cachedShakeThreshold = prefs.getFloat("shake_torch_threshold", 12.0f)
        cachedShakeEnabled = prefs.getBoolean("shake_torch_enabled", false)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)

        sensorThread = HandlerThread("VVShakeSensorThread", Process.THREAD_PRIORITY_BACKGROUND).apply {
            start()
        }
        sensorHandler = Handler(sensorThread!!.looper)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager

        try {
            cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: cameraManager.cameraIdList.getOrNull(0)

            cameraId?.let {
                cameraManager.registerTorchCallback(torchCallback, sensorHandler)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize CameraManager flashlight", e)
        }

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("Listening while screen is on"))
        isServiceRunning = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenStateReceiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(screenStateReceiver, filter)
        }

        val ringerFilter = IntentFilter(android.media.AudioManager.RINGER_MODE_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(ringerReceiver, ringerFilter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(ringerReceiver, ringerFilter)
        }

        // Only register accelerometer immediately if the screen is currently awake
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager == null || powerManager.isInteractive) {
            registerSensor()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.edit().putBoolean("shake_torch_enabled", false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!prefs.getBoolean("shake_torch_enabled", false)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "ShakeTorchService Destroyed")
        try {
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(ringerReceiver)
        } catch (_: Exception) {
        }
        unregisterSensor()
        try {
            cameraId?.let {
                cameraManager.unregisterTorchCallback(torchCallback)
            }
        } catch (_: Exception) {
        }
        sensorHandler?.removeCallbacksAndMessages(null)
        sensorThread?.quitSafely()
        sensorThread = null
        sensorHandler = null
        isServiceRunning = false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val currentTime = android.os.SystemClock.elapsedRealtime()
        if (currentTime - lastTriggerTime < COOLDOWN_TIME) {
            return
        }

        val x = event.values[0]
        val currentThreshold = cachedShakeThreshold

        // Fast-path exit when resting to minimize CPU cycles
        if (shakeState == 0 && kotlin.math.abs(x) < currentThreshold) {
            return
        }

        when (shakeState) {
            0 -> {
                if (x > currentThreshold) {
                    shakeState = 1
                    lastStateTime = currentTime
                } else if (x < -currentThreshold) {
                    shakeState = 10
                    lastStateTime = currentTime
                }
            }
            1 -> {
                if (currentTime - lastStateTime > WINDOW_SIZE) {
                    shakeState = 0
                } else if (x < -currentThreshold) {
                    shakeState = 2
                    lastStateTime = currentTime
                }
            }
            2 -> {
                if (currentTime - lastStateTime > WINDOW_SIZE) {
                    shakeState = 0
                } else if (x > currentThreshold) {
                    triggerTorchToggle()
                    shakeState = 0
                    lastTriggerTime = currentTime
                }
            }
            10 -> {
                if (currentTime - lastStateTime > WINDOW_SIZE) {
                    shakeState = 0
                } else if (x > currentThreshold) {
                    shakeState = 11
                    lastStateTime = currentTime
                }
            }
            11 -> {
                if (currentTime - lastStateTime > WINDOW_SIZE) {
                    shakeState = 0
                } else if (x < -currentThreshold) {
                    triggerTorchToggle()
                    shakeState = 0
                    lastTriggerTime = currentTime
                }
            }
        }
    }

    private fun triggerTorchToggle() {
        val id = cameraId ?: return
        if (!cachedShakeEnabled) return

        try {
            val nextState = !isTorchOn
            cameraManager.setTorchMode(id, nextState)
            isTorchOn = nextState
            vibrateFeedback()
            Log.d(TAG, "Torch toggled to: $isTorchOn")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle torch mode", e)
        }
    }

    private fun vibrateFeedback() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vibratorManager.defaultVibrator.vibrate(
                    VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vibrator.vibrate(80)
            }
        } catch (_: Exception) {
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Shake to Torch Service",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_SECRET
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(content: String): Notification {
        val stopIntent = Intent(this, ShakeTorchService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("VV Pixel — Shake to Torch")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Disable", stopPendingIntent)
            .build()
    }

    companion object {
        private const val TAG = "ShakeTorchService"
        private const val CHANNEL_ID = "ShakeTorchServiceChannel"
        private const val NOTIFICATION_ID = 1001
        private const val SENSOR_SAMPLING_PERIOD_US = 50_000 // 20Hz
        private const val SENSOR_MAX_LATENCY_US = 100_000    // 100ms hardware FIFO batching

        const val ACTION_STOP = "com.example.vvpixel.ACTION_STOP"

        @Volatile
        var isServiceRunning = false

        fun isEnabledInPrefs(context: Context): Boolean {
            val prefs = context.getSharedPreferences("com.example.vvpixel.SETTINGS", Context.MODE_PRIVATE)
            return prefs.getBoolean("shake_torch_enabled", false)
        }

        fun startService(context: Context) {
            try {
                val intent = Intent(context, ShakeTorchService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start ShakeTorchService", e)
            }
        }

        fun stopService(context: Context) {
            try {
                val intent = Intent(context, ShakeTorchService::class.java)
                context.stopService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop ShakeTorchService", e)
            }
        }

        fun startServiceIfEnabled(context: Context) {
            if (isEnabledInPrefs(context)) {
                startService(context)
            }
        }
    }
}
