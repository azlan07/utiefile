package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace

/** Where a row stands in its block. The outer corners of a block are round, those between its rows almost square. */
@Immutable
data class Place(val first: Boolean, val last: Boolean) {
    companion object {
        val Only = Place(first = true, last = true)

        /** Row [index] out of [count]. */
        fun of(index: Int, count: Int) = Place(index == 0, index == count - 1)
    }
}

/** How far a block stays away from the edge of the screen. */
private val MARGIN = 8.dp

/** From the edge of a block to its words, which so stand exactly below the title of the page. */
val BlockEdge = RakSpace.edge - MARGIN

private val GAP = 2.dp

/** Rows that belong together form one light block with fine gaps. This is one row of it. */
@Composable
fun Modifier.inBlock(place: Place): Modifier {
    val top = if (place.first) 20.dp else 4.dp
    val bottom = if (place.last) 20.dp else 4.dp
    return padding(start = MARGIN, end = MARGIN, bottom = if (place.last) 0.dp else GAP).clip(RoundedCornerShape(top, top, bottom, bottom)).background(LocalRakColors.current.surface)
}

/** A block whose rows are known beforehand. They bring no ground of their own. */
@Composable
fun Block(modifier: Modifier = Modifier, rows: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(horizontal = MARGIN).clip(RakShape.fab), Arrangement.spacedBy(GAP), content = rows)

/** The ground of a row inside a [Block]. */
@Composable
fun Modifier.blockRow(): Modifier = clip(RoundedCornerShape(4.dp)).background(LocalRakColors.current.surface)
