package android.suhareb.teacher.desk.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.suhareb.teacher.desk.data.AppData
import android.suhareb.teacher.desk.data.Assessment
import android.suhareb.teacher.desk.data.DataJson
import android.suhareb.teacher.desk.data.ExamDoc
import android.suhareb.teacher.desk.data.Lesson
import android.suhareb.teacher.desk.data.Mark
import android.suhareb.teacher.desk.data.NotPromotedRecord
import android.suhareb.teacher.desk.data.Repository
import android.suhareb.teacher.desk.data.Student
import android.suhareb.teacher.desk.data.Teacher
import android.suhareb.teacher.desk.data.markKey
import android.suhareb.teacher.desk.export.Docx
import android.suhareb.teacher.desk.export.DocBlock
import android.suhareb.teacher.desk.export.DocxReader
import android.suhareb.teacher.desk.export.ExamBackup
import android.suhareb.teacher.desk.logic.MISSED_REMARK
import android.suhareb.teacher.desk.update.AppInfo
import android.suhareb.teacher.desk.update.CheckResult
import android.suhareb.teacher.desk.update.ReleaseInfo
import android.suhareb.teacher.desk.update.UpdateUi
import android.suhareb.teacher.desk.update.Updater
import android.suhareb.teacher.desk.logic.automaticGrade
import android.suhareb.teacher.desk.logic.fmtNum
import android.suhareb.teacher.desk.logic.hasScore
import android.suhareb.teacher.desk.logic.nowIso
import android.suhareb.teacher.desk.logic.splitCsv
import android.suhareb.teacher.desk.logic.studentsFor
import android.suhareb.teacher.desk.logic.todayLocal
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.random.Random

enum class Tab(val title: String, val subtitle: String) {
    Dashboard("Dashboard", "Classroom & Lesson Management Dashboard"),
    Roster("Student Roster", "Manage student records and filters"),
    Attendance("Attendance Management", "Track daily student attendance"),
    Grades("Grades & Performance", "Record scores and view assessment analytics"),
    Exams("Exam Archive", "Store, search and preview your exam documents"),
    Planner("Lesson Planner", "Organize lessons by subject"),
    Profile("Teacher Profile", "Update personal and subject details"),
}

enum class SaveState { None, Pending, Saved, Error }

class ConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String = "Delete",
    val destructive: Boolean = true,
    val onConfirm: () -> Unit,
)

/** A file the UI should now hand to the user (save to a chosen location, or open the share sheet). */
class OutFile(val file: File, val name: String, val mime: String, val share: Boolean, val title: String = name)

class ExamMeta(
    val title: String, val school: String, val cls: String, val subject: String, val type: String,
    val topic: String, val term: String, val year: Int, val fileName: String,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    var data by mutableStateOf(repo.load())
        private set

    // ---------- UI state ----------
    var tab by mutableStateOf(Tab.Dashboard)
        private set
    var studentDetailId by mutableStateOf<String?>(null)
        private set
    var plannerSubject by mutableStateOf("All")
    var darkMode by mutableStateOf(repo.darkMode)
        private set
    var tutorialVisible by mutableStateOf(!repo.tutorialSeen)
        private set
    var saveState by mutableStateOf(SaveState.None)
        private set
    var confirmRequest by mutableStateOf<ConfirmRequest?>(null)
        private set
    var alertMessage by mutableStateOf<String?>(null)
        private set
    var outbox by mutableStateOf<OutFile?>(null)
        private set
    var examStatus by mutableStateOf("Exam backups include the original Word files and all their archive details. Existing exams are kept when restoring; duplicates are skipped.")
        private set
    var examStatusIsError by mutableStateOf(false)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    /** Bumped whenever every screen should rebuild its local form state (after import / clear-data). */
    var resetCounter by mutableStateOf(0)
        private set

    val snackbar = SnackbarHostState()

    fun toast(message: String) {
        viewModelScope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun showAlert(message: String) { alertMessage = message }
    fun dismissAlert() { alertMessage = null }
    fun confirm(request: ConfirmRequest) { confirmRequest = request }
    fun dismissConfirm() { confirmRequest = null }
    fun outboxHandled() { outbox = null }

    // ---------- navigation ----------
    fun openTab(t: Tab) { tab = t; studentDetailId = null }
    fun openStudent(id: String) { studentDetailId = id }
    fun closeStudent() { studentDetailId = null }

    // ---------- theme / tutorial ----------
    fun toggleDark(systemIsDark: Boolean) {
        val next = !(darkMode ?: systemIsDark)
        darkMode = next
        repo.darkMode = next
    }

    fun showTutorial() { tutorialVisible = true }
    fun closeTutorial() { tutorialVisible = false; repo.tutorialSeen = true }

    // ---------- saving ----------
    private var saveJob: Job? = null
    private var dirty = false

    private fun mutate(block: AppData.() -> AppData) {
        data = data.block()
        scheduleSave()
    }

    private fun scheduleSave() {
        dirty = true
        saveState = SaveState.Pending
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(300)
            val snapshot = data
            dirty = false
            val ok = withContext(Dispatchers.IO) { repo.write(snapshot) }
            saveState = if (ok) SaveState.Saved else SaveState.Error
        }
    }

    /** Called when the app goes to the background so nothing waits in the 300 ms debounce. */
    fun flushPendingSave() {
        if (!dirty) return
        saveJob?.cancel()
        dirty = false
        saveState = if (repo.write(data)) SaveState.Saved else SaveState.Error
    }

    private fun writeNowAndVerify(newData: AppData): Boolean {
        saveJob?.cancel()
        dirty = false
        val ok = repo.write(newData)
        saveState = if (ok) SaveState.Saved else SaveState.Error
        return ok
    }

    // ---------- profile ----------
    fun saveProfile(name: String, schools: String, subjects: String, classes: String, types: String) {
        val s = splitCsv(schools)
        val t = splitCsv(types)
        mutate { copy(teacher = Teacher(name, s, splitCsv(subjects), splitCsv(classes), t)) }
        tab = Tab.Dashboard
        studentDetailId = null
        toast("Profile saved")
    }

    // ---------- students ----------
    fun addStudent(name: String, school: String, cls: String, subject: String): Boolean {
        val n = name.trim()
        if (n.isEmpty()) return false
        val student = Student(
            id = DataJson.newId(),
            name = n,
            school = school.ifBlank { data.teacher.schools.firstOrNull() ?: "" },
            cls = cls.trim().ifBlank { "General Class" },
            subject = subject.trim().ifBlank { data.teacher.subjects.firstOrNull() ?: "" },
        )
        mutate { copy(students = students + student) }
        return true
    }

    fun deleteStudent(id: String) {
        mutate { copy(students = students.filterNot { it.id == id }) }
        if (studentDetailId == id) studentDetailId = null
    }

    // ---------- promotion ----------
    /** [exceptions] maps studentId -> reason ("failed to pass" | "left class"). Returns the summary text. */
    fun promote(subject: String, source: String, target: String, exceptions: Map<String, String>): String {
        val group = data.students.filter { it.isActive && it.cls == source && it.subject == subject }
        val now = nowIso()
        val newRecords = group.filter { it.id in exceptions }.map { st ->
            NotPromotedRecord(
                recordId = "${st.id}_${System.currentTimeMillis()}_${Random.nextInt(36 * 36 * 36 * 36).toString(36)}",
                studentId = st.id,
                name = st.name.ifBlank { "Unnamed student" },
                school = st.school,
                sourceClass = source,
                subject = st.subject,
                reason = exceptions[st.id] ?: "failed to pass",
                date = now,
            )
        }
        mutate {
            copy(
                students = students.map { st ->
                    when {
                        st.id !in group.map { it.id }.toSet() -> st
                        st.id in exceptions -> st.copy(status = "notPromoted")
                        else -> st.copy(cls = target)
                    }
                },
                notPromoted = notPromoted + newRecords,
            )
        }
        val promoted = group.size - newRecords.size
        return "Promotion complete. $promoted $subject student(s) moved from $source to $target; their subject remains $subject. " +
            "${newRecords.size} student(s) added to Not Promoted Students."
    }

    // ---------- attendance ----------
    fun setAttendance(date: String, studentId: String, status: String) {
        mutate { copy(attendance = attendance + (date to ((attendance[date] ?: emptyMap()) + (studentId to status)))) }
    }

    fun markAll(date: String, studentIds: List<String>, status: String) {
        mutate {
            val day = (attendance[date] ?: emptyMap()) + studentIds.associateWith { status }
            copy(attendance = attendance + (date to day))
        }
    }

    fun saveAttendance() {
        flushPendingSave()
        mutateNoChangeSave()
        toast("Attendance saved")
    }

    private fun mutateNoChangeSave() {
        saveState = if (repo.write(data)) SaveState.Saved else SaveState.Error
    }

    // ---------- assessments & marks ----------
    fun addAssessment(
        school: String, subject: String, cls: String, term: String, year: String,
        max: String, topic: String, type: String,
    ): String {
        val a = Assessment(
            id = DataJson.newId(), school = school, subject = subject, cls = cls, term = term,
            year = year, max = max.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it != 0.0 } ?: 20.0,
            topic = topic.trim(), type = type.ifBlank { "Assessment" },
        )
        mutate { copy(assessments = assessments + a) }
        return a.id
    }

    fun deleteAssessment(id: String) {
        mutate {
            copy(
                assessments = assessments.filterNot { it.id == id },
                marks = marks.filterKeys { !it.startsWith("${id}_") },
            )
        }
    }

    private fun buildMark(raw: String, maxRaw: Double): Mark {
        val max = if (maxRaw.isFinite() && maxRaw != 0.0) maxRaw else 20.0
        val score = raw.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        return if (score != null) {
            val g = automaticGrade(score, max)
            Mark(score, max, g.grade, g.percentage, g.remarks, false)
        } else {
            Mark(null, max, "", null, MISSED_REMARK, true)
        }
    }

    fun commitMark(assessmentId: String, studentId: String, raw: String) {
        val a = data.assessments.firstOrNull { it.id == assessmentId } ?: return
        mutate { copy(marks = marks + (markKey(a.id, studentId) to buildMark(raw, a.max))) }
    }

    /** [texts] = what is currently typed in each score box (studentId -> text). */
    fun saveMarks(assessmentId: String, texts: Map<String, String>) {
        val a = data.assessments.firstOrNull { it.id == assessmentId } ?: return
        val updated = HashMap<String, Mark>()
        data.studentsFor(a).forEach { st ->
            val key = markKey(a.id, st.id)
            val existing = data.marks[key]
            val missedRow = existing != null && existing.missed && !existing.hasScore()
            if (missedRow) return@forEach
            val raw = texts[st.id] ?: existing?.score?.let { fmtNum(it) } ?: ""
            updated[key] = buildMark(raw, a.max)
        }
        mutate { copy(marks = marks + updated) }
        toast("Marks saved")
    }

    fun reopenMissed(assessmentId: String, studentId: String) {
        val key = markKey(assessmentId, studentId)
        val m = data.marks[key] ?: return
        mutate { copy(marks = marks + (key to m.copy(missed = false))) }
    }

    // ---------- lessons ----------
    fun addLesson(subject: String, title: String, notes: String, classes: List<String>) {
        val l = Lesson(DataJson.newId(), subject, title, notes, classes, classes.firstOrNull() ?: "")
        mutate { copy(lessons = lessons + l) }
        plannerSubject = subject
    }

    fun addBulkLessons(subject: String, rawTopics: String, classes: List<String>): Boolean {
        val topics = rawTopics.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (topics.isEmpty()) return false
        val created = topics.map {
            Lesson(DataJson.newId(), subject, it, "Bulk added lesson topic.", classes, classes.firstOrNull() ?: "")
        }
        mutate { copy(lessons = lessons + created) }
        plannerSubject = subject
        return true
    }

    fun deleteLesson(id: String) {
        mutate { copy(lessons = lessons.filterNot { it.id == id }) }
    }

    // ---------- exam archive ----------
    fun describeUri(uri: Uri): Pair<String, Long> {
        var name = "exam.docx"
        var size = -1L
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        return name to size
    }

    fun saveExam(uri: Uri, meta: ExamMeta, onFinished: (Boolean) -> Unit) {
        viewModelScope.launch {
            busy = "Saving exam…"
            val id = "exam_${System.currentTimeMillis()}_${Random.nextInt(36 * 36 * 36 * 36 * 36).toString(36)}"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val input = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: error("Could not open the selected file.")
                    repo.saveExamFile(id, input)
                }
            }
            busy = null
            result.onSuccess { size ->
                val doc = ExamDoc(
                    id, meta.title, meta.fileName, meta.school, meta.cls, meta.subject, meta.type,
                    meta.topic, meta.term, meta.year, size, nowIso(),
                )
                mutate { copy(examDocuments = listOf(doc) + examDocuments) }
                onFinished(true)
            }.onFailure {
                showAlert("Could not save this exam on the device. Check available storage and try again. ${it.message ?: ""}")
                onFinished(false)
            }
        }
    }

    fun deleteExam(id: String) {
        repo.deleteExamFile(id)
        mutate { copy(examDocuments = examDocuments.filterNot { it.id == id }) }
    }

    fun examFileOrNull(id: String): File? = repo.examFile(id).takeIf { it.exists() && it.length() > 0 }

    suspend fun readExamPreview(id: String): List<DocBlock> = withContext(Dispatchers.IO) {
        val f = examFileOrNull(id) ?: throw IllegalStateException("The original DOCX file is not present in this device storage.")
        DocxReader.read(f)
    }

    fun downloadExam(id: String) {
        val doc = data.examDocuments.firstOrNull { it.id == id } ?: return
        val f = examFileOrNull(id)
        if (f == null) {
            showAlert("The DOCX file is not available in this device storage. It may have been removed or restored from a JSON backup.")
            return
        }
        val name = doc.fileName.ifBlank { "${doc.title}.docx" }
        outbox = OutFile(f, name, DOCX_MIME, share = false)
    }

    private fun setExamStatus(msg: String, error: Boolean = false) { examStatus = msg; examStatusIsError = error }

    fun backupExams(share: Boolean) {
        val docs = data.examDocuments
        if (docs.isEmpty()) { showAlert("There are no exams in the archive to back up."); return }
        viewModelScope.launch {
            busy = if (share) "Preparing to share…" else "Preparing backup…"
            setExamStatus(if (share) "Preparing exam backup for sharing…" else "Collecting exam documents…")
            val filename = "TeacherDesk_Exam_Backup_${todayLocal()}.zip"
            val target = File(repo.shareDir(), filename)
            val result = withContext(Dispatchers.IO) { runCatching { ExamBackup.create(repo, docs, target) } }
            busy = null
            result.onSuccess {
                val mb = String.format(Locale.US, "%.2f MB", target.length() / 1024.0 / 1024.0)
                setExamStatus(
                    if (share) "Share sheet opened. ${docs.size} exam${if (docs.size == 1) "" else "s"} included ($mb)."
                    else "Backup created: ${docs.size} exam${if (docs.size == 1) "" else "s"} included ($mb). Choose where to save it."
                )
                outbox = OutFile(target, filename, "application/zip", share, "TeacherDesk Exam Backup")
            }.onFailure {
                setExamStatus(it.message ?: "Could not create the exam backup.", true)
                showAlert("Exam backup failed: ${it.message ?: it}")
            }
        }
    }

    fun restoreExams(uri: Uri) {
        viewModelScope.launch {
            busy = "Reading backup…"
            setExamStatus("Reading backup…")
            val tmp = File(getApplication<Application>().cacheDir, "restore_${System.currentTimeMillis()}.zip")
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    val input = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: error("Could not open the selected file.")
                    input.use { src -> tmp.outputStream().use { src.copyTo(it) } }
                    ExamBackup.prepare(tmp, data.examDocuments.map { it.id }.toSet())
                }
            }
            busy = null
            prepared.onFailure {
                tmp.delete()
                setExamStatus(it.message ?: "Could not restore this exam backup.", true)
                showAlert("Exam restore failed: ${it.message ?: it}")
            }.onSuccess { p ->
                if (p.records.isEmpty()) {
                    tmp.delete()
                    setExamStatus("Restore complete: all exams in this backup were already present.")
                    showAlert("All exams in this backup are already in your archive. No duplicates were added.")
                    return@onSuccess
                }
                val n = p.records.size
                confirm(
                    ConfirmRequest(
                        title = "Restore exams?",
                        message = "Restore $n exam${if (n == 1) "" else "s"} from this backup? Existing exams will be kept, and duplicate IDs will be skipped.",
                        confirmLabel = "Restore",
                        destructive = false,
                        onConfirm = { commitRestore(p) },
                    )
                )
            }
        }
    }

    private fun commitRestore(p: ExamBackup.Prepared) {
        viewModelScope.launch {
            busy = "Restoring…"
            val r = withContext(Dispatchers.IO) { runCatching { ExamBackup.commit(repo, p) } }
            p.zipFile.delete()
            busy = null
            r.onSuccess {
                mutate { copy(examDocuments = p.records + examDocuments) }
                val n = p.records.size
                setExamStatus("Restore successful: $n exam${if (n == 1) "" else "s"} added. Existing exams were preserved.")
                showAlert("Exam archive restored successfully. $n exam${if (n == 1) "" else "s"} added.")
            }.onFailure {
                setExamStatus(it.message ?: "Could not restore this exam backup.", true)
                showAlert("Exam restore failed: ${it.message ?: it}")
            }
        }
    }

    // ---------- Word exports ----------
    private fun deliver(result: Docx.Result?, emptyMessage: String) {
        if (result == null) { showAlert(emptyMessage); return }
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                File(repo.shareDir(), result.fileName).also { it.writeBytes(result.bytes) }
            }
            outbox = OutFile(file, result.fileName, DOCX_MIME, share = false)
        }
    }

    fun exportAssessmentResults(assessmentId: String, liveScores: Map<String, String>) {
        val a = data.assessments.firstOrNull { it.id == assessmentId }
        if (a == null) { showAlert("The selected assessment could not be found."); return }
        deliver(Docx.assessmentResults(data, a, liveScores), "There are no students matched to this assessment to export.")
    }

    fun exportBulkResults(school: String, klass: String, subject: String, term: String, year: String) {
        if (school.isBlank() || klass.isBlank() || subject.isBlank()) { showAlert("Please select a school, class and subject."); return }
        val hasAssessments = data.assessments.any {
            it.school == school && it.cls == klass && it.subject == subject &&
                (term == "All" || it.term == term) && (year == "All" || it.year == year)
        }
        if (!hasAssessments) { showAlert("No assessments match those filters."); return }
        deliver(Docx.bulkResults(data, school, klass, subject, term, year, emptyMap()), "No students match the selected school, class and subject.")
    }

    fun exportRoster(school: String, klass: String, subject: String) {
        if (school.isBlank() || klass.isBlank() || subject.isBlank()) {
            showAlert("Please select the school, class and subject before exporting the roster."); return
        }
        deliver(Docx.roster(data, school, klass, subject), "No active students match the selected school, class and subject.")
    }

    // ---------- JSON backup ----------
    fun exportJson(share: Boolean) {
        viewModelScope.launch {
            val name = "TeacherDesk_Backup_${todayLocal()}.json"
            val snapshot = data
            val file = withContext(Dispatchers.IO) {
                File(repo.shareDir(), name).also { it.writeText(DataJson.serialize(snapshot, pretty = true), Charsets.UTF_8) }
            }
            outbox = OutFile(file, name, "application/json", share, "TeacherDesk Backup")
        }
    }

    fun importJson(uri: Uri) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: error("Could not open the selected file.")
                    val root = try {
                        JSONObject(text.removePrefix("\uFEFF"))
                    } catch (e: Exception) {
                        throw IllegalStateException("This file is not valid JSON. Choose a TeacherDesk .json backup.")
                    }
                    if (!DataJson.looksLikeBackup(root)) {
                        throw IllegalStateException("Backup structure not recognised. It must contain a teacher object and a students array.")
                    }
                    DataJson.fromJson(root)
                }
            }
            parsed.onSuccess { imported ->
                if (writeNowAndVerify(imported)) {
                    data = imported
                    resetCounter++
                    tab = Tab.Dashboard
                    studentDetailId = null
                    showAlert("TeacherDesk backup imported successfully.")
                } else {
                    showAlert("Import failed: Could not save the imported data on this device. Storage may be full or restricted. Existing workspace was kept.")
                }
            }.onFailure {
                showAlert("Import failed: ${it.message ?: it}. Your current workspace was not intentionally replaced.")
            }
        }
    }

    // ---------- clear data ----------
    fun clearData(selected: Set<String>) {
        var clean = data
        if ("students" in selected) clean = clean.copy(students = emptyList(), notPromoted = emptyList())
        if ("attendance" in selected) clean = clean.copy(attendance = emptyMap())
        if ("assessments" in selected) clean = clean.copy(assessments = emptyList(), marks = emptyMap())
        if ("lessons" in selected) clean = clean.copy(lessons = emptyList())
        if ("examDocuments" in selected) clean = clean.copy(examDocuments = emptyList())
        if ("profile" in selected) clean = clean.copy(teacher = Teacher())
        if (writeNowAndVerify(clean)) {
            if ("examDocuments" in selected) viewModelScope.launch(Dispatchers.IO) { repo.deleteAllExamFiles() }
            data = clean
            resetCounter++
            tab = Tab.Dashboard
            studentDetailId = null
            showAlert("The selected TeacherDesk data has been deleted. All unselected data was kept.")
        } else {
            showAlert("TeacherDesk could not clear the selected data. Your existing workspace has been kept.")
        }
    }

    // ---------- in-app updates (GitHub releases) ----------
    var updateUi by mutableStateOf<UpdateUi>(UpdateUi.Idle)
        private set
    var updatePrompt by mutableStateOf(false)
        private set
    private var pendingInfo: ReleaseInfo? = null

    val updatesConfigured: Boolean get() = AppInfo.githubRepo.contains("/")
    val hasPendingUpdate: Boolean get() = pendingInfo != null

    init {
        // Quiet background check at most every 12 hours.
        val last = repo.prefs.getLong("last_update_check", 0L)
        if (updatesConfigured && System.currentTimeMillis() - last > 12L * 60 * 60 * 1000) checkForUpdates(silent = true)
    }

    fun dismissUpdatePrompt() { updatePrompt = false }

    fun checkForUpdates(silent: Boolean = false) {
        if (!updatesConfigured) {
            if (!silent) updateUi = UpdateUi.Failed("Update checking isn't set up in this build (the GitHub repository is unknown).")
            return
        }
        val current = updateUi
        if (current is UpdateUi.Checking || current is UpdateUi.Downloading) return
        viewModelScope.launch {
            if (!silent) updateUi = UpdateUi.Checking
            val result = withContext(Dispatchers.IO) { Updater.check(AppInfo.githubRepo, AppInfo.versionName(getApplication<Application>())) }
            repo.prefs.edit().putLong("last_update_check", System.currentTimeMillis()).apply()
            when (result) {
                is CheckResult.UpToDate -> { if (!silent) updateUi = UpdateUi.UpToDate(result.version) }
                is CheckResult.Available -> {
                    pendingInfo = result.info
                    updateUi = UpdateUi.Available(result.info)
                    updatePrompt = true
                }
                is CheckResult.Failed -> { if (!silent) updateUi = UpdateUi.Failed(result.message) }
            }
        }
    }

    fun downloadUpdate() {
        val info = pendingInfo ?: return
        if (updateUi is UpdateUi.Downloading) return
        updatePrompt = false
        updateUi = UpdateUi.Downloading(info, 0L, info.sizeBytes)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Updater.download(getApplication<Application>(), info) { done, total -> updateUi = UpdateUi.Downloading(info, done, total) } }
            }
            result.onSuccess { file ->
                updateUi = UpdateUi.Ready(info, file)
                installUpdate()
            }.onFailure {
                updateUi = UpdateUi.Failed(it.message ?: "The download failed. Please try again.")
            }
        }
    }

    fun installUpdate() {
        val ready = updateUi as? UpdateUi.Ready ?: return
        val app = getApplication<Application>()
        if (!Updater.canInstall(app)) {
            Updater.openInstallPermissionSettings(app)
            toast("Allow “Install unknown apps” for Teacher Desk, then come back and tap Install update.")
            return
        }
        runCatching { Updater.launchInstaller(app, ready.file) }
            .onFailure { showAlert("Couldn't open the installer: ${it.message ?: it}") }
    }

    override fun onCleared() {
        flushPendingSave()
        super.onCleared()
    }

    companion object {
        const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    }
}
