package id.rak.app.data.storage

import id.rak.app.core.FileKind
import id.rak.app.data.files.FileEntry

/** PRD §7.1. What utiefile can read is counted, the rest of the used space belongs to apps and the system. */
fun usageOf(used: Long, readable: Map<FileKind, Long>): Map<FileKind, Long> {
    val counted = FileKind.entries.filter { it != FileKind.App }.associateWith { readable[it] ?: 0 }
    return FileKind.entries.associateWith { counted[it] ?: (used - counted.values.sum()).coerceAtLeast(0) }
}

/** Bytes per kind on the volume [root]. APK files are left out, so they end up with the apps. */
fun readableOf(files: List<FileEntry>, root: String, trashBytes: Long): Map<FileKind, Long> {
    val sums = LongArray(FileKind.entries.size)
    for (file in files) if (!file.isDirectory && file.path.startsWith("$root/")) sums[file.kind.ordinal] += file.size
    sums[FileKind.Other.ordinal] += trashBytes
    return FileKind.entries.filter { it != FileKind.App }.associateWith { sums[it.ordinal] }
}
