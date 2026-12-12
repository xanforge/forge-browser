package com.xanforge.forgebrowser.core

/** Pure formatting for the in-app crash log (Settings > Diagnostics). */
object CrashLogFormat {
    const val MAX_CHARS = 6_000

    fun format(
        whenMs: Long,
        where: String,
        threadName: String,
        errorClass: String,
        message: String?,
        stack: String,
        versionName: String,
        device: String,
    ): String {
        val body = buildString {
            append("Forge Browser ").append(versionName).append('\n')
            append("When: ").append(java.time.Instant.ofEpochMilli(whenMs)).append('\n')
            append("Where: ").append(where).append('\n')
            append("Thread: ").append(threadName).append('\n')
            append("Device: ").append(device).append('\n')
            append("Error: ").append(errorClass)
            if (!message.isNullOrBlank()) append(": ").append(message)
            append("\n\n").append(stack.trim())
        }
        return if (body.length <= MAX_CHARS) body
        else body.take(MAX_CHARS) + "\n…(truncated)"
    }
}
