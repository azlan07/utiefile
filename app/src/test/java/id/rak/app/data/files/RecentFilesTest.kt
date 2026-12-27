package id.rak.app.data.files

import androidx.room.Room
import id.rak.app.data.db.RakDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class RecentFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), RakDatabase::class.java).build()
    private var now = 1_000L
    private val recents = RecentFiles(database.recents()) { now++ }

    @After fun close() = database.close()

    private fun file(name: String) = File(folder.root, name).apply { parentFile!!.mkdirs(); writeText("x") }.path
    private suspend fun shown() = recents.files.first().map { it.name }

    @Test
    fun `the newest comes first, once, and what is gone is not shown`() = runBlocking {
        val paths = listOf("a", "b", "c").map { file(it) }
        paths.forEach { recents.opened(it) }
        recents.opened(paths[0])
        assertEquals(listOf("a", "c", "b"), shown())
        File(paths[2]).delete()
        recents.onPathsChanged(listOf(PathChange(paths[2], null)))
        assertEquals(listOf("a", "b"), shown())
    }

    @Test
    fun `at most 20 are shown`() = runBlocking {
        repeat(130) { recents.opened(file("f$it")) }
        assertEquals(List(20) { "f${129 - it}" }, shown())
        assertEquals(100, database.recents().count())
    }

    @Test
    fun `renaming and moving in utiefile keeps the place, also for a folder above, whose name may hold any letter`() = runBlocking {
        val a = file("dir_1%/a"); val b = file("dirX1%/b")
        recents.opened(a); recents.opened(b)
        File(folder.root, "dir_1%").renameTo(File(folder.root, "baru"))
        recents.onPathsChanged(listOf(PathChange("${folder.root}/dir_1%", "${folder.root}/baru")))
        assertEquals(listOf("b", "a"), shown())
        assertEquals("${folder.root}/baru/a", recents.files.first()[1].path)
        // Onto a name that is in the list as well.
        File(b).renameTo(File("${folder.root}/baru/a"))
        recents.onPathsChanged(listOf(PathChange(b, "${folder.root}/baru/a")))
        assertEquals(listOf("a"), shown())
    }
}
