package android.suhareb.teacher.desk.export

import android.suhareb.teacher.desk.data.DataJson
import android.suhareb.teacher.desk.data.ExamDoc
import android.suhareb.teacher.desk.data.Repository
import android.suhareb.teacher.desk.logic.nowIso
import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** ZIP backup of the exam archive. Same manifest format as the web app, so both can restore each other's files. */
object ExamBackup {
    const val FORMAT = "TeacherDesk Exam Archive Backup"

    fun create(repo: Repository, docs: List<ExamDoc>, target: File) {
        val manifestExams = JSONArray()
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            docs.forEachIndexed { i, doc ->
                if (!repo.hasExamFile(doc.id)) {
                    throw IllegalStateException(
                        "The DOCX file for “${doc.title.ifBlank { doc.fileName.ifBlank { doc.id } }}” is missing from this device. No backup was created."
                    )
                }
                val original = doc.fileName.ifBlank { "exam-${i + 1}.docx" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                val path = "exams/${(i + 1).toString().padStart(3, '0')}_$original"
                zip.putNextEntry(ZipEntry(path))
                repo.examFile(doc.id).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                manifestExams.put(DataJson.examToJson(doc).put("backupPath", path))
            }
            val manifest = JSONObject().apply {
                put("format", FORMAT)
                put("version", 1)
                put("createdAt", nowIso())
                put("exams", manifestExams)
            }
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    class Prepared(val zipFile: File, val records: List<ExamDoc>, val paths: List<String>, val skipped: Int)

    /** Validates a backup. Throws IllegalStateException with a user-friendly message if it's not usable. */
    fun prepare(zipFile: File, existingIds: Set<String>): Prepared {
        val zf = try {
            ZipFile(zipFile)
        } catch (e: Exception) {
            throw IllegalStateException("This file is not a valid ZIP backup.")
        }
        zf.use { zip ->
            val manifestEntry = zip.getEntry("manifest.json")
                ?: throw IllegalStateException("This ZIP does not contain a TeacherDesk exam backup manifest.")
            val manifest = try {
                JSONObject(zip.getInputStream(manifestEntry).bufferedReader(Charsets.UTF_8).readText())
            } catch (e: Exception) {
                throw IllegalStateException("The backup manifest is damaged or invalid.")
            }
            val exams = manifest.optJSONArray("exams")
            if (manifest.optString("format") != FORMAT || manifest.optInt("version", -1) != 1 || exams == null) {
                throw IllegalStateException("This is not a supported TeacherDesk Exam Archive backup.")
            }
            if (exams.length() == 0) throw IllegalStateException("This backup does not contain any exams.")

            val known = existingIds.toMutableSet()
            val records = ArrayList<ExamDoc>()
            val paths = ArrayList<String>()
            var skipped = 0
            for (i in 0 until exams.length()) {
                val o = exams.optJSONObject(i)
                val backupPath = o?.optString("backupPath").orEmpty()
                if (o == null || backupPath.isEmpty() || !o.has("title") || o.opt("title") !is String) {
                    throw IllegalStateException("The backup contains an invalid exam record.")
                }
                val entry = zip.getEntry(backupPath)
                    ?: throw IllegalStateException("A document is missing from the backup: ${o.optString("fileName").ifBlank { o.optString("title") }}.")
                val size = if (entry.size >= 0) entry.size else zip.getInputStream(entry).use { it.readBytes().size.toLong() }
                val fileName = o.optString("fileName").ifBlank { backupPath.substringAfterLast('/') }
                if (size <= 0) throw IllegalStateException("The document $fileName is empty.")
                if (!fileName.lowercase().endsWith(".docx")) throw IllegalStateException("Unsupported document type in backup: $fileName.")
                val id = o.optString("id").ifBlank { "exam_restore_${System.currentTimeMillis()}_${records.size}" }
                if (id in known) {
                    skipped++
                    continue
                }
                known.add(id)
                records.add(DataJson.examFromJson(o).copy(id = id, fileName = fileName, size = size))
                paths.add(backupPath)
            }
            return Prepared(zipFile, records, paths, skipped)
        }
    }

    /** Copies the DOCX binaries into app storage. On failure, files written so far are removed again. */
    fun commit(repo: Repository, prepared: Prepared) {
        val written = ArrayList<String>()
        try {
            ZipFile(prepared.zipFile).use { zip ->
                prepared.records.forEachIndexed { i, rec ->
                    val entry = zip.getEntry(prepared.paths[i])!!
                    zip.getInputStream(entry).use { repo.saveExamFile(rec.id, it) }
                    written.add(rec.id)
                }
            }
        } catch (e: Exception) {
            written.forEach { repo.deleteExamFile(it) }
            throw e
        }
    }
}

// ------------------------------------------------------------------ DOCX preview (plain, offline)

sealed interface DocBlock {
    data class Para(val text: String, val bold: Boolean, val heading: Int) : DocBlock
    data class Table(val rows: List<List<String>>) : DocBlock
}

/**
 * Lightweight DOCX reader for the in-app preview: paragraphs, headings, bullet lines and tables.
 * Images and complex formatting are not shown (use Download to open the full document in Word).
 */
object DocxReader {
    fun read(file: File): List<DocBlock> {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: throw IllegalStateException("This file does not look like a Word document.")
            zip.getInputStream(entry).use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, "UTF-8")
                return parse(parser)
            }
        }
    }

    private fun parse(p: XmlPullParser): List<DocBlock> {
        val blocks = ArrayList<DocBlock>()
        var tableDepth = 0
        var rows = ArrayList<List<String>>()
        var cells = ArrayList<String>()
        val cell = StringBuilder()
        val para = StringBuilder()
        var inPara = false
        var style = ""
        var numbered = false
        var runBold = false
        var boldChars = 0
        var totalChars = 0

        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "w:p" -> { inPara = true; para.setLength(0); style = ""; numbered = false; boldChars = 0; totalChars = 0 }
                    "w:pStyle" -> style = p.getAttributeValue(null, "w:val") ?: ""
                    "w:numPr" -> numbered = true
                    "w:r" -> runBold = false
                    "w:b" -> {
                        val v = p.getAttributeValue(null, "w:val")
                        runBold = v == null || (v != "0" && v != "false")
                    }
                    "w:t" -> if (inPara) {
                        val text = p.nextText() ?: ""
                        para.append(text)
                        totalChars += text.length
                        if (runBold) boldChars += text.length
                    }
                    "w:tab" -> if (inPara) para.append("    ")
                    "w:br" -> if (inPara) para.append('\n')
                    "w:tbl" -> { tableDepth++; if (tableDepth == 1) rows = ArrayList() }
                    "w:tr" -> if (tableDepth == 1) cells = ArrayList()
                    "w:tc" -> if (tableDepth == 1) cell.setLength(0)
                }
                XmlPullParser.END_TAG -> when (p.name) {
                    "w:p" -> {
                        inPara = false
                        var text = para.toString()
                        if (numbered && text.isNotBlank()) text = "•  $text"
                        if (tableDepth > 0) {
                            if (text.isNotBlank()) {
                                if (cell.isNotEmpty()) cell.append('\n')
                                cell.append(text)
                            }
                        } else if (text.isNotBlank()) {
                            val heading = Regex("(?i)heading\\s*([1-6])").find(style)?.groupValues?.get(1)?.toIntOrNull()
                                ?: if (style.equals("Title", true)) 1 else 0
                            blocks.add(DocBlock.Para(text, totalChars > 0 && boldChars == totalChars, heading))
                        }
                    }
                    "w:tc" -> if (tableDepth == 1) cells.add(cell.toString())
                    "w:tr" -> if (tableDepth == 1) rows.add(cells)
                    "w:tbl" -> {
                        if (tableDepth == 1 && rows.isNotEmpty()) blocks.add(DocBlock.Table(rows))
                        tableDepth = (tableDepth - 1).coerceAtLeast(0)
                    }
                }
            }
            ev = p.next()
        }
        if (blocks.isEmpty()) blocks.add(DocBlock.Para("This document contains no readable text.", false, 0))
        return blocks
    }
}
