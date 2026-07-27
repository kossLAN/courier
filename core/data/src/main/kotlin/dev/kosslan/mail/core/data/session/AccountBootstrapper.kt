package dev.kosslan.mail.core.data.session

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Starts process-wide account restoration once application wiring is ready. */
public class AccountBootstrapper internal constructor(
    private val accountSessionManager: AccountSessionManager,
    private val applicationScope: CoroutineScope,
) {
    private val started: AtomicBoolean = AtomicBoolean()

    /** Restores persisted account sessions exactly once for this process. */
    public fun start() {
        if (started.compareAndSet(false, true)) {
            applicationScope.launch {
                accountSessionManager.restore()
            }
        }
    }
}
