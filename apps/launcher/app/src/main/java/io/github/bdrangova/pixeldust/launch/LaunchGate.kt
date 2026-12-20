package io.github.bdrangova.pixeldust.launch

// A dispatched intent is only a handoff. It grants no play credit.
class LaunchGate {
    private var pending: String? = null
    private var leftLauncher = false

    val busy get() = pending != null

    fun begin(id: String): Boolean {
        if (pending != null) return false
        pending = id
        return true
    }

    fun paused() {
        if (pending != null) leftLauncher = true
    }

    fun returned(): String? {
        if (!leftLauncher) return null
        return pending.also { reset() }
    }

    fun reset() {
        pending = null
        leftLauncher = false
    }
}
