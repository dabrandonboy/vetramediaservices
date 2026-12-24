package com.nightstand.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import com.nightstand.launcher.core.GuardLoop
import com.nightstand.launcher.core.Place
import com.nightstand.launcher.core.PlugAddress
import com.nightstand.launcher.core.PlugCommand
import com.nightstand.launcher.data.Http
import com.nightstand.launcher.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PowerStatus(
    val place: Place = Place.IN_HAND,
    val level: Int = 100,
    val plugged: Boolean = false,
    val tempC: Float = 25f,
    val guardHolding: Boolean = false,
    val plugFault: Boolean = false,
)

/** Stays alive behind other apps, to look after the battery and to know when the tablet is docked. */
class DockService : Service(), SensorEventListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val turn = Mutex()
    private val prefs get() = (application as NightstandApp).prefs
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private var watchingGravity = false

    /** Null while the guard is off. Then being plugged in is all there is to know. */
    private var loop: GuardLoop? = null

    private val batteryChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 100)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            state.value = state.value.copy(
                level = level * 100 / scale,
                plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
                tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) / 10f,
            )
            scope.launch { step() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, notification())
        registerReceiver(batteryChanged, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        scope.launch {
            prefs.settings
                .map { GuardConfig(it.guardReady, it.plugOnUrl, it.plugOffUrl, it.limits.low, it.limits.high) }
                .distinctUntilChanged()
                .collect { rebuild(prefs.settings.value) }
        }
        scope.launch {
            while (true) {
                delay(TICK_MS)
                step()
            }
        }
    }

    private data class GuardConfig(val ready: Boolean, val on: String, val off: String, val low: Int, val high: Int)

    private suspend fun rebuild(settings: Settings) {
        turn.withLock {
            loop?.release()
            loop = if (settings.guardReady) {
                GuardLoop(settings.limits) { switchPlug(settings, it) }
            } else null
        }
        step()
    }

    private suspend fun step() = turn.withLock {
        val now = state.value
        val guard = loop
        val place = guard?.step(now.level, now.plugged, now.tempC, SystemClock.elapsedRealtime())
            ?: if (now.plugged) Place.DOCKED else Place.IN_HAND
        publish(place)
    }

    private fun publish(place: Place) {
        val holding = loop?.holding == true
        state.value = state.value.copy(place = place, guardHolding = holding, plugFault = loop?.fault == true)
        watchGravity(holding && place == Place.DOCKED)
        // A screensaver ends when the power goes, so hand over to the launcher, which can stay on.
        if (holding && AmbientDream.showing) startActivity(MainActivity.ambient(this))
    }

    private fun watchGravity(on: Boolean) {
        if (on == watchingGravity) return
        watchingGravity = on
        if (on) {
            val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sensors.unregisterListener(this)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val guard = loop ?: return
        val (x, y, z) = event.values
        if (guard.onGravity(x, y, z, SystemClock.elapsedRealtime()) == Place.IN_HAND) {
            watchGravity(false)
            // Switches the plug back on, so that the stand is live when the tablet comes back.
            scope.launch { step() }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    override fun onDestroy() {
        unregisterReceiver(batteryChanged)
        sensors.unregisterListener(this)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Stand and battery", NotificationManager.IMPORTANCE_MIN),
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle("Looking after the battery")
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "dock"
        private const val NOTIFICATION_ID = 1
        private const val TICK_MS = 30_000L

        private val state = MutableStateFlow(PowerStatus())
        val status: StateFlow<PowerStatus> = state.asStateFlow()

        fun start(context: Context) {
            context.startForegroundService(Intent(context, DockService::class.java))
        }

        suspend fun switchPlug(settings: Settings, command: PlugCommand): Boolean {
            val url = (if (command == PlugCommand.ON) settings.plugOnUrl else settings.plugOffUrl).trim()
            if (PlugAddress.problem(url) != null) return false
            return runCatching { Http.request(url, if (PlugAddress.needsPost(url)) "POST" else "GET") }
                .onFailure { Log.w("Guard", "Plug didn't switch $command: ${it.message}") }
                .isSuccess
        }
    }
}
