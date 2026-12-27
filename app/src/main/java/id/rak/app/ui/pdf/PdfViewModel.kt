package id.rak.app.ui.pdf

import android.graphics.Bitmap
import androidx.collection.LruCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.pdf.PdfOpening
import id.rak.app.data.pdf.PdfPages
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put

sealed interface PdfState {
    data object Loading : PdfState
    /** [ratios] has one entry for every page: its height for each unit of width. */
    @Stable
    class Open(val ratios: SnapshotStateList<Float>) : PdfState
    /** [canTry] is false where Android cannot open locked PDFs. */
    data class Locked(val canTry: Boolean, val wrong: Boolean = false, val busy: Boolean = false) : PdfState
    data object Broken : PdfState
    data object Missing : PdfState
}

/** Keeps the file open and the pages last drawn, also while the phone is turned. */
class PdfViewModel(private val app: CoroutineScope, private val canUnlock: Boolean, private val openFile: suspend (password: String?) -> PdfOpening) : ViewModel() {
    private val _state = MutableStateFlow<PdfState>(PdfState.Loading)
    val state = _state.asStateFlow()
    private var pages: PdfPages? = null
    private val drawn = object : LruCache<Pair<Int, Int>, Bitmap>((Runtime.getRuntime().maxMemory() / 6).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) {
        override fun sizeOf(key: Pair<Int, Int>, value: Bitmap) = value.allocationByteCount
    }

    init { viewModelScope.launch { open(null) } }

    /** [password] is used for this one try and kept nowhere. */
    fun unlock(password: String) {
        val locked = _state.value as? PdfState.Locked ?: return
        if (locked.busy || password.isEmpty()) return
        _state.value = locked.copy(busy = true, wrong = false)
        viewModelScope.launch { open(password) }
    }

    private suspend fun open(password: String?) {
        _state.value = when (val opening = openFile(password)) {
            is PdfOpening.Ready -> {
                pages = opening.pages
                shapesOf(opening.pages)
            }
            PdfOpening.NeedsPassword -> PdfState.Locked(canUnlock, wrong = password != null)
            PdfOpening.Broken -> PdfState.Broken
            PdfOpening.Missing -> PdfState.Missing
        }
    }

    /** Looking at every page of a thick book first would take seconds. The later ones are taken for like the first until they are drawn. */
    private suspend fun shapesOf(pages: PdfPages): PdfState {
        if (pages.count == 0) return PdfState.Broken
        val known = List(pages.count.coerceAtMost(LOOKED_AT)) { pages.ratio(it) }
        return PdfState.Open(mutableStateListOf<Float>().apply { addAll(known); addAll(List(pages.count - known.size) { known.first() }) })
    }

    /** Null when the page cannot be drawn. */
    suspend fun page(index: Int, width: Int): Bitmap? {
        drawn[index to width]?.let { return it }
        val bitmap = pages?.render(index, width) ?: return null
        drawn.put(index to width, bitmap)
        val ratios = (_state.value as? PdfState.Open)?.ratios
        val real = bitmap.height.toFloat() / bitmap.width
        if (index >= LOOKED_AT && ratios != null && abs(ratios[index] - real) > 0.01f) ratios[index] = real
        return bitmap
    }

    override fun onCleared() {
        val open = pages ?: return
        app.launch { open.close() }
    }

    private companion object { const val LOOKED_AT = 60 }
}
