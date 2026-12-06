@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.data.AppData
import android.suhareb.teacher.desk.data.Assessment
import android.suhareb.teacher.desk.data.Student
import android.suhareb.teacher.desk.data.markKey
import android.suhareb.teacher.desk.logic.LocaleComparator
import android.suhareb.teacher.desk.logic.NaturalComparator
import android.suhareb.teacher.desk.logic.allClasses
import android.suhareb.teacher.desk.logic.allTopics
import android.suhareb.teacher.desk.logic.archiveStudentsFor
import android.suhareb.teacher.desk.logic.automaticGrade
import android.suhareb.teacher.desk.logic.distinctNotBlank
import android.suhareb.teacher.desk.logic.fmt1
import android.suhareb.teacher.desk.logic.fmtNum
import android.suhareb.teacher.desk.logic.hasScore
import android.suhareb.teacher.desk.logic.studentsFor
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.ChartPoint
import android.suhareb.teacher.desk.ui.ConfirmRequest
import android.suhareb.teacher.desk.ui.Dropdown
import android.suhareb.teacher.desk.ui.EmptyNote
import android.suhareb.teacher.desk.ui.FilledAction
import android.suhareb.teacher.desk.ui.FormDialog
import android.suhareb.teacher.desk.ui.Opt
import android.suhareb.teacher.desk.ui.PerformanceChart
import android.suhareb.teacher.desk.ui.SectionTitle
import android.suhareb.teacher.desk.ui.SuggestField
import android.suhareb.teacher.desk.ui.TonalAction
import android.suhareb.teacher.desk.ui.toOpts
import android.suhareb.teacher.desk.ui.theme.bad
import android.suhareb.teacher.desk.ui.theme.good
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun GradesScreen(vm: AppViewModel, dark: Boolean) {
    val d = vm.data
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var selectedId by rememberSaveable { mutableStateOf("") }
    val assessment = d.assessments.firstOrNull { it.id == selectedId }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showBulk by rememberSaveable { mutableStateOf(false) }
    var studentSearch by rememberSaveable(selectedId) { mutableStateOf("") }
    val texts = remember(selectedId) { mutableStateMapOf<String, String>() }
    var chartSelected by remember(selectedId) { mutableStateOf<Int?>(null) }

    val matching = if (assessment != null) d.studentsFor(assessment) else emptyList()

    /** Unsaved text typed in score boxes, keyed like the marks map (for exports). */
    fun liveScores(): Map<String, String> =
        assessment?.let { a -> texts.mapKeys { markKey(a.id, it.key) } } ?: emptyMap()

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            AppCard {
                Dropdown(
                    "Select Assessment", assessment?.id ?: "",
                    d.assessments.map {
                        Opt(it.id, "${it.topic} (${it.type.ifBlank { "Assessment" }} • ${it.school} • ${it.cls} • ${it.subject})")
                    },
                    { selectedId = it }, Modifier.fillMaxWidth(), placeholder = "Select assessment...",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalAction("Add Assessment", { showAdd = true }, Modifier.weight(1f))
                    FilledAction("Save Marks", { assessment?.let { vm.saveMarks(it.id, texts.toMap()) } }, Modifier.weight(1f), enabled = assessment != null)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        if (assessment == null) vm.showAlert("Please select an assessment before exporting results.")
                        else vm.exportAssessmentResults(assessment.id, liveScores())
                    }, Modifier.weight(1f)) { Text("Export (.docx)") }
                    OutlinedButton(onClick = { showBulk = true }, Modifier.weight(1f)) { Text("Bulk Export") }
                }
            }
        }
        item {
            AppCard {
                Text(
                    if (assessment != null) "Marks for: ${assessment.topic} (${assessment.school}, ${assessment.cls}, ${assessment.subject})" else "Input Student Marks",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (assessment == null) {
                    EmptyNote("Please choose an assessment.")
                } else if (matching.isEmpty()) {
                    EmptyNote("No students found matching School: \"${assessment.school}\", Class: \"${assessment.cls}\", Subject: \"${assessment.subject}\". Add students to this criteria in the Roster tab.")
                } else {
                    OutlinedTextField(
                        value = studentSearch, onValueChange = { studentSearch = it }, singleLine = true,
                        label = { Text("Search students in this assessment") }, modifier = Modifier.fillMaxWidth(),
                    )
                    val q = studentSearch.trim().lowercase()
                    matching.forEachIndexed { index, st ->
                        if (q.isEmpty() || st.name.lowercase().contains(q)) {
                            key(st.id) { MarkRow(vm, d, assessment, st, index + 1, texts, dark) }
                        }
                    }
                }
            }
        }
        item {
            AppCard {
                SectionTitle("Performance Analytics Curve")
                val points = matching.mapNotNull { st ->
                    val m = d.marks[markKey(assessment!!.id, st.id)]
                    if (m != null && m.hasScore() && m.max > 0) ChartPoint(st.name, m.score!! / m.max * 100, "") else null
                }
                if (assessment == null) {
                    EmptyNote("Select an assessment to view performance line graph")
                } else if (matching.isEmpty()) {
                    EmptyNote("No students matching criteria")
                } else if (points.isEmpty()) {
                    EmptyNote("Enter and save marks to display the performance curve.")
                } else {
                    PerformanceChart(points, chartSelected, { chartSelected = it }, dark = dark)
                    val above = points.count { it.value > 50 }
                    val below = points.count { it.value < 50 }
                    val at = points.count { it.value == 50.0 }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("● Above 50%: $above", color = good(dark), style = MaterialTheme.typography.labelMedium)
                        Text("● Below 50%: $below", color = bad(dark), style = MaterialTheme.typography.labelMedium)
                        if (at > 0) Text("● Exactly 50%: $at", style = MaterialTheme.typography.labelMedium)
                    }
                    chartSelected?.let { i ->
                        points.getOrNull(i)?.let { p ->
                            Text("${p.label.ifBlank { "Unnamed student" }}: ${fmt1(p.value)}%", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    val avg = points.map { it.value }.average()
                    Text(
                        "${points.size} students, $above above 50%, $below below 50%, $at exactly 50%, average ${fmt1(avg)}%, range ${fmt1(points.minOf { it.value })}–${fmt1(points.maxOf { it.value })}%. Tap a point for details.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            ArchiveCard(vm, d, onOpen = { id ->
                selectedId = id
                scope.launch { listState.animateScrollToItem(1) }
            })
        }
    }

    if (showAdd) AddAssessmentDialog(vm, onClose = { showAdd = false }, onCreated = { selectedId = it })
    if (showBulk) BulkExportDialog(vm, onClose = { showBulk = false })
}

@Composable
private fun MarkRow(
    vm: AppViewModel, d: AppData, a: Assessment, st: Student, number: Int,
    texts: MutableMap<String, String>, dark: Boolean,
) {
    val key = markKey(a.id, st.id)
    val mark = d.marks[key]
    val storedText = mark?.score?.let { fmtNum(it) } ?: ""
    val text = texts[st.id] ?: storedText
    val isMissed = mark != null && mark.missed && !mark.hasScore()
    val live = automaticGrade(text.trim().toDoubleOrNull(), a.max)
    val focusManager = LocalFocusManager.current
    var hadFocus by remember { mutableStateOf(false) }

    fun commitIfChanged() {
        val t = texts[st.id] ?: return
        if (t.trim() != storedText) vm.commitMark(a.id, st.id, t)
    }

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$number. ${st.name}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(st.school, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (isMissed) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text("Missed") })
                    TextButton(onClick = { texts[st.id] = ""; vm.reopenMissed(a.id, st.id) }) { Text("Enter score") }
                }
                Text("Student did not sit this assessment.", style = MaterialTheme.typography.bodySmall)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { texts[st.id] = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Score") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { commitIfChanged(); focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.width(120.dp).onFocusChanged {
                            if (hadFocus && !it.isFocused) commitIfChanged()
                            hadFocus = it.isFocused
                        },
                    )
                    Text("/ ${fmtNum(a.max)}", style = MaterialTheme.typography.bodyLarge)
                }
                val gradeText = live.grade + (live.percentage?.let { " (${fmt1(it)}%)" } ?: "")
                Text(
                    gradeText, style = MaterialTheme.typography.titleSmall,
                    color = when {
                        live.percentage == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        live.percentage >= 50 -> good(dark)
                        else -> bad(dark)
                    },
                )
                Text(live.remarks, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ArchiveCard(vm: AppViewModel, d: AppData, onOpen: (String) -> Unit) {
    var fYear by rememberSaveable { mutableStateOf("All") }
    var fSubject by rememberSaveable { mutableStateOf("All") }
    var fTopic by rememberSaveable { mutableStateOf("All") }
    var fTerm by rememberSaveable { mutableStateOf("All") }
    var fSchool by rememberSaveable { mutableStateOf("All") }
    var expanded by rememberSaveable { mutableStateOf("") }

    fun values(sel: (Assessment) -> String) =
        d.assessments.map { sel(it).trim() }.filter { it.isNotEmpty() }.distinct().sortedWith(NaturalComparator)
    val years = values { it.year }; val subjects = values { it.subject }; val topics = values { it.topic }
    val terms = values { it.term }; val schools = values { it.school }
    fun valid(v: String, list: List<String>) = if (v == "All" || v in list) v else "All"
    val year = valid(fYear, years); val subject = valid(fSubject, subjects); val topic = valid(fTopic, topics)
    val term = valid(fTerm, terms); val school = valid(fSchool, schools)

    val filtered = d.assessments.filter {
        (year == "All" || it.year == year) && (subject == "All" || it.subject == subject) &&
            (topic == "All" || it.topic == topic) && (term == "All" || it.term == term) && (school == "All" || it.school == school)
    }
    val grouped = filtered.groupBy { it.subject.ifBlank { "Unspecified subject" } }

    AppCard {
        SectionTitle("Assessment Archive by Subject", "Saved assessments and their recorded student results appear here. Use the filters to narrow the archive.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dropdown("Year", year, listOf(Opt("All", "All years")) + years.toOpts(), { fYear = it }, Modifier.weight(1f))
            Dropdown("Term", term, listOf(Opt("All", "All terms")) + terms.toOpts(), { fTerm = it }, Modifier.weight(1f))
        }
        Dropdown("Subject", subject, listOf(Opt("All", "All subjects")) + subjects.toOpts(), { fSubject = it }, Modifier.fillMaxWidth())
        Dropdown("Topic", topic, listOf(Opt("All", "All topics")) + topics.toOpts(), { fTopic = it }, Modifier.fillMaxWidth())
        Dropdown("School", school, listOf(Opt("All", "All schools")) + schools.toOpts(), { fSchool = it }, Modifier.fillMaxWidth())
        TextButton(onClick = { fYear = "All"; fSubject = "All"; fTopic = "All"; fTerm = "All"; fSchool = "All" }) { Text("Clear filters") }

        if (filtered.isEmpty()) {
            EmptyNote(if (d.assessments.isNotEmpty()) "No assessments found. Try adjusting the archive filters." else "No assessments found. Save an assessment to add it to the archive.")
        }
        grouped.keys.sortedWith(LocaleComparator).forEach { subj ->
            val list = grouped.getValue(subj)
            Text("$subj (${list.size} assessment${if (list.size == 1) "" else "s"})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            list.sortedWith(
                compareByDescending<Assessment> { it.year.toDoubleOrNull() ?: 0.0 }.thenBy(LocaleComparator) { it.topic }
            ).forEach { a ->
                val students = d.archiveStudentsFor(a)
                val scored = students.mapNotNull { st -> d.marks[markKey(a.id, st.id)]?.takeIf { it.hasScore() }?.let { st to it } }
                val avg = if (scored.isNotEmpty()) scored.sumOf { (_, m) -> val mx = if (m.max != 0.0) m.max else a.max; if (mx != 0.0) m.score!! / mx * 100 else 0.0 } / scored.size else null
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(a.topic.ifBlank { "Untitled assessment" }, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${a.school} · ${a.cls} · ${a.type.ifBlank { "Assessment" }} · Term ${a.term} · ${a.year} · Maximum ${fmtNum(a.max)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "${scored.size} of ${students.size} students with saved marks" + (avg?.let { " · Class average: ${fmt1(it)}%" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (scored.isNotEmpty()) {
                            TextButton(onClick = { expanded = if (expanded == a.id) "" else a.id }) {
                                Text(if (expanded == a.id) "Hide student results" else "View student results")
                            }
                            if (expanded == a.id) {
                                scored.forEachIndexed { i, (st, m) ->
                                    val mx = if (m.max != 0.0) m.max else a.max
                                    val g = automaticGrade(m.score, mx)
                                    Text(
                                        "${i + 1}. ${st.name} — ${fmtNum(m.score!!)} / ${fmtNum(mx)} — ${if (mx != 0.0) fmt1(m.score / mx * 100) else "0.0"}% — ${g.grade}\n${g.remarks}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { onOpen(a.id) }) { Text("Open marks") }
                            TextButton(onClick = {
                                vm.confirm(
                                    ConfirmRequest(
                                        "Delete assessment",
                                        "Delete assessment “${a.topic}” and all saved student results for ${a.subject}, ${a.cls}, ${a.school}, Term ${a.term} ${a.year}? This cannot be undone.",
                                        onConfirm = { vm.deleteAssessment(a.id) },
                                    )
                                )
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAssessmentDialog(vm: AppViewModel, onClose: () -> Unit, onCreated: (String) -> Unit) {
    val d = vm.data
    val schools = d.teacher.schools.ifEmpty { listOf("My School") }
    val subjects = d.teacher.subjects.ifEmpty { listOf("General") }
    val types = d.teacher.assessmentTypes
    val classes = d.allClasses().sortedWith(LocaleComparator)
    var cls by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf(subjects.first()) }
    var school by remember { mutableStateOf(schools.first()) }
    var term by remember { mutableStateOf("Term 1") }
    var type by remember { mutableStateOf(types.firstOrNull() ?: "Class Test") }
    var year by remember { mutableStateOf(Calendar.getInstance().get(Calendar.YEAR).toString()) }
    var max by remember { mutableStateOf("20") }
    var topic by remember { mutableStateOf("") }
    FormDialog(
        title = "Create Assessment Criteria",
        confirmLabel = "Create Assessment & Load Students",
        confirmEnabled = cls.isNotBlank() && topic.isNotBlank() && year.isNotBlank() && max.isNotBlank(),
        onConfirm = { onCreated(vm.addAssessment(school, subject, cls, term, year, max, topic, type)); onClose() },
        onDismiss = onClose,
    ) {
        Dropdown("Class / Grade", cls, classes.toOpts(), { cls = it }, Modifier.fillMaxWidth(), placeholder = "Choose a class or grade")
        Dropdown("Subject", subject, subjects.toOpts(), { subject = it }, Modifier.fillMaxWidth())
        Dropdown("School", school, schools.toOpts(), { school = it }, Modifier.fillMaxWidth())
        Dropdown("Term", term, listOf("Term 1", "Term 2", "Term 3").toOpts(), { term = it }, Modifier.fillMaxWidth())
        Dropdown("Assessment Type (managed in Profile)", type, types.toOpts(), { type = it }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(year, { year = it.filter(Char::isDigit) }, label = { Text("Year") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(max, { max = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Maximum Score") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        SuggestField("Assessment Topic", topic, { topic = it }, d.allTopics(subject), Modifier.fillMaxWidth(), placeholder = "Choose or enter a topic")
    }
}

@Composable
private fun BulkExportDialog(vm: AppViewModel, onClose: () -> Unit) {
    val d = vm.data
    val schools = (d.teacher.schools + d.assessments.map { it.school } + d.students.map { it.school }).distinctNotBlank().sortedWith(NaturalComparator)
    val classes = (d.teacher.classes + d.assessments.map { it.cls } + d.students.map { it.cls }).distinctNotBlank().sortedWith(NaturalComparator)
    val subjects = (d.teacher.subjects + d.assessments.map { it.subject } + d.students.map { it.subject }).distinctNotBlank().sortedWith(NaturalComparator)
    val terms = d.assessments.map { it.term }.distinctNotBlank().sortedWith(NaturalComparator)
    val years = d.assessments.map { it.year }.distinctNotBlank().sortedWith(NaturalComparator)
    var school by remember { mutableStateOf("") }
    var klass by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var term by remember { mutableStateOf("All") }
    var year by remember { mutableStateOf("All") }
    val count = d.assessments.count {
        it.school == school && it.cls == klass && it.subject == subject &&
            (term == "All" || it.term == term) && (year == "All" || it.year == year)
    }
    FormDialog(
        title = "Bulk Export Results",
        subtitle = "Export multiple assessments for one class into a single Word document.",
        confirmLabel = "Export .docx",
        confirmEnabled = school.isNotBlank() && klass.isNotBlank() && subject.isNotBlank(),
        onConfirm = { vm.exportBulkResults(school, klass, subject, term, year); onClose() },
        onDismiss = onClose,
    ) {
        Dropdown("School", school, schools.toOpts(), { school = it }, Modifier.fillMaxWidth(), placeholder = "Choose school...")
        Dropdown("Class / Grade", klass, classes.toOpts(), { klass = it }, Modifier.fillMaxWidth(), placeholder = "Choose class...")
        Dropdown("Subject", subject, subjects.toOpts(), { subject = it }, Modifier.fillMaxWidth(), placeholder = "Choose subject...")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dropdown("Term", term, listOf(Opt("All")) + terms.toOpts(), { term = it }, Modifier.weight(1f))
            Dropdown("Year", year, listOf(Opt("All")) + years.toOpts(), { year = it }, Modifier.weight(1f))
        }
        Text(
            if (school.isNotBlank() && klass.isNotBlank() && subject.isNotBlank()) "$count matching assessment${if (count == 1) "" else "s"} will be included."
            else "Choose a school, class and subject to see matching assessments.",
            style = MaterialTheme.typography.bodySmall,
        )
        Text("Term and year can be set to All to include every matching period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
