package dev.kosslan.mail.core.data.outbox

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConnectivityObserverTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `offline to online transition triggers one opportunistic sync`() = runTest {
        val connectivity = ObservableConnectivity(initiallyOnline = false)
        var syncs = 0
        val observation =
            observeConnectivityRegain(this, connectivity) {
                syncs += 1
            }
        runCurrent()

        connectivity.online.value = true
        runCurrent()
        connectivity.online.value = true
        runCurrent()

        assertEquals(1, syncs)
        observation.cancel()
    }
}

private class ObservableConnectivity(initiallyOnline: Boolean) : Connectivity {
    val online = MutableStateFlow(initiallyOnline)

    override fun isOnline(): Boolean = online.value

    override fun observeOnline(): Flow<Boolean> = online
}
