package com.xanforge.forgebrowser.core

enum class NetworkType { WIFI, MOBILE, NONE }

/**
 * In-memory download queue with a concurrency cap and a Wi-Fi-only policy.
 *
 * Data is expensive for the target user, so the queue never starts a
 * download the policy forbids: with [wifiOnly] on, tasks wait for Wi-Fi
 * instead of silently burning mobile data.
 */
class DownloadQueue(
    val maxConcurrent: Int = 2,
    var wifiOnly: Boolean = false,
) {
    init {
        require(maxConcurrent >= 1) { "maxConcurrent must be at least 1" }
    }

    private val tasks = LinkedHashMap<String, DownloadTask>()

    fun all(): List<DownloadTask> = tasks.values.toList()

    fun get(id: String): DownloadTask? = tasks[id]

    /**
     * Adds [task] unless an active task for the same URL already exists.
     * Returns the stored task (the existing one on a duplicate), so tapping
     * a download link twice never downloads the same file twice.
     */
    fun enqueue(task: DownloadTask): DownloadTask {
        val duplicate = tasks.values.firstOrNull { it.url == task.url && it.state.isActive }
        if (duplicate != null) return duplicate
        tasks[task.id] = task
        return task
    }

    /** Replaces a task after a state/progress change. Returns false if unknown. */
    fun update(task: DownloadTask): Boolean {
        if (!tasks.containsKey(task.id)) return false
        tasks[task.id] = task
        return true
    }

    fun remove(id: String): DownloadTask? = tasks.remove(id)

    val activeCount: Int
        get() = tasks.values.count { it.state == DownloadState.DOWNLOADING }

    fun policyAllowsStart(network: NetworkType): Boolean = when (network) {
        NetworkType.NONE -> false
        NetworkType.WIFI -> true
        NetworkType.MOBILE -> !wifiOnly
    }

    /**
     * Queued tasks that may start now, oldest first, up to the concurrency
     * cap. Empty when the network policy forbids starting.
     */
    fun nextToStart(network: NetworkType): List<DownloadTask> {
        if (!policyAllowsStart(network)) return emptyList()
        val slots = (maxConcurrent - activeCount).coerceAtLeast(0)
        if (slots == 0) return emptyList()
        return tasks.values
            .filter { it.state == DownloadState.QUEUED }
            .sortedBy { it.createdAtMs }
            .take(slots)
    }

    /**
     * When the network drops (or switches to mobile with Wi-Fi-only on),
     * in-flight downloads pause instead of failing, so they can resume
     * from the byte they reached. Returns the paused tasks.
     */
    fun pauseAllForNetwork(network: NetworkType): List<DownloadTask> {
        if (policyAllowsStart(network)) return emptyList()
        val paused = mutableListOf<DownloadTask>()
        for (task in tasks.values.toList()) {
            if (task.state == DownloadState.DOWNLOADING) {
                val p = task.transitionTo(DownloadState.PAUSED)
                tasks[p.id] = p
                paused += p
            }
        }
        return paused
    }
}
