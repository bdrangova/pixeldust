package io.github.bdrangova.pixeldust.launch

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class PreparationTest {
    @Test fun stalledProviderCannotDispatchAfterTimeout() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val blocked = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val launches = mutableListOf<String>()
        try {
            try {
                launches += scope.prepare(100, { cancelled.complete(Unit) }) {
                    withContext(NonCancellable) { blocked.await() }
                    "late"
                }
                fail("Expected a bounded wait")
            } catch (_: TimeoutCancellationException) {
                withTimeout(2000) { cancelled.await() }
            }
            launches += scope.prepare(2000, {}, { "retry" })
            blocked.complete(Unit)
            scope.coroutineContext.job.children.forEach { it.join() }
            assertEquals(listOf("retry"), launches)
        } finally {
            blocked.complete(Unit)
            scope.cancel()
        }
    }
}
