package id.rak.app.ui.pdf

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.rak.app.data.pdf.PdfOpening
import id.rak.app.data.pdf.PdfPages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Pages without a real file. */
class FakePages(override val count: Int, private val ratioOf: (Int) -> Float = { 1.4f }) : PdfPages {
    val drawn = mutableListOf<Pair<Int, Int>>()
    var bad = -1
    var closed = false
    override suspend fun ratio(page: Int) = ratioOf(page)
    override suspend fun render(page: Int, width: Int): Bitmap? {
        drawn += page to width
        return if (page == bad) null else createBitmap(width, (width * ratioOf(page)).toInt())
    }
    override suspend fun close() { closed = true }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PdfViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = TestScope(dispatcher)
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()

    private fun model(canUnlock: Boolean = true, open: suspend (String?) -> PdfOpening) = PdfViewModel(scope, canUnlock, open)

    @Test
    fun `a page is drawn once for each width`() = scope.runTest {
        val pages = FakePages(3)
        val model = model { PdfOpening.Ready(pages) }
        assertEquals(3, (model.state.value as PdfState.Open).ratios.size)
        val first = model.page(0, 100)
        assertSame(first, model.page(0, 100))
        model.page(0, 200)
        assertEquals(listOf(0 to 100, 0 to 200), pages.drawn)
        pages.bad = 1
        assertNull(model.page(1, 100))
    }

    @Test
    fun `later pages of a thick book get their shape when they are drawn`() = scope.runTest {
        val model = model { PdfOpening.Ready(FakePages(500) { if (it == 400) 0.5f else 1.4f }) }
        val ratios = (model.state.value as PdfState.Open).ratios
        assertEquals(1.4f, ratios[400])
        model.page(400, 100)
        assertEquals(0.5f, ratios[400])
        assertEquals(500, ratios.size)
    }

    @Test
    fun `a locked file opens with the right password`() = scope.runTest {
        val tried = mutableListOf<String?>()
        val model = model { tried += it; if (it == "rahasia") PdfOpening.Ready(FakePages(1)) else PdfOpening.NeedsPassword }
        assertEquals(PdfState.Locked(canTry = true), model.state.value)
        model.unlock("")
        model.unlock("salah")
        assertEquals(PdfState.Locked(canTry = true, wrong = true), model.state.value)
        model.unlock("rahasia")
        assertTrue(model.state.value is PdfState.Open)
        assertEquals(listOf(null, "salah", "rahasia"), tried)
    }

    @Test
    fun `nothing that can be shown`() = scope.runTest {
        assertEquals(PdfState.Broken, model { PdfOpening.Broken }.state.value)
        assertEquals(PdfState.Missing, model { PdfOpening.Missing }.state.value)
        assertEquals(PdfState.Broken, model { PdfOpening.Ready(FakePages(0)) }.state.value)
        assertEquals(PdfState.Locked(canTry = false), model(canUnlock = false) { PdfOpening.NeedsPassword }.state.value)
    }

    @Test
    fun `the file is closed with the screen`() = scope.runTest {
        val pages = FakePages(1)
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { model { PdfOpening.Ready(pages) } } })[PdfViewModel::class]
        store.clear()
        assertTrue(pages.closed)
    }
}
