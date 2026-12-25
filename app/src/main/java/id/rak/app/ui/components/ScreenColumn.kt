package id.rak.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** Screen with a large title above short, scrolling content. */
@Composable
fun ScreenColumn(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            title,
            Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 26.dp, bottom = 8.dp).semantics { heading() },
            style = RakType.displayTitle,
        )
        content()
    }
}
