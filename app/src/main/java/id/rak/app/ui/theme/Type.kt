package id.rak.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import id.rak.app.R

/** Archivo is one variable font: weight 100..900, width 62..125. */
@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = FontFamily(
    Font(
        R.font.archivo,
        FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    ),
)

private fun style(
    weight: Int,
    width: Float,
    size: Int,
    line: Int,
    tracking: Float = 0f,
    features: String? = null,
    lineBreak: LineBreak = LineBreak.Unspecified,
) =
    TextStyle(
        fontFamily = archivo(weight, width),
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = tracking.sp,
        fontFeatureSettings = features,
        lineBreak = lineBreak,
    )

object RakType {
    val brand = style(750, 118f, 22, 28, -0.3f)
    val displayTitle = style(700, 112f, 30, 36, -0.4f, lineBreak = LineBreak.Heading)
    val playerTitle = style(700, 112f, 28, 34, -0.4f, lineBreak = LineBreak.Heading)
    val sheetTitle = style(700, 110f, 22, 28, lineBreak = LineBreak.Heading)
    val section = style(700, 106f, 17, 24)
    val rowTitle = style(600, 100f, 16, 22)
    val playerArtist = style(400, 100f, 17, 24)
    val body = style(400, 100f, 16, 24, lineBreak = LineBreak.Paragraph)
    val rowMeta = style(400, 100f, 14, 20, features = "tnum", lineBreak = LineBreak.Paragraph)
    val button = style(650, 100f, 16, 22)
    val segment = style(600, 92f, 15, 20)
    val spine = style(700, 78f, 17, 20)
    val spineMeta = style(600, 75f, 14, 18, features = "tnum")
    val fileTile = style(750, 70f, 13, 16)
    val crumb = style(500, 100f, 14, 20)
    val crumbHere = style(650, 100f, 14, 20)
    val barLabel = style(600, 92f, 13, 16)
    val gridName = style(600, 90f, 13, 18)
    val newFileMeta = style(400, 92f, 12, 16)
}

/** So that stock Material components also render in Archivo. */
internal val RakTypography = Typography(
    headlineSmall = RakType.sheetTitle,
    titleLarge = RakType.sheetTitle,
    titleMedium = RakType.section,
    bodyLarge = RakType.body,
    bodyMedium = RakType.rowMeta,
    bodySmall = RakType.rowMeta,
    labelLarge = RakType.button,
    labelMedium = RakType.segment,
)

/** Text so large that what usually stands side by side has to go below each other. */
@Composable
@ReadOnlyComposable
fun hasLargeText(): Boolean = LocalDensity.current.fontScale > 1.3f
