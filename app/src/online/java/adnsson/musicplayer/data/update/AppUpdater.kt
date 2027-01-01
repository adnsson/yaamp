package adnsson.musicplayer.data.update

import adnsson.musicplayer.R
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Update dari GitHub Releases. Repo diisi otomatis saat build di GitHub Actions. */
internal object AppUpdater {
    data class Update(val version: String, val url: String, val changelog: String)

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "yaamp")
    }

    suspend fun check(context: Context): Update? = withContext(Dispatchers.IO) {
        val repo = context.getString(R.string.github_repo)
        check(repo.isNotBlank())
        val json = JSONObject(
            open("https://api.github.com/repos/$repo/releases/latest")
                .inputStream.bufferedReader().use { it.readText() }
        )
        val latest = json.getString("tag_name").removePrefix("v").substringBefore('-')
        val current = context.packageManager.getPackageInfo(context.packageName, 0)
            .versionName.orEmpty().substringBefore('-')
        if (!isNewer(latest, current)) return@withContext null

        val suffix = "-online-${Build.SUPPORTED_ABIS.first()}.apk"
        val assets = json.getJSONArray("assets")
        val url = (0 until assets.length()).map { assets.getJSONObject(it) }
            .first { it.getString("name").endsWith(suffix) }
            .getString("browser_download_url")
        val changelog = if (json.isNull("body")) "" else json.getString("body")
        Update(latest, url, cleanMarkdown(changelog))
    }

    private fun cleanMarkdown(text: String) = text
        .replace("\r", "")
        .replace(Regex("(?s)<!--.*?-->"), "")
        .replace(Regex("(?m)^#{1,6}\\s*"), "")
        .replace(Regex("(?m)^(\\s*)[-*+]\\s+"), "$1• ")
        .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
        .replace("**", "")
        .replace("`", "")
        .trim()

    private fun isNewer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    suspend fun install(
        context: Context,
        update: Update,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("update.apk", 0, -1).use { out ->
                    val connection = open(update.url)
                    val total = connection.contentLengthLong
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        var percent = -1
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            done += read
                            // hanya kirim saat persennya berubah
                            val now = if (total > 0) (done * 100 / total).toInt() else -1
                            if (now != percent) {
                                percent = now
                                onProgress(now / 100f)
                            }
                        }
                    }
                    session.fsync(out)
                }
                val callback = PendingIntent.getBroadcast(
                    context, id,
                    Intent(context, UpdateInstallReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(callback.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }
}
