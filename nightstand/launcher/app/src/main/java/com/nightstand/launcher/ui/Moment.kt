package com.nightstand.launcher.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nightstand.launcher.NightstandApp
import com.nightstand.launcher.core.Dawn
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Everything the clock faces need to know about this moment. */
data class Moment(
    val nowMs: Long,
    val time: String,
    val date: String,
    val alarm: String?,
    /** 0 at night, rising to 1 as an alarm comes up. */
    val dawn: Float,
    val night: Boolean,
    val alarmMs: Long? = null,
) {
    val epochMinute get() = nowMs / 60_000
}

private const val TICK_MS = 10_000L

@Composable
fun rememberMoment(app: NightstandApp, dark: Boolean, settings: com.nightstand.launcher.data.Settings): Moment {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var glowing by remember { mutableStateOf<Long?>(null) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                glowing = Dawn.track(glowing, app.nextAlarmMs(), now)
                delay(TICK_MS - now % TICK_MS)
            }
        }
    }
    val context = LocalContext.current
    val calendar = Calendar.getInstance().apply { timeInMillis = now }
    val minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
    val is24 = DateFormat.is24HourFormat(context)
    val alarmMs = app.nextAlarmMs()?.takeIf { it - now < DAY_MS }
    return Moment(
        nowMs = now,
        time = DateFormat.format(if (is24) "HH:mm" else "h:mm", now).toString(),
        date = DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), now).toString(),
        alarm = alarmMs?.let { DateFormat.getTimeFormat(context).format(Date(it)) },
        dawn = if (settings.dawnGlow) Dawn.progress(now, glowing) else 0f,
        night = settings.night.contains(minute) || (settings.nightWhenDark && dark),
        alarmMs = alarmMs,
    )
}

private const val DAY_MS = 24 * 60 * 60_000L

/** Follows the room's light for as long as a clock face is on screen. */
@Composable
fun rememberDarkRoom(app: NightstandApp): State<Boolean> {
    val dark = remember { mutableStateOf(app.darkRoom.dark) }
    DisposableEffect(app) {
        val sensors = app.getSystemService(SensorManager::class.java)
        val light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                dark.value = app.darkRoom.onLux(event.values[0], SystemClock.elapsedRealtime())
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (light != null) sensors.registerListener(listener, light, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sensors.unregisterListener(listener) }
    }
    return dark
}
