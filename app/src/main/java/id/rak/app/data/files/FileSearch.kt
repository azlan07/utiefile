package id.rak.app.data.files

import id.rak.app.core.foldForSearch

/** Finds files by name. Built once per visit to the search screen, then every letter typed is only a walk through memory. */
class FileSearch(files: List<FileEntry>) {
    private val newestFirst = files.sortedByDescending { it.modifiedAt }
    private val names = Array(files.size) { newestFirst[it].sortKey }

    /** All words must be in the name. Names that begin with the text come first, then words that begin with it, then the rest. */
    fun find(text: String): List<FileEntry> {
        val words = wordsOf(text)
        if (words.isEmpty()) return emptyList()
        val ranked = List(3) { mutableListOf<FileEntry>() }
        for (i in names.indices) {
            val name = names[i]
            if (words.all { it in name }) ranked[rank(name, words.first())] += newestFirst[i]
        }
        return ranked.flatten()
    }

    private fun rank(name: String, word: String): Int {
        val at = name.indexOf(word)
        return if (at == 0) 0 else if (!name[at - 1].isLetterOrDigit()) 1 else 2
    }
}

internal fun wordsOf(text: String) = foldForSearch(text.trim()).split(' ').filter { it.isNotEmpty() }
