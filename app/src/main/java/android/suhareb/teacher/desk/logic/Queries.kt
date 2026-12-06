package android.suhareb.teacher.desk.logic

import android.suhareb.teacher.desk.data.AppData
import android.suhareb.teacher.desk.data.Assessment
import android.suhareb.teacher.desk.data.Mark
import android.suhareb.teacher.desk.data.Student
import android.suhareb.teacher.desk.data.markKey

fun AppData.defaultSchool(): String = teacher.schools.firstOrNull() ?: "My School"

fun AppData.activeStudents(): List<Student> = students.filter { it.isActive }

/** Classes from the teacher profile plus every class a student is in. */
fun AppData.allClasses(): List<String> =
    (teacher.classes + students.map { it.cls }).distinctNotBlank()

fun AppData.allSubjects(): List<String> =
    (teacher.subjects + students.map { it.subject }).distinctNotBlank()

fun AppData.allSchools(): List<String> =
    (teacher.schools + students.map { it.school }).distinctNotBlank()

/** Topics offered when creating assessments / lessons / exam uploads. */
fun AppData.allTopics(subject: String? = null): List<String> {
    val matchingLessons = if (subject == null) emptyList() else lessons.filter { it.subject == subject }.map { it.title }
    return (matchingLessons + lessons.map { it.title } + assessments.map { it.topic } + examDocuments.map { it.topic })
        .distinctNotBlank().sortedWith(LocaleComparator)
}

fun Mark.hasScore(): Boolean = score != null && score.isFinite()

/** Active students that belong to this assessment (same school, class and subject). */
fun AppData.studentsFor(a: Assessment): List<Student> = students.filter {
    it.isActive && it.school == a.school && it.cls == a.cls && it.subject == a.subject
}

/** Archive view: web app does not exclude not-promoted students here. */
fun AppData.archiveStudentsFor(a: Assessment): List<Student> = students.filter {
    it.school == a.school && it.cls == a.cls && it.subject == a.subject
}

fun AppData.averageAttendancePercent(): Int {
    var total = 0
    var present = 0
    attendance.values.forEach { day ->
        day.values.forEach { status ->
            total++
            if (status == "Present") present++
        }
    }
    return if (total > 0) Math.round(present.toDouble() / total * 100).toInt()
    else if (students.isNotEmpty()) 100 else 0
}

data class RankedStudent(val student: Student, val average: Double, val count: Int)

fun AppData.rankings(school: String, cls: String, subject: String): List<RankedStudent> {
    return students.filter {
        (school == "All" || it.school == school) &&
            (cls == "All" || it.cls == cls) &&
            (subject == "All" || it.subject == subject)
    }.mapNotNull { st ->
        val pcts = assessments
            .filter { it.school == st.school && it.cls == st.cls && it.subject == st.subject }
            .mapNotNull { a -> marks[markKey(a.id, st.id)] }
            .filter { it.hasScore() && it.max > 0 }
            .map { it.score!! / it.max * 100 }
        if (pcts.isEmpty()) null else RankedStudent(st, pcts.average(), pcts.size)
    }
}

data class StudentAttendance(val present: Int, val total: Int) {
    val percent: Int get() = if (total > 0) Math.round(present.toDouble() / total * 100).toInt() else 100
}

fun AppData.attendanceFor(studentId: String): StudentAttendance {
    var total = 0
    var present = 0
    attendance.values.forEach { day ->
        val s = day[studentId]
        if (!s.isNullOrEmpty()) {
            total++
            if (s == "Present") present++
        }
    }
    return StudentAttendance(present, total)
}
