package id.rak.app.data.vault

import id.rak.app.data.files.Conflict
import id.rak.app.data.files.ConflictChoice
import id.rak.app.data.files.FileFixture
import id.rak.app.data.files.FileRepository
import id.rak.app.data.files.Listing
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.TransferOutcome
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VaultTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var files: FileFixture
    private val device = FakeDeviceLock()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var now = 0L
    private val changes = mutableListOf<PathChange>()
    private lateinit var vault: Vault

    private fun vaultOn(root: Path, name: String = "app") = Vault(files.disk, { root.toString() }, files.operator, device, folder.root.resolve(name).also { it.mkdirs() }, folder.root.resolve("$name-view"), scope, { now }, rounds = 1_000)

    @Before
    fun create() {
        files = FileFixture(folder)
        vault = vaultOn(files.phone)
    }

    @After fun stop() = scope.cancel()

    private val dir get() = files.phone.resolve(".utiefile-terkunci")
    private fun open(vault: Vault = this.vault) = vault.state.value as VaultState.Open
    private fun names() = open().files.map { it.meta.name }.sorted()
    private suspend fun add(vararg paths: Path) = vault.key()!!.let { key -> vault.add(key, paths.map { it.toString() }, {}, changes::add) }
    private suspend fun takeOut(vararg names: String, answer: ConflictChoice = ConflictChoice.KeepBoth): TransferOutcome = vault.takeOut(vault.key()!!, open().files.filter { it.meta.name in names }, { answer }, {}, changes::add)
    private fun lockedFiles() = Files.list(dir).use { all -> all.filter { it.toString().endsWith(".utk") }.toList() }
    /** Everything the owner sees. */
    private fun tree(root: Path = files.phone) = files.tree(root).filterKeys { !it.startsWith(".utiefile-terkunci") }
    private fun failed(outcome: TransferOutcome) = (outcome as TransferOutcome.Finished).summary.failed

    @Test // AC-23-1, AC-23-4
    fun `a file goes in and comes back to its folder as it was`() = runBlocking {
        val letter = files.file(files.phone.resolve("Dokumen/surat.txt"), "rahasia besar")
        Files.setLastModifiedTime(letter, FileTime.fromMillis(1_600_000_000_000))
        vault.look()
        assertEquals(VaultState.None, vault.state.value)
        assertFalse("too short", vault.create("pendek"))
        assertTrue(vault.create("kata sandi"))
        add(letter)
        assertEquals(mapOf("Dokumen/" to ""), tree())
        assertEquals(listOf(PathChange(letter.toString(), null)), changes)
        assertEquals(listOf("surat.txt"), names())
        for (file in Files.walk(dir).use { it.toList() }.filter { Files.isRegularFile(it) }) {
            assertFalse("surat" in file.toString())
            assertFalse("rahasia" in String(Files.readAllBytes(file), Charsets.ISO_8859_1))
        }
        Files.delete(files.phone.resolve("Dokumen")) // even the folder comes back
        takeOut("surat.txt")
        assertEquals(mapOf("Dokumen/" to "", "Dokumen/surat.txt" to "rahasia besar"), tree())
        assertEquals(1_600_000_000_000, Files.getLastModifiedTime(letter).toMillis())
        assertEquals(emptyList<Path>(), lockedFiles())
        assertEquals(emptyList<Path>(), files.leftovers())
    }

    @Test
    fun `a folder is taken apart and put together again, files from the card too`() = runBlocking {
        files.file(files.phone.resolve("Foto/a.jpg"), "a")
        files.file(files.phone.resolve("Foto/Bali/b.jpg"), "b")
        val onCard = files.file(files.card.resolve("Film/c.mp4"), "c")
        vault.create("kata sandi")
        add(files.phone.resolve("Foto"), onCard)
        assertEquals(emptyMap<String, String>(), tree())
        assertTrue(PathChange(files.phone.resolve("Foto").toString(), null) in changes)
        takeOut("a.jpg", "b.jpg", "c.mp4")
        assertEquals(mapOf("Foto/" to "", "Foto/a.jpg" to "a", "Foto/Bali/" to "", "Foto/Bali/b.jpg" to "b"), tree())
        assertEquals("c", tree(files.card)["Film/c.mp4"])
    }

    @Test // AC-23-4
    fun `a name that is taken again is asked about`() = runBlocking {
        val note = files.file(files.phone.resolve("a.txt"), "lama")
        vault.create("kata sandi")
        add(note)
        files.file(note, "baru")
        var asked: Conflict? = null
        vault.takeOut(vault.key()!!, open().files, { asked = it; ConflictChoice.Skip }, {}, {})
        assertEquals("a.txt", asked!!.existing.name)
        assertEquals("skipped ones stay locked", listOf("a.txt"), names())
        takeOut("a.txt")
        assertEquals(mapOf("a.txt" to "baru", "a (1).txt" to "lama"), tree())
    }

    @Test // AC-23-3
    fun `a write that fails leaves the original and nothing else`() = runBlocking {
        val film = files.file(files.phone.resolve("film.mp4"), "x".repeat(300_000))
        val small = files.file(files.phone.resolve("kecil.txt"), "k")
        vault.create("kata sandi")
        files.disk.failAfter = 100_000
        val outcome = add(film, small)
        assertEquals("one that does not fit stops no other", listOf("film.mp4"), failed(outcome))
        assertEquals(mapOf("film.mp4" to "x".repeat(300_000)), tree())
        assertEquals(listOf("kecil.txt"), names())
        assertEquals(emptyList<Path>(), files.leftovers())
    }

    @Test // AC-23-3
    fun `cancelling half way leaves the original and nothing else`() = runBlocking {
        val film = files.file(files.phone.resolve("film.mp4"), "x".repeat(900_000))
        vault.create("kata sandi")
        lateinit var work: Job
        files.disk.onWrite = { if (it > 200_000) work.cancel() }
        work = scope.async(start = CoroutineStart.LAZY) { add(film) } // awaiting starts it, once onWrite can see it
        assertTrue(try { work.await(); false } catch (_: CancellationException) { true })
        assertEquals(900_000, tree().getValue("film.mp4").length)
        assertEquals(emptyList<Path>(), lockedFiles())
        assertEquals(emptyList<Path>(), files.leftovers())
    }

    @Test
    fun `too little space is said beforehand, one file at a time is enough`() = runBlocking {
        val a = files.file(files.phone.resolve("a.bin"), "x".repeat(6_000))
        val b = files.file(files.phone.resolve("b.bin"), "x".repeat(6_000))
        vault.create("kata sandi")
        files.disk.free = 5_000
        assertEquals(TransferOutcome.Rejected(TransferError.NoSpace(1_000)), add(a, b))
        files.disk.free = 7_000
        assertEquals(emptyList<String>(), failed(add(a, b)))
        files.disk.free = 10_000
        val onCard = listOf("c", "d").map { files.file(files.card.resolve(it), "x".repeat(6_000)) }.toTypedArray()
        assertEquals(TransferOutcome.Rejected(TransferError.NoSpace(2_000)), add(*onCard))
    }

    @Test
    fun `utiefile's own folders are neither shown nor touched`() = runBlocking {
        val note = files.file(files.phone.resolve("a.txt"), "a")
        vault.create("kata sandi")
        add(note)
        val shown = (FileRepository().list(files.phone.toString()) as Listing.Ready).entries.map { it.name }
        assertEquals(emptyList<String>(), shown)
        assertTrue(add(dir) is TransferOutcome.Rejected)
        assertTrue(add(files.phone) is TransferOutcome.Rejected)
        assertEquals(1, files.trash.moveToTrash(listOf(dir.toString())).failed.size)
        assertTrue(files.disk.isOwn(lockedFiles().single()))
    }

    @Test // AC-23-5
    fun `locked means locked, and a new password writes no file anew`() = runBlocking {
        vault.create("kata sandi")
        add(files.file(files.phone.resolve("a.txt"), "a"))
        val before = Files.readAllBytes(lockedFiles().single())
        assertTrue(vault.changePassword("yang lain lagi"))
        assertArrayEquals(before, Files.readAllBytes(lockedFiles().single()))
        val file = open().files.single()
        vault.lock()
        withTimeout(5_000) { vault.state.first { it is VaultState.Locked } }
        assertNull(vault.read(file))
        assertNull(vault.key())
        assertFalse(vault.changePassword("tanpa kunci lama"))
        assertFalse(vault.unlock("kata sandi"))
        assertTrue(vault.unlock("yang lain lagi"))
        assertEquals("a", String(vault.read(open().files.single())!!))
    }

    @Test
    fun `work that was asked for goes on after locking`() = runBlocking {
        val note = files.file(files.phone.resolve("a.txt"), "a")
        vault.create("kata sandi")
        val key = vault.key()!!
        vault.lock()
        withTimeout(5_000) { vault.state.first { it is VaultState.Locked } }
        assertEquals(emptyList<String>(), failed(vault.add(key, listOf(note.toString()), {}, {})))
        assertTrue(vault.state.value is VaultState.Locked)
        assertEquals(1, lockedFiles().size)
    }

    @Test
    fun `it locks itself a minute after the app went away`() = runBlocking {
        vault.create("kata sandi")
        vault.left(); now += 59_000; vault.cameBack()
        assertTrue(vault.state.value is VaultState.Open)
        vault.left(); now += 60_000; vault.cameBack()
        withTimeout(5_000) { vault.state.first { it is VaultState.Locked } }
        Unit
    }

    @Test
    fun `the phone's own lock opens it until that lock changes`() = runBlocking {
        vault.create("kata sandi")
        assertTrue(vault.usePhone(true))
        val again = vaultOn(files.phone)
        again.look()
        assertEquals(VaultState.Locked(withPhone = true), again.state.value)
        assertTrue(again.unlockWithPhone())
        device.forget() // the lock screen was switched off
        val later = vaultOn(files.phone)
        assertFalse(later.unlockWithPhone())
        assertEquals(VaultState.Locked(withPhone = false), later.state.value)
        assertTrue(later.unlock("kata sandi"))
        later.usePhone(true); later.usePhone(false)
        assertFalse(open(later).withPhone)
    }

    @Test // AC-23-2
    fun `a damaged file is counted, never given back in part`() = runBlocking {
        vault.create("kata sandi")
        add(files.file(files.phone.resolve("a.bin"), "x".repeat(200_000)))
        val locked = lockedFiles().single()
        Files.write(locked, Files.readAllBytes(locked).also { it[150_000]++ }) // the head is still whole
        vault.look()
        assertEquals(listOf("a.bin"), names())
        assertNull(vault.read(open().files.single()))
        assertNull(vault.copyToView(open().files.single()))
        assertEquals(listOf("a.bin"), failed(takeOut("a.bin")))
        assertEquals(emptyMap<String, String>(), tree())
        assertEquals(emptyList<Path>(), files.leftovers())
        assertTrue("it is still the owner's to decide about", Files.exists(locked))
        Files.write(locked, "rusak".toByteArray())
        vault.look()
        assertEquals(1, open().damaged)
    }

    @Test
    fun `copies for other apps are gone when the owner comes back`() = runBlocking {
        vault.create("kata sandi")
        add(files.file(files.phone.resolve("a.pdf"), "isi"))
        val copy = java.io.File(vault.copyToView(open().files.single())!!.path)
        assertEquals("a.pdf" to "isi", copy.name to copy.readText())
        vault.left(); vault.cameBack()
        withTimeout(5_000) { while (copy.exists()) kotlinx.coroutines.delay(5) }
    }

    @Test // AC-23-6
    fun `a backup opens on another phone with its password`() = runBlocking {
        vault.create("kata sandi")
        add(files.file(files.phone.resolve("Dokumen/a.txt"), "isi a"), files.file(files.phone.resolve("b.txt"), "isi b"))
        val outcome = vault.backUp(files.phone.resolve("Download").toString(), "cadangan.utievault", {}, changes::add)
        assertEquals(emptyList<String>(), failed(outcome))
        val backup = files.phone.resolve("Download/cadangan.utievault")
        vault.changePassword("sesudah cadangan")

        val other = vaultOn(files.card, "lain")
        assertEquals(Vault.RestoreCheck.WrongPassword, other.checkBackup(backup.toString(), "sesudah cadangan"))
        assertEquals(Vault.RestoreCheck.Ready, other.checkBackup(backup.toString(), "kata sandi"))
        other.restore(null, backup.toString(), "kata sandi") {}
        assertEquals(setOf("a.txt", "b.txt"), open(other).files.map { it.meta.name }.toSet())
        assertEquals("isi a", String(other.read(open(other).files.first { it.meta.name == "a.txt" })!!))

        // Into a vault with a key of its own.
        val third = vaultOn(files.phone.resolve("Tiga").also { Files.createDirectory(it) }, "tiga")
        third.create("vault ketiga")
        third.lock()
        withTimeout(5_000) { third.state.first { it is VaultState.Locked } }
        assertEquals(Vault.RestoreCheck.VaultIsLocked, third.checkBackup(backup.toString(), "kata sandi"))
        third.unlock("vault ketiga")
        third.restore(third.key(), backup.toString(), "kata sandi") {}
        assertEquals(2, open(third).files.size)
        val again = third.restore(third.key(), backup.toString(), "kata sandi") {} as TransferOutcome.Finished
        assertEquals("nothing twice", 0 to 2, again.summary.done to again.summary.skipped)
        third.lock()
        withTimeout(5_000) { third.state.first { it is VaultState.Locked } }
        assertTrue(third.unlock("vault ketiga"))
        assertEquals("isi b", String(third.read(open(third).files.first { it.meta.name == "b.txt" })!!))
    }

    @Test
    fun `a file that only looks like a backup is refused`() = runBlocking {
        val text = files.file(files.phone.resolve("palsu.utievault"), "bukan apa-apa")
        assertEquals(Vault.RestoreCheck.NotABackup, vault.checkBackup(text.toString(), "kata sandi"))
        assertTrue(vault.restore(null, text.toString(), "kata sandi") {} is TransferOutcome.Rejected)
        assertFalse(Files.exists(dir))
    }

    @Test
    fun `an odd folder in the file leads to Download`() = runBlocking {
        vault.create("kata sandi")
        add(files.file(files.phone.resolve("a.txt"), "a"))
        for (odd in listOf("/etc", files.phone.resolve("../luar").toString(), dir.toString(), files.phone.resolve("Android/data/app").toString())) {
            val master = PasswordLock.read(Files.readAllBytes(dir.resolve("kunci.json")))!!.open("kata sandi")!!
            val locked = lockedFiles().single()
            Files.newOutputStream(locked).use { VaultFormat.lock(master, LockedMeta("../a.txt", odd, 1, 1_000), "a".byteInputStream(), it) }
            vault.look()
            takeOut("../a.txt")
            val back = tree().keys.single { it.startsWith("Download/") && it.length > 9 }
            assertFalse(odd, "/" in back.removePrefix("Download/"))
            assertEquals(setOf("Download/", back), tree().keys)
            add(files.phone.resolve(back))
        }
    }

    @Test
    fun `deleting is for good`() = runBlocking {
        vault.create("kata sandi")
        add(files.file(files.phone.resolve("a.txt"), "a"), files.file(files.phone.resolve("b.txt"), "b"))
        assertEquals(emptyList<String>(), vault.delete(listOf(open().files.first { it.meta.name == "a.txt" }.id)))
        assertEquals(listOf("b.txt"), names())
        assertEquals(1, lockedFiles().size)
    }
}
