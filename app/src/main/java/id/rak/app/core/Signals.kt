package id.rak.app.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * Listens from this very call on. Operators like debounce and collectLatest only begin when a thread is free, and lose what
 * happens before. Signals that nobody has taken yet become one.
 */
fun Flow<Unit>.signalsIn(scope: CoroutineScope): Flow<Unit> {
    val signals = Channel<Unit>(Channel.CONFLATED)
    scope.launch(start = CoroutineStart.UNDISPATCHED) { collect { signals.send(Unit) } }
    return signals.receiveAsFlow()
}
