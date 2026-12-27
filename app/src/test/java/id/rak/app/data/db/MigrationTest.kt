package id.rak.app.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Whoever used an earlier utiefile keeps playlists, Trash and queue. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun createOld(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(File("schemas/${RakDatabase::class.java.name}/$version.json").readText()).jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath("rak.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (table in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val name = table.getValue("tableName").jsonPrimitive.content
                db.execSQL(table.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", name))
                table["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", name)) }
            }
            for (query in schema.getValue("setupQueries").jsonArray) db.execSQL(query.jsonPrimitive.content)
            fill(db)
            db.version = version
        }
    }

    @Test
    fun `what version 1 has stored is still there`() = runBlocking {
        createOld(1) {
            it.execSQL("INSERT INTO trash VALUES ('a', '/s/foto.jpg', '/s', 5, 0, 1000)")
            it.execSQL("INSERT INTO playlist (id, name, createdAt) VALUES (7, 'Pagi', 1)")
        }
        val database = RakDatabase.open(context)
        assertEquals("/s/foto.jpg", database.trash().all().single().originalPath)
        assertEquals(emptyList<TransferEntity>(), database.transfers().all())
        database.close()
    }
}
