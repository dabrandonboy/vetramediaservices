package com.nightstand.launcher

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings as SystemSettings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nightstand.launcher.core.Place
import com.nightstand.launcher.data.AppEntry
import com.nightstand.launcher.data.AppsRepo
import com.nightstand.launcher.data.Face
import com.nightstand.launcher.data.Settings
import com.nightstand.launcher.ui.AllApps
import com.nightstand.launcher.ui.Ambient
import com.nightstand.launcher.ui.AppActions
import com.nightstand.launcher.ui.Backdrop
import com.nightstand.launcher.ui.Home
import com.nightstand.launcher.ui.HomeActions
import com.nightstand.launcher.ui.SettingsActions
import com.nightstand.launcher.ui.SettingsPage
import com.nightstand.launcher.ui.homeBrightness
import com.nightstand.launcher.ui.rememberDarkRoom
import com.nightstand.launcher.ui.rememberMoment
import com.nightstand.launcher.ui.toggledShelf
import kotlinx.coroutines.delay

enum class Screen { AMBIENT, HOME, APPS, SETTINGS }

class MainActivity : ComponentActivity() {
    private val app get() = application as NightstandApp
    private var screen by mutableStateOf(Screen.HOME)

    /** The person asked for the dark, so skip the clock on the way there. */
    private var startDark = false
    private var lastTouch by mutableLongStateOf(0L)

    /** Counts returns to this screen, so that what only Android's settings can change is read again. */
    private var visits by mutableLongStateOf(0L)

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder != null) {
            contentResolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            app.prefs.update { it.copy(photoFolder = folder, face = Face.PHOTOS) }
        }
    }
    private val askForHome = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { visits++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        DockService.start(this)
        lastTouch = SystemClock.elapsedRealtime()
        if (intent.getBooleanExtra(EXTRA_AMBIENT, false)) showAmbient()
        setContent { Root() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AMBIENT, false)) showAmbient() else screen = Screen.HOME
    }

    override fun onResume() {
        super.onResume()
        visits++
        lastTouch = SystemClock.elapsedRealtime()
    }

    override fun onUserInteraction() {
        lastTouch = SystemClock.elapsedRealtime()
    }

    private fun showAmbient(dark: Boolean = false) {
        startDark = dark
        screen = Screen.AMBIENT
        setTurnScreenOn(true)
    }

    @Composable
    private fun Root() {
        val power by DockService.status.collectAsStateWithLifecycle()
        val docked = power.place == Place.DOCKED

        LaunchedEffect(docked) {
            holdForStand(docked)
            if (docked) showAmbient() else screen = Screen.HOME
        }
        LaunchedEffect(docked, screen, lastTouch) {
            if (!docked || screen == Screen.AMBIENT) return@LaunchedEffect
            delay(if (screen == Screen.SETTINGS) SETTINGS_IDLE_MS else IDLE_MS)
            showAmbient()
        }
        BackHandler { if (screen == Screen.HOME && docked) showAmbient() else screen = Screen.HOME }

        Crossfade(screen, Modifier.fillMaxSize().background(Color.Black), tween(450), label = "screen") { shown ->
            when (shown) {
                Screen.AMBIENT -> Ambient(app, ::setBrightness, startDark) { screen = Screen.HOME }
                Screen.HOME -> HomeScreen(power)
                Screen.APPS -> AppsScreen()
                Screen.SETTINGS -> SettingsScreen(power)
            }
        }
    }

    @Composable
    private fun HomeScreen(power: PowerStatus) {
        val settings by app.prefs.settings.collectAsStateWithLifecycle()
        val forecast by app.weather.forecast.collectAsStateWithLifecycle()
        val playing by MediaListener.nowPlaying.collectAsStateWithLifecycle()
        val apps by app.apps.apps.collectAsStateWithLifecycle()
        val dark by rememberDarkRoom(app)
        val moment = rememberMoment(app, dark, settings)
        val brightness = homeBrightness(moment, power)
        LaunchedEffect(brightness) { setBrightness(brightness) }
        Home(
            moment, forecast, power, playing, AppsRepo.shelf(apps, settings.favorites),
            HomeActions(
                open = ::open,
                allApps = { screen = Screen.APPS },
                settings = { screen = Screen.SETTINGS },
                talk = ::talk,
                alarms = { tryStart(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
                music = { openMusic(playing) },
                goDark = { showAmbient(dark = true) },
            ),
            Modifier.systemBarsPadding().pointerInput(Unit) {
                val far = 60.dp.toPx()
                var moved = 0f
                detectVerticalDragGestures(
                    onDragStart = { moved = 0f },
                    onDragEnd = { if (moved < -far) screen = Screen.APPS },
                ) { _, by -> moved += by }
            },
        )
    }

    @Composable
    private fun AppsScreen() {
        val settings by app.prefs.settings.collectAsStateWithLifecycle()
        val apps by app.apps.apps.collectAsStateWithLifecycle()
        val shelf = AppsRepo.shelf(apps, settings.favorites)
        AllApps(
            apps, shelf,
            AppActions(
                open = ::open,
                toggleShelf = { entry -> app.prefs.update { it.copy(favorites = toggledShelf(entry, shelf)) } },
                info = { tryStart(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${it.packageName}"))) },
                uninstall = { tryStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${it.packageName}"))) },
                close = { screen = Screen.HOME },
            ),
            Modifier.systemBarsPadding(), backdrop(settings),
        )
    }

    /** The same light as the home view that led here. */
    @Composable
    private fun backdrop(settings: Settings) = Backdrop.at(rememberMoment(app, app.darkRoom.dark, settings))

    @Composable
    private fun SettingsScreen(power: PowerStatus) {
        val settings by app.prefs.settings.collectAsStateWithLifecycle()
        val seen = visits
        val canSeeMusic = remember(seen) { packageName in NotificationManagerCompat.getEnabledListenerPackages(this) }
        val isHome = remember(seen) { roles().isRoleHeld(RoleManager.ROLE_HOME) }
        SettingsPage(
            settings, power,
            SettingsActions(
                update = app.prefs::update,
                searchCity = app.weather::search,
                pickPhotos = { runCatching { pickFolder.launch(null) }.onFailure { say("No file picker is installed") } },
                switchPlug = DockService::switchPlug,
                mediaAccess = if (canSeeMusic) null else ({ tryStart(Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }),
                makeHome = if (isHome) null else ({ askForHome.launch(roles().createRequestRoleIntent(RoleManager.ROLE_HOME)) }),
                close = { screen = Screen.HOME },
            ),
            Modifier.systemBarsPadding(), backdrop(settings),
        )
    }

    private fun roles() = getSystemService(RoleManager::class.java)

    /** On the stand: awake, sideways and full screen. In the hand: an ordinary tablet. */
    private fun holdForStand(docked: Boolean) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (docked) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun setBrightness(value: Float) {
        window.attributes = window.attributes.apply {
            screenBrightness = if (value < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else value
        }
    }

    private fun open(entry: AppEntry) {
        val component = ComponentName.unflattenFromString(entry.id) ?: return
        tryStart(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
    }

    private fun talk() {
        if (!start(Intent(Intent.ACTION_VOICE_COMMAND)) && !start(Intent(Intent.ACTION_ASSIST))) {
            say("No voice assistant is set up")
        }
    }

    private fun openMusic(playing: NowPlaying?) {
        val player = playing?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
        tryStart(player ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
    }

    private fun tryStart(intent: Intent) {
        if (!start(intent)) say("Nothing on this tablet can open that")
    }

    private fun start(intent: Intent): Boolean = try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val EXTRA_AMBIENT = "ambient"
        private const val IDLE_MS = 45_000L
        private const val SETTINGS_IDLE_MS = 5 * 60_000L

        fun ambient(context: Context): Intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_AMBIENT, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
