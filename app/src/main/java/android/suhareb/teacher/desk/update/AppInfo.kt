package android.suhareb.teacher.desk.update

import android.content.Context

/** Installed version and GitHub repository, read at runtime so the code never depends on generated build files. */
object AppInfo {
    fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
    } catch (e: Exception) {
        "0"
    }

    /** "owner/repo", set at build time (GitHub Actions fills it in). Empty when the build doesn't know it. */
    val githubRepo: String by lazy {
        try {
            Class.forName("android.suhareb.teacher.desk.BuildConfig").getField("GITHUB_REPO").get(null) as? String ?: ""
        } catch (e: Throwable) {
            ""
        }
    }
}
