package id.rak.app.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi

/** Which composables of utiefile ran while [block] did, with how often. */
@OptIn(InternalComposeTracingApi::class)
internal fun composedDuring(block: () -> Unit): Map<String, Int> {
    val counts = sortedMapOf<String, Int>()
    var on = true
    Composer.setTracer(object : CompositionTracer {
        override fun isTraceInProgress() = on
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if (info.startsWith("id.rak.")) counts.merge(info.substringBefore(" (").removePrefix("id.rak.app.ui."), 1, Int::plus)
        }
        override fun traceEventEnd() = Unit
    })
    try { block() } finally { on = false }
    return counts
}
