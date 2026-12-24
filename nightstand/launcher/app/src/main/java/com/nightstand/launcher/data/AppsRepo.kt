package com.nightstand.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.text.Collator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** @property id the component name, which is what favourites are saved as */
data class AppEntry(val id: String, val packageName: String, val label: String, val icon: ImageBitmap)

class AppsRepo(private val context: Context, private val scope: CoroutineScope) {
    private val state = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = state.asStateFlow()

    private val packageChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = reload()
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        context.registerReceiver(packageChanges, filter)
        reload()
    }

    private fun reload() {
        scope.launch(Dispatchers.IO) { state.value = query() }
    }

    private fun query(): List<AppEntry> {
        val pm = context.packageManager
        val launchable = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val byName = Collator.getInstance()
        return pm.queryIntentActivities(launchable, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                AppEntry(
                    id = "${it.activityInfo.packageName}/${it.activityInfo.name}",
                    packageName = it.activityInfo.packageName,
                    label = it.loadLabel(pm).toString(),
                    icon = it.loadIcon(pm).toIcon(),
                )
            }
            .sortedWith { a, b -> byName.compare(a.label, b.label) }
    }

    private fun Drawable.toIcon() = toBitmap(ICON_PX, ICON_PX).asImageBitmap()

    companion object {
        private const val ICON_PX = 144

        /** What the shelf shows until the person picks their own: whichever of these are installed. */
        private val STARTERS = listOf(
            "com.spotify.music", "com.google.android.youtube", "com.netflix.mediaclient",
            "com.google.android.apps.chromecast.app", "com.amazon.dee.app",
            "com.sec.android.app.clockpackage", "com.google.android.deskclock", "com.android.chrome",
        )

        fun shelf(apps: List<AppEntry>, favorites: List<String>): List<AppEntry> {
            val chosen = favorites.mapNotNull { id -> apps.find { it.id == id } }
            return chosen.ifEmpty { STARTERS.mapNotNull { p -> apps.find { it.packageName == p } } }.take(SHELF_SIZE)
        }

        const val SHELF_SIZE = 6
    }
}
