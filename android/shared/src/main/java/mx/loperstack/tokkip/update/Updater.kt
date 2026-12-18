package mx.loperstack.tokkip.update

// The phone apps' own updates (Tokkip, Tokkip Notas, Tokkip Fit), from their
// GitHub releases: the CI publishes one per new versionName, tagged
// <prefix><version>, and tokkip.loperstack.com reads the same ones.
// Asking only sends GitHub the request for the list of versions. The APK is
// downloaded when the person says so, checked (size and SHA-256) and handed to
// Android's package installer, which asks before installing over the app (same
// signing key, so nothing is lost). Nothing here touches the manifest: each
// phone app declares REQUEST_INSTALL_PACKAGES itself (the watch apps share this
// module and don't need it).

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Which app this is: where its releases are and which file installs it. */
data class AppRelease(val repo: String, val prefix: String, val asset: Regex)

object Releases {
    val TOKKIP = AppRelease("Andford/tokkip", "tokkip-v", Regex("^Tokkip-\\d.*\\.apk$"))
    val NOTAS = AppRelease("Andford/tokkip", "notas-v", Regex("^TokkipNotas-.*\\.apk$"))
    val FIT = AppRelease("Andford/tokkip", "fit-v", Regex("^TokkipFit-\\d.*\\.apk$"))
}

data class Update(
    val version: String,
    val notes: List<String>,
    val date: String,
    val page: String,
    val url: String,
    val name: String,
    val size: Long,
    val sha256: String?,
)

object Updater {
    private const val PREFS = "tokkip_updates"
    private const val DAY = 20L * 3600_000

    /** "2.12.10" > "2.12.9"; anything after the numbers (-rc1) is ignored. */
    fun newer(a: String, b: String): Boolean {
        fun nums(v: String) = v.takeWhile { it.isDigit() || it == '.' }.split('.').map { it.toIntOrNull() ?: 0 }
        val x = nums(a)
        val y = nums(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }
            val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }

    /** "- fix(ui): tokkip se ve…" → "Tokkip se ve…" */
    fun note(line: String): String? {
        var s = line.trim().trimStart('-', '*').trim()
        val i = s.indexOf(": ")
        if (i in 1 until 30 && s.substring(0, i).all { it.isLetterOrDigit() || it in "()-!_" }) s = s.substring(i + 2)
        return s.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
    }

    /** The newest release of [app] newer than [current], from GitHub's JSON. */
    fun pick(json: String, app: AppRelease, current: String): Update? {
        val list = JSONArray(json)
        var best: Update? = null
        for (i in 0 until list.length()) {
            val r = list.getJSONObject(i)
            val tag = r.optString("tag_name")
            if (r.optBoolean("draft") || r.optBoolean("prerelease") || !tag.startsWith(app.prefix)) continue
            val version = tag.removePrefix(app.prefix)
            if (!newer(version, current) || (best != null && !newer(version, best.version))) continue
            val assets = r.optJSONArray("assets") ?: continue
            val a = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { app.asset.matches(it.optString("name")) } ?: continue
            best = Update(
                version = version,
                notes = r.optString("body").lines().mapNotNull(::note).take(12),
                date = r.optString("published_at"),
                page = r.optString("html_url"),
                url = a.optString("browser_download_url"),
                name = a.optString("name"),
                size = a.optLong("size"),
                sha256 = a.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
            )
        }
        return best
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Tokkip-Android")
            setRequestProperty("Accept", "application/vnd.github+json")
        }

    private fun versionOf(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** Asks GitHub whether there's a newer version of this app. Throws without internet. */
    suspend fun check(context: Context, app: AppRelease): Update? = withContext(Dispatchers.IO) {
        val c = open("https://api.github.com/repos/${app.repo}/releases?per_page=40")
        try {
            if (c.responseCode != 200) throw java.io.IOException("net:${c.responseCode}")
            val found = pick(c.inputStream.bufferedReader().readText(), app, versionOf(context))
            prefs(context).edit().putLong("last", System.currentTimeMillis()).apply()
            found
        } finally {
            c.disconnect()
        }
    }

    /** Once a day at most, quietly, if the person leaves it on. */
    suspend fun checkSometimes(context: Context, app: AppRelease): Update? {
        val p = prefs(context)
        if (!enabled(context) || System.currentTimeMillis() - p.getLong("last", 0) < DAY) return null
        return runCatching { check(context, app) }.getOrNull()
    }

    fun enabled(context: Context) = prefs(context).getBoolean("on", true)
    fun setEnabled(context: Context, on: Boolean) = prefs(context).edit().putBoolean("on", on).apply()
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Downloads the APK into the app's cache, telling [progress] (0..1), and checks it arrived whole. */
    suspend fun download(context: Context, u: Update, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        require(u.url.startsWith("https://github.com/")) { "url" }
        require(u.name.all { it.isLetterOrDigit() || it in "-._" }) { "name" }
        val dir = File(context.cacheDir, "actualizacion").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, u.name)
        val c = open(u.url)
        val digest = MessageDigest.getInstance("SHA-256")
        var got = 0L
        try {
            if (c.responseCode != 200) throw java.io.IOException("net:${c.responseCode}")
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        got += n
                        if (u.size > 0) progress(got.toFloat() / u.size)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        val sum = digest.digest().joinToString("") { "%02x".format(it) }
        if (got != u.size || (u.sha256 != null && u.sha256 != sum)) {
            file.delete()
            throw java.io.IOException("broken")
        }
        file
    }

    /** May this app hand APKs to the installer? If not, [askPermission] opens the switch. */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun askPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /**
     * Hands the APK to Android's package installer. Android asks the person to
     * confirm; the app closes and is replaced, keeping its data.
     */
    suspend fun install(context: Context, apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val action = "${context.packageName}.TOKKIP_UPDATE"
            // Android answers here: usually "the person must confirm", with the screen to show.
            androidx.core.content.ContextCompat.registerReceiver(
                context.applicationContext,
                object : BroadcastReceiver() {
                    override fun onReceive(c: Context, intent: Intent) {
                        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                            @Suppress("DEPRECATION")
                            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                            } else {
                                intent.getParcelableExtra(Intent.EXTRA_INTENT)
                            }
                            confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(c::startActivity)
                        } else {
                            runCatching { c.unregisterReceiver(this) }
                        }
                    }
                },
                IntentFilter(action),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            val pending = PendingIntent.getBroadcast(
                context, id, Intent(action).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(pending.intentSender)
        }
    }
}
