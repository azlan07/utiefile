package id.rak.app.data.vault

import androidx.activity.ComponentActivity

/** A phone whose owner always, or never, shows the right finger. */
class FakeDeviceLock(override var isSet: Boolean = true) : DeviceLock {
    var answers = true
    var asked = 0
    private var key = 0x5A

    override suspend fun confirm(activity: ComponentActivity, title: String): Boolean = answers.also { asked++ }
    override fun wrap(master: ByteArray) = byteArrayOf(key.toByte()) + master.map { (it.toInt() xor key).toByte() }
    override fun unwrap(wrapped: ByteArray) = if (wrapped[0] != key.toByte()) null else wrapped.drop(1).map { (it.toInt() xor key).toByte() }.toByteArray()
    override fun forget() { key++ }
}
