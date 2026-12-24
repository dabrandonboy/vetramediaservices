package com.nightstand.launcher

import android.app.AlarmManager
import android.app.Application
import com.nightstand.launcher.core.DarkRoom
import com.nightstand.launcher.data.AppsRepo
import com.nightstand.launcher.data.PhotoRepo
import com.nightstand.launcher.data.Prefs
import com.nightstand.launcher.data.WeatherRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NightstandApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs by lazy { Prefs(this) }
    val apps by lazy { AppsRepo(this, scope) }
    val weather = WeatherRepo()
    val photos by lazy { PhotoRepo(this) }
    val darkRoom = DarkRoom()

    override fun onCreate() {
        super.onCreate()
        apps.start()
        scope.launch {
            prefs.settings.map { it.city to it.fahrenheit }.distinctUntilChanged()
                .collectLatest { (city, fahrenheit) -> weather.keepFresh(city, fahrenheit) }
        }
    }

    fun nextAlarmMs(): Long? = getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
}
