@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.net.Uri
import android.suhareb.teacher.desk.data.ExamDoc
import android.suhareb.teacher.desk.export.DocBlock
import android.suhareb.teacher.desk.logic.LocaleComparator
import android.suhareb.teacher.desk.logic.allClasses
import android.suhareb.teacher.desk.logic.allTopics
import android.suhareb.teacher.desk.logic.fmtMb
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.ConfirmRequest
import android.suhareb.teacher.desk.ui.Dropdown
import android.suhareb.teacher.desk.ui.ExamMeta
import android.suhareb.teacher.desk.ui.FilledAction
import android.suhareb.teacher.desk.ui.FormDialog
import android.suhareb.teacher.desk.ui.LocalFileIO
import android.suhareb.teacher.desk.ui.Opt
import android.suhareb.teacher.desk.ui.SectionTitle
import android.suhareb.teacher.desk.ui.SuggestField
import android.suhareb.teacher.desk.ui.EmptyNote
import android.suhareb.teacher.desk.ui.TonalAction
import android.suhareb.teacher.desk.ui.toOpts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Calendar

private val DOCX_MIMES = arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/octet-stream")
private val ZIP_MIMES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

@Composable
fun ExamsScreen(vm: AppViewModel) {
    val d = vm.data
    val fileIO = LocalFileIO.current
    var search by rememberSaveable { mutableStateOf("") }
    var fSchool by rememberSaveable { mutableStateOf("All") }
    var fSubject by rememberSaveable { mutableStateOf("All") }
    var fYear by rememberSaveable { mutableStateOf("All") }
    var showUpload by rememberSaveable { mutableStateOf(false) }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }

    val docs = d.examDocuments
    val schools = docs.map { it.school }.filter { it.isNotBlank() }.distinct().sortedWith(LocaleComparator)
    val subjects = docs.map { it.subject }.filter { it.isNotBlank() }.distinct().sortedWith(LocaleComparator)
    val years = docs.map { it.year.toString() }.distinct().sortedWith(LocaleComparator)
    val school = if (fSchool in schools) fSchool else "All"
    val subject = if (fSubject in subjects) fSubject else "All"
    val year = if (fYear in years) fYear else "All"
    val q = search.trim().lowercase()
    val filtered = docs.filter { x ->
        val hay = listOf(x.title, x.fileName, x.topic, x.subject, x.type, x.school, x.cls, x.term, x.year.toString()).joinToString(" ").lowercase()
        (q.isEmpty() || hay.contains(q)) && (school == "All" || x.school == school) &&
            (subject == "All" || x.subject == subject) && (year == "All" || x.year.toString() == year)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            AppCard {
                SectionTitle("Your Exam Library", "Keep the DOCX exams you have set, organised by school, class, subject and term.")
                FilledAction("Upload Exam DOCX", { showUpload = true }, Modifier.fillMaxWidth())
            }
        }
        item {
            AppCard {
                SectionTitle("Exam Backup & Restore", "Back up the original DOCX files together with their archive details. Restore them later, even on another device.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalAction("Download Backup (.zip)", { vm.backupExams(false) }, Modifier.weight(1f))
                    TonalAction("Share Backup", { vm.backupExams(true) }, Modifier.weight(1f))
                }
                OutlinedButton(onClick = { fileIO.pick(ZIP_MIMES) { vm.restoreExams(it) } }, Modifier.fillMaxWidth()) { Text("Restore Exam Backup (.zip)") }
                Text(
                    vm.examStatus, style = MaterialTheme.typography.bodySmall,
                    color = if (vm.examStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            AppCard {
                OutlinedTextField(search, { search = it }, singleLine = true, label = { Text("Search exams or topics") }, modifier = Modifier.fillMaxWidth())
                Dropdown("School", school, listOf(Opt("All", "All schools")) + schools.toOpts(), { fSchool = it }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dropdown("Subject", subject, listOf(Opt("All", "All subjects")) + subjects.toOpts(), { fSubject = it }, Modifier.weight(1f))
                    Dropdown("Year", year, listOf(Opt("All", "All years")) + years.toOpts(), { fYear = it }, Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${filtered.size} of ${docs.size} exam${if (docs.size == 1) "" else "s"} shown", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { search = ""; fSchool = "All"; fSubject = "All"; fYear = "All" }) { Text("Clear filters") }
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyNote(
                    if (docs.isNotEmpty()) "No exams match these filters. Try clearing the filters or changing your search."
                    else "Your exam archive is empty. Upload a DOCX exam to get started."
                )
            }
        } else {
            items(filtered, key = { it.id }) { doc ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(doc.type, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(doc.title, style = MaterialTheme.typography.titleSmall)
                        Text(doc.fileName.ifBlank { "Exam document.docx" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${doc.subject} · ${doc.cls} · ${doc.topic}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${doc.school} · ${doc.term} · ${doc.year} · ${if (doc.size > 0) fmtMb(doc.size) else "DOCX"}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { previewId = doc.id }) { Text("Preview") }
                            OutlinedButton(onClick = { vm.downloadExam(doc.id) }) { Text("Download") }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = {
                                vm.confirm(
                                    ConfirmRequest(
                                        "Delete exam",
                                        "Delete “${doc.title}” from the exam archive? This cannot be undone.",
                                        onConfirm = { vm.deleteExam(doc.id); if (previewId == doc.id) previewId = null },
                                    )
                                )
                            }) { Icon(Icons.Filled.Delete, contentDescription = "Delete ${doc.title}", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Exam files are saved on this device for offline access. Use Exam Backup & Restore above to preserve the original DOCX files; the standard JSON backup does not include document binaries.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showUpload) UploadDialog(vm, onClose = { showUpload = false })
    previewId?.let { id -> d.examDocuments.firstOrNull { it.id == id }?.let { PreviewDialog(vm, it) { previewId = null } } }
}

@Composable
private fun UploadDialog(vm: AppViewModel, onClose: () -> Unit) {
    val d = vm.data
    val fileIO = LocalFileIO.current
    val schools = d.teacher.schools.ifEmpty { listOf("My School") }
    val classes = d.allClasses().sortedWith(LocaleComparator)
    val subjects = d.teacher.subjects.ifEmpty { listOf("General") }
    val types = d.teacher.assessmentTypes
    var uri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var fileSize by remember { mutableStateOf(-1L) }
    var title by remember { mutableStateOf("") }
    var school by remember { mutableStateOf(schools.first()) }
    var cls by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf(subjects.first()) }
    var type by remember { mutableStateOf(types.firstOrNull() ?: "") }
    var topic by remember { mutableStateOf("") }
    var term by remember { mutableStateOf("Term 1") }
    var year by remember { mutableStateOf(Calendar.getInstance().get(Calendar.YEAR).toString()) }
    var saving by remember { mutableStateOf(false) }

    FormDialog(
        title = "Add Exam to Archive",
        subtitle = "Upload a Word document and organise it with your teaching records.",
        confirmLabel = if (saving) "Saving exam…" else "Save to Exam Archive",
        confirmEnabled = !saving && uri != null && title.isNotBlank() && cls.isNotBlank() && topic.isNotBlank() && year.toIntOrNull() != null,
        onConfirm = {
            val u = uri ?: return@FormDialog
            if (!fileName.lowercase().endsWith(".docx")) { vm.showAlert("Please upload a Microsoft Word .docx file."); return@FormDialog }
            if (fileSize > 20L * 1024 * 1024) { vm.showAlert("This file is larger than 20 MB. Please choose a smaller DOCX file."); return@FormDialog }
            saving = true
            vm.saveExam(u, ExamMeta(title.trim(), school, cls, subject, type, topic.trim(), term, year.toInt(), fileName)) { ok ->
                saving = false
                if (ok) onClose()
            }
        },
        onDismiss = onClose,
    ) {
        OutlinedButton(onClick = {
            fileIO.pick(DOCX_MIMES) { picked ->
                uri = picked
                val (n, s) = vm.describeUri(picked)
                fileName = n; fileSize = s
            }
        }, Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.UploadFile, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uri == null) "Choose exam document (.docx)" else fileName, maxLines = 1)
        }
        Text("DOCX only. Maximum file size: 20 MB.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(title, { if (it.length <= 120) title = it }, label = { Text("Exam title") }, placeholder = { Text("e.g. Senior 4 Physics Midterm Exam") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Dropdown("School", school, schools.toOpts(), { school = it }, Modifier.fillMaxWidth())
        Dropdown("Class / Grade", cls, classes.toOpts(), { cls = it }, Modifier.fillMaxWidth(), placeholder = "Choose class")
        Dropdown("Subject", subject, subjects.toOpts(), { subject = it }, Modifier.fillMaxWidth())
        Dropdown("Assessment type", type, types.toOpts(), { type = it }, Modifier.fillMaxWidth())
        SuggestField("Exam topic", topic, { topic = it }, d.allTopics(subject), Modifier.fillMaxWidth(), placeholder = "Choose or enter a topic")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dropdown("Term", term, listOf("Term 1", "Term 2", "Term 3", "Other").toOpts(), { term = it }, Modifier.weight(1f))
            OutlinedTextField(year, { year = it.filter(Char::isDigit) }, label = { Text("Year") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewDialog(vm: AppViewModel, doc: ExamDoc, onClose: () -> Unit) {
    val state by produceState<Result<List<DocBlock>>?>(initialValue = null, doc.id) {
        value = runCatching { vm.readExamPreview(doc.id) }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(doc.title, style = MaterialTheme.typography.titleMedium)
                        Text("${doc.school} · ${doc.cls} · ${doc.subject} · ${doc.term} ${doc.year}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { vm.downloadExam(doc.id) }) { Text("Download") }
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close preview") }
                }
                HorizontalDivider()
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val r = state
                    when {
                        r == null -> {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        }
                        r.isFailure -> {
                            Text("Could not preview this document", style = MaterialTheme.typography.titleSmall)
                            Text(r.exceptionOrNull()?.message ?: "The DOCX file may be damaged or unsupported.")
                            Text("Use Download to open it in Word.", style = MaterialTheme.typography.bodySmall)
                        }
                        else -> {
                            Text(
                                "Simple text preview (images and complex formatting are not shown). Use Download for the full document.",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            r.getOrThrow().forEach { block ->
                                when (block) {
                                    is DocBlock.Para -> Text(
                                        block.text,
                                        style = when (block.heading) {
                                            1 -> MaterialTheme.typography.headlineSmall
                                            2 -> MaterialTheme.typography.titleLarge
                                            3 -> MaterialTheme.typography.titleMedium
                                            else -> MaterialTheme.typography.bodyMedium
                                        },
                                        fontWeight = if (block.bold || block.heading > 0) FontWeight.Bold else null,
                                    )
                                    is DocBlock.Table -> Column(
                                        Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        block.rows.forEachIndexed { ri, row ->
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (ri % 2 == 0) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
                                            ) {
                                                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    row.forEach { cell -> Text(cell, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
