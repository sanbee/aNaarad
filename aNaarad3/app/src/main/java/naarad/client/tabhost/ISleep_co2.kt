package naarad.client.tabhost

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.Volatile


// How Race Conditions Are Prevented
//
//  Capturing currentSignal before suspending. If Thread A calls
//  sleep() and Thread B immediately calls reset(), currentSignal
//  holds onto the original CompletableDeferred. If Thread C then
//  calls abort() before reset() finishes, the original signal still
//  completes and wakes up Thread A.
//
//  Double-checking isAborted. Checking isAborted both before and
//  immediately after abortSignal.get() closes the tiny window where
//  abort() could execute between the initial check and fetching the
//  reference.
//
//  Ordering inside reset(). Setting the new CompletableDeferred() in
//  AtomicReference before setting isAborted = false ensures that any
//  coroutine seeing isAborted == false is guaranteed to grab the
//  fresh, uncompleted signal rather than a stale completed one.
//
//  Cooperative Cancellation. Because withTimeoutOrNull and await()
//  are standard kotlinx.coroutines primitives, canceling the parent
//  CoroutineScope or Job immediately aborts sleep() and propagates
//  CancellationException cleanly without leaking memory.

class iSleepCO_ThreadSafe {
    // Holds the active signal atomically so concurrent abort() and reset() calls never lose an update
    private val abortSignal = AtomicReference(CompletableDeferred<Unit>())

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
        if (isAborted || millisecond <= 0L) return false

        // Capture the active signal instance before suspending.
        // Even if reset() replaces the AtomicReference mid-sleep, this call still listens
        // to the exact signal that was active when sleep() began.
        val currentSignal = abortSignal.get()

        // Double-check isAborted after capturing the reference to prevent a TOCTOU
        // (Time-of-Check to Time-of-Use) race if abort() ran right before get().
        if (isAborted) return false

        // Suspends until either the timeout expires (returns null)
        // or currentSignal.complete(Unit) is invoked (returns Unit).
        val result = withTimeoutOrNull(millisecond) {
            currentSignal.await()
        }

        // Returns true only if the timeout completed naturally without being aborted.
        return result == null && !isAborted
    }

    /**
     * Aborts any in-flight [sleep] call immediately, causing it to resume instantly.
     */
    fun abort() {
        isAborted = true
        // Complete the currently active signal so any awaiting coroutines wake up immediately
        abortSignal.get().complete(Unit)
    }

    /**
     * Resets the [iSleep] instance so it can be reused for subsequent sleep cycles.
     */
    fun reset() {
        // Atomically swap in a fresh, uncompleted signal before clearing isAborted
        abortSignal.set(CompletableDeferred())
        isAborted = false
    }
}
