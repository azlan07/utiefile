package id.rak.app.data.pdf

import org.robolectric.annotation.Config
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenPdfTest {
    @get:Rule val temp = TemporaryFolder()

    @Test // the pages themselves only exist on a real Android: docs/TESTING.md, "Di HP atau emulator"
    fun `what is not there`() = runBlocking {
        assertEquals(PdfOpening.Missing, openPdf(File(temp.root, "gone.pdf")))
        assertEquals(PdfOpening.Missing, openPdf(temp.newFolder("folder.pdf")))
    }
}
