package com.sanbee.anaarad

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile

class iSleepCO {
    @Volatile
    private var abortSignal = CompletableDeferred<Unit>()

    @Volatile
    var isAborted: Boolean = false
        private set

    /**
     * Suspends for the specified [millisecond] duration unless [abort] is called.
     *
     * @param millisecond Duration to sleep in milliseconds.
     * @return `true` if slept the full duration normally, or `false` if interrupted by [abort].
     */
    suspend fun sleep(millisecond: Long): Boolean {
        if (isAborted || millisecond <= 0) return false

        // Suspends until either the timeout expires (returns null) 
        // or abortSignal.complete(Unit) is called (returns Unit).
        val result = withTimeoutOrNull(millisecond) {
            abortSignal.await()
        }

        // If result is null, the full duration elapsed without abortSignal completing
        return result == null && !isAborted
    }

    /**
     * Aborts any in-flight [sleep] call immediately, causing it to resume instantly.
     */
    fun abort() {
        isAborted = true
        abortSignal.complete(Unit) // Instantly resumes any coroutine suspended on await()
    }

    /**
     * Resets the [iSleep] instance so it can be reused for subsequent sleep cycles.
     */
    fun reset() {
        isAborted = false
        abortSignal = CompletableDeferred()
    }
}
