package id.rak.app.data.files

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore.Files.FileColumns
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

@Suppress("DEPRECATION") // paths, as in the class under test
@RunWith(RobolectricTestRunner::class)
class MediaStoreFilesTest {
    @get:Rule val folder = TemporaryFolder()

    /** Android's table. */
    private val table = object : ContentProvider() {
        val rows = mutableListOf<Map<String, Any?>>()
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?) =
            MatrixCursor(projection!!).apply { rows.forEach { row -> addRow(projection.map { row[it] }) } }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }

    @Before
    fun setUp() = ShadowContentResolver.registerProviderInternal("media", table)

    private fun read() = MediaStoreFiles(RuntimeEnvironment.getApplication()) { listOf(folder.root.path) }.read()!!.associateBy { it.name }

    @Test // AC-02-10
    fun `size, date and day of arrival come from the table, and a folder is a folder`() {
        val inside = File(folder.root, "Foto").apply { mkdir() }
        table.rows += mapOf(FileColumns.DATA to inside.path, FileColumns.DATE_MODIFIED to 7L)
        table.rows += mapOf(FileColumns.DATA to "${inside.path}/a.jpg", FileColumns.MIME_TYPE to "image/jpeg", FileColumns.SIZE to 77L, FileColumns.DATE_MODIFIED to 8L, FileColumns.DATE_ADDED to 9L)
        val files = read()
        assertEquals(FileEntry(inside.path, "Foto", true, 0, 7000), files["Foto"])
        assertEquals(FileEntry("${inside.path}/a.jpg", "a.jpg", false, 77, 8000, addedAt = 9000), files["a.jpg"])
    }
}
