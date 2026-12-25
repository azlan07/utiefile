package id.rak.app.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import id.rak.app.data.db.RakDatabase
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class QueueStoreTest {
    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), RakDatabase::class.java).build()

    @After fun close() = database.close()

    @Test // AC-11-5
    fun `a player that starts while the last one is still saving waits for it`() = runBlocking {
        val slow = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                delay(100)
                return transform(data.value).also { data.value = it }
            }
        }
        val store = QueueStore(database.queue(), slow, { true })
        store.saveQueue(listOf(QueueStore.Entry("/m/a", 0)))
        launch(start = CoroutineStart.UNDISPATCHED) { store.savePlace(QueueStore.Place(0, 12_000, shuffled = false, repeatMode = 0)) }
        assertEquals(12_000L, store.load()!!.place.positionMs)
    }
}
