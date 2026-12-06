package android.suhareb.teacher.desk.data

val DEFAULT_ASSESSMENT_TYPES = listOf(
    "Class Test", "Quiz", "Homework", "Midterm Exam",
    "End of Term Exam", "Practical", "Oral", "Project"
)

data class Teacher(
    val name: String = "Dr. Jane Smith",
    val schools: List<String> = listOf("My School"),
    val subjects: List<String> = listOf("Mathematics", "Physics"),
    val classes: List<String> = listOf("Grade 10 Math"),
    val assessmentTypes: List<String> = DEFAULT_ASSESSMENT_TYPES,
)

/** [cls] is stored as both "class" and "grade" in JSON (the web app kept both). */
data class Student(
    val id: String,
    val name: String,
    val school: String,
    val cls: String,
    val subject: String,
    val status: String = "Active",
) {
    val isActive: Boolean get() = status != "notPromoted"
}

data class Assessment(
    val id: String,
    val school: String,
    val subject: String,
    val cls: String,
    val term: String,
    val year: String,
    val max: Double,
    val topic: String,
    val type: String,
)

/** Key in [AppData.marks] is "<assessmentId>_<studentId>". */
data class Mark(
    val score: Double?,
    val max: Double,
    val grade: String,
    val percentage: Double?,
    val remarks: String,
    val missed: Boolean,
)

data class NotPromotedRecord(
    val recordId: String,
    val studentId: String,
    val name: String,
    val school: String,
    val sourceClass: String,
    val subject: String,
    val reason: String,
    val date: String,
)

data class Lesson(
    val id: String,
    val subject: String,
    val title: String,
    val notes: String,
    val classes: List<String>,
    val cls: String,
)

data class ExamDoc(
    val id: String,
    val title: String,
    val fileName: String,
    val school: String,
    val cls: String,
    val subject: String,
    val type: String,
    val topic: String,
    val term: String,
    val year: Int,
    val size: Long,
    val uploadedAt: String,
)

data class AppData(
    val teacher: Teacher = Teacher(),
    val students: List<Student> = emptyList(),
    val assessments: List<Assessment> = emptyList(),
    val marks: Map<String, Mark> = emptyMap(),
    val notPromoted: List<NotPromotedRecord> = emptyList(),
    /** date (yyyy-MM-dd) -> studentId -> "Present" | "Absent" | "Late" */
    val attendance: Map<String, Map<String, String>> = emptyMap(),
    val lessons: List<Lesson> = emptyList(),
    val examDocuments: List<ExamDoc> = emptyList(),
)

fun markKey(assessmentId: String, studentId: String) = "${assessmentId}_$studentId"
