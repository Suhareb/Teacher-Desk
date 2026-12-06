package android.suhareb.teacher.desk.data

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.io.InputStream

/**
 * Local storage:
 *  - app data JSON  -> filesDir/teacherdesk_app_data.json (same schema as the web app's localStorage value)
 *  - exam DOCX files -> filesDir/exam_files/<id>.docx   (the web app kept these in IndexedDB)
 *  - small flags (theme, tutorial seen) -> SharedPreferences
 */
class Repository(private val context: Context) {
    private val dataFile = File(context.filesDir, "teacherdesk_app_data.json")
    private val examDir = File(context.filesDir, "exam_files").apply { mkdirs() }
    val prefs: SharedPreferences = context.getSharedPreferences("teacherdesk_prefs", Context.MODE_PRIVATE)

    fun load(): AppData = try {
        if (dataFile.exists()) DataJson.parse(dataFile.readText(Charsets.UTF_8)) else AppData()
    } catch (e: Exception) {
        // Keep the unreadable file around instead of silently overwriting it.
        runCatching { dataFile.copyTo(File(context.filesDir, "teacherdesk_app_data.corrupt.json"), overwrite = true) }
        AppData()
    }

    fun write(data: AppData): Boolean = try {
        val tmp = File(context.filesDir, "teacherdesk_app_data.json.tmp")
        tmp.writeText(DataJson.serialize(data), Charsets.UTF_8)
        if (!tmp.renameTo(dataFile)) {
            dataFile.delete()
            if (!tmp.renameTo(dataFile)) {
                tmp.copyTo(dataFile, overwrite = true)
                tmp.delete()
            }
        }
        true
    } catch (e: Exception) {
        false
    }

    // ----- exam files -----

    private fun safeName(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun examFile(id: String) = File(examDir, safeName(id) + ".docx")

    fun hasExamFile(id: String) = examFile(id).let { it.exists() && it.length() > 0 }

    fun saveExamFile(id: String, input: InputStream): Long {
        val target = examFile(id)
        val tmp = File(examDir, target.name + ".tmp")
        input.use { src -> tmp.outputStream().use { out -> src.copyTo(out) } }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target.length()
    }

    fun deleteExamFile(id: String) {
        examFile(id).delete()
    }

    fun deleteAllExamFiles() {
        examDir.listFiles()?.forEach { it.delete() }
    }

    /** Cache folder shared through FileProvider (see res/xml/file_paths.xml). */
    fun shareDir(): File = File(context.cacheDir, "share").apply { mkdirs() }

    // ----- preferences -----

    /** null = follow the system setting (like the web app before the user toggled it). */
    var darkMode: Boolean?
        get() = if (prefs.contains("dark_mode")) prefs.getBoolean("dark_mode", false) else null
        set(v) {
            prefs.edit().apply { if (v == null) remove("dark_mode") else putBoolean("dark_mode", v) }.apply()
        }

    var tutorialSeen: Boolean
        get() = prefs.getBoolean("tutorial_seen", false)
        set(v) {
            prefs.edit().putBoolean("tutorial_seen", v).apply()
        }
}
