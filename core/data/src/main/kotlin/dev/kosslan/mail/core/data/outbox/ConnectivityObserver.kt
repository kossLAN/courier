package dev.kosslan.mail.core.data.outbox

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal fun observeConnectivityRegain(
    scope: CoroutineScope,
    connectivity: Connectivity,
    onRegained: suspend () -> Unit,
): Job {
    var wasOnline = connectivity.isOnline()
    return scope.launch {
        connectivity.observeOnline().distinctUntilChanged().collect { online ->
            val regained = online && !wasOnline
            wasOnline = online
            if (regained) {
                onRegained()
            }
        }
    }
}
