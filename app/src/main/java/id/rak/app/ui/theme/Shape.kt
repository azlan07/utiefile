package id.rak.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object RakShape {
    val spine = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
    val tile = RoundedCornerShape(6.dp)
    val segment = RoundedCornerShape(10.dp)
    val box = RoundedCornerShape(12.dp)
    val barAction = RoundedCornerShape(14.dp)
    val action = RoundedCornerShape(16.dp)
    val fab = RoundedCornerShape(20.dp)
    val selectionHeader = RoundedCornerShape(24.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val full = CircleShape
}

object RakSpace {
    /** Distance from the screen edge to content. */
    val edge = 24.dp
}
