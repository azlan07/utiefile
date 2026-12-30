package id.rak.app.ui.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertTrue

/** What DESIGN §6 asks of every screen, for fingers, TalkBack and large text. */
internal fun ComposeContentTestRule.assertAccessible(name: String) {
    val problems = accessibilityProblems()
    assertTrue("$name:\n${problems.joinToString("\n")}", problems.isEmpty())
}

/** Names that people gave to their files, folders, songs and albums. They may be long, and the rows shorten them. */
private val OWN_NAMES = Regex(""".+\.[a-z0-9]{3,4}|(Rekaman|Liburan) .+|.+, (Peron Tiga|Rumah Lama|Musim Tanam|Sisi B)|WhatsApp Documents|Artis tidak dikenal|Kebun Belakang|Stasiun Terakhir""")

private fun ComposeContentTestRule.accessibilityProblems(): List<String> {
    val problems = mutableListOf<String>()
    val dp = density.density
    fun walk(node: SemanticsNode, act: (SemanticsNode) -> Unit) { act(node); node.children.forEach { walk(it, act) } }

    for (root in onAllNodes(isRoot()).fetchSemanticsNodes()) walk(root) { node ->
        val config = node.config
        val touched = SemanticsActions.OnClick in config || SemanticsActions.SetProgress in config || SemanticsActions.SetText in config
        if (!touched) return@walk
        val label = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString().ifBlank { config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } }
        if (label.isBlank()) problems += "no name: ${config.getOrNull(SemanticsProperties.TestTag) ?: node.boundsInRoot}"
        val width = node.size.width / dp
        val height = node.size.height / dp
        val spine = width >= 30 && height >= 138
        if ((width < 47.9f || height < 47.9f) && !spine) problems += "small: \"$label\" ${width.toInt()} x ${height.toInt()} dp"
    }
    for (root in onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()) walk(root) { node ->
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        for (layout in results) {
            val text = layout.layoutInput.text.text
            if (layout.multiParagraph.didExceedMaxLines || (0 until layout.lineCount).any(layout::isLineEllipsized)) if (!OWN_NAMES.matches(text)) problems += "cut: \"$text\""
            for (line in 0 until layout.lineCount - 1) {
                val end = layout.getLineEnd(line)
                if (end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()) problems += "broken word: \"$text\" after \"${text.substring(0, end)}\""
            }
        }
    }
    return problems
}
