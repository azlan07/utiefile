package id.rak.app.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Test

/** TESTING §2 number 13. */
class UrlPolicyTest {
    private fun read(text: String) = when (val address = UrlPolicy.read(text)) {
        is ServerAddress.Good -> address.url.toString()
        ServerAddress.NeedsHttps -> "https!"
        ServerAddress.Unreadable -> "?"
    }

    @Test
    fun `http is fine inside private networks`() {
        for (address in listOf(
            "http://100.101.102.103:2283", "http://nas:2283", "http://nas.x.ts.net", "http://10.0.0.7", "http://172.16.0.1", "http://172.31.255.1",
            "http://192.168.1.10:2283", "http://100.64.0.1", "http://100.127.255.255", "http://[fd7a:115c:a1e0::1]:2283", "http://[fe80::1]", "http://nas.local",
        )) assertEquals("$address/".replace("[fd7a:115c:a1e0::1]:2283/", "[fd7a:115c:a1e0::1]:2283/"), read(address))
    }

    @Test
    fun `http to the internet is refused, however it is written`() {
        for (address in listOf(
            "http://100.128.0.1", "http://100.63.0.1", "http://8.8.8.8", "http://contoh.com", "http://172.32.0.1", "http://192.169.0.1", "http://[2001:db8::1]", "http://[fec0::1]",
            "http://nas@contoh.com", "http://10.0.0.1.contoh.com", "http://ts.net.contoh.com", "http://134744072", "http://0x08080808", "http://contohts.net",
        )) assertEquals(address, "https!", read(address))
    }

    @Test
    fun `https is always fine, and a missing scheme is filled in`() {
        assertEquals("https://contoh.com/", read("https://contoh.com"))
        assertEquals("https://contoh.com/", read(" contoh.com "))
        assertEquals("http://192.168.1.10:2283/", read("192.168.1.10:2283"))
        assertEquals("http://nas:2283/", read("nas:2283"))
    }

    @Test
    fun `whatever the browser added behind the port goes away`() {
        assertEquals("http://nas:2283/", read("http://nas:2283/photos?at=1"))
        assertEquals("http://nas:2283/", read("http://nas:2283/api/"))
    }

    @Test
    fun `nonsense is no address`() {
        for (text in listOf("", "  ", "ftp://nas", "http://", "alamat server", "http://nas:99999")) assertEquals(text, "?", read(text))
    }
}
