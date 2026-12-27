package id.rak.app.data.cloud.drive

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Status
import id.rak.app.data.cloud.CloudHttp
import id.rak.app.data.cloud.FakeResponse
import id.rak.app.data.cloud.TransferQueue
import id.rak.app.data.db.RakDatabase
import id.rak.app.data.files.ConflictChoice
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileFixture
import id.rak.app.data.files.Hold
import id.rak.app.data.files.NameError
import id.rak.app.data.files.NameOutcome
import id.rak.app.data.files.Operation
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.Phase
import id.rak.app.data.files.Summary
import id.rak.app.data.files.TransferError
import id.rak.app.data.prefs.CloudSettings
import id.rak.app.data.prefs.SecretStore
import java.io.File
import java.io.IOException
import java.nio.file.Files
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** FR-18 against a Drive that behaves badly on request. */
@RunWith(RobolectricTestRunner::class)
class DriveTest {
    @get:Rule val folder = TemporaryFolder()
    private val drive = FakeDrive()
    private val google = FakeGoogle()
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), RakDatabase::class.java).build()
    private val secret = KeyGenerator.getInstance("AES").generateKey()
    private val hold = MutableStateFlow<Hold?>(null)
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var fx: FileFixture
    private lateinit var settings: CloudSettings
    private lateinit var auth: DriveAuth
    private lateinit var api: DriveApi
    private lateinit var repository: DriveRepository
    private lateinit var transfers: DriveTransfers
    private lateinit var operations: OperationManager
    private lateinit var queue: TransferQueue
    private var now = 1_000L

    @Before
    fun setUp() {
        fx = FileFixture(folder)
        settings = CloudSettings(PreferenceDataStoreFactory.create { folder.root.resolve("cloud.preferences_pb") }, SecretStore { secret })
        auth = DriveAuth(google, settings, drive.server.url)
        api = DriveApi(CloudHttp(listOf(auth)))
        repository = DriveRepository(api, database.cloud()) { now }
        transfers = DriveTransfers(api, repository, database.cloud(), database.transfers(), fx.operator)
        restart()
    }

    @After
    fun tearDown() { scope.cancel(); drive.close(); database.close() }

    /** Android ends utiefile in the middle of something, and the owner opens it again. A process that ends does not tidy up, a scope that is cancelled does. */
    private suspend fun killAndRestart() {
        val rows = database.transfers().all()
        scope.coroutineContext.job.cancelAndJoin()
        assertEquals(emptyList<Any>(), database.transfers().all())
        database.transfers().add(rows)
        restart()
    }

    private fun restart() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        operations = OperationManager(scope, { }, { }, System::currentTimeMillis)
        queue = TransferQueue(database.transfers(), operations, fx.operator, fx.disk, listOf(transfers), { _, _ -> hold }, auth::awaitSignIn)
    }

    private suspend fun waitFor(id: Long? = null, what: (Phase) -> Boolean): Phase = withTimeout(20_000) {
        operations.operations.mapNotNull { all: List<Operation> -> all.firstOrNull { id == null || it.id == id }?.phase }.first(what)
    }

    private suspend fun waitForHold(hold: Hold) = waitFor { (it as? Phase.Running)?.progress?.hold == hold }

    private suspend fun end(id: Long? = null): Phase = waitFor(id) { it.ended }

    private fun local(name: String, text: String) = fx.file(fx.phone.resolve(name), text).toString()

    private suspend fun upload(vararg paths: String, to: String = DRIVE_ROOT) = transfers.upload(queue, paths.toList(), to, "Google Drive")

    private suspend fun entry(name: String, parent: String = DRIVE_ROOT): FileEntry { repository.refresh(parent); return repository.entries(parent).first().first { it.name == name } }

    @Test // AC-18-1
    fun `a long folder arrives page by page, to its end`() = runBlocking {
        repeat(250) { drive.add("File $it.txt") }
        drive.pageSize = 100
        repository.refresh(DRIVE_ROOT)
        assertEquals(250, repository.entries(DRIVE_ROOT).first().size)
        assertEquals(1_000L, repository.fetchedAt(DRIVE_ROOT).first())
        drive.items.remove("i7")
        now++
        repository.refresh(DRIVE_ROOT)
        assertEquals("what is gone from Drive goes here too", 249, repository.entries(DRIVE_ROOT).first().size)
    }

    @Test // AC-18-3
    fun `without a connection what was seen stays`() = runBlocking {
        drive.add("a.txt", content = "halo")
        repository.refresh(DRIVE_ROOT)
        drive.server.dead = true
        now++
        assertThrows(IOException::class.java) { runBlocking { repository.refresh(DRIVE_ROOT) } }
        val entry = repository.entries(DRIVE_ROOT).first().single()
        assertEquals("a.txt" to 4L, entry.name to entry.size)
        assertEquals(1_000L, repository.fetchedAt(DRIVE_ROOT).first())
    }

    @Test
    fun `a folder that breaks off in the middle forgets nothing`() = runBlocking {
        repeat(30) { drive.add("File $it.txt") }
        repository.refresh(DRIVE_ROOT)
        drive.pageSize = 10
        now++
        drive.failures += listOf(FakeResponse(500, "{}"))
        assertThrows(IOException::class.java) { runBlocking { repository.refresh(DRIVE_ROOT) } }
        assertEquals(30, repository.entries(DRIVE_ROOT).first().size)
    }

    @Test
    fun `folders, names and Drive's bin`() = runBlocking {
        repository.refresh(DRIVE_ROOT)
        val folder = (repository.createFolder(DRIVE_ROOT, " Kuliah ") as NameOutcome.Done).path.driveId!!
        assertEquals("Kuliah", drive.items.getValue(folder).name)
        assertEquals(NameOutcome.Failed(NameError.Taken), repository.createFolder(DRIVE_ROOT, "Kuliah"))
        val sub = (repository.createFolder(folder, "Semester 1") as NameOutcome.Done).path.driveId!!
        assertEquals(listOf(folder to "Kuliah", sub to "Semester 1"), repository.trail(sub))
        repository.rename(folder, "Kampus")
        assertEquals("Kampus", repository.entries(DRIVE_ROOT).first().single().name)
        assertEquals(emptyList<String>(), repository.trash(repository.entries(DRIVE_ROOT).first()).failed)
        assertTrue(drive.items.getValue(folder).trashed)
        assertEquals(emptyList<FileEntry>(), repository.entries(DRIVE_ROOT).first())
    }

    @Test
    fun `deleting a shortcut leaves what it leads to alone`() = runBlocking {
        val real = drive.folder("Asli", parent = "elsewhere")
        drive.add("isi.txt", parent = real.id, content = "isi")
        val shortcut = drive.add("Pintasan", type = "application/vnd.google-apps.shortcut", target = real.id to FOLDER_TYPE)
        val entry = entry("Pintasan")
        assertTrue(entry.isDirectory)
        assertEquals("isi.txt", entry("isi.txt", parent = entry.path.driveId!!).name)
        repository.trash(listOf(entry))
        assertTrue(shortcut.trashed)
        assertFalse(real.trashed)
    }

    @Test
    fun `search finds names with quotes in them`() = runBlocking {
        drive.add("It's me.mp3", parent = "far away")
        assertEquals(listOf("It's me.mp3"), repository.these(repository.search("it's")).first().map { it.name })
    }

    @Test // AC-18-2
    fun `a broken upload goes on where it stopped`() = runBlocking {
        val path = local("film.bin", "x".repeat(300_000))
        drive.server.cutBodyAfter = 100_000
        assertEquals(Phase.Done(Summary(done = 1)), end(upload(path)))
        assertEquals(300_000, drive.named("film.bin").single().content.size)
        assertEquals("bytes 100000-299999/300000", drive.sent.last()["content-range"])
        assertEquals(emptyList<Any>(), database.transfers().all())
    }

    @Test // AC-18-2
    fun `an upload goes on after utiefile was ended`() = runBlocking {
        val path = local("film.bin", "x".repeat(300_000))
        drive.server.cutBodyAfter = 100_000
        drive.server.partial.let { before -> drive.server.partial = { before!!(it); drive.server.dead = true } }
        upload(path)
        waitForHold(Hold.Unreachable)
        killAndRestart()
        drive.server.dead = false
        queue.resume()
        assertEquals(Phase.Done(Summary(done = 1)), end())
        assertEquals("bytes 100000-299999/300000", drive.sent.last()["content-range"])
        assertEquals(1, drive.named("film.bin").size)
    }

    @Test
    fun `when Drive has forgotten the upload it starts again`() = runBlocking {
        val path = local("a.bin", "x".repeat(100_000))
        drive.server.cutBodyAfter = 50_000
        drive.server.partial = { drive.forgetSessions() }
        assertEquals(Phase.Done(Summary(done = 1)), end(upload(path)))
        assertEquals(100_000, drive.named("a.bin").single().content.size)
    }

    @Test
    fun `a file that changed in the meantime is sent whole`() = runBlocking {
        val path = local("a.txt", "x".repeat(100_000))
        drive.server.cutBodyAfter = 50_000
        drive.server.partial.let { before -> drive.server.partial = { before!!(it); drive.server.dead = true } }
        upload(path)
        waitForHold(Hold.Unreachable)
        killAndRestart()
        File(path).writeText("baru")
        drive.server.dead = false
        queue.resume()
        end()
        assertEquals("baru", drive.named("a.txt").single().content.decodeToString())
    }

    @Test // PRD 7.2
    fun `a taken name in Drive asks, and keeping both makes a new name`() = runBlocking {
        val old = drive.add("a.txt", content = "lama")
        val path = local("a.txt", "baru")
        var id = upload(path)
        waitFor { it is Phase.NeedsAnswer }
        operations.answer(id, ConflictChoice.KeepBoth, applyToAll = false)
        end(id)
        assertEquals("baru", drive.named("a (1).txt").single().content.decodeToString())
        id = upload(path)
        waitFor(id) { it is Phase.NeedsAnswer }
        operations.answer(id, ConflictChoice.Replace, applyToAll = false)
        end(id)
        assertEquals("baru", old.content.decodeToString())
        id = upload(path)
        waitFor(id) { it is Phase.NeedsAnswer }
        operations.answer(id, ConflictChoice.Skip, applyToAll = false)
        assertEquals(Phase.Done(Summary(skipped = 1)), end(id))
    }

    @Test
    fun `a folder goes up with everything in it and joins one of the same name`() = runBlocking {
        local("Kuliah/a.txt", "a")
        local("Kuliah/Tugas/b.txt", "b")
        val known = drive.folder("Kuliah")
        assertEquals(Phase.Done(Summary(done = 2)), end(upload(fx.phone.resolve("Kuliah").toString())))
        assertEquals(1, drive.named("Kuliah").size)
        assertEquals(known.id, drive.named("a.txt").single().parent)
        assertEquals(known.id, drive.named("Tugas").single().parent)
        assertEquals(drive.named("Tugas").single().id, drive.named("b.txt").single().parent)
    }

    @Test
    fun `a folder comes down, documents as PDF, and a broken file goes on where it stopped`() = runBlocking {
        val kuliah = drive.folder("Kuliah")
        drive.add("besar.bin", kuliah.id, "x".repeat(200_000), "application/octet-stream")
        drive.add("Catatan", kuliah.id, type = "application/vnd.google-apps.document")
        drive.cutDownloadAfter = 70_000
        val id = transfers.download(queue, listOf(entry("Kuliah")), fx.phone.toString(), "Memori internal")
        assertEquals(Phase.Done(Summary(done = 2)), end(id))
        val tree = fx.tree(fx.phone)
        assertEquals(200_000, tree["Kuliah/besar.bin"]!!.length)
        assertEquals("PDF Catatan", tree["Kuliah/Catatan.pdf"])
        assertTrue(drive.server.requests.any { it["range"]?.startsWith("bytes=") == true })
        assertEquals(1_777_629_600_000, Files.getLastModifiedTime(fx.phone.resolve("Kuliah/besar.bin")).toMillis())
        assertEquals(emptyList<Any>(), fx.leftovers())
    }

    @Test
    fun `a download that does not fit is refused before it starts`() = runBlocking {
        drive.add("besar.bin", content = "x".repeat(1_000))
        fx.disk.free = 400
        val id = transfers.download(queue, listOf(entry("besar.bin")), fx.phone.toString(), "Memori internal")
        assertEquals(Phase.Failed(TransferError.NoSpace(600)), end(id))
        assertEquals(emptyList<Any>(), database.transfers().all())
    }

    @Test
    fun `without internet a transfer waits and then goes on by itself`() = runBlocking {
        hold.value = Hold.Offline
        val id = upload(local("a.txt", "a"))
        waitForHold(Hold.Offline)
        assertEquals(0, drive.server.requests.size)
        hold.value = null
        assertEquals(Phase.Done(Summary(done = 1)), end(id))
    }

    @Test
    fun `one bad file does not stop the others, a full account does`() = runBlocking {
        repository.refresh(DRIVE_ROOT)
        val gone = local("a.txt", "a")
        hold.value = Hold.Offline
        val id = upload(gone, local("b.txt", "b"))
        waitForHold(Hold.Offline)
        File(gone).delete()
        hold.value = null
        assertEquals(Phase.Done(Summary(done = 1, failed = listOf("a.txt"))), end(id))
        drive.failures += FakeResponse(200, """{"files":[]}""") // the look at the folder goes well
        drive.failures += FakeResponse(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""")
        assertEquals(Phase.Failed(TransferError.CloudFull), end(upload(local("c.txt", "c"), local("d.txt", "d"))))
        assertEquals(emptyList<Any>(), database.transfers().all())
    }

    @Test
    fun `what was asked for without internet is not forgotten when utiefile is ended`() = runBlocking {
        hold.value = Hold.Offline
        local("Kuliah/a.txt", "a")
        upload(fx.phone.resolve("Kuliah").toString(), local("b.txt", "b"))
        val second = upload(local("c.txt", "c"))
        val third = upload(local("d.txt", "d"))
        waitForHold(Hold.Offline)
        operations.cancel(third) // while it still waits for its turn
        end(third)
        withTimeout(5_000) { while (database.transfers().all().any { it.name == "d.txt" }) delay(5) }
        assertEquals(Phase.Waiting, operations.operations.value.first { it.id == second }.phase)
        killAndRestart()
        hold.value = null
        queue.resume()
        withTimeout(20_000) { operations.operations.first { all -> all.size == 2 && all.all { it.phase == Phase.Done(Summary(done = it.spec.count)) } } }
        assertEquals(drive.named("Kuliah").single().id, drive.named("a.txt").single().parent)
        assertEquals(listOf(1, 1, 0), listOf("b.txt", "c.txt", "d.txt").map { drive.named(it).size })
    }

    @Test
    fun `cancelling leaves nothing to resume`() = runBlocking {
        hold.value = Hold.Offline
        val id = upload(local("a.txt", "a"))
        waitForHold(Hold.Offline)
        operations.cancel(id)
        assertEquals(Phase.Cancelled, end(id))
        assertEquals(emptyList<Any>(), database.transfers().all())
    }

    @Test
    fun `signing in remembers the account, an old token is replaced without a word`() = runBlocking {
        assertTrue(auth.begin(api::account) is Grant.Token)
        assertEquals("a@b.c", settings.driveAccount.first())
        drive.token = "t2"
        google.grant = { Grant.Token("t2") }
        repository.refresh(DRIVE_ROOT)
        assertEquals(listOf("t1"), google.forgotten)
        assertFalse(auth.needsSignIn.value)
    }

    @Test // AC-18-7
    fun `a Drive API that is switched off is told apart from a lost connection`() = runBlocking {
        drive.failures += FakeResponse(403, """{"error":{"code":403,"errors":[{"reason":"accessNotConfigured"}],"status":"PERMISSION_DENIED"}}""")
        assertEquals(Grant.Refused(SignInTrouble.ApiOff), auth.begin(api::account))
        drive.failures += FakeResponse(403, """{"error":{"code":403,"errors":[{"reason":"insufficientPermissions"}]}}""")
        assertEquals(Grant.Refused(SignInTrouble.Unknown, "403 insufficientPermissions"), auth.begin(api::account))
        drive.failures += FakeResponse(503, "")
        assertEquals(Grant.Refused(SignInTrouble.Offline), auth.begin(api::account))
        assertNull(settings.driveAccount.first())
    }

    @Test // AC-18-7
    fun `what Google says becomes a trouble with a way out`() {
        fun of(code: Int, text: String?) = refusal(ApiException(Status(code, text)))
        assertEquals(Grant.Refused(SignInTrouble.NotSetUp), of(10, null))
        assertEquals(Grant.Refused(SignInTrouble.NotSetUp), of(8, "[28444] Developer console is not set up correctly."))
        assertEquals(Grant.Refused(SignInTrouble.Unknown, "8"), of(8, null))
        assertEquals(Grant.Refused(SignInTrouble.Unknown, "13, 28000"), of(13, "[28000] Something else"))
        assertEquals(Grant.Refused(SignInTrouble.Offline), of(7, null))
        // Whoever closes Google's screen was not refused.
        assertEquals(Grant.Refused(SignInTrouble.Cancelled), PlayGoogleAccess(ApplicationProvider.getApplicationContext()).resultOf(null))
    }

    @Test // AC-18-5
    fun `withdrawn access asks to sign in again, keeps the list and holds transfers`() = runBlocking {
        drive.add("a.txt")
        auth.begin(api::account)
        repository.refresh(DRIVE_ROOT)
        drive.token = "t2"
        google.grant = { Grant.Refused(SignInTrouble.Unknown) }
        now++
        assertThrows(IOException::class.java) { runBlocking { repository.refresh(DRIVE_ROOT) } }
        assertTrue(auth.needsSignIn.value)
        assertEquals(1, repository.entries(DRIVE_ROOT).first().size)
        val id = upload(local("b.txt", "b"))
        waitForHold(Hold.SignIn)
        google.grant = { Grant.Token("t2") }
        auth.begin(api::account)
        assertFalse(auth.needsSignIn.value)
        assertEquals(Phase.Done(Summary(done = 1)), end(id))
    }

    @Test // AC-18-4
    fun `disconnecting tells Google, stops transfers and forgets the lists`() = runBlocking {
        drive.add("a.txt")
        auth.begin(api::account)
        repository.refresh(DRIVE_ROOT)
        hold.value = Hold.Offline
        val id = upload(local("b.txt", "b"))
        waitForHold(Hold.Offline)
        queue.forget(DRIVE)
        assertTrue(auth.disconnect())
        repository.forget()
        assertEquals(Phase.Cancelled, end(id))
        assertEquals("a@b.c", google.revoked)
        assertNull(settings.driveAccount.first())
        assertEquals(emptyList<FileEntry>(), repository.entries(DRIVE_ROOT).first())
        assertNull(repository.fetchedAt(DRIVE_ROOT).first())
    }
}
