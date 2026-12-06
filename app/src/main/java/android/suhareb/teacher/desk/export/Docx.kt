package android.suhareb.teacher.desk.export

import android.suhareb.teacher.desk.data.AppData
import android.suhareb.teacher.desk.data.Assessment
import android.suhareb.teacher.desk.data.Student
import android.suhareb.teacher.desk.data.markKey
import android.suhareb.teacher.desk.logic.safeFilePart
import android.suhareb.teacher.desk.logic.automaticGrade
import android.suhareb.teacher.desk.logic.fmtNum
import android.suhareb.teacher.desk.logic.LocaleComparator
import android.suhareb.teacher.desk.logic.NaturalComparator
import android.suhareb.teacher.desk.logic.todayLocal
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Builds the same Word documents the web version produced (same layout, colours and wording),
 * without any external library: a .docx is just a ZIP of a few XML files.
 */
object Docx {
    private const val NS_W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val XML_HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"

    private fun esc(v: String) = v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")

    private fun run(value: String, bold: Boolean = false, color: String? = null, size: Int? = null): String {
        val props = StringBuilder()
        if (bold) props.append("<w:b/>")
        if (color != null) props.append("<w:color w:val=\"$color\"/>")
        if (size != null) props.append("<w:sz w:val=\"$size\"/><w:szCs w:val=\"$size\"/>")
        val rPr = if (props.isNotEmpty()) "<w:rPr>$props</w:rPr>" else ""
        return "<w:r>$rPr<w:t xml:space=\"preserve\">${esc(value)}</w:t></w:r>"
    }

    private fun paragraph(
        value: String, align: String? = null, after: Int? = null,
        bold: Boolean = false, color: String? = null, size: Int? = null,
    ): String {
        val pPr = StringBuilder()
        if (after != null) pPr.append("<w:spacing w:after=\"$after\"/>")
        if (align != null) pPr.append("<w:jc w:val=\"$align\"/>")
        val p = if (pPr.isNotEmpty()) "<w:pPr>$pPr</w:pPr>" else ""
        return "<w:p>$p${run(value, bold, color, size)}</w:p>"
    }

    private const val CELL_BORDERS =
        "<w:tcBorders><w:top w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/><w:left w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/>" +
            "<w:bottom w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/><w:right w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/></w:tcBorders>"

    private fun cell(value: String, width: Int?, fill: String, bold: Boolean, color: String, size: Int): String {
        val w = if (width != null) "<w:tcW w:w=\"$width\" w:type=\"dxa\"/>" else ""
        val shd = "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fill\"/>"
        val p = paragraph(value, after = 40, bold = bold, color = color, size = size)
        return "<w:tc><w:tcPr>$w$CELL_BORDERS$shd<w:vAlign w:val=\"center\"/></w:tcPr>$p</w:tc>"
    }

    private fun table(
        rows: List<List<String>>, widths: List<Int>,
        header: Boolean = false, labelColumn: Boolean = false,
    ): String {
        val grid = widths.joinToString("") { "<w:gridCol w:w=\"$it\"/>" }
        val body = rows.mapIndexed { ri, row ->
            val cells = row.mapIndexed { ci, c ->
                val isHeader = header && ri == 0
                val fill = when {
                    isHeader -> "6750A4"
                    labelColumn && ci == 0 -> "F1ECF8"
                    ri % 2 == 1 -> "F8F7FA"
                    else -> "FFFFFF"
                }
                cell(
                    c, widths.getOrNull(ci), fill,
                    bold = isHeader || (labelColumn && ci == 0),
                    color = if (isHeader) "FFFFFF" else "24212A",
                    size = if (isHeader) 20 else 19,
                )
            }.joinToString("")
            "<w:tr>${if (header && ri == 0) "<w:trPr><w:tblHeader/></w:trPr>" else ""}$cells</w:tr>"
        }.joinToString("")
        return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblBorders>" +
            "<w:top w:val=\"single\" w:sz=\"6\" w:color=\"C9C1D8\"/><w:left w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/>" +
            "<w:bottom w:val=\"single\" w:sz=\"6\" w:color=\"C9C1D8\"/><w:right w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/>" +
            "<w:insideH w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/><w:insideV w:val=\"single\" w:sz=\"4\" w:color=\"D6DCE5\"/>" +
            "</w:tblBorders><w:tblCellMar><w:top w:w=\"90\" w:type=\"dxa\"/><w:left w:w=\"100\" w:type=\"dxa\"/>" +
            "<w:bottom w:w=\"90\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>" +
            "<w:tblGrid>$grid</w:tblGrid>$body</w:tbl>"
    }

    private fun sectPr(landscape: Boolean): String {
        val (w, h) = if (landscape) 15840 to 12240 else 12240 to 15840
        return "<w:sectPr><w:footerReference w:type=\"default\" r:id=\"rId2\"/><w:pgSz w:w=\"$w\" w:h=\"$h\"/>" +
            "<w:pgMar w:top=\"720\" w:right=\"720\" w:bottom=\"720\" w:left=\"720\" w:header=\"360\" w:footer=\"600\" w:gutter=\"0\"/></w:sectPr>"
    }

    private fun pack(bodyXml: String, landscape: Boolean): ByteArray {
        val documentXml = "$XML_HEAD<w:document xmlns:w=\"$NS_W\" xmlns:r=\"$NS_R\"><w:body>$bodyXml${sectPr(landscape)}</w:body></w:document>"
        val stylesXml = "$XML_HEAD<w:styles xmlns:w=\"$NS_W\"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\"/>" +
            "<w:sz w:val=\"20\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"100\"/></w:pPr></w:pPrDefault></w:docDefaults></w:styles>"
        val contentTypes = "$XML_HEAD<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
            "<Override PartName=\"/word/footer1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml\"/></Types>"
        val rootRels = "$XML_HEAD<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>"
        val footer = "$XML_HEAD<w:ftr xmlns:w=\"$NS_W\"><w:p><w:pPr><w:pBdr><w:top w:val=\"single\" w:sz=\"4\" w:space=\"6\" w:color=\"D1D5DB\"/></w:pBdr>" +
            "<w:jc w:val=\"center\"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\"/><w:color w:val=\"64748B\"/><w:sz w:val=\"18\"/></w:rPr>" +
            "<w:t>Suhail Salim  |  Teacher Desk For Android  |  0743546710</w:t></w:r></w:p></w:ftr>"
        val docRels = "$XML_HEAD<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer\" Target=\"footer1.xml\"/></Relationships>"

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            listOf(
                "[Content_Types].xml" to contentTypes,
                "_rels/.rels" to rootRels,
                "word/document.xml" to documentXml,
                "word/styles.xml" to stylesXml,
                "word/footer1.xml" to footer,
                "word/_rels/document.xml.rels" to docRels,
            ).forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** One result row. [liveScores] holds unsaved text typed on the Grades screen, if any. */
    private fun resultRows(
        data: AppData, a: Assessment, liveScores: Map<String, String>,
        students: List<Student>,
        missedLabel: String?,
    ): List<List<String>> = students.map { st ->
        val key = markKey(a.id, st.id)
        val live = liveScores[key]
        val stored = data.marks[key]?.score
        val score: Double? = if (live != null) live.trim().toDoubleOrNull()?.takeIf { it.isFinite() } else stored
        val max = a.max.takeIf { it > 0 } ?: 20.0
        if (score != null) {
            val g = automaticGrade(score, max)
            listOf(st.name, fmtNum(score), g.grade, g.remarks)
        } else {
            listOf(st.name, missedLabel ?: "", "", "")
        }
    }

    // ---------------------------------------------------------------- public builders

    class Result(val bytes: ByteArray, val fileName: String)

    fun assessmentResults(data: AppData, a: Assessment, liveScores: Map<String, String>): Result? {
        // The web export matched students on school/class/subject without the not-promoted filter.
        val matching = data.students.filter { it.school == a.school && it.cls == a.cls && it.subject == a.subject }
        if (matching.isEmpty()) return null
        val metadata = listOf(
            listOf("Teacher", data.teacher.name),
            listOf("School", a.school),
            listOf("Class", a.cls),
            listOf("Year", a.year),
            listOf("Topic", a.topic),
            listOf("Maximum Score", fmtNum(a.max.takeIf { it > 0 } ?: 20.0)),
            listOf("Term", a.term),
            listOf("Subject", a.subject),
            listOf("Export Date", todayLocal()),
        )
        val rows = resultRows(data, a, liveScores, matching, missedLabel = null)
        val body = paragraph("ASSESSMENT RESULTS", "center", 100, bold = true, color = "6750A4", size = 34) +
            paragraph(a.topic.ifBlank { a.subject.ifBlank { "Assessment" } }, "center", 240, bold = true, size = 26) +
            table(metadata, listOf(2500, 6500), labelColumn = true) +
            paragraph("Student Results", after = 100, bold = true, color = "6750A4", size = 26) +
            table(listOf(listOf("Student Name", "Score", "Grade", "Remarks")) + rows, listOf(3000, 1000, 1000, 4000), header = true)
        val name = listOf("Results", a.topic, a.school, a.cls, a.term, a.year)
            .joinToString("_") { safeFilePart(it) } + ".docx"
        return Result(pack(body, landscape = false), name)
    }

    fun bulkResults(
        data: AppData, school: String, klass: String, subject: String, term: String, year: String,
        liveScores: Map<String, String>,
    ): Result? {
        val assessments = data.assessments.filter {
            it.school == school && it.cls == klass && it.subject == subject &&
                (term == "All" || it.term == term) && (year == "All" || it.year == year)
        }.sortedWith(
            compareBy<Assessment, String>(NaturalComparator) { it.year }
                .thenBy(LocaleComparator) { it.term }
                .thenBy(LocaleComparator) { it.topic }
        )
        if (assessments.isEmpty()) return null
        val students = data.students.filter { it.school == school && it.cls == klass && it.subject == subject }
            .sortedWith(compareBy<Student, String>(LocaleComparator) { it.name })
        if (students.isEmpty()) return null

        var body = paragraph("BULK ASSESSMENT RESULTS", "center", 100, bold = true, color = "6750A4", size = 34)
        body += paragraph("$school  |  $klass  |  $subject", "center", 180, bold = true, size = 25)
        body += table(
            listOf(
                listOf("Teacher", data.teacher.name), listOf("School", school), listOf("Class", klass),
                listOf("Subject", subject), listOf("Term", term), listOf("Year", year),
                listOf("Assessments included", assessments.size.toString()), listOf("Export Date", todayLocal()),
            ),
            listOf(2500, 6500), labelColumn = true,
        )
        assessments.forEachIndexed { index, a ->
            val rows = resultRows(data, a, liveScores, students, missedLabel = "Missed")
            body += paragraph("${index + 1}. ${a.topic.ifBlank { a.subject.ifBlank { "Assessment" } }}", after = 80, bold = true, color = "6750A4", size = 26)
            body += table(
                listOf(
                    listOf("Term", a.term), listOf("Year", a.year), listOf("Assessment Type", a.type),
                    listOf("Maximum Score", fmtNum(a.max.takeIf { it > 0 } ?: 20.0)),
                ),
                listOf(2500, 6500), labelColumn = true,
            )
            body += paragraph("Student Results", after = 60, bold = true, size = 22)
            body += table(listOf(listOf("Student Name", "Score", "Grade", "Remarks")) + rows, listOf(3000, 1000, 1000, 4000), header = true)
        }
        val name = listOf("Bulk_Results", school, klass, subject, term, year)
            .joinToString("_") { safeFilePart(it) } + ".docx"
        return Result(pack(body, landscape = false), name)
    }

    fun roster(data: AppData, school: String, klass: String, subject: String): Result? {
        val students = data.students.filter {
            it.isActive && it.school == school && it.cls == klass && it.subject == subject
        }.sortedWith(compareBy<Student, String>(LocaleComparator) { it.name })
        if (students.isEmpty()) return null
        val date = todayLocal()
        val metadata = listOf(
            listOf("Teacher", data.teacher.name), listOf("School", school), listOf("Class", klass),
            listOf("Subject", subject), listOf("Number of Students", students.size.toString()), listOf("Export Date", date),
        )
        val rows = listOf(listOf("No.", "Student Name", "School", "Class / Grade", "Subject")) +
            students.mapIndexed { i, s -> listOf((i + 1).toString(), s.name, s.school.ifBlank { school }, s.cls, s.subject.ifBlank { subject }) }
        val body = paragraph("STUDENT ROSTER", "center", 100, bold = true, color = "6750A4", size = 34) +
            paragraph("$school — $klass — $subject", "center", 240, bold = true, size = 25) +
            table(metadata, listOf(2800, 6200), labelColumn = true) +
            paragraph("Student List", after = 100, bold = true, color = "6750A4", size = 26) +
            table(rows, listOf(650, 3000, 2200, 1800, 2000), header = true)
        val name = listOf("Student_Roster", school, klass, subject, date)
            .joinToString("_") { safeFilePart(it) } + ".docx"
        return Result(pack(body, landscape = true), name)
    }
}
