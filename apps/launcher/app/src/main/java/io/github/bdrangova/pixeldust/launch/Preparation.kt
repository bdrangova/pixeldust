package io.github.bdrangova.pixeldust.launch

import kotlinx.coroutines.*

// A provider may ignore cancellation. Only the bounded waiter can authorize a handoff.
// The worker belongs to the activity so the waiter's timeout never joins a blocked read.
internal suspend fun <T> CoroutineScope.prepare(
    timeoutMillis: Long,
    cancelRead: () -> Unit,
    read: suspend () -> T,
): T {
    val worker = async(Dispatchers.IO) { read() }
    return try {
        withTimeout(timeoutMillis) { worker.await() }
    } finally {
        if (!worker.isCompleted) {
            worker.cancel()
            launch(Dispatchers.IO + NonCancellable) { cancelRead() }
        }
    }
}
