package com.nightstand.launcher

import android.service.dreams.DreamService
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nightstand.launcher.ui.Ambient

/**
 * The same clock as a screensaver. It comes up when another app is left open on the stand, and
 * Android itself keeps it out of the way when the power button is pressed.
 */
class AmbientDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = savedState.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Takes the taps itself, so that one in the dark at night brings up the dim clock and not the app behind.
        isInteractive = true
        isFullscreen = true
        isScreenBright = true
        // Compose looks for its owners on the window's root view, which a dream leaves bare.
        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)
        setContentView(
            ComposeView(this).apply {
                setContent { Ambient(application as NightstandApp, ::setBrightness, onOpen = ::wakeUp) }
            },
        )
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        showing = true
        registry.currentState = Lifecycle.State.RESUMED
    }

    override fun onDreamingStopped() {
        showing = false
        registry.currentState = Lifecycle.State.CREATED
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        showing = false
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    private fun setBrightness(value: Float) {
        window.attributes = window.attributes.apply {
            screenBrightness = if (value < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else value
        }
    }

    companion object {
        @Volatile var showing = false
            private set
    }
}
