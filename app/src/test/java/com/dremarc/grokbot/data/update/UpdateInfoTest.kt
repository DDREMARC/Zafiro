package com.dremarc.grokbot.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInfoTest {

    @Test
    fun `versions compare by number, not by text`() {
        assertTrue(UpdateInfo.compare("1.10.0", "1.9.9") > 0)
        assertTrue(UpdateInfo.compare("v1.2.0", "1.1.0") > 0)
        assertEquals(0, UpdateInfo.compare("1.1", "1.1.0"))
        assertTrue(UpdateInfo.compare("1.1.0", "1.1.1") < 0)
        assertEquals(0, UpdateInfo.compare("1.2.0-beta", "1.2.0"))
    }

    private fun release(url: String, extra: String = "") = """
        {"tag_name":"v1.2.0","name":"Z4firo v1.2.0","draft":false,"prerelease":false,$extra
         "body":"Novedades","assets":[
           {"name":"notas.txt","browser_download_url":"https://github.com/DDREMARC/Zafiro/releases/download/v1.2.0/notas.txt","size":10},
           {"name":"Z4firo.apk","browser_download_url":"$url","size":18000000}]}
    """.trimIndent()

    @Test
    fun `latest release with an apk is read`() {
        val info = UpdateInfo.parseLatest(release("https://github.com/DDREMARC/Zafiro/releases/download/v1.2.0/Z4firo.apk"))!!
        assertEquals("1.2.0", info.version)
        assertEquals(18_000_000L, info.apkSize)
        assertEquals("Novedades", info.notes)
        assertTrue(info.apkUrl.endsWith("/Z4firo.apk"))
    }

    @Test
    fun `apks from anywhere else are refused`() {
        assertNull(UpdateInfo.parseLatest(release("https://evil.example/Z4firo.apk")))
        assertNull(UpdateInfo.parseLatest(release("http://github.com/DDREMARC/Zafiro/releases/download/v1.2.0/Z4firo.apk")))
        assertNull(UpdateInfo.parseLatest(release("https://github.com/otro/Zafiro/releases/download/v1.2.0/Z4firo.apk")))
        assertFalse(UpdateInfo.isTrustedDownload("https://github.com.evil.example/DDREMARC/Zafiro/releases/download/x.apk"))
    }

    @Test
    fun `drafts, prereleases and broken json give nothing`() {
        val ok = "https://github.com/DDREMARC/Zafiro/releases/download/v1.2.0/Z4firo.apk"
        assertNull(UpdateInfo.parseLatest(release(ok).replace("\"prerelease\":false", "\"prerelease\":true")))
        assertNull(UpdateInfo.parseLatest("{no es json"))
        assertNull(UpdateInfo.parseLatest("""{"tag_name":"v1","assets":[]}"""))
    }
}
