package id.rak.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-440dpi")
class TokenScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Composable
    private fun Tokens() {
        val colors = LocalRakColors.current
        Column(
            Modifier.testTag("tokens").background(colors.ground).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Sisa 43,8 GB", style = RakType.displayTitle)
            Text("Menyalin 3 file", style = RakType.sheetTitle)
            Text("Terakhir dibuka", style = RakType.section)
            Text("Brosur_Rumah.pdf", style = RakType.rowTitle)
            Text("11,2 MB, hari ini", style = RakType.rowMeta, color = colors.inkMuted)
            for ((width, style) in listOf("70" to RakType.fileTile, "78" to RakType.spine, "100" to RakType.rowTitle, "112" to RakType.displayTitle)) {
                Text("Lebar $width", style = style.copy(fontSize = RakType.section.fontSize), modifier = Modifier.testTag("width$width"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for ((kind, spine) in colors.spines) {
                    Box(Modifier.weight(1f).height(56.dp).background(spine.fill, RakShape.spine), Alignment.Center) {
                        Text(kind.name.take(4), color = spine.on, style = RakType.spine)
                    }
                }
            }
        }
    }

    @Test
    fun light() {
        compose.setContent { RakTheme(ThemeMode.Light) { Tokens() } }
        compose.onNodeWithTag("tokens").captureRoboImage("src/test/screenshots/tokens_light.png")
    }

    @Test
    fun dark() {
        compose.setContent { RakTheme(ThemeMode.Dark) { Tokens() } }
        compose.onNodeWithTag("tokens").captureRoboImage("src/test/screenshots/tokens_dark.png")
    }

    /** Fails if the variable font's width axis is ignored: "Lebar 70" would be as wide as "Lebar 78". */
    @Test
    fun `the four widths really differ`() {
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                Column {
                    for ((tag, style) in listOf("70" to RakType.fileTile, "78" to RakType.spine, "100" to RakType.rowTitle, "112" to RakType.displayTitle)) {
                        Text("Lebar huruf", style = style.copy(fontSize = RakType.section.fontSize, letterSpacing = RakType.section.letterSpacing), modifier = Modifier.testTag(tag))
                    }
                }
            }
        }
        val widths = listOf("70", "78", "100", "112").map { compose.onNodeWithTag(it).fetchSemanticsNode().size.width }
        assertTrue("widths were $widths", widths.zipWithNext().all { (a, b) -> b > a * 1.04 })
    }
}
