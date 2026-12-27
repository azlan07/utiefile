package id.rak.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.sin
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.createBitmap
import id.rak.app.MusicSamples
import id.rak.app.R
import id.rak.app.data.files.FileEntry
import id.rak.app.data.share.ShareTraffic
import id.rak.app.data.vault.LockedFile
import id.rak.app.data.vault.LockedMeta
import id.rak.app.data.vault.VaultState
import id.rak.app.playback.sound.Preset
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.ui.pdf.PdfActions
import id.rak.app.ui.pdf.PdfScreen
import id.rak.app.ui.pdf.PdfState
import id.rak.app.ui.preview.PicturePreview
import id.rak.app.ui.preview.PreviewActions
import id.rak.app.ui.share.ShareScreen
import id.rak.app.ui.share.ShareUiState
import id.rak.app.ui.sound.SoundScreen
import id.rak.app.ui.sound.SoundSheet
import id.rak.app.ui.vault.VaultActions
import id.rak.app.ui.vault.VaultScreen
import id.rak.app.ui.vault.VaultUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What phase 7 added, in light, dark and at 200% text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class ExtrasScreenshotTest(private val look: String) {
    @get:Rule val compose = createComposeRule()

    @Test fun sound() = compose.capture(look, "sound") { SoundScreen(SoundSettings(true, Preset.Rock.gains, even = true), {}, {}) }

    @Test fun soundOff() = compose.capture(look, "sound_off") { SoundScreen(SoundSettings(), {}, {}) }

    @Test @Config(qualifiers = "w320dp-h640dp-320dpi") fun soundNarrow() = compose.capture(look, "sound_narrow") { SoundScreen(SoundSettings(true, listOf(12, -12, 3, 0, -4)), {}, {}) }

    @Test fun soundSheet() = compose.capture(look, "sound_sheet", window = true) { SoundSheet(SoundSettings(true, Preset.Bass.gains), {}, {}) }

    private val files = listOf(FileEntry("/s/0/Film/Liburan ke Bromo.mp4", "Liburan ke Bromo.mp4", false, 812_000_000, TODAY))
    private val url = "http://192.168.1.24:8090/k7mfw2xqpr/"

    @Test fun share() = compose.capture(look, "share") { ShareScreen(ShareUiState(files, listOf(url)), {}) }

    @Test fun shareRunning() = compose.capture(look, "share_running") { ShareScreen(ShareUiState(files + files, listOf(url, "http://10.0.0.7:8090/k7mfw2xqpr/"), ShareTraffic(2, 1, 1_240_000_000)), {}) }

    @Test fun shareNoWifi() = compose.capture(look, "share_no_wifi") { ShareScreen(ShareUiState(files, emptyList()), {}) }

    @Test fun shareNoPermission() = compose.capture(look, "share_no_permission") { ShareScreen(ShareUiState(files), {}, {}) }

    private val photo = FileEntry("/s/0/DCIM/IMG_2041.jpg", "IMG_2041.jpg", false, 3_200_000, TODAY)

    @Test fun preview() {
        MusicSamples.withPicture(landscape())
        compose.capture(look, "preview") { PicturePreview(photo, PreviewActions(select = {})) }
    }

    @Test fun previewFailed() {
        MusicSamples.withoutPictures()
        compose.capture(look, "preview_failed") { PicturePreview(photo, PreviewActions()) }
    }

    private fun pdf(name: String, state: PdfState, window: Boolean = false, after: () -> Unit = {}) = compose.capture(look, name, window = window, after = after) { PdfScreen("Brosur rumah Bandung.pdf", state, { page, width -> drawnPage(page, width) }, PdfActions()) }

    @Test fun pdf() = pdf("pdf", PdfState.Open(mutableStateListOf(1.414f, 1.414f, 0.7f)))

    @Test fun pdfJump() = pdf("pdf_jump", PdfState.Open(mutableStateListOf(1.414f, 1.414f, 0.7f)), window = true) { compose.onNode(hasContentDescription("pindah halaman", substring = true)).performClick() }

    @Test fun pdfLocked() = pdf("pdf_locked", PdfState.Locked(canTry = true, wrong = true))

    @Test fun pdfLockedOld() = pdf("pdf_locked_old", PdfState.Locked(canTry = false))

    @Test fun pdfBroken() = pdf("pdf_broken", PdfState.Broken)

    private fun locked(name: String, size: Long, dir: String) = LockedFile(name, LockedMeta(name, "/s/0/$dir", size, TODAY))
    private val vault = VaultState.Open(listOf(locked("KTP dan KK.pdf", 1_840_000, "Dokumen"), locked("IMG_2041.jpg", 3_200_000, "DCIM/Camera"), locked("Catatan ulang tahun.txt", 1_200, "Download"), locked("Video kejutan.mp4", 214_000_000, "Movies")), 0, withPhone = true)
    private fun vault(name: String, state: VaultUiState, window: Boolean = false, after: () -> Unit = {}) = compose.capture(look, name, window = window, after = after) { VaultScreen(state, canUsePhone = true, VaultActions()) }

    @Test fun vaultCreate() = vault("vault_create", VaultUiState(VaultState.None, error = R.string.vault_not_same))

    @Test fun vaultLocked() = vault("vault_locked", VaultUiState(VaultState.Locked(withPhone = true)))

    @Test fun vaultLockedPassword() = vault("vault_locked_password", VaultUiState(VaultState.Locked(withPhone = false), error = R.string.vault_wrong))

    @Test fun vaultOpen() = vault("vault_open", VaultUiState(vault))

    @Test fun vaultPicked() = vault("vault_picked", VaultUiState(vault)) { compose.onNodeWithText("IMG_2041.jpg").performTouchInput { longClick() } }

    @Test fun vaultEmpty() = vault("vault_empty", VaultUiState(VaultState.Open(emptyList(), 2, withPhone = false)))

    @Test fun vaultConfirm() = vault("vault_confirm", VaultUiState(vault, pending = files), window = true)

    @Test fun vaultMenu() = vault("vault_menu", VaultUiState(vault), window = true) { compose.onNodeWithContentDescription("Lainnya").performClick() }

    @Test fun vaultRestore() = vault("vault_restore", VaultUiState(VaultState.None, backup = "/s/0/Download/a.utievault", error = R.string.vault_wrong), window = true)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf("light", "dark", "font200")
    }
}

/** Hills in the evening, instead of somebody's photo. */
internal fun landscape(): Bitmap {
    val bitmap = createBitmap(900, 1125)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val canvas = Canvas(bitmap)
    paint.shader = LinearGradient(0f, 0f, 0f, 800f, intArrayOf(0xFF274C77.toInt(), 0xFFE08E79.toInt(), 0xFFF6D186.toInt()), null, Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader = null
    paint.color = 0xFFFFF1C9.toInt()
    canvas.drawCircle(610f, 590f, 74f, paint)
    listOf(Triple(0xFF8A6A7E, 640f, 90f), Triple(0xFF4F5D75, 760f, 120f), Triple(0xFF1F3B4D, 900f, 80f)).forEachIndexed { row, (color, base, height) ->
        paint.color = color.toInt()
        val hills = Path().apply {
            moveTo(0f, 1125f)
            for (x in 0..900 step 10) lineTo(x.toFloat(), base - height * (sin(x / 130f + row * 2f) + 0.5f * sin(x / 57f + row)))
            lineTo(900f, 1125f); close()
        }
        canvas.drawPath(hills, paint)
    }
    return bitmap
}

/** Something that looks like a page of text. */
internal fun drawnPage(page: Int, width: Int): Bitmap {
    val bitmap = createBitmap(width, (width * 1.414f).toInt())
    val ink = Paint().apply { color = 0xFF2A3A40.toInt() }
    Canvas(bitmap).run {
        drawColor(0xFFFFFFFF.toInt())
        val unit = width / 100f
        drawRect(10 * unit, 12 * unit, (58 - page * 9) * unit, 18 * unit, ink)
        ink.color = 0xFF0E4E52.toInt()
        drawRect(10 * unit, 24 * unit, 90 * unit, 60 * unit, ink)
        ink.color = 0xFFAFBBC0.toInt()
        repeat(16) { line -> drawRect(10 * unit, (68 + line * 4) * unit, (if (line % 5 == 4) 52 else 90 - line % 3 * 2) * unit, (69.6f + line * 4) * unit, ink) }
    }
    return bitmap
}
