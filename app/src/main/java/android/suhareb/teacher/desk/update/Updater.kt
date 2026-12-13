package android.suhareb.teacher.desk.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val sizeBytes: Long,
    val pageUrl: String,
)

sealed interface CheckResult {
    data class UpToDate(val version: String) : CheckResult
    data class Available(val info: ReleaseInfo) : CheckResult
    data class Failed(val message: String) : CheckResult
}

sealed interface UpdateUi {
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data class UpToDate(val version: String) : UpdateUi
    data class Available(val info: ReleaseInfo) : UpdateUi
    data class Downloading(val info: ReleaseInfo, val done: Long, val total: Long) : UpdateUi
    data class Ready(val info: ReleaseInfo, val file: File) : UpdateUi
    data class Failed(val message: String) : UpdateUi
}

/** Checks the app's GitHub releases, downloads the APK and hands it to Android's installer. */
object Updater {
    private const val USER_AGENT = "TeacherDesk-Android"

    private fun versionParts(v: String): List<Int> =
        Regex("\\d+").findAll(v).map { it.value.toIntOrNull() ?: 0 }.toList()

    /** True when [remote] (e.g. "v3.2.0") is a higher version than [local] (e.g. "3.1.0"). */
    fun isNewer(remote: String, local: String): Boolean {
        val a = versionParts(remote)
        val b = versionParts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun check(repo: String, currentVersion: String): CheckResult {
        var conn: HttpURLConnection? = null
        return try {
            val c = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
            conn = c
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", USER_AGENT)
            when (val code = c.responseCode) {
                200 -> {
                    val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    val tag = json.optString("tag_name")
                    var apkUrl = ""
                    var apkName = ""
                    var size = 0L
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.optJSONObject(i) ?: continue
                            val name = a.optString("name")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = a.optString("browser_download_url")
                                apkName = name
                                size = a.optLong("size")
                                break
                            }
                        }
                    }
                    when {
                        tag.isBlank() -> CheckResult.Failed("The latest release has no version tag.")
                        !isNewer(tag, currentVersion) -> CheckResult.UpToDate(currentVersion)
                        apkUrl.isEmpty() -> CheckResult.Failed("Release $tag has no APK file attached yet.")
                        else -> CheckResult.Available(
                            ReleaseInfo(
                                tag = tag,
                                version = tag.removePrefix("v"),
                                notes = json.optString("body"),
                                apkUrl = apkUrl,
                                apkName = apkName,
                                sizeBytes = size,
                                pageUrl = json.optString("html_url"),
                            )
                        )
                    }
                }
                404 -> CheckResult.Failed("No releases found. Publish a release on GitHub first (and make sure the repository is public).")
                403, 429 -> CheckResult.Failed("GitHub is limiting requests right now. Please try again in a little while.")
                else -> CheckResult.Failed("GitHub returned an error ($code). Please try again later.")
            }
        } catch (e: Exception) {
            CheckResult.Failed("Couldn't reach GitHub. Check your internet connection and try again.")
        } finally {
            conn?.disconnect()
        }
    }

    /** Downloads the APK into the app cache. Throws with a readable message on failure. */
    fun download(context: Context, info: ReleaseInfo, onProgress: (done: Long, total: Long) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "update.apk")
        val tmp = File(dir, "update.apk.part")
        val c = URL(info.apkUrl).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", USER_AGENT)
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("Download failed (HTTP ${c.responseCode}).")
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.sizeBytes
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(32 * 1024)
                    var done = 0L
                    var lastReported = 0L
                    var read = input.read(buffer)
                    while (read != -1) {
                        out.write(buffer, 0, read)
                        done += read
                        if (done - lastReported >= 128 * 1024) {
                            onProgress(done, total)
                            lastReported = done
                        }
                        read = input.read(buffer)
                    }
                    onProgress(done, total)
                }
            }
            if (info.sizeBytes > 0 && tmp.length() != info.sizeBytes) {
                throw IllegalStateException("The download was incomplete. Please try again.")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            return target
        } finally {
            c.disconnect()
        }
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the system page where the user allows this app to install APKs. */
    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /** Hands the APK to Android's package installer (the user taps "Update" once). */
    fun launchInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
