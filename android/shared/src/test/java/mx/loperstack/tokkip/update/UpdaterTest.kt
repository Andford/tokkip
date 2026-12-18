package mx.loperstack.tokkip.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun comparesVersions() {
        assertTrue(Updater.newer("2.12.10", "2.12.9"))
        assertTrue(Updater.newer("2.13", "2.12.1"))
        assertFalse(Updater.newer("2.12.1", "2.12.1"))
        assertFalse(Updater.newer("0.8.0", "0.8.1"))
        assertFalse(Updater.newer("2.12.1-rc1", "2.12.1"))
    }

    @Test fun cleansNotes() {
        assertEquals("Tokkip ya no truena", Updater.note("- fix(auto): tokkip ya no truena"))
        assertEquals("Algo nuevo", Updater.note("- feat!: algo nuevo"))
        assertNull(Updater.note("   "))
    }

    private val json = """[
      {"tag_name":"fit-v0.9.0","draft":false,"prerelease":false,"body":"","html_url":"h","assets":[{"name":"TokkipFit-0.9.0.apk","browser_download_url":"https://github.com/f.apk","size":3}]},
      {"tag_name":"tokkip-v2.13.0","draft":false,"prerelease":false,"body":"- feat: uno\n- fix(x): dos","published_at":"2026-12-20","html_url":"https://github.com/r","assets":[
        {"name":"Tokkip-Reloj-2.4.0.apk","browser_download_url":"https://github.com/w.apk","size":2},
        {"name":"Tokkip-2.13.0.apk","browser_download_url":"https://github.com/p.apk","size":10,"digest":"sha256:ABC"}]},
      {"tag_name":"tokkip-v3.0.0","draft":true,"prerelease":false,"body":"","html_url":"h","assets":[]},
      {"tag_name":"tokkip-v2.12.1","draft":false,"prerelease":false,"body":"","html_url":"h","assets":[{"name":"Tokkip-2.12.1.apk","browser_download_url":"https://github.com/o.apk","size":9}]}
    ]"""

    @Test fun picksThePhoneApkOfTheNewestRelease() {
        val u = Updater.pick(json, Releases.TOKKIP, "2.12.1")!!
        assertEquals("2.13.0", u.version)
        assertEquals("Tokkip-2.13.0.apk", u.name) // not the watch's
        assertEquals(listOf("Uno", "Dos"), u.notes)
        assertEquals("abc", u.sha256)
        assertNull(Updater.pick(json, Releases.TOKKIP, "2.13.0"))
        assertEquals("0.9.0", Updater.pick(json, Releases.FIT, "0.8.0")!!.version)
        assertNull(Updater.pick(json, Releases.NOTAS, "0.5.0"))
    }
}
