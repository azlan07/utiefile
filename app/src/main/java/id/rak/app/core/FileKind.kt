package id.rak.app.core

/** The six groups shown on the shelf. Colours for each live in the theme. */
enum class FileKind {
    Photo, Video, App, Audio, Other, Document;

    companion object {
        /** By extension only, so that a folder with thousands of files lists without opening any. */
        fun of(name: String): FileKind = byExtension[name.substringAfterLast('.', "").lowercase()] ?: Other
    }
}

private val byExtension: Map<String, FileKind> = buildMap {
    fun add(kind: FileKind, extensions: String) = extensions.split(' ').forEach { put(it, kind) }
    add(FileKind.Photo, "jpg jpeg png gif webp heic heif avif bmp dng raw cr2 nef arw svg tif tiff")
    add(FileKind.Video, "mp4 mkv webm mov avi 3gp 3g2 m4v ts mts m2ts flv wmv mpg mpeg")
    add(FileKind.Audio, "mp3 flac m4a aac ogg oga opus wav wma amr mid midi aiff aif ape mka m4b")
    add(FileKind.App, "apk apks xapk apkm aab")
    add(FileKind.Document, "pdf doc docx xls xlsx ppt pptx odt ods odp rtf txt md csv epub mobi azw3 html htm xml json log srt vtt lrc")
}
