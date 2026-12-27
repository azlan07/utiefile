package id.rak.app.data.files

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class OperationKind(val isCloud: Boolean = false) { Copy, Move, Extract, Compress, Upload(true), Download(true),
    /** A look at a file that is elsewhere. */
    Open(true),
    Lock, Unlock, Backup, Restore }

/** What the user asked for, in the words of the progress sheet. */
data class OperationSpec(val kind: OperationKind, val count: Int, val targetPath: String, val targetName: String)

/** PRD §7.3. */
sealed interface Phase {
    val ended: Boolean get() = this is Done || this is Failed || this is Cancelled

    data object Waiting : Phase
    data class Running(val progress: Progress?, val secondsLeft: Int?) : Phase
    data class NeedsAnswer(val conflict: Conflict, val progress: Progress?) : Phase
    data class Done(val summary: Summary) : Phase
    /** Null when something went wrong that has no better explanation. */
    data class Failed(val error: TransferError?) : Phase
    data object Cancelled : Phase
}

data class Operation(val id: Long, val spec: OperationSpec, val phase: Phase)

typealias Ask = suspend (Conflict) -> ConflictChoice
typealias OperationWork = suspend (ask: Ask, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit) -> TransferOutcome

private const val REDRAW_MILLIS = 100L
private const val FIRST_ESTIMATE_MILLIS = 1_000L

/** The one to talk about first: a question, then a result, then what moves, then what waits. */
fun List<Operation>.foremost(): Operation? = minByOrNull {
    when (val phase = it.phase) {
        is Phase.NeedsAnswer -> 0
        is Phase.Running -> if (phase.progress?.hold == null) 2 else 4
        Phase.Waiting -> 3
        else -> 1
    }
}

/** Long file work, one at a time, and next to it one transfer: an upload that waits for Wi-Fi must not hold up a copy. It belongs to the process, not to a screen, so leaving a screen never stops it. */
class OperationManager(
    private val scope: CoroutineScope,
    private val publish: suspend (List<PathChange>) -> Unit,
    /** Called for every new operation, to bring up the foreground service. */
    private val onStart: () -> Unit,
    private val clock: () -> Long,
) {
    private val _operations = MutableStateFlow(emptyList<Operation>())
    /** In order of arrival. Ended ones stay until the UI has shown the result and calls [dismiss]. */
    val operations: StateFlow<List<Operation>> = _operations.asStateFlow()

    private val ids = AtomicLong()
    private val turn = Mutex() // fair: first come, first served
    private val cloudTurn = Mutex()
    private val jobs = ConcurrentHashMap<Long, Job>()
    private val questions = ConcurrentHashMap<Long, CompletableDeferred<Answer>>()

    /** [onCancelled] is for what was put in place before [work] had its turn. */
    fun submit(spec: OperationSpec, onCancelled: suspend () -> Unit = {}, work: OperationWork): Long {
        val id = ids.incrementAndGet()
        _operations.update { it + Operation(id, spec, Phase.Waiting) }
        // Atomic: one that is cancelled before it had a chance to begin must say so too.
        @OptIn(ExperimentalCoroutinesApi::class) val job = scope.launch(start = CoroutineStart.ATOMIC) {
            try {
                ensureActive()
                (if (spec.kind.isCloud) cloudTurn else turn).withLock { run(id, work) }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) { onCancelled() }
                setPhase(id, Phase.Cancelled)
                throw cancelled
            }
        }
        jobs[id] = job
        job.invokeOnCompletion { jobs.remove(id); questions.remove(id) }
        onStart()
        return id
    }

    fun answer(id: Long, choice: ConflictChoice, applyToAll: Boolean) {
        questions.remove(id)?.complete(Answer(choice, applyToAll))
    }

    fun cancel(id: Long) { jobs[id]?.cancel() }

    fun dismiss(id: Long) = _operations.update { all -> all.filterNot { it.id == id && it.phase.ended } }

    private suspend fun run(id: Long, work: OperationWork) {
        val changes = mutableListOf<PathChange>()
        val watch = Watch()
        var forAll: ConflictChoice? = null
        setPhase(id, Phase.Running(null, null))
        try {
            val outcome = work(
                { conflict ->
                    forAll ?: run {
                        val question = CompletableDeferred<Answer>()
                        questions[id] = question
                        watch.pause()
                        setPhase(id, Phase.NeedsAnswer(conflict, watch.latest))
                        val answer = question.await()
                        watch.resume()
                        setPhase(id, Phase.Running(watch.latest, null))
                        if (answer.applyToAll) forAll = answer.choice
                        answer.choice
                    }
                },
                { progress -> if (watch.tick(progress)) setPhase(id, Phase.Running(progress, watch.secondsLeft(progress))) },
                { change -> synchronized(changes) { changes += change } },
            )
            setPhase(
                id,
                when (outcome) {
                    is TransferOutcome.Finished -> Phase.Done(outcome.summary)
                    is TransferOutcome.Rejected -> Phase.Failed(outcome.error)
                },
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            setPhase(id, Phase.Failed(null))
        } finally {
            withContext(NonCancellable) { if (changes.isNotEmpty()) publish(changes.toList()) }
        }
    }

    private fun setPhase(id: Long, phase: Phase) = _operations.update { all -> all.map { if (it.id == id) it.copy(phase = phase) else it } }

    private class Answer(val choice: ConflictChoice, val applyToAll: Boolean)

    /** Measures working time only: an open question must not make the estimate grow. */
    private inner class Watch {
        var latest: Progress? = null
            private set
        private var started = clock()
        private var pausedAt = 0L
        private var drawnAt = Long.MIN_VALUE / 2

        fun pause() { pausedAt = clock() }
        fun resume() { started += clock() - pausedAt }

        /** True when it is time to show the new numbers. */
        fun tick(progress: Progress): Boolean {
            val held = latest?.hold
            latest = progress
            val now = clock()
            if (held == null && progress.hold != null) pause()
            if (held != null && progress.hold == null) resume()
            if (held == progress.hold && now - drawnAt < REDRAW_MILLIS) return false
            drawnAt = now
            return true
        }

        fun secondsLeft(progress: Progress): Int? {
            if (progress.hold != null) return null
            val elapsed = clock() - started
            if (elapsed < FIRST_ESTIMATE_MILLIS || progress.bytes <= 0) return null
            return ((progress.totalBytes - progress.bytes).toDouble() * elapsed / progress.bytes / 1_000).toInt()
        }
    }
}
