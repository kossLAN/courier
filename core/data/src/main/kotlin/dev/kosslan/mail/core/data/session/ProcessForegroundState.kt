package dev.kosslan.mail.core.data.session

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal fun interface ForegroundState {
    fun observe(): Flow<Boolean>
}

internal class ProcessForegroundState :
    ForegroundState,
    DefaultLifecycleObserver {
    private val lifecycle: Lifecycle = ProcessLifecycleOwner.get().lifecycle
    private val foreground =
        MutableStateFlow(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))

    init {
        lifecycle.addObserver(this)
    }

    override fun observe(): Flow<Boolean> = foreground

    override fun onStart(owner: LifecycleOwner) {
        foreground.value = true
    }

    override fun onStop(owner: LifecycleOwner) {
        foreground.value = false
    }
}
