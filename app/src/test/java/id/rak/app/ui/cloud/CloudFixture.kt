package id.rak.app.ui.cloud

import android.os.Environment
import android.os.Looper
import org.robolectric.Shadows.shadowOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.rules.ActivityScenarioRule
import id.rak.app.MainActivity
import id.rak.app.Outside
import id.rak.app.RakApp
import id.rak.app.TestAccess
import id.rak.app.data.cloud.drive.FakeDrive
import id.rak.app.data.cloud.drive.FakeGoogle
import id.rak.app.data.cloud.immich.FakeImmich
import id.rak.app.data.cloud.immich.FakeNetworks
import id.rak.app.data.cloud.immich.FakeTailscale
import id.rak.app.data.prefs.SecretStore
import java.io.File
import java.time.Duration
import javax.crypto.KeyGenerator
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

typealias Rak = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/** Real screens, files and database. Only Google, Immich, Tailscale and the network are played. */
class CloudFixture(private val player: Boolean = false, private val prepare: CloudFixture.() -> Unit = {}) : ExternalResource() {
    val drive = FakeDrive()
    val google = FakeGoogle()
    val immich = FakeImmich()
    val networks = FakeNetworks()
    val tailscale = FakeTailscale()
    lateinit var root: File
    val app get() = RuntimeEnvironment.getApplication() as RakApp

    override fun before() {
        TestAccess.freshInstall(player)
        TestAccess.setFiles(true)
        root = Environment.getExternalStorageDirectory()
        val secret = KeyGenerator.getInstance("AES").generateKey()
        app.outside = {
            object : Outside(app) {
                override val google = this@CloudFixture.google
                override val driveAt = drive.server.url
                override val networks = this@CloudFixture.networks
                override val tailscale = this@CloudFixture.tailscale
                override val secrets = SecretStore { secret }
            }
        }
        prepare()
    }

    override fun after() {
        drive.close()
        immich.close()
    }

    fun file(path: String, text: String) = root.resolve(path).apply { parentFile!!.mkdirs(); writeText(text) }
    fun text(path: String) = root.resolve(path).takeIf { it.exists() }?.readText()
}

/** Conditions that look at files and servers do not move the main thread on by themselves. */
fun Rak.until(condition: () -> Boolean) = waitUntil(8_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); condition() }
fun Rak.wait(matcher: SemanticsMatcher) = try {
    waitUntil(8_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
} catch (timeout: ComposeTimeoutException) {
    val seen = onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
    throw AssertionError("Not on screen: ${matcher.description}\nBut: ${seen.joinToString(" | ")}", timeout)
}
fun Rak.waitGone(matcher: SemanticsMatcher) = waitUntil(8_000) { onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
fun Rak.wait(text: String, part: Boolean = false) = wait(hasText(text, substring = part))
fun Rak.tap(text: String) { wait(text); onNodeWithText(text).performClick(); waitForIdle() }
/** Below the fold: the action works wherever it is. */
fun Rak.press(text: String) { wait(text); onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick); waitForIdle() }
fun Rak.tapIcon(label: String) { wait(hasContentDescription(label)); onNodeWithContentDescription(label).performClick(); waitForIdle() }
/** Selects a picture on the phone: a long press shows it, and from there it goes on. */
fun Rak.pick(picture: String) { hold(picture); tap("Pilih") }
fun Rak.hold(text: String) { wait(text); onNodeWithText(text).performSemanticsAction(SemanticsActions.OnLongClick); waitForIdle() }
