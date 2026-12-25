package id.rak.app.ui.shell

import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import android.os.Environment
import android.app.usage.StorageStatsManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import id.rak.app.MainActivity
import id.rak.app.TestAccess
import id.rak.app.ui.theme.DarkRak
import id.rak.app.ui.theme.LightRak
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 29, 30, 34], qualifiers = "w360dp-h480dp")
class AppFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            TestAccess.freshInstall()
            shadowOf(RuntimeEnvironment.getApplication().getSystemService(StorageStatsManager::class.java))
                .setStorageDeviceFreeAndTotalBytes(StorageManager.UUID_DEFAULT, 43_800_000_000, 128_000_000_000)
        }
    }).around(compose)

    @Before
    fun settle() = waitFor("Beri izin file")

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    /** Leaves for a system screen and comes back. */
    private fun returnToApp() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private fun answerDialog(granted: Boolean) {
        val request = shadowOf(compose.activity).lastRequestedPermission
        val result = if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        compose.runOnUiThread {
            compose.activity.onRequestPermissionsResult(
                request.requestCode, request.requestedPermissions, IntArray(request.requestedPermissions.size) { result },
            )
        }
    }

    private fun grantFilesThroughSystem() {
        compose.onNodeWithText("Beri izin file").performClick()
        TestAccess.setFiles(true)
        if (Build.VERSION.SDK_INT >= 30) {
            assertEquals(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                shadowOf(compose.activity).nextStartedActivity.action,
            )
            returnToApp()
        } else {
            answerDialog(granted = true)
        }
        waitFor("Beranda")
    }

    @Test
    fun `the first screen shows no example numbers`() {
        compose.onNodeWithText("31,4", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Foto", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test // AC-01-1
    fun `granting file access opens Beranda`() {
        grantFilesThroughSystem()
        compose.onNodeWithText("Beranda").assertIsSelected()
        waitFor("Sisa 43,8 GB")
        compose.onNodeWithText("84,2 dari 128 GB terpakai").assertIsDisplayed()
    }

    @Test // AC-01-2
    fun `denying keeps the button and the app running`() {
        compose.onNodeWithText("Beri izin file").performClick()
        if (Build.VERSION.SDK_INT >= 30) returnToApp() else answerDialog(granted = false)
        compose.waitForIdle()
        compose.onNodeWithText("Beri izin file").assertIsDisplayed().assertHasClickAction()
        assertEquals(Lifecycle.State.RESUMED, compose.activity.lifecycle.currentState)
    }

    @Test
    @Config(sdk = [26, 29])
    fun `when Android stops asking the button opens app settings`() {
        compose.onNodeWithText("Beri izin file").performClick()
        answerDialog(granted = false) // Robolectric reports "do not ask again" by default
        shadowOf(compose.activity).clearNextStartedActivities()
        compose.waitForIdle()
        compose.onNodeWithText("Beri izin file").performClick()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(compose.activity).nextStartedActivity?.action)
    }

    @Test // AC-01-3
    fun `losing access while running shows the request in the File tab`() {
        grantFilesThroughSystem()
        compose.onNodeWithTag("tab-Files").performClick()
        compose.onNodeWithText("Beri izin file").assertDoesNotExist()
        TestAccess.setFiles(false)
        returnToApp()
        waitFor("Beri izin file")
        compose.onNodeWithTag("tab-Files").assertIsSelected()
        compose.onNodeWithText("Beri izin file").performScrollTo().assertHasClickAction()
    }

    @Test
    fun `music only opens Musik and leaves File asking`() {
        compose.onNodeWithText("Pakai untuk musik saja").performClick()
        TestAccess.setAudio(true)
        answerDialog(granted = true)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("tab-Music").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("tab-Music").assertIsSelected()
        compose.onNodeWithText("Beri izin musik").assertDoesNotExist()
        compose.onNodeWithTag("tab-Files").performClick()
        waitFor("Beri izin file")
    }

    @Test
    fun `switching tabs keeps the scroll position`() {
        grantFilesThroughSystem()
        val root = Environment.getExternalStorageDirectory()
        (10..60).forEach { root.resolve("Folder $it").mkdirs() }
        compose.onNodeWithTag("tab-Files").performClick()
        waitFor("Folder 10")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Folder 45"))
        val before = compose.onNodeWithText("Folder 45").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("tab-Music").performClick()
        compose.onNodeWithText("Folder 45").assertDoesNotExist()
        compose.onNodeWithTag("tab-Files").performClick()
        waitFor("Folder 45")
        assertEquals(before, compose.onNodeWithText("Folder 45").fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun `an accidental double tap on a tab does not stack screens`() {
        grantFilesThroughSystem()
        repeat(2) { compose.onNodeWithTag("tab-Files").performClick() }
        repeat(2) { compose.onNodeWithTag("tab-Music").performClick() }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag("tab-Home").assertIsSelected()
    }

    @Test // AC-17-1
    @Config(sdk = [34])
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `theme choice applies at once`() {
        fun ground() = compose.onRoot().captureToImage().toPixelMap()[4, 4]
        grantFilesThroughSystem()
        compose.onNodeWithContentDescription("Pengaturan").performClick()
        compose.waitForIdle()
        assertEquals(LightRak.ground, ground())
        choose("Gelap")
        assertEquals(DarkRak.ground, ground())
        compose.onNodeWithText("Hitam pekat").performClick()
        compose.waitUntil(5_000) { ground() == Color.Black }
        choose("Terang")
        assertEquals(LightRak.ground, ground())
        compose.onNodeWithText("Hitam pekat").assertDoesNotExist()
        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-Home").assertIsSelected()
    }

    private fun choose(theme: String) {
        compose.onNodeWithText(theme).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(theme) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
}
