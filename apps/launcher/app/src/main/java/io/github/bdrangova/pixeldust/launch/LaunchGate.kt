package io.github.bdrangova.pixeldust.launch

// A dispatched intent is only a handoff. It grants no play credit.
class LaunchGate {
    private var pending: String? = null
    private var leftLauncher = false

    private var preparing = false
    val busy get() = pending != null

    fun begin(id: String, preparing: Boolean = false): Boolean {
        if (pending != null) return false
        this.preparing = preparing
        pending = id
        return true
    }

    fun dispatched() { preparing = false }

    fun paused() {
        if (pending != null && !preparing) leftLauncher = true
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
