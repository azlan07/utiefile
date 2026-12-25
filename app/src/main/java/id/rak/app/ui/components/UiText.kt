package id.rak.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import id.rak.app.core.Formatters

/** A message a ViewModel can hold without a Context. An argument may be another UiText, a number is a count. */
data class UiText(@param:StringRes val id: Int, val args: List<Any> = emptyList()) {
    constructor(@StringRes id: Int, first: Any, vararg rest: Any) : this(id, listOf(first, *rest))
}

@Composable
fun UiText.text(): String = stringResource(id, *args.map { when (it) { is UiText -> it.text(); is Int -> Formatters.count(it); else -> it } }.toTypedArray())
