package android.suhareb.teacher.desk.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads and writes the exact same JSON schema (version 3) used by the web version of TeacherDesk,
 * so backups can be moved between the old HTML app and this native app in either direction.
 */
object DataJson {

    // ---------- small helpers ----------

    private fun JSONObject.str(key: String): String =
        if (!has(key) || isNull(key)) "" else opt(key).let { if (it is String) it else it.toString() }

    private fun JSONObject.idStr(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val v = opt(key)
        return when (v) {
            is Number -> {
                val d = v.toDouble()
                if (d == Math.floor(d) && Math.abs(d) < 9.0e15) d.toLong().toString() else v.toString()
            }
            else -> v.toString()
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until length()) {
            if (!isNull(i)) {
                val s = opt(i).let { if (it is String) it else it.toString() }
                out.add(s)
            }
        }
        return out
    }

    private fun numberOrNull(v: Any?): Double? = when (v) {
        is Number -> v.toDouble().takeIf { it.isFinite() }
        is String -> v.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    private fun idValue(id: String): Any = id.toLongOrNull() ?: id

    private var idCounter = 0L

    /** Unique, increasing id (milliseconds like the web app's Date.now(), but never repeated). */
    @Synchronized
    fun newId(): String {
        val now = System.currentTimeMillis()
        idCounter = if (now > idCounter) now else idCounter + 1
        return idCounter.toString()
    }

    // ---------- parse ----------

    fun parse(text: String): AppData {
        val root = JSONObject(text.removePrefix("\uFEFF"))
        return fromJson(root)
    }

    /** True if [root] has the minimum structure the web app also required for imports. */
    fun looksLikeBackup(root: JSONObject): Boolean =
        root.optJSONObject("teacher") != null && root.optJSONArray("students") != null

    fun fromJson(root: JSONObject): AppData {
        val defaults = Teacher()
        val t = root.optJSONObject("teacher") ?: JSONObject()

        var schools = t.optJSONArray("schools").toStringList()
        if (schools.isEmpty()) {
            val legacy = t.str("school")
            schools = if (legacy.isNotBlank()) listOf(legacy) else defaults.schools
        }
        val subjects = if (t.optJSONArray("subjects") != null) t.optJSONArray("subjects").toStringList() else defaults.subjects
        val classes = if (t.optJSONArray("classes") != null) t.optJSONArray("classes").toStringList() else defaults.classes
        var types = t.optJSONArray("assessmentTypes").toStringList()
        if (types.isEmpty()) types = defaults.assessmentTypes

        val teacher = Teacher(
            name = if (t.has("name")) t.str("name") else defaults.name,
            schools = schools,
            subjects = subjects,
            classes = classes,
            assessmentTypes = types,
        )

        val students = ArrayList<Student>()
        root.optJSONArray("students")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: JSONObject()
                val cls = o.str("class").ifBlank { o.str("grade") }.ifBlank { "General Class" }
                students.add(
                    Student(
                        id = o.idStr("id").ifBlank { newId() },
                        name = o.str("name"),
                        school = o.str("school").ifBlank { teacher.schools.firstOrNull() ?: "My School" },
                        cls = cls,
                        subject = o.str("subject"),
                        status = o.str("status").ifBlank { "Active" },
                    )
                )
            }
        }

        val assessments = ArrayList<Assessment>()
        root.optJSONArray("assessments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                assessments.add(
                    Assessment(
                        id = o.idStr("id").ifBlank { newId() },
                        school = o.str("school"),
                        subject = o.str("subject"),
                        cls = o.str("class"),
                        term = o.str("term"),
                        year = o.idStr("year"),
                        max = numberOrNull(o.opt("max")) ?: 20.0,
                        topic = o.str("topic"),
                        type = o.str("type").ifBlank { o.str("assessmentType") },
                    )
                )
            }
        }

        val marks = LinkedHashMap<String, Mark>()
        root.optJSONObject("marks")?.let { mo ->
            val keys = mo.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val m = mo.optJSONObject(k) ?: continue
                marks[k] = Mark(
                    score = numberOrNull(m.opt("score")),
                    max = numberOrNull(m.opt("max")) ?: 20.0,
                    grade = m.str("grade"),
                    percentage = numberOrNull(m.opt("percentage")),
                    remarks = m.str("remarks"),
                    missed = m.optBoolean("missed", false),
                )
            }
        }

        val notPromoted = ArrayList<NotPromotedRecord>()
        root.optJSONArray("notPromoted")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                notPromoted.add(
                    NotPromotedRecord(
                        recordId = o.str("recordId").ifBlank { newId() },
                        studentId = o.idStr("studentId"),
                        name = o.str("name"),
                        school = o.str("school"),
                        sourceClass = o.str("sourceClass"),
                        subject = o.str("subject"),
                        reason = o.str("reason").ifBlank { "failed to pass" },
                        date = o.str("date"),
                    )
                )
            }
        }

        val attendance = LinkedHashMap<String, Map<String, String>>()
        root.optJSONObject("attendance")?.let { ao ->
            val dates = ao.keys()
            while (dates.hasNext()) {
                val date = dates.next()
                val day = ao.optJSONObject(date) ?: continue
                val dm = LinkedHashMap<String, String>()
                val ids = day.keys()
                while (ids.hasNext()) {
                    val id = ids.next()
                    dm[id] = day.str(id)
                }
                attendance[date] = dm
            }
        }

        val lessons = ArrayList<Lesson>()
        root.optJSONArray("lessons")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val single = o.str("class")
                val list = o.optJSONArray("classes").toStringList()
                lessons.add(
                    Lesson(
                        id = o.idStr("id").ifBlank { newId() },
                        subject = o.str("subject"),
                        title = o.str("title"),
                        notes = o.str("notes"),
                        classes = list,
                        cls = single,
                    )
                )
            }
        }

        val exams = ArrayList<ExamDoc>()
        root.optJSONArray("examDocuments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                exams.add(examFromJson(o))
            }
        }

        return AppData(teacher, students, assessments, marks, notPromoted, attendance, lessons, exams)
    }

    fun examFromJson(o: JSONObject): ExamDoc = ExamDoc(
        id = o.str("id"),
        title = o.str("title"),
        fileName = o.str("fileName"),
        school = o.str("school"),
        cls = o.str("class"),
        subject = o.str("subject"),
        type = o.str("type"),
        topic = o.str("topic"),
        term = o.str("term"),
        year = numberOrNull(o.opt("year"))?.toInt() ?: 0,
        size = numberOrNull(o.opt("size"))?.toLong() ?: 0L,
        uploadedAt = o.str("uploadedAt"),
    )

    // ---------- write ----------

    fun examToJson(d: ExamDoc): JSONObject = JSONObject().apply {
        put("id", d.id)
        put("title", d.title)
        put("fileName", d.fileName)
        put("school", d.school)
        put("class", d.cls)
        put("subject", d.subject)
        put("type", d.type)
        put("topic", d.topic)
        put("term", d.term)
        put("year", d.year)
        put("size", d.size)
        put("uploadedAt", d.uploadedAt)
    }

    fun toJson(data: AppData): JSONObject {
        val root = JSONObject()
        root.put("teacher", JSONObject().apply {
            put("name", data.teacher.name)
            put("schools", JSONArray(data.teacher.schools))
            put("subjects", JSONArray(data.teacher.subjects))
            put("classes", JSONArray(data.teacher.classes))
            put("assessmentTypes", JSONArray(data.teacher.assessmentTypes))
        })
        root.put("students", JSONArray().also { arr ->
            data.students.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", idValue(s.id))
                    put("name", s.name)
                    put("school", s.school)
                    put("class", s.cls)
                    put("subject", s.subject)
                    put("grade", s.cls)
                    put("status", s.status)
                })
            }
        })
        root.put("assessments", JSONArray().also { arr ->
            data.assessments.forEach { a ->
                arr.put(JSONObject().apply {
                    put("id", idValue(a.id))
                    put("school", a.school)
                    put("subject", a.subject)
                    put("class", a.cls)
                    put("term", a.term)
                    put("year", a.year)
                    put("max", a.max)
                    put("topic", a.topic)
                    put("type", a.type)
                })
            }
        })
        root.put("marks", JSONObject().also { mo ->
            data.marks.forEach { (k, m) ->
                mo.put(k, JSONObject().apply {
                    put("score", m.score ?: "")
                    put("max", m.max)
                    put("grade", m.grade)
                    put("percentage", m.percentage ?: JSONObject.NULL)
                    put("remarks", m.remarks)
                    put("missed", m.missed)
                })
            }
        })
        root.put("notPromoted", JSONArray().also { arr ->
            data.notPromoted.forEach { r ->
                arr.put(JSONObject().apply {
                    put("recordId", r.recordId)
                    put("studentId", idValue(r.studentId))
                    put("name", r.name)
                    put("school", r.school)
                    put("sourceClass", r.sourceClass)
                    put("subject", r.subject)
                    put("reason", r.reason)
                    put("date", r.date)
                })
            }
        })
        root.put("attendance", JSONObject().also { ao ->
            data.attendance.forEach { (date, day) ->
                ao.put(date, JSONObject().also { d -> day.forEach { (id, st) -> d.put(id, st) } })
            }
        })
        root.put("lessons", JSONArray().also { arr ->
            data.lessons.forEach { l ->
                arr.put(JSONObject().apply {
                    put("id", idValue(l.id))
                    put("subject", l.subject)
                    put("title", l.title)
                    put("notes", l.notes)
                    put("classes", JSONArray(l.classes))
                    put("class", l.cls)
                })
            }
        })
        root.put("examDocuments", JSONArray().also { arr -> data.examDocuments.forEach { arr.put(examToJson(it)) } })
        root.put("version", 3)
        return root
    }

    fun serialize(data: AppData, pretty: Boolean = false): String =
        toJson(data).let { if (pretty) it.toString(2) else it.toString() }
}
