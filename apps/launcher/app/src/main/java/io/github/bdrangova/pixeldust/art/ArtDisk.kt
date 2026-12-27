package io.github.bdrangova.pixeldust.art

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Survive Activity replacement. Once a write starts, report its result even if the
// initiating menu has gone away. A partially failed clear also invalidates tiles.
internal class ArtDisk {
    private val lock = Mutex()
    var revision by mutableIntStateOf(0)
        private set
    private var measured: Long? = null

    suspend fun write(block: () -> Unit) = withContext(NonCancellable) {
        lock.withLock {
            try {
                withContext(Dispatchers.IO) { block() }
            } finally {
                measured = null
                revision++
            }
        }
    }

    suspend fun cacheBytes(measure: () -> Long): Long = lock.withLock {
        measured ?: withContext(Dispatchers.IO) { measure() }.also { measured = it }
    }

    suspend fun <T> read(block: () -> T): T = lock.withLock {
        withContext(Dispatchers.IO) { block() }
    }
}
