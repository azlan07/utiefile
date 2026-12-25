package id.rak.app.data.files

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class OperationManagerTest {
    private val published = mutableListOf<List<PathChange>>()
    private var starts = 0
    private var clock = 0L
    private val spec = OperationSpec(OperationKind.Copy, count = 3, targetPath = "/x/Dokumen", targetName = "Dokumen")
    private val finished = TransferOutcome.Finished(Summary(done = 3))

    private fun TestScope.manager() = OperationManager(backgroundScope, { published += it }, { starts++ }, { clock })
    private fun OperationManager.phases() = operations.value.map { it.phase }
    private val conflict = FileEntry("/a/x", "x", false, 1, 0).let { Conflict(it, it) }

    @Test // PRD 7.3
    fun `one operation runs at a time, in order`() = runTest {
        val manager = manager()
        val gate = CompletableDeferred<Unit>()
        manager.submit(spec) { _, _, _ -> gate.await(); finished }
        manager.submit(spec) { _, _, _ -> finished }
        runCurrent()
        assertEquals(listOf(Phase.Running(null, null), Phase.Waiting), manager.phases())
        assertEquals(2, starts)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(Phase.Done(Summary(done = 3)), Phase.Done(Summary(done = 3))), manager.phases())
        manager.dismiss(manager.operations.value.first().id)
        assertEquals(1, manager.operations.value.size)
    }

    @Test
    fun `a conflict waits for the answer, apply to all asks once`() = runTest {
        val manager = manager()
        val answers = mutableListOf<ConflictChoice>()
        val id = manager.submit(spec) { ask, _, _ -> repeat(3) { answers += ask(conflict) }; finished }
        runCurrent()
        assertEquals(Phase.NeedsAnswer(conflict, null), manager.phases().single())
        manager.answer(id, ConflictChoice.Skip, applyToAll = false)
        runCurrent()
        assertEquals(Phase.NeedsAnswer(conflict, null), manager.phases().single())
        manager.answer(id, ConflictChoice.Replace, applyToAll = true)
        runCurrent()
        assertEquals(listOf(ConflictChoice.Skip, ConflictChoice.Replace, ConflictChoice.Replace), answers)
        assertTrue(manager.phases().single().ended)
    }

    @Test
    fun `cancelling frees the next one and still reports what changed`() = runTest {
        val manager = manager()
        val change = PathChange(null, "/x/Dokumen/a")
        val first = manager.submit(spec) { _, _, changed -> changed(change); awaitCancellation() }
        val second = manager.submit(spec) { _, _, _ -> finished }
        val third = manager.submit(spec) { _, _, _ -> error("never runs") }
        runCurrent()
        manager.cancel(third)
        manager.cancel(first)
        runCurrent()
        assertEquals(listOf(Phase.Cancelled, Phase.Done(Summary(done = 3)), Phase.Cancelled), manager.phases())
        assertEquals(listOf(listOf(change)), published)
        assertEquals(second, manager.operations.value[1].id)
    }

    @Test
    fun `refusals and surprises end as failed`() = runTest {
        val manager = manager()
        manager.submit(spec) { _, _, _ -> TransferOutcome.Rejected(TransferError.IntoItself) }
        manager.submit(spec) { _, _, _ -> throw SecurityException("no") }
        runCurrent()
        assertEquals(listOf(Phase.Failed(TransferError.IntoItself), Phase.Failed(null)), manager.phases())
    }

    @Test
    fun `the remaining time follows the speed so far`() = runTest {
        val manager = manager()
        lateinit var report: (Progress) -> Unit
        manager.submit(spec) { _, progress, _ -> report = progress; awaitCancellation() }
        runCurrent()
        fun running(bytes: Long): Phase.Running {
            report(Progress(bytes, 1_000, 0, 1, "a"))
            return manager.phases().single() as Phase.Running
        }
        clock = 500
        assertNull(running(100).secondsLeft) // too early to tell
        clock = 2_000
        assertEquals(6, running(250).secondsLeft)
        clock = 2_010
        assertEquals(250L, running(260).progress?.bytes) // not every byte redraws the screen
    }
}
